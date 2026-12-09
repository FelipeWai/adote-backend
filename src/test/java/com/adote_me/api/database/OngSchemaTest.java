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

import java.util.Map;

import static com.adote_me.api.database.support.DatabaseAssertions.assertConstraintViolation;
import static com.adote_me.api.database.support.DatabaseAssertions.assertDatabaseViolation;
import static com.adote_me.api.database.support.DatabaseAssertions.assertNotNullViolation;
import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OngSchemaTest {

    private static final String INSERT_ONG_SQL = """
            INSERT INTO ongs (nome, cnpj, telefone, email_contato)
            VALUES (?, ?, ?, ?)
            """;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @ParameterizedTest
    @ValueSource(strings = {"12345678000195", "ABCDEF12345678"})
    void shouldInsertValidOng(String cnpj) {
        Map<String, Object> ong = jdbcTemplate.queryForMap(
                INSERT_ONG_SQL + "RETURNING *",
                "Amigos dos Animais", cnpj, "13999999999", "contato@ong.com.br"
        );

        assertThat((Long) ong.get("id")).isPositive();
        assertThat(ong.get("criado_em")).isNotNull();
        assertThat(ong.get("atualizado_em")).isNotNull();
        assertThat(ong)
                .containsEntry("nome", "Amigos dos Animais")
                .containsEntry("cnpj", cnpj)
                .containsEntry("telefone", "13999999999")
                .containsEntry("email_contato", "contato@ong.com.br")
                .containsEntry("descricao", null)
                .containsEntry("foto_perfil", null)
                .containsEntry("banner", null);
    }

    @Test
    void shouldRejectDuplicateCnpj() {
        insertOng(jdbcTemplate);

        assertConstraintViolation("23505", "uq_ongs_cnpj",
                () -> jdbcTemplate.update(INSERT_ONG_SQL, "Outra ONG", "12345678000195",
                        "13988888888", "outra@example.org"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567890123", "123456780001AB", "abcdefgh000195", "ABCDEFGHIJKL9A", ""})
    void shouldRejectInvalidCnpj(String cnpj) {
        assertConstraintViolation("23514", "ck_ongs_cnpj",
                () -> jdbcTemplate.update(INSERT_ONG_SQL, "Amigos dos Animais", cnpj,
                        "13999999999", "contato@ong.com.br"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456780001951", "12.345.678/0001-95"})
    void shouldRejectCnpjLongerThanFourteenCharacters(String cnpj) {
        assertDatabaseViolation("22001",
                () -> jdbcTemplate.update(INSERT_ONG_SQL, "Amigos dos Animais", cnpj,
                        "13999999999", "contato@ong.com.br"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"nome", "cnpj", "telefone", "email_contato", "criado_em", "atualizado_em"})
    void shouldRejectNullRequiredFields(String column) {
        Long id = insertOng(jdbcTemplate);

        assertNotNullViolation(column,
                () -> jdbcTemplate.update("UPDATE ongs SET " + column + " = NULL WHERE id = ?", id));
    }
}
