# AdotE 2.0 — Arquitetura do software

## 1. Propósito e objetivos

A arquitetura orienta a substituição do legado por um backend mais simples, seguro, testável e fácil de manter, com paridade funcional e contratos de API consistentes. Proteja a integridade dos dados, separe responsabilidades e dimensione desempenho e escalabilidade conforme as necessidades. Registre mudanças significativas em ADRs.

## 2. Estilo arquitetural

Adote um monólito modular em Spring Boot, com camadas pragmáticas e uma única unidade de implantação. Organize domínios em pacotes coesos. Módulos Maven independentes, Spring Modulith, microserviços e mensageria distribuída podem ser avaliados quando houver necessidade concreta.

## 3. Organização dos pacotes

Prefira pacotes por funcionalidade. Esta árvore ilustra possíveis limites e nomes, que serão definidos conforme a implementação.

```text
api/
├── auth/
├── organization/
├── animal/
│   ├── AnimalController.java
│   ├── AnimalService.java
│   ├── AnimalRepository.java
│   ├── AnimalEntity.java
│   ├── AnimalMapper.java
│   └── dto/
├── adoption/
├── notification/
├── timeline/
├── storage/
└── shared/
    ├── config/
    ├── security/
    └── exception/
```

Crie pacotes e componentes quando houver funcionalidade que os justifique. Evite ciclos, dependência de detalhes internos de outros módulos e acúmulo de lógica de negócio sem relação no pacote compartilhado.

## 4. Camadas da aplicação

- **Controllers** recebem requisições, aplicam validação, extraem informações de autenticação quando necessário, definem contratos e respostas HTTP e delegam aos serviços. Mantenha a coordenação de persistência e fluxos complexos na camada apropriada.
- **Serviços** coordenam operações e componentes, aplicam regras, verificam titularidade, controlam transições, definem transações e integram serviços externos. Separe responsabilidades independentes quando houver necessidade concreta.
- **Repositórios** consultam e persistem dados. Prefira Spring Data JPA quando adequado e use consultas derivadas, JPQL, SQL nativo justificado, Specifications e projeções. Coordene fluxos, e-mails e armazenamento externo na camada de serviço.
- **Entidades** representam os dados persistidos e podem expressar invariantes. Prefira transições explícitas conforme as regras e modele relações pelas necessidades de consulta e negócio. Evite bidirecionalidade e cascatas indiscriminadas. A API expõe DTOs.
- **DTOs** definem contratos de entrada e saída. Prefira imutabilidade e records quando apropriado. Use Jakarta Bean Validation para validar a estrutura da requisição e trate regras de negócio separadamente. Introduza mapeadores quando a complexidade justificar e evite conversões redundantes.

## 5. Dependências e abstrações

Use injeção por construtor. Prefira dependências diretas entre componentes coesos. Interfaces são úteis para limites precisos, múltiplas implementações ou isolamento de integrações como armazenamento de imagens, envio de e-mail e pagamento. Evite interfaces para todo CRUD, casos de uso que apenas delegam e dependências circulares.

## 6. Autenticação e autorização

A direção prevista usa Spring Security e JWT. Prefira OAuth2 Resource Server para validar JWT e autenticar requisições, usando os recursos nativos quando suficientes. A emissão pode ocorrer na própria aplicação por meio do suporte JWT do Spring Security. Um Authorization Server OAuth2 completo está fora dos requisitos atuais.

Defina identidade, hash seguro da senha, claims e expiração, ativação, recuperação e erros de autenticação e autorização. Adote papéis quando exigidos pelo produto e verifique a titularidade independentemente do papel antes de autorizar o acesso a recursos de outra ONG. O cadastro usa Argon2id e uma configuração temporária do Spring Security. [Cadastro e identidade](../modulos/cadastro-e-identidade/README.md)

## 7. Banco de dados e persistência

PostgreSQL é o banco relacional primário. Spring Data JPA e Hibernate são a direção inicial de persistência. Use Flyway para versionar o schema e prefira validação pelo Hibernate. Mudanças em migrations já aplicadas em ambientes compartilhados exigem uma estratégia de recuperação coordenada.

Avalie chaves, nulabilidade, unicidade, restrições de verificação, índices, titularidade dos dados, invariantes, ciclo de vida e concorrência. A [modelagem de cadastro](../banco-de-dados/modelagem-cadastro.md) detalha V1–V5. Verifique o schema legado e os dados existentes antes de importar. [Mapeamento do legado](../legado/mapeamento-cadastro.md)

## 8. Transações

Prefira delimitar transações nos serviços. Preserve a atomicidade em operações relacionadas, incluindo conclusão e transições da adoção, cadastro de animais, ativação e recuperação de conta. Avalie concorrência antes de escolher restrições ou bloqueios otimistas ou pessimistas. No cadastro de ONG, o serviço coordena as gravações, incluindo a emissão de ativação, e o PostgreSQL garante a unicidade sob concorrência. [ADR 0004](adr/0004-atomicidade-cadastro.md)

Rollback do banco não desfaz e-mails, uploads e outros efeitos externos. Defina como tratar falhas, execução após commit, idempotência, retentativas e compensações. Considere outbox ou mensageria quando os requisitos de confiabilidade justificarem.

## 9. API REST e validação

Prefira endpoints orientados a recursos, métodos e códigos HTTP coerentes, DTOs validados, contratos explícitos, paginação e filtros consistentes. Avalie impactos no frontend e coordene mudanças em rotas, campos, respostas e status. Defina e verifique os contratos conforme cada módulo for implementado.

Use Bean Validation para estrutura da requisição, componentes da aplicação para regras de negócio e restrições de banco para invariantes críticas. Centralize erros com recursos como `RestControllerAdvice`. Defina o tratamento de erros de autenticação e autorização. Proteja detalhes de implementação, exceções internas e dados sensíveis. O cadastro usa `ProblemDetail` para os erros mapeados e preserva a resolução nativa de status e segurança. [Contrato de erros](../modulos/cadastro-e-identidade/README.md#erros)

### Documentação OpenAPI

Cada funcionalidade pode documentar suas operações em uma interface no pacote `documentation`. `CadastroApi` declara a documentação de `POST /ongs`. O controller mantém os mapeamentos MVC e a validação executável. O Springdoc gera os schemas dos DTOs e reutiliza `AdoteProblem` para os erros padronizados. Um `OperationCustomizer` associa o exemplo de cadastro ao método da interface implementado pelo controller e usa a versão vigente de aceite da configuração. O status `406` mantém a descrição de negociação nativa do MVC.

`OpenApiConfig` fornece os metadados globais. Cada operação declara suas respostas aplicáveis sem a inclusão automática de respostas do advice global. O perfil `dev` habilita UI e especificação, e o Spring Security libera os GETs correspondentes de acordo com essas propriedades. [Acesso local ao Swagger](../../README.md#swagger-e-openapi)

## 10. Integrações externas

A [ADR 0005](adr/0005-ativacao-conta.md) descreve a coordenação por usuário, o envio pelo Resend após commit e os limites públicos locais.

Revise e introduza armazenamento de imagens, e-mail, notificações e doações conforme os requisitos. Isole detalhes de provedores onde o limite agregar valor. Considere timeouts, falhas, idempotência, retentativas, segurança, limpeza de recursos e custos.

## 11. Testes

Inclua testes automatizados nos módulos críticos. Use JUnit e Mockito quando adequados para regras, serviços, invariantes, erros e transições. Evite testes que apenas repetem o comportamento do framework. Use Spring Boot e PostgreSQL com Testcontainers para consultas, restrições, Flyway, transações, autenticação, contratos e fluxos críticos conforme o risco. [Guia de testes](../desenvolvimento/testes.md)

## 12. Desempenho

Oriente otimizações por requisitos e medições. Avalie N+1, idas ao banco, paginação, índices, carregamento de entidades e latência externa. Use projeções, entity graphs, fetch joins e batch fetching quando justificados. Antes de introduzir cache, avalie invalidação e consistência.

## 13. Configuração e infraestrutura

Use configuração por ambiente e mecanismos externos seguros para segredos. Mantenha credenciais fora do repositório. Use Docker para reproduzir ambientes locais e de teste. Defina a infraestrutura de produção conforme os requisitos e inclua logs, verificações de saúde e métricas operacionais.

## 14. Compatibilidade com o legado

A AdotE 1.0 é a referência funcional. Em cada módulo, inspecione a funcionalidade, regras, contratos, migrations e riscos. Defina o novo desenho, implemente incrementalmente e valide com testes e conferência do frontend. Preserve o repositório legado e documente mudanças de comportamento. [Auditoria](../legado/auditoria.md)

## 15. ADRs e tecnologias

Registre decisões duradouras nos [ADRs](adr/) com título, status, contexto, alternativas, decisão e consequências. Escolhas rotineiras cabem na documentação da implementação.

A direção tecnológica inclui Java, Spring Boot, Spring MVC, Spring Security, OAuth2 Resource Server, Spring Data JPA, PostgreSQL, Flyway, Jakarta Bean Validation, Maven, JUnit, Mockito, Testcontainers e Docker. Consulte o [POM](../../pom.xml) para versões e acrescente dependências conforme requisitos aprovados.

## 16. Questões em aberto

- Schema dos domínios além de cadastro e autenticação e migração dos dados existentes.
- Ciclo de vida das contas, autorização e eventual ampliação dos papéis de ONG.
- Emissão e ciclo de vida de JWT e requisitos de compatibilidade da API.
- Estados e concorrência da adoção, armazenamento de imagens e confiabilidade das notificações.
- Arquitetura de implantação em produção.

Resolva cada questão quando ela afetar a implementação. Mantenha uma arquitetura que facilite mudanças e sustente o produto em produção.
