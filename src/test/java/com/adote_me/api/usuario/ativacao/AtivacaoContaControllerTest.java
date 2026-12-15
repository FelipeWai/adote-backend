package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.security.config.SecurityConfig;
import com.adote_me.api.usuario.ativacao.dto.AtivacaoRequest;
import com.adote_me.api.usuario.ativacao.dto.ReenvioAtivacaoRequest;
import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AtivacaoContaController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class AtivacaoContaControllerTest {

    private static final String PATH = "/auth/ativacao";
    private static final String RESEND = PATH + "/reenviar";
    private static final String TOKEN = "aB_-" + "X".repeat(39);
    private static final String EMAIL = "Contato@example.org";
    private static final String BODY = "{\"token\":\"" + TOKEN + "\"}";
    private static final String MAIL = "{\"email\":\"" + EMAIL + "\"}";

    private final AtomicInteger forwarded = new AtomicInteger();

    @Autowired MockMvc mvc;
    @MockitoBean AtivacaoContaService ativacao;
    @MockitoBean ReenvioAtivacaoService reenvio;

    private ResultActions send(String path, String body, String ip) throws Exception {
        String spoofed = "203.0.113." + forwarded.incrementAndGet();
        return mvc.perform(post(path).contentType("application/json").content(body)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .header("X-Forwarded-For", spoofed)
                .header("Forwarded", "for=" + spoofed)
                .header("X-Real-IP", spoofed));
    }

    @Test
    void emptyCorsPolicyRejectsCrossOriginRequestsBeforeDelegation() throws Exception {
        mvc.perform(options(PATH).header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(post(PATH).header("Origin", "https://app.example.org")
                        .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        verifyNoInteractions(ativacao, reenvio);
    }

    @Test
    void delegatesUnchangedAndRedacts() throws Exception {
        send(PATH, BODY, "192.0.2.1").andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(ativacao).ativar(TOKEN);
        send(RESEND, MAIL, "192.0.2.1").andExpect(status().isAccepted())
                .andExpect(content().string(not(containsString(EMAIL))))
                .andExpect(jsonPath("$.message").value(
                        "Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."));
        verify(reenvio).reenviar(EMAIL);
        assertThat(new AtivacaoRequest(TOKEN).toString()).doesNotContain(TOKEN);
        assertThat(new ReenvioAtivacaoRequest(EMAIL).toString()).doesNotContain(EMAIL);
    }

    @Test
    void hidesBusinessFailure() throws Exception {
        doThrow(new TokenAtivacaoInvalidoException()).when(ativacao).ativar(TOKEN);
        send(PATH, BODY, "192.0.2.2").andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString(TOKEN))))
                .andExpect(content().json("""
                        {"type":"about:blank","title":"Bad Request","status":400,
                         "detail":"O link de ativação é inválido ou não está mais disponível.",
                         "instance":"/auth/ativacao","code":"TOKEN_ATIVACAO_INVALIDO"}
                        """));
    }

    @Test
    void doesNotMaskUnexpectedPersistenceFailureAsAccepted() throws Exception {
        doThrow(new DataIntegrityViolationException(EMAIL)).when(reenvio).reenviar(EMAIL);
        send(RESEND, MAIL, "192.0.2.7").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERRO_INTERNO"))
                .andExpect(content().string(not(containsString(EMAIL))))
                .andExpect(content().string(not(containsString("DataIntegrityViolationException"))));
    }

    @Test
    void rejectsStructuralErrorsWithoutDelegation() throws Exception {
        for (String body : new String[]{"{}", "{\"token\":null}", "{\"token\":\"\"}", BODY.replace(TOKEN, "a"),
                BODY.replace("_", "+"), BODY.replace("_", " "), BODY.replace("_", "__")}) {
            invalid(PATH, body);
        }
        for (String body : new String[]{"{}", "{\"email\":null}", MAIL.replace(EMAIL, "bad"),
                MAIL.replace(EMAIL, "a@" + "abc.".repeat(64) + "org")}) {
            invalid(RESEND, body);
        }
        verifyNoInteractions(ativacao, reenvio);
    }

    private void invalid(String path, String body) throws Exception {
        send(path, body, "192.0.2.3").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.errors[0].field").exists())
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {PATH, RESEND})
    void checksTransportAndSecurity(String path) throws Exception {
        send(path, BODY.substring(0, BODY.length() - 1), "192.0.2.4").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"))
                .andExpect(content().string(not(containsString(TOKEN))));
        mvc.perform(post(path).contentType("text/plain").content(TOKEN)).andExpect(status().isUnsupportedMediaType());
        mvc.perform(post(path).contentType("application/json").accept("text/plain").content(BODY))
                .andExpect(status().isNotAcceptable());
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(put(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path + "/extra")).andExpect(status().isUnauthorized());
        verifyNoInteractions(ativacao, reenvio);
    }

    @Test
    void limitsByPeerAndOperationBeforeCallingServices() throws Exception {
        String ip = "192.0.2.5";
        for (int i = 0; i < 10; i++) {
            send(PATH, BODY, ip).andExpect(status().isNoContent());
        }
        for (int i = 0; i < 5; i++) {
            send(RESEND, MAIL, ip).andExpect(status().isAccepted());
        }
        for (String path : new String[]{PATH, RESEND}) {
            var blocked = send(path, path.equals(PATH) ? BODY : MAIL, ip)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.status").value(429))
                    .andExpect(jsonPath("$.title").value("Too Many Requests"))
                    .andExpect(content().string(not(containsString(EMAIL))))
                    .andExpect(content().string(not(containsString(TOKEN))))
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.instance").value(path))
                    .andExpect(jsonPath("$.code").value("LIMITE_REQUISICOES_EXCEDIDO"))
                    .andReturn().getResponse();
            assertThat(Long.parseLong(blocked.getHeader("Retry-After")))
                    .isBetween(1L, path.equals(PATH) ? 60L : 600L);
        }
        send(PATH, BODY, "192.0.2.6").andExpect(status().isNoContent());
        verify(ativacao, times(11)).ativar(TOKEN);
        verify(reenvio, times(5)).reenviar(EMAIL);
    }
}
