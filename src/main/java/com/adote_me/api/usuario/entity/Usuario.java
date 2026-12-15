package com.adote_me.api.usuario.entity;

import com.adote_me.api.ong.entity.Ong;
import com.adote_me.api.usuario.enums.CargoUsuario;
import com.adote_me.api.usuario.enums.StatusUsuario;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ong_id", nullable = false, unique = true)
    private Ong ong;

    @Column(name = "nome", nullable = false, length = 255)
    private String nome;

    @Column(name = "cpf", nullable = false, length = 11)
    private String cpf;

    @Column(name = "email", nullable = false, length = 255, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 255)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "cargo", nullable = false, length = 20)
    private CargoUsuario cargo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StatusUsuario status;

    @CreationTimestamp
    @Column(
            name = "criado_em",
            nullable = false,
            updatable = false
    )
    private Instant criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public Usuario(
            Ong ong,
            String nome,
            String cpf,
            String email,
            String senhaHash
    ) {
        this.ong = ong;
        this.nome = nome;
        this.cpf = cpf;
        this.email = email;
        this.senhaHash = senhaHash;
        this.cargo = CargoUsuario.RESPONSAVEL;
        this.status = StatusUsuario.PENDENTE;
    }

    public void ativar() {
        if (!this.getStatus().equals(StatusUsuario.PENDENTE)){
            throw new IllegalStateException("Somente usuários pendentes podem ser ativados.");
        }

        this.status = StatusUsuario.ATIVO;
    }
}
