package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import com.adote_me.api.usuario.entity.TokenUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.enums.FinalidadeToken;
import com.adote_me.api.usuario.enums.StatusUsuario;
import com.adote_me.api.usuario.repository.TokenUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ReenvioAtivacaoService {

    private static final Duration COOLDOWN_REENVIO = Duration.ofSeconds(60);

    private final UsuarioRepository usuarioRepository;
    private final TokenUsuarioRepository tokenUsuarioRepository;
    private final TokenUsuarioService tokenUsuarioService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public void reenviar(String email) {
        String emailNormalizado = email.strip()
                .toLowerCase(Locale.ROOT);

        Optional<Usuario> usuarioOptional =
                usuarioRepository.findByEmailForUpdate(emailNormalizado);

        if (usuarioOptional.isEmpty()) {
            return;
        }

        Usuario usuario = usuarioOptional.get();

        if (usuario.getStatus() != StatusUsuario.PENDENTE) {
            return;
        }

        Optional<TokenUsuario> token = tokenUsuarioRepository.findByUsuarioIdAndFinalidade(
                usuario.getId(),
                FinalidadeToken.ATIVACAO_CONTA
        );

        if (token.isPresent()){
            Instant agora = clock.instant().truncatedTo(ChronoUnit.MICROS);
            Instant proximoReenvioPermitido = token.get().getGeradoEm().plus(COOLDOWN_REENVIO);

            if (agora.isBefore(proximoReenvioPermitido)){
                return;
            }
        }

        String tokenOriginal = tokenUsuarioService.emitirTokenAtivacao(usuario);

        eventPublisher.publishEvent(
                new TokenAtivacaoEmitidoEvent(
                        usuario.getEmail(),
                        usuario.getNome(),
                        tokenOriginal
                )
        );
    }
}
