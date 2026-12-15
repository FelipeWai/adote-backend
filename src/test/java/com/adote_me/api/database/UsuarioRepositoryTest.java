package com.adote_me.api.database;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class UsuarioRepositoryTest {

    private static final String EMAIL = "responsavel@example.org";

    @Autowired
    private UsuarioRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @Transactional
    void shouldFindExistingUserByIdForUpdate() {
        Long id = insertUsuario(jdbc);

        assertThat(repository.findByIdForUpdate(id)).map(Usuario::getEmail).contains(EMAIL);
    }

    @Test
    @Transactional
    void shouldReturnEmptyForUnknownIdForUpdate() {
        assertThat(repository.findByIdForUpdate(-1L)).isEmpty();
    }

    @Test
    @Transactional
    void shouldFindExistingUserByEmailForUpdate() {
        Long id = insertUsuario(jdbc);

        assertThat(repository.findByEmailForUpdate(EMAIL)).map(Usuario::getId).contains(id);
    }

    @Test
    @Transactional
    void shouldReturnEmptyForUnknownEmailForUpdate() {
        assertThat(repository.findByEmailForUpdate("ausente@example.org")).isEmpty();
    }

    @ParameterizedTest(name = "holder queries by ID: {0}")
    @ValueSource(booleans = {true, false})
    void shouldBlockConflictingLockUntilHolderCommits(boolean holderQueriesById) throws Exception {
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        Long ongId = transactions.execute(status -> insertOng(jdbc));
        try {
            Long usuarioId = transactions.execute(status ->
                    insertUsuario(jdbc, ongId, "12345678901", EMAIL));
            verifyLockContention(transactions, usuarioId, holderQueriesById);
        } finally {
            transactions.executeWithoutResult(status -> {
                jdbc.update("DELETE FROM usuarios WHERE ong_id = ?", ongId);
                jdbc.update("DELETE FROM ongs WHERE id = ?", ongId);
            });
        }
    }

    private void verifyLockContention(TransactionTemplate transactions, Long id, boolean holderQueriesById)
            throws Exception {
        var executor = Executors.newSingleThreadExecutor();
        var holder = transactionManager.getTransaction(null);
        try {
            int holderPid = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
            assertThat(lockUser(id, holderQueriesById)).isEqualTo(id);

            var waiterPid = new CompletableFuture<Integer>();
            Future<Long> waiter = executor.submit(() -> transactions.execute(status -> {
                jdbc.execute("SET LOCAL lock_timeout = '20s'");
                waiterPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                return lockUser(id, !holderQueriesById);
            }));

            int blockedPid = waiterPid.get(5, TimeUnit.SECONDS);
            assertThat(blockedPid).isNotEqualTo(holderPid);
            awaitBlockedByHolder(waiter, blockedPid, holderPid);

            transactionManager.commit(holder);
            assertThat(waiter.get(10, TimeUnit.SECONDS)).isEqualTo(id);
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

    private Long lockUser(Long id, boolean queryById) {
        return (queryById ? repository.findByIdForUpdate(id) : repository.findByEmailForUpdate(EMAIL))
                .orElseThrow().getId();
    }

    private void awaitBlockedByHolder(Future<Long> waiter, int waiterPid, int holderPid) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        do {
            Boolean blocked = jdbc.queryForObject("SELECT ? = ANY(pg_blocking_pids(?))",
                    Boolean.class, holderPid, waiterPid);
            if (Boolean.TRUE.equals(blocked)) {
                return;
            }
            if (waiter.isDone()) {
                throw new AssertionError("Lock query returned before the holder committed: " + waiter.get());
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        } while (System.nanoTime() < deadline);
        throw new AssertionError("The waiting backend was not blocked by the holder");
    }
}
