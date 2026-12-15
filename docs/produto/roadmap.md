# AdotE 2.0 — Roteiro de desenvolvimento

## 1. Objetivo

Reconstruir o backend preservando as funcionalidades existentes e melhorando simplicidade, segurança e manutenção. Ajuste a sequência conforme dependências técnicas e requisitos confirmados.

## 2. Método

Avance um domínio ou recurso fundamental de cada vez. Inspecione o legado e o contrato do frontend, identifique regras, defeitos e limitações, discuta decisões significativas, implemente de forma incremental, execute testes relevantes, verifique a compatibilidade e atualize a documentação. O desenvolvedor conduz a implementação por padrão, com o agente atuando como mentor e revisor. Confirme antes de avançar para etapas sem relação com a demanda atual.

## 3. Fases do projeto

### Fase 00 — Configuração inicial

**Status** Concluída.

O ambiente inicial e as referências de engenharia estão disponíveis. O [histórico da fundação](../demandas/0001-fundacao-backend/README.md) preserva o checklist original e a validação no Windows.

### Fase 01 — Fundação do backend

**Status** Em andamento.

Testcontainers e Flyway estão operacionais para integração com o banco. [Guia de testes](../desenvolvimento/testes.md) · [Validação do cadastro](../demandas/0002-modelagem-cadastro/validacao.md)

A fase cobre revisão do POM, versões de Java e Spring Boot, dependências, configuração da aplicação, PostgreSQL local, Docker Compose, Flyway, ambientes de desenvolvimento e teste, infraestrutura de testes, tratamento consistente de exceções e verificação da inicialização e conexão com o banco.

Critério de conclusão: a aplicação inicia, conecta ao PostgreSQL, executa as migrations e oferece suporte a testes automatizados.

### Fase 02 — Identidade e autenticação

**Status** Em andamento.

A [modelagem](../banco-de-dados/modelagem-cadastro.md) já define contas, vínculos com ONGs, status e armazenamento de tokens de ativação e recuperação.

A conta responsável e o hash Argon2id são persistidos no cadastro da ONG. A configuração do Spring Security é temporária. [Cadastro e identidade](../modulos/cadastro-e-identidade/README.md)

- Revisar a autenticação legada, tipos de conta, requisitos de identidade e vínculo com a ONG.
- Implementar a autenticação definitiva, a emissão e a validação de JWT.
- Definir erros de autenticação e autorização e verificar titularidade de recursos.
- [Ativação e reenvio](../demandas/0004-ativacao-conta/README.md) implementados com token de uso único, envio após commit e limites por IP. Entrega real confirmada pelo desenvolvedor. Integrar o frontend e definir requisitos próprios de recuperação.
- Testar autenticação e autorização. A recuperação permanece pendente.

Critério de conclusão: a aplicação oferece autenticação segura e uma base confiável de autorização para operações protegidas.

### Fase 03 — ONGs

**Status** Em andamento.

O cadastro público já cria ONG, endereço, conta responsável e aceite versionado em uma transação. [Demanda 0003](../demandas/0003-implementacao-cadastro/README.md)

- Implementar a gestão e a consulta pública de perfis de ONG.
- Validar a integração do frontend com a ativação.
- Validar titularidade da ONG, preservar contratos relevantes do frontend e testar regras e autorização.

Critério de conclusão: as ONGs conseguem realizar as operações existentes no novo backend.

### Fase 04 — Animais

**Status** Não iniciada.

- Revisar o domínio legado, entidades, relacionamentos, ciclo de vida e disponibilidade.
- Implementar cadastro, consulta, alteração e remoção conforme as regras existentes.
- Implementar filtros, paginação, catálogo público e listagens por ONG.
- Integrar armazenamento de imagens, validar restrições de upload e verificar titularidade.
- Avaliar desempenho das consultas e testar regras, persistência e contratos da API.

Critério de conclusão: as ONGs gerenciam animais e visitantes os encontram pelos dois modelos de catálogo.

### Fase 05 — Adoção

**Status** Não iniciada.

- Inspecionar o fluxo legado, requisitos de formulários, estados e transições.
- Definir entidades e vinculações e implementar envio, gestão, aprovação, rejeição e conclusão de pedidos.
- Definir transações e proteção contra conclusões concorrentes.
- Tratar notificações e efeitos externos, verificar compatibilidade com o frontend e testar sucesso e falhas.

Critério de conclusão: o fluxo existente funciona com transações, autorização e concorrência tratadas.

### Fase 06 — Funcionalidades de apoio

**Status** Não iniciada.

Revisar linha do tempo, notificações, modelos e entrega de e-mails e doações. Implementar as integrações aprovadas, tratar falhas externas, validar o restante do painel da ONG e adicionar testes relevantes. Antecipe uma capacidade quando outro domínio depender dela.

Critério de conclusão: as funcionalidades legadas restantes e aprovadas estão disponíveis.

### Fase 07 — Paridade funcional

**Status** Não iniciada.

Comparar o backend novo com o legado. Identificar lacunas, validar integração com o frontend, rotas, métodos HTTP, contratos, estados e erros. Verificar jornadas públicas e autenticadas, testar os fluxos críticos e corrigir regressões. Avalie a paridade também durante as fases anteriores.

Critério de conclusão: o frontend existente consegue usar contratos compatíveis ou explicitamente coordenados.

### Fase 08 — Preparação para produção

**Status** Não iniciada.

Confirmar requisitos de dados existentes e definir e testar a migração, se necessária. Avaliar infraestrutura, configuração por ambiente, segredos, monitoramento, verificações de saúde, logs e exposição de dados sensíveis. Estabelecer CI/CD, validar segurança e desempenho e definir implantação, rollback e configuração de produção. Investigue requisitos de dados antes de decisões de schema que possam inviabilizar a migração.

Critério de conclusão: o novo backend pode substituir o legado sem perda de dados, riscos de segurança ou regressões funcionais inaceitáveis.

## 4. Critérios de conclusão de funcionalidades

Identifique os requisitos, siga a arquitetura aprovada, implemente validações de entrada e negócio, proteja titularidade e autorização quando necessário, trate consistência transacional, execute testes relevantes e avalie compatibilidade com o frontend. Registre decisões e limitações e obtenha revisão e aprovação do desenvolvedor.

## 5. Acompanhamento

Use os estados **Não iniciada**, **Em andamento**, **Bloqueada** e **Concluída**. Atualize este registro à medida que o desenvolvimento avançar e conclua etapas mediante verificação. Registre impedimentos e pendências. Novos requisitos precisam ser explicitamente discutidos.

## 6. Foco atual

A modelagem e o cadastro funcional de ONGs estão implementados. As fases 02 e 03 seguem com autenticação e gestão de perfis. A migração de dados existentes é uma atividade separada. [Mapeamento legado](../legado/mapeamento-cadastro.md)

## 7. Princípio orientador

Prefira entregas incrementais, decisões técnicas com justificativa e funcionalidades verificadas. O roteiro deve ajudar a retomar e evoluir a AdotE sem criar sobrecarga de planejamento.
