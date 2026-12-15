package com.adote_me.api.usuario.ativacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record ReenvioAtivacaoRequest(
        @Schema(example = "contato@example.org")
        @NotBlank @Email @Size(max = 255)
        String email
) {
    @Override
    public String toString() {
        return "ReenvioAtivacaoRequest[omitido]";
    }
}
