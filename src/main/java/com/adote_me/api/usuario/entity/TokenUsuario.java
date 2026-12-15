package com.adote_me.api.usuario.entity;

import com.adote_me.api.usuario.enums.FinalidadeToken;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.regex.Pattern;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "tokens_usuario",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_tokens_usuario_finalidade",
                        columnNames = {"usuario_id", "finalidade"}
                ),
                @UniqueConstraint(
                        name = "uq_tokens_usuario_token_hash",
                        columnNames = {"token_hash"}
                )
        }
)
public class TokenUsuario {

    private static final Pattern FORMATO_HASH = Pattern.compile("[0-9a-f]{64}");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(name = "finalidade", nullable = false, length = 30, updatable = false)
    private FinalidadeToken finalidade;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "tentativas", nullable = false)
    private int tentativas;

    @Column(name = "gerado_em", nullable = false)
    private Instant geradoEm;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "utilizado_em")
    private Instant utilizadoEm;

    @Column(name = "invalidado_em")
    private Instant invalidadoEm;

    public TokenUsuario(
            Usuario usuario,
            FinalidadeToken finalidade,
            String tokenHash,
            Instant geradoEm,
            Instant expiraEm
    ) {
        if (usuario == null || finalidade == null) {
            throw new IllegalArgumentException("Usuário e finalidade são obrigatórios.");
        }
        validarEmissao(tokenHash, geradoEm, expiraEm);

        this.usuario = usuario;
        this.finalidade = finalidade;
        this.tokenHash = tokenHash;
        this.geradoEm = geradoEm;
        this.expiraEm = expiraEm;
        this.tentativas = 0;
    }

    public boolean estaExpirado(Instant agora) {
        return !agora.isBefore(expiraEm);
    }

    public boolean estaValido(Instant agora) {
        return !estaExpirado(agora) && utilizadoEm == null && invalidadoEm == null;
    }

    public void consumir(Instant agora) {
        if (!estaValido(agora)) {
            throw new IllegalStateException("O token não está válido para consumo.");
        }
        this.utilizadoEm = agora;
    }

    public void renovar(String tokenHash, Instant geradoEm, Instant expiraEm) {
        validarEmissao(tokenHash, geradoEm, expiraEm);

        this.tokenHash = tokenHash;
        this.geradoEm = geradoEm;
        this.expiraEm = expiraEm;
        this.tentativas = 0;
        this.utilizadoEm = null;
        this.invalidadoEm = null;
    }

    private void validarEmissao(String tokenHash, Instant geradoEm, Instant expiraEm) {
        if (tokenHash == null || !FORMATO_HASH.matcher(tokenHash).matches()) {
            throw new IllegalArgumentException("O hash deve conter 64 caracteres hexadecimais minúsculos.");
        }
        if (geradoEm == null || expiraEm == null || !expiraEm.isAfter(geradoEm)) {
            throw new IllegalArgumentException("A geração e a expiração são obrigatórias e a expiração deve ser posterior à geração.");
        }
    }
}
