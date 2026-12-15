package com.adote_me.api.shared.email.resend;

import java.util.List;

public record ResendEmailRequest(
        String from,
        List<String> to,
        String subject,
        String html
) {

    @Override
    public String toString() {
        return "ResendEmailRequest[REDACTED]";
    }
}