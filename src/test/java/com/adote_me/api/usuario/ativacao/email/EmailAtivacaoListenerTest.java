package com.adote_me.api.usuario.ativacao.email;

import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(OutputCaptureExtension.class)
class EmailAtivacaoListenerTest {

    private final EmailAtivacaoService service = mock(EmailAtivacaoService.class);
    private final EmailAtivacaoListener listener = new EmailAtivacaoListener(service);
    private final TokenAtivacaoEmitidoEvent event =
            new TokenAtivacaoEmitidoEvent("private@example.org", "Iris", "token-marker");

    @Test
    void shouldDelegateOnceAndLogOnlySafeReason(CapturedOutput output) {
        doThrow(new EmailEnvioException(EmailEnvioException.Motivo.RESPOSTA_HTTP, 429))
                .when(service).enviar(event.email(), event.nome(), event.tokenOriginal());
        listener.aoEmitirTokenAtivacao(event);
        verify(service).enviar(event.email(), event.nome(), event.tokenOriginal());
        assertThat(output.getAll()).contains("RESPOSTA_HTTP 429");
        assertThat(output.getAll() + event).doesNotContain(event.email(), event.nome(), event.tokenOriginal());
    }

    @Test
    void shouldReportUnexpectedTypeWithoutExceptionDetails(CapturedOutput output) {
        doThrow(new IllegalStateException("<p>private-body</p> key-marker ?token=token-marker"))
                .when(service).enviar(event.email(), event.nome(), event.tokenOriginal());
        listener.aoEmitirTokenAtivacao(event);
        assertThat(output.getAll()).contains("Erro inesperado", "IllegalStateException")
                .doesNotContain("private-body", "key-marker", event.email(), event.tokenOriginal());
    }
}
