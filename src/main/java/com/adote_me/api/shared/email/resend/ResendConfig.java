package com.adote_me.api.shared.email.resend;

import com.adote_me.api.shared.config.FrontendProperties;
import com.adote_me.api.shared.email.EmailProperties;
import jakarta.validation.Validator;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Arrays;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "adote.email.enabled", havingValue = "true")
public class ResendConfig {

    @Bean
    HttpComponentsClientHttpRequestFactory resendRequestFactory(
            ResendProperties properties, EmailProperties email, FrontendProperties frontend,
            Environment environment, Validator validator) {
        require(properties.apiKey() != null && properties.apiKey().matches("[!-~]+"), "RESEND_API_KEY");
        require(properties.from() != null && !properties.from().isBlank()
                && validator.validate(properties).isEmpty()
                && properties.from().lastIndexOf('.') > properties.from().lastIndexOf('@'), "EMAIL_FROM");
        require(validTimeout(properties.connectTimeout()), "connect-timeout");
        require(validTimeout(properties.readTimeout()), "read-timeout");
        boolean dev = Arrays.equals(environment.getActiveProfiles(), new String[]{"dev"});
        require(validUrl(frontend.baseUrl(), dev, false), "FRONTEND_BASE_URL");
        require(validUrl(email.logoUrl(), dev, true), "EMAIL_LOGO_URL");

        var connection = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofMilliseconds(properties.connectTimeout().toMillis()))
                .setSocketTimeout(Timeout.ofMilliseconds(properties.readTimeout().toMillis()))
                .build();
        var manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connection)
                .build();
        var client = HttpClients.custom()
                .setConnectionManager(manager)
                .setDefaultRequestConfig(RequestConfig.custom().setAuthenticationEnabled(false).build())
                .disableAutomaticRetries()
                .disableRedirectHandling()
                .disableCookieManagement()
                .build();
        var factory = new HttpComponentsClientHttpRequestFactory(client);
        factory.setConnectionRequestTimeout(properties.connectTimeout());
        factory.setReadTimeout(properties.readTimeout());
        return factory;
    }

    @Bean
    RestClient resendRestClient(ResendProperties properties,
                                HttpComponentsClientHttpRequestFactory resendRequestFactory) {
        return RestClient.builder()
                .requestFactory(resendRequestFactory)
                .baseUrl("https://api.resend.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    private static boolean validTimeout(Duration timeout) {
        return timeout != null && timeout.compareTo(Duration.ofMillis(1)) >= 0
                && timeout.compareTo(Duration.ofMillis(Integer.MAX_VALUE)) <= 0;
    }

    private static boolean validUrl(String value, boolean dev, boolean logo) {
        if (value == null) {
            return false;
        }
        try {
            URI uri = new URI(value);
            String host = uri.getHost();
            if (host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535 || (!logo && uri.getRawQuery() != null)) {
                return false;
            }
            if (dev && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host))) {
                return "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            }
            return "https".equalsIgnoreCase(uri.getScheme()) && host.matches("(?i).+\\.[a-z][a-z0-9-]+")
                    && !host.matches("(?i).*\\.(localhost|local|internal)");
        } catch (URISyntaxException ignored) {
            return false;
        }
    }

    private static void require(boolean valid, String field) {
        if (!valid) {
            throw new IllegalStateException("Configuração de e-mail inválida em " + field);
        }
    }
}
