package com.adote_me.api.usuario.ativacao.email;

import com.adote_me.api.shared.config.FrontendProperties;
import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailProperties;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.shared.email.exception.EmailEnvioException.Motivo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@ConditionalOnProperty(name = "adote.email.enabled", havingValue = "true")
public class EmailAtivacaoService {

    private static final String ASSUNTO =
            "Ative sua conta na AdotE";

    private static final Pattern PLACEHOLDER_PATTERN =
            Pattern.compile("\\{\\{(nome|linkAtivacao|logoUrl)\\}\\}");

    private final EmailService emailService;
    private final FrontendProperties frontendProperties;
    private final EmailProperties emailProperties;

    private final String template;

    public EmailAtivacaoService(EmailService emailService, FrontendProperties frontendProperties,
                                EmailProperties emailProperties,
                                @Value("classpath:templates/email/ativacao-conta.html") Resource resource) {
        this.emailService = emailService;
        this.frontendProperties = frontendProperties;
        this.emailProperties = emailProperties;
        try {
            template = resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new EmailEnvioException(Motivo.TEMPLATE);
        }
        String restante = PLACEHOLDER_PATTERN.matcher(template).replaceAll("");
        if (!template.contains("{{nome}}") || !template.contains("{{linkAtivacao}}")
                || !template.contains("{{logoUrl}}") || restante.contains("{{") || restante.contains("}}")) {
            throw new EmailEnvioException(Motivo.TEMPLATE);
        }
    }

    public void enviar(String email, String nome, String tokenOriginal) {
        if (email == null || email.isBlank() || nome == null || tokenOriginal == null || tokenOriginal.isBlank()) {
            throw new EmailEnvioException(Motivo.MENSAGEM);
        }
        String base = frontendProperties.baseUrl().replaceFirst("/+$", "");
        String link = base + "/ativar-conta?token=" + UriUtils.encode(tokenOriginal, StandardCharsets.UTF_8);
        Map<String, String> valores = Map.of(
                "nome", nome,
                "linkAtivacao", link,
                "logoUrl", emailProperties.logoUrl()
        );
        String html = PLACEHOLDER_PATTERN.matcher(template)
                .replaceAll(match -> Matcher.quoteReplacement(
                        HtmlUtils.htmlEscape(valores.get(match.group(1)), StandardCharsets.UTF_8.name())
                ));
        emailService.enviar(new EmailMessage(email, ASSUNTO, html));
    }
}
