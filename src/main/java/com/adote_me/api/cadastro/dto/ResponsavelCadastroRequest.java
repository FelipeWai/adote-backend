package com.adote_me.api.cadastro.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.br.CPF;

public record ResponsavelCadastroRequest(
        @NotBlank
        @Size(max = 255)
        String nome,

        @NotBlank
        @Pattern(regexp = "^[0-9]{11}$")
        @CPF
        String cpf,

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Size(min = 8, max = 128)
        @Schema(format = "password", accessMode = Schema.AccessMode.WRITE_ONLY)
        String senha
) {

    @Override
    public String toString() {
        return "ResponsavelCadastroRequest[dadosProtegidos]";
    }
}
