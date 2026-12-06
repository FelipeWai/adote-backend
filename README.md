# AdotE 2.0

A AdotE aproxima organizações de proteção animal e pessoas interessadas em adotar. A plataforma reúne animais em um catálogo pesquisável e em páginas das organizações, além de apoiar o envio, a avaliação e a conclusão de pedidos de adoção.

Este repositório contém a reconstrução do backend. O objetivo é preservar funcionalidades e regras de negócio válidas enquanto melhoramos segurança, integridade de dados e manutenção. O [backend AdotE 1.0](https://github.com/AdotE-Org/backend) serve de referência funcional, e a compatibilidade com o frontend será verificada por funcionalidade.

## Estado do backend

O repositório contém o projeto Spring Boot inicial e a infraestrutura inicial de testes. O [roadmap](docs/ROADMAP.md) registra o progresso. A arquitetura adotada é um monólito modular em Spring Boot, organizado por domínio, com o fluxo típico Controller → Service → Repository. [Arquitetura](docs/ARCHITECTURE.md)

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

Instale o **JDK 21** e o **Docker com Docker Compose**. Execute os comandos na raiz do repositório. O Maven Wrapper está incluído no projeto.

1. Se ainda precisar criar o `.env`, copie o modelo.

   - Windows (PowerShell) — `Copy-Item .env.example .env`
   - Linux e macOS — `cp .env.example .env`

2. Edite o `.env` e troque o valor de `POSTGRES_PASSWORD` por uma senha exclusiva de desenvolvimento. O modelo ativa o perfil `dev` e usa o banco `adote`, o usuário `adote` e a porta local `5433`. Preserve a senha se já tiver inicializado o volume. O Git ignora o `.env`.
3. Valide a configuração com `docker compose config --quiet`, inicie o PostgreSQL com `docker compose up -d postgres` e confira se ele está saudável com `docker compose ps`.
4. Execute a aplicação.

   - Windows (PowerShell) — `.\mvnw.cmd spring-boot:run`
   - Linux e macOS — `./mvnw spring-boot:run`

O Compose lê o `.env` para configurar o container. O Spring Boot importa o mesmo arquivo como propriedades e usa as opções do perfil `dev` para conectar ao banco. No IntelliJ, use a raiz do repositório como diretório de trabalho. A conexão padrão é `localhost:5433`, com o PostgreSQL publicado apenas em `127.0.0.1`.

## Funcionalidades de referência e integrações

O produto existente inclui cadastro e login de organizações, gestão de animais com fotos, painel da organização, catálogo com filtros por estado, cidade e espécie, páginas públicas de organizações, doações via Pix com QR Code e gestão de pedidos de adoção.

O legado usava Java 17 e integrações e componentes como WebSocket para notificações, Mailgun para e-mail, serviços AWS e Caffeine para cache. Esses itens descrevem o legado. A reconstrução prevê revisar a integração de imagens e os requisitos de notificação, e-mail e deploy durante as fases correspondentes. A escolha de provedores e a necessidade de cache permanecem sujeitas aos requisitos do novo backend. [Contexto do produto](docs/PRODUCT.md) · [Auditoria do legado](docs/LEGACY_AUDIT.md)

## Como contribuir

- Consulte [AGENTS.md](AGENTS.md) para as diretrizes de engenharia e o [roadmap](docs/ROADMAP.md) para a próxima etapa.
- Revise os [ADRs](docs/adr/) ao propor mudanças que afetem a arquitetura ou a compatibilidade com o produto.
- Abra um pull request com o contexto da mudança e as verificações realizadas.

## Participantes do projeto

- Felipe Wai: [LinkedIn](https://www.linkedin.com/in/felipewai/)
- Ryan Ferreira: [LinkedIn](https://www.linkedin.com/in/ryanferreira26/)
- João Pedro O. M.: [LinkedIn](https://www.linkedin.com/in/joaopedroom/)
- Samuel Vinicius M.: [LinkedIn](https://www.linkedin.com/in/samuel-vinicius-martins-032927205/)
- Cainã Nuada: [LinkedIn](https://www.linkedin.com/in/cain%C3%A3-nuada-de-ara%C3%BAjo-magalh%C3%A3es-1a4871246/)
- Samuel Prado: [LinkedIn](https://www.linkedin.com/in/samuel-prado-489b051b5/)
