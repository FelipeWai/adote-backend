package com.adote_me.api.shared.email;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Slf4j
final class EmailDevService implements EmailService {

    private static final String PREFIXO = "[DEV] ";
    private final EmailService transporte;
    private final Set<String> autorizados;

    EmailDevService(EmailService transporte, String lista, Validator validator) {
        this.transporte = transporte;
        this.autorizados = validarLista(lista, validator);
    }

    @Override
    public void enviar(EmailMessage mensagem) {
        if (mensagem.to() == null || !autorizados.contains(normalizar(mensagem.to()))) {
            log.warn("Envio bloqueado pela política de destinatários de desenvolvimento.");
            return;
        }
        String assunto = mensagem.subject();
        if (!assunto.startsWith(PREFIXO)) {
            assunto = PREFIXO + assunto;
        }
        transporte.enviar(new EmailMessage(mensagem.to(), assunto, mensagem.html()));
    }

    private static Set<String> validarLista(String lista, Validator validator) {
        if (lista == null || lista.isBlank()) {
            return Set.of();
        }
        Set<String> enderecos = new HashSet<>();
        for (String item : lista.split(",", -1)) {
            String email = normalizar(item);
            if (!validator.validateValue(Destinatario.class, "email", email).isEmpty()
                    || email.lastIndexOf('.') < email.lastIndexOf('@')) {
                throw new IllegalStateException("Configuração inválida em EMAIL_ALLOWED_RECIPIENTS");
            }
            enderecos.add(email);
        }
        return Set.copyOf(enderecos);
    }

    private static String normalizar(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private record Destinatario(@NotBlank @Email @Size(max = 255) String email) {}
}
