# ADR-001 — Reconstruir o backend em um repositório separado

**Status** Aceito.  
**Data** 2026-12-02.

## Contexto

A AdotE está retomando o desenvolvimento. A análise estática do backend legado identificou abstrações excessivas, violações de dependência, lógica de negócio em gateways, transações inadequadas, testes insuficientes e dificuldades de manutenção. Corrigir esses problemas em todas as camadas exigiria mudanças estruturais amplas. A reconstrução deve preservar as funcionalidades existentes.

## Alternativas consideradas

| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Refatorar o legado incrementalmente | Preserva a implementação e reduz o esforço nas funcionalidades que permanecem estáveis. | Mantém restrições estruturais durante a transição e aumenta o risco de regressões em mudanças amplas. |
| Reconstruir no mesmo repositório | Preserva o histórico e facilita acesso ao código anterior. | A convivência entre implementações aumenta a complexidade de gestão do repositório. |
| Reconstruir em outro repositório | Permite estabelecer uma base arquitetural limpa, preservar o legado como referência e adotar testes e padrões desde o início. | Exige reimplementar funcionalidades progressivamente, verificar compatibilidade e eventualmente migrar dados. |

## Decisão

Reconstruir o backend em um repositório separado. Preservar o conhecimento funcional relevante e manter o [backend original](https://github.com/AdotE-Org/backend) como referência sem modificá-lo durante esta iniciativa.

## Consequências

- Avançar incrementalmente por domínio e revisar regras existentes antes de implementar.
- Avaliar a compatibilidade com o frontend durante o desenvolvimento.
- Reutilizar seletivamente consultas, restrições, integrações e outras soluções úteis do legado.
- Testar as funcionalidades críticas e investigar requisitos de dados de produção antes da implantação.

## Referências

- [Auditoria do legado](../../legado/auditoria.md)
- [Contexto do produto](../../produto/visao.md)
- [Arquitetura](../arquitetura.md)
- [Roteiro](../../produto/roadmap.md)
