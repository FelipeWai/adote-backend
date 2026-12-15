package com.adote_me.api.shared.email;

public record EmailMessage(
        String to,
        String subject,
        String html
) {
    @Override
    public String toString() {
        return "EmailMessage[REDACTED]";
    }
}
