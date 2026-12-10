package com.adote_me.api.shared.exception;

public record ErroCampo(
        String field,
        String message
) {
}
