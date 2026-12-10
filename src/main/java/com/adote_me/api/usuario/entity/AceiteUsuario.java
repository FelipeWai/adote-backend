package com.adote_me.api.usuario.entity;

import com.adote_me.api.usuario.enums.TipoDocumento;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "aceites_usuario",
        uniqueConstraints = {
                @UniqueConstraint(
                        columnNames = {
                                "usuario_id",
                                "tipo_documento",
                                "versao_documento"
                        }
                )
        }
)
public class AceiteUsuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 30)
    private TipoDocumento tipoDocumento;

    @Column(name = "versao_documento", nullable = false, length = 30)
    private String versaoDocumento;

    @CreationTimestamp
    @Column(name = "aceito_em", nullable = false, updatable = false)
    private Instant aceitoEm;

    public AceiteUsuario(
            Usuario usuario,
            TipoDocumento tipoDocumento,
            String versaoDocumento
    ) {
        this.usuario = usuario;
        this.tipoDocumento = tipoDocumento;
        this.versaoDocumento = versaoDocumento;
    }

}
