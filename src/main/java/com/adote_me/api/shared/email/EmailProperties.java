package com.adote_me.api.shared.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("adote.email")
public record EmailProperties(
        String logoUrl,
        String allowedRecipients
) {
    @Override
    public String toString() {
        return "EmailProperties[REDACTED]";
    }
}
