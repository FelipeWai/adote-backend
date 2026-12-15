package com.adote_me.api.usuario.ativacao.email;

import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@ConditionalOnProperty(name = "adote.email.enabled", havingValue = "true")
@RequiredArgsConstructor
public class EmailAtivacaoListener {

    private final EmailAtivacaoService emailAtivacaoService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoEmitirTokenAtivacao(TokenAtivacaoEmitidoEvent event) {
        try {
            emailAtivacaoService.enviar(
                    event.email(),
                    event.nome(),
                    event.tokenOriginal()
            );
        } catch (EmailEnvioException e) {
            log.warn("Falha no envio da ativação após commit. Motivo seguro {}", e.motivo());
        } catch (RuntimeException e) {
            // Impede que o callback transacional registre a exceção com dados da mensagem.
            log.error("Erro inesperado na ativação após commit. Tipo {}", e.getClass().getName());
        }
    }
}
