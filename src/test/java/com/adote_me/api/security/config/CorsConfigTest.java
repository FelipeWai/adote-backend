package com.adote_me.api.security.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(CorsConfig.class)
            .withPropertyValues("spring.profiles.active=prod", "CORS_ALLOWED_ORIGINS=",
                    "FRONTEND_BASE_URL=https://frontend.example.org");

    @Test
    void deniesCrossOriginByDefaultEvenWhenFrontendIsConfigured() {
        runner.run(context -> {
            var config = context.getBean(UrlBasedCorsConfigurationSource.class)
                    .getCorsConfiguration(new MockHttpServletRequest("POST", "/ongs"));
            assertThat(config.getAllowedOrigins()).isEmpty();
            assertThat(config.checkOrigin("http://localhost:5173")).isNull();
            assertThat(config.checkOrigin("https://localhost:5173")).isNull();
            assertThat(config.checkOrigin("https://frontend.example.org")).isNull();
        });
    }

    @Test
    void bindsOnlyExplicitOriginsWithoutSpacesOrDuplicates() {
        runner.withPropertyValues("CORS_ALLOWED_ORIGINS=https://app.example.org , https://www.example.org:8443 , https://app.example.org")
                .run(context -> {
                    var config = context.getBean(UrlBasedCorsConfigurationSource.class)
                            .getCorsConfiguration(new MockHttpServletRequest("GET", "/private"));
                    assertThat(config.getAllowedOrigins()).containsExactly(
                            "https://app.example.org", "https://www.example.org:8443");
                    assertThat(config.checkOrigin("http://localhost:5173")).isNull();
                    assertThat(config.getAllowCredentials()).isFalse();
                    assertThat(config.getMaxAge()).isEqualTo(3600L);
                    assertThat(config.getAllowedMethods()).containsExactly("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
                    assertThat(config.getAllowedHeaders()).containsExactly("Authorization", "Content-Type", "Accept");
                    assertThat(config.getExposedHeaders()).containsExactly("Retry-After", "Location");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "https://*.example.org", "https://app.example.org,*", "null", "example.org",
            "http://example.org", "ftp://example.org", "https://user@example.org", "https://example.org/",
            "https://example.org/path", "https://example.org?x", "https://example.org#fragment",
            "https://example.org:0", "https://example.org:65536", "https://example.org:", "https://bad host",
            "http://localhost.example.org", "https://a.example.org,,https://b.example.org"})
    void rejectsInvalidOriginsEvenInDev(String value) {
        runner.withPropertyValues("spring.profiles.active=dev", "CORS_ALLOWED_ORIGINS=" + value)
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "http://127.0.0.1:5173", "http://[::1]:5173"})
    void acceptsHttpLoopbackOnlyInDev(String value) {
        var local = runner.withPropertyValues("CORS_ALLOWED_ORIGINS=" + value);
        local.run(context -> assertThat(context).hasFailed());
        local.withPropertyValues("spring.profiles.active=dev,prod").run(context -> assertThat(context).hasFailed());
        local.withPropertyValues("spring.profiles.active=dev").run(context -> assertThat(context).hasNotFailed());
    }
}
