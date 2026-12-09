package com.adote_me.api.database.support;

import org.springframework.jdbc.core.JdbcTemplate;

public final class DatabaseFixtures {

    private DatabaseFixtures() {
    }

    public static Long insertOng(JdbcTemplate jdbcTemplate) {
        return insertOng(jdbcTemplate, "12345678000195");
    }

    public static Long insertOng(JdbcTemplate jdbcTemplate, String cnpj) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ongs (nome, cnpj, telefone, email_contato)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                "Amigos dos Animais",
                cnpj,
                "13999999999",
                "contato@ong.com.br"
        );
    }

    public static Long insertUsuario(JdbcTemplate jdbcTemplate) {
        return insertUsuario(jdbcTemplate, insertOng(jdbcTemplate), "12345678901", "responsavel@example.org");
    }

    public static Long insertUsuario(JdbcTemplate jdbcTemplate, Long ongId, String cpf, String email) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO usuarios (ong_id, nome, cpf, email, senha_hash, cargo)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class, ongId, "Pessoa Responsável", cpf, email, "hash-de-teste", "RESPONSAVEL"
        );
    }
}
