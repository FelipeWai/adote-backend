# Validação da demanda 0004

## Resultado do encerramento

Em 15/12/2026, o Maven Wrapper executou `clean test` com 530 testes aprovados, sem falhas, erros ou ignorados. A suíte inclui a regressão do assunto no payload HTTP. O comando `git diff --check` passou. A implementação recebeu aprovação técnica para integração em `develop`. A validação de produção continua pendente.

## Evidências locais

Na branch feat/ativacao-conta com Java 21, Spring Boot 4.2.0, Maven Wrapper e Docker, as suítes das etapas 08 e 09 passaram com 473 e 484 casos respectivamente. A primeira execução limpa da etapa 10 acusou ausência de type em 429. O filtro passou a definir about:blank explicitamente. Após correção, `./mvnw.cmd clean test` concluiu com 485 testes, zero falhas, erros ou ignorados. O comando `git diff --check` passou.

| Camada | Evidência verificada |
|---|---|
| MVC e Security | AtivacaoContaControllerTest cobre DTOs, delegação, 204, 202, erros, proteção das rotas, manipulação de headers, limites e Retry-After. OpenApiEnabledTest e OpenApiDisabledTest conferem os profiles. |
| Tempo e memória | LimitePorIpTest controla o relógio e verifica reposição, teto após manutenção, expiração e concorrência. |
| HTTP e PostgreSQL 17 | CadastroAtivacaoIntegrationTest verifica as cinco tabelas, evento, commit, HTML capturado, consumo, replay, renovação, contas inelegíveis, falha de envio e bloqueio sem mutação. CadastroIntegrationTest cobre envio desligado, conflitos e rollback. |
| Disputas | AtivacaoContaServiceIntegrationTest e ReenvioAtivacaoServiceIntegrationTest usam transações reais, inclusive disputas cruzadas. TokenUsuarioServiceIntegrationTest cobre emissão transacional. |
| Provedor | ResendEmailServiceTest usa loopback ou interceptação. Os testes originais de cadastro e reenvio substituem EmailService. CadastroEmailDevIntegrationTest usa o serviço real e intercepta a fábrica de requisições HTTP. Falhas controladas de configuração e transporte produzem logs esperados. |

O nível de org.hibernate.orm.jdbc.error passou a ERROR porque o WARN de conflito incluía valores das chaves. A execução final não exibiu esses detalhes. Mantêm-se logs sanitizados da aplicação. A redução de diagnóstico requer atenção na operação.

## Grafo e limites

A atualização AST funcionou com o Python de graphify-out/.graphify_python fora do sandbox. O Graphify reportou 1446 nós, 4316 arestas e 74 comunidades. Faltou tree_sitter_sql para as seis migrations. O POM não contribuiu símbolos. Houve avisos de metadados de README.md e de nós preservados. O grafo não substitui a leitura de migrations e configuração. Não foram instalados pacotes.

## Complementos de segurança e integração local

O desenvolvedor confirmou a validação manual da integração real com o Resend antes dos complementos. Os testes automatizados dos complementos não enviaram mensagens reais. O build limpo conjunto com Maven Wrapper passou com 529 testes, zero falhas, erros ou ignorados.

- EmailConfigTest confere normalização, lista vazia e inválida, combinação de profiles, assunto, atributos, logs e resolução do serviço. CadastroEmailDevIntegrationTest comprova no PostgreSQL que a emissão e a renovação persistem após o bloqueio sem chamar RestClient.
- CorsConfigTest confere origens, HTTPS e configuração. CorsSecurityTest verifica a ordem dos filtros, respostas com e sem Origin, preflights, 400, 401 e 429. AtivacaoContaControllerTest verifica o bloqueio cross-origin com lista vazia. O profile test usa lista vazia para isolar a suíte da configuração local.
- A atualização incremental do Graphify passou a 1522 nós, 4552 arestas e 93 comunidades. Permanecem os avisos sobre SQL, metadados e nós preservados.

## Verificação do assunto em desenvolvimento

As mensagens individuais recentes tinham o prefixo correto, embora a mesma conversa incluísse uma mensagem anterior sem ele. A verificação deve usar o [assunto da mensagem individual](../../desenvolvimento/setup-local.md#como-conferir-o-assunto-de-uma-ativação). Não houve mudança no código de produção.

Na suíte de 529 testes, EmailConfigTest já exercitava o prefixo em contexto reduzido. O teste de cadastro em desenvolvimento só exercitava o bloqueio e substituía o RestClient. A regressão nova verifica no profile dev a instância de EmailDevService injetada, o evento e o JSON efetivamente escrito pelo RestClient após o cadastro. O transporte simulado não acessa o Resend. O caso bloqueado continua verificando 201, emissão, renovação e zero chamadas.

## Validações manuais confirmadas pelo desenvolvedor

- Cadastro de ONG com emissão do token, recebimento real do e-mail pelo Resend, ativação bem-sucedida e rejeição da reutilização do token consumido.
- Resposta genérica de reenvio para conta ativa e endereço inexistente.
- Renovação do token, rejeição do link anterior e ativação pelo novo link.
- Bloqueio por limite de requisições na ativação e no reenvio.
- Em dev, recebimento na caixa autorizada, prefixo `[DEV]` confirmado no painel do Resend, bloqueio de destinatário não autorizado e bloqueio de todos os envios com lista vazia.

A conversa agrupada no Gmail incluía uma mensagem antiga sem prefixo. O assunto individual das mensagens recentes estava correto. A investigação resultou em cobertura adicional de regressão e orientações de conferência, sem alteração do código de produção.

## Limites da validação

Não houve confirmação manual de CORS no navegador, expiração após 24 horas reais, header `Retry-After`, cooldown de 60 segundos em cenário totalmente isolado ou integração completa do frontend. Os testes automatizados cobrem a política CORS, a expiração com tempo controlado, o header e o limite temporal do reenvio. Consulte o [roteiro local](../../desenvolvimento/setup-local.md) e a [collection](postman.md).

## Pendências de integração e produção

- Implementar a rota `/ativar-conta` no frontend e integrar a ativação. Validar CORS no navegador e configurar as origens HTTPS explícitas de produção.
- Proteger o token nos logs, nas URLs, no histórico de navegação e em analytics. Remover a query antes de carregar recursos de terceiros.
- Definir proteção contra abuso de `POST /ongs` e configurar a fronteira de proxies confiáveis. As cotas em memória são locais, reiniciam com o processo e podem ser perdidas por expulsão. Múltiplas instâncias não compartilham contadores.
- Separar credenciais do Resend por ambiente e exigir envio habilitado e configurado no deploy. O padrão da aplicação continua desligado.
- Verificar duplicidades de hash antes de aplicar V6 em bases populadas, sem registrar hashes ou valores pessoais.
- Consultar as migrations diretamente. O Graphify não extraiu SQL por ausência de `tree_sitter_sql`. Permanecem os avisos sobre metadados e nós preservados.
