package com.adote_me.api.usuario.ativacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AtivacaoRequest(
        @Schema(example = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
        @NotBlank @Size(min = 43, max = 43) @Pattern(regexp = "[A-Za-z0-9_-]+")
        String token
) {
    @Override
    public String toString() {
        return "AtivacaoRequest[omitido]";
    }
}
