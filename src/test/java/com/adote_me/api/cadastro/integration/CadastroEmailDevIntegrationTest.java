package com.adote_me.api.cadastro.integration;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.resend.ResendEmailService;
import com.adote_me.api.usuario.ativacao.email.EmailAtivacaoService;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "adote.email.enabled=true",
        "adote.email.allowed-recipients=autorizado@example.org",
        "adote.email.resend.api-key=test-marker",
        "adote.email.resend.from=adote@example.org",
        "adote.email.logo-url=https://example.org/logo.png",
        "adote.frontend.base-url=https://example.org",
        "spring.jpa.show-sql=false"
})
@ActiveProfiles("dev")
@RecordApplicationEvents
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class CadastroEmailDevIntegrationTest {

    @MockitoBean(name = "resendRequestFactory", enforceOverride = true)
    private HttpComponentsClientHttpRequestFactory transport;

    @Test
    void sendsExactlyOneDevPrefixThroughRealActivationFlow(@Autowired MockMvc mvc,
            @Autowired ApplicationContext context, @Autowired EmailAtivacaoService ativacao,
            @Autowired ApplicationEvents events, @Autowired JsonMapper json) throws Exception {
        assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("dev");
        assertThat(context.getEnvironment().matchesProfiles("dev")).isTrue();
        assertThat(context.getBeansOfType(EmailService.class)).hasSize(1);
        var service = context.getBean(EmailService.class);
        assertThat(service.getClass().getSimpleName()).isEqualTo("EmailDevService");
        assertThat(ReflectionTestUtils.getField(ativacao, "emailService")).isSameAs(service);
        assertThat(context.getBeansOfType(ResendEmailService.class)).isEmpty();

        URI endpoint = URI.create("https://api.resend.com/emails");
        var request = new MockClientHttpRequest(HttpMethod.POST, endpoint);
        request.setResponse(new MockClientHttpResponse(new byte[0], HttpStatus.OK));
        when(transport.createRequest(endpoint, HttpMethod.POST)).thenReturn(request);

        String body = CadastroIntegrationTest.registration("12345678000276", "autorizado@example.org",
                "POLITICA_PRIVACIDADE", "1.0");
        mvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDENTE"));

        verify(transport).createRequest(endpoint, HttpMethod.POST);
        assertThat(request.isExecuted()).isTrue();
        var payload = json.readTree(request.getBodyAsBytes());
        assertThat(payload.get("to").size()).isOne();
        assertThat(payload.at("/to/0").asString()).isEqualTo("autorizado@example.org");
        assertThat(payload.get("subject").asString()).isEqualTo("[DEV] Ative sua conta na AdotE");

        var publicados = events.stream(TokenAtivacaoEmitidoEvent.class).toList();
        assertThat(publicados).hasSize(1);
        var evento = publicados.getFirst();
        String esperado = new ClassPathResource("templates/email/ativacao-conta.html")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("{{nome}}", evento.nome())
                .replace("{{logoUrl}}", "https://example.org/logo.png")
                .replace("{{linkAtivacao}}", "https://example.org/ativar-conta?token=" + evento.tokenOriginal());
        // Não imprimir HTML nem o token se o conteúdo divergir.
        assertThat(esperado.equals(payload.get("html").asString())).isTrue();
    }

    @Test
    void blocksAfterCommitWithoutBreakingRegistrationOrRenewal(@Autowired MockMvc mvc,
            @Autowired JdbcTemplate jdbc, @Autowired ApplicationContext context, CapturedOutput output) throws Exception {
        assertThat(context.getBeansOfType(EmailService.class)).hasSize(1);
        assertThat(context.getBeansOfType(ResendEmailService.class)).isEmpty();
        String body = CadastroIntegrationTest.registration("70B0XZ010UTA84", "fora@example.org",
                "POLITICA_PRIVACIDADE", "1.0");
        mvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDENTE"));
        String sql = """
                SELECT t.token_hash FROM tokens_usuario t JOIN usuarios u ON t.usuario_id = u.id
                WHERE t.finalidade = 'ATIVACAO_CONTA' AND u.email = 'fora@example.org'
                """;
        String hash = jdbc.queryForObject(sql, String.class);
        assertThat(hash).matches("[0-9a-f]{64}");
        assertThat(output.getAll()).contains("Envio bloqueado");
        jdbc.update("""
                UPDATE tokens_usuario SET gerado_em = gerado_em - interval '60 seconds'
                WHERE token_hash = ?
                """, hash);
        mvc.perform(post("/auth/ativacao/reenviar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"fora@example.org\"}"))
                .andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject(sql, String.class)).isNotEqualTo(hash);
        assertThat(jdbc.queryForObject("SELECT status FROM usuarios WHERE email = 'fora@example.org'", String.class))
                .isEqualTo("PENDENTE");
        assertThat(output.getAll().split("Envio bloqueado", -1)).hasSize(3);
        verifyNoInteractions(transport);
    }
}
