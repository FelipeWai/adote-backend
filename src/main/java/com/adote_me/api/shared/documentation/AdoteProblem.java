package com.adote_me.api.shared.documentation;

import com.adote_me.api.shared.exception.CodigoErro;
import com.adote_me.api.shared.exception.ErroCampo;
import io.swagger.v3.oas.annotations.media.Schema;

import java.net.URI;
import java.util.List;

@Schema(description = "Erro da API no formato Problem Detail.")
public record AdoteProblem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) URI type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String detail,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri-reference") URI instance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CodigoErro code,
        @Schema(description = "Erros por campo na resposta DADOS_INVALIDOS.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        List<ErroCampo> errors
) {
}
