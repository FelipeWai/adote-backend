package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.GeradorToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.StatusUsuario.ATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.INATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AtivacaoContaServiceTest {

    private static final String ORIGINAL = "token-de-teste";
    private static final String HASH = "a".repeat(64);
    private static final long USER_ID = 42L;
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00.123456Z");
    private static final Instant ISSUED_AT = NOW.minusSeconds(60);

    @Mock
    private GeradorToken gerador;

    @Mock
    private TokenUsuarioRepository tokens;

    @Mock
    private UsuarioRepository usuarios;

    private final Clock clock = spy(Clock.fixed(NOW.plusNanos(789), ZoneOffset.UTC));
    private final Usuario usuario = new Usuario(null, "Pessoa", "12345678901", "pessoa@example.org", "hash");
    private AtivacaoContaService service;

    @BeforeEach
    void setUp() {
        service = new AtivacaoContaService(gerador, tokens, usuarios, clock);
        when(gerador.calcularHash(ORIGINAL)).thenReturn(HASH);
    }

    @Test
    void shouldLockAndReadCurrentTokenBeforeCheckingTimeAndActivate() {
        TokenUsuario token = tokenExpiringAt(NOW.plusSeconds(60));
        stubLookup();
        stubLock();
        stubCurrentToken(token);

        service.ativar(ORIGINAL);

        assertThat(usuario.getStatus()).isEqualTo(ATIVO);
        assertThat(token.getUtilizadoEm()).isEqualTo(NOW);
        var ordered = inOrder(gerador, tokens, usuarios, clock);
        ordered.verify(gerador).calcularHash(ORIGINAL);
        ordered.verify(tokens).findUsuarioIdByTokenHashAndFinalidade(HASH, ATIVACAO_CONTA);
        ordered.verify(usuarios).findByIdForUpdate(USER_ID);
        ordered.verify(tokens).findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA);
        ordered.verify(clock).instant();
        verify(clock).instant();
        verify(usuarios, never()).save(any(Usuario.class));
        verify(tokens, never()).save(any(TokenUsuario.class));
    }

    @Test
    void shouldRejectUnknownHashWithoutLocking() {
        when(tokens.findUsuarioIdByTokenHashAndFinalidade(HASH, ATIVACAO_CONTA)).thenReturn(Optional.empty());

        assertInvalid();

        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);
        verifyNoInteractions(usuarios, clock);
        verify(tokens, never()).findByUsuarioIdAndFinalidade(any(), any());
    }

    @Test
    void shouldRejectMissingUserWithoutReadingCurrentToken() {
        stubLookup();
        when(usuarios.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());

        assertInvalid();

        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);
        verify(tokens, never()).findByUsuarioIdAndFinalidade(any(), any());
        verifyNoInteractions(clock);
    }

    @Test
    void shouldRejectMissingCurrentTokenAfterLockWithoutActivatingUser() {
        stubLookup();
        stubLock();
        when(tokens.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenReturn(Optional.empty());

        assertInvalid();

        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);
        verifyNoInteractions(clock);
    }

    @ParameterizedTest
    @EnumSource(Rejection.class)
    void shouldRejectAndPreserveBothStates(Rejection rejection) {
        TokenUsuario token = prepareRejectedToken(rejection);
        stubLookup();
        stubLock();
        stubCurrentToken(token);
        var previousStatus = usuario.getStatus();
        var previousTokenState = tokenState(token);

        assertInvalid();

        assertThat(usuario.getStatus()).isEqualTo(previousStatus);
        assertThat(tokenState(token)).isEqualTo(previousTokenState);
        verify(usuarios, never()).save(any(Usuario.class));
        verify(tokens, never()).save(any(TokenUsuario.class));
    }

    @Test
    void shouldPropagateInfrastructureFailureWithoutActivatingUser() {
        var failure = new DataAccessResourceFailureException("token lookup failed");
        stubLookup();
        stubLock();
        when(tokens.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenThrow(failure);

        assertThatThrownBy(() -> service.ativar(ORIGINAL)).isSameAs(failure);

        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);
        verifyNoInteractions(clock);
    }

    private TokenUsuario prepareRejectedToken(Rejection rejection) {
        TokenUsuario token = tokenExpiringAt(NOW.plusSeconds(60));
        switch (rejection) {
            case REPLACED_HASH -> token.renovar("b".repeat(64), ISSUED_AT, NOW.plusSeconds(60));
            case EXPIRED -> token = tokenExpiringAt(NOW.minusSeconds(1));
            case AT_EXPIRATION -> token = tokenExpiringAt(NOW);
            case CONSUMED -> token.consumir(ISSUED_AT);
            case INVALIDATED -> ReflectionTestUtils.setField(token, "invalidadoEm", ISSUED_AT);
            case ACTIVE_USER -> usuario.ativar();
            case INACTIVE_USER -> ReflectionTestUtils.setField(usuario, "status", INATIVO);
        }
        return token;
    }

    private TokenUsuario tokenExpiringAt(Instant expiration) {
        return new TokenUsuario(usuario, ATIVACAO_CONTA, HASH, ISSUED_AT, expiration);
    }

    private TokenState tokenState(TokenUsuario token) {
        return new TokenState(token.getTokenHash(), token.getGeradoEm(), token.getExpiraEm(),
                token.getUtilizadoEm(), token.getInvalidadoEm(), token.getTentativas());
    }

    private void assertInvalid() {
        assertThatThrownBy(() -> service.ativar(ORIGINAL)).isInstanceOf(TokenAtivacaoInvalidoException.class);
    }

    private void stubLookup() {
        when(tokens.findUsuarioIdByTokenHashAndFinalidade(HASH, ATIVACAO_CONTA))
                .thenReturn(Optional.of(USER_ID));
    }

    private void stubLock() {
        when(usuarios.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(usuario));
    }

    private void stubCurrentToken(TokenUsuario token) {
        when(tokens.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenReturn(Optional.of(token));
    }

    private enum Rejection {
        REPLACED_HASH, EXPIRED, AT_EXPIRATION, CONSUMED, INVALIDATED, ACTIVE_USER, INACTIVE_USER
    }

    private record TokenState(String hash, Instant issuedAt, Instant expiresAt, Instant consumedAt,
                              Instant invalidatedAt, int attempts) {
    }
}
