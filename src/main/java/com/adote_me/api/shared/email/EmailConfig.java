package com.adote_me.api.shared.email;

import com.adote_me.api.shared.email.resend.ResendEmailService;
import com.adote_me.api.shared.email.resend.ResendProperties;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "adote.email.enabled", havingValue = "true")
public class EmailConfig {

    @Bean
    EmailService emailService(@Qualifier("resendRestClient") RestClient client, ResendProperties resend,
                              EmailProperties email, Environment environment, Validator validator) {
        // Somente o serviço final é injetável. Em dev o transporte fica privado ao decorator.
        EmailService transporte = new ResendEmailService(client, resend);
        if (environment.matchesProfiles("dev")) {
            return new EmailDevService(transporte, email.allowedRecipients(), validator);
        }
        return transporte;
    }
}
