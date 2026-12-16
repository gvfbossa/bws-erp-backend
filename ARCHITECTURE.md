# Arquitetura
Java 21, Spring Boot 4.2.0 (linha OSS suportada; Java 21 preservado), Maven Wrapper, Spring MVC, Data JPA, Hibernate, Security, Validation, MapStruct, Lombok opcional, Flyway, Springdoc, Actuator. PostgreSQL 17, HikariCP. Angular 18+ standalone: escolher versão estável suportada e Node LTS compatível, fixar versões e lockfile. TypeScript strict, Signals para estado local, RxJS HTTP, Reactive Forms, Tailwind, Angular Material, Chart.js e Lucide se compatíveis. Não duplicar bibliotecas sem necessidade. Backend monólito modular com contextos funcionais lógicos de usuários/core, catálogo, clientes, estoque, comercial, financeiro e dashboard. Organização física plana por responsabilidade conforme a seção abaixo; não criar subpackages por contexto sem necessidade concreta documentada. DTOs explícitos, entidades não serializadas, transações em serviços de aplicação. Coordenação entre contextos por serviços públicos; sem ciclos entre serviços e sem abstrações artificiais. Flyway é fonte do schema, ddl-auto=validate. UTC para instantes, LocalDate para validade; BigDecimal para dinheiro. REST JSON, ProblemDetail, paginação. JWT curto (15 min), assinatura forte via segredo externo, BCrypt e cadastro público sujeito à ativação da empresa; access token apenas em memória no frontend; sessão persistida e refresh opaco HttpOnly conforme o contrato 04.1A. CORS allowlist, autorização no servidor, rate limiting de login e antiforgery nas rotas de cookie. Actuator expõe apenas health público sem detalhes. Docker Compose local com banco, API e frontend; banco não exposto por padrão. Nginx para SPA e proxy /api no ambiente local; produção futura Contabo/Nginx/Firebase, não executar. Configuração por env, .env.example sem segredos, .gitignore. Backups e restore documentados. JUnit, Mockito, Testcontainers, MockMvc, Playwright. Sem Kafka, Redis, Kubernetes ou microserviços.

Identidade técnica obrigatória: workspace bwserp, backend diretamente na raiz bws-erp/ de workspace/backend/ (sem subpasta intermediária), groupId br.com.bossawebsolutions, artifactId bwserp-backend, package base br.com.bossawebsolutions.bwserp, banco PostgreSQL bwserp, projeto Compose bwserp. Usar prefixo bwserp em imagens, serviços ou volumes quando necessário. Nome de aplicação BWS ERP. Não usar ALHUME em identificadores técnicos ou branding padrão; apenas em dados sintéticos de validação opcionais.

## Execução faseada
A arquitetura acima é o alvo final. A Fase 1 implementou o backend e encerrou
com os testes isolados. A Fase 2 foi autorizada pelo usuário; o Bloco 2.1 cria
somente o modelo físico e migrations Flyway PostgreSQL 17. Aplicação integral,
validação do schema e operações reais continuam condicionadas à homologação em
banco; Compose, bootstrap e frontend não fazem parte deste bloco.

Bloco 1 da auditoria: Jackson não converte números JSON de ponto flutuante
para int/Integer; valores monetários permanecem BigDecimal. O decoder JWT exige
expiração futura (exp > instante atual), sem tolerância adicional, preservando
HS256, emissor, audiência e not-before. O emissor mantém validade de 900 segundos.
Dependências são recebidas exclusivamente por construtor, inclusive nos testes,
ou por parâmetros de métodos @Bean; não usar injeção por campos/setters.

Bloco 2: PagamentoRepository retorna TotalRecebidoProjection, independente da
aplicação, com somas válidas agrupadas para os IDs da página. RecebimentosService
converte a projeção para mapa; VendaService usa os totais sem carregar histórico
por venda na listagem. Histórico é reservado às respostas de detalhe.
Cliente usa @Version para concorrência otimista, complementado pela versão
obrigatória do consumidor no PATCH. Validar versão antes de alterar e fazer
flush antes de montar a resposta. Não alterar fetch de outras associações sem
benefício demonstrado; EAGER de estoque permanece até medição na Fase 2.

## Organização oficial do backend

A estrutura aprovada de packages é plana dentro de cada responsabilidade,
com base `br.com.bossawebsolutions.bwserp`:

```text
br.com.bossawebsolutions.bwserp
├── BwserpApplication
├── application
│   ├── dto
│   ├── exception
│   ├── mapper
│   ├── service
│   ├── security
│   └── support
├── config
├── domain
│   ├── entity
│   ├── enums
│   ├── exception
│   ├── repository
│   │   └── projection
│   └── support
└── web
    ├── controller
    └── exception
```

- `application.dto`: entradas/saídas explícitas, incluindo DashboardDto.View
  e VendaDto.Indicadores; não declarar DTOs dentro de serviços.
- `application.service`: casos de uso, coordenação e fronteiras transacionais.
  Preservar propagação MANDATORY, isolamento, locks e idempotência.
- `application.mapper`: conversão entidade/DTO via MapStruct;
  `application.security`: operador e proteção de login em execução;
  `application.support`: idempotência; `application.exception`: falhas de
  autenticação e limite do caso de uso, sem status HTTP.
- `config`: composição de beans, JWT, segurança, CORS e OpenAPI. Adaptadores
  que escrevem respostas HTTP pertencem a `web.exception`.
- `domain.entity`: entidades JPA e Registro; `domain.enums`: cada enum em
  arquivo individual, sem classe agrupadora Tipos; `domain.support`: Valores.
- `domain.exception`: RegraException classificada por TipoFalha de negócio,
  sem status, classes ou dependências HTTP. `web.exception.Erros` traduz para
  os códigos HTTP e ProblemDetail; ErrosSeguranca atende falhas dos filtros.
- `domain.repository`: interfaces Spring Data JPA;
  `domain.repository.projection`: records de leitura independentes da aplicação.
  LoteRepository retorna SaldoProjection, convertido pelo EstoqueService para DTO.
  O domínio não pode importar application, web ou config.
- `web.controller`: contratos REST e validação de entrada; delegar operações
  aos serviços. Manter a coordenação de pagamentos no controller de vendas.

Os contextos permanecem identificados por nomes e responsabilidades das
classes, sem subpackages funcionais ou módulos Maven adicionais. Associação
Lote/Produto e consultas de indicadores envolvendo Venda/Pagamento são
acoplamentos deliberados do monólito, preservados nesta refatoração. Não
acessar repositories de outro contexto a partir de serviços sem revisar essa
fronteira. Não criar packages vazios nem interfaces por serviço por convenção.

Testes seguem as responsabilidades em src/test/java; testes de fluxo entre
serviços ficam em application.service. Refatorações devem executar build
limpo, preservar contratos REST/OpenAPI, nomes JPA e valores de enums, além de
revisar nomes qualificados em JPQL. Esta mudança não autoriza migrations,
banco real, infraestrutura ou frontend.

## Bloco 3 — diagnóstico seguro e entidades encapsuladas

Erros registra falhas inesperadas pelo SLF4J/Logback já existente: um ERROR
por tratamento com eventId UUID do servidor, classe técnica da exceção e
classe/método do controller obtidos do HandlerMethod. EventId também integra
o ProblemDetail 500. Sem Throwable, mensagens, causas, frames, dados da
requisição ou identidade; isso reduz detalhe diagnóstico deliberadamente em
favor de confidencialidade. Erros previstos continuam nos handlers específicos
sem log de falha interna. Sem MDC, filtros ou dependências novos; o identificador
é de evento de erro, não rastreamento distribuído de toda requisição.

Entidades usam campos privados, getters e construtores JPA protegidos;
serviços constroem estado completo e chamam atualizar/movimentar/cancelar/
estornar. Auditoria é operação protegida de Registro. Venda expõe itens em
visão não modificável e calcula seu total ao montar itens antes da persistência.
ItemVenda e MovEstoque não oferecem mutação de snapshots/lançamentos.
Cliente conserva a comparação da versão esperada antes de atualizar campos;
nenhuma entidade tem setter de versão ou identificador.

MapStruct lê getters; regras de autorização, coordenação, locks e transações
permanecem nos mesmos serviços. Acesso JPA continua por campo, sem alterar
fetch, cascade, nomes, precisão, constraints ou schema futuro. Proxies e
compilação JPQL são verificáveis sem conexão; dirty checking, cascatas reais
e rollback continuam sujeitos à Fase 2. Formatação e limpeza alcançam todos
os fontes Java e testes, sem Lombok ou ferramenta nova no build.

## Bloco 4 — baseline de dependências suportada

Spring Boot 4.2.0 e BOM correspondente, Spring Framework 7.1.0, Security 7.2.0,
Data JPA 4.2.0, Hibernate ORM 7.4.15.Final, Jakarta Persistence 3.2 e Validation
3.1.1, Hibernate Validator 9.1.6.Final. Java 21 e Wrapper Maven 3.9.11 mantidos.
Springdoc 3.2.1 compatível com Boot 4.2; MapStruct 1.6.3 mantido. Flyway 12.11.0
e driver PostgreSQL 42.7.14 seguem o BOM, sem executar banco/migrations.

Starters específicos webmvc, security-oauth2-resource-server, flyway e testes
webmvc/security; não carregar módulos de testes de banco sem necessidade.
Jackson 3.1.8 é o mapper JSON, com JsonMapper recebido por construtor. Anotações
@JsonIgnore permanecem no namespace com.fasterxml.jackson.annotation, como
definido pelo Jackson 3. Não há databind/core Jackson 2 ou módulo de ponte.

Defaults relevantes preservados explicitamente: desconhecidos rejeitados,
float para int rejeitado, inteiros nulos encaminhados à validação anterior,
mensagem/stack trace de erro never e probes de health false. Conteúdo após um
objeto JSON é inválido e rejeitado com 400 pelo parser. Datas ISO, BigDecimal,
DTOs/entidades, transações e locks permanecem; persistência efetiva aguarda Fase 2.

Consulta oficial de suporte em 07/12/2026: OSS 4.2 até 31/12/2027. Revalidar
o ciclo de suporte nas próximas atualizações; ver fontes e evidências em
[RELATORIO_CORRECOES_BLOCO_04.md](RELATORIO_CORRECOES_BLOCO_04.md).

## Correções finais da reauditoria — Fase 1

JWT exige também subject presente e UUID textual canônico (hexadecimal pode
estar em maiúsculas). Decoder e converter rejeitam subject inválido; somente
falhas esperadas de autenticação são traduzidas para OAuth2AuthenticationException.
Atividade/perfil continuam consultados no servidor, sem confiar em claim de papel.

JsonConfig customiza o builder nativo do Jackson 3 pelo mecanismo do Boot.
MapperFeature.ALLOW_COERCION_OF_SCALARS=false e
EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS=true impedem strings numéricas e ordinais
em enums/números/booleanos. CoercionConfig impede números/booleanos em texto,
strings vazias convertidas em null não textual e datas numéricas. Null real,
texto vazio opcional de PATCH, enums textuais, UUIDs/datas ISO e BigDecimal
numérico permanecem. Não há desserializador próprio nem dependência nova.

Hibernate recebe hibernate.jdbc.log.errors=false e
hibernate.jdbc.log.warnings=false. A categoria org.hibernate.orm.jdbc.warn fica
OFF porque a falha de clearWarnings pode emitir Throwable mesmo com warnings
desabilitados. Somente a categoria do driver org.postgresql fica OFF para
impedir mensagens brutas/URL/propriedades; os logs gerais de Hibernate, batch
e aplicação continuam ativos. Erros/eventId preservados. Capturas isoladas do
helper, batch e driver não homologam toda a cadeia com PostgreSQL: F2-28 segue
obrigatório, incluindo pool, bootstrap, flush/commit e constraints reais.

## Fase 2 — Bloco 2.1: schema e migration inicial

`src/main/resources/db/migration/V1__modelo_fisico_inicial.sql` é a fonte do
schema inicial PostgreSQL 17. A aplicação mantém Flyway ativo, `ddl-auto=validate`
e `flyway.clean-disabled=true`. A migration não foi executada nesta etapa;
builds isolados não inicializam o datasource. UUID, `numeric(19,2)`, `date`,
`timestamp with time zone` (instantes UTC), enums textuais e versões `bigint`
seguem os mapeamentos JPA. As FKs proíbem exclusão referenciada, inclusive para
identificadores escalares/auditoria; FKs compostas preservam a coerência
produto-lote-item e lote-item-movimento. Checks locais complementam, sem
substituir, as regras de negócio nos serviços.

Os índices são alinhados às FKs e consultas observadas nos repositories. Sua
efetividade e necessidade final seguem pendentes de `EXPLAIN ANALYZE` com dados
sintéticos representativos (F2-27), assim como a validação de sintaxe,
`ddl-auto=validate`, Flyway, constraints e rollback em PostgreSQL real.

## Fase 2 — Bloco 2.2: execução local e bootstrap

Compose local dedicado declara somente PostgreSQL 17, projeto `bwserp`, bind
127.0.0.1 e volume nomeado persistente `bwserp-postgres-data`. Credenciais são
obrigatórias por `.env` ignorado pelo Git; `.env.example` contém placeholders.
Spring exige URL/credenciais do datasource e segredo JWT externos, Hikari tem
limites explícitos, Flyway executa antes da validação Hibernate e bootstrap.
Flyway mantém `clean-disabled=true`, Hibernate `ddl-auto=validate`, OSIV false
e UTC. O bootstrap usa BCrypt e lock advisory transacional específico do
PostgreSQL, cria ADMIN apenas se não houver ADMIN ativo e mantém auditoria
inicial sem autor (created_by/updated_by NULL, permitido pelo modelo). O estado
de aplicação real, migration, reinício e limitações constam em
`RELATORIO_FASE_02_BLOCO_02.md`; testes isolados não substituem a homologação de
concorrência, rollback e falhas de constraints.

## Fase 2 — Bloco 2.3A: testes PostgreSQL descartáveis

Os testes de integridade física/JPA usam Testcontainers com PostgreSQL 17,
tmpfs e porta aleatória, iniciado apenas na suíte `*IT`; o gate `clean verify`
permanece sem banco. Flyway é a única origem do schema e Hibernate permanece
em `validate`. Não se usa o volume local persistente. As evidências e limitações
estão em `RELATORIO_FASE_02_BLOCO_03A.md`; concorrência avançada pertence ao
Bloco 2.3B e suas evidências/limitações estão em
`RELATORIO_FASE_02_BLOCO_03B.md`.

## Fase 2 — Bloco 2.3B: concorrência, locks e idempotência

O Bloco 2.3B exercita F2-10 a F2-19 em PostgreSQL 17 descartável. Os testes de
concorrência usam threads/transações/conexões independentes, observam bloqueios
via `pg_stat_activity` e fazem leitura final fora das transações concorrentes.
`UsuarioService.editar` revalida perfil e atividade do operador após o lock
global ordenado dos usuários. O relatório do bloco discrimina interações
validadas, cobertura parcial e a ausência de alegação universal sobre deadlocks.
O gate isolado continua sem banco; os testes `*IT` rodam no gate de integração.
O OpenAPI permanece inalterado. Não iniciar o Bloco 2.3C sem nova autorização.

## Homologação final — Fase 2, Bloco 2.4

LoteRepository.findAll(Specification,Pageable) usa EntityGraph de produto;
MovEstoqueRepository.findAll usa lote/lote.produto. A correção específica do
N+1 mantém EAGER/JPA, transações/locks e paginação no banco. Projeções de saldo
continuam independentes de DTO; venda lista uma agregação financeira por página.
Gates: 368 isolados + 69 PostgreSQL, sem falhas/erros/ignorados. Evidências,
planos/índices e limites em RELATORIO_FASE_02_BLOCO_04.md (consolidação final).

Logging geral permanece ativo. Hibernate jdbc.log.errors=false foi revalidado
em constraints/flush/commit reais; driver/warnings seguem OFF especificamente.
Captura inclui batch, Hikari, Spring, handler e bootstrap. Servidor PostgreSQL
é canal independente: somente o Testcontainers usa verbosity terse, sem
statement/parâmetros de erro e com SQLState no prefixo. Configuração de produção
precisa de homologação própria; não há garantia universal sobre todos os logs.
Backup/restore independente validou conteúdo, Flyway, Hibernate e continuidade.
Fase 2 técnica encerrada no escopo exercitado; Fase 3 aguarda autorização.

## Fase 04 — Bloco 04.1A: renovação segura de sessão

Access JWT de 15min com sid obrigatório; sessão/família e histórico de digests
no PostgreSQL via V2. Ordem de locks usuário → sessão em login, refresh, logout
e validação Bearer; a edição administrativa mantém locks globais ordenados de
usuários e revoga as sessões do alvo na mesma transação. As consultas iniciais
de localização do refresh são escalares, evitando entidades obsoletas antes dos
locks. Cada autenticação válida registra atividade (8h), respeitando teto de24h.
Esse desenho serializa brevemente autenticações do mesmo usuário; BCrypt no
login também ocorre sob seu lock. Não adiciona cache ou infraestrutura.

Refresh/logout-all usam REQUIRES_NEW e noRollbackFor restrito à exceção esperada
de autenticação: a revogação por replay comita antes do401, mesmo quando o
chamador sofre rollback. Outros erros revertem consumo, sucessor e alterações
locais. Sem janela de tolerância, sem sessão HTTP do servlet, sem alterações
nas transações comerciais. Requisições já autorizadas podem concluir; não há
revogação retroativa de commits. Sessão inválida impede a próxima autenticação.

Antiforgery assinado e vinculado ao cookie, origem exata e bootstrap GET explícito
ficam no filtro/adaptador HTTP; cookie não autentica módulos comerciais. Prazos,
fluxo HTTP e configuração em API_CONTRACT.md. O frontend ainda precisa integrar
esse contrato em trabalho autorizado próprio; nenhuma implementação frontend
foi feita neste bloco. Nenhuma abstração de multiempresa foi antecipada.

## Fase 04 — Bloco 04.2A: SaaS multiempresa

Uma aplicação Spring Boot usa um schema PostgreSQL compartilhado. `Empresa`
tem UUID, situação e auditoria. `RegistroEmpresa` mapeia a FK imutável na
aplicação para cada registro empresarial e de sessão. O principal `Operador`
carrega o identificador da empresa derivado no servidor. Casos de uso propagam
esse contexto explicitamente, inclusive nas projeções, filtros de paginação e
locks. A leitura global de identidade por email/UUID e a localização do refresh
pelo digest servem à autenticação. A sessão bloqueada é buscada por empresa,
usuário e ID. A edição de usuários bloqueia somente os usuários da empresa,
ordenados por UUID, e preserva a ordem usuário → sessão na revogação.
FKs compostas reforçam os escopos dos relacionamentos e da auditoria.

## Fase 05 — Bloco 05.1 — fronteiras de assinatura

A sessão completa revalida a assinatura da própria empresa após os locks
usuário → sessão. Uma sessão curta de cobrança conserva o vínculo com
usuário e empresa e emite apenas a autoridade COBRANCA. Alterações de senha
ou de perfil invalidam a sessão pelo fluxo de revogação existente. A geração
de acesso muda quando a gratuidade termina, é revogada ou volta a conceder
cobertura após uma interrupção.

A plataforma serializa concessão, revogação e auditoria pelo lock da
assinatura. A expiração afeta a elegibilidade no próprio prazo. O agendador
do monólito materializa a situação e a auditoria em lotes de até 100
assinaturas, com `SKIP LOCKED`. Uma concessão após o fim também registra
a expiração ainda pendente na mesma transação. Uma futura operação de
Checkout deve adquirir o mesmo lock antes de persistir a intenção e
reavaliar a modalidade. A futura reconciliação de pagamentos deve avançar a
geração ao restaurar acesso após um intervalo sem cobertura.

## Fase 05 — Bloco 05.2 — fronteira Stripe

O cliente dedicado concentra SDK, verificação do webhook e validação das
leituras canônicas. A reserva de Checkout e sua chave estável são gravadas
sob lock da assinatura e confirmadas antes dos POSTs Stripe. O monólito
reconcilia intenções pelo Customer e pela sessão Stripe. A aplicação de
uma resposta depende da reserva atual e dos vínculos persistidos. As
mutações VIP usam o mesmo lock da assinatura.

O webhook confirma o registro durável de uma referência mínima. O agendador
usa uma reserva PostgreSQL com `SKIP LOCKED` para eventos e aplica
retentativas com intervalo crescente. Leituras remotas acontecem fora das
transações locais. A projeção comercial revalida revisão e identidade da
assinatura sob lock antes de aplicar o ciclo. A confirmação da projeção
precede a conclusão do evento. Reentregas após falha nessa fronteira
reconsultam o estado canônico.
