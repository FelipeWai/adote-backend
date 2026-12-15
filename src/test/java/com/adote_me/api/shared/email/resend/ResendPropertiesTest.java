package com.adote_me.api.shared.email.resend;

import com.adote_me.api.shared.config.FrontendProperties;
import com.adote_me.api.shared.email.EmailConfig;
import com.adote_me.api.shared.email.EmailProperties;
import com.adote_me.api.shared.email.EmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ResendPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfig.class)
            .withPropertyValues("spring.profiles.active=prod", "RESEND_API_KEY=test-marker", "EMAIL_FROM=adote@example.org",
                    "FRONTEND_BASE_URL=https://example.org/app");

    private final ApplicationContextRunner configured = runner
            .withBean(LocalValidatorFactoryBean.class)
            .withUserConfiguration(ResendConfig.class, EmailConfig.class)
            .withPropertyValues("EMAIL_ENABLED=true", "EMAIL_LOGO_URL=https://example.org/logo.png");

    @EnableConfigurationProperties({ResendProperties.class, FrontendProperties.class, EmailProperties.class})
    static class PropertiesConfig {
    }

    @Test
    void shouldBindSettingsWithoutPrintingKey() {
        runner.run(context -> {
            var resend = context.getBean(ResendProperties.class);
            assertThat(resend.apiKey()).isEqualTo("test-marker");
            assertThat(resend.from()).isEqualTo("adote@example.org");
            assertThat(resend.toString()).doesNotContain("test-marker");
            assertThat(resend.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            assertThat(resend.readTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(context.getBean(FrontendProperties.class).baseUrl()).isEqualTo("https://example.org/app");
        });
    }

    @Test
    void shouldAllowIndependentTimeoutOverrides() {
        runner.withPropertyValues("adote.email.resend.connect-timeout=750ms",
                "adote.email.resend.read-timeout=3s").run(context -> {
            var resend = context.getBean(ResendProperties.class);
            assertThat(resend.connectTimeout()).isEqualTo(Duration.ofMillis(750));
            assertThat(resend.readTimeout()).isEqualTo(Duration.ofSeconds(3));
        });
    }

    @Test
    void shouldDisableWithoutCredentials() {
        configured.withPropertyValues("EMAIL_ENABLED=false", "RESEND_API_KEY=", "EMAIL_FROM=")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(EmailService.class)
                        .doesNotHaveBean("resendRestClient"));
    }

    @Test
    void shouldEnableWithValidSettings() {
        configured.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(EmailService.class);
            assertThat(context.getBean(EmailService.class)).isInstanceOf(ResendEmailService.class);
            assertThat(context.getBean(EmailProperties.class).logoUrl()).isEqualTo("https://example.org/logo.png");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "RESEND_API_KEY=", "RESEND_API_KEY=invalid marker", "EMAIL_FROM=", "EMAIL_FROM=bad", "EMAIL_FROM=user@localhost",
            "EMAIL_LOGO_URL=", "EMAIL_LOGO_URL=javascript:alert(1)", "EMAIL_LOGO_URL=http://example.org/logo",
            "EMAIL_LOGO_URL=https://127.0.0.1/logo", "FRONTEND_BASE_URL=", "FRONTEND_BASE_URL=/relative",
            "FRONTEND_BASE_URL=http://localhost:3000", "FRONTEND_BASE_URL=https://user@example.org",
            "FRONTEND_BASE_URL=https://example.org?x=1", "FRONTEND_BASE_URL=https://example.org/#fragment",
            "adote.email.resend.read-timeout=", "adote.email.resend.connect-timeout=0s",
            "adote.email.resend.read-timeout=-1s", "adote.email.resend.connect-timeout=1ns"
    })
    void shouldFailAtStartupWithoutPrintingCredentials(String invalid) {
        configured.withPropertyValues(invalid).run(context -> {
            assertThat(context).hasFailed();
            var stack = new StringWriter();
            context.getStartupFailure().printStackTrace(new PrintWriter(stack));
            assertThat(stack.toString()).doesNotContain("test-marker", "invalid marker");
        });
    }

    @Test
    void shouldAllowLocalHttpOnlyInDev() {
        var local = configured.withPropertyValues("spring.profiles.active=dev",
                "FRONTEND_BASE_URL=http://localhost:3000", "EMAIL_LOGO_URL=http://127.0.0.1/logo");
        local.run(context -> assertThat(context).hasNotFailed());
        local.withPropertyValues("FRONTEND_BASE_URL=http://example.org")
                .run(context -> assertThat(context).hasFailed());
        local.withPropertyValues("spring.profiles.active=dev,prod")
                .run(context -> assertThat(context).hasFailed());
    }
}
