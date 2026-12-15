package com.adote_me.api.security.config;

import com.adote_me.api.usuario.ativacao.AtivacaoContaController;
import com.adote_me.api.usuario.ativacao.AtivacaoContaService;
import com.adote_me.api.usuario.ativacao.ReenvioAtivacaoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.CorsFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpHeaders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AtivacaoContaController.class, properties = {
        "CORS_ALLOWED_ORIGINS=http://localhost:5173, https://app.example.org",
        "adote.email.enabled=false", "adote.limites.ativacao=1", "adote.limites.reenvio=1"
})
@Import(SecurityConfig.class)
@ActiveProfiles("dev")
class CorsSecurityTest {

    private static final String VITE = "http://localhost:5173";
    private static final String OTHER = "https://app.example.org";
    private static final String DENIED = "https://fora.example.org";
    private static final String PATH = "/auth/ativacao";
    private static final String RESEND = PATH + "/reenviar";
    private static final String MAIL = "{\"email\":\"dev@example.org\"}";

    @Autowired MockMvc mvc;
    @MockitoBean AtivacaoContaService ativacao;
    @MockitoBean ReenvioAtivacaoService reenvio;

    @Test
    void appliesCorsBeforeLimitingAndAuthentication(@Autowired SecurityFilterChain chain) {
        assertThat(chain.getFilters()).extracting(filter -> filter.getClass().getSimpleName())
                .containsSubsequence(CorsFilter.class.getSimpleName(), FiltroLimiteAtivacao.class.getSimpleName(),
                        BasicAuthenticationFilter.class.getSimpleName(), AuthorizationFilter.class.getSimpleName());
    }

    @ParameterizedTest
    @ValueSource(strings = {PATH, RESEND})
    void preflightsDoNotConsumeQuotaAndBlockedResponsesRemainReadable(String path) throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(options(path).header(ORIGIN, VITE)
                            .header(ACCESS_CONTROL_REQUEST_METHOD, "POST")
                            .header(ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type, accept"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, VITE))
                    .andExpect(header().string(ACCESS_CONTROL_ALLOW_METHODS, containsString("POST")))
                    .andExpect(header().string(ACCESS_CONTROL_MAX_AGE, "3600"))
                    .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }
        verifyNoInteractions(ativacao, reenvio);
        String body = path.equals(PATH) ? "{\"token\":\"" + "A".repeat(43) + "\"}" : MAIL;
        mvc.perform(post(path).header(ORIGIN, VITE).contentType("application/json").content(body))
                .andExpect(status().is(path.equals(PATH) ? 204 : 202))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, VITE))
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_CREDENTIALS));
        mvc.perform(post(path).header(ORIGIN, OTHER).contentType("application/json").content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, OTHER))
                .andExpect(header().string(ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Retry-After")))
                .andExpect(header().string(ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Location")))
                .andExpect(header().exists(RETRY_AFTER))
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .andExpect(jsonPath("$.code").value("LIMITE_REQUISICOES_EXCEDIDO"));
        if (path.equals(PATH)) {
            verify(ativacao).ativar("A".repeat(43));
        } else {
            verify(reenvio).reenviar("dev@example.org");
        }
    }

    @Test
    void deniesUnknownOriginAndUnsupportedHeaderBeforeBusinessLogic() throws Exception {
        mvc.perform(options(RESEND).header(ORIGIN, DENIED).header(ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_ORIGIN));
        mvc.perform(options(RESEND).header(ORIGIN, VITE).header(ACCESS_CONTROL_REQUEST_METHOD, "HEAD"))
                .andExpect(status().isForbidden());
        mvc.perform(options(RESEND).header(ORIGIN, VITE).header(ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(ACCESS_CONTROL_REQUEST_HEADERS, "X-Unknown"))
                .andExpect(status().isForbidden());
        mvc.perform(post(RESEND).header(ORIGIN, DENIED).contentType("application/json").content(MAIL))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_ORIGIN));
        verifyNoInteractions(ativacao, reenvio);
    }

    @Test
    void preservesValidationAndProtectedRoutes() throws Exception {
        mvc.perform(post(PATH).header(ORIGIN, VITE).contentType("application/json").content("{}")
                        .with(request -> {
                            request.setRemoteAddr("192.0.2.2");
                            return request;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, VITE))
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .andExpect(jsonPath("$.code").value("DADOS_INVALIDOS"));
        mvc.perform(options("/privada").header(ORIGIN, VITE).header(ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk());
        mvc.perform(get("/privada").header(ORIGIN, VITE))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, VITE));
        mvc.perform(options("/privada")).andExpect(status().isUnauthorized());
        verifyNoInteractions(ativacao, reenvio);
    }

    @Test
    void acceptsClientsWithoutOrigin() throws Exception {
        mvc.perform(post(RESEND).contentType("application/json").content(MAIL)
                        .with(request -> {
                            request.setRemoteAddr("192.0.2.3");
                            return request;
                        }))
                .andExpect(status().isAccepted())
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_ORIGIN));
        verify(reenvio).reenviar("dev@example.org");
    }
}
