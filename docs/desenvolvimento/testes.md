# AdotE 2.0 — Testes de banco de dados

## 1. Banco de testes

`TestcontainersConfiguration` declara um bean `PostgreSQLContainer` gerenciado pelo Spring com a imagem `postgres:17`. A anotação `@ServiceConnection` fornece ao Spring Boot os dados de conexão do contêiner. Os testes de schema e `ApiApplicationTests` importam essa configuração e ativam o perfil `test` com `@ActiveProfiles("test")`. O banco de testes é independente do PostgreSQL do Docker Compose de desenvolvimento.

Ao inicializar o contexto com um banco vazio, o Spring Boot executa o Flyway, que aplica V1–V6 de `src/main/resources/db/migration`. O Hibernate está configurado para validar o schema. Os testes de integridade usam `JdbcTemplate` para exercitar diretamente as restrições do PostgreSQL.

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

## 3. Cobertura do cadastro

| Classe | Cobertura |
|---|---|
| `OngCadastroRequestTest` e `ResponsavelCadastroRequestTest` | DTOs e Bean Validation, incluindo CPF, CNPJ numérico e alfanumérico e política de senha. |
| `CadastroNormalizerTest` | Normalização de texto e e-mail, campos opcionais e preservação dos demais valores. |
| `PasswordEncoderConfigTest` | Parâmetros Argon2id, verificação de senha, espaços e Unicode. |
| `AceiteValidatorTest` | Versão vigente, documento exigido, tipos indisponíveis e duplicidades. |
| `CadastroServiceTest` | Revalidação, regras, coordenação da persistência e cenários de erro. |
| `GlobalExceptionHandlerTest` | Contrato de erros, mapeamento de constraints e preservação de exceções do framework. |
| `CadastroControllerTest` | MVC, validação, negociação de conteúdo, segurança e respostas públicas. |
| `CadastroIntegrationTest` | Fluxo completo, commit, rollback e concorrência com PostgreSQL real. |
| Cinco classes `*SchemaTest` | Restrições PostgreSQL das migrations V1–V6. |

Os testes usam JUnit e AssertJ. Mockito isola as dependências nos testes unitários e o serviço nos testes MVC focados. A integração usa MockMvc com filtros reais, Testcontainers e `JdbcTemplate`, sem mocks do fluxo principal e sem `@Transactional` externo.

O contexto MVC da integração tem seu próprio contêiner, separado do contexto dos testes de schema. Após cada caso, `TRUNCATE` agrupa as tabelas dependentes e suas referências, incluindo `tokens_usuario`, e preserva o histórico do Flyway e as sequências. O trigger de rollback e o lock de sincronização atuam apenas no banco de teste. [Estratégias e resultados](../demandas/0003-implementacao-cadastro/validacao.md)

`OpenApiEnabledTest` verifica Swagger UI, arquivos estáticos, JSON, YAML e a especificação de cadastro gerada pelo Springdoc com o perfil `dev`. O exemplo gerado é verificado pelo `AceiteValidator` real e enviado ao MVC com `Accept: application/json`. `CadastroOpenApiConfigTest` verifica que um método homônimo de outro controller não recebe o exemplo de cadastro. `OpenApiDisabledTest` confirma que as rotas ficam protegidas e sem mapeamento fora do perfil habilitado. Os contextos MVC usam a configuração real de segurança e dispensam PostgreSQL isolando o serviço de cadastro.

O [fluxo de ativação](../demandas/0004-ativacao-conta/README.md) usa MockMvc, relógio controlado e PostgreSQL. CadastroAtivacaoIntegrationTest captura o HTML substituindo EmailService. ResendEmailServiceTest intercepta o transporte ou usa servidor local. Os testes de disputa usam conexões independentes e os testes do limitador controlam o tempo monotônico. OpenApiEnabledTest valida também as duas operações de ativação.

## 4. Mockito como agente Java

O [POM](../../pom.xml) configura `maven-dependency-plugin:properties` para expor o caminho do JAR do Mockito em `${org.mockito:mockito-core:jar}`. O Surefire passa `-javaagent:${org.mockito:mockito-core:jar}` à JVM de testes, carregando o agente na inicialização e evitando o carregamento dinâmico pelo Mockito. O Surefire expande `@{argLine}` na execução para preservar argumentos adicionais da JVM. O POM inicializa `argLine` com valor vazio.

## 5. Comandos

Execute na raiz do repositório com JDK 21 e Docker em execução. O Testcontainers inicia o PostgreSQL.

| Escopo | Windows PowerShell | Linux e macOS |
|---|---|---|
| Uma classe | `.\mvnw.cmd "-Dtest=UsuarioSchemaTest" test` | `./mvnw "-Dtest=UsuarioSchemaTest" test` |
| Um método | `.\mvnw.cmd "-Dtest=UsuarioSchemaTest#shouldAcceptSameCpfForDifferentOngs" test` | `./mvnw "-Dtest=UsuarioSchemaTest#shouldAcceptSameCpfForDifferentOngs" test` |
| Integração do cadastro | `.\mvnw.cmd "-Dtest=CadastroIntegrationTest" test` | `./mvnw "-Dtest=CadastroIntegrationTest" test` |
| Testes de integridade | `.\mvnw.cmd "-Dtest=*SchemaTest" test` | `./mvnw "-Dtest=*SchemaTest" test` |
| Suíte completa com build limpo | `.\mvnw.cmd clean test` | `./mvnw clean test` |
