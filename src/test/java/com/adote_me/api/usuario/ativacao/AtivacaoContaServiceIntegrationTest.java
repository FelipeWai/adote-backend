package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.FinalidadeToken.RECUPERACAO_SENHA;
import static com.adote_me.api.usuario.enums.StatusUsuario.ATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class AtivacaoContaServiceIntegrationTest {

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

    private TransactionTemplate transactions;
    private Long ongId;
    private Long usuarioId;

    @BeforeEach
    void createPendingUser() {
        transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            ongId = insertOng(jdbc);
            usuarioId = insertUsuario(jdbc, ongId, "12345678901", "ativacao@example.org");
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
    void shouldCommitActivationAndConsumptionAndRejectReuse() {
        String original = issueActivationToken();

        ativacao.ativar(original);

        ActivationState activated = readState();
        assertThat(activated.status()).isEqualTo(ATIVO);
        assertThat(activated.consumedAt()).isNotNull();

        assertInvalid(original);
        assertThat(readState()).isEqualTo(activated);
    }

    @Test
    void shouldRejectUnknownToken() {
        issueActivationToken();

        assertRejectedWithoutChanges("token-inexistente");
    }

    @Test
    void shouldRejectExpiredToken() {
        String original = issueActivationToken();
        jdbc.update("""
                UPDATE tokens_usuario
                SET gerado_em = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    expira_em = CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE usuario_id = ? AND finalidade = 'ATIVACAO_CONTA'
                """, usuarioId);

        assertRejectedWithoutChanges(original);
    }

    @Test
    void shouldRejectInvalidatedToken() {
        String original = issueActivationToken();
        jdbc.update("""
                UPDATE tokens_usuario SET invalidado_em = CURRENT_TIMESTAMP
                WHERE usuario_id = ? AND finalidade = 'ATIVACAO_CONTA'
                """, usuarioId);

        assertRejectedWithoutChanges(original);
    }

    @Test
    void shouldRejectPasswordRecoveryToken() {
        issueActivationToken();
        String recovery = gerador.gerarToken();
        transactions.executeWithoutResult(status -> {
            Instant now = Instant.now();
            tokens.save(new TokenUsuario(usuarios.getReferenceById(usuarioId), RECUPERACAO_SENHA,
                    gerador.calcularHash(recovery), now, now.plusSeconds(600)));
        });

        assertRejectedWithoutChanges(recovery);
        transactions.executeWithoutResult(status ->
                assertThat(tokens.findByUsuarioIdAndFinalidade(usuarioId, RECUPERACAO_SENHA)
                        .orElseThrow().getUtilizadoEm()).isNull());
    }

    @Test
    void shouldRejectReplacedTokenAndActivateWithReplacement() {
        String old = issueActivationToken();
        String replacement = issueActivationToken();

        assertRejectedWithoutChanges(old);
        ativacao.ativar(replacement);

        ActivationState result = readState();
        assertThat(result.status()).isEqualTo(ATIVO);
        assertThat(result.hash()).isEqualTo(gerador.calcularHash(replacement));
        assertThat(result.consumedAt()).isNotNull();
    }

    @ParameterizedTest
    @EnumSource(value = StatusUsuario.class, names = {"ATIVO", "INATIVO"})
    void shouldRejectUserWhoIsNotPending(StatusUsuario status) {
        String original = issueActivationToken();
        jdbc.update("UPDATE usuarios SET status = ? WHERE id = ?", status.name(), usuarioId);

        assertRejectedWithoutChanges(original);
    }

    @Test
    void shouldRollBackActivationAndConsumptionWithCallerTransaction() {
        String original = issueActivationToken();
        ActivationState before = readState();

        transactions.executeWithoutResult(status -> {
            ativacao.ativar(original);
            entityManager.flush();
            entityManager.clear();
            ActivationState changed = currentState();
            assertThat(changed.status()).isEqualTo(ATIVO);
            assertThat(changed.consumedAt()).isNotNull();
            status.setRollbackOnly();
        });

        assertThat(readState()).isEqualTo(before);
    }

    @Test
    void shouldRollBackBothUpdatesWhenDeferredTriggerFailsAtCommit() {
        String original = issueActivationToken();
        ActivationState before = readState();

        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            jdbc.execute("""
                    CREATE FUNCTION ativacao_test_fail_commit() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        IF NOT EXISTS (SELECT 1 FROM usuarios WHERE id = NEW.usuario_id AND status = 'ATIVO') THEN
                            RAISE EXCEPTION 'ativacao_test_usuario_not_updated';
                        END IF;
                        RAISE EXCEPTION 'ativacao_test_both_updates_written';
                    END;
                    $$
                    """);
            jdbc.execute("""
                    CREATE CONSTRAINT TRIGGER ativacao_test_fail_commit
                    AFTER UPDATE ON tokens_usuario DEFERRABLE INITIALLY DEFERRED
                    FOR EACH ROW WHEN (OLD.utilizado_em IS NULL AND NEW.utilizado_em IS NOT NULL)
                    EXECUTE FUNCTION ativacao_test_fail_commit()
                    """);
            ativacao.ativar(original);
            entityManager.flush();
        })).rootCause().isInstanceOfSatisfying(SQLException.class, failure -> {
            assertThat(failure.getSQLState()).isEqualTo("P0001");
            assertThat(failure.getMessage()).contains("ativacao_test_both_updates_written");
        });

        assertThat(readState()).isEqualTo(before);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM pg_trigger WHERE tgname = 'ativacao_test_fail_commit'
                """, Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT to_regprocedure('ativacao_test_fail_commit()')::text",
                String.class)).isNull();
    }

    @Test
    void shouldAllowOnlyOneConcurrentActivation() throws Exception {
        String original = issueActivationToken();

        whileActivationWaitsForUserLock(original, usuario -> {
            ativacao.ativar(original);
            return null;
        });

        ActivationState result = readState();
        assertThat(result.status()).isEqualTo(ATIVO);
        assertThat(result.consumedAt()).isNotNull();
    }

    @Test
    void shouldRecheckHashAfterWaitingForConcurrentRenewal() throws Exception {
        String old = issueActivationToken();

        String replacement = whileActivationWaitsForUserLock(old, emissao::emitirTokenAtivacao);

        transactions.executeWithoutResult(status -> {
            ActivationState result = currentState();
            assertThat(result.status()).isEqualTo(PENDENTE);
            assertThat(result.hash()).isEqualTo(gerador.calcularHash(replacement));
            assertThat(result.consumedAt()).isNull();
            TokenUsuario token = tokens.findByUsuarioIdAndFinalidade(usuarioId, ATIVACAO_CONTA).orElseThrow();
            assertThat(token.estaValido(Instant.now())).isTrue();
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(gerador.calcularHash(old), ATIVACAO_CONTA))
                    .isEmpty();
        });
    }

    private <T> T whileActivationWaitsForUserLock(String original, Function<Usuario, T> holderAction)
            throws Exception {
        var executor = Executors.newSingleThreadExecutor();
        var holder = transactionManager.getTransaction(null);
        try {
            int holderPid = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
            Usuario locked = usuarios.findByIdForUpdate(usuarioId).orElseThrow();
            var waiterPid = new CompletableFuture<Integer>();
            Future<?> waiter = executor.submit(() -> transactions.executeWithoutResult(status -> {
                jdbc.execute("SET LOCAL lock_timeout = '20s'");
                waiterPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                ativacao.ativar(original);
            }));

            int blockedPid = waiterPid.get(5, TimeUnit.SECONDS);
            assertThat(blockedPid).isNotEqualTo(holderPid);
            awaitBlockedByHolder(waiter, blockedPid, holderPid);

            T result = holderAction.apply(locked);
            transactionManager.commit(holder);
            assertThatThrownBy(() -> waiter.get(10, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(TokenAtivacaoInvalidoException.class);
            return result;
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
                return;
            }
            if (waiter.isDone()) {
                waiter.get();
                throw new AssertionError("Activation completed before observing its database lock");
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Activation was not blocked by the expected backend");
    }

    private String issueActivationToken() {
        return transactions.execute(status ->
                emissao.emitirTokenAtivacao(usuarios.findByIdForUpdate(usuarioId).orElseThrow()));
    }

    private void assertRejectedWithoutChanges(String original) {
        ActivationState before = readState();
        assertInvalid(original);
        assertThat(readState()).isEqualTo(before);
    }

    private void assertInvalid(String original) {
        assertThatThrownBy(() -> ativacao.ativar(original)).isInstanceOf(TokenAtivacaoInvalidoException.class);
    }

    private ActivationState readState() {
        return transactions.execute(status -> currentState());
    }

    private ActivationState currentState() {
        return jdbc.queryForObject("""
                SELECT u.status, t.token_hash, t.utilizado_em, t.invalidado_em, t.gerado_em, t.expira_em, t.tentativas
                FROM usuarios u JOIN tokens_usuario t ON t.usuario_id = u.id
                WHERE u.id = ? AND t.finalidade = 'ATIVACAO_CONTA'
                """, (rs, rowNum) -> new ActivationState(StatusUsuario.valueOf(rs.getString("status")),
                rs.getString("token_hash"), rs.getTimestamp("utilizado_em"), rs.getTimestamp("invalidado_em"),
                rs.getTimestamp("gerado_em"), rs.getTimestamp("expira_em"), rs.getInt("tentativas")), usuarioId);
    }

    private record ActivationState(StatusUsuario status, String hash, Timestamp consumedAt,
                                   Timestamp invalidatedAt, Timestamp issuedAt, Timestamp expiresAt, int attempts) {
    }
}
