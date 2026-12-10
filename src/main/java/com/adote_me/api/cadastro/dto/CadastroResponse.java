package com.adote_me.api.cadastro.dto;

import com.adote_me.api.usuario.enums.StatusUsuario;

public record CadastroResponse(
        Long ongId,
        Long usuarioId,
        StatusUsuario status
) {
}