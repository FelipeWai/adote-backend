package com.adote_me.api.shared.email.exception;

public class EmailEnvioException extends RuntimeException {

    public enum Motivo {
        TEMPLATE, MENSAGEM, COMUNICACAO, RESPOSTA_HTTP
    }

    private final Motivo motivo;
    private final int status;

    public EmailEnvioException(Motivo motivo) {
        this(motivo, 0);
    }

    public EmailEnvioException(Motivo motivo, int status) {
        super("Falha no envio de e-mail (" + motivo + ")");
        this.motivo = motivo;
        this.status = status;
    }

    public String motivo() {
        return status == 0 ? motivo.name() : motivo.name() + " " + status;
    }
}
