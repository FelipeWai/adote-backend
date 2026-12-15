package com.adote_me.api.database;

import com.adote_me.api.TestcontainersConfiguration;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static com.adote_me.api.database.support.DatabaseFixtures.insertUsuario;
import static com.adote_me.api.usuario.enums.FinalidadeToken.ATIVACAO_CONTA;
import static com.adote_me.api.usuario.enums.FinalidadeToken.RECUPERACAO_SENHA;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TokenUsuarioRepositoryTest {

    private static final String ACTIVATION_HASH = "a".repeat(64);
    private static final String RECOVERY_HASH = "b".repeat(64);
    private static final Instant ISSUED_AT = Instant.parse("2026-01-01T10:15:30.123456Z");
    private static final Instant EXPIRES_AT = ISSUED_AT.plus(1, ChronoUnit.DAYS);

    @Autowired
    private TokenUsuarioRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private Long usuarioId;

    @BeforeEach
    void createUser() {
        usuarioId = insertUsuario(jdbc);
    }

    @ParameterizedTest
    @EnumSource(FinalidadeToken.class)
    void shouldPersistAndReloadToken(FinalidadeToken finalidade) {
        Long id = saveToken(finalidade, ACTIVATION_HASH);

        TokenUsuario token = repository.findById(id).orElseThrow();
        assertThat(token.getId()).isEqualTo(id);
        assertThat(token.getUsuario().getId()).isEqualTo(usuarioId);
        assertThat(token.getUsuario().getEmail()).isEqualTo("responsavel@example.org");
        assertThat(token.getFinalidade()).isEqualTo(finalidade);
        assertThat(token.getTokenHash()).isEqualTo(ACTIVATION_HASH);
        assertThat(token.getGeradoEm()).isEqualTo(ISSUED_AT);
        assertThat(token.getExpiraEm()).isEqualTo(EXPIRES_AT);
        assertThat(token.getTentativas()).isZero();
        assertThat(token.getUtilizadoEm()).isNull();
        assertThat(token.getInvalidadoEm()).isNull();
        assertThat(jdbc.queryForObject("SELECT finalidade FROM tokens_usuario WHERE id = ?", String.class, id))
                .isEqualTo(finalidade.name());
    }

    @Test
    void shouldUpdateHashAndDatesWithoutReplacingToken() {
        Long id = saveToken(ATIVACAO_CONTA, ACTIVATION_HASH);
        Instant renewedAt = ISSUED_AT.plus(2, ChronoUnit.HOURS);
        Instant renewedExpiration = renewedAt.plus(1, ChronoUnit.DAYS);

        TokenUsuario token = repository.findById(id).orElseThrow();
        token.renovar(RECOVERY_HASH, renewedAt, renewedExpiration);
        entityManager.flush();
        entityManager.clear();

        TokenUsuario renewed = repository.findByUsuarioIdAndFinalidade(usuarioId, ATIVACAO_CONTA).orElseThrow();
        assertThat(renewed.getId()).isEqualTo(id);
        assertThat(renewed.getTokenHash()).isEqualTo(RECOVERY_HASH);
        assertThat(renewed.getGeradoEm()).isEqualTo(renewedAt);
        assertThat(renewed.getExpiraEm()).isEqualTo(renewedExpiration);
        assertThat(repository.findUsuarioIdByTokenHashAndFinalidade(ACTIVATION_HASH, ATIVACAO_CONTA))
                .isEmpty();
        assertThat(repository.findUsuarioIdByTokenHashAndFinalidade(RECOVERY_HASH, ATIVACAO_CONTA))
                .contains(usuarioId);
    }

    @Test
    void shouldPersistConsumptionThroughDirtyChecking() {
        Long id = saveToken(ATIVACAO_CONTA, ACTIVATION_HASH);
        Instant consumedAt = ISSUED_AT.plus(1, ChronoUnit.HOURS);

        TokenUsuario token = repository.findById(id).orElseThrow();
        token.consumir(consumedAt);
        entityManager.flush();
        entityManager.clear();

        TokenUsuario consumed = repository.findById(id).orElseThrow();
        assertThat(consumed.getUtilizadoEm()).isEqualTo(consumedAt);
        assertThat(consumed.estaValido(consumedAt)).isFalse();
    }

    @Test
    void shouldDistinguishPurposesForSameUser() {
        Long activationId = saveToken(ATIVACAO_CONTA, ACTIVATION_HASH);
        Long recoveryId = saveToken(RECUPERACAO_SENHA, RECOVERY_HASH);

        assertThat(repository.findByUsuarioIdAndFinalidade(usuarioId, ATIVACAO_CONTA))
                .map(TokenUsuario::getId).contains(activationId);
        assertThat(repository.findByUsuarioIdAndFinalidade(usuarioId, RECUPERACAO_SENHA))
                .map(TokenUsuario::getId).contains(recoveryId);
    }

    @Test
    void shouldReturnEmptyForUnknownUserOrMissingPurpose() {
        saveToken(ATIVACAO_CONTA, ACTIVATION_HASH);

        assertThat(repository.findByUsuarioIdAndFinalidade(-1L, ATIVACAO_CONTA)).isEmpty();
        assertThat(repository.findByUsuarioIdAndFinalidade(usuarioId, RECUPERACAO_SENHA)).isEmpty();
    }

    @Test
    void shouldFindUserOnlyWhenHashAndPurposeMatch() {
        saveToken(ATIVACAO_CONTA, ACTIVATION_HASH);

        assertThat(repository.findUsuarioIdByTokenHashAndFinalidade(ACTIVATION_HASH, ATIVACAO_CONTA))
                .contains(usuarioId);
        assertThat(repository.findUsuarioIdByTokenHashAndFinalidade(RECOVERY_HASH, ATIVACAO_CONTA))
                .isEmpty();
        assertThat(repository.findUsuarioIdByTokenHashAndFinalidade(ACTIVATION_HASH, RECUPERACAO_SENHA))
                .isEmpty();
    }

    private Long saveToken(FinalidadeToken finalidade, String hash) {
        Usuario usuario = entityManager.getReference(Usuario.class, usuarioId);
        Long id = repository.saveAndFlush(new TokenUsuario(usuario, finalidade, hash, ISSUED_AT, EXPIRES_AT))
                .getId();
        entityManager.clear();
        return id;
    }
}
