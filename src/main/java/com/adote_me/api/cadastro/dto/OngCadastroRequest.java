package com.adote_me.api.cadastro.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.br.CNPJ;

public record OngCadastroRequest(
        @NotBlank
        @Size(max = 255)
        String nome,

        @NotBlank
        @Pattern(regexp = "^[A-Z0-9]{12}[0-9]{2}$")
        @CNPJ(format = CNPJ.Format.ALPHANUMERIC)
        @Schema(description = "CNPJ numérico ou alfanumérico sem máscara, com dígitos verificadores válidos.")
        String cnpj,

        @NotBlank
        @Pattern(regexp = "^[0-9]{10,11}$")
        String telefone
) {
}
