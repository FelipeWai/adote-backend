package com.adote_me.api.security.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.text.Normalizer;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordEncoderConfigTest {

    private final PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

    @Test
    void shouldGenerateDistinctHashesThatMatchOnlyTheCorrectPassword() {
        String password = "fictional-password";
        String wrongPassword = "different-password";

        String firstHash = encoder.encode(password);
        String secondHash = encoder.encode(password);

        assertThat(firstHash.equals(password)).as("First hash differs from the password").isFalse();
        assertThat(secondHash.equals(password)).as("Second hash differs from the password").isFalse();
        assertThat(firstHash.equals(secondHash)).as("Repeated encoding produces distinct hashes").isFalse();
        assertThat(encoder.matches(password, firstHash)).as("Correct password matches the first hash").isTrue();
        assertThat(encoder.matches(password, secondHash)).as("Correct password matches the second hash").isTrue();
        assertThat(encoder.matches(wrongPassword, firstHash)).as("Incorrect password is rejected").isFalse();
    }

    @Test
    void shouldEncodeTheMaximumLengthPasswordWithTheConfiguredArgon2idParameters() {
        String password = "ab".repeat(62) + "\uD83D\uDC3E".repeat(2);

        String hash = encoder.encode(password);
        String[] parts = hash.split("\\$", -1);

        assertThat(password.length()).as("Password length in UTF-16 code units").isEqualTo(128);
        assertThat(encoder.matches(password, hash)).as("Maximum-length password matches").isTrue();
        assertThat(hash.length()).as("Encoded password length fits usuarios.senha_hash").isLessThanOrEqualTo(255);
        assertThat(parts.length).as("Argon2 representation segment count").isEqualTo(6);
        assertThat(parts[1].equals("argon2id")).as("Argon2 variant is Argon2id").isTrue();
        assertThat(parts[3].equals("m=19456,t=2,p=1")).as("Argon2 parameters are m=19456,t=2,p=1").isTrue();
        assertThat(Base64.getDecoder().decode(parts[4]).length).as("Decoded salt length in bytes").isEqualTo(16);
        assertThat(Base64.getDecoder().decode(parts[5]).length).as("Decoded hash length in bytes").isEqualTo(32);
    }

    @Test
    void shouldPreserveLeadingAndTrailingSpaces() {
        String password = " fictional-password ";
        String strippedPassword = password.strip();

        String hash = encoder.encode(password);

        assertThat(encoder.matches(password, hash)).as("Password with surrounding spaces matches").isTrue();
        assertThat(encoder.matches(strippedPassword, hash)).as("Password without surrounding spaces is rejected").isFalse();
    }

    @Test
    void shouldPreserveSupplementaryAndDecomposedUnicodeCharacters() {
        String password = "cafe\u0301-ficticio-\uD83D\uDC3E";
        String composedPassword = Normalizer.normalize(password, Normalizer.Form.NFC);

        String hash = encoder.encode(password);

        assertThat(encoder.matches(password, hash)).as("Original Unicode password matches").isTrue();
        assertThat(encoder.matches(composedPassword, hash)).as("Composed Unicode variant is rejected").isFalse();
    }
}
