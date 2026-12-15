package com.adote_me.api.usuario.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.stream.Stream;

import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class TokenUsuarioTest {

    private static final String HASH = "a".repeat(64);
    private static final String NEW_HASH = "b".repeat(64);
    private static final Instant ISSUED_AT = Instant.parse("2026-01-01T12:00:00Z");
    private static final Instant EXPIRES_AT = ISSUED_AT.plusSeconds(60);
    private static final Instant NOW = ISSUED_AT.plusSeconds(10);

    private final Usuario usuario = new Usuario(null, "Pessoa", "12345678901", "pessoa@example.org", "hash");

    @Test
    void shouldCreateTokenWithInitialState() {
        TokenUsuario token = createToken();

        assertThat(token.getUsuario()).isSameAs(usuario);
        assertThat(token.getFinalidade()).isEqualTo(ATIVACAO_CONTA);
        assertThat(token.getTokenHash()).isEqualTo(HASH);
        assertThat(token.getGeradoEm()).isEqualTo(ISSUED_AT);
        assertThat(token.getExpiraEm()).isEqualTo(EXPIRES_AT);
        assertThat(token.getTentativas()).isZero();
        assertThat(token.getUtilizadoEm()).isNull();
        assertThat(token.getInvalidadoEm()).isNull();
    }

    @Test
    void shouldRequireUserAndPurpose() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new TokenUsuario(null, ATIVACAO_CONTA, HASH, ISSUED_AT, EXPIRES_AT));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new TokenUsuario(usuario, null, HASH, ISSUED_AT, EXPIRES_AT));
    }

    @ParameterizedTest
    @MethodSource("invalidEmissions")
    void shouldRejectInvalidEmissionOnConstruction(String hash, Instant issuedAt, Instant expiresAt) {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new TokenUsuario(usuario, ATIVACAO_CONTA, hash, issuedAt, expiresAt));
    }

    @ParameterizedTest
    @MethodSource("expirationBoundaries")
    void shouldCheckExpirationBoundary(Instant now, boolean expired) {
        TokenUsuario token = createToken();

        assertThat(token.estaExpirado(now)).isEqualTo(expired);
        assertThat(token.estaValido(now)).isEqualTo(!expired);
    }

    @Test
    void shouldConsumeValidToken() {
        TokenUsuario token = createToken();

        token.consumir(NOW);

        assertThat(token.getUtilizadoEm()).isEqualTo(NOW);
        assertThat(token.estaValido(NOW)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EmissionState.class, names = "VALID", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectConsumptionWithoutChangingState(EmissionState state) {
        TokenUsuario token = tokenInState(state);
        TokenUsuario expected = tokenInState(state);
        Instant now = state == EmissionState.EXPIRED ? EXPIRES_AT : NOW;

        assertThat(token.estaValido(now)).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> token.consumir(now));
        assertSameState(token, expected);
    }

    @ParameterizedTest
    @EnumSource(EmissionState.class)
    void shouldRenewRegardlessOfPreviousState(EmissionState state) {
        TokenUsuario token = tokenInState(state);
        Instant renewedAt = state == EmissionState.EXPIRED ? EXPIRES_AT.plusSeconds(10) : NOW;
        Instant renewedExpiration = renewedAt.plusSeconds(90);

        token.renovar(NEW_HASH, renewedAt, renewedExpiration);

        assertThat(token.getId()).isEqualTo(42L);
        assertThat(token.getUsuario()).isSameAs(usuario);
        assertThat(token.getFinalidade()).isEqualTo(ATIVACAO_CONTA);
        assertThat(token.getTokenHash()).isEqualTo(NEW_HASH);
        assertThat(token.getGeradoEm()).isEqualTo(renewedAt);
        assertThat(token.getExpiraEm()).isEqualTo(renewedExpiration);
        assertThat(token.getTentativas()).isZero();
        assertThat(token.getUtilizadoEm()).isNull();
        assertThat(token.getInvalidadoEm()).isNull();
        assertThat(token.estaValido(renewedAt)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("invalidEmissions")
    void shouldRejectInvalidRenewalWithoutChangingState(String hash, Instant issuedAt, Instant expiresAt) {
        TokenUsuario token = tokenInState(EmissionState.CONSUMED);
        ReflectionTestUtils.setField(token, "invalidadoEm", NOW);
        TokenUsuario expected = tokenInState(EmissionState.CONSUMED);
        ReflectionTestUtils.setField(expected, "invalidadoEm", NOW);

        assertThatIllegalArgumentException().isThrownBy(() -> token.renovar(hash, issuedAt, expiresAt));
        assertSameState(token, expected);
    }

    private void assertSameState(TokenUsuario token, TokenUsuario expected) {
        assertThat(token).usingRecursiveComparison().isEqualTo(expected);
        assertThat(token.getUsuario()).isSameAs(usuario);
    }

    private TokenUsuario createToken() {
        return new TokenUsuario(usuario, ATIVACAO_CONTA, HASH, ISSUED_AT, EXPIRES_AT);
    }

    private TokenUsuario tokenInState(EmissionState state) {
        TokenUsuario token = createToken();
        ReflectionTestUtils.setField(token, "id", 42L);
        ReflectionTestUtils.setField(token, "tentativas", 3);
        switch (state) {
            case CONSUMED -> token.consumir(ISSUED_AT);
            case INVALIDATED -> ReflectionTestUtils.setField(token, "invalidadoEm", ISSUED_AT);
            case VALID, EXPIRED -> { }
        }
        return token;
    }

    private static Stream<Arguments> invalidEmissions() {
        Instant later = EXPIRES_AT.plusSeconds(60);
        return Stream.of(
                Arguments.of(null, EXPIRES_AT, later),
                Arguments.of("a".repeat(63), EXPIRES_AT, later),
                Arguments.of("a".repeat(65), EXPIRES_AT, later),
                Arguments.of("A".repeat(64), EXPIRES_AT, later),
                Arguments.of("g".repeat(64), EXPIRES_AT, later),
                Arguments.of(NEW_HASH, null, later),
                Arguments.of(NEW_HASH, EXPIRES_AT, null),
                Arguments.of(NEW_HASH, later, later),
                Arguments.of(NEW_HASH, later, EXPIRES_AT)
        );
    }

    private static Stream<Arguments> expirationBoundaries() {
        return Stream.of(
                Arguments.of(EXPIRES_AT.minusNanos(1), false),
                Arguments.of(EXPIRES_AT, true),
                Arguments.of(EXPIRES_AT.plusNanos(1), true)
        );
    }

    private enum EmissionState {
        VALID, EXPIRED, CONSUMED, INVALIDATED
    }
}
