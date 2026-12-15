package com.adote_me.api.cadastro.integration;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.cadastro.exception.CnpjJaCadastradoException;
import com.adote_me.api.cadastro.exception.EmailJaCadastradoException;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.exception.CodigoErro;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static com.adote_me.api.shared.exception.CodigoErro.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "adote.email.enabled=false")
@RecordApplicationEvents
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Execution(ExecutionMode.SAME_THREAD)
class CadastroIntegrationTest {

    private static final String CNPJ = "70B0XZ010UTA84";
    private static final String OTHER_CNPJ = "12345678000276";
    private static final String EMAIL = "contato@example.invalid";
    private static final String OTHER_EMAIL = "outro@example.invalid";
    private static final String PASSWORD = "  senha-ficticia  ";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private ObjectProvider<EmailService> senders;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${adote.documentos.politica-privacidade.versao-vigente}")
    private String currentVersion;

    @AfterEach
    void clearRegistrations() {
        // This MVC context owns its PostgreSQL container through @ServiceConnection.
        // Truncating the related tables together preserves Flyway history and identity sequences.
        jdbc.execute("TRUNCATE aceites_usuario, tokens_usuario, usuarios, enderecos_ong, ongs");
    }

    @Test
    void shouldRenewWithoutEmailInfrastructure() throws Exception {
        status().isCreated().match(submit(registration(CNPJ, EMAIL)));
        jdbc.update("UPDATE tokens_usuario SET gerado_em = gerado_em - interval '60 seconds'");
        String previous = jdbc.queryForObject("SELECT token_hash FROM tokens_usuario", String.class);
        mockMvc.perform(post("/auth/ativacao/reenviar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(
                        "Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."));
        assertThat(jdbc.queryForObject("SELECT token_hash FROM tokens_usuario", String.class))
                .isNotEqualTo(previous);
    }

    @Test
    void shouldCommitNormalizedRegistrationAndStoreArgon2idHash() throws Exception {
        Instant beforeRequest = Instant.now();
        var response = submit(registration(CNPJ, "Contato@EXAMPLE.INVALID"));
        Instant afterRequest = Instant.now();
        assertThat(senders.stream()).isEmpty();
        assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).hasSize(1);

        var rows = assertCompleteRegistration(response, CNPJ, EMAIL);
        assertThat(rows.ong())
                .containsEntry("nome", "Abrigo Ficticio")
                .containsEntry("telefone", "11900000000")
                .containsEntry("descricao", null)
                .containsEntry("foto_perfil", null)
                .containsEntry("banner", null);
        assertThat(rows.address())
                .containsEntry("cep", "01001000")
                .containsEntry("logradouro", "Rua de Teste")
                .containsEntry("numero", "10")
                .containsEntry("complemento", null)
                .containsEntry("bairro", "Centro")
                .containsEntry("cidade", "Sao Paulo")
                .containsEntry("uf", "SP");
        assertThat(rows.user())
                .containsEntry("nome", "Pessoa Ficticia")
                .containsEntry("cpf", "52998224725")
                .containsEntry("cargo", "RESPONSAVEL")
                .containsEntry("status", "PENDENTE");

        for (var row : List.of(rows.ong(), rows.address(), rows.user())) {
            assertThat(row).containsKeys("criado_em", "atualizado_em");
            assertThat(row.get("criado_em")).isNotNull();
            assertThat(row.get("atualizado_em")).isNotNull();
        }
        Instant acceptedAt = jdbc.queryForObject(
                "SELECT aceito_em FROM aceites_usuario", OffsetDateTime.class).toInstant();
        assertThat(acceptedAt).isBetween(beforeRequest.minusMillis(1), afterRequest.plusMillis(1));

        String hash = (String) rows.user().get("senha_hash");
        assertThat(hash).startsWith("$argon2id$").isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(passwordEncoder.matches(PASSWORD.strip(), hash)).isFalse();
        assertThat(response.getResponse().getContentAsString()).doesNotContain("senha", hash, "$argon2id$");
    }

    @ParameterizedTest
    @ValueSource(strings = {"cnpj", "email", "email-case"})
    void shouldRejectSequentialDuplicatesWithoutChangingExistingRegistration(String duplicate) throws Exception {
        assertCompleteRegistration(submit(registration(CNPJ, EMAIL)), CNPJ, EMAIL);
        var before = readRegistrations();

        String cnpj = duplicate.equals("cnpj") ? CNPJ : OTHER_CNPJ;
        String email = switch (duplicate) {
            case "cnpj" -> OTHER_EMAIL;
            case "email-case" -> "CONTATO@Example.INVALID";
            default -> EMAIL;
        };
        var response = submit(registration(cnpj, email));
        if (duplicate.equals("cnpj")) {
            assertProblem(response, 409, CNPJ_JA_CADASTRADO);
            assertThat(response.getResolvedException()).isInstanceOf(CnpjJaCadastradoException.class);
        } else {
            assertProblem(response, 409, EMAIL_JA_CADASTRADO);
            assertThat(response.getResolvedException()).isInstanceOf(EmailJaCadastradoException.class);
        }
        assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).hasSize(1);
        assertThat(readRegistrations()).isEqualTo(before);
    }

    @Test
    void shouldRejectInvalidDtoWithoutPersisting() throws Exception {
        var response = submit(registration(CNPJ, EMAIL).replace("52998224725", "52998224724"));

        assertProblem(response, 400, DADOS_INVALIDOS);
        jsonPath("$.errors[0].field").value("responsavel.cpf").match(response);
        assertNoRegistrations();
    }

    @Test
    void shouldRejectOutdatedPrivacyPolicyWithoutPersisting() throws Exception {
        String wrongVersion = currentVersion.equals("old") ? "older" : "old";
        var response = submit(registration(CNPJ, EMAIL, "POLITICA_PRIVACIDADE", wrongVersion));

        assertProblem(response, 400, ACEITE_INVALIDO);
        assertNoRegistrations();
    }

    @Test
    void shouldRejectUnsupportedDocumentWithoutPersisting() throws Exception {
        var response = submit(registration(CNPJ, EMAIL, "TERMOS_USO", currentVersion));

        assertProblem(response, 400, ACEITE_INVALIDO);
        assertNoRegistrations();
    }

    @Test
    void shouldRejectIncompatibleAcceptWithoutPersisting() throws Exception {
        mockMvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_XML).content(registration(CNPJ, EMAIL)))
                .andExpect(status().isNotAcceptable());
        assertNoRegistrations();
    }

    @Test
    void shouldRollBackAllFourInsertsWhenAcceptanceTriggerFails() throws Exception {
        assertCompleteRegistration(submit(registration(CNPJ, EMAIL)), CNPJ, EMAIL);
        var before = readRegistrations();

        try {
            jdbc.execute("""
                    CREATE FUNCTION cadastro_test_fail_acceptance() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        IF EXISTS (
                            SELECT 1 FROM usuarios u
                            JOIN ongs o ON o.id = u.ong_id
                            JOIN enderecos_ong e ON e.ong_id = o.id
                            WHERE u.id = NEW.usuario_id AND u.email = 'outro@example.invalid'
                        ) THEN
                            RAISE EXCEPTION 'cadastro_test_after_all_inserts';
                        END IF;
                        RETURN NEW;
                    END;
                    $$
                    """);
            jdbc.execute("""
                    CREATE TRIGGER cadastro_test_fail_acceptance
                    AFTER INSERT ON aceites_usuario
                    FOR EACH ROW EXECUTE FUNCTION cadastro_test_fail_acceptance()
                    """);

            var response = submit(registration(OTHER_CNPJ, OTHER_EMAIL));

            assertProblem(response, 500, ERRO_INTERNO);
            var databaseError = postgresCause(response.getResolvedException());
            assertThat(databaseError.getSQLState()).isEqualTo("P0001");
            assertThat(databaseError.getServerErrorMessage().getMessage())
                    .isEqualTo("cadastro_test_after_all_inserts");
            assertThat(response.getResponse().getContentAsString()).doesNotContain("cadastro_test");
            assertThat(readRegistrations()).isEqualTo(before);
        } finally {
            try {
                jdbc.execute("DROP TRIGGER IF EXISTS cadastro_test_fail_acceptance ON aceites_usuario");
            } finally {
                jdbc.execute("DROP FUNCTION IF EXISTS cadastro_test_fail_acceptance()");
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"uq_ongs_cnpj", "uq_usuarios_email"})
    void shouldResolveConcurrentDuplicatesThroughThePostgresConstraint(String constraint) throws Exception {
        boolean sameCnpj = constraint.equals("uq_ongs_cnpj");
        String secondCnpj = sameCnpj ? CNPJ : OTHER_CNPJ;
        String secondEmail = sameCnpj ? OTHER_EMAIL : EMAIL;
        var executor = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first;
            Future<MvcResult> second;
            try (var gate = dataSource.getConnection(); var statement = gate.createStatement()) {
                gate.setAutoCommit(false);
                statement.setQueryTimeout(10);
                // SHARE permits both uniqueness reads, but blocks the first INSERT into ongs.
                statement.execute("LOCK TABLE ongs IN SHARE MODE");

                first = executor.submit(() -> submit(registration(CNPJ, EMAIL)));
                second = executor.submit(() -> submit(registration(secondCnpj, secondEmail)));
                awaitBothInsertsBlocked(first, second);
                gate.commit();
            }

            var firstResult = first.get(20, TimeUnit.SECONDS);
            var secondResult = second.get(20, TimeUnit.SECONDS);
            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(201, 409);

            boolean firstWon = firstResult.getResponse().getStatus() == 201;
            var conflict = firstWon ? secondResult : firstResult;
            assertProblem(conflict, 409, sameCnpj ? CNPJ_JA_CADASTRADO : EMAIL_JA_CADASTRADO);
            var databaseError = postgresCause(conflict.getResolvedException());
            assertThat(databaseError.getSQLState()).isEqualTo("23505");
            assertThat(databaseError.getServerErrorMessage().getConstraint()).isEqualTo(constraint);
            assertCompleteRegistration(firstWon ? firstResult : secondResult,
                    firstWon ? CNPJ : secondCnpj, firstWon ? EMAIL : secondEmail);
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(20, TimeUnit.SECONDS))
                    .as("concurrent registrations terminated").isTrue();
        }
    }

    private void awaitBothInsertsBlocked(Future<MvcResult> first, Future<MvcResult> second) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            Integer waiting = jdbc.queryForObject("""
                    SELECT count(DISTINCT pid) FROM pg_locks
                    WHERE locktype = 'relation' AND database = (SELECT oid FROM pg_database
                          WHERE datname = current_database())
                      AND relation = 'ongs'::regclass AND mode = 'RowExclusiveLock' AND NOT granted
                    """, Integer.class);
            if (waiting == 2) {
                return;
            }
            if (first.isDone() || second.isDone()) {
                Future<MvcResult> finished = first.isDone() ? first : second;
                throw new AssertionError("Request finished before both INSERTs reached the lock. HTTP "
                        + finished.get().getResponse().getStatus(), finished.get().getResolvedException());
            }
            // Pace the observation of pg_locks. The lock state controls release.
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Timed out waiting for both ONGs INSERTs to reach the PostgreSQL lock");
    }

    private MvcResult submit(String json) throws Exception {
        return mockMvc.perform(post("/ongs").contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
    }

    private String registration(String cnpj, String email) {
        return registration(cnpj, email, "POLITICA_PRIVACIDADE", currentVersion);
    }

    static String registration(String cnpj, String email, String document, String version) {
        return """
                {
                  "ong": {"nome": "  Abrigo Ficticio  ", "cnpj": "%s", "telefone": "11900000000"},
                  "endereco": {"cep": "01001000", "logradouro": "  Rua de Teste  ", "numero": "  10  ",
                               "complemento": "   ", "bairro": "  Centro  ", "cidade": "  Sao Paulo  ", "uf": "SP"},
                  "responsavel": {"nome": "  Pessoa Ficticia  ", "cpf": "52998224725",
                                  "email": "%s", "senha": "%s"},
                  "aceites": [{"tipoDocumento": "%s", "versaoDocumento": "%s"}]
                }
                """.formatted(cnpj, email, PASSWORD, document, version);
    }

    private RegistrationRows assertCompleteRegistration(MvcResult response, String cnpj, String email)
            throws Exception {
        status().isCreated().match(response);
        content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).match(response);
        jsonPath("$.status").value("PENDENTE").match(response);
        var body = JsonPath.parse(response.getResponse().getContentAsString());
        Number ongId = body.read("$.ongId");
        Number userId = body.read("$.usuarioId");

        var records = readRegistrations();
        records.forEach(table -> assertThat(table).hasSize(1));
        var rows = new RegistrationRows(records.get(0).getFirst(), records.get(1).getFirst(),
                records.get(2).getFirst(), records.get(3).getFirst());
        assertThat(rows.ong()).containsEntry("id", ongId.longValue()).containsEntry("cnpj", cnpj)
                .containsEntry("email_contato", email);
        assertThat(rows.address()).containsEntry("ong_id", ongId.longValue());
        assertThat(rows.user()).containsEntry("id", userId.longValue()).containsEntry("ong_id", ongId.longValue())
                .containsEntry("email", email);
        assertThat(rows.acceptance()).containsEntry("usuario_id", userId.longValue())
                .containsEntry("tipo_documento", "POLITICA_PRIVACIDADE")
                .containsEntry("versao_documento", currentVersion);
        assertThat(records.get(4).getFirst()).containsEntry("usuario_id", userId.longValue())
                .containsEntry("finalidade", "ATIVACAO_CONTA");
        return rows;
    }

    private void assertProblem(MvcResult response, int httpStatus, CodigoErro code) throws Exception {
        status().is(httpStatus).match(response);
        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(response);
        jsonPath("$.type").value("about:blank").match(response);
        jsonPath("$.instance").value("/ongs").match(response);
        jsonPath("$.status").value(httpStatus).match(response);
        jsonPath("$.code").value(code.name()).match(response);
        jsonPath("$.title").isNotEmpty().match(response);
        jsonPath("$.detail").isNotEmpty().match(response);
    }

    private void assertNoRegistrations() {
        assertThat(events.stream(TokenAtivacaoEmitidoEvent.class)).isEmpty();
        readRegistrations().forEach(table -> assertThat(table).isEmpty());
    }

    private List<List<Map<String, Object>>> readRegistrations() {
        return List.of(jdbc.queryForList("SELECT * FROM ongs ORDER BY id"),
                jdbc.queryForList("SELECT * FROM enderecos_ong ORDER BY id"),
                jdbc.queryForList("SELECT * FROM usuarios ORDER BY id"),
                jdbc.queryForList("SELECT * FROM aceites_usuario ORDER BY id"),
                jdbc.queryForList("SELECT * FROM tokens_usuario ORDER BY id"));
    }

    private static PSQLException postgresCause(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof PSQLException postgresError) {
                return postgresError;
            }
        }
        throw new AssertionError("Expected a PostgreSQL exception in the resolved MVC exception", failure);
    }

    private record RegistrationRows(Map<String, Object> ong, Map<String, Object> address,
                                    Map<String, Object> user, Map<String, Object> acceptance) {
    }
}
