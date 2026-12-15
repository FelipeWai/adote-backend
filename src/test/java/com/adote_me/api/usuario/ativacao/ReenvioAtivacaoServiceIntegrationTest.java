package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.enums.StatusUsuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.GeradorToken;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.FinalidadeToken.RECUPERACAO_SENHA;
import static com.adote_me.api.usuario.enums.StatusUsuario.ATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
        "adote.email.enabled=true",
        "adote.email.resend.api-key=test-marker",
        "adote.email.resend.from=adote@example.org",
        "adote.email.logo-url=https://example.org/logo.png",
        "adote.frontend.base-url=https://example.org"
})
@ActiveProfiles("test")
class ReenvioAtivacaoServiceIntegrationTest {

    private static final String EMAIL = "iris@example.org";
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00.123456Z");

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW.plusNanos(789), ZoneOffset.UTC);
    }

    @Autowired
    private ReenvioAtivacaoService reenvio;

    @Autowired
    private AtivacaoContaService ativacao;

    @Autowired
    private TokenUsuarioService emissao;

    @Autowired
    private GeradorToken gerador;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TokenUsuarioRepository tokens;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private EmailService emailService;

    @Autowired
    private ApplicationEventPublisher publisher;

    private TransactionTemplate transactions;
    private Long ongId;
    private Long usuarioId;

    @BeforeEach
    void createPendingUser() {
        transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            ongId = insertOng(jdbc);
            usuarioId = insertUsuario(jdbc, ongId, "12345678901", EMAIL);
        });
    }

    @AfterEach
    void deleteFixtures() {
        transactions.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM tokens_usuario WHERE usuario_id = ?", usuarioId);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", usuarioId);
            jdbc.update("DELETE FROM ongs WHERE id = ?", ongId);
        });
    }

    @Test
    void shouldIgnoreEventOutsideTransaction() {
        publisher.publishEvent(new TokenAtivacaoEmitidoEvent(EMAIL, "Pessoa", "original"));
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldSendOnlyAfterCommitWithMatchingToken() {
        var committed = new AtomicBoolean();
        var synchronousAfterCommit = new AtomicBoolean();
        Thread caller = Thread.currentThread();
        doAnswer(invocation -> {
            synchronousAfterCommit.set(committed.get() && Thread.currentThread() == caller);
            return null;
        }).when(emailService).enviar(any());

        transactions.executeWithoutResult(status -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    committed.set(true);
                }
            });
            resend();
            entityManager.flush();
            verifyNoInteractions(emailService);
        });
        assertThat(synchronousAfterCommit).isTrue();
        assertLastMessage(1);
    }

    @Test
    void shouldKeepTokenOnFailureAndAllowAnotherAttemptAfterCooldown() {
        doThrow(new EmailEnvioException(EmailEnvioException.Motivo.COMUNICACAO))
                .doNothing().when(emailService).enviar(any());
        resend();
        assertIssued();
        assertLastMessage(1);
        var first = activationRow();
        resend();
        assertThat(activationRow()).isEqualTo(first);
        assertLastMessage(1);
        ageActivationToken();
        resend();
        assertRenewed(first);
        assertLastMessage(2);
    }

    private void assertLastMessage(int count) {
        var messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailService, times(count)).enviar(messages.capture());
        var message = messages.getValue();
        assertThat(message.to()).isEqualTo(EMAIL);
        String prefix = "https://example.org/ativar-conta?token=";
        assertThat(message.html()).contains("Pessoa Responsável", prefix);
        int start = message.html().indexOf(prefix) + prefix.length();
        String original = message.html().substring(start, message.html().indexOf('"', start));
        assertThat(activationRow()).containsEntry("token_hash", gerador.calcularHash(original));
    }

    @Test
    void shouldIssueFirstTokenByNormalizedEmailAndPreserveRecovery() {
        var recovery = createRecovery();

        reenvio.reenviar("\u2003IRIS@Example.ORG\t");

        assertIssued();
        assertThat(recoveryRow()).isEqualTo(recovery);
    }

    @ParameterizedTest
    @ValueSource(strings = {"consumed", "invalidated"})
    void shouldRenewInPlaceAndResetControlsAtBoundary(String state) {
        issueEligibleToken();
        markUsedOrInvalid(state);
        var before = activationRow();
        var recovery = createRecovery();

        resend();

        assertRenewed(before);
        assertThat(recoveryRow()).isEqualTo(recovery);
    }

    @Test
    void shouldRejectPreviouslyValidTokenAfterRenewal() {
        String original = issueEligibleToken();
        var before = activationRow();

        resend();

        assertRenewed(before);
        var renewed = activationRow();
        assertThatThrownBy(() -> ativacao.ativar(original)).isInstanceOf(TokenAtivacaoInvalidoException.class);
        assertThat(activationRow()).isEqualTo(renewed);
        assertIssued();
    }

    @Test
    void shouldPreserveEveryFieldOneMicrosecondBeforeBoundary() {
        issueEligibleToken();
        jdbc.update("""
                UPDATE tokens_usuario SET gerado_em = gerado_em + interval '1 microsecond',
                    expira_em = expira_em + interval '1 microsecond' WHERE usuario_id = ?
                """, usuarioId);
        markUsedOrInvalid("invalidated");
        var before = activationRow();

        resend();

        assertThat(activationRow()).isEqualTo(before);
        assertStatus(PENDENTE);
        verifyNoInteractions(emailService);
    }

    @ParameterizedTest
    @EnumSource(value = StatusUsuario.class, names = {"ATIVO", "INATIVO"})
    void shouldLeaveNonPendingAccountsUntouched(StatusUsuario status) {
        issueEligibleToken();
        jdbc.update("UPDATE usuarios SET status = ? WHERE id = ?", status.name(), usuarioId);
        var before = activationRow();

        resend();

        assertStatus(status);
        assertThat(activationRow()).isEqualTo(before);
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldIgnoreUnknownEmail() {
        issueEligibleToken();
        var before = activationRow();

        reenvio.reenviar("unknown@example.org");

        assertStatus(PENDENTE);
        assertThat(activationRow()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE email = 'unknown@example.org'",
                Long.class)).isZero();
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldRollBackFirstIssueWithCaller() {
        transactions.executeWithoutResult(status -> {
            resend();
            entityManager.flush();
            assertIssued();
            verifyNoInteractions(emailService);
            status.setRollbackOnly();
        });
        verifyNoInteractions(emailService);

        assertThat(jdbc.queryForList("SELECT id FROM tokens_usuario WHERE usuario_id = ?", usuarioId)).isEmpty();
        assertStatus(PENDENTE);
    }

    @Test
    void shouldRestoreEntirePreviousTokenOnCallerRollback() {
        issueEligibleToken();
        markUsedOrInvalid("consumed");
        var before = activationRow();

        transactions.executeWithoutResult(status -> {
            resend();
            entityManager.flush();
            assertRenewed(before);
            verifyNoInteractions(emailService);
            status.setRollbackOnly();
        });
        verifyNoInteractions(emailService);

        assertThat(activationRow()).isEqualTo(before);
        assertStatus(PENDENTE);
    }

    @Test
    void shouldIssueOnlyOnceWhenTwoResendsCompeteWithoutToken() throws Exception {
        var first = compete(this::resend, this::resend, false);
        assertLastMessage(1);

        assertThat(activationRow()).isEqualTo(first);
        assertIssued();
    }

    @Test
    void shouldObserveRenewalAndRespectNewCooldownAfterWaiting() throws Exception {
        issueEligibleToken();
        var before = activationRow();

        var first = compete(this::resend, this::resend, false);
        assertLastMessage(1);

        assertThat(activationRow()).isEqualTo(first);
        assertRenewed(before);
    }

    @Test
    void shouldKeepConsumedTokenWhenActivationWins() throws Exception {
        String original = issueEligibleToken();
        var before = activationRow();

        var first = compete(() -> ativacao.ativar(original), this::resend, false);

        assertStatus(ATIVO);
        assertThat(first).containsEntry("utilizado_em", Timestamp.from(NOW))
                .containsEntry("token_hash", before.get("token_hash"));
        assertThat(activationRow()).isEqualTo(first);
    }

    @Test
    void shouldRejectStaleActivationWhenResendWins() throws Exception {
        String original = issueEligibleToken();
        var before = activationRow();

        var first = compete(this::resend, () -> ativacao.ativar(original), true);

        assertThat(activationRow()).isEqualTo(first);
        assertRenewed(before);
        transactions.executeWithoutResult(status -> assertThat(tokens
                .findByUsuarioIdAndFinalidade(usuarioId, ATIVACAO_CONTA).orElseThrow()
                .estaValido(clock.instant())).isTrue());
    }

    private Map<String, Object> compete(Runnable first, Runnable second, boolean rejectSecond) throws Exception {
        var executor = Executors.newSingleThreadExecutor();
        var holder = transactionManager.getTransaction(null);
        try {
            jdbc.execute("SET LOCAL lock_timeout = '20s'");
            int holderPid = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
            first.run();
            entityManager.flush();
            var snapshot = activationRow();

            // The uncommitted change stays invisible to the waiter until the holder releases the user lock.
            var waiterPid = new CompletableFuture<Integer>();
            Future<?> waiter = executor.submit(() -> transactions.executeWithoutResult(status -> {
                jdbc.execute("SET LOCAL lock_timeout = '20s'");
                waiterPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                second.run();
            }));

            int blockedPid = waiterPid.get(5, TimeUnit.SECONDS);
            assertThat(blockedPid).isNotEqualTo(holderPid);
            awaitBlockedByHolder(waiter, blockedPid, holderPid);
            transactionManager.commit(holder);
            if (rejectSecond) {
                assertThatThrownBy(() -> waiter.get(10, TimeUnit.SECONDS))
                        .isInstanceOf(ExecutionException.class)
                        .hasCauseInstanceOf(TokenAtivacaoInvalidoException.class);
            } else {
                waiter.get(10, TimeUnit.SECONDS);
            }
            return snapshot;
        } finally {
            try {
                if (!holder.isCompleted()) {
                    transactionManager.rollback(holder);
                }
            } finally {
                executor.shutdownNow();
                assertThat(executor.awaitTermination(25, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    private void awaitBlockedByHolder(Future<?> waiter, int waiterPid, int holderPid) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        do {
            Boolean blocked = jdbc.queryForObject("SELECT ? = ANY(pg_blocking_pids(?))",
                    Boolean.class, holderPid, waiterPid);
            if (Boolean.TRUE.equals(blocked)) {
                assertThat(jdbc.queryForObject("SELECT query FROM pg_stat_activity WHERE pid = ?",
                        String.class, waiterPid)).containsIgnoringCase("from usuarios ");
                return;
            }
            if (waiter.isDone()) {
                waiter.get();
                throw new AssertionError("Waiter completed before observing its database lock");
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Waiter was not blocked by the expected backend");
    }

    private void resend() {
        reenvio.reenviar(EMAIL);
    }

    private String issueEligibleToken() {
        String original = transactions.execute(status ->
                emissao.emitirTokenAtivacao(usuarios.findByIdForUpdate(usuarioId).orElseThrow()));
        ageActivationToken();
        return original;
    }

    private void ageActivationToken() {
        jdbc.update("""
                UPDATE tokens_usuario SET gerado_em = gerado_em - interval '60 seconds',
                    expira_em = expira_em - interval '60 seconds'
                WHERE usuario_id = ? AND finalidade = 'ATIVACAO_CONTA'
                """, usuarioId);
    }

    private void markUsedOrInvalid(String state) {
        jdbc.update("""
                UPDATE tokens_usuario SET tentativas = 3,
                    utilizado_em = CASE WHEN ? THEN gerado_em END,
                    invalidado_em = CASE WHEN ? THEN gerado_em END
                WHERE usuario_id = ? AND finalidade = 'ATIVACAO_CONTA'
                """, state.equals("consumed"), state.equals("invalidated"), usuarioId);
    }

    private Map<String, Object> createRecovery() {
        transactions.executeWithoutResult(status -> tokens.save(new TokenUsuario(
                usuarios.getReferenceById(usuarioId), RECUPERACAO_SENHA,
                gerador.calcularHash(gerador.gerarToken()), NOW, NOW.plusSeconds(600))));
        return recoveryRow();
    }

    private Map<String, Object> recoveryRow() {
        return jdbc.queryForMap("SELECT * FROM tokens_usuario WHERE usuario_id = ? AND finalidade = ?",
                usuarioId, RECUPERACAO_SENHA.name());
    }

    private Map<String, Object> activationRow() {
        // queryForMap requires exactly one row.
        return jdbc.queryForMap("SELECT * FROM tokens_usuario WHERE usuario_id = ? AND finalidade = ?",
                usuarioId, ATIVACAO_CONTA.name());
    }

    private void assertStatus(StatusUsuario expected) {
        assertThat(jdbc.queryForObject("SELECT status FROM usuarios WHERE id = ?", String.class, usuarioId))
                .isEqualTo(expected.name());
    }

    private void assertRenewed(Map<String, Object> previous) {
        assertIssued();
        assertThat(activationRow()).containsEntry("id", previous.get("id"))
                .doesNotContainEntry("token_hash", previous.get("token_hash"));
    }

    private void assertIssued() {
        assertStatus(PENDENTE);
        var row = activationRow();
        assertThat(row.get("token_hash")).asString().matches("[0-9a-f]{64}");
        assertThat(row).containsEntry("gerado_em", Timestamp.from(NOW))
                .containsEntry("expira_em", Timestamp.from(NOW.plusSeconds(86400)))
                .containsEntry("tentativas", 0)
                .containsEntry("utilizado_em", null)
                .containsEntry("invalidado_em", null);
    }
}
