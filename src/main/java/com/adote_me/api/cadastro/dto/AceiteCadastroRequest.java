package com.adote_me.api.cadastro.dto;

import com.adote_me.api.usuario.enums.TipoDocumento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AceiteCadastroRequest(
        @NotNull
        TipoDocumento tipoDocumento,

        @NotBlank
        @Size(max = 30)
        String versaoDocumento
) {
}
