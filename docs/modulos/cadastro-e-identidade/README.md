# Cadastro e identidade

O cadastro público de ONGs está disponível em `POST /ongs`. Consulte o [guia da ativação e do reenvio](ativacao.md). A gestão do perfil, a autenticação definitiva e a recuperação de conta seguem no [roteiro](../../produto/roadmap.md).

A especificação gerada pelo Springdoc e o exemplo executável do cadastro estão disponíveis no Swagger UI em desenvolvimento. [Instruções de acesso](../../../README.md#swagger-e-openapi)

## Contrato HTTP

Envie `Content-Type: application/json`. Para aceitar ambos os formatos de resposta, omita `Accept` ou informe `Accept: application/json, application/problem+json`. A rota produz `application/json` no sucesso. Um `Accept` que exclui JSON, incluindo `application/problem+json` sozinho, recebe `406` antes de chamar o serviço.

| Objeto de entrada | Campos |
|---|---|
| `ong` | `nome` obrigatório até 255, `cnpj` com 14 posições, `telefone` com 10 ou 11 dígitos. |
| `endereco` | `cep` com 8 dígitos, `logradouro` até 255, `numero` até 20, `cidade` até 100 e `uf` com sigla brasileira maiúscula. `complemento` e `bairro` são opcionais e aceitam até 100 cada. |
| `responsavel` | `nome` obrigatório até 255, `cpf` com 11 dígitos, `email` válido até 255 e `senha` entre 8 e 128 unidades UTF-16. |
| `aceites` | Lista obrigatória com o aceite de `POLITICA_PRIVACIDADE`. Cada item informa `tipoDocumento` e `versaoDocumento`, com versão não vazia de até 30. |

O sucesso retorna `201 Created` com `ongId`, `usuarioId` e `status: PENDENTE`. A resposta omite senha e hash. A conta é criada com cargo `RESPONSAVEL` e o e-mail normalizado do responsável também inicializa o contato institucional da ONG.

## Validação e normalização

O controller aplica Jakarta Bean Validation aos DTOs e seus objetos aninhados. O Hibernate Validator verifica os dígitos de controle do CPF e do CNPJ. O CNPJ aceita tanto o formato numérico quanto o alfanumérico, sem máscara, com letras maiúsculas e dois dígitos finais. CPF e CEP também chegam sem máscara.

`CadastroNormalizer` remove espaços externos dos nomes da ONG e do responsável, logradouro, número, cidade, complemento e bairro. Complemento e bairro vazios após essa etapa viram `null`. O e-mail vai para minúsculas com `Locale.ROOT`. CNPJ, CPF, telefone, CEP, UF, senha e aceites são preservados. O serviço revalida os DTOs normalizados. `ValidationConfig` força mensagens de Bean Validation em português brasileiro no MVC e na validação programática.

`AceiteValidator` exige a versão efetiva de `adote.documentos.politica-privacidade.versao-vigente`, hoje configurada como `1.0`, e rejeita aceites duplicados e tipos indisponíveis. `TERMOS_USO` existe na modelagem e permanece indisponível no cadastro.

## Senha e segurança

A senha deve conter pelo menos um caractere que satisfaça `@NotBlank`, dentro do intervalo de comprimento do DTO. A implementação preserva espaços e sequências Unicode e dispensa regras de composição. `SecurityConfig` usa `Argon2PasswordEncoder` com Argon2id, salt aleatório de 16 bytes, hash de 32 bytes, memória de 19 MiB (19.456 KiB), duas iterações e paralelismo 1.

A configuração temporária usa sessões stateless, HTTP Basic, CSRF desabilitado e libera `POST /ongs`, `POST /auth/ativacao`, `POST /auth/ativacao/reenviar` e despachos de erro. A documentação depende do profile. As demais requisições exigem autenticação. JWT continua pendente.

## Persistência e transação

`CadastroService` consulta a existência do CNPJ e do e-mail e persiste ONG, endereço, usuário, aceite e hash do token em uma única transação. `TokenUsuarioService` usa `TokenUsuarioRepository` para a emissão. `OngRepository`, `EnderecoOngRepository`, `UsuarioRepository` e `AceiteUsuarioRepository` persistem as entidades correspondentes. O endereço e o usuário referenciam a ONG e o aceite referencia o usuário. O schema limita cada ONG a um endereço e um responsável e admite múltiplos aceites distintos por usuário. O Hibernate valida o schema aplicado pelo Flyway.

Uma falha de persistência provoca rollback integral. Em concorrência, as constraints de unicidade do PostgreSQL protegem o CNPJ e o e-mail mesmo quando duas requisições passam pelas consultas de existência. [Modelagem](../../banco-de-dados/modelagem-cadastro.md) · [ADR de atomicidade](../../arquitetura/adr/0004-atomicidade-cadastro.md)

## Erros

`GlobalExceptionHandler` traduz falhas de cadastro em `application/problem+json`, conforme a negociação da resposta. O contrato inclui `type`, `title`, `status`, `detail`, `instance` e `code`, cujo valor vem de `CodigoErro`. `ProblemDetailMvcConfig` fixa `type` em `about:blank` e usa o caminho da requisição, sem a query string, em `instance`.

| HTTP | Código | Situação |
|---|---|---|
| 400 | `DADOS_INVALIDOS` | Falha do Bean Validation no MVC ou após normalização, encapsulada no serviço em `DadosInvalidosException`. Inclui `errors` com objetos `ErroCampo` (`field` e `message`). |
| 400 | `REQUISICAO_INVALIDA` | Corpo ausente, malformado ou incompatível com os DTOs. |
| 400 | `ACEITE_INVALIDO` | Aceite obrigatório ausente na lista, tipo indisponível, duplicidade de tipo ou versão divergente. |
| 409 | `CNPJ_JA_CADASTRADO` | Duplicidade detectada pelo serviço ou SQLSTATE `23505` na constraint `uq_ongs_cnpj`. |
| 409 | `EMAIL_JA_CADASTRADO` | Duplicidade detectada pelo serviço ou SQLSTATE `23505` na constraint `uq_usuarios_email`. |
| 415 | `TIPO_CONTEUDO_NAO_SUPORTADO` | Formato de entrada incompatível. O header `Accept` informado pelo MVC é preservado. |
| 500 | `ERRO_INTERNO` | Falha inesperada ou de integridade sem mapeamento público específico. |

O handler registra a classe e o primeiro ponto da pilha das falhas internas, com detalhe genérico na resposta. Erros nativos do MVC, como `406`, seguem o tratamento do framework. O handler também propaga exceções de autenticação, autorização e status HTTP nativo para os mecanismos correspondentes do Spring.

Consulte a [validação da demanda 0003](../../demandas/0003-implementacao-cadastro/validacao.md) para as evidências da entrega.
