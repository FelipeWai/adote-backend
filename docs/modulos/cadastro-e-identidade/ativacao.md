# Ativação de contas por e-mail

Leia em conjunto com o [cadastro](README.md), a [ADR 0005](../../arquitetura/adr/0005-ativacao-conta.md) e o [roteiro funcional](../../demandas/0004-ativacao-conta/postman.md).

## Mapa de leitura

Cada nome abaixo corresponde a um arquivo Java na [raiz dos packages](../../../src/main/java/com/adote_me/api/). A aplicação é um monólito modular. ApiApplication inicializa Spring Boot e a descoberta de propriedades.

~~~text
com.adote_me.api
├── cadastro
│   ├── documentation, dto, exception
│   └── normalization, service, validation
├── ong
│   └── entity, repository
├── usuario
│   ├── ativacao
│   │   └── documentation, dto, email, event, exception
│   ├── entity, enums, repository
│   └── token
├── security.config
└── shared
    ├── config, documentation, exception, validation
    └── email
        └── exception, resend
~~~

| Package | Classes e responsabilidades |
|---|---|
| cadastro | CadastroController recebe POST /ongs. CadastroApi descreve a operação e CadastroOpenApiConfig monta o exemplo conforme a versão vigente. |
| cadastro.dto | CadastroRequest agrega OngCadastroRequest (identificação), EnderecoCadastroRequest (localização), ResponsavelCadastroRequest (dados pessoais e senha) e AceiteCadastroRequest (documento e versão). CadastroResponse limita a saída a IDs e status. |
| cadastro.service, normalization, validation | CadastroService coordena a transação, CadastroNormalizer normaliza campos e AceiteValidator verifica a política vigente. AceiteInvalidoException identifica aceite rejeitado. CnpjJaCadastradoException e EmailJaCadastradoException identificam duplicidades. |
| ong | Ong e EnderecoOng representam instituição e endereço. OngRepository consulta CNPJ e grava a ONG. EnderecoOngRepository grava o endereço. |
| usuario.entity, enums | Usuario protege a transição de StatusUsuario e recebe CargoUsuario. AceiteUsuario registra consentimento por TipoDocumento. TokenUsuario controla validade, consumo e renovação por FinalidadeToken. |
| usuario.repository | UsuarioRepository verifica e-mail e bloqueia por ID ou e-mail. TokenUsuarioRepository projeta o ID do dono e consulta o registro atual. AceiteUsuarioRepository persiste o aceite. |
| usuario.token | GeradorToken gera o segredo e calcula o digest. TokenUsuarioService emite ou renova dentro da transação chamadora. |
| usuario.ativacao | AtivacaoContaController delega a AtivacaoContaService.ativar ou ReenvioAtivacaoService.reenviar. O primeiro consome e ativa. O segundo coordena elegibilidade, espera, emissão e publicação. TokenAtivacaoInvalidoException unifica rejeições de negócio. |
| usuario.ativacao.dto, documentation | AtivacaoRequest valida o token, ReenvioAtivacaoRequest valida o endereço e ReenvioAtivacaoResponse leva mensagem genérica. AtivacaoContaApi declara o contrato OpenAPI. |
| usuario.ativacao.event, email | TokenAtivacaoEmitidoEvent leva os dados em memória. EmailAtivacaoListener aguarda o commit. EmailAtivacaoService compõe link e HTML. |
| shared.config, validation | ClockConfig fornece Clock UTC, FrontendProperties define a URL base e ValidationConfig configura mensagens em pt-BR. |
| shared.email | EmailProperties agrupa logo e lista de destinatários. EmailConfig publica um único EmailService se o envio estiver habilitado. Em dev o decorator EmailDevService verifica a lista e prefixa o assunto antes de delegar ao transporte. EmailMessage leva destino, assunto e HTML. EmailService isola o transporte. EmailEnvioException classifica falhas. |
| shared.email.resend | ResendProperties agrupa chave, remetente e prazos. ResendConfig valida as opções e cria cliente e pool. ResendEmailRequest representa o payload do provedor. ResendEmailService envia e interpreta o status HTTP. |
| security.config | CorsProperties lê as origens e CorsConfig fornece a política ao Spring Security. SecurityConfig configura Argon2id e filtros. FiltroLimiteAtivacao identifica operação e IP e escreve 429. LimitePorIp administra buckets por chave. |
| shared.exception | GlobalExceptionHandler traduz falhas. DadosInvalidosException carrega violações após normalização. ErroCampo expõe campo e mensagem. CodigoErro identifica a categoria. ProblemDetailMvcConfig ajusta type e instance no MVC. |
| shared.documentation | OpenApiConfig define metadados e AdoteProblem descreve o schema compartilhado. |

## Cadastro

~~~mermaid
sequenceDiagram
    participant C as Cliente
    participant M as CadastroController
    participant S as CadastroService
    participant D as PostgreSQL
    participant T as TokenUsuarioService
    participant E as ApplicationEventPublisher
    participant L as EmailAtivacaoListener
    C->>M: POST /ongs
    M->>S: cadastrar(request)
    S->>S: normalizar, validar, verificar unicidade e aplicar Argon2id
    S->>D: ONG, endereço, usuário PENDENTE e aceite
    S->>T: emitirTokenAtivacao(usuario)
    T->>D: persistir hash e datas
    T-->>S: original em memória
    S->>E: publishEvent
    alt commit confirmado
        S->>D: commit via Spring
        opt envio habilitado
            E->>L: callback AFTER_COMMIT
            L->>L: solicitar envio síncrono
        end
        M-->>C: 201 com IDs e PENDENTE
    else falha antes da confirmação
        S->>D: rollback sem envio
        M-->>C: erro mapeado
    end
~~~

[CadastroService.cadastrar](../../../src/main/java/com/adote_me/api/cadastro/service/CadastroService.java) revalida dados normalizados antes de gravar. A consulta prévia permite mensagens de conflito. Sob disputa, as constraints determinam o vencedor. A senha usa Argon2id. O segredo de ativação tem entropia própria. Em [GeradorToken.gerarToken](../../../src/main/java/com/adote_me/api/usuario/token/GeradorToken.java) o trecho é

~~~java
byte[] bytes = new byte[32];
secureRandom.nextBytes(bytes);
return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
~~~

A string resultante de 43 caracteres é a entrada UTF-8 de SHA-256. O banco recebe somente o hash hexadecimal minúsculo de 64 caracteres. A V4 limita a uma linha por usuário e finalidade, inclusive após uso. A V6 garante unicidade global do hash. A ativação não aceita tokens de recuperação. A finalidade de recuperação está reservada no schema.

## Ativação

~~~mermaid
sequenceDiagram
    participant C as Cliente
    participant M as AtivacaoContaController
    participant S as AtivacaoContaService
    participant D as PostgreSQL
    C->>M: POST /auth/ativacao
    M->>S: ativar(token)
    S->>D: projetar usuario_id por hash e finalidade
    opt ID encontrado
        S->>D: findByIdForUpdate
        S->>D: findByUsuarioIdAndFinalidade após lock
        S->>S: comparar hash, status e validade
    end
    alt elegível
        S->>S: ativar e consumir
        S->>D: flush e commit
        M-->>C: 204 vazio
    else indisponível
        S-->>M: TokenAtivacaoInvalidoException
        M-->>C: 400 TOKEN_ATIVACAO_INVALIDO
    end
~~~

[AtivacaoContaService.ativar](../../../src/main/java/com/adote_me/api/usuario/ativacao/AtivacaoContaService.java) consulta primeiro um ID escalar. Isso evita manter uma entidade de token antiga no contexto enquanto espera pelo usuário. Os dois serviços usam PESSIMISTIC_WRITE na mesma linha de usuário. Se o reenvio ganhar, o hash lido depois da espera difere. Se a ativação ganhar, o próximo reenvio encontra ATIVO. Duas ativações só permitem um consumo. O lock não reserva e-mails inexistentes.

Após as verificações, as duas chamadas reais são

~~~java
usuario.ativar();
token.consumir(agora);
~~~

As entidades estão gerenciadas. No flush o Hibernate detecta mudanças por dirty checking e envia os UPDATEs. Uma falha no commit desfaz ambos. Não há necessidade de save adicional. Open Session in View está desligado. O cliente não recebe sessão, JWT ou novo segredo.

## Reenvio

~~~mermaid
sequenceDiagram
    participant C as Cliente
    participant M as AtivacaoContaController
    participant S as ReenvioAtivacaoService
    participant D as PostgreSQL
    participant T as TokenUsuarioService
    participant E as Eventos Spring
    C->>M: POST /auth/ativacao/reenviar
    M->>S: reenviar(email)
    S->>D: findByEmailForUpdate após strip e lower case
    opt usuário PENDENTE
        S->>D: buscar token de ativação
        opt ausente ou gerado há pelo menos 60 s
            S->>T: emitirTokenAtivacao
            T->>D: inserir ou renovar na mesma linha
            S->>E: publishEvent
        end
    end
    S->>D: commit
    opt evento e envio habilitado
        E->>E: envio síncrono após commit
    end
    M-->>C: 202 genérico
~~~

[ReenvioAtivacaoService.reenviar](../../../src/main/java/com/adote_me/api/usuario/ativacao/ReenvioAtivacaoService.java) usa Locale.ROOT e verifica a geração persistida, mesmo se o envio anterior falhou. Bean Validation ocorre antes da normalização. Um e-mail com espaços pode ser rejeitado na entrada. O segundo reenvio concorrente vê a nova geração. A leitura de cooldown e a consulta interna de emissão são separadas. Isso mantém a política no serviço de reenvio e a emissão comum ao cadastro. O envio pode demorar mais que o caminho inelegível e revelar diferenças de latência. Não há espera artificial.

## Ciclo do segredo e transações

~~~mermaid
stateDiagram-v2
    [*] --> Vigente: emissão
    Vigente --> Consumido: ativação e uso atômicos
    Vigente --> Expirado: agora >= expiraEm
    Vigente --> Invalidado: invalidadoEm já preenchido
    Vigente --> Vigente: renovação troca o hash
    Expirado --> Vigente: renovação
    Invalidado --> Vigente: renovação
    Consumido --> [*]: usuário ativado
~~~

São estados derivados dos campos, sem enum persistido de estado do token. O diagrama mostra o fluxo normal. A API não oferece invalidação direta. Renovação exige usuário pendente e cooldown, inclusive se houver registro já usado para um usuário ainda pendente. TokenUsuario.renovar zera tentativas e limpa utilizadoEm e invalidadoEm. O relógio é truncado a microssegundos. No instante exato de expiração, 24 horas após geração, o link já falha.

~~~mermaid
flowchart TD
    subgraph TX[Transação de cadastro ou reenvio elegível]
        A[Service transacional] --> B[Emissão com MANDATORY]
        B --> C[Publicação do evento]
        C --> D{Commit confirmado?}
    end
    D -->|Não| F[Rollback e descarte]
    D -->|Sim| G{Listener habilitado?}
    G -->|Sim| H[AFTER_COMMIT na thread chamadora]
    H --> I[HTML e POST ao Resend]
    G -->|Não| J[Retorno]
    I --> J
~~~

[TokenUsuarioService.emitirTokenAtivacao](../../../src/main/java/com/adote_me/api/usuario/token/TokenUsuarioService.java) exige transação existente com Propagation.MANDATORY. A emissão não pode confirmar isoladamente. ApplicationEventPublisher publica dentro da transação. O [listener](../../../src/main/java/com/adote_me/api/usuario/ativacao/email/EmailAtivacaoListener.java) usa

~~~java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
~~~

Sem transação o callback não executa. Sem envio habilitado não há listener de envio, mas a emissão continua. Após commit o banco já liberou os locks. A thread e recursos do Spring podem continuar ocupados durante a chamada. Uma interrupção do processo pode perder o envio. A ordem de chegada dos e-mails não é garantida. Somente o último hash vale.

## Transporte e operação

[EmailAtivacaoService](../../../src/main/java/com/adote_me/api/usuario/ativacao/email/EmailAtivacaoService.java) carrega o [HTML](../../../src/main/resources/templates/email/ativacao-conta.html) em UTF-8, valida placeholders e escapa valores em uma passagem. Compõe /ativar-conta?token= no frontend. Nunca enviar o segredo pela query da API. O frontend deve evitar histórico, analytics e logs com a URL completa.

[ResendConfig](../../../src/main/java/com/adote_me/api/shared/email/resend/ResendConfig.java) configura RestClient com Apache HttpClient 5, pool, espera por conexão e conexão de 2 s e leitura de 5 s. Esses prazos não definem um teto global da operação. Sem cookies, redirects ou retries automáticos. ResendEmailService envia POST https://api.resend.com/emails com Bearer e JSON. Aceita 2xx, ignora o corpo e traduz demais status ou falhas de comunicação. O listener registra motivo seguro ou classe inesperada sem mensagem bruta. O erro de envio não desfaz o commit. Ajustes inválidos de configuração podem impedir startup.

| Ambiente | Comportamento |
|---|---|
| Padrão | EMAIL_ENABLED=false, Swagger desligado, Flyway ligado, ddl-auto validate e open-in-view false. |
| dev | [Lista de destinatários](../../desenvolvimento/setup-local.md) obrigatória para enviar e prefixo [DEV] mesmo com profiles combinados. Banco pelo .env e documentação habilitada. Quando dev é o único profile ativo, aceita HTTP local para frontend e logo. |
| test | Envio desligado por padrão. Testes específicos configuram valores fictícios e substituem o transporte. |
| Deploy futuro | Configurar datasource, segredos, domínio verificado, EMAIL_FROM, RESEND_API_KEY, FRONTEND_BASE_URL e EMAIL_LOGO_URL HTTPS. Só então habilitar EMAIL_ENABLED. Revisar proteção de borda, logs e rastreamento. |

## Contratos públicos e proteção

`POST /ongs` permanece 201. `POST /auth/ativacao` com `{"token":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"}` aceita exatamente 43 caracteres do alfabeto URL-safe, sem trim, e responde 204 vazio. Falha de negócio retorna 400 application/problem+json

~~~json
{"type":"about:blank","title":"Bad Request","status":400,"detail":"O link de ativação é inválido ou não está mais disponível.","instance":"/auth/ativacao","code":"TOKEN_ATIVACAO_INVALIDO"}
~~~

`POST /auth/ativacao/reenviar` com `{"email":"contato@example.org"}` valida até 255 caracteres. O serviço aplica strip e minúsculas. 202 application/json

~~~json
{"message":"Caso exista uma conta elegível para ativação, um novo link poderá ser enviado."}
~~~

Conta ausente, inelegível, cooldown, emissão, envio desligado e falha esperada compartilham o contrato. A duração pode revelar o caminho executado pelo envio síncrono. Sem login, JWT ou GET de ativação.

Content-Type application/json. Accept application/json ou `*/*`. 400 DADOS_INVALIDOS inclui errors com field e message. Corpo ilegível dá 400 REQUISICAO_INVALIDA, mídia incompatível 415 TIPO_CONTEUDO_NAO_SUPORTADO, Accept incompatível 406 sem corpo, falha interna 500 ERRO_INTERNO. DTOs ocultam valores no toString. Não registrar corpos ou links.
HTTP Basic stateless mantido. Somente os três POST são públicos no negócio. Documentação segue springdoc por profile e despachos ERROR seguem liberados.

### Limites por endereço
O [CORS](../../desenvolvimento/setup-local.md#cors-e-vite) é processado primeiro. Preflights válidos terminam antes do limitador. Origens autorizadas podem ler Retry-After mesmo em 429.

Os mesmos PathPatternRequestMatcher de método e caminho exato servem para autorização e para o filtro instalado uma vez antes de BasicAuthenticationFilter. A cota inclui erros de validação e transporte que chegam ao filtro. Sem cota, não há leitura MVC, service ou SQL da operação. 429 application/problem+json com code LIMITE_REQUISICOES_EXCEDIDO e Retry-After em segundos inteiros arredondados para cima. Outra requisição concorrente pode ocupar a próxima vaga.

Com server.forward-headers-strategy=none, getRemoteAddr usa o par da conexão. Não interpretar X-Forwarded-For, Forwarded ou X-Real-IP. Em deploy com proxy, bloquear acesso direto à origem, remover cabeçalhos externos, reconstruí-los no proxy e configurar no servidor apenas saltos e redes confiáveis. Testar IPv4, IPv6 e spoofing antes de mudar a estratégia.

Cada operação tem cache próprio e criação atômica por IP. Bucket4j 8.14.0 (core JDK 17 compatível com Java 21) evita implementar consumo concorrente e cálculo de espera. Relógio monotônico e reposição integral por intervalo contado da criação do bucket. Até 10 ativações por minuto ou 5 reenvios por 10 minutos. Rajadas próximas da virada podem somar duas cotas. Caffeine 3.3.1 gerenciado pelo Boot limita cada cache a 10000 chaves com manutenção eventual e expiração após inatividade igual ao intervalo. Pode haver excesso transitório antes da manutenção. Sob pressão, expulsão ou recusa de retenção permite recriar cota. Contadores locais reiniciam com o processo. NAT compartilha cota, rotação de IP, ataques distribuídos e múltiplas réplicas reduzem eficácia. Exigir proteção volumétrica e política global na borda ao escalar. Avaliar limite dedicado para /ongs devido a Argon2id e envio, medindo impacto e aprovando o novo 429 antes de alterar o contrato.

Configure os valores em [application.yaml](../../../src/main/resources/application.yaml) sob adote.limites com max-ips por operação, ativacao, intervalo-ativacao, reenvio e intervalo-reenvio. Use capacidades positivas e intervalos de pelo menos 1 s. Não confundir a cota de IP com o cooldown persistido do usuário. O [filtro](../../../src/main/java/com/adote_me/api/security/config/FiltroLimiteAtivacao.java) escreve diretamente a resposta de bloqueio porque executa antes do MVC. Para detalhes consulte [Bucket4j](https://bucket4j.com/8.14.0/toc.html) e [Caffeine](https://github.com/ben-manes/caffeine/wiki/Eviction).
