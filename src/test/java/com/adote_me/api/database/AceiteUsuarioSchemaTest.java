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
class AceiteUsuarioSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long insertAceite(Long usuarioId, String tipoDocumento, String versaoDocumento) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO aceites_usuario (usuario_id, tipo_documento, versao_documento)
                VALUES (?, ?, ?)
                RETURNING id
                """, Long.class, usuarioId, tipoDocumento, versaoDocumento);
    }

    @Test
    void shouldInsertValidAceite() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long id = insertAceite(usuarioId, "TERMOS_USO", "1.0");

        assertThat(id).isPositive();
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM aceites_usuario WHERE id = ?", id))
                .containsEntry("usuario_id", usuarioId)
                .containsEntry("tipo_documento", "TERMOS_USO")
                .containsEntry("versao_documento", "1.0")
                .containsKey("aceito_em")
                .doesNotContainEntry("aceito_em", null);
    }

    @Test
    void shouldAcceptDifferentDocumentTypesAndVersions() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        insertAceite(usuarioId, "TERMOS_USO", "1.0");
        insertAceite(usuarioId, "TERMOS_USO", "2.0");
        insertAceite(usuarioId, "POLITICA_PRIVACIDADE", "1.0");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM aceites_usuario WHERE usuario_id = ?", Long.class, usuarioId))
                .isEqualTo(3L);
    }

    @Test
    void shouldAcceptSameDocumentVersionForDifferentUsuarios() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        Long outraOngId = insertOng(jdbcTemplate, "12345678000276");
        Long outroUsuarioId = insertUsuario(jdbcTemplate, outraOngId, "98765432100", "outro@example.org");
        insertAceite(usuarioId, "TERMOS_USO", "1.0");
        insertAceite(outroUsuarioId, "TERMOS_USO", "1.0");

        assertThat(jdbcTemplate.queryForList("""
                SELECT usuario_id FROM aceites_usuario
                WHERE tipo_documento = ? AND versao_documento = ?
                """, Long.class, "TERMOS_USO", "1.0"))
                .containsExactlyInAnyOrder(usuarioId, outroUsuarioId);
    }

    @Test
    void shouldRejectNonExistentUsuario() {
        assertConstraintViolation("23503", "fk_aceites_usuario_usuario",
                () -> insertAceite(-1L, "TERMOS_USO", "1.0"));
    }

    @Test
    void shouldRejectDuplicateDocumentVersion() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        insertAceite(usuarioId, "TERMOS_USO", "1.0");

        assertConstraintViolation("23505", "uq_aceites_usuario_documento",
                () -> insertAceite(usuarioId, "TERMOS_USO", "1.0"));
    }

    @Test
    void shouldRejectInvalidDocumentType() {
        Long usuarioId = insertUsuario(jdbcTemplate);

        assertConstraintViolation("23514", "ck_aceites_usuario_tipo_documento",
                () -> insertAceite(usuarioId, "INVALIDO", "1.0"));
    }

    @Test
    void shouldRejectDeletingUsuarioWithAceite() {
        Long usuarioId = insertUsuario(jdbcTemplate);
        insertAceite(usuarioId, "TERMOS_USO", "1.0");

        assertConstraintViolation("23503", "fk_aceites_usuario_usuario",
                () -> jdbcTemplate.update("DELETE FROM usuarios WHERE id = ?", usuarioId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"usuario_id", "tipo_documento", "versao_documento", "aceito_em"})
    void shouldRejectNullRequiredFields(String column) {
        Long id = insertAceite(insertUsuario(jdbcTemplate), "TERMOS_USO", "1.0");

        assertNotNullViolation(column, () -> jdbcTemplate.update(
                "UPDATE aceites_usuario SET " + column + " = NULL WHERE id = ?", id));
    }
}
