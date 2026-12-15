package com.adote_me.api.usuario.ativacao.event;

public record TokenAtivacaoEmitidoEvent(
        String email,
        String nome,
        String tokenOriginal
) {

    @Override
    public String toString() {
        return "TokenAtivacaoEmitidoEvent[REDACTED]";
    }
}