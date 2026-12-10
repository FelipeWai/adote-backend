package com.adote_me.api.cadastro;

import com.adote_me.api.cadastro.dto.AceiteCadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import com.adote_me.api.cadastro.dto.EnderecoCadastroRequest;
import com.adote_me.api.cadastro.dto.OngCadastroRequest;
import com.adote_me.api.cadastro.dto.ResponsavelCadastroRequest;
import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
import com.adote_me.api.cadastro.exception.CnpjJaCadastradoException;
import com.adote_me.api.cadastro.exception.EmailJaCadastradoException;
import com.adote_me.api.cadastro.service.CadastroService;
import com.adote_me.api.security.config.SecurityConfig;
import com.adote_me.api.shared.exception.DadosInvalidosException;
import com.adote_me.api.shared.validation.ValidationConfig;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static com.adote_me.api.usuario.enums.TipoDocumento.POLITICA_PRIVACIDADE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CadastroController.class)
@Import({SecurityConfig.class, ValidationConfig.class})
@ActiveProfiles("test")
class CadastroControllerTest {

    private static final String VALID_JSON = """
            {
              "ong": {"nome": "Abrigo Fictício", "cnpj": "70B0XZ010UTA84", "telefone": "11900000000"},
              "endereco": {"cep": "01001000", "logradouro": "Rua de Teste", "numero": "10",
                           "complemento": "Sala 2", "bairro": "Centro", "cidade": "São Paulo", "uf": "SP"},
              "responsavel": {"nome": "Pessoa Fictícia", "cpf": "52998224725",
                              "email": "contato@example.invalid", "senha": "senha-ficticia"},
              "aceites": [{"tipoDocumento": "POLITICA_PRIVACIDADE", "versaoDocumento": "1.0"}]
            }
            """;

    private static final CadastroRequest VALID_REQUEST = new CadastroRequest(
            new OngCadastroRequest("Abrigo Fictício", "70B0XZ010UTA84", "11900000000"),
            new EnderecoCadastroRequest("01001000", "Rua de Teste", "10", "Sala 2", "Centro", "São Paulo", "SP"),
            new ResponsavelCadastroRequest("Pessoa Fictícia", "52998224725", "contato@example.invalid", "senha-ficticia"),
            List.of(new AceiteCadastroRequest(POLITICA_PRIVACIDADE, "1.0"))
    );

    private static final String VALIDATION_DETAIL = "Um ou mais campos da requisição são inválidos.";
    private static final String INTERNAL_DETAIL = "Ocorreu um erro interno. Tente novamente mais tarde.";
    private static final String UNREADABLE_DETAIL = "O corpo da requisição é inválido ou está malformado.";
    private static final String CNPJ_DETAIL = "CNPJ já cadastrado no sistema.";
    private static final String EMAIL_DETAIL = "E-mail já cadastrado no sistema.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Validator validator;

    @MockitoBean
    private CadastroService cadastroService;

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"application/json", "*/*", "application/json, application/problem+json"})
    void shouldCreateRegistrationWithoutAuthenticationOrCsrfToken(String accept) throws Exception {
        when(cadastroService.cadastrar(VALID_REQUEST)).thenReturn(new CadastroResponse(101L, 202L, PENDENTE));

        var request = post("/ongs").contentType(MediaType.APPLICATION_JSON).content(VALID_JSON);
        if (accept != null) {
            request.header(HttpHeaders.ACCEPT, accept);
        }

        mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$", aMapWithSize(3)))
                .andExpect(jsonPath("$.ongId").value(101))
                .andExpect(jsonPath("$.usuarioId").value(202))
                .andExpect(jsonPath("$.status").value("PENDENTE"));

        verify(cadastroService).cadastrar(VALID_REQUEST);
        verifyNoMoreInteractions(cadastroService);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRequests")
    void shouldRejectInvalidFieldsBeforeCallingService(String scenario, String json, String rejectedValue,
                                                       List<String> fields) throws Exception {
        ResultActions result = expectValidationProblem(submit(json), fields);

        if (rejectedValue != null) {
            result.andExpect(content().string(not(containsString(rejectedValue))));
        }
        result.andExpect(content().string(not(containsString("cep-invalido"))));
        verifyNoInteractions(cadastroService);
    }

    private static Stream<Arguments> invalidRequests() {
        return Stream.of(
                arguments("missing name", VALID_JSON.replace("\"nome\": \"Abrigo Fictício\", ", ""), null,
                        List.of("ong.nome")),
                arguments("missing required objects", "{\"aceites\": [{\"tipoDocumento\": \"POLITICA_PRIVACIDADE\", \"versaoDocumento\": \"1.0\"}]}",
                        null, List.of("ong", "endereco", "responsavel")),
                arguments("invalid CPF", VALID_JSON.replace("52998224725", "52998224724"), "52998224724",
                        List.of("responsavel.cpf")),
                arguments("invalid CNPJ", VALID_JSON.replace("70B0XZ010UTA84", "70B0XZ010UTA83"), "70B0XZ010UTA83",
                        List.of("ong.cnpj")),
                arguments("invalid email", VALID_JSON.replace("contato@example.invalid", "email-invalido"), "email-invalido",
                        List.of("responsavel.email")),
                arguments("short password", VALID_JSON.replace("senha-ficticia", "pw!"), "pw!",
                        List.of("responsavel.senha")),
                arguments("invalid CEP", VALID_JSON.replace("01001000", "cep-invalido"), "cep-invalido",
                        List.of("endereco.cep")),
                arguments("invalid UF", VALID_JSON.replace("\"SP\"", "\"UF_INVALIDA\""), "UF_INVALIDA",
                        List.of("endereco.uf")),
                arguments("empty acceptances", VALID_JSON.replace(
                        "[{\"tipoDocumento\": \"POLITICA_PRIVACIDADE\", \"versaoDocumento\": \"1.0\"}]", "[]"),
                        null, List.of("aceites")),
                arguments("missing acceptances", VALID_JSON.replaceFirst(",\\s*\"aceites\"[^\\n]+", ""),
                        null, List.of("aceites")),
                arguments("null acceptance", VALID_JSON.replace(
                        "[{\"tipoDocumento\": \"POLITICA_PRIVACIDADE\", \"versaoDocumento\": \"1.0\"}]", "[null]"),
                        null, List.of("aceites[0]")),
                arguments("multiple invalid fields", VALID_JSON.replace("contato@example.invalid", "email-invalido")
                        .replace("01001000", "cep-invalido"), "email-invalido",
                        List.of("responsavel.email", "endereco.cep"))
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"pt-BR", "en"})
    void shouldKeepValidationMessagesInBrazilianPortuguese(String language) throws Exception {
        String json = VALID_JSON.replace("\"nome\": \"Abrigo Fictício\", ", "");
        var request = post("/ongs").contentType(MediaType.APPLICATION_JSON).content(json);
        if (language != null) {
            request.header(HttpHeaders.ACCEPT_LANGUAGE, language);
        }

        expectValidationProblem(mockMvc.perform(request), List.of("ong.nome"))
                .andExpect(jsonPath("$.errors[0].message").value("não deve estar em branco"));
        verifyNoInteractions(cadastroService);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unreadableRequests")
    void shouldRejectUnreadableRequestsWithoutJacksonDetails(String scenario, String json) throws Exception {
        expectProblem(submit(json), HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", UNREADABLE_DETAIL, false);
        verifyNoInteractions(cadastroService);
    }

    private static Stream<Arguments> unreadableRequests() {
        return Stream.of(
                arguments("malformed JSON", "{\"ong\":"),
                arguments("missing body", ""),
                arguments("invalid document enum", VALID_JSON.replace("POLITICA_PRIVACIDADE", "DOCUMENTO_DESCONHECIDO")),
                arguments("object supplied as array", "{\"ong\":[]}")
        );
    }

    @ParameterizedTest
    @MethodSource("serviceFailures")
    void shouldExposeOnlyThePublicProblemForServiceFailures(RuntimeException failure, HttpStatus httpStatus,
                                                           String code, String detail) throws Exception {
        when(cadastroService.cadastrar(any())).thenThrow(failure);

        expectProblem(submit(VALID_JSON), httpStatus, code, detail, false);
    }

    private static Stream<Arguments> serviceFailures() {
        String acceptanceDetail = "É necessário aceitar a política de privacidade.";
        return Stream.of(
                arguments(new CnpjJaCadastradoException("internal CNPJ"), HttpStatus.CONFLICT,
                        "CNPJ_JA_CADASTRADO", CNPJ_DETAIL),
                arguments(new EmailJaCadastradoException("internal email"), HttpStatus.CONFLICT,
                        "EMAIL_JA_CADASTRADO", EMAIL_DETAIL),
                arguments(new AceiteInvalidoException(acceptanceDetail), HttpStatus.BAD_REQUEST,
                        "ACEITE_INVALIDO", acceptanceDetail),
                arguments(integrityFailure("uq_ongs_cnpj"), HttpStatus.CONFLICT, "CNPJ_JA_CADASTRADO", CNPJ_DETAIL),
                arguments(integrityFailure("uq_usuarios_email"), HttpStatus.CONFLICT, "EMAIL_JA_CADASTRADO", EMAIL_DETAIL),
                arguments(integrityFailure("uq_desconhecida"), HttpStatus.INTERNAL_SERVER_ERROR,
                        "ERRO_INTERNO", INTERNAL_DETAIL)
        );
    }

    @Test
    void shouldReturnFieldErrorsFromProgrammaticValidation() throws Exception {
        var invalid = new CadastroRequest(
                VALID_REQUEST.ong(),
                VALID_REQUEST.endereco(),
                new ResponsavelCadastroRequest("Pessoa Fictícia", "52998224725", "email-rejeitado", "senha-ficticia"),
                VALID_REQUEST.aceites()
        );
        String expectedMessage = "deve ser um endereço de e-mail bem formado";
        Set<ConstraintViolation<CadastroRequest>> violations;
        var previousLocale = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.ENGLISH);
            violations = validator.validate(invalid);
        } finally {
            LocaleContextHolder.setLocaleContext(previousLocale);
        }
        assertThat(violations).extracting(ConstraintViolation::getMessage).containsExactly(expectedMessage);
        when(cadastroService.cadastrar(any())).thenThrow(new DadosInvalidosException(violations));

        expectValidationProblem(submit(VALID_JSON), List.of("responsavel.email"))
                .andExpect(jsonPath("$.errors[0].message").value(expectedMessage))
                .andExpect(content().string(not(containsString("email-rejeitado"))));
    }

    @Test
    void shouldRejectUnsupportedContentTypeAndPreserveSupportedTypesHeader() throws Exception {
        ResultActions result = mockMvc.perform(post("/ongs").contentType(MediaType.TEXT_PLAIN).content(VALID_JSON));

        expectProblem(result, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "TIPO_CONTEUDO_NAO_SUPORTADO",
                "O tipo de conteúdo da requisição não é suportado.", false)
                .andExpect(header().string(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE));
        verifyNoInteractions(cadastroService);
    }

    @Test
    void shouldHideExceptionClassSqlStackTraceAndSensitiveValues() throws Exception {
        String sensitiveDetail = "SELECT senha_hash FROM usuarios WHERE email='privado@example.invalid'";
        when(cadastroService.cadastrar(any())).thenThrow(new IllegalStateException(sensitiveDetail));

        expectProblem(submit(VALID_JSON), HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", INTERNAL_DETAIL, false)
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("SELECT"))))
                .andExpect(content().string(not(containsString("privado@example.invalid"))))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    void shouldRejectAnonymousAccessToProtectedRoute() throws Exception {
        mockMvc.perform(get("/ongs"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Basic")));

        verifyNoInteractions(cadastroService);
    }

    @Test
    void shouldReturnForbiddenWhenAccessIsDeniedToAuthenticatedUser() throws Exception {
        when(cadastroService.cadastrar(any())).thenThrow(new AccessDeniedException("denied"));

        mockMvc.perform(post("/ongs").with(user("test-user"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JSON))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @MethodSource("mvcSecurityFailures")
    void shouldLetSecurityFiltersHandleMvcSecurityExceptions(RuntimeException failure) throws Exception {
        when(cadastroService.cadastrar(any())).thenThrow(failure);

        submit(VALID_JSON)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Basic")));
    }

    private static Stream<RuntimeException> mvcSecurityFailures() {
        return Stream.of(
                new AccessDeniedException("anonymous access denied"),
                new BadCredentialsException("invalid credentials"),
                new IllegalStateException(new AccessDeniedException("nested access denied")),
                new IllegalStateException(new BadCredentialsException("nested invalid credentials"))
        );
    }

    @ParameterizedTest
    @MethodSource("nativeStatusFailures")
    void shouldPreserveNativeSpringHttpStatus(RuntimeException failure, int expectedStatus) throws Exception {
        when(cadastroService.cadastrar(any())).thenThrow(failure);

        submit(VALID_JSON).andExpect(status().is(expectedStatus));
    }

    private static Stream<Arguments> nativeStatusFailures() {
        return Stream.of(
                arguments(new ResponseStatusException(HttpStatus.GONE), 410),
                arguments(new IllegalStateException(new ResponseStatusException(HttpStatus.GONE)), 410),
                arguments(new AnnotatedNotFoundException(), 404)
        );
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    private static class AnnotatedNotFoundException extends RuntimeException {
    }

    @Test
    void shouldRejectXmlResponseBeforeCallingService() throws Exception {
        mockMvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_XML).content(VALID_JSON))
                .andExpect(status().isNotAcceptable());

        verifyNoInteractions(cadastroService);
    }

    @Test
    void shouldRejectProblemJsonAsTheOnlyAcceptedSuccessFormat() throws Exception {
        mockMvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_PROBLEM_JSON).content(VALID_JSON))
                .andExpect(status().isNotAcceptable());

        verifyNoInteractions(cadastroService);
    }

    @Test
    void shouldIncludeTypeAndInstanceInTheProblemDetailContract() throws Exception {
        when(cadastroService.cadastrar(any())).thenThrow(new CnpjJaCadastradoException("duplicate"));

        var request = mockMvc.perform(post("/ongs?token=valor-ficticio")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                .content(VALID_JSON));
        var result = expectProblem(request, HttpStatus.CONFLICT, "CNPJ_JA_CADASTRADO", CNPJ_DETAIL, false)
                .andReturn();

        assertAll(
                () -> jsonPath("$.type").value("about:blank").match(result),
                () -> jsonPath("$.instance").value("/ongs").match(result)
        );
    }

    private ResultActions submit(String json) throws Exception {
        return mockMvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static ResultActions expectValidationProblem(ResultActions result, List<String> fields) throws Exception {
        return expectProblem(result, HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", VALIDATION_DETAIL, true)
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder(fields.toArray(String[]::new))))
                .andExpect(jsonPath("$.errors[*].message", everyItem(not(emptyOrNullString()))))
                .andExpect(jsonPath("$.errors[*].rejectedValue").isEmpty());
    }

    private static ResultActions expectProblem(ResultActions result, HttpStatus status, String code, String detail,
                                               boolean hasErrors) throws Exception {
        return result.andExpect(status().is(status.value()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$", not(hasKey("properties"))))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value(status.getReasonPhrase()))
                .andExpect(jsonPath("$.status").value(status.value()))
                .andExpect(jsonPath("$.detail").value(detail))
                .andExpect(jsonPath("$.instance").value("/ongs"))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(hasErrors ? jsonPath("$.errors").isArray() : jsonPath("$.errors").doesNotExist());
    }

    private static DataIntegrityViolationException integrityFailure(String constraint) {
        var cause = new ConstraintViolationException("Hibernate error", new SQLException("SQL error", "23505"), constraint);
        return new DataIntegrityViolationException("Spring data access error", cause);
    }
}
