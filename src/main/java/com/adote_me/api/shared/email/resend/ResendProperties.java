package com.adote_me.api.shared.email.resend;

import jakarta.validation.constraints.Email;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("adote.email.resend")
public record ResendProperties(
        String apiKey,
        @Email String from,
        Duration connectTimeout,
        Duration readTimeout
) {

    @Override
    public String toString() {
        return "ResendProperties[connectTimeout=" + connectTimeout + ", readTimeout=" + readTimeout + "]";
    }
}
