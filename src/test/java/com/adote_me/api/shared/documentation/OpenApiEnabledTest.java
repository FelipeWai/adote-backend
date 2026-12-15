package com.adote_me.api.shared.documentation;

import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import com.adote_me.api.cadastro.service.CadastroService;
import com.adote_me.api.cadastro.validation.AceiteValidator;
import com.adote_me.api.usuario.ativacao.AtivacaoContaService;
import com.adote_me.api.usuario.ativacao.ReenvioAtivacaoService;
import com.adote_me.api.usuario.enums.StatusUsuario;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "adote.email.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "adote.documentos.politica-privacidade.versao-vigente=2.7"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class OpenApiEnabledTest {

    private static final String PROBLEM_MEDIA_TYPE = "application/problem+json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private AceiteValidator aceiteValidator;

    @MockitoBean
    private CadastroService cadastroService;

    @MockitoBean
    private TokenUsuarioService tokenUsuarioService;

    @MockitoBean
    private AtivacaoContaService ativacaoContaService;

    @MockitoBean
    private ReenvioAtivacaoService reenvioAtivacaoService;

    @Test
    void servesSwaggerUiAndBothSpecificationsInDev() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("swagger-ui-bundle.js")));
        mvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        mvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/ongs:")));
        assertThat(loadOpenApi().at("/info/title").asString()).isEqualTo("AdotE API");

        mvc.perform(get("/ongs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/rota-interna")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs/inexistente")).andExpect(status().isUnauthorized());
        mvc.perform(post("/v3/api-docs")).andExpect(status().isUnauthorized());
    }

    @Test
    void documentsActivationAndResend() throws Exception {
        var spec = loadOpenApi();
        for (String suffix : List.of("", "~1reenviar")) {
            var path = spec.at("/paths/~1auth~1ativacao" + suffix);
            assertThat(path.propertyNames()).containsExactly("post");
            var responses = path.at("/post/responses");
            assertThat(responses.propertyNames()).containsExactlyInAnyOrder(
                    suffix.isEmpty() ? "204" : "202", "400", "406", "415", "429", "500");
            assertThat(responses.at("/429/headers/Retry-After/schema/type").asString()).isEqualTo("integer");
            assertThat(responses.at("/429/content/application~1problem+json/schema/$ref").asString())
                    .endsWith("/AdoteProblem");
            assertThat(path.at("/post/requestBody/content/application~1json/schema/$ref").asString())
                    .endsWith(suffix.isEmpty() ? "/AtivacaoRequest" : "/ReenvioAtivacaoRequest");
        }
        assertThat(spec.at("/paths/~1auth~1ativacao/post/responses/204").has("content")).isFalse();
    }

    @Test
    void documentsRegistrationWithItsRealDtos() throws Exception {
        var spec = loadOpenApi();
        assertThat(spec.path("paths").propertyNames())
                .containsExactlyInAnyOrder("/ongs", "/auth/ativacao", "/auth/ativacao/reenviar");
        assertThat(spec.at("/paths/~1ongs").propertyNames()).containsExactly("post");
        var operation = spec.at("/paths/~1ongs/post");
        assertThat(operation.path("summary").asString()).isEqualTo("Cadastrar uma ONG");
        assertThat(operation.at("/tags/0").asString()).isEqualTo("ONGs");
        assertThat(operation.path("security").isEmpty()).isTrue();
        assertThat(spec.path("security").isEmpty()).isTrue();
        assertThat(spec.at("/components/securitySchemes").isEmpty()).isTrue();
        assertThat(operation.at("/requestBody/required").asBoolean()).isTrue();
        assertThat(operation.at("/requestBody/content/application~1json/schema/$ref").asString())
                .isEqualTo("#/components/schemas/CadastroRequest");
        assertThat(spec.at("/components/schemas/CadastroRequest/required").values())
                .extracting(JsonNode::asString).containsExactlyInAnyOrder("ong", "endereco", "responsavel", "aceites");
        var password = spec.at("/components/schemas/ResponsavelCadastroRequest/properties/senha");
        assertThat(password.path("format").asString()).isEqualTo("password");
        assertThat(password.path("writeOnly").asBoolean()).isTrue();
        assertThat(password.path("minLength").asInt()).isEqualTo(8);
        assertThat(password.path("maxLength").asInt()).isEqualTo(128);
        assertThat(spec.at("/components/schemas/OngCadastroRequest/properties/cnpj/description").asString())
                .contains("numérico ou alfanumérico");
        assertThat(spec.at("/components/schemas/AceiteCadastroRequest/properties/tipoDocumento/enum").values())
                .extracting(JsonNode::asString).containsExactly("POLITICA_PRIVACIDADE");
        assertThat(spec.at("/components/schemas").propertyNames())
                .doesNotContain("Ong", "EnderecoOng", "Usuario", "AceiteUsuario", "ProblemDetail");

        var created = operation.at("/responses/201");
        assertThat(created.path("headers").isEmpty()).isTrue();
        assertThat(created.path("content").propertyNames()).containsExactly("application/json");
        assertThat(created.at("/content/application~1json/schema/$ref").asString())
                .isEqualTo("#/components/schemas/CadastroResponse");
        assertThat(spec.at("/components/schemas/CadastroResponse/properties").propertyNames())
                .containsExactlyInAnyOrder("ongId", "usuarioId", "status");
        assertThat(spec.at("/components/schemas/CadastroResponse/properties/status/enum").values())
                .extracting(JsonNode::asString).containsExactly("PENDENTE");
    }

    @Test
    void documentsSharedProblemDetailsAndNamedErrorExamples() throws Exception {
        var spec = loadOpenApi();
        var responses = spec.at("/paths/~1ongs/post/responses");
        assertThat(responses.propertyNames()).containsExactlyInAnyOrder("201", "400", "406", "409", "415", "500");
        var problem = spec.at("/components/schemas/AdoteProblem");
        assertThat(problem.path("properties").propertyNames())
                .containsExactlyInAnyOrder("type", "title", "status", "detail", "instance", "code", "errors");
        assertThat(problem.path("required").values()).extracting(JsonNode::asString)
                .containsExactlyInAnyOrder("type", "title", "status", "detail", "instance", "code");
        assertThat(problem.at("/properties/errors/items/$ref").asString()).isEqualTo("#/components/schemas/ErroCampo");
        for (String status : List.of("400", "409", "415", "500")) {
            var response = responses.path(status).path("content");
            assertThat(response.propertyNames()).containsExactly(PROBLEM_MEDIA_TYPE);
            assertThat(response.path(PROBLEM_MEDIA_TYPE).at("/schema/$ref").asString())
                    .isEqualTo("#/components/schemas/AdoteProblem");
            response.path(PROBLEM_MEDIA_TYPE).path("examples").forEachEntry((code, example) -> {
                var value = example.path("value");
                assertThat(value.path("code").asString()).isEqualTo(code);
                assertThat(value.path("status").asString()).isEqualTo(status);
                assertThat(value.path("instance").asString()).isEqualTo("/ongs");
            });
        }
        assertThat(responses.at("/400/content/application~1problem+json/examples").propertyNames())
                .containsExactlyInAnyOrder("DADOS_INVALIDOS", "REQUISICAO_INVALIDA", "ACEITE_INVALIDO");
        assertThat(responses.at("/400/content/application~1problem+json/examples/DADOS_INVALIDOS/value/errors/0/field")
                .asString()).isEqualTo("responsavel.email");
        assertThat(responses.at("/409/content/application~1problem+json/examples").propertyNames())
                .containsExactlyInAnyOrder("CNPJ_JA_CADASTRADO", "EMAIL_JA_CADASTRADO");
        assertThat(responses.at("/415/content/application~1problem+json/examples").propertyNames())
                .containsExactly("TIPO_CONTEUDO_NAO_SUPORTADO");
        assertThat(responses.at("/500/content/application~1problem+json/examples").propertyNames())
                .containsExactly("ERRO_INTERNO");
        assertThat(responses.at("/406/content").isEmpty()).isTrue();
    }

    @Test
    void generatedExampleUsesTheConfiguredVersionAndWorksWithJsonAccept() throws Exception {
        var example = loadOpenApi().at(
                "/paths/~1ongs/post/requestBody/content/application~1json/examples/cadastroValido/value");
        var request = json.treeToValue(example, CadastroRequest.class);
        assertThat(example.at("/aceites/0/versaoDocumento").asString()).isEqualTo("2.7");
        aceiteValidator.validate(request.aceites());
        when(cadastroService.cadastrar(any())).thenReturn(new CadastroResponse(1L, 1L, StatusUsuario.PENDENTE));

        mvc.perform(post("/ongs").contentType(APPLICATION_JSON).accept(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(example)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON));
        verify(cadastroService).cadastrar(request);

        mvc.perform(post("/ongs").contentType(APPLICATION_JSON).accept(APPLICATION_PROBLEM_JSON)
                        .content(json.writeValueAsBytes(example)))
                .andExpect(status().isNotAcceptable());
    }

    private JsonNode loadOpenApi() throws Exception {
        var response = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }
}
