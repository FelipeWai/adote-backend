package com.adote_me.api.cadastro.dto;

import com.adote_me.api.usuario.enums.TipoDocumento;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AceiteCadastroRequest(
        @NotNull
        @Schema(implementation = String.class, allowableValues = "POLITICA_PRIVACIDADE")
        TipoDocumento tipoDocumento,

        @NotBlank
        @Size(max = 30)
        String versaoDocumento
) {
}
