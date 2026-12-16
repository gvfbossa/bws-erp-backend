# BWS ERP — backend

## Fase 04 / Bloco 05A — checkpoint de dependências

Análise da coleta externa concluída na seção22.3 do relatório05A: o patch
CLI/build21.2.33 mantém as cadeias vulneráveis e não foi selecionado como
correção. Não há lote corretivo compatível com Angular21 demonstrado nas
evidências; nenhuma versão foi alterada. Backend sem correspondências nas
coordenadas consultadas, com cobertura interna de build ainda pendente.
Bloco não homologado; aguardando decisão do responsável.

Retomada por coleta manual: as auditorias fornecidas pelo responsável foram
validadas (18 registros dev, 1 alto / 17 moderados; runtime zero), com conteúdo
semântico idêntico ao histórico. O POM efetivo também foi validado. A seção22.2
do relatório registra os29advisories e a coleta complementar. O roteiro local
`CONSULTAS_EXTERNAS_FASE_04_BLOCO_05A.py` prepara uma execução manual de consultas
públicas, sem instalações. Ainda não há atualização ou homologação do bloco.

Em 14/12/2026, a auditoria atualizada foi interrompida por bloqueio de resolução
do registry npm (`ENOTFOUND registry.npmjs.org`). Nenhuma versão, código da
aplicação, contrato ou migration foi alterado. O inventário Maven offline foi
gerado; auditoria de segurança atual e atualizações continuam pendentes.
Os 437 testes backend abaixo são históricos, não reexecutados neste bloco.
Estado, evidências e retomada em
[RELATORIO_FASE_04_BLOCO_05A.md](RELATORIO_FASE_04_BLOCO_05A.md).

Monólito modular Java 21 / Spring Boot 4.2.0. Produto genérico da Bossa Web
Solutions. O Bloco 04.2A acrescenta isolamento por empresa ao backend. O Bloco 2.2 configura PostgreSQL local, migração e
bootstrap. Os Blocos 2.3A e 2.3B cobrem, respectivamente, integridade/JPA e
concorrência/locks/idempotência em PostgreSQL descartável. O Bloco 2.4 encerrou
a homologação técnica da Fase 2 no escopo exercitado: 368 testes isolados e
69 PostgreSQL, sem falhas/erros/ignorados. Limites e parecer na consolidação
final de RELATORIO_FASE_02_BLOCO_04.md. Fase 3 depende de autorização explícita;
produção continua condicionada à preparação operacional.

## Compilação e testes

Requisitos: JDK 21 e acesso ao Maven Central no primeiro build. O Wrapper fixa
Maven 3.9.11; não exige Maven instalado.

A pasta `bws-erp/` já é a raiz Maven. Execute nela:

```sh
./mvnw clean verify
# Windows: mvnw.cmd clean verify
# Cache completo: ./mvnw -o clean verify
```

Os testes usam JUnit, Mockito, MockMvc e metadados Hibernate. Não usam banco,
H2 ou containers. O teste de metadados instala um ConnectionProvider que falha
se qualquer conexão for solicitada; apenas compila o modelo e as consultas.
O Mockito recebe seu agente no início da JVM pelo Surefire, sem autoanexação.

Resultados: `target/surefire-reports/`. Jar:
`target/bwserp-backend-0.1.0-SNAPSHOT.jar`.
OpenAPI gerado e verificado pelo teste MVC: `target/openapi.json`.
O arquivo é gerado diretamente dos controllers/DTOs, com nomes únicos de
schemas por módulo, exemplos sintéticos e contratos de erro.

O Bloco 2.1 criou a migration inicial PostgreSQL. A execução real e os
resultados do Bloco 2.2 estão em
[RELATORIO_FASE_02_BLOCO_02.md](RELATORIO_FASE_02_BLOCO_02.md). A suíte isolada
não prova locks concorrentes, rollback ou efeitos de constraints.

### Testes de integração PostgreSQL descartável — Blocos 2.3A e 2.3B

Requer Docker disponível. Rode separadamente da suíte isolada:

```sh
./mvnw -o -B -ntp -Dtest='Postgres*IT' test
```

Esses testes iniciam PostgreSQL 17 com Testcontainers, porta aleatória e
armazenamento temporário; Ryuk remove os recursos ao encerrar a JVM. A V1 é
aplicada exclusivamente por Flyway. Indisponibilidade do Docker causa falha
explícita; não há fallback para H2 nem dependência do banco/volume persistente
do ambiente de desenvolvimento. Os testes `*IT` não rodam no `clean verify`
isolado. `PostgresConcurrencyIT` acrescenta concorrência com serviços reais,
conexões independentes e observação de locks no PostgreSQL. Execute com o mesmo
comando acima. Consulte `RELATORIO_FASE_02_BLOCO_03A.md` e
`RELATORIO_FASE_02_BLOCO_03B.md` e o complemento 2.3C para gates e limitações.
Os cenários finitos não provam ausência universal de deadlocks nem equivalem
à homologação de produção.

## Cadastro público e recuperação de senha

O cadastro público de PF ou PJ cria um tenant pendente de ativação e seu
primeiro ADMIN. O responsável informa CPF e telefone em ambas as modalidades,
e o tenant recebe um endereço cadastral.
Os endpoints e limites estão no [contrato da API](API_CONTRACT.md#fase-04--bloco-044a--cadastro-público-e-recuperação-de-senha).

Para habilitar a emissão por SMTP, configure `BWSERP_SMTP_HOST`,
`BWSERP_SMTP_PORTA` (padrão 587), `BWSERP_SMTP_REMETENTE` e
`BWSERP_RECUPERACAO_URL_PUBLICA`. Configure `BWSERP_SMTP_USUARIO` e
`BWSERP_SMTP_SENHA` em conjunto quando o servidor exigir autenticação.
O SMTP exige STARTTLS e valida o certificado e o hostname do servidor.
Host vazio desabilita a emissão. A URL pública é a URL completa da página
que consumirá o fragmento `#token=…`, sem query ou fragmento configurado.
Use HTTPS. HTTP é aceito somente para loopback.

## Organização e persistência

| Contexto funcional lógico | Responsabilidade |
|---|---|
| core | usuários, autenticação, autorização, auditoria, erros e paginação |
| catalogo | produtos genéricos, preços e perecibilidade |
| clientes | cadastro e inativação de clientes |
| estoque | lotes, entrada, ajustes, perdas, FEFO e movimentos |
| financeiro | registros manuais de recebimento e estorno |
| comercial | vendas, itens e coordenação transacional dos demais serviços |
| dashboard | indicadores por perfil e alertas de estoque |

Os contextos são lógicos; os packages físicos são planos por responsabilidade:

```text
br.com.bossawebsolutions.bwserp
├── application/{dto,exception,mapper,service,security,support}
├── config
├── domain/{entity,enums,exception,repository,repository.projection,support}
└── web/{controller,exception}
```

Cada item entre chaves representa um package. Não há subpackages por contexto,
packages vazios ou módulos Maven adicionais. BwserpApplication permanece na
raiz Java. O padrão oficial está em [ARCHITECTURE.md](ARCHITECTURE.md).

Coordenação por serviços: DashboardService → VendaService/EstoqueService;
VendaService → UsuarioService/ClienteService/EstoqueService/RecebimentosService;
EstoqueService → ProdutoService. Rotas de recebimento continuam em
VendaController. A associação Lote/Produto e as consultas de indicadores entre
agregados são acoplamentos preservados e deliberados.

DTOs e mappers ficam na aplicação, fora dos serviços. Os oito enums anteriores
são arquivos individuais; TipoFalha classifica falhas de negócio sem HTTP.
RegraException fica em domain.exception; falhas de autenticação e limite de
login ficam em application.exception. A tradução para ProblemDetail/status,
inclusive falhas dos filtros de segurança, ocorre em web.exception.
Repositories não dependem de DTOs da aplicação: SaldoProjection é convertido
pelo EstoqueService antes da resposta. Os testes espelham essas responsabilidades.

Consulte [PACKAGING_REFACTORING_REPORT.md](PACKAGING_REFACTORING_REPORT.md)
para a estrutura anterior, decisões e validações da refatoração.

JPA contém oito entidades, UUIDs, enums como strings, precisão monetária 19,2,
índices declarados e constraints de unicidade. A migration
`src/main/resources/db/migration/V1__modelo_fisico_inicial.sql` materializa o
schema e as FKs escalares/compostas; ela foi aplicada e validada em PostgreSQL
17.12 no Bloco 2.2, conforme as evidências do relatório correspondente.
Flyway é a fonte do schema; `ddl-auto=validate` e `clean-disabled=true` estão
preservados. Não há exclusão física nos contratos.

Produto e lotes são bloqueados em ordem determinística. A venda planeja FEFO
sob locks, persiste os itens e aplica os movimentos na mesma transação. Produtos
e lotes são revalidados após os locks; preço e custo ficam nos itens como
snapshots. Serviços internos que precisam compartilhar locks exigem transação
existente (MANDATORY). Registro de pagamento, estorno e cancelamento bloqueiam
a venda. A constraint de idempotência complementa a serialização por operador;
o tratamento de corrida usa uma nova transação após rollback.

## Configuração PostgreSQL para homologação posterior

`.env.example` lista apenas nomes e valores não secretos. Spring recebe as
variáveis do processo; não carrega arquivos `.env` automaticamente.

| Variável | Uso |
|---|---|
| BWSERP_DB_URL | URL JDBC PostgreSQL 17, banco bwserp |
| BWSERP_DB_USERNAME / BWSERP_DB_PASSWORD | usuário e senha locais |
| BWSERP_JWT_SECRET | Base64 de pelo menos 32 bytes aleatórios; sem fallback |
| BWSERP_CORS_ORIGINS | origens exatas separadas por vírgula; vazio nega CORS |
| BWSERP_ESTOQUE_BAIXO | limite inclusivo não negativo; padrão 10 |
| BWSERP_EMPRESA_NOME | nome para bootstrap local de ADMIN em banco vazio sem configuração de plataforma |
| BWSERP_ADMIN_NOME / EMAIL / SENHA | bootstrap opcional de ADMIN comercial na empresa inicial ativa |
| BWSERP_SUPER_ADMIN_1_NOME / EMAIL / SENHA e BWSERP_SUPER_ADMIN_2_NOME / EMAIL / SENHA | provisionamento das duas contas permanentes no tenant INTERNA |

O primeiro ADMIN da empresa inicial ativa é criado com BCrypt e lock advisory
transacional após passar pela validação de cadastro. As contas existentes
conservam suas credenciais.
Não usar credenciais ou dados reais para validação.

## PostgreSQL local — Fase 2, Bloco 2.2

Pré-requisitos: Docker Engine e Docker Compose. O Compose contém somente
PostgreSQL 17, publica a porta configurada apenas em `127.0.0.1`, usa o projeto
`bwserp` e mantém dados no volume dedicado `bwserp-postgres-data`.

1. Copie `.env.example` para `.env`, ajuste `BWSERP_DB_PORT` e a porta na URL
   `BWSERP_DB_URL` para o mesmo valor, e informe usuário/senha locais sintéticos,
   um `BWSERP_JWT_SECRET` Base64 com pelo menos 32 bytes e, em banco vazio,
   o nome da empresa inicial. Configure o primeiro ADMIN se a empresa inicial
   ativa ainda não tiver um. A senha da nova conta segue a política do
   [Bloco 05.7](API_CONTRACT.md#fase-05--bloco-057--senhas-novas).
2. Restrinja o arquivo local: `chmod 600 .env`.
3. Inicie somente o banco dedicado: `docker compose -p bwserp up -d postgres`.
   Aguarde `docker compose -p bwserp ps` indicar health `healthy`.
4. Exporte o arquivo para o processo da aplicação e execute-a:

   ```sh
   set -a
   . ./.env
   set +a
   ./mvnw spring-boot:run
   ```

   Flyway aplica as migrations pendentes antes dos runners; o Hibernate verifica o schema com
   `ddl-auto=validate`; só então o runner do bootstrap atua. Para encerrar sem
   remover dados, use `docker compose -p bwserp stop postgres`. `docker compose
   -p bwserp down` remove o container e mantém o volume nomeado. Não use `down
   -v`; não apague volumes como rotina de limpeza.

`BWSERP_DB_URL`, credenciais do banco, segredo JWT e CORS são fornecidos ao
processo, não carregados automaticamente do `.env`. Health não revela detalhes.
O `.env` é ignorado pelo Git; `.env.example` contém somente nomes/valores de
exemplo sem credenciais reais. Relatório do Bloco 2.2 registra recursos,
comandos, testes e a homologação efetivamente executada.

Baseline atual: Boot 4.2.0, Java 21, Springdoc 3.2.1 e MapStruct 1.6.3.
Dependências de Framework/Security/Data/Hibernate/Jackson/Flyway/driver e testes
são gerenciadas pelo BOM Boot. Suporte OSS da linha 4.2 até 31/12/2027, conforme
[API oficial consultada em 07/12/2026](https://api.spring.io/projects/spring-boot/generations).
A decisão anterior de manter 3.5 está superada pela migração autorizada do
[Bloco 4](RELATORIO_CORRECOES_BLOCO_04.md). A [matriz do Springdoc](https://springdoc.org/)
confirma 3.2.1 com Boot 4.2. Não há dependências de desenvolvimento ou ponte Jackson 2.

## Contratos HTTP

Base `/api/v1`, JSON camelCase, dinheiro BRL com duas casas, UUIDs,
instantes ISO-8601 UTC, datas de validade na zona America/Sao_Paulo.
Listagens retornam `content,totalElements,totalPages,number,size`;
`page=0&size=20`, máximo 100. Ordenação estável por criação/ID.
Erros são `application/problem+json`, com `status,title,detail,code` e
`fieldErrors` na validação; nenhuma resposta inclui stack trace ou credenciais.
Campos desconhecidos, inclusive total e operador enviados no payload, são
rejeitados.

Quantidades, deltas de estoque e pesoGramas não aceitam números JSON de ponto
flutuante, inclusive 1.0: retornam 400 sem truncamento. Valores monetários
continuam BigDecimal. Quantidade de item/entrada e deltaQuantidade são
obrigatórios; pesoGramas permanece opcional. Respostas 401 incluem o desafio
WWW-Authenticate: Bearer; 405 inclui Allow. Negociação inválida retorna 415
ou 406, preserva cabeçalhos aplicáveis e só inclui ProblemDetail quando Accept
admite application/problem+json; caso contrário, esses dois erros não têm corpo.

| Rotas | Contrato |
|---|---|
| POST /auth/login; GET /auth/me | login com antiforgery → accessToken,expiresIn,usuario; me com Bearer/sid |
| GET /auth/csrf; POST /auth/refresh, /auth/logout, /auth/logout-all | bootstrap antiforgery e sessão por cookie; ver contrato 04.1A |
| GET/POST /usuarios; PATCH /usuarios/{id} | somente admin; impedir remoção do último admin ativo |
| GET/POST /produtos; GET/PATCH /produtos/{id} | consulta autenticada, escrita admin |
| GET/POST /clientes; GET/PATCH /clientes/{id} | ambos os perfis; sem exclusão |
| GET /estoque/lotes | produto,validadeInicio,validadeFim,saldoMin,page,size |
| POST /estoque/entradas; POST /estoque/ajustes | ADMIN; retornam movimento e snapshot do lote |
| GET /estoque/movimentacoes | lote,inicio,fim (instantes inclusivos),page,size |
| GET /estoque/saldos | produto,page,size; físico inclui vencidos/inativos; vendável os exclui |
| POST /vendas; GET /vendas; GET /vendas/{id} | vendedor restrito às próprias vendas; admin global |
| POST /vendas/{id}/cancelamento | admin, motivo obrigatório e sem pagamentos válidos |
| POST /vendas/{id}/pagamentos | dono/admin; recebimento manual, sem operação bancária |
| POST /vendas/{id}/pagamentos/{pagamentoId}/estorno | admin; motivo obrigatório, sem reembolso real |
| GET /dashboard | inicio,fim como LocalDate; padrão mês atual até hoje local |

Produtos/clientes aceitam filtros `nome,ativo,page,size`. Vendas aceitam
`inicio,fim,canal,status,cliente,page,size`; datas locais inclusivas.
PATCH ignora campos omitidos ou nulos; campos textuais opcionais podem ser
esvaziados com string vazia. Perecibilidade é imutável após criação para
preservar lotes existentes; mudança de classificação exige outro produto.

PATCH de cliente exige `version` inteiro não negativo mesmo quando os outros
campos forem omitidos/nulos. Consultas, criação e edição retornam a versão
gerenciada pelo servidor. Use a versão consultada no PATCH, por exemplo
`{"ativo":false,"version":7}`. Versão ausente/inválida retorna 400; desatualizada
retorna 409/VERSAO_DESATUALIZADA; conflito JPA retorna 409/CONFLITO seguro.
Após conflito, consulte novamente antes de reenviar; não incremente a versão
no consumidor. A resposta é montada após flush, com a versão efetiva do JPA.

As escritas comerciais exigem `Idempotency-Key` de 1 a 100 caracteres em
`[A-Za-z0-9._:-]`. Consulte as intenções do operador em `GET /operacoes`.
Cada item de venda exige `precoEsperado`. O servidor confere o catálogo sob
lock antes de uma nova venda e responde `409 PRECO_DIVERGENTE` se o preço
mudou. Os contratos de recuperação, estoque e histórico de operadores estão
em [API_CONTRACT.md](API_CONTRACT.md).

Venda sem cliente exige pagamento integral na criação. Recebimentos parciais
exigem cliente na venda e não excedem o saldo. Estorno administrativo preserva
o histórico e pode preceder cancelamento inclusive de venda anônima; essa
correção pode deixá-la pendente até o cancelamento. Venda cancelada tem saldo
a receber zero, conserva status financeiro derivado dos recebimentos e não
aceita novos recebimentos. Repetições de estorno/cancelamento preservam o
primeiro motivo/autor/instante. Não existe devolução parcial.

Após estorno, novo recebimento de venda anônima deve quitar integralmente o
saldo; um novo parcial gera 409/CLIENTE_OBRIGATORIO sem lançamento. Repetição
idempotente devolve o pagamento original, mesmo estornado, sem reaplicar valor.

Dashboard: faturamento/custo por data de venda, recebimentos por sua própria
data e saldo a receber atual de todas as vendas confirmadas, sem restringir
esse saldo ao período. Lucro bruto = faturamento − custo histórico.
Cancelamentos/estornos são excluídos dos indicadores. Vendedor vê apenas suas
vendas/recebimentos; estoque é compartilhado. Alertas são páginas de 20 com
totais; vencimento próximo inclui hoje até hoje+7 dias. Nenhum imposto ou
despesa é subtraído e nenhum indicador é chamado de lucro líquido.

## Segurança e operações futuras

JWT HS256 expira em 900 segundos, sem tolerância adicional de expiração, com
emissor/audiência validados. Perfil e atividade são consultados no servidor a
cada autenticação. O BCrypt usa custo 12. A política de senhas novas está no
[contrato da API](API_CONTRACT.md#fase-05--bloco-057--senhas-novas).
Login tem limite local de 10 tentativas/IP/minuto e capacidade de 10.000 IPs
por janela. Não confiar em X-Forwarded-For enviado pelo cliente; eventual proxy
e proteção distribuída precisam de configuração/homologação futura.

O decoder exige expiração válida e futura: exp ausente, malformado ou igual ao
instante atual também é rejeitado. Consulte [RELATORIO_CORRECOES_BLOCO_01.md](RELATORIO_CORRECOES_BLOCO_01.md)
para as evidências e os testes das correções, mantendo a auditoria original
como registro histórico.

Health é público; login/bootstrap dispensam Bearer, e refresh/logout usam cookies
protegidos por antiforgery/origem. Demais APIs exigem Bearer com sessão válida.
Actuator expõe somente health, sem
detalhes. `/v3/api-docs` e Swagger UI exigem ADMIN autenticado. Os testes usam
um segredo exclusivamente sintético. Não registrar corpos de login, tokens,
hashes de senha ou dados pessoais.

Backup/restore foi ensaiado em bancos independentes descartáveis no Bloco
2.4. O procedimento reproduzível está ao final deste README. Histórico dos
blocos anteriores permanece nos relatórios; o estado vigente é a consolidação
final de RELATORIO_FASE_02_BLOCO_04.md. Frontend e E2E continuam em fases futuras.

Bloco 2: listagem de vendas usa uma consulta agregada de recebimentos válidos
para os IDs da página; não carrega o histórico por venda. Páginas vazias não
consultam pagamentos. O PostgreSQL real ainda deverá validar contagem de SQL,
planos/índices e a proteção concorrente da nova coluna cliente.version. Detalhes
em [RELATORIO_CORRECOES_BLOCO_02.md](RELATORIO_CORRECOES_BLOCO_02.md).

## Diagnóstico e manutenção — Bloco 3

Em uma falha inesperada 500, use o `eventId` do ProblemDetail para localizar
o evento no log padrão do Spring Boot. O registro ERROR contém esse UUID,
tipo da exceção e método do controller, quando disponível. Não contém a
mensagem original, causas, stack trace, URL, payload, tokens ou dados pessoais.
Não habilitar logs de corpos/credenciais como tentativa de obter mais detalhe.
Não há MDC nem dependência de plataforma de observabilidade. Erros esperados
continuam sem registros de falha interna.

Entidades são encapsuladas e acessadas por getters/operações de domínio;
JPA mantém acesso por campo e schema inalterado. Evidências, gates e limites
de homologação estão em [RELATORIO_CORRECOES_BLOCO_03.md](RELATORIO_CORRECOES_BLOCO_03.md).

## Compatibilidade — Bloco 4

Jackson 3 usa JsonMapper, preservando DTOs, precisão monetária, datas ISO e
ProblemDetail/eventId. Os inteiros nulos/omissos continuam sujeitos à validação
anterior; frações são rejeitadas sem truncar. Corpo com conteúdo extra depois
do objeto JSON é inválido e retorna 400 antes do serviço.

Configuração de sigilo dos erros em `spring.web.error.include-message=never` e
`spring.web.error.include-stacktrace=never`; `management.endpoint.health.probes.enabled=false`
preserva a exposição anterior. O logging seguro e a ausência de sessão de
autenticação permanecem cobertos. Testes de migração leem application.yml sem
conectar ao banco. Consulte o relatório do Bloco 4 para builds, inventário de
dependências, consulta OSV e limites de homologação.

Gate final do Bloco 4: `./mvnw -o -B -ntp clean verify`, 188 testes aprovados,
zero falhas, erros ou ignorados. AUD-011 resolvido quanto à linha Boot suportada;
homologação com PostgreSQL continua pendente da Fase 2.

## Correções finais da Fase 1 — reauditoria

Subject JWT deve ser UUID textual válido; ausência/vazio/má formação e usuário
inexistente/inativo retornam 401/ProblemDetail/Bearer. Perfil continua vindo do
servidor. Corpos JSON rejeitam ordinais de enums, booleanos numéricos/textuais,
strings em números e números/booleanos em textos; campos opcionais/nulls e
PATCH mantêm sua semântica. Dinheiro continua número decimal BigDecimal.

Logging JDBC usa as propriedades específicas de erros/warnings do Hibernate.
Categoria de warnings e driver PostgreSQL são silenciados especificamente
para evitar mensagens brutas/Throwable/URL; Hibernate/aplicação e diagnóstico
com eventId continuam ativos. Isso não certifica sigilo integral de todos os
logs: homologar a cadeia de falhas real no PostgreSQL na Fase 2/F2-28.

Evidências e gates em [RELATORIO_CORRECOES_REAUDITORIA.md](RELATORIO_CORRECOES_REAUDITORIA.md).
A reauditoria original permanece histórica, sem alterações. Não há autorização
de banco, migrations, infraestrutura ou fases posteriores.

Gate final destas correções: `./mvnw -o -B -ntp clean verify`, **363 testes
aprovados**, zero falhas, erros ou ignorados; OpenAPI idêntico. Fase 1 foi
encerrada no escopo isolado; a Fase 2 foi autorizada posteriormente, e seu
Bloco 2.1 está descrito a seguir.

## Homologação final PostgreSQL — Fase 2, Bloco 2.4

[Relatório final](RELATORIO_FASE_02_BLOCO_04.md), seção Consolidação final de
09/12/2026: vendas 0/1/20/100, N+1 3/22/102 → 2/2/2, saldos/alertas/FEFO,
414 planos até 50 mil vendas e avaliação dos 31 índices mantidos. HTTP/JWT,
constraints/optimistic/flush/commit, batch/pool/bootstrap e logging passaram
nas configurações delimitadas. A captura não certifica sigilo universal.

437 testes distintos aprovados (368 isolados + 69 PostgreSQL), sem falhas,
erros ou ignorados; 426 originais preservados. V1/OpenAPI inalterados, 19
caminhos/25 operações. Fase 2 técnica encerrada no escopo; Fase 3 não iniciada.

## Fase 2 — Bloco 2.1

Foi criada a migration inicial versionada para PostgreSQL 17, com oito tabelas,
FKs restritivas, constraints e índices alinhados ao modelo e às consultas
atuais. Ajustes JPA limitam-se à nulabilidade de versões/idempotência e aos
índices/chaves candidatas compostos usados pelo schema. Nenhuma migration foi
aplicada e nenhum PostgreSQL foi iniciado. O build limpo desta etapa e seus
limites estão em [RELATORIO_FASE_02_BLOCO_01.md](RELATORIO_FASE_02_BLOCO_01.md).
O OpenAPI permanece inalterado. Flyway, `ddl-auto=validate`, constraints,
índices, SQL e rollback precisam de homologação real antes de integração.

## Homologação PostgreSQL — Bloco 2.3C

O relatório `RELATORIO_FASE_02_BLOCO_03C.md` registra os novos testes reais de
rollback, consultas, reconciliação financeira/temporal e complementações de
concorrência. A execução usa apenas bancos PostgreSQL descartáveis via
Testcontainers; não altera o ambiente de desenvolvimento. A homologação
de F2-20/21/22/25/26 está limitada aos cenários comprovados no relatório;
O estado posterior de F2-28 e demais critérios consta na consolidação final
do Bloco 2.4; o relatório de 2.3C permanece histórico.

## Procedimento operacional de backup e recuperação

Ensaio reproduzível: `./mvnw -o -B -ntp -Dtest=PostgresBackupRecoveryIT test`.
O teste cria origem/destino com nomes próprios e os remove em finally; não usa
`.env` ou volume de desenvolvimento. Exige Docker e PostgreSQL Testcontainers.

Para execução operacional futura, use clientes PostgreSQL 17 compatíveis e
serviços libpq (`bwserp_backup`, `bwserp_restore_admin`, `bwserp_restore`)
preparados em arquivo de serviço protegido: origem, conta capaz de criar banco
e destino de recuperação **independente e vazio**, respectivamente. Configure
PGSERVICEFILE/PGPASSFILE por gerenciador de segredos, modo 0600; não coloque
senhas em argumentos, URLs, logs ou repositório. Revisar roles/ACL/tablespaces
separadamente: `--no-owner --no-acl` não reproduz permissões de infraestrutura.
Os comandos abaixo são procedimento; não foram executados contra infraestrutura
existente neste bloco.

1. Suspenda escritas para o ponto de comparação operacional, registre instante,
   versão Flyway, contagens e reconciliações de saldo/ledger e financeiro.
   pg_dump mantém snapshot consistente; o bloqueio operacional facilita comparar
   a mesma referência comercial. Verifique espaço e proteja o diretório do dump.
2. Faça backup e verifique o arquivo:

   ```sh
   umask 077
   BACKUP_FILE="bwserp-$(date -u +%Y%m%dT%H%M%SZ).dump"
   pg_dump --dbname='service=bwserp_backup' --format=custom \
     --no-owner --no-acl --file="$BACKUP_FILE"
   sha256sum "$BACKUP_FILE" > "$BACKUP_FILE.sha256"
   sha256sum --check "$BACKUP_FILE.sha256"
   pg_restore --list "$BACKUP_FILE"
   ```

3. Defina `BWSERP_RECOVERY_DB` para um nome novo aprovado, confira que os perfis
   apontam ao destino independente (nunca ao banco/volume de desenvolvimento) e
   crie o banco. Não reutilize destino populado nem use `--clean`:

   ```sh
   : "${BWSERP_RECOVERY_DB:?Informe o nome do banco novo de recuperação}"
   createdb --maintenance-db='service=bwserp_restore_admin' "$BWSERP_RECOVERY_DB"
   # bwserp_restore deve apontar exatamente para o banco novo acima.
   psql --dbname='service=bwserp_restore' --no-psqlrc --tuples-only --no-align \
     --command="select count(*) from pg_tables where schemaname='public'"
   # Prossiga somente se a contagem for zero.
   pg_restore --dbname='service=bwserp_restore' --exit-on-error \
     --single-transaction --no-owner --no-acl "$BACKUP_FILE"
   ```

4. Inicialize a aplicação com datasource do destino, Flyway ativo,
   clean-disabled=true, ddl-auto=validate, OSIV false e segredos externos.
   Confirme que migrations já aplicadas não reaplicam e o ADMIN existente não
   muda mesmo sem credenciais de bootstrap. Confira contagens, UUID/versões,
   PK/FK/CHECK/UNIQUE/índices, snapshots, cancelamentos/estornos, ledger,
   financeiro e dashboard; autentique usuário restaurado. Execute uma nova
   operação comercial sintética e reconcilie novamente. Registre duração/tamanho
   e resultado, sem payloads/credenciais nos logs.
5. Libere serviço somente após validação/aceite operacional. Ensaio descartável:
   encerre aplicação, remova apenas o destino/origem próprios de teste e os
   arquivos sintéticos. Produção: mantenha backups conforme política de retenção,
   acesso e armazenamento protegido fora do host; descarte seguro só conforme
   essa política. Não apague volumes como rotina de restauração.

O dump contém dados e hashes de usuários: arquivo/listagem não são anexos
públicos. O teste removeu os backups sintéticos. Seus tempos em tmpfs não
representam RTO/RPO, recuperação física ou PITR; metas e frequência/retenção
precisam de decisão operacional. Nenhuma automação remota foi configurada.

## Política de logs a homologar no ambiente operacional

A aplicação mantém logging geral e o diagnóstico eventId. Configuração vigente
específica: hibernate.jdbc.log.errors=false, warnings=false; Hibernate JDBC
warn e org.postgresql OFF. Não habilite SQL/binds/payloads com dados sensíveis.
O servidor PostgreSQL tem canal independente; o ensaio descartável usou:

```text
log_error_verbosity = terse
log_min_error_statement = panic
log_parameter_max_length_on_error = 0
log_line_prefix = '%m [%p] %e '
```

Isso preserva eventos ERROR, SQLState e mensagem principal sem DETAIL/statement
ou parâmetros. Mensagens principais de funções customizadas também precisam ser
seguras. Homologue junto a coletores/proxy/pgAudit e requisitos de observabilidade,
retenção/acesso; não desative logs globalmente. Esses parâmetros não foram
aplicados a nenhum servidor de desenvolvimento/produção existente. Controle com
canário técnico comprovou que defaults de servidor podem expor statement;
proteções Hibernate/driver não governam esse canal.

## Sessões — Fase 04, Bloco 04.1A

Login e renovação exigem bootstrap `GET /api/v1/auth/csrf`, cookies, origem
permitida e `X-CSRF-TOKEN`; seguir [API_CONTRACT.md](API_CONTRACT.md). JWTs sem
sid deixam de ser aceitos. O frontend existente precisa integrar o novo fluxo.
`BWSERP_CORS_ORIGINS` deve conter a origem pública exata também na topologia de
mesma origem. Cookies são Secure por padrão; para desenvolvimento HTTP local,
`BWSERP_AUTH_COOKIE_SECURE=false` só é permitido com allowlist de loopback.
Sem alteração automática de proxy, Compose ou infraestrutura. Flyway aplica V2;
V1 continua intacta. Resultado e limitação do gate PostgreSQL em
[RELATORIO_FASE_04_BLOCO_01A.md](RELATORIO_FASE_04_BLOCO_01A.md).

## Multiempresa — Fase 04, Bloco 04.2A

O backend usa um schema compartilhado. O usuário pertence a uma única empresa
e autentica com email globalmente único. A sessão determina a empresa usada
em todas as operações comerciais. Consulte [API_CONTRACT.md](API_CONTRACT.md).

Para atualizar uma base V1/V2, faça backup verificável e pare todos os
escritores da versão anterior antes do startup da nova versão. A V3 executa
em uma transação e vincula os registros anteriores à empresa `Empresa inicial`,
incluindo sessões e refresh. Em um banco vazio, informe `BWSERP_EMPRESA_NOME`
e as variáveis do ADMIN inicial. Em uma base migrada com ADMIN ativo, o
bootstrap preserva os dados e dispensa essas configurações. Em caso de falha
da V3, investigue a transação antes de reexecutar. Para retornar ao binário
anterior após a V3, use a cópia validada em um banco isolado e reconcilie
qualquer escrita posterior. Saiba mais no
[relatório do bloco](RELATORIO_FASE_04_BLOCO_02A.md).


## Assinaturas e plataforma — Fase 05, Bloco 05.1

Em um ambiente com administração de plataforma, configure as duas identidades
aprovadas e injete as senhas exclusivamente pelo ambiente. As seis variáveis
estão listadas em `.env.example`. Com todas ausentes, o bootstrap de
plataforma fica desabilitado. Ao configurá-lo pela primeira vez, forneça as
duas identidades e senhas válidas. Reexecuções com as mesmas identidades
preservam as senhas existentes. Colisões impedem o provisionamento; contas
preexistentes não são promovidas. Em banco vazio, o provisionamento cria o
tenant reservado da Bossa Web Solutions. Numa base legada, a empresa inicial
mantém seu UUID, cadastro, usuários e dados comerciais.

O gate PostgreSQL 17 da etapa usa o mecanismo de homologação externa existente
com banco descartável e dados sintéticos.

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh assinaturas
```

Consulte o [contrato REST](API_CONTRACT.md#fase-05--bloco-051--assinaturas-e-plataforma)
e o [relatório de implementação](RELATORIO_FASE_05_BLOCO_01.md).

## Cobrança Stripe — Fase 05, Bloco 05.2

O Checkout, o Portal e o webhook ficam desabilitados por padrão. As variáveis
estão em `.env.example` e no [relatório do Bloco 05.2](RELATORIO_FASE_05_BLOCO_02.md).
O [contrato REST](API_CONTRACT.md#fase-05--bloco-052--stripe) descreve as rotas e
o indicador de receita recorrente mensal contratada.

O gate externo usa PostgreSQL 17 descartável e mocks de Stripe. Requer a
imagem local `postgres:17.12`, os artefatos Maven no cache e acesso a Docker
e Bubblewrap.

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh stripe
```
