package com.adote_me.api.usuario.token;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class GeradorTokenTest {

    private final GeradorToken gerador = new GeradorToken();

    @Test
    void shouldGenerateUnpaddedBase64UrlTokenFrom32Bytes() {
        String token = gerador.gerarToken();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+").doesNotContain("=");
        assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
    }

    @Test
    void shouldGenerateDistinctTokensOnConsecutiveCalls() {
        assertThat(gerador.gerarToken()).isNotEqualTo(gerador.gerarToken());
    }

    @Test
    void shouldHashSameInputConsistentlyAndDistinguishSampleInputs() {
        String hash = gerador.calcularHash("token-a");

        assertThat(hash).hasSize(64).matches("[0-9a-f]+");
        assertThat(gerador.calcularHash("token-a")).isEqualTo(hash);
        assertThat(gerador.calcularHash("token-b")).isNotEqualTo(hash);
    }

    @ParameterizedTest
    @CsvSource({
            "abc, ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "\u00e9, 4a99557e4033c3539de2eb65472017cad5f9557f7a0625a09f1c3f6e2ba69c4c"
    })
    void shouldMatchSha256VectorsUsingUtf8(String token, String expectedHash) {
        assertThat(gerador.calcularHash(token)).isEqualTo(expectedHash);
    }
}
