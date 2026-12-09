# AdotE 1.0 — Auditoria técnica do backend legado

## 1. Objetivo e escopo

Esta auditoria registra a análise estática do backend original, preserva conhecimento de engenharia e explica a decisão de reconstruir em um repositório separado. O [repositório legado](https://github.com/AdotE-Org/backend) permanece como referência técnica e funcional.

A análise identificou violações de dependência, excesso de interfaces e implementações de casos de uso, regras de negócio nos gateways, controllers com responsabilidades excessivas, limites transacionais inadequados, riscos de consistência, validação irregular, infraestrutura JWT própria, ausência de testes Java no snapshot examinado e inconsistências de dependências. A reconstrução foi escolhida em lugar de uma refatoração ampla.

## 2. Tecnologias

O snapshot inspecionado usava Java 17, Spring Boot 3.4.3, Spring MVC, Spring Security, Auth0 Java JWT, PostgreSQL, Flyway, Spring Data JPA, Hibernate, AWS S3, AWS Secrets Manager, Mailgun, WebSocket, Caffeine e GitHub Actions. As limitações centrais estavam na organização da implementação e na consistência, com a escolha das tecnologias como fator secundário.

## 3. Achados arquiteturais

### Dependências

A separação inspirada em Clean Architecture dividia o código em core e infraestrutura. Dos cerca de 234 arquivos Java, 122 estavam no core e 111 na infraestrutura. Aproximadamente 32 arquivos do core, ou 26,2%, importavam diretamente a infraestrutura. Por exemplo, `AnimalGateway` importava `AnimalRequestDTO`, `AnimalPatchDTO`, `AnimalFilter`, `Page`, `Pageable` e `MultipartFile`. Essas dependências contrariavam o isolamento pretendido.

### Casos de uso

Muitas operações tinham interface, implementação e configuração Spring próprias. Exemplos incluem `CreateAnimalCase`/`CreateAnimalCaseImpl`, `GetAnimalByIdCase`/`GetAnimalByIdCaseImpl`, `GetAllAnimaisCase`/`GetAllAnimaisCaseImpl`, `DeleteAnimalByIdCase`/`DeleteAnimalByIdCaseImpl`, `UpdateAnimalCase`/`UpdateAnimalCaseImpl` e `GetAllAnimalsAdotadosCase`/`GetAllAnimalsAdotadosCaseImpl`. A implementação de criação apenas delegava a `AnimalGateway`. Padrões semelhantes apareciam na adoção e na recuperação de senha. As abstrações aumentavam a dificuldade de navegação sem acrescentar comportamento ou isolamento relevante.

### Gateways e controllers

`AnimalRepositoryGateway` tinha cerca de 300 linhas e coordenava persistência, autorização, upload, cache, linha do tempo e chamadas a casos de uso. `FormularioRepositoryGateway` tinha cerca de 476 linhas e concentrava parte expressiva do fluxo de adoção. Os gateways atuavam como serviços de aplicação dentro da infraestrutura.

`AnimalController` tinha cerca de 291 linhas e cuidava de HTTP, acesso direto ao gateway, filtros, conversão de URLs de imagens, formatação do nome da organização, construção de DTOs e composição de dados de animais e formulários. Mantenha essas responsabilidades nas camadas adequadas no rebuild.

## 4. Transações e integridade

Em `concluirFormularioById`, o gateway recuperava o formulário, validava titularidade e estado, marcava a conclusão, enviava e-mail de confirmação, marcava o animal como adotado, registrava um evento, desabilitava outros formulários e avisava os demais interessados. A inspeção não identificou uma transação explícita abrangendo a operação. Falhas intermediárias podem produzir inconsistência, e notificações externas enviadas antes da conclusão da transação agravam o risco. Defina limites transacionais e considere tentativas concorrentes de conclusão.

O cadastro de animais combinava persistência, armazenamento de imagens e linha do tempo. Rollback do banco não desfaz upload no S3, e-mails ou notificações externas. Avalie tratamento de falhas, conclusão da transação, idempotência e compensação. Use outbox ou mensageria se houver requisito concreto.

## 5. Riscos funcionais identificados estaticamente

**Prioridade alta**

- A criação do formulário consultava animal e organização separadamente. A inspeção não identificou validação do vínculo de titularidade nesse método.
- A conclusão da adoção não tinha uma transação identificada abrangendo toda a persistência.
- A recuperação de senha marcava o token como usado antes de concluir a validação e a atualização da senha.

**Prioridade média**

- A criação de animais não aplicava `@Valid` ao DTO, embora o DTO tivesse anotações de validação.
- O controller acessava o primeiro elemento da lista de imagens sem uma verificação identificada de lista vazia.
- Enviar mais de três imagens podia contornar a condição de upload, em vez de rejeitar explicitamente a requisição.

Esses riscos resultam da análise estática e precisam ser verificados no desenho e nos testes do rebuild.

## 6. Segurança

Preserve, quando adequado, o hash BCrypt, sessões sem estado, CORS configurável, autorização por `@PreAuthorize`, verificação de titularidade e separação de endpoints públicos e protegidos.

O legado implementava JWT com Auth0 Java JWT e `OncePerRequestFilter`, montando a autenticação manualmente no `SecurityContext`. O rebuild deve preferir o OAuth2 Resource Server nativo. A emissão pode ocorrer na aplicação conforme o desenho aprovado. Um servidor de autorização completo está fora dos requisitos atuais.

O `OwnershipChecker` exemplifica a verificação de titularidade. Considere a identidade autenticada e a titularidade do recurso, além do JWT e do papel.

A recuperação legada gerava códigos de seis dígitos com `SecureRandom` e expiração de dez minutos. Revise armazenamento seguro, expiração, uso único, limitação de taxa e tentativas, invalidação anterior, atualização atômica da senha e risco de enumeração de contas.

## 7. Banco de dados e persistência

O legado tinha aproximadamente 40 migrations Flyway. Preserve o conhecimento histórico e avalie o reaproveitamento de paginação, JPA Specifications, projeções SQL, batch fetching, índices, restrições, medidas contra N+1 e lazy loading em relações específicas.

Revise entidades, relações, requisitos reais, titularidade, ciclo de vida, restrições e migrations históricas. A modelagem do cadastro no rebuild já está definida. O escopo da importação e a qualidade dos dados de produção ainda precisam de investigação. [Mapeamento e estratégia de importação](mapeamento-cadastro.md)

## 8. Dependências

O POM legado fixava versões de Jackson Databind, Caffeine, Mockito, Lombok, Springdoc OpenAPI e módulos do AWS SDK. Módulos AWS tinham versões diferentes. Prefira as versões gerenciadas pelo Spring Boot e BOMs adequados para famílias externas, elimine redundâncias, introduza dependências de forma incremental e verifique compatibilidade antes de sobrescrever versões. Avalie a necessidade de combinações como Spring MVC e WebFlux ou PostgreSQL e H2 conforme o uso real.

## 9. Testes automatizados

A inspeção não encontrou testes Java em `src/test` no snapshot legado, aumentando o risco de regressão. No rebuild, cubra autenticação, autorização, titularidade, recuperação de conta, cadastro de ONG, gestão de animais, elegibilidade e estados da adoção, conclusão concorrente, restrições do banco, rollback e validação e respostas HTTP. Use testes unitários ou de integração conforme o comportamento e prefira PostgreSQL via Testcontainers para integração com o banco.

## 10. Estratégia de reconstrução

Preserve e revise requisitos, conhecimento funcional, histórico de migrations, restrições, índices, consultas, modelos de e-mail, integrações úteis, contratos do frontend e titularidade. Reconstrua pacotes, serviços, autenticação, autorização, transações, validação, erros, DTOs e limites dos domínios. Introduza ou melhore testes, ADRs, regras explícitas, respostas de erro, proteção contra concorrência, tratamento de falhas externas e documentação.

A direção é um monólito modular por domínio com Spring Boot e fluxo Controller → Service → Repository. Adote abstrações para necessidades concretas, como isolar um provedor de imagens. Priorize correção, segurança, integridade, simplicidade, manutenção, testabilidade e desempenho adequado. [Arquitetura](../arquitetura/arquitetura.md) · [ADRs](../arquitetura/adr/)

Em cada funcionalidade, inspecione o legado, extraia as regras relevantes, separe requisitos de detalhes de implementação, discuta conflitos e limites de escopo, desenhe o novo fluxo e valide com testes. Preserve o repositório original.

## 11. Limitações e decisão

A auditoria foi estática. Ficaram fora do escopo a validação completa em execução, o teste de intrusão, os testes de carga, a inspeção do banco de produção, a revisão exaustiva de arquivos, a reprodução automatizada de todos os defeitos e a análise completa de compatibilidade com o frontend. Contagens e versões pertencem ao snapshot examinado. Os achados fundamentam a reconstrução e não equivalem a certificação de segurança ou prontidão.

A AdotE 2.0 será desenvolvida em um repositório separado, preservando o conhecimento funcional relevante e estabelecendo uma base de engenharia mais simples, segura e sustentável.
