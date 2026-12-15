# 0004 — Ativação de contas por e-mail

**Branch** `feat/ativacao-conta` com destino a `develop`. A versão estável permanece em `main`.

**Estado** Implementação e complementos aprovados tecnicamente para integração em `develop`. A [validação](validacao.md) distingue evidências automatizadas, verificações manuais e pendências de produção. Sem merge ou deploy nesta etapa.

## Objetivo e escopo

Confirmar o e-mail do responsável antes de ativar a conta. Estender o cadastro, emitir e consumir um segredo temporário e oferecer reenvio controlado. Não inclui login, JWT, recuperação, alteração de perfis ou ativação por GET.

## Histórico e critérios de aceite

O ponto de partida informado para as etapas 02 a 07 foi de 462 testes aprovados. O repositório não continha um histórico numerado dessas seis etapas na abertura desta revisão. Em conjunto, elas entregaram modelagem e unicidade do hash, geração e emissão, configuração e transporte de e-mail, evento e template após commit, cadastro pendente, ativação e reenvio transacionais. A associação exata dos arquivos a cada etapa anterior é desconhecida.

| Etapa | Critério | Evidência |
|---|---|---|
| 08 | POST públicos restritos, validação e erros seguros, documentação e 429 por IP | 473 testes passaram. A revisão final ampliou a verificação do 429 e corrigiu o campo type. |
| 09 | Cadastro 201 até 204 pelo HTML capturado, replay rejeitado, reenvio genérico, rollback e concorrência | 484 testes passaram. Collection e payloads conferidos como JSON. |
| 10 | Revisão, documentação, grafo local, build limpo, proposta de integração | Ver [validação](validacao.md). Revisão técnica aprovada. |

## Complementos de desenvolvimento

Em dev, EmailConfig publica somente o decorator EmailDevService. Ele filtra destinatários antes do transporte e identifica os assuntos. Mesmo bloqueado, o cadastro confirma a emissão e o reenvio continua obedecendo ao cooldown. Consulte [variáveis e validação local](../../desenvolvimento/setup-local.md).

CorsProperties e CorsConfig centralizam as origens explícitas para o frontend Vite. A cadeia de segurança processa preflight antes do limite e da autenticação. O [roteiro de validação no navegador](../../desenvolvimento/setup-local.md#cors-e-vite) inclui erros 400, 429 e acesso protegido.

## Referências

- [Guia de implementação e diagramas](../../modulos/cadastro-e-identidade/ativacao.md)
- [ADR 0005](../../arquitetura/adr/0005-ativacao-conta.md)
- [Modelagem](../../banco-de-dados/modelagem-cadastro.md)
- [Roteiro Postman, SQL e Resend](postman.md)
