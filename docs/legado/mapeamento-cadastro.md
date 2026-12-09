# AdotE 2.0 — Mapeamento do cadastro legado

Este mapeamento conceitual orienta uma futura importação. As evidências disponíveis abrangem cadastro e login de organizações, ativação de conta e recuperação de senha. O DDL de origem, as colunas exatas e a versão implantada do banco ainda precisam ser confirmados. O [repositório legado](https://github.com/AdotE-Org/backend) e a [auditoria](auditoria.md) fornecem a referência funcional. A [modelagem de cadastro](../banco-de-dados/modelagem-cadastro.md) define o destino verificado.

| Conceito legado | Destino | Verificações antes da importação |
|---|---|---|
| Organização e perfil institucional | `ongs` | Confirmar a chave primária de origem, os campos, os timestamps, o formato e a unicidade do CNPJ. Inventariar atributos fora de V1–V5 e domínios que ainda referenciam organizações. |
| Endereço | `enderecos_ong`, vinculada a `ongs.id` | Identificar onde o endereço é armazenado, se há mais de um endereço por ONG e como tratar CEPs e UFs ausentes ou incompatíveis. |
| Dados e conta do responsável | `usuarios`, vinculada à ONG | Localizar nome, CPF, e-mail de autenticação, hash da senha e estado da conta. Verificar a compatibilidade das credenciais e mapear os estados. Resolver contas ausentes ou múltiplas antes de aplicar o limite de um usuário por ONG. |
| E-mails institucional e de login | `ongs.email_contato` e `usuarios.email`, respectivamente | Confirmar se a origem contém os dois valores. Definir a política para valores compartilhados, ausentes, duplicados e para normalização. |
| Ativação e recuperação | `tokens_usuario`, com `ATIVACAO_CONTA` e `RECUPERACAO_SENHA` | Confirmar armazenamento, titularidade, formato, validade e estado de uso. Decidir se os tokens existentes serão invalidados e reemitidos ou migrados mediante evidência de que podem ser verificados com segurança. |
| Evidência de aceite, quando disponível | `aceites_usuario`, por usuário, tipo e versão | Verificar se há evidência confiável de tipo, versão e momento do aceite. Definir como usuários sem evidência aceitarão os documentos aplicáveis. A ausência de registro deve permanecer distinta de um aceite confirmado. |

## Preservação de identificadores e verificações da importação

Preserve os identificadores das organizações em `ongs.id` quando puderem ser representados no destino. Preserve os IDs próprios de outras entidades importadas quando houver mapeamento verificado. Uma conta derivada de dados da organização pode receber um novo `usuarios.id` quando a origem não tiver identificador separado para ela. Registre o vínculo entre IDs de origem e chaves geradas para reconstruir as referências.

As colunas de identidade permitem IDs explícitos. Antes da carga, confira tipos e colisões de chaves e inventarie relacionamentos e referências externas que precisam permanecer válidos. Importe registros pais antes dos dependentes, reconcilie contagens e referências e avance as sequências além dos IDs carregados antes de retomar as gravações normais. Valide o processo em uma cópia representativa fora de produção antes de planejar a entrada em operação.

Obtenha o DDL versionado ou uma exportação apenas do schema, confirme o histórico Flyway implantado e faça um levantamento autorizado de valores ausentes, duplicidades e formatos incompatíveis. Defina as regras de transformação, rejeição e reconciliação antes de preparar o script de importação.
