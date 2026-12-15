package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import com.adote_me.api.usuario.enums.StatusUsuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.GeradorToken;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class AtivacaoContaService {

    private final GeradorToken geradorToken;
    private final TokenUsuarioRepository tokenUsuarioRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    @Transactional
    public void ativar(String tokenOriginal) {
        String hashTokenRecebido = geradorToken.calcularHash(tokenOriginal);

        Long idUsuario = tokenUsuarioRepository
                .findUsuarioIdByTokenHashAndFinalidade(
                        hashTokenRecebido,
                        FinalidadeToken.ATIVACAO_CONTA
                )
                .orElseThrow(TokenAtivacaoInvalidoException::new);

        Usuario usuario = usuarioRepository
                .findByIdForUpdate(idUsuario)
                .orElseThrow(TokenAtivacaoInvalidoException::new);

        TokenUsuario token = tokenUsuarioRepository
                .findByUsuarioIdAndFinalidade(
                    idUsuario,
                    FinalidadeToken.ATIVACAO_CONTA
                ).orElseThrow(TokenAtivacaoInvalidoException::new);

        Instant agora = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        if (!hashTokenRecebido.equals(token.getTokenHash()) ||
                usuario.getStatus() != StatusUsuario.PENDENTE ||
                !token.estaValido(agora)) {

            throw new TokenAtivacaoInvalidoException();
        }

        usuario.ativar();
        token.consumir(agora);
    }
}
