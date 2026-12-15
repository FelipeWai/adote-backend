package com.adote_me.api.usuario.ativacao.exception;

public class TokenAtivacaoInvalidoException extends RuntimeException {

    public TokenAtivacaoInvalidoException() {
        super("O link de ativação é inválido ou não está mais disponível.");
    }
}