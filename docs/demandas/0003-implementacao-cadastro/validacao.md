# Validação da demanda 0003

## Suíte automatizada

A demanda entregou 11 etapas técnicas e acrescentou 185 casos aos 82 da suíte inicial. A execução final completa com `.\mvnw.cmd test` totalizou **267 aprovados, zero falhas, zero erros e zero ignorados** em 30,752 s de tempo Maven. O [guia de testes](../../desenvolvimento/testes.md) descreve ferramentas, cobertura por classe e execução.

`CadastroIntegrationTest` acrescentou 11 casos e percorre o fluxo real do MockMvc ao PostgreSQL, incluindo filtros de segurança, serviço, repositories e Hibernate. As consultas independentes com `JdbcTemplate` observam o estado após o encerramento da transação da requisição.

- O cadastro válido retorna `201`. Os quatro registros confirmam os IDs da resposta, os vínculos, a normalização, o hash Argon2id, os timestamps e o aceite vigente.
- Duplicidades sequenciais de CNPJ e e-mail, incluindo variação de caixa, retornam `409`. DTO inválido, versão incorreta, tipo de documento indisponível e `Accept` incompatível são rejeitados sem novas gravações.
- Um trigger `AFTER INSERT` em `aceites_usuario` confirma a presença dos três registros anteriores na transação e induz `P0001`. O endpoint retorna `500 ERRO_INTERNO`. A comparação das quatro tabelas confirma rollback integral e preservação do cadastro preexistente. O trigger e sua função são removidos em `finally`.
- Nas duas disputas, um lock `SHARE` em `ongs` permite as consultas de existência e segura as duas inserções até que ambas apareçam em `pg_locks`. Uma requisição retorna `201` e a outra `409`, com apenas um cadastro completo. A exceção do driver confirma SQLSTATE `23505` e o nome da constraint esperada em cada teste, `uq_ongs_cnpj` ou `uq_usuarios_email`.

## Validação manual

O desenvolvedor aprovou seis cenários, usando Postman para as requisições e DBeaver para conferir o banco de desenvolvimento.

| Cenário | Resultado |
|---|---|
| Cadastro válido | HTTP `201` |
| Verificação da persistência | Aprovado |
| CNPJ duplicado | HTTP `409` · `CNPJ_JA_CADASTRADO` |
| E-mail duplicado | HTTP `409` · `EMAIL_JA_CADASTRADO` |
| Múltiplos campos inválidos | HTTP `400` · `DADOS_INVALIDOS` |
| Versão inválida da política de privacidade | HTTP `400` · `ACEITE_INVALIDO` |

| Tabela | Registros ao final |
|---|---:|
| `ongs` | 1 |
| `enderecos_ong` | 1 |
| `usuarios` | 1 |
| `aceites_usuario` | 1 |
| `tokens_usuario` | 0 |

As requisições rejeitadas não criaram registros adicionais. O desenvolvedor verificou os relacionamentos, a normalização do e-mail, os timestamps e o formato do hash Argon2id.


## Etapa 12 — Swagger e OpenAPI

A execução específica de `OpenApi*Test` aprovou 9 casos em 17,283 s. A suíte completa aprovou **276 testes** em 29,071 s, com zero falhas, zero erros e zero ignorados. Os 267 casos da etapa de cadastro continuaram passando.

Os testes conferem a especificação gerada, a disponibilidade de JSON, YAML e Swagger UI no perfil `dev`, a desabilitação fora desse perfil, os limites de acesso anônimo, os schemas reutilizados, os exemplos e a negociação efetiva do exemplo de cadastro no MVC.


A aplicação completa iniciou em localhost com o perfil `dev` e PostgreSQL local. A verificação HTTP confirmou `302` em `/swagger-ui.html`, `200` na UI, no JavaScript, na configuração do Swagger e nos documentos OpenAPI JSON e YAML, e `401` para `GET /ongs` anônimo. A conferência foi feita via HTTP.

O Graphify atualizou a extração estrutural Java e identificou a relação de implementação entre `CadastroController` e `CadastroApi`. A execução preservou a extração semântica existente e registrou a ausência do parser SQL.

### Ajustes após a revisão técnica

O `OperationCustomizer` vincula o exemplo ao método de cadastro definido por `CadastroApi`. Um teste unitário confirma que um método homônimo de outro controller permanece sem o exemplo. O teste MVC verifica os aceites do exemplo com o `AceiteValidator` real e confirma que o schema do `201` documenta apenas `PENDENTE`.

A execução específica de `*OpenApi*Test` aprovou **10 testes** em 16,460 s. A suíte completa aprovou **277 testes** em 26,096 s, com zero falhas, zero erros e zero ignorados.
