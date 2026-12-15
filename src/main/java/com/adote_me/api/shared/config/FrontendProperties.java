package com.adote_me.api.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("adote.frontend")
public record FrontendProperties(String baseUrl) {
}
