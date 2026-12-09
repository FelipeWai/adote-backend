# Cadastro e identidade

O módulo cobre o cadastro institucional da ONG, sua localização, a conta do responsável, a ativação e recuperação de acesso e o registro de aceites.

| Capacidade | Estado atual |
|---|---|
| Dados institucionais, endereço e conta responsável | Estrutura e integridade definidas no banco. Cadastro e atualização pelo backend Java estão planejados. |
| Identificação e autenticação | O banco separa o e-mail institucional do e-mail da conta e modela cargo e status. Login, JWT e autorização por vínculo com a ONG permanecem pendentes. |
| Ativação e recuperação | O banco tem armazenamento por finalidade. Geração, validação, invalidação dos tokens e envio dos e-mails permanecem pendentes. |
| Aceites | O banco suporta histórico por usuário, documento e versão. A captura e a gravação pelo fluxo Java permanecem pendentes. |

Consulte a [modelagem de cadastro](../../banco-de-dados/modelagem-cadastro.md) para as garantias do banco, a [arquitetura de autenticação](../../arquitetura/arquitetura.md#6-autenticação-e-autorização) para as diretrizes de implementação e o [roteiro](../../produto/roadmap.md#fase-02--identidade-e-autenticação) para o progresso.
