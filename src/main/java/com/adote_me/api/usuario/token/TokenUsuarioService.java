package com.adote_me.api.usuario.token;

import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TokenUsuarioService {

    private static final Duration VALIDADE_ATIVACAO =
            Duration.ofHours(24);

    private final GeradorToken geradorToken;
    private final TokenUsuarioRepository tokenUsuarioRepository;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public String emitirTokenAtivacao(Usuario usuario){
        String tokenOriginal = geradorToken.gerarToken();
        String tokenHash = geradorToken.calcularHash(tokenOriginal);

        Instant geradoEm = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        Instant expiraEm = geradoEm.plus(VALIDADE_ATIVACAO);

        Optional<TokenUsuario> tokenOptional =
                tokenUsuarioRepository.findByUsuarioIdAndFinalidade(
                        usuario.getId(),
                        FinalidadeToken.ATIVACAO_CONTA
                );

        if (tokenOptional.isEmpty()) {
            tokenUsuarioRepository.save(new TokenUsuario(
                    usuario,
                    FinalidadeToken.ATIVACAO_CONTA,
                    tokenHash,
                    geradoEm,
                    expiraEm
            ));

            return tokenOriginal;
        }

        TokenUsuario tokenAntigo = tokenOptional.get();
        tokenAntigo.renovar(
                tokenHash,
                geradoEm,
                expiraEm
        );

        return tokenOriginal;
    }

}
