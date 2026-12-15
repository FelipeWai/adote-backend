package com.adote_me.api.usuario.ativacao.email;

import com.adote_me.api.shared.config.FrontendProperties;
import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailProperties;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class EmailAtivacaoServiceTest {

    private final EmailService sender = mock(EmailService.class);
    private final Resource template = new ClassPathResource("templates/email/ativacao-conta.html");

    private EmailAtivacaoService service(String base, Resource resource) {
        return new EmailAtivacaoService(sender, new FrontendProperties(base),
                new EmailProperties("https://example.org/logo?a=1&b=2", ""), resource);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://example.org/app", "https://example.org/app/"})
    void shouldRenderOnceInUtf8(String base) {
        service(base, template).enviar("user@example.org", "Ágata $1 \\ <b> & \"Oi\" '", "a_B-1");
        var captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).enviar(captor.capture());
        verifyNoMoreInteractions(sender);
        var message = captor.getValue();
        assertThat(message.subject()).isEqualTo("Ative sua conta na AdotE");
        assertThat(message.to()).isEqualTo("user@example.org");
        assertThat(message.html()).contains("Olá, Ágata $1 \\ &lt;b&gt; &amp; &quot;Oi&quot; &#39;",
                        "href=\"https://example.org/app/ativar-conta?token=a_B-1\"",
                        "src=\"https://example.org/logo?a=1&amp;b=2\"", "24 horas")
                .doesNotContain("{{", "}}");
    }

    @Test
    void shouldNotReinterpretUserText() {
        service("https://example.org", template)
                .enviar("user@example.org", "{{linkAtivacao}} {{nome}} {{logoUrl}}", "a&x=+");
        var captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).enviar(captor.capture());
        assertThat(captor.getValue().html()).contains("Olá, {{linkAtivacao}} {{nome}} {{logoUrl}}!",
                "token=a%26x%3D%2B");
    }

    @Test
    void shouldRejectMissingResource() {
        assertThatThrownBy(() -> service("https://example.org", new ClassPathResource("missing.html")))
                .isInstanceOf(EmailEnvioException.class).hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{nome}}", "{{nome}}{{linkAtivacao}}{{logoUrl}}{{unexpected}}"})
    void shouldRejectIncompleteOrUnknownMarkers(String html) {
        var invalid = new ByteArrayResource(html.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service("https://example.org", invalid)).isInstanceOf(EmailEnvioException.class);
    }

    @Test
    void shouldNotSendIncompleteMessage() {
        var service = service("https://example.org", template);
        assertThatThrownBy(() -> service.enviar("user@example.org", null, "token"))
                .isInstanceOf(EmailEnvioException.class);
        verifyNoInteractions(sender);
    }
}
