# AdotE 2.0

A AdotE aproxima organizações de proteção animal e pessoas interessadas em adotar. A plataforma reúne animais em um catálogo pesquisável e em páginas das organizações, além de apoiar o envio, a avaliação e a conclusão de pedidos de adoção.

Este repositório contém a reconstrução do backend. O objetivo é preservar funcionalidades e regras de negócio válidas enquanto melhoramos segurança, integridade de dados e manutenção. O [backend AdotE 1.0](https://github.com/AdotE-Org/backend) serve de referência funcional, e a compatibilidade com o frontend será verificada por funcionalidade.

Consulte o [índice da documentação](docs/README.md) para navegar pelas referências permanentes e pelo histórico das demandas.

## Estado do backend

O backend já tem a modelagem de cadastro e autenticação em PostgreSQL, com seis migrations Flyway e testes de integridade. O cadastro público de ONGs já está disponível em `POST /ongs` e persiste ONG, endereço, responsável e aceite da política de privacidade junto com o hash do token. [Ativação e reenvio](docs/demandas/0004-ativacao-conta/README.md) estão implementados. O desenvolvedor validou a integração real com o Resend. Consulte as [proteções locais](docs/desenvolvimento/setup-local.md). A autenticação definitiva segue pendente. [Contrato de cadastro](docs/modulos/cadastro-e-identidade/README.md) · [Demanda 0003](docs/demandas/0003-implementacao-cadastro/README.md)

A arquitetura adotada é um monólito modular em Spring Boot, organizado por domínio, com o fluxo típico Controller → Service → Repository. [Modelagem](docs/banco-de-dados/modelagem-cadastro.md) · [Roadmap](docs/produto/roadmap.md) · [Arquitetura](docs/arquitetura/arquitetura.md)

## Tecnologias declaradas no POM

| Área | Tecnologias |
|---|---|
| Linguagem e build | Java 21, Spring Boot 4.2.0, Maven Wrapper e Lombok |
| API e validação | Spring Web MVC e Jakarta Bean Validation |
| Segurança | Spring Security OAuth2 Resource Server, com validação de JWT como direção de implementação |
| Persistência e migrações | Spring Data JPA, Hibernate, driver PostgreSQL e Flyway com suporte a PostgreSQL |
| Testes | Starters de teste do Spring Boot e Testcontainers com JUnit Jupiter e PostgreSQL |

As versões declaradas estão no [pom.xml](pom.xml). A presença de uma dependência no POM indica a configuração do projeto, enquanto o roadmap registra o que já foi implementado e validado.

## PostgreSQL local

Consulte o [setup local](docs/desenvolvimento/setup-local.md) para configurar o PostgreSQL e iniciar a aplicação.

## Swagger e OpenAPI

Inicie o backend com o perfil `dev` conforme o [setup local](docs/desenvolvimento/setup-local.md). Esse perfil disponibiliza a documentação na porta padrão da aplicação.

- Swagger UI em `http://localhost:8080/swagger-ui/index.html`. O caminho `/swagger-ui.html` redireciona para a interface.
- OpenAPI JSON em `http://localhost:8080/v3/api-docs`.
- OpenAPI YAML em `http://localhost:8080/v3/api-docs.yaml`.

A UI e a especificação ficam desabilitadas por padrão. No Try it out de `POST /ongs`, use o exemplo de cadastro gerado para a versão vigente da política de privacidade. A operação grava dados no banco do ambiente em uso.

## Testes

O [guia de testes](docs/desenvolvimento/testes.md) explica como executar casos individuais e a suíte completa com o Maven Wrapper e PostgreSQL via Testcontainers.

## Funcionalidades de referência e integrações

O produto existente inclui cadastro e login de organizações, gestão de animais com fotos, painel da organização, catálogo com filtros por estado, cidade e espécie, páginas públicas de organizações, doações via Pix com QR Code e gestão de pedidos de adoção.

O legado usava Java 17 e integrações e componentes como WebSocket para notificações, Mailgun para e-mail, serviços AWS e Caffeine para cache. Esses itens descrevem o legado. A reconstrução prevê revisar a integração de imagens e os requisitos de notificação, e-mail e deploy durante as fases correspondentes. A ativação usa Resend, Apache HttpClient 5, Bucket4j e Caffeine. [Contexto do produto](docs/produto/visao.md) · [Auditoria do legado](docs/legado/auditoria.md)

## Como contribuir

- Consulte [AGENTS.md](AGENTS.md) para as diretrizes de engenharia e o [roadmap](docs/produto/roadmap.md) para a próxima etapa.
- Revise os [ADRs](docs/arquitetura/adr/) ao propor mudanças que afetem a arquitetura ou a compatibilidade com o produto.
- Abra um pull request com o contexto da mudança e as verificações realizadas.

## Participantes do projeto

- Felipe Wai: [LinkedIn](https://www.linkedin.com/in/felipewai/)
- Ryan Ferreira: [LinkedIn](https://www.linkedin.com/in/ryanferreira26/)
- João Pedro O. M.: [LinkedIn](https://www.linkedin.com/in/joaopedroom/)
- Samuel Vinicius M.: [LinkedIn](https://www.linkedin.com/in/samuel-vinicius-martins-032927205/)
- Cainã Nuada: [LinkedIn](https://www.linkedin.com/in/cain%C3%A3-nuada-de-ara%C3%BAjo-magalh%C3%A3es-1a4871246/)
- Samuel Prado: [LinkedIn](https://www.linkedin.com/in/samuel-prado-489b051b5/)
