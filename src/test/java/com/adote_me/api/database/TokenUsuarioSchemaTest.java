package com.adote_me.api.database;

import com.adote_me.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static com.adote_me.api.database.support.DatabaseAssertions.assertConstraintViolation;
import static com.adote_me.api.database.support.DatabaseAssertions.assertNotNullViolation;
import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TokenUsuarioSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long insertToken(Long usuarioId, String finalidade) {
        return insertToken(usuarioId, finalidade, "a".repeat(64));
    }

    private Long insertToken(Long usuarioId, String finalidade, String tokenHash) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO tokens_usuario (usuario_id, finalidade, token_hash, expira_em)
                VALUES (?, ?, ?, CURRENT_TIMESTAMP + INTERVAL '1 hour')
                RETURNING id
                """, Long.class, usuarioId, finalidade, tokenHash);
    }

    @Test
    void shouldInsertTokensForDifferentPurposes() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long ativacaoId = insertToken(usuarioId, "ATIVACAO_CONTA");
        Long recuperacaoId = insertToken(usuarioId, "RECUPERACAO_SENHA", "b".repeat(64));

        assertThat(ativacaoId).isPositive();
        assertThat(recuperacaoId).isPositive().isNotEqualTo(ativacaoId);
        assertThat(jdbcTemplate.queryForMap("""
                SELECT usuario_id, finalidade, token_hash, tentativas, utilizado_em, invalidado_em,
                       expira_em > gerado_em AS expiracao_valida
                FROM tokens_usuario
                WHERE id = ?
                """, ativacaoId))
                .containsEntry("usuario_id", usuarioId)
                .containsEntry("finalidade", "ATIVACAO_CONTA")
                .containsEntry("token_hash", "a".repeat(64))
                .containsEntry("tentativas", 0)
                .containsEntry("expiracao_valida", true)
                .containsEntry("utilizado_em", null)
                .containsEntry("invalidado_em", null);
    }

    @Test
    void shouldAcceptSameFinalidadeForDifferentUsuarios() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long outraOngId = insertOng(jdbcTemplate, "12345678000276");
        Long outroUsuarioId = insertUsuario(jdbcTemplate, outraOngId, "98765432100", "outro@example.org");
        insertToken(usuarioId, "ATIVACAO_CONTA");
        insertToken(outroUsuarioId, "ATIVACAO_CONTA", "b".repeat(64));

        assertThat(jdbcTemplate.queryForList("""
                SELECT usuario_id FROM tokens_usuario WHERE finalidade = ?
                """, Long.class, "ATIVACAO_CONTA"))
                .containsExactlyInAnyOrder(usuarioId, outroUsuarioId);
    }

    @Test
    void shouldRejectNonExistentUsuario() {
        assertConstraintViolation("23503", "fk_tokens_usuario_usuario",
                () -> insertToken(-1L, "ATIVACAO_CONTA"));
    }

    @Test
    void shouldRejectDuplicateFinalidade() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        insertToken(usuarioId, "ATIVACAO_CONTA");

        assertConstraintViolation("23505", "uq_tokens_usuario_finalidade",
                () -> insertToken(usuarioId, "ATIVACAO_CONTA", "b".repeat(64)));
    }

    @Test
    void shouldRejectDuplicateTokenHashAcrossUsuariosAndFinalidades() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long outraOngId = insertOng(jdbcTemplate, "12345678000276");
        Long outroUsuarioId = insertUsuario(jdbcTemplate, outraOngId, "98765432100", "outro@example.org");
        insertToken(usuarioId, "ATIVACAO_CONTA");

        assertConstraintViolation("23505", "uq_tokens_usuario_token_hash",
                () -> insertToken(outroUsuarioId, "RECUPERACAO_SENHA"));
    }

    @Test
    void shouldRejectInvalidFinalidade() {
        Long usuarioId = insertUsuario(jdbcTemplate);

        assertConstraintViolation("23514", "ck_tokens_usuario_finalidade",
                () -> insertToken(usuarioId, "INVALIDA"));
    }

    @Test
    void shouldRejectNegativeTentativas() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long id = insertToken(usuarioId, "ATIVACAO_CONTA");

        assertConstraintViolation("23514", "ck_tokens_usuario_tentativas",
                () -> jdbcTemplate.update("UPDATE tokens_usuario SET tentativas = -1 WHERE id = ?", id));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectExpirationAtOrBeforeGeneration(int hours) {
        Long usuarioId = insertUsuario(jdbcTemplate);

        assertConstraintViolation("23514", "ck_tokens_usuario_expiracao",
                () -> jdbcTemplate.update("""
                        INSERT INTO tokens_usuario (usuario_id, finalidade, token_hash, expira_em)
                        VALUES (?, ?, ?, CURRENT_TIMESTAMP + ? * INTERVAL '1 hour')
                        """, usuarioId, "ATIVACAO_CONTA", "a".repeat(64), hours));
    }

    @Test
    void shouldRejectDeletingUsuarioWithToken() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        insertToken(usuarioId, "ATIVACAO_CONTA");

        assertConstraintViolation("23503", "fk_tokens_usuario_usuario",
                () -> jdbcTemplate.update("DELETE FROM usuarios WHERE id = ?", usuarioId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"usuario_id", "finalidade", "token_hash", "tentativas", "gerado_em", "expira_em"})
    void shouldRejectNullRequiredFields(String column) {
        Long id = insertToken(insertUsuario(jdbcTemplate), "ATIVACAO_CONTA");

        assertNotNullViolation(column, () -> jdbcTemplate.update(
                "UPDATE tokens_usuario SET " + column + " = NULL WHERE id = ?", id));
    }
}
