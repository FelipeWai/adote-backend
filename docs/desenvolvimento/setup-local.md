# AdotE 2.0 — Setup local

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

Para executar a suíte em um banco isolado, consulte o [guia de testes](testes.md).
