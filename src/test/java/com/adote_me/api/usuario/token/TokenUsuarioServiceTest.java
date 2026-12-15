package com.adote_me.api.usuario.token;

import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenUsuarioServiceTest {

    private static final Long USER_ID = 42L;
    private static final String ORIGINAL = "token-original-de-teste";
    private static final String HASH = "a".repeat(64);
    private static final String OLD_HASH = "b".repeat(64);
    private static final Instant CLOCK_INSTANT = Instant.parse("2026-01-01T12:34:56.123456789Z");
    private static final Instant ISSUED_AT = Instant.parse("2026-01-01T12:34:56.123456Z");

    @Mock
    private GeradorToken gerador;

    @Mock
    private TokenUsuarioRepository repository;

    private final Usuario usuario = new Usuario(null, "Pessoa", "12345678901", "pessoa@example.org", "hash");
    private TokenUsuarioService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(usuario, "id", USER_ID);
        service = new TokenUsuarioService(gerador, repository, Clock.fixed(CLOCK_INSTANT, ZoneOffset.UTC));
    }

    @Test
    void shouldPersistFirstActivationHashAndReturnOriginalToken() {
        stubHashGeneration();
        when(repository.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenReturn(Optional.empty());

        assertThat(service.emitirTokenAtivacao(usuario)).isEqualTo(ORIGINAL);

        ArgumentCaptor<TokenUsuario> captor = ArgumentCaptor.forClass(TokenUsuario.class);
        verify(repository).save(captor.capture());
        verify(gerador).gerarToken();
        verify(gerador).calcularHash(ORIGINAL);
        verify(repository).findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA);
        assertEmission(captor.getValue());
    }

    @Test
    void shouldRenewExistingActivationWithoutSavingAgain() {
        Instant previousIssue = ISSUED_AT.minus(Duration.ofHours(48));
        TokenUsuario existing = new TokenUsuario(usuario, ATIVACAO_CONTA, OLD_HASH,
                previousIssue, previousIssue.plus(Duration.ofHours(24)));
        existing.consumir(previousIssue.plusSeconds(10));
        ReflectionTestUtils.setField(existing, "invalidadoEm", previousIssue.plusSeconds(20));
        ReflectionTestUtils.setField(existing, "tentativas", 3);
        stubHashGeneration();
        when(repository.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA))
                .thenReturn(Optional.of(existing));

        assertThat(service.emitirTokenAtivacao(usuario)).isEqualTo(ORIGINAL);

        assertEmission(existing);
        assertThat(existing.getTokenHash()).isNotEqualTo(OLD_HASH);
        verify(repository, never()).save(any(TokenUsuario.class));
    }

    @Test
    void shouldPropagateGenerationFailureBeforeHashingOrAccessingRepository() {
        var failure = new IllegalStateException("generation failed");
        when(gerador.gerarToken()).thenThrow(failure);

        assertThatThrownBy(() -> service.emitirTokenAtivacao(usuario)).isSameAs(failure);

        verify(gerador, never()).calcularHash(any());
        verifyNoInteractions(repository);
    }

    @Test
    void shouldPropagateHashingFailureWithoutAccessingRepository() {
        var failure = new IllegalStateException("hashing failed");
        when(gerador.gerarToken()).thenReturn(ORIGINAL);
        when(gerador.calcularHash(ORIGINAL)).thenThrow(failure);

        assertThatThrownBy(() -> service.emitirTokenAtivacao(usuario)).isSameAs(failure);

        verifyNoInteractions(repository);
    }

    @Test
    void shouldPropagateLookupFailureWithoutSaving() {
        var failure = new DataAccessResourceFailureException("lookup failed");
        stubHashGeneration();
        when(repository.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenThrow(failure);

        assertThatThrownBy(() -> service.emitirTokenAtivacao(usuario)).isSameAs(failure);

        verify(repository, never()).save(any(TokenUsuario.class));
    }

    @Test
    void shouldPropagateSaveFailure() {
        var failure = new DataAccessResourceFailureException("save failed");
        stubHashGeneration();
        when(repository.findByUsuarioIdAndFinalidade(USER_ID, ATIVACAO_CONTA)).thenReturn(Optional.empty());
        when(repository.save(any(TokenUsuario.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.emitirTokenAtivacao(usuario)).isSameAs(failure);

        verify(repository).save(any(TokenUsuario.class));
    }

    private void stubHashGeneration() {
        when(gerador.gerarToken()).thenReturn(ORIGINAL);
        when(gerador.calcularHash(ORIGINAL)).thenReturn(HASH);
    }

    private void assertEmission(TokenUsuario token) {
        assertThat(token.getUsuario()).isSameAs(usuario);
        assertThat(token.getFinalidade()).isEqualTo(ATIVACAO_CONTA);
        assertThat(token.getTokenHash()).isEqualTo(HASH).isNotEqualTo(ORIGINAL);
        assertThat(token.getGeradoEm()).isEqualTo(ISSUED_AT);
        assertThat(token.getExpiraEm()).isEqualTo(ISSUED_AT.plus(Duration.ofHours(24)));
        assertThat(token.getTentativas()).isZero();
        assertThat(token.getUtilizadoEm()).isNull();
        assertThat(token.getInvalidadoEm()).isNull();
    }
}
