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

## CORS e Vite

Em dev, defina explicitamente `CORS_ALLOWED_ORIGINS=http://localhost:5173` no ambiente local e reinicie a aplicação. A propriedade adote.cors.allowed-origins aceita várias origens exatas separadas por vírgula. Por exemplo, `http://localhost:5173, http://127.0.0.1:5173`. Espaços externos e duplicidades são removidos. Vazio permite somente o uso normal sem acesso cross-origin. FRONTEND_BASE_URL serve para construir links de e-mail e não autoriza origens.

Use esquema, host e porta opcional, sem barra final, caminho, credenciais, query, fragmento ou wildcard. HTTP somente para localhost, 127.0.0.1 e [::1] com dev isolado. Fora dele, inclusive com profiles combinados, use HTTPS explícito, por exemplo https://app.example.org. Configuração inválida impede startup. A origem corresponde à página carregada no navegador, incluindo sua porta, e não à URL da API.

CorsFilter processa a política antes do limite por IP e do HTTP Basic. Preflight válido termina sem autenticação e sem consumo da cota. A requisição real continua sujeita aos filtros e às permissões da rota. Métodos GET, POST, PUT, PATCH, DELETE e OPTIONS. Headers permitidos Authorization, Content-Type e Accept. O navegador pode ler Retry-After e Location quando presentes. Sem credenciais CORS. O cache de preflight é de até 3600 segundos. CORS não autentica clientes nem impede requisições diretas de scripts e Postman.

### Validação manual no navegador

1. Inicie a API local e uma página Vite na origem liberada. Confirme a porta da página. No DevTools abra Network e execute no console da página com dados fictícios.

~~~javascript
const tentar = () => fetch("http://localhost:8080/auth/ativacao", {
  method: "POST",
  credentials: "omit",
  headers: {"Content-Type": "application/json", "Accept": "application/json, application/problem+json"},
  body: JSON.stringify({token: "curto"})
}).then(async r => [r.status, r.headers.get("Retry-After"), await r.json()])
await tentar()
~~~

2. Em sessão nova confira OPTIONS bem-sucedido, Allow-Origin igual à página, Max-Age 3600 e ausência de Allow-Credentials. O POST deve produzir 400 DADOS_INVALIDOS legível. Confira Access-Control-Expose-Headers com Retry-After e Location. A presença do nome exposto não cria um header Location na resposta.
3. Apenas na API local, repita a chamada até exceder a cota de 10 POST por minuto. Confira 429 com Retry-After legível em JavaScript. Aguarde o prazo. O navegador pode reutilizar o preflight.
4. Repita em outra porta não autorizada. Espere recusa do preflight, sem Allow-Origin e sem POST subsequente pelo navegador. Repita com lista vazia após reiniciar a API e renovar a sessão para evitar cache. Clientes sem Origin continuam funcionando. Verifique uma rota protegida com GET sem credenciais a partir da página autorizada e confira 401.

## Proteção de e-mail no desenvolvimento

O padrão é EMAIL_ENABLED=false. Assim o listener de envio e o transporte ficam desabilitados e o cadastro ainda emite o token. A configuração fica em [application.yaml](../../src/main/resources/application.yaml). Use o modelo [.env.example](../../.env.example) e mantenha segredos somente no ambiente local.

| Variável | Uso |
|---|---|
| SPRING_PROFILES_ACTIVE | Inclua dev em toda execução local com envio. A política vale mesmo com outros profiles ativos. |
| EMAIL_ENABLED | true cria a infraestrutura e exige configuração de envio válida. |
| EMAIL_ALLOWED_RECIPIENTS | Alimenta adote.email.allowed-recipients. Exemplo fictício `dev1@example.com,dev2@example.com`. Lista vazia bloqueia tudo em dev. |
| EMAIL_FROM e RESEND_API_KEY | Endereço simples no domínio verificado e chave restrita ao envio. |
| FRONTEND_BASE_URL | Base para o link de ativação. Exemplo local http://localhost:5173. |
| EMAIL_LOGO_URL | URL pública da logo, por exemplo https://assets.example.org/logo.png. |

Com envio ativo em dev, informe somente caixas de teste sob seu controle. A comparação usa strip e minúsculas com Locale.ROOT. Endereço inválido, domínio sem ponto ou item vazio entre vírgulas impede a inicialização. Uma lista inteiramente em branco é aceita e bloqueia tudo. A validação do formato não comprova titularidade. Reinicie após alterar a configuração. URLs HTTP de frontend e logo são aceitas em loopback apenas com dev isolado.

Para conferir, comece com lista vazia e um cadastro fictício. Verifique o 201, o hash e o aviso de bloqueio sem dados pessoais. Aguarde 60 s e reenvie. Confira o 202 e o novo hash sem chamada ao provedor. Para um teste real autorizado, inclua apenas a caixa controlada, reinicie e siga o [roteiro](../demandas/0004-ativacao-conta/postman.md). O assunto deve começar uma única vez com `[DEV] `. Sem dev, inclusive em produção, o serviço ignora a lista e preserva o assunto. Não use produção para testar o bloqueio.

### Como conferir o assunto de uma ativação

1. Sem enviar nada, abra a mensagem individual mais recente no Gmail e confira o horário. No menu dessa mensagem, use **Mostrar original** e confira somente o campo Subject do cabeçalho externo. Se o valor vier codificado em MIME, use a visualização decodificada da mensagem individual. Não compartilhe o original, o destinatário, o HTML ou o link.
2. Compare com o assunto do mesmo envio no painel do Resend, se disponível. O valor esperado é `[DEV] Ative sua conta na AdotE`. Uma conversa pode reunir mensagens com e sem prefixo. O título da conversa e o título HTML não validam o assunto individual. Se necessário, [desative temporariamente a visualização de conversas](https://support.google.com/mail/answer/5900?hl=pt-BR) e restaure a preferência após conferir.
3. Para repetir sem rede externa de e-mail, inicie o Docker e rode `.\mvnw.cmd "-Dtest=CadastroEmailDevIntegrationTest" test` na raiz. O teste usa PostgreSQL descartável e intercepta o POST do RestClient depois da serialização. As duas verificações cobrem cadastro autorizado e bloqueado.
4. Se um novo envio for necessário, use exclusivamente uma caixa autorizada na lista e o [roteiro local](../demandas/0004-ativacao-conta/postman.md). Confira o profile dev, o intervalo mínimo de 60 segundos e o horário do envio. Se o Subject individual realmente vier sem prefixo, desabilite EMAIL_ENABLED e reinicie antes de investigar a configuração e o processo que atendeu à requisição.
