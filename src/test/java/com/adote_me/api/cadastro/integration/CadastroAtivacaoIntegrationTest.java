package com.adote_me.api.cadastro.integration;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.service.CadastroService;
import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import com.adote_me.api.usuario.token.GeradorToken;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "adote.email.enabled=true",
        "adote.email.resend.api-key=test-marker",
        "adote.email.resend.from=adote@example.org",
        "adote.email.logo-url=https://example.org/logo.png",
        "adote.frontend.base-url=https://example.org"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@RecordApplicationEvents
class CadastroAtivacaoIntegrationTest {

    private static final String EMAIL = "contato@example.invalid";
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @MockitoBean
    private EmailService sender;

    @Autowired
    private CadastroService cadastro;
    private static final String MAIL = "{\"email\":\"" + EMAIL + "\"}";
    private static final AtomicInteger NEXT_IP = new AtomicInteger();
    private final String ip = "198.51.100." + NEXT_IP.incrementAndGet();
    @Autowired
    private GeradorToken gerador;
    @Autowired
    private ApplicationEvents events;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;

    @Value("${adote.documentos.politica-privacidade.versao-vigente}")
    private String version;

    @AfterEach
    void clear() {
        jdbc.execute("TRUNCATE aceites_usuario, tokens_usuario, usuarios, enderecos_ong, ongs");
    }

    @Test
    void shouldSendSynchronouslyOnlyAfterCommit() {
        var committed = new AtomicBoolean();
        var afterCommit = new AtomicBoolean();
        var caller = Thread.currentThread();
        doAnswer(invocation -> {
            afterCommit.set(committed.get() && Thread.currentThread() == caller);
            return null;
        }).when(sender).enviar(any());

        transactions.executeWithoutResult(status -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    committed.set(true);
                }
            });
            cadastro.cadastrar(request());
            assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).hasSize(1);
            assertCounts(1);
            verifyNoInteractions(sender);
        });

        assertThat(afterCommit).isTrue();
        assertRegistration();
    }

    @Test
    void shouldDiscardPublishedEventOnCallerRollback() {
        transactions.executeWithoutResult(status -> {
            cadastro.cadastrar(request());
            assertCounts(1);
            assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).hasSize(1);
            verifyNoInteractions(sender);
            status.setRollbackOnly();
        });
        assertCounts(0);
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldRollBackOnTokenInsertOrDeferredCommitFailure(boolean deferred) {
        jdbc.execute("""
                CREATE FUNCTION reject_activation_test() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    RAISE EXCEPTION 'controlled_token_failure';
                END;
                $$
                """);
        try {
            jdbc.execute(deferred ? """
                    CREATE CONSTRAINT TRIGGER reject_activation AFTER INSERT ON tokens_usuario
                    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION reject_activation_test()
                    """ : """
                    CREATE TRIGGER reject_activation BEFORE INSERT ON tokens_usuario
                    FOR EACH ROW EXECUTE FUNCTION reject_activation_test()
                    """);
            assertThatThrownBy(() -> cadastro.cadastrar(request()))
                    .hasRootCauseInstanceOf(PSQLException.class)
                    .hasStackTraceContaining("controlled_token_failure");
            assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).hasSize(deferred ? 1 : 0);
            assertCounts(0);
            verifyNoInteractions(sender);
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS reject_activation ON tokens_usuario");
            jdbc.execute("DROP FUNCTION reject_activation_test()");
        }
    }

    @Test
    void shouldPreserveCreatedResponseAndTokenWhenSendingFails() throws Exception {
        doThrow(new EmailEnvioException(EmailEnvioException.Motivo.COMUNICACAO)).when(sender).enviar(any());
        submitAndCheckResponse();
        assertRegistration();
    }

    @Test
    void shouldNotSendAgainForDuplicateRegistration() throws Exception {
        submitAndCheckResponse();
        var before = token();
        mvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(json()))
                .andExpect(status().isConflict());
        assertThat(token()).isEqualTo(before);
        assertRegistration();
    }

    @Test
    void shouldRejectInvalidRegistrationBeforeActivation() throws Exception {
        mvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON)
                        .content(json().replace("52998224725", "52998224724")))
                .andExpect(status().isBadRequest());
        assertCounts(0);
        assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).isEmpty();
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldApplyCooldownFromRegistrationAndRejectOldLinkAfterRenewal(boolean initialFailure) throws Exception {
        if (initialFailure) {
            doThrow(new EmailEnvioException(EmailEnvioException.Motivo.COMUNICACAO))
                    .doNothing().when(sender).enviar(any());
        }
        submitAndCheckResponse();
        var before = token();
        resend();
        assertThat(token()).isEqualTo(before);
        String original = assertRegistration();

        ageToken();
        resend();
        var messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender, times(2)).enviar(messages.capture());
        var published = events.stream(TokenAtivacaoEmitidoEvent.class).toList();
        assertThat(published).hasSize(2);
        String renewed = published.getLast().tokenOriginal();
        assertThat(messages.getValue().html().contains("?token=" + renewed + "\"")).isTrue();
        assertThat(token()).containsEntry("id", before.get("id"))
                .containsEntry("token_hash", gerador.calcularHash(renewed))
                .doesNotContainEntry("token_hash", before.get("token_hash"));
        reject(original);
        activate(renewed).andExpect(status().isNoContent());
    }

    @Test
    void shouldActivateFromCapturedHtmlAndRejectReplay() throws Exception {
        submitAndCheckResponse();
        String original = assertRegistration();
        activate(original).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(jdbc.queryForObject("SELECT status FROM usuarios", String.class)).isEqualTo("ATIVO");
        assertThat(token()).containsEntry("utilizado_em", Timestamp.from(NOW));
        reject(original);
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "invalidated", "unknown", "inactive"})
    void shouldRejectUnavailableLinksWithoutConsumption(String scenario) throws Exception {
        submitAndCheckResponse();
        String original = assertRegistration();
        switch (scenario) {
            case "expired" -> jdbc.update("""
                    UPDATE tokens_usuario SET gerado_em = gerado_em - interval '24 hours',
                        expira_em = expira_em - interval '24 hours'
                    """);
            case "invalidated" -> jdbc.update("UPDATE tokens_usuario SET invalidado_em = gerado_em");
            case "unknown" -> original = "A".repeat(43);
            case "inactive" -> jdbc.update("UPDATE usuarios SET status = 'INATIVO'");
        }
        var before = token();
        reject(original);
        assertThat(token()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ATIVO", "INATIVO", "missing"})
    void shouldHideIneligibleAccounts(String state) throws Exception {
        if (state.equals("missing")) {
            resend();
            assertCounts(0);
            verifyNoInteractions(sender);
            return;
        }
        submitAndCheckResponse();
        jdbc.update("UPDATE usuarios SET status = ?", state);
        ageToken();
        var before = token();
        resend();
        assertThat(token()).isEqualTo(before);
        verify(sender).enviar(any());
    }

    @Test
    void shouldAcceptResendDespiteFailureAfterCommit() throws Exception {
        submitAndCheckResponse();
        ageToken();
        var before = token();
        doThrow(new EmailEnvioException(EmailEnvioException.Motivo.COMUNICACAO)).when(sender).enviar(any());
        resend();
        verify(sender, times(2)).enviar(any());
        assertThat(token()).doesNotContainEntry("token_hash", before.get("token_hash"));
    }

    @Test
    void shouldPreserveEligibleTokenWhenBothOperationsAreLimited() throws Exception {
        submitAndCheckResponse();
        String original = assertRegistration();
        for (int i = 0; i < 5; i++) {
            resend();
        }
        ageToken();
        var before = token();
        send("/reenviar", MAIL).andExpect(status().isTooManyRequests());
        for (int i = 0; i < 10; i++) {
            reject("A".repeat(43));
        }
        activate(original).andExpect(status().isTooManyRequests());
        assertThat(token()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT status FROM usuarios", String.class)).isEqualTo("PENDENTE");
        verify(sender).enviar(any());
    }

    private void ageToken() {
        jdbc.update("""
                UPDATE tokens_usuario SET gerado_em = gerado_em - interval '60 seconds',
                    expira_em = expira_em - interval '60 seconds'
                """);
    }

    private ResultActions send(String suffix, String body) throws Exception {
        return mvc.perform(post("/auth/ativacao" + suffix).contentType(MediaType.APPLICATION_JSON)
                .content(body).with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                }));
    }

    private void resend() throws Exception {
        send("/reenviar", MAIL).andExpect(status().isAccepted())
                .andExpect(content().string("""
                        {"message":"Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."}"""));
    }

    private ResultActions activate(String original) throws Exception {
        return send("", "{\"token\":\"" + original + "\"}");
    }

    private void reject(String original) throws Exception {
        activate(original).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_ATIVACAO_INVALIDO"));
    }

    private void submitAndCheckResponse() throws Exception {
        var result = mvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(json()))
                .andExpect(status().isCreated()).andReturn();
        var body = mapper.readTree(result.getResponse().getContentAsByteArray());
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("ongId", "usuarioId", "status");
        assertThat(body.get("status").asString()).isEqualTo("PENDENTE");
        assertThat(body.get("usuarioId").asLong()).isEqualTo(jdbc.queryForObject("SELECT id FROM usuarios", Long.class));
        assertThat(body.get("ongId").asLong()).isEqualTo(jdbc.queryForObject("SELECT id FROM ongs", Long.class));
    }

    private String assertRegistration() {
        assertCounts(1);
        var user = jdbc.queryForMap("SELECT id, email, status FROM usuarios");
        assertThat(user).containsEntry("email", EMAIL).containsEntry("status", "PENDENTE");
        var published = events.stream(TokenAtivacaoEmitidoEvent.class).toList();
        assertThat(published).hasSize(1);
        var event = published.getFirst();
        assertThat(event.email()).isEqualTo(EMAIL);
        assertThat(event.nome()).isEqualTo("Pessoa Ficticia");
        var messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).enviar(messages.capture());
        var message = messages.getValue();
        assertThat(message.to()).isEqualTo(EMAIL);
        String link = "https://example.org/ativar-conta?token=" + event.tokenOriginal();
        assertThat(message.html().contains("href=\"" + link + "\"")).isTrue();
        var row = token();
        assertThat(row.get("token_hash")).asString().matches("[0-9a-f]{64}");
        assertThat(row).containsEntry("usuario_id", user.get("id"))
                .containsEntry("finalidade", "ATIVACAO_CONTA")
                .containsEntry("token_hash", gerador.calcularHash(event.tokenOriginal()))
                .containsEntry("gerado_em", Timestamp.from(NOW))
                .containsEntry("expira_em", Timestamp.from(NOW.plusSeconds(86400)))
                .containsEntry("tentativas", 0)
                .containsEntry("utilizado_em", null)
                .containsEntry("invalidado_em", null);
        var captured = Pattern.compile("ativar-conta\\?token=([A-Za-z0-9_-]{43})\"").matcher(message.html());
        assertThat(captured.find()).isTrue();
        return captured.group(1);
    }

    private void assertCounts(int expected) {
        for (String table : new String[]{"ongs", "enderecos_ong", "usuarios", "aceites_usuario", "tokens_usuario"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isEqualTo(expected);
        }
    }

    private Map<String, Object> token() {
        return jdbc.queryForMap("SELECT * FROM tokens_usuario");
    }

    private CadastroRequest request() {
        return mapper.readValue(json(), CadastroRequest.class);
    }

    private String json() {
        return CadastroIntegrationTest.registration("70B0XZ010UTA84", "Contato@EXAMPLE.INVALID",
                "POLITICA_PRIVACIDADE", version);
    }
}
