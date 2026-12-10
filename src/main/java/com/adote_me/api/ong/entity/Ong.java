package com.adote_me.api.ong.entity;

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
@Table(name = "ongs")
public class Ong {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "nome", nullable = false, length = 255)
    private String nome;

    @Column(name = "cnpj", unique = true, nullable = false, length = 14)
    private String cnpj;

    @Column(name = "telefone", nullable = false, length = 20)
    private String telefone;

    @Column(name = "email_contato", nullable = false, length = 255)
    private String emailContato;

    @Column(name = "descricao", columnDefinition = "TEXT")
    private String descricao;

    @Column(name = "foto_perfil", columnDefinition = "TEXT")
    private String fotoPerfil;

    @Column(name = "banner", columnDefinition = "TEXT")
    private String banner;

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

    public Ong(String nome, String cnpj, String telefone, String emailContato) {
        this.nome = nome;
        this.cnpj = cnpj;
        this.telefone = telefone;
        this.emailContato = emailContato;
    }
}
