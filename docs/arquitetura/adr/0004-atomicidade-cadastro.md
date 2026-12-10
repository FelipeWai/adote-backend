# ADR 0004 — Atomicidade e unicidade no cadastro de ONGs

**Status** Aceita e implementada na demanda 0003.

## Contexto

Um cadastro envolve quatro tabelas. Requisições concorrentes podem consultar a existência de CNPJ ou e-mail antes do commit de outra transação e receber a mesma resposta de disponibilidade.

## Decisão

`CadastroService` delimita uma única transação para ONG, endereço, usuário responsável e aceite. As consultas de existência antecipam conflitos comuns. As constraints `uq_ongs_cnpj` e `uq_usuarios_email` definidas pelo Flyway são a garantia final de unicidade. O handler traduz violações com SQLSTATE `23505` e esses nomes em HTTP `409`, com os mesmos códigos que o serviço usa para duplicidades identificadas nas consultas.

## Consequências

Uma falha de persistência reverte as gravações da operação. A classificação do erro público depende dos nomes das constraints, portanto alterações nesses nomes exigem revisão conjunta do handler e dos testes. A aplicação usa as garantias transacionais e de unicidade do PostgreSQL sem adicionar locks explícitos ao fluxo de produção. [Evidências de rollback e concorrência](../../demandas/0003-implementacao-cadastro/validacao.md)
