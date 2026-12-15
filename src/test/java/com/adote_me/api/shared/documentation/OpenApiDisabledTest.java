package com.adote_me.api.shared.documentation;

import com.adote_me.api.cadastro.service.CadastroService;
import com.adote_me.api.usuario.ativacao.AtivacaoContaService;
import com.adote_me.api.usuario.ativacao.ReenvioAtivacaoService;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties =
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDisabledTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CadastroService cadastroService;

    @MockitoBean
    private TokenUsuarioService tokenUsuarioService;

    @MockitoBean
    private AtivacaoContaService ativacaoContaService;

    @MockitoBean
    private ReenvioAtivacaoService reenvioAtivacaoService;

    @ParameterizedTest
    @ValueSource(strings = {
            "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config",
            "/swagger-ui.html", "/swagger-ui/index.html"
    })
    void keepsDocumentationRoutesProtectedAndUnmappedOutsideDev(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).with(user("test-user"))).andExpect(status().isNotFound());
    }
}
