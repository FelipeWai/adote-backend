# ADR 0005 — Ativação, entrega após commit e controle de abuso

**Status** Decisões transacionais e de transporte aprovadas e implementadas. Limites iniciais aprovados. Evidências e pendências operacionais na [demanda 0004](../../demandas/0004-ativacao-conta/README.md).

## Contexto

A [ADR 0004](0004-atomicidade-cadastro.md) descreve as quatro gravações originais. Com a ativação, um cadastro confirmado também precisa de um segredo de uso único. E-mail é um efeito externo e pode falhar ou chegar depois de outro envio.

## Decisões

1. Ampliar a transação do cadastro com a emissão. Usar 32 bytes aleatórios, SHA-256 do original, validade de 24 h, unicidade do hash e uma linha por usuário e finalidade. Renovar a linha evita acumular segredos válidos. O original existe temporariamente na aplicação e no canal de entrega.
2. Exigir transação na emissão. Serializar ativação e reenvio por lock pessimista do usuário e reler o token depois do lock. O custo de esperar pela linha permite decidir com o estado mais recente sem tentativas otimistas. Reenvio tem intervalo mínimo de 60 s e responde genericamente.
3. Publicar o evento na transação e executar envio síncrono somente após commit. O listener desacopla cadastro e transporte e descarta eventos de rollback. Resend com RestClient e Apache HttpClient 5 permite controlar timeouts e desativar redirects e retries. Retransmitir automaticamente após timeout pode duplicar mensagens.
4. Limitar os dois POST de ativação antes da autenticação Basic e do MVC. Bucket4j controla consumo e reposição concorrentes. Caffeine limita memória e expira IPs ociosos. As bibliotecas evitam manter um algoritmo e um mecanismo de descarte próprios. O endereço usado é o par da conexão.

## Consequências e alternativas

O envio dentro da transação poderia divulgar um link sem commit e prolongaria o lock. O envio atual acrescenta latência, com possível inferência de elegibilidade. Uma queda após commit pode perder a notificação. O usuário pode solicitar novo link. Não há garantia de entrega, fila, outbox ou processamento assíncrono. Reavaliar entrega durável se houver requisito de recuperação automática.

O estado local evita operar Redis e é adequado como proteção inicial. Não garante cota global. A pressão de memória permite perda de contadores e IPs compartilhados sofrem bloqueios coletivos. Avaliar na infraestrutura antes de escalar. O cadastro continua sem limite adicional até revisão do contrato.

Consulte o [guia técnico](../../modulos/cadastro-e-identidade/ativacao.md) para sequências, falhas e configurações.
