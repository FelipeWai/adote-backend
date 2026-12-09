# AdotE 2.0 — Testes de banco de dados

## 1. Banco de testes

`TestcontainersConfiguration` declara um bean `PostgreSQLContainer` gerenciado pelo Spring com a imagem `postgres:17`. A anotação `@ServiceConnection` fornece ao Spring Boot os dados de conexão do contêiner. Os testes de schema e `ApiApplicationTests` importam essa configuração e ativam o perfil `test` com `@ActiveProfiles("test")`. O banco de testes é independente do PostgreSQL do Docker Compose de desenvolvimento.

Ao inicializar o contexto com um banco vazio, o Spring Boot executa o Flyway, que aplica V1–V5 de `src/main/resources/db/migration`. O Hibernate está configurado para validar o schema. Os testes de integridade usam `JdbcTemplate` para exercitar diretamente as restrições do PostgreSQL.

## 2. Isolamento e asserções

As cinco classes de integridade usam `@SpringBootTest` e `@Transactional`. O Spring desfaz as alterações de dados após cada execução, inclusive cada caso parametrizado. O schema aplicado pelo Flyway permanece durante a vida do contêiner. As sequências de identidade podem avançar mesmo após rollback, por isso os testes usam os IDs retornados pelas inserções.

Uma instrução rejeitada pode deixar a transação abortada até o rollback. Cada caso de erro roda separadamente e verifica a falha sem executar outras instruções na transação.

`DatabaseAssertions` extrai a `PSQLException` da `DataIntegrityViolationException` do Spring. Os métodos verificam o SQLSTATE e, quando aplicável, o nome da restrição ou da coluna informado pelo PostgreSQL.

| SQLSTATE | Falha | Asserção |
|---|---|---|
| `23502` | Campo obrigatório nulo | `assertNotNullViolation` verifica também a coluna. |
| `23503` | Violação de chave estrangeira | `assertConstraintViolation` verifica também a restrição. |
| `23505` | Violação de unicidade | `assertConstraintViolation` verifica também a restrição. |
| `23514` | Violação de `CHECK` | `assertConstraintViolation` verifica também a restrição. |
| `22001` | Valor excede o tamanho da coluna | `assertDatabaseViolation` verifica o SQLSTATE. |

`DatabaseFixtures` insere ONGs e usuários válidos via JDBC e retorna os IDs gerados. As sobrecargas permitem indicar CNPJ, ID da ONG, CPF e e-mail de autenticação para criar registros distintos ou isolar uma restrição específica.

## 3. Mockito como agente Java

O [POM](../../pom.xml) configura `maven-dependency-plugin:properties` para expor o caminho do JAR do Mockito em `${org.mockito:mockito-core:jar}`. O Surefire passa `-javaagent:${org.mockito:mockito-core:jar}` à JVM de testes, carregando o agente na inicialização e evitando o carregamento dinâmico pelo Mockito. O Surefire expande `@{argLine}` na execução para preservar argumentos adicionais da JVM. O POM inicializa `argLine` com valor vazio.

## 4. Comandos

Execute na raiz do repositório com JDK 21 e Docker em execução. O Testcontainers inicia o PostgreSQL.

| Escopo | Windows PowerShell | Linux e macOS |
|---|---|---|
| Uma classe | `.\mvnw.cmd "-Dtest=UsuarioSchemaTest" test` | `./mvnw "-Dtest=UsuarioSchemaTest" test` |
| Um método | `.\mvnw.cmd "-Dtest=UsuarioSchemaTest#shouldAcceptSameCpfForDifferentOngs" test` | `./mvnw "-Dtest=UsuarioSchemaTest#shouldAcceptSameCpfForDifferentOngs" test` |
| Testes de integridade | `.\mvnw.cmd "-Dtest=*SchemaTest" test` | `./mvnw "-Dtest=*SchemaTest" test` |
| Suíte completa com build limpo | `.\mvnw.cmd clean test` | `./mvnw clean test` |
