# Validação local de ativação

A integração real com o Resend foi confirmada pelo desenvolvedor antes da proteção local. Este roteiro permite repetir a verificação. Use Java 21, Docker Compose, Postman local e um banco descartável exclusivo. Nunca aponte a aplicação para dados compartilhados.

## Preparação

1. Na raiz, se não existir .env, copie .env.example para .env. Defina SPRING_PROFILES_ACTIVE=dev, POSTGRES_HOST=localhost, POSTGRES_PORT=5433, POSTGRES_DB=adote, POSTGRES_USER=adote e POSTGRES_PASSWORD com senha local exclusiva. Preserve a senha de volumes existentes. Use EMAIL_ENABLED=false para começar sem comunicação externa. Reinicie a aplicação após cada mudança.
2. Execute em PowerShell na raiz do projeto.

~~~powershell
docker compose config --quiet
docker compose up -d postgres
docker compose ps
.\mvnw.cmd spring-boot:run
~~~

3. Aguarde o PostgreSQL saudável, as migrations V1 a V6 e o backend na porta 8080. Importe a [collection v2.1](ativacao.postman_collection.json). Use No Auth. Crie ambiente local com baseUrl=http://localhost:8080, email e token. Valores de ambiente prevalecem sobre os exemplos da collection. Use variáveis locais secretas, sem sincronizar, exportar, registrar no console ou compartilhar histórico. Não execute toda a collection em lote.
4. Para testar entrega, use uma caixa autorizada em vez de contato@example.invalid. Em dev inclua essa caixa em EMAIL_ALLOWED_RECIPIENTS e confira o prefixo [DEV] no [assunto individual da mensagem](../../desenvolvimento/setup-local.md#como-conferir-o-assunto-de-uma-ativação). Com lista vazia o bloqueio é intencional. Configure antes de cadastrar ou solicite novo envio após o cooldown. Somente para este ensaio, verifique o [domínio no Resend](https://resend.com/docs/dashboard/domains/introduction) com os registros DNS indicados. Crie [chave restrita ao envio](https://resend.com/docs/dashboard/api-keys/introduction) e ao domínio. Injete RESEND_API_KEY por segredo local. EMAIL_FROM deve ser endereço simples desse domínio, por exemplo ativacao@notificacoes.example.org. Use EMAIL_ENABLED=true, FRONTEND_BASE_URL=https://app.example.org e EMAIL_LOGO_URL=https://assets.example.org/logo.png substituindo os exemplos por URLs autorizadas. Em dev isolado o frontend pode ser http://localhost:3000. A logo deve ser acessível ao destinatário. Não coloque a chave no Postman.
5. Desative [rastreamento de cliques e aberturas](https://resend.com/docs/dashboard/domains/tracking) no domínio transacional. Confira no [painel de e-mails](https://resend.com/docs/dashboard/emails/introduction) horário, destinatário e eventos de aceitação, entrega ou rejeição. HTTP 2xx do Resend indica aceitação. Confira separadamente a caixa e o spam. O backend descarta o corpo do provedor. Procure nos logs o motivo COMUNICACAO, RESPOSTA_HTTP e o status ou a classe da falha inesperada. Confira domínio, remetente, conectividade, limites e configuração sem habilitar wire logs. Um timeout pode ocorrer após aceitação. Aguarde antes de solicitar outro link.
6. Copie somente o valor de token do link /ativar-conta?token=... recebido na caixa autorizada para a variável local. Não use SQL para recuperá-lo. Não abra links em verificadores externos. No frontend, remova a query do histórico com history.replaceState antes de analytics ou recursos externos, use Referrer-Policy no-referrer e Cache-Control no-store, exclua query e corpos dos logs na borda e na aplicação. Evite persistir o token e exija ação explícita para o POST. Limpe histórico, clipboard e variável após o uso.

## Requisições completas

~~~http
POST /ongs HTTP/1.1
Host: localhost:8080
Content-Type: application/json
Accept: application/json, application/problem+json

{
  "ong": {
    "nome": "Abrigo Ficticio",
    "cnpj": "70B0XZ010UTA84",
    "telefone": "11900000000"
  },
  "endereco": {
    "cep": "01001000",
    "logradouro": "Rua de Teste",
    "numero": "10",
    "complemento": "",
    "bairro": "Centro",
    "cidade": "Sao Paulo",
    "uf": "SP"
  },
  "responsavel": {
    "nome": "Pessoa Ficticia",
    "cpf": "52998224725",
    "email": "contato@example.invalid",
    "senha": "senha-ficticia"
  },
  "aceites": [
    {
      "tipoDocumento": "POLITICA_PRIVACIDADE",
      "versaoDocumento": "1.0"
    }
  ]
}
~~~

~~~http
POST /auth/ativacao/reenviar HTTP/1.1
Host: localhost:8080
Content-Type: application/json
Accept: application/json, application/problem+json

{
  "email": "contato@example.invalid"
}
~~~

~~~http
POST /auth/ativacao HTTP/1.1
Host: localhost:8080
Content-Type: application/json
Accept: application/json, application/problem+json

{
  "token": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
}
~~~

## Conferência

- Cadastro válido retorna 201 e, por exemplo, {"ongId":1,"usuarioId":1,"status":"PENDENTE"}. Anote os IDs reais. Duplicado dá 409. CPF 52998224724 dá 400 DADOS_INVALIDOS. Sem envio habilitado ainda há hash, sem acesso ao original.
- Para o fluxo direto, pule reenvio. Substitua o token fictício pelo recebido. Espere 204 vazio, ATIVO e utilizado_em preenchido. Repetição, exemplo fictício, link trocado, expirado após 24 h ou invalidado dão 400 TOKEN_ATIVACAO_INVALIDO com detalhe “O link de ativação é inválido ou não está mais disponível.”. Token curto dá 400 DADOS_INVALIDOS.
- Para renovação use cadastro novo em base limpa. Reenvie antes de 60 s e confira datas inalteradas. Após 60 s reenvie novamente e confira nova geração na mesma linha. O primeiro link deve falhar e o novo ativar. Reenvio retorna 202 e {"message":"Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."} inclusive para e-mail inexistente, ativo, inativo ou envio desligado. Não force falha real do provedor. Use os testes automatizados para simular indisponibilidade e concorrência.
- JSON truncado dá 400, text/plain no Content-Type dá 415 e Accept apenas text/plain dá 406. Em intervalos novos, faça 11 ativações fictícias em 1 min ou 6 reenvios para endereço inexistente em 10 min. O último deve retornar 429 LIMITE_REQUISICOES_EXCEDIDO com Retry-After em segundos. Aguarde o prazo e repita. O GET sem credenciais deve ser protegido.

## SQL de leitura

Abra outro terminal com `docker compose exec postgres psql -U adote -d adote`. Ajuste os dois IDs em psql com os da resposta. Rode antes e depois de cada operação. Uma linha confirma os vínculos e o indicador deve ser verdadeiro.

~~~sql
\set uid 1
\set oid_ong 1
SELECT current_database(), current_user;
SELECT o.id, e.ong_id, u.id, u.status, a.tipo_documento, a.versao_documento,
       t.id AS token_id, t.token_hash ~ '^[0-9a-f]{64}$' AS hash_valido,
       t.gerado_em, t.expira_em, t.expira_em - t.gerado_em AS validade,
       t.utilizado_em, t.invalidado_em
FROM ongs o JOIN enderecos_ong e ON e.ong_id=o.id
JOIN usuarios u ON u.ong_id=o.id JOIN aceites_usuario a ON a.usuario_id=u.id
JOIN tokens_usuario t ON t.usuario_id=u.id AND t.finalidade='ATIVACAO_CONTA'
WHERE u.id=:uid AND o.id=:oid_ong;
~~~

## Limpeza opcional exclusiva da base local descartável

Pare o backend. Confirme conexão local e IDs do ensaio acima. O script simula a exclusão e desfaz ao final. Somente se cada DELETE afetar uma linha da fixture e o banco for exclusivamente de teste, repita trocando ROLLBACK por COMMIT. Nunca apague volume, schema ou dados compartilhados.

~~~sql
BEGIN;
CREATE TEMP TABLE ensaio ON COMMIT DROP AS
SELECT u.id, o.id AS ong_id FROM usuarios u JOIN ongs o ON o.id=u.ong_id
WHERE u.id=:uid AND o.id=:oid_ong AND o.cnpj='70B0XZ010UTA84';
DELETE FROM tokens_usuario WHERE usuario_id IN (SELECT id FROM ensaio);
DELETE FROM aceites_usuario WHERE usuario_id IN (SELECT id FROM ensaio);
DELETE FROM usuarios WHERE id IN (SELECT id FROM ensaio);
DELETE FROM enderecos_ong WHERE ong_id IN (SELECT ong_id FROM ensaio);
DELETE FROM ongs WHERE id IN (SELECT ong_id FROM ensaio);
ROLLBACK;
~~~
