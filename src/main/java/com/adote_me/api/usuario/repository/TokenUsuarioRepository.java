package com.adote_me.api.usuario.repository;

import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TokenUsuarioRepository extends JpaRepository<TokenUsuario,Long> {

    Optional<TokenUsuario> findByUsuarioIdAndFinalidade(
            Long usuarioId,
            FinalidadeToken finalidade
    );

    @Query("""
        SELECT t.usuario.id
        FROM TokenUsuario t
        WHERE t.tokenHash = :tokenHash
          AND t.finalidade = :finalidade
        """)
    Optional<Long> findUsuarioIdByTokenHashAndFinalidade(
            @Param("tokenHash") String tokenHash,
            @Param("finalidade") FinalidadeToken finalidade
    );

}
