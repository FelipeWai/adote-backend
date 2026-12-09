package com.adote_me.api.database;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.database.support.DatabaseFixtures;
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
import static com.adote_me.api.database.support.DatabaseAssertions.assertDatabaseViolation;
import static com.adote_me.api.database.support.DatabaseAssertions.assertNotNullViolation;
import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UsuarioSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long insertUsuario(Long ongId, String email) {
        return DatabaseFixtures.insertUsuario(jdbcTemplate, ongId, "12345678901", email);
    }

    @Test
    void shouldInsertValidUsuario() {
        Long ongId = insertOng(jdbcTemplate);
        Long id = insertUsuario(ongId, "responsavel@example.org");

        assertThat(id).isPositive();
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM usuarios WHERE id = ?", id))
                .containsEntry("ong_id", ongId)
                .containsEntry("nome", "Pessoa Responsável")
                .containsEntry("cpf", "12345678901")
                .containsEntry("email", "responsavel@example.org")
                .containsEntry("senha_hash", "hash-de-teste")
                .containsEntry("cargo", "RESPONSAVEL")
                .containsEntry("status", "PENDENTE")
                .containsKeys("criado_em", "atualizado_em")
                .doesNotContainEntry("criado_em", null)
                .doesNotContainEntry("atualizado_em", null);
    }

    @Test
    void shouldRejectNonExistentOng() {
        assertConstraintViolation("23503", "fk_usuarios_ong",
                () -> insertUsuario(-1L, "responsavel@example.org"));
    }

    @Test
    void shouldRejectSecondUsuarioForSameOng() {
        Long ongId = insertOng(jdbcTemplate);
        insertUsuario(ongId, "primeiro@example.org");

        assertConstraintViolation("23505", "uq_usuarios_ong",
                () -> insertUsuario(ongId, "segundo@example.org"));
    }

    @Test
    void shouldRejectDuplicateEmail() {
        Long ongId = insertOng(jdbcTemplate);
        Long outraOngId = insertOng(jdbcTemplate, "12345678000276");
        insertUsuario(ongId, "responsavel@example.org");

        assertConstraintViolation("23505", "uq_usuarios_email",
                () -> insertUsuario(outraOngId, "responsavel@example.org"));
    }

    @Test
    void shouldAcceptSameCpfForDifferentOngs() {
        Long ongId = insertOng(jdbcTemplate);
        Long outraOngId = insertOng(jdbcTemplate, "12345678000276");
        String cpf = "12345678901";
        DatabaseFixtures.insertUsuario(jdbcTemplate, ongId, cpf, "primeiro@example.org");
        DatabaseFixtures.insertUsuario(jdbcTemplate, outraOngId, cpf, "segundo@example.org");

        assertThat(jdbcTemplate.queryForList("SELECT ong_id FROM usuarios WHERE cpf = ?", Long.class, cpf))
                .containsExactlyInAnyOrder(ongId, outraOngId);
    }

    @Test
    void shouldRejectCpfShorterThanElevenCharacters() {
        Long ongId = insertOng(jdbcTemplate);

        assertConstraintViolation("23514", "ck_usuarios_cpf",
                () -> DatabaseFixtures.insertUsuario(jdbcTemplate, ongId, "1234567890", "responsavel@example.org"));
    }

    @Test
    void shouldRejectCpfLongerThanElevenCharacters() {
        Long ongId = insertOng(jdbcTemplate);

        assertDatabaseViolation("22001",
                () -> DatabaseFixtures.insertUsuario(jdbcTemplate, ongId, "123456789012", "responsavel@example.org"));
    }

    @Test
    void shouldRejectInvalidCpf() {
        Long ongId = insertOng(jdbcTemplate);
        Long id = insertUsuario(ongId, "responsavel@example.org");

        assertConstraintViolation("23514", "ck_usuarios_cpf",
                () -> jdbcTemplate.update("UPDATE usuarios SET cpf = ? WHERE id = ?", "1234567890A", id));
    }

    @Test
    void shouldRejectInvalidCargo() {
        Long ongId = insertOng(jdbcTemplate);
        Long id = insertUsuario(ongId, "responsavel@example.org");

        assertConstraintViolation("23514", "ck_usuarios_cargo",
                () -> jdbcTemplate.update("UPDATE usuarios SET cargo = ? WHERE id = ?", "ADMIN", id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ATIVO", "INATIVO"})
    void shouldAcceptValidStatus(String status) {
        Long id = DatabaseFixtures.insertUsuario(jdbcTemplate);

        assertThat(jdbcTemplate.update("UPDATE usuarios SET status = ? WHERE id = ?", status, id))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM usuarios WHERE id = ?", String.class, id))
                .isEqualTo(status);
    }

    @Test
    void shouldRejectInvalidStatus() {
        Long ongId = insertOng(jdbcTemplate);
        Long id = insertUsuario(ongId, "responsavel@example.org");

        assertConstraintViolation("23514", "ck_usuarios_status",
                () -> jdbcTemplate.update("UPDATE usuarios SET status = ? WHERE id = ?", "INVALIDO", id));
    }

    @Test
    void shouldRejectDeletingOngWithUsuario() {
        Long ongId = insertOng(jdbcTemplate);
        insertUsuario(ongId, "responsavel@example.org");

        assertConstraintViolation("23503", "fk_usuarios_ong",
                () -> jdbcTemplate.update("DELETE FROM ongs WHERE id = ?", ongId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ong_id", "nome", "cpf", "email", "senha_hash", "cargo", "status", "criado_em", "atualizado_em"})
    void shouldRejectNullRequiredFields(String column) {
        Long id = insertUsuario(insertOng(jdbcTemplate), "responsavel@example.org");

        assertNotNullViolation(column, () -> jdbcTemplate.update(
                "UPDATE usuarios SET " + column + " = NULL WHERE id = ?", id));
    }
}
