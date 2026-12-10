package com.adote_me.api.cadastro.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CadastroRequest(

        @NotNull
        @Valid
        OngCadastroRequest ong,

        @NotNull
        @Valid
        EnderecoCadastroRequest endereco,

        @NotNull
        @Valid
        ResponsavelCadastroRequest responsavel,

        @NotEmpty
        List<@NotNull @Valid AceiteCadastroRequest> aceites

) {
}
