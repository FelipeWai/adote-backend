package com.adote_me.api.usuario.ativacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ReenvioAtivacaoResponse(
        @Schema(example = "Caso exista uma conta elegível para ativação, um novo link poderá ser enviado.")
        String message
) {}
