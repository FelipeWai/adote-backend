package com.adote_me.api.cadastro.documentation;

import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import com.adote_me.api.shared.documentation.AdoteProblem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

@Tag(name = "ONGs")
public interface CadastroApi {

    @Operation(
            summary = "Cadastrar uma ONG",
            description = """
                    Cadastro público da ONG, do endereço, do responsável e do aceite da política de privacidade
                    em uma única transação. O responsável inicia com cargo RESPONSAVEL e status PENDENTE.
                    O cadastro gera um token de ativação válido por 24 horas. Quando habilitado, o envio
                    é solicitado após o commit. O usuário permanece PENDENTE até a ativação.
                    Não são emitidos tokens de autenticação.

                    Informe application/json em Accept ou deixe o cabeçalho ausente.
                    Para aceitar os dois formatos, informe application/json, application/problem+json.
                    """
    )
    @ApiResponse(responseCode = "201", description = "Cadastro criado.",
            content = @Content(mediaType = APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = CadastroResponse.class),
                    examples = @ExampleObject(value = """
                            {"ongId":1,"usuarioId":1,"status":"PENDENTE"}
                            """)))
    @ApiResponse(responseCode = "400", description = "Dados inválidos, corpo ilegível ou aceite inválido.",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = AdoteProblem.class),
                    examples = {
                            @ExampleObject(name = "DADOS_INVALIDOS", value = """
                                    {"type":"about:blank","title":"Bad Request","status":400,
                                     "detail":"Um ou mais campos da requisição são inválidos.",
                                     "instance":"/ongs","code":"DADOS_INVALIDOS",
                                     "errors":[{"field":"responsavel.email",
                                                "message":"deve ser um endereço de e-mail bem formado"}]}
                                    """),
                            @ExampleObject(name = "REQUISICAO_INVALIDA", value = """
                                    {"type":"about:blank","title":"Bad Request","status":400,
                                     "detail":"O corpo da requisição é inválido ou está malformado.",
                                     "instance":"/ongs","code":"REQUISICAO_INVALIDA"}
                                    """),
                            @ExampleObject(name = "ACEITE_INVALIDO", value = """
                                    {"type":"about:blank","title":"Bad Request","status":400,
                                     "detail":"A versão informada da política de privacidade não corresponde à versão vigente.",
                                     "instance":"/ongs","code":"ACEITE_INVALIDO"}
                                    """)
                    }))
    @ApiResponse(responseCode = "406", description = "O cabeçalho Accept é incompatível com a operação.",
            content = @Content)
    @ApiResponse(responseCode = "409", description = "CNPJ ou e-mail já cadastrado.",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = AdoteProblem.class),
                    examples = {
                            @ExampleObject(name = "CNPJ_JA_CADASTRADO", value = """
                                    {"type":"about:blank","title":"Conflict","status":409,
                                     "detail":"CNPJ já cadastrado no sistema.",
                                     "instance":"/ongs","code":"CNPJ_JA_CADASTRADO"}
                                    """),
                            @ExampleObject(name = "EMAIL_JA_CADASTRADO", value = """
                                    {"type":"about:blank","title":"Conflict","status":409,
                                     "detail":"E-mail já cadastrado no sistema.",
                                     "instance":"/ongs","code":"EMAIL_JA_CADASTRADO"}
                                    """)
                    }))
    @ApiResponse(responseCode = "415", description = "Content-Type da requisição incompatível.",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = AdoteProblem.class),
                    examples = @ExampleObject(name = "TIPO_CONTEUDO_NAO_SUPORTADO", value = """
                            {"type":"about:blank","title":"Unsupported Media Type","status":415,
                             "detail":"O tipo de conteúdo da requisição não é suportado.",
                             "instance":"/ongs","code":"TIPO_CONTEUDO_NAO_SUPORTADO"}
                            """)))
    @ApiResponse(responseCode = "500", description = "Falha interna no cadastro.",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = AdoteProblem.class),
                    examples = @ExampleObject(name = "ERRO_INTERNO", value = """
                            {"type":"about:blank","title":"Internal Server Error","status":500,
                             "detail":"Ocorreu um erro interno. Tente novamente mais tarde.",
                             "instance":"/ongs","code":"ERRO_INTERNO"}
                            """)))
    ResponseEntity<CadastroResponse> cadastrarOng(CadastroRequest request);
}
