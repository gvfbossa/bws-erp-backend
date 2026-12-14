# Fase 2 — Bloco 2.2: PostgreSQL, configuração e bootstrap

Data: 08/12/2026.

## Estado incremental

Escopo autorizado: Compose PostgreSQL 17 local, configuração da aplicação,
execução real da V1 e bootstrap administrativo. Não iniciar o Bloco 2.3.

### Referência antes das alterações

- Documentação obrigatória lida, incluindo os requisitos, as especificações,
  os relatórios de auditoria e o relatório integral do Bloco 2.1.
- Build `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 363 testes,
  0 falhas, 0 erros e 0 ignorados; 15,227 s; JDK 21.0.7, Wrapper Maven 3.9.11,
  Spring Boot 4.2.0.
- Docker Engine 29.8.0 e Compose v5.5.1 disponíveis. Acesso inicial ao CLI
  `docker` foi bloqueado pelo confinamento snap; a verificação somente leitura
  foi autorizada fora dele. Não houve alteração nesse bloqueio.
- Inventário somente leitura: nenhum container `bwserp-postgres`, nenhum
  volume `bwserp-postgres-data`, imagem `postgres:17` ausente e porta local
  5433 livre. Não foram listados, acessados ou modificados recursos de outros
  projetos. A imagem ainda precisa ser obtida para executar o bloco.
- V1 existe e ainda não foi aplicada. Antes da execução será criado somente o
  volume dedicado e persistente desta configuração Compose.

### Inspeção de configuração e bootstrap

`application.yml` já externaliza a URL/usuário/senha JDBC e segredo JWT,
habilita Flyway com limpeza proibida, usa `ddl-auto=validate`,
`open-in-view=false`, UTC, CORS configurável, health sem detalhes/probes e
preserva Jackson estrito e logging JDBC específico. Hikari tinha apenas limite
máximo explícito. O DTO de usuário define nome/email/senha/perfil; senha tem
mínimo de 12 caracteres, limite de 72 caracteres e o serviço também verifica
72 bytes UTF-8 antes do BCrypt. Email é normalizado por `UsuarioService`.
Não existe bootstrap administrativo no código.

Nenhum fonte, configuração, migration, teste, Compose ou documentação além
deste registro incremental foi alterado nesta atualização.

## Resumo de implementação

Bloco em execução. Variáveis locais sintéticas, Compose, configuração da
aplicação, bootstrap e testes foram implementados. A primeira tentativa de
inicialização no sandbox não alcançou localhost por restrição de rede; repetida
fora dele contra o container dedicado, a V1 aplicou e o Spring Boot iniciou com
Flyway e `ddl-auto=validate`. Não foi necessária alteração da V1.

## Ambiente local

- Docker Engine 29.8.0; Docker Compose 5.5.1.
- Imagem `postgres:17`, executada como PostgreSQL 17.12.
- Projeto Compose `bwserp`; serviço/container `postgres`/
  `bwserp-postgres`; banco `bwserp`; bind `127.0.0.1:5433 → 5432`.
- Volume persistente dedicado `bwserp-postgres-data`, rotulado pelo projeto
  Compose `bwserp`. A inspeção anterior à criação não encontrou esse nome,
  container homônimo nem ocupação da porta. Nenhum recurso de outro projeto
  foi listado ou tocado.
- Healthcheck `pg_isready`; resultado observado `healthy`.
- `.env.example` lista apenas nomes e configurações não secretas. `.env` foi
  criado localmente com usuário, senha, segredo JWT e bootstrap aleatórios e
  sintéticos, modo `0600`, ignorado por `/.env` em `.gitignore`. Nenhum valor
  secreto é transcrito neste relatório.

Variáveis necessárias: `BWSERP_DB_PORT`, `BWSERP_DB_URL`,
`BWSERP_DB_USERNAME`, `BWSERP_DB_PASSWORD`, `BWSERP_JWT_SECRET`,
`BWSERP_CORS_ORIGINS`, `BWSERP_ESTOQUE_BAIXO`, `BWSERP_ADMIN_NOME`,
`BWSERP_ADMIN_EMAIL` e `BWSERP_ADMIN_SENHA`. Credenciais de bootstrap só são
exigidas quando não existe ADMIN ativo; URL JDBC e porta Compose devem coincidir.

Comandos reproduzíveis na raiz, após preencher `.env` sintético:

```sh
cp .env.example .env
chmod 600 .env
docker compose -p bwserp up -d postgres
docker compose -p bwserp ps
set -a && . ./.env && set +a
./mvnw spring-boot:run
```

Parar sem apagar dados: `docker compose -p bwserp stop postgres`. Remover somente
o container/rede preservando o volume: `docker compose -p bwserp down`.
Não usar `down -v`.

## Configuração da aplicação

`application.yml` preserva os requisitos existentes: datasource externo,
Flyway enabled e clean-disabled, Hibernate `ddl-auto=validate`,
`open-in-view=false`, timezone Hibernate UTC, Jackson 3 estrito, erros sem
stack/mensagem, logging JDBC específico e health sem detalhes/probes. Hikari
agora explicita máximo 10, mínimo idle 2, connection timeout 30s, validation
timeout 5s, idle timeout 10min e max lifetime 30min. O processo PostgreSQL usa
timezone UTC. Segredo JWT permanece obrigatório por env; CORS continua
configurável e não há origem permissiva padrão. Não houve fallback de banco,
segredo JWT, usuário ou senha administrativos.

## Migration, validação Hibernate e comparação física

O primeiro processo executou Flyway contra PostgreSQL **17.12**:

- `Successfully validated 1 migration`;
- `Successfully applied 1 migration ... version v1`;
- histórico consultado: versão `1`, `success=true`;
- no reinício e nas execuções de integração seguintes: schema na versão 1,
  `up to date`, sem reaplicar V1;
- `EntityManagerFactory` inicializado com Hibernate 7.4.15.Final e datasource
  PostgreSQL. Como a configuração efetiva contém `ddl-auto=validate`, a
  inicialização sem erro confirma a validação de tipos/colunas mapeados; não
  houve relaxamento de validação.

Conferência dos metadados do PostgreSQL, `information_schema`,
`pg_constraint` e `pg_indexes`, contra V1 e entidades:

| Tabela | Colunas | Resultado observado |
|---|---:|---|
| usuario | 10 | UUID/auditoria, strings, perfil textual e boolean; bootstrap sem autor |
| cliente | 11 | campos opcionais coerentes; version bigint NOT NULL |
| produto | 12 | peso integer opcional; preço numeric(19,2); enums/boolean coerentes |
| lote | 12 | fabricação/validade date; custo numeric(19,2); saldo integer; version bigint |
| venda | 17 | instante timestamptz(6); total numeric(19,2); versão bigint |
| item_venda | 11 | quantidade integer; snapshots numeric(19,2); relações compostas |
| pagamento | 16 | valor numeric(19,2); instantes timestamptz(6); chave/hash NOT NULL |
| mov_estoque | 11 | delta integer; associação opcional item/lote composta |
| **Total de negócio** | **100** | **Todas as oito tabelas presentes** |

Os seis campos monetários observados têm precisão 19 e escala 2. Instantes
`Instant` são `timestamp with time zone` precisão 6; `LocalDate` é `date`.
Enums foram persistidos como varchar textual. `cliente.version`, `lote.version`
e `venda.version` são bigint NOT NULL, default 0 e checks não negativos.

Contagens reais restritas às oito tabelas de negócio: 8 PK, 28 FK, 7 UNIQUE e
35 CHECK. As 28 FKs são `ON DELETE RESTRICT`; as duas FKs compostas
`fk_item_lote_produto (lote_id, produto_id)` e `fk_mov_item_lote
(item_venda_id, lote_id)` estão presentes com alvos corretos. Há 31 índices
explícitos `ix_*`, além dos índices de PK/UNIQUE e Flyway. Definições das checks
e uniques foram consultadas e correspondem à V1; sem divergência que exigisse
correção Java ou SQL. Nenhuma migration foi editada após aplicação e nenhum
schema foi apagado/recriado. Nenhum dado comercial foi inserido: somente um
ADMIN local sintético existe; produto, lote, venda, item, pagamento e movimento
permaneceram vazios após os testes.

Os índices são validados quanto à existência/definição, não ao plano de uso.
F2-27/EXPLAIN ANALYZE com volume sintético representativo continua pendente.

## Bootstrap administrativo

`BootstrapAdminRunner` recebe o serviço e os três valores por construtor após a
inicialização de Flyway/JPA. `BootstrapAdminService` é transacional e usa um
advisory lock transacional PostgreSQL antes da consulta de ADMIN ativo; isso
serializa inicializações concorrentes inclusive com emails distintos. Havendo
ADMIN ativo, retorna sem validar nem alterar as variáveis/conta. Sem ADMIN,
valida o mesmo `UsuariosDto.Criar` pelo Jakarta Validator, aplica o limite de
72 bytes UTF-8, normaliza email, recusa email já ocupado sem sobrescrever
usuário e grava senha exclusivamente pelo BCrypt existente. O primeiro
registro usa `created_by/updated_by = NULL`, necessário e permitido pela FK
autorreferente antes de existir operador. Mensagens de configuração são fixas e
não interpolam valores. Nenhum endpoint de cadastro foi criado.

Testes unitários focados: cinco cenários (criação/normalização/BCrypt, no-op com
ADMIN existente e variáveis inválidas, configuração ausente/inválida, limite
UTF-8 de senha e email já usado). Teste real PostgreSQL também inicia com banco
vazio no primeiro processo e confirma a criação; na suíte de integração, duas
threads com transações Spring independentes iniciam sem ADMIN e com emails
diferentes. Ambas concluíram sem exceção, somente uma nova conta ADMIN foi
persistida, e o fixture de usuário original foi restaurado ao final. Nenhum
hash ou segredo foi impresso.

## Inicialização, autenticação e reinício

`PostgresBootstrapIT` inicia servidor Spring Boot completo em porta aleatória,
executa V1/validate no próprio contexto e contém cinco testes reais: metadados;
ADMIN ativo, BCrypt e autoria nula; bootstrap repetido sem mudança de ID/hash;
concorrência do primeiro ADMIN; e health, login, expiração de 900 s, `/auth/me`,
OpenAPI administrativo e rejeições anônimas 401/Bearer. O processo principal
também foi parado/reiniciado contra a mesma base: Flyway validou V1 e declarou
schema atualizado, Hibernate iniciou, e um smoke HTTP nesse processo retornou
health 200, login 200, `/auth/me` 200, docs admin 200 e 401/Bearer para `/auth/me`
anônimo e 401 para docs anônimos. Administrador e dados permaneceram após
reinício; não houve duplicação. Health não incluiu credenciais.

Captura/varredura dos logs dos dois startups e da suíte de integração, comparada
em memória com usuário/senha do banco, segredo JWT, senha/email de bootstrap e
hash armazenado: nenhuma ocorrência. Foram registrados somente estados,
metadados de conexão não secretos e mensagens padrão de inicialização. Isso não
substitui a validação de falhas JDBC reais F2-28.

## Testes e contratos até o momento

| Gate | Resultado |
|---|---|
| Baseline exigida | `./mvnw -o -B -ntp clean verify`: BUILD SUCCESS; 363 testes, 0 falhas/erros/ignorados; 15,227 s |
| Teste unitário focado de bootstrap | BUILD SUCCESS; 5 testes, 0 falhas/erros/ignorados |
| PostgreSQL real, após ajustes | `-Dtest=PostgresBootstrapIT test`: BUILD SUCCESS; 5 testes, 0 falhas/erros/ignorados; 7,840 s |
| Build limpo final | `./mvnw -o -B -ntp clean verify`: BUILD SUCCESS; 368 testes, 0 falhas/erros/ignorados; 15,294 s |

A classe `PostgresBootstrapIT` termina em `IT` e é explicitamente executada em
comando separado; o gate isolado permanece executável sem banco e soma somente
as cinco novas regressões unitárias (363 → 368). Os testes existentes foram
mantidos. Um primeiro ensaio IT encontrou uma asserção que incluía a PK interna
do histórico Flyway no total de PKs; a consulta passou a limitar-se às oito
tabelas de negócio e a suíte final confirmou as contagens exatas. A tentativa
inicial de conexão feita no sandbox falhou por rede local bloqueada; a repetição
autorizada fora do sandbox concluiu normalmente.

OpenAPI anterior/posterior: SHA-256 idêntico
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`, 19 paths,
25 operações, sem diferenças. Bootstrap é configuração de startup, não altera
contratos ou documentação de operações. `pom.xml` e V1 permaneceram inalterados.

## Arquivos e alterações

Criados: `compose.yaml`, este relatório,
`application/service/BootstrapAdminService.java`, `config/BootstrapAdminRunner.java`,
`application/service/BootstrapAdminServiceTest.java` e
`integration/PostgresBootstrapIT.java`.

Modificados: `application.yml`, `.env.example`, `AGENTS.md`, `README.md`,
`ARCHITECTURE.md`, `DATA_MODEL.md`, `BUSINESS_RULES.md`, `API_CONTRACT.md`,
`ACCEPTANCE_CRITERIA.md`, `IMPLEMENTATION_PLAN.md`, `IMPLEMENTATION_REPORT.md`
e `domain/repository/UsuarioRepository.java`. `.gitignore` já ignorava `/.env`
e não exigiu mudança. Criado `.env` local ignorado, permissão 0600, com valores
sintéticos; não o listar nem transmitir.

Removidos: nenhum. Sem alterações em `pom.xml`, migration V1, contratos REST,
entidades, regras comerciais, frontend ou outros projetos.

## Situação F2-01, F2-02, F2-05 e F2-28

| Cenário | Situação nesta etapa | Evidência/limite |
|---|---|---|
| F2-01 — inicialização integral | **Executado no ambiente local** | Processo real e `@SpringBootTest` iniciaram com PostgreSQL; Flyway/JPA/health/login/JWT/me/docs e 401 exercitados. Não equivale a aprovação de produção. |
| F2-02 — Flyway/schema/reinício | **Parcialmente homologado** | V1 aplicada/validada, metadados conferidos, Hibernate `validate` inicia, restart preserva e não reaplica. Drift/checksum proposital e banco corrompido não foram ensaiados. |
| F2-05 — bootstrap | **Homologado nos cenários deste bloco** | Criação no primeiro startup, BCrypt, auditoria inicial, no-op, email ocupado, validação e concorrência real; não generaliza para outros fluxos. |
| F2-28 — logs/autenticação integral | **Parcial; pendência obrigatória** | Login/JWT/perfil atual, 401/Bearer, docs/health e marcador sensível ausente nos logs observados. Não foram provocadas violações reais de CHECK/UNIQUE/FK ou falhas de flush/commit/pool/driver. |

## Pendências, riscos e próximos blocos

- F2-28 obrigatório: capturar a cadeia de logging com violações reais e
  sintéticas controladas de constraints, flush/commit e concorrência; incluir
  Hibernate, driver, Hikari, Spring, bootstrap e servidor. Não declarar sigilo
  global com a varredura de startup/login apenas.
- F2-02 ainda precisa de validação de checksum/drift em uma base descartável
  isolada, sem alterar esta base de desenvolvimento.
- F2-03/04: provar violações de CHECK/UNIQUE/FK, SQLState, relações e rollback
  após tentativas de gravação; o gate atual conferiu definições, não todas as
  operações inválidas.
- F2-06–26: hidratação/dirty checking/cascatas, versões, locks comerciais,
  concorrência, idempotência, rollback e agregações reais permanecem pendentes,
  exceto a corrida específica do bootstrap verificada neste bloco.
- F2-27: medir SQL, EXPLAIN/BUFFERS e índices com dados sintéticos representativos.
- F2-29: houve reinício e persistência do ADMIN, sem backup/restore completo.
- A imagem usa tag major `postgres:17` e o ambiente observado resolveu 17.12;
  atualização automática do patch não é fixada por digest. `.env` é local e
  precisa ser recriado/preenchido por cada desenvolvedor; valores deste ambiente
  não são compartilhados.

## Parecer técnico final

**Bloco 2.2 implementado e validado para desenvolvimento local dedicado.** A V1
foi aplicada sem mudança, Hibernate validou o schema, o primeiro ADMIN foi
criado com proteção concorrente e senha BCrypt, autenticação real funcionou e
reinício preservou dados sem duplicação. Suite isolada: 368/368; suíte real PG
focada: 5/5; OpenAPI inalterado. Estado final do container e do volume será
registrado: a aplicação foi encerrada e o container `bwserp-postgres` está
parado (`Exited (0)`). O volume `bwserp-postgres-data` continua presente e
identificado pelo projeto Compose `bwserp`; nenhum volume foi removido. Para
retomar o ambiente, use `docker compose -p bwserp up -d postgres` e depois
inicie a aplicação com as variáveis do `.env` carregadas.

Isto não encerra a Fase 2, não certifica todos os efeitos de constraints,
concorrência/rollback comerciais, desempenho ou sigilo integral JDBC, e não
autoriza produção nem o Bloco 2.3.
