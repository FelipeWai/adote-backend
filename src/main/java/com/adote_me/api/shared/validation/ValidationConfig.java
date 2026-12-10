package com.adote_me.api.shared.validation;

import jakarta.validation.MessageInterpolator;
import org.springframework.boot.validation.MessageInterpolatorFactory;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Locale;

@Configuration(proxyBeanMethods = false)
public class ValidationConfig {

    private static final Locale PORTUGUESE_BRAZIL = Locale.forLanguageTag("pt-BR");

    @Bean
    ValidationConfigurationCustomizer validationMessageLocale(MessageSource messageSource) {
        return configuration -> {
            MessageInterpolator delegate = new MessageInterpolatorFactory(messageSource).getObject();
            configuration.messageInterpolator(new MessageInterpolator() {
                @Override
                public String interpolate(String template, Context context) {
                    return delegate.interpolate(template, context, PORTUGUESE_BRAZIL);
                }

                @Override
                public String interpolate(String template, Context context, Locale locale) {
                    return interpolate(template, context);
                }
            });
        };
    }
}
