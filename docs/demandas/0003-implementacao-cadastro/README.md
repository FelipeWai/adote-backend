# Demanda 0003 — Implementação do cadastro

**Branch** `feat/implementacao-cadastro`

**Status** Implementação e validação aprovadas pelo desenvolvedor. Revisão final, encerramento formal e integração com `develop` a cargo do desenvolvedor.

## Contexto, objetivo e escopo

A demanda implementou o cadastro público de ONGs sobre o schema da [demanda 0002](../0002-modelagem-cadastro/README.md). A operação cria ONG, endereço, conta responsável pendente e aceite da política de privacidade na mesma transação. A ativação de conta, a geração de tokens, a autenticação JWT e a gestão de perfil seguem no roteiro.

O [módulo de cadastro e identidade](../../modulos/cadastro-e-identidade/README.md) contém o contrato HTTP, as regras de validação e segurança e o tratamento de erros. O [ADR de atomicidade](../../arquitetura/adr/0004-atomicidade-cadastro.md) registra a decisão sobre transações e unicidade.

## Critérios de aceite

- [x] Receber cadastro público por `POST /ongs` e validar entrada, dados normalizados e aceite vigente.
- [x] Persistir os quatro registros com os vínculos esperados e senha protegida por Argon2id.
- [x] Padronizar os erros de cadastro e manter o tratamento nativo do Spring MVC e Spring Security onde aplicável.
- [x] Verificar commit, rollback integral e duplicidades concorrentes no PostgreSQL real.
- [x] Aprovar a suíte automatizada e os cenários manuais, com evidências em [Validação](validacao.md).

## Etapa 12 — Swagger e OpenAPI

O Springdoc 3.2.1 gera a documentação interativa de `POST /ongs`. A interface `CadastroApi` concentra as anotações da operação. O contrato publicado usa os DTOs do MVC, o schema de erro compartilhado e um exemplo de entrada associado ao método de cadastro, com a versão efetiva da política de privacidade. O schema do `201` documenta `PENDENTE` como único status inicial. A UI e os documentos JSON e YAML são habilitados no perfil `dev`. [Instruções de acesso](../../../README.md#swagger-e-openapi) · [Validação](validacao.md#etapa-12--swagger-e-openapi)

## Melhorias e riscos conhecidos

| Ponto | Trabalho futuro |
|---|---|
| Mensagens de validação | Tornar as mensagens de `@Pattern` mais amigáveis e evitar expor expressões regulares na resposta. |
| Timestamps | Investigar se `atualizado_em` pode preceder ligeiramente `criado_em` na criação de uma entidade. |
| Senhas | Medir custo de CPU, memória e latência do Argon2id e avaliar verificação de senhas comprometidas antes da disponibilização em produção. |
| Cadastro público | Implementar rate limiting e proteção contra abuso. Considerar a enumeração de contas pelos conflitos de duplicidade. |
| Logs externos | Avaliar a exposição de dados sensíveis nos logs de bibliotecas. O logging conservador do handler cobre as mensagens emitidas pelo próprio handler. |
| Identidade | Implementar a autenticação definitiva e a ativação de contas. |
| Política de privacidade | Confirmar a versão oficial antes da disponibilização em produção. |
