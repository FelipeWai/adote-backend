package com.adote_me.api.usuario.token;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

import static com.adote_me.api.database.support.DatabaseFixtures.insertOng;
import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.FinalidadeToken.RECUPERACAO_SENHA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class TokenUsuarioServiceIntegrationTest {

    @Autowired
    private TokenUsuarioService service;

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
    void createUser() {
        transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            ongId = insertOng(jdbc);
            usuarioId = insertUsuario(jdbc, ongId, "12345678901", "token-service@example.org");
        });
    }

    @AfterEach
    void removeFixtures() {
        transactions.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM tokens_usuario WHERE usuario_id = ?", usuarioId);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", usuarioId);
            jdbc.update("DELETE FROM ongs WHERE id = ?", ongId);
        });
    }

    @Test
    void shouldRejectInvocationWithoutCallerTransaction() {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow();
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();

        assertThatThrownBy(() -> service.emitirTokenAtivacao(usuario))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(activationCount()).isZero();
    }

    @Test
    void shouldCommitFirstIssuanceWithCallerTransaction() {
        String original = transactions.execute(status -> issueAndReload());

        transactions.executeWithoutResult(status -> {
            assertThat(activationCount()).isEqualTo(1);
            TokenUsuario persisted = findToken(ATIVACAO_CONTA);
            assertThat(persisted.getTokenHash()).isEqualTo(gerador.calcularHash(original));
            assertThat(Duration.between(persisted.getGeradoEm(), persisted.getExpiraEm()))
                    .isEqualTo(Duration.ofHours(24));
        });
    }

    @Test
    void shouldRenewSameRowAndLeavePasswordRecoveryUnchanged() {
        String original = transactions.execute(status -> issueAndReload());
        TokenSnapshot recovery = transactions.execute(status -> {
            Instant issuedAt = Instant.parse("2026-01-01T00:00:00Z");
            Usuario usuario = usuarios.getReferenceById(usuarioId);
            tokens.saveAndFlush(new TokenUsuario(usuario, RECUPERACAO_SENHA, "f".repeat(64),
                    issuedAt, issuedAt.plusSeconds(600)));
            entityManager.clear();
            return TokenSnapshot.from(findToken(RECUPERACAO_SENHA));
        });
        TokenSnapshot previous = transactions.execute(status -> TokenSnapshot.from(findToken(ATIVACAO_CONTA)));

        String renewed = transactions.execute(status -> issueAndReload());

        transactions.executeWithoutResult(status -> {
            TokenUsuario persisted = findToken(ATIVACAO_CONTA);
            assertThat(activationCount()).isEqualTo(1);
            assertThat(persisted.getId()).isEqualTo(previous.id());
            assertThat(persisted.getTokenHash()).isEqualTo(gerador.calcularHash(renewed));
            assertThat(Duration.between(persisted.getGeradoEm(), persisted.getExpiraEm()))
                    .isEqualTo(Duration.ofHours(24));
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(gerador.calcularHash(original), ATIVACAO_CONTA))
                    .isEmpty();
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(gerador.calcularHash(renewed), ATIVACAO_CONTA))
                    .contains(usuarioId);
            assertThat(TokenSnapshot.from(findToken(RECUPERACAO_SENHA))).isEqualTo(recovery);
        });
    }

    @Test
    void shouldRollBackFirstIssuanceWithCallerTransaction() {
        String original = transactions.execute(status -> {
            String issued = issueAndReload();
            assertThat(activationCount()).isEqualTo(1);
            status.setRollbackOnly();
            return issued;
        });

        transactions.executeWithoutResult(status -> {
            assertThat(activationCount()).isZero();
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(gerador.calcularHash(original), ATIVACAO_CONTA))
                    .isEmpty();
        });
    }

    @Test
    void shouldRollBackRenewalWithCallerTransaction() {
        transactions.executeWithoutResult(status -> issueAndReload());
        TokenSnapshot previous = transactions.execute(status -> TokenSnapshot.from(findToken(ATIVACAO_CONTA)));

        String renewed = transactions.execute(status -> {
            String issued = issueAndReload();
            TokenUsuario changed = findToken(ATIVACAO_CONTA);
            assertThat(changed.getId()).isEqualTo(previous.id());
            assertThat(changed.getTokenHash()).isNotEqualTo(previous.hash());
            status.setRollbackOnly();
            return issued;
        });

        transactions.executeWithoutResult(status -> {
            assertThat(activationCount()).isEqualTo(1);
            assertThat(TokenSnapshot.from(findToken(ATIVACAO_CONTA))).isEqualTo(previous);
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(previous.hash(), ATIVACAO_CONTA))
                    .contains(usuarioId);
            assertThat(tokens.findUsuarioIdByTokenHashAndFinalidade(gerador.calcularHash(renewed), ATIVACAO_CONTA))
                    .isEmpty();
        });
    }

    private String issueAndReload() {
        Usuario usuario = usuarios.findByIdForUpdate(usuarioId).orElseThrow();
        String original = service.emitirTokenAtivacao(usuario);
        entityManager.flush();
        entityManager.clear();
        assertThat(findToken(ATIVACAO_CONTA).getTokenHash()).isEqualTo(gerador.calcularHash(original));
        return original;
    }

    private TokenUsuario findToken(FinalidadeToken finalidade) {
        return tokens.findByUsuarioIdAndFinalidade(usuarioId, finalidade).orElseThrow();
    }

    private long activationCount() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM tokens_usuario WHERE usuario_id = ? AND finalidade = ?
                """, Long.class, usuarioId, ATIVACAO_CONTA.name());
    }

    private record TokenSnapshot(Long id, Long usuarioId, FinalidadeToken finalidade, String hash,
                                 Instant issuedAt, Instant expiresAt, int attempts,
                                 Instant consumedAt, Instant invalidatedAt) {

        static TokenSnapshot from(TokenUsuario token) {
            return new TokenSnapshot(token.getId(), token.getUsuario().getId(), token.getFinalidade(),
                    token.getTokenHash(), token.getGeradoEm(), token.getExpiraEm(), token.getTentativas(),
                    token.getUtilizadoEm(), token.getInvalidadoEm());
        }
    }
}
