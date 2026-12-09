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
class EnderecoOngSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String INSERT_ENDERECO_ONG_SQL = """
        INSERT INTO enderecos_ong (
            ong_id,
            cep,
            logradouro,
            numero,
            complemento,
            bairro,
            cidade,
            uf
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private void insertEndereco(
            Long ongId,
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf
    ) {
        jdbcTemplate.update(
                INSERT_ENDERECO_ONG_SQL,
                ongId,
                cep,
                logradouro,
                numero,
                complemento,
                bairro,
                cidade,
                uf
        );
    }

    @Test
    void shouldInsertValidEndereco() {
        Long ongId = insertOng(jdbcTemplate);
        insertEndereco(ongId, "11010000", "Rua das Flores", "42", null, null, "Santos", "SP");

        Map<String, Object> endereco = jdbcTemplate.queryForMap("""
                SELECT id, cep, logradouro, numero, complemento, bairro, cidade, uf,
                       criado_em, atualizado_em
                FROM enderecos_ong
                WHERE ong_id = ?
                """, ongId);

        assertThat((Long) endereco.get("id")).isPositive();
        assertThat(endereco.get("criado_em")).isNotNull();
        assertThat(endereco.get("atualizado_em")).isNotNull();
        assertThat(endereco)
                .containsEntry("cep", "11010000")
                .containsEntry("logradouro", "Rua das Flores")
                .containsEntry("numero", "42")
                .containsEntry("complemento", null)
                .containsEntry("bairro", null)
                .containsEntry("cidade", "Santos")
                .containsEntry("uf", "SP");
    }

    @Test
    void shouldRejectNonExistentOng() {
        long ongIdInexistente = -1L;
        assertConstraintViolation("23503", "fk_enderecos_ong_ong",
                () -> insertEndereco(ongIdInexistente, "11010000", "Rua das Flores", "42",
                        null, null, "Santos", "SP"));
    }

    @Test
    void shouldRejectDuplicateEndereco() {
        Long ongId = insertOng(jdbcTemplate);
        insertEndereco(ongId, "11010000", "Rua das Flores", "42", null, null, "Santos", "SP");

        assertConstraintViolation("23505", "uq_enderecos_ong_ong",
                () -> insertEndereco(ongId, "11015000", "Rua das Palmeiras", "10",
                        null, null, "Santos", "SP"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1101000", "11010A00"})
    void shouldRejectInvalidCep(String cep) {
        Long ongId = insertOng(jdbcTemplate);
        assertConstraintViolation("23514", "ck_enderecos_ong_cep",
                () -> insertEndereco(ongId, cep, "Rua das Flores", "42", null, null, "Santos", "SP"));
    }

    @Test
    void shouldRejectCepLongerThanEightCharacters() {
        Long ongId = insertOng(jdbcTemplate);
        assertDatabaseViolation("22001",
                () -> insertEndereco(ongId, "110100000", "Rua das Flores", "42", null, null, "Santos", "SP"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ZZ", "sp"})
    void shouldRejectInvalidUf(String uf) {
        Long ongId = insertOng(jdbcTemplate);
        assertConstraintViolation("23514", "ck_enderecos_ong_uf",
                () -> insertEndereco(ongId, "11010000", "Rua das Flores", "42", null, null, "Santos", uf));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ong_id", "cep", "logradouro", "numero", "cidade", "uf"})
    void shouldRejectNullRequiredFields(String column) {
        Long ongId = insertOng(jdbcTemplate);
        assertNotNullViolation(column, () -> insertEndereco(
                column.equals("ong_id") ? null : ongId,
                column.equals("cep") ? null : "11010000",
                column.equals("logradouro") ? null : "Rua das Flores",
                column.equals("numero") ? null : "42",
                null,
                null,
                column.equals("cidade") ? null : "Santos",
                column.equals("uf") ? null : "SP"
        ));

    }

    @ParameterizedTest
    @ValueSource(strings = {"criado_em", "atualizado_em"})
    void shouldRejectNullTimestamps(String column) {
        Long ongId = insertOng(jdbcTemplate);
        insertEndereco(ongId, "11010000", "Rua das Flores", "42", null, null, "Santos", "SP");

        assertNotNullViolation(column, () -> jdbcTemplate.update(
                "UPDATE enderecos_ong SET " + column + " = NULL WHERE ong_id = ?", ongId));
    }

    @Test
    void shouldRejectDeletingOngWithEndereco() {
        Long ongId = insertOng(jdbcTemplate);
        insertEndereco(ongId, "11010000", "Rua das Flores", "42", null, null, "Santos", "SP");

        assertConstraintViolation("23503", "fk_enderecos_ong_ong",
                () -> jdbcTemplate.update("DELETE FROM ongs WHERE id = ?", ongId));
    }

}
