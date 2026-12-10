package com.adote_me.api.cadastro.dto;

import com.adote_me.api.usuario.enums.StatusUsuario;
import io.swagger.v3.oas.annotations.media.Schema;

public record CadastroResponse(
        Long ongId,
        Long usuarioId,
        @Schema(implementation = String.class, allowableValues = "PENDENTE")
        StatusUsuario status
) {
}