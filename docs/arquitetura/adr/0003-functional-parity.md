# ADR-003 — Preservar a paridade funcional durante a reconstrução

**Status** Aceito.  
**Data** 2026-12-02.

## Contexto

O produto já oferece catálogo centralizado, páginas de organizações e um fluxo de adoção. A reconstrução é motivada por limitações técnicas. Alterar requisitos durante o rebuild aumentaria o escopo e o risco de regressão.

## Alternativas consideradas

| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Redesenhar o produto durante a reconstrução | Permite reconsiderar requisitos e introduzir funcionalidades. | Aumenta escopo, incerteza, risco, mudanças no frontend e tempo para substituir o legado. |
| Preservar funcionalidades e melhorar a implementação | Mantém uma referência funcional, reduz o escopo e possibilita validação incremental. | Contratos existentes podem limitar melhorias imediatas e exigem verificação explícita. |

## Decisão

Priorizar paridade com a AdotE existente. Melhorar arquitetura, manutenção, segurança, autorização, consistência, transações, testabilidade e confiabilidade. Preservar funcionalidades válidas, incluindo o catálogo geral e as páginas de organizações, e manter contratos do frontend quando viável.

Novas funcionalidades exigem aprovação explícita. Identifique defeitos e riscos de segurança antes de reproduzir comportamentos, documente as correções necessárias e coordene mudanças com os responsáveis.

## Estratégia de implementação

1. Inspecionar o comportamento legado e extrair as regras.
2. Identificar os contratos do frontend e distinguir intenção de defeitos.
3. Identificar requisitos de segurança e consistência e discutir mudanças.
4. Implementar conforme as diretrizes e verificar em testes e no frontend.

## Consequências

O legado segue como referência. Investigue o produto quando houver dúvidas de requisitos. Avalie mudanças de API em relação ao frontend e mudanças de schema em relação aos dados existentes. Verifique a compatibilidade durante toda a reconstrução.

## Referências

- [Contexto do produto](../../produto/visao.md)
- [Auditoria do legado](../../legado/auditoria.md)
- [Arquitetura](../arquitetura.md)
- [Roteiro](../../produto/roadmap.md)
