package com.adote_me.api.usuario.ativacao.documentation;

import com.adote_me.api.shared.documentation.AdoteProblem;
import com.adote_me.api.usuario.ativacao.dto.AtivacaoRequest;
import com.adote_me.api.usuario.ativacao.dto.ReenvioAtivacaoRequest;
import com.adote_me.api.usuario.ativacao.dto.ReenvioAtivacaoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Ativação")
@ApiResponse(responseCode = "406", description = "Accept incompatível.", content = @Content)
@ApiResponse(responseCode = "415", description = "Informe application/json.",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = AdoteProblem.class)))
@ApiResponse(responseCode = "429", description = "LIMITE_REQUISICOES_EXCEDIDO por IP.",
        headers = @Header(name = "Retry-After", description = "Espera em segundos.", schema = @Schema(type = "integer")),
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = AdoteProblem.class)))
@ApiResponse(responseCode = "500", description = "Erro interno.",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = AdoteProblem.class)))
public interface AtivacaoContaApi {

    @Operation(summary = "Ativar conta pendente", description = "Link de uso único válido por 24 horas. Sem login.")
    @ApiResponse(responseCode = "204", description = "Conta ativada.", content = @Content)
    @ApiResponse(responseCode = "400", description = "Corpo inválido ou TOKEN_ATIVACAO_INVALIDO.",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = AdoteProblem.class)))
    ResponseEntity<Void> ativar(AtivacaoRequest request);

    @Operation(summary = "Solicitar outro link", description = """
            Resposta idêntica para contas inexistentes, inelegíveis ou em espera (60 s).
            Não confirma envio ou entrega. O envio síncrono pode alterar a latência.
            """)
    @ApiResponse(responseCode = "202", description = "Solicitação recebida.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReenvioAtivacaoResponse.class)))
    @ApiResponse(responseCode = "400", description = "Corpo ou e-mail inválido.",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = AdoteProblem.class)))
    ResponseEntity<ReenvioAtivacaoResponse> reenviar(ReenvioAtivacaoRequest request);
}
