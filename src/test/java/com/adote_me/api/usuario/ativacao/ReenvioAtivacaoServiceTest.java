package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.StatusUsuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReenvioAtivacaoServiceTest {

    private static final String EMAIL = "iris@example.org";
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00.123456Z");

    @Mock
    private UsuarioRepository usuarios;
    @Mock
    private TokenUsuarioRepository tokens;
    @Mock
    private TokenUsuarioService emissao;

    private final Clock clock = spy(Clock.fixed(NOW.plusNanos(789), ZoneOffset.UTC));
    private final Usuario usuario = new Usuario(null, "Iris", "12345678901", EMAIL, "hash");
    @Mock
    private ApplicationEventPublisher publisher;

    private ReenvioAtivacaoService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(usuario, "id", 42L);
        service = new ReenvioAtivacaoService(usuarios, tokens, emissao, publisher, clock);
    }

    @Test
    void shouldStopAfterMissingUser() {
        service.reenviar(EMAIL);

        verify(usuarios).findByEmailForUpdate(EMAIL);
        verifyNoMoreInteractions(usuarios, tokens, clock, emissao, publisher);
    }

    @ParameterizedTest
    @EnumSource(value = StatusUsuario.class, names = {"ATIVO", "INATIVO"})
    void shouldStopBeforeTokenLookup(StatusUsuario status) {
        ReflectionTestUtils.setField(usuario, "status", status);
        stubUser();

        service.reenviar(EMAIL);

        assertThat(usuario.getStatus()).isEqualTo(status);
        verify(usuarios).findByEmailForUpdate(EMAIL);
        verifyNoMoreInteractions(usuarios, tokens, clock, emissao, publisher);
    }

    @Test
    void shouldStripUnicodeWhitespaceAndLockByLowercaseEmailBeforeFirstIssue() {
        stubUser();
        when(emissao.emitirTokenAtivacao(usuario)).thenReturn("original");

        service.reenviar("\u2003IRIS@Example.ORG\t");

        verifyFlow(false, true);
    }

    @ParameterizedTest
    @CsvSource({
            "0, valid, false",
            "30000000, valid, false",
            "59999999, valid, false",
            "60000000, valid, true",
            "61000000, valid, true",
            "86401000000, expired, true",
            "30000000, consumed, false",
            "30000000, invalidated, false",
            "61000000, consumed, true",
            "61000000, invalidated, true"
    })
    void shouldDecideOnlyByElapsedMicros(long ageMicros, String state, boolean eligible) {
        if (eligible) {
            when(emissao.emitirTokenAtivacao(usuario)).thenReturn("original");
        }
        Instant issued = NOW.minusNanos(ageMicros * 1000);
        TokenUsuario token = tokenAt(issued, state);
        stubUser();
        when(tokens.findByUsuarioIdAndFinalidade(42L, ATIVACAO_CONTA)).thenReturn(Optional.of(token));

        service.reenviar(EMAIL);

        verifyFlow(true, eligible);
        assertThat(token).usingRecursiveComparison().isEqualTo(tokenAt(issued, state));
    }

    @Test
    void shouldTruncateClockBeforeComparingWithSubMicrosecondBoundary() {
        stubUser();
        TokenUsuario token = tokenAt(NOW.minusSeconds(60).plusNanos(500), "valid");
        when(tokens.findByUsuarioIdAndFinalidade(42L, ATIVACAO_CONTA)).thenReturn(Optional.of(token));

        service.reenviar(EMAIL);

        verifyFlow(true, false);
    }

    @Test
    void shouldPropagateLockFailure() {
        var failure = new DataAccessResourceFailureException("lock");
        when(usuarios.findByEmailForUpdate(EMAIL)).thenThrow(failure);

        assertThatThrownBy(() -> service.reenviar(EMAIL)).isSameAs(failure);
        verify(usuarios).findByEmailForUpdate(EMAIL);
        verifyNoMoreInteractions(usuarios, tokens, clock, emissao, publisher);
    }

    @Test
    void shouldPropagateLookupFailure() {
        stubUser();
        var failure = new DataAccessResourceFailureException("lookup");
        when(tokens.findByUsuarioIdAndFinalidade(42L, ATIVACAO_CONTA)).thenThrow(failure);

        assertThatThrownBy(() -> service.reenviar(EMAIL)).isSameAs(failure);
        verifyFlow(false, false);
    }

    @Test
    void shouldPropagateIssueFailureWithoutRetry() {
        stubUser();
        var failure = new DataAccessResourceFailureException("issue");
        when(emissao.emitirTokenAtivacao(usuario)).thenThrow(failure);

        assertThatThrownBy(() -> service.reenviar(EMAIL)).isSameAs(failure);
        var order = inOrder(usuarios, tokens, emissao);
        order.verify(usuarios).findByEmailForUpdate(EMAIL);
        order.verify(tokens).findByUsuarioIdAndFinalidade(42L, ATIVACAO_CONTA);
        order.verify(emissao).emitirTokenAtivacao(usuario);
        verifyNoMoreInteractions(usuarios, tokens, clock, emissao, publisher);
    }

    private void stubUser() {
        when(usuarios.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(usuario));
    }

    private TokenUsuario tokenAt(Instant issued, String state) {
        var token = new TokenUsuario(usuario, ATIVACAO_CONTA, "a".repeat(64), issued, issued.plusSeconds(86400));
        switch (state) {
            case "consumed" -> token.consumir(issued);
            case "invalidated" -> ReflectionTestUtils.setField(token, "invalidadoEm", issued);
            case "expired" -> assertThat(token.estaExpirado(NOW)).isTrue();
            case "valid" -> assertThat(token.estaValido(NOW)).isTrue();
            default -> throw new IllegalArgumentException(state);
        }
        return token;
    }

    private void verifyFlow(boolean readsTime, boolean issues) {
        var order = inOrder(usuarios, tokens, clock, emissao, publisher);
        order.verify(usuarios).findByEmailForUpdate(EMAIL);
        order.verify(tokens).findByUsuarioIdAndFinalidade(42L, ATIVACAO_CONTA);
        if (readsTime) {
            order.verify(clock).instant();
        }
        if (issues) {
            order.verify(emissao).emitirTokenAtivacao(usuario);
            order.verify(publisher).publishEvent(new TokenAtivacaoEmitidoEvent(EMAIL, "Iris", "original"));
        }
        verifyNoMoreInteractions(usuarios, tokens, clock, emissao, publisher);
        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);
    }
}
