# Demanda 0002 — Modelagem de cadastro

**Branch** `feat/modelagem-cadastro`  
**Status** Implementação do schema e validação dos testes concluídas.

## Contexto, objetivo e escopo

A demanda estabeleceu a base relacional para a ONG, seu endereço, a conta responsável, os tokens de ativação e recuperação e o histórico de aceites. A entrega incluiu cinco migrations Flyway e testes de integridade em PostgreSQL. Os fluxos Java e a importação do banco legado ficaram para etapas posteriores.

## Critérios de aceite e referências

- Aplicar V1–V5 em um banco PostgreSQL vazio.
- Verificar as restrições do schema com testes de integração, incluindo nulabilidade, chaves estrangeiras, unicidade, formatos e valores permitidos.
- Executar a suíte completa pelo Maven Wrapper e registrar o resultado em [Validação](validacao.md).

A [modelagem permanente](../../banco-de-dados/modelagem-cadastro.md) descreve a implementação e suas decisões. O [mapeamento legado](../../legado/mapeamento-cadastro.md) registra a estratégia conceitual de importação e as verificações ainda abertas.
