package com.adote_me.api.usuario.ativacao;

import com.adote_me.api.usuario.ativacao.documentation.AtivacaoContaApi;
import com.adote_me.api.usuario.ativacao.dto.AtivacaoRequest;
import com.adote_me.api.usuario.ativacao.dto.ReenvioAtivacaoRequest;
import com.adote_me.api.usuario.ativacao.dto.ReenvioAtivacaoResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/auth/ativacao", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
public class AtivacaoContaController implements AtivacaoContaApi {

    private final AtivacaoContaService ativacao;
    private final ReenvioAtivacaoService reenvio;

    @Override
    @PostMapping
    public ResponseEntity<Void> ativar(@RequestBody @Valid AtivacaoRequest request) {
        ativacao.ativar(request.token());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PostMapping("/reenviar")
    public ResponseEntity<ReenvioAtivacaoResponse> reenviar(@RequestBody @Valid ReenvioAtivacaoRequest request) {
        reenvio.reenviar(request.email());
        return ResponseEntity.accepted().body(new ReenvioAtivacaoResponse(
                "Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."
        ));
    }
}
