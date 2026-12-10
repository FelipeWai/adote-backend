package com.adote_me.api.cadastro.dto;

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
        String cnpj,

        @NotBlank
        @Pattern(regexp = "^[0-9]{10,11}$")
        String telefone
) {
}
