# Validação da demanda 0002

A execução de encerramento usou `.\mvnw.cmd clean test` com PostgreSQL 17 via Testcontainers. O Flyway aplicou V1–V5 em um banco vazio.

| Classe | Casos |
|---|---:|
| `ApiApplicationTests` | 1 |
| `OngSchemaTest` | 16 |
| `EnderecoOngSchemaTest` | 17 |
| `UsuarioSchemaTest` | 22 |
| `TokenUsuarioSchemaTest` | 15 |
| `AceiteUsuarioSchemaTest` | 11 |
| **Total** | **82** |

Resultado registrado no encerramento da implementação: **zero falhas, zero erros e zero casos ignorados**. A execução cobriu inicialização do contexto e integridade do banco. Consulte o [guia de testes](../../desenvolvimento/testes.md) para reproduzir o procedimento.
