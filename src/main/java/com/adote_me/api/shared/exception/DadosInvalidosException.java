package com.adote_me.api.shared.exception;

import jakarta.validation.ConstraintViolation;
import lombok.Getter;

import java.util.Set;

@Getter
public class DadosInvalidosException extends RuntimeException {

    private final Set<ConstraintViolation<?>> constraintViolations;

    public DadosInvalidosException(
            Set<? extends ConstraintViolation<?>> constraintViolations
    ) {
        super("Um ou mais campos da requisição são inválidos.");

        this.constraintViolations = Set.copyOf(constraintViolations);
    }
}