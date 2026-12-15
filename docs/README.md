# Documentação do backend da AdotE

## Documentação permanente

| Área | Referências |
|---|---|
| Produto | [Visão e regras de negócio conhecidas](produto/visao.md) · [Roadmap](produto/roadmap.md) |
| Arquitetura | [Arquitetura, padrões e estrutura de pacotes](arquitetura/arquitetura.md) · [ADRs](arquitetura/adr/) |
| Banco de dados | [Modelagem de cadastro, diagrama ER e migrations](banco-de-dados/modelagem-cadastro.md) |
| Legado | [Auditoria](legado/auditoria.md) · [Mapeamento de cadastro e estratégia de importação](legado/mapeamento-cadastro.md) |
| Desenvolvimento | [Setup local](desenvolvimento/setup-local.md) · [Testes](desenvolvimento/testes.md) · [Fluxo de trabalho e convenções](desenvolvimento/workflow.md) |
| Módulos | [Cadastro e identidade](modulos/cadastro-e-identidade/README.md) |

Atualize a referência permanente quando o comportamento, a estrutura ou a operação do sistema mudar. Registre decisões arquiteturais duradouras nos ADRs e indique no documento do módulo quais capacidades existem e quais continuam planejadas.

## Histórico de demandas

| Demanda | Escopo registrado |
|---|---|
| [0001 — Fundação do backend](demandas/0001-fundacao-backend/README.md) | Setup inicial, referências de engenharia e critérios de conclusão. |
| [0002 — Modelagem de cadastro](demandas/0002-modelagem-cadastro/README.md) | Schema V1–V5, testes de integridade e validação da entrega. |
| [0003 — Implementação do cadastro](demandas/0003-implementacao-cadastro/README.md) | Cadastro público transacional, contrato HTTP e validação automatizada e manual. |

[0004 — Ativação de contas](demandas/0004-ativacao-conta/README.md) · [Guia técnico](modulos/cadastro-e-identidade/ativacao.md) · [Postman](demandas/0004-ativacao-conta/postman.md)

O registro histórico descreve o estado no momento da entrega. Use links relativos para a documentação permanente e crie arquivos adicionais dentro de uma demanda quando houver decisões, detalhes de implementação ou evidências suficientes para justificar um documento próprio.
