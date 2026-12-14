# Fase 2 — Bloco 2.4: homologação final da persistência

**Parecer vigente:** consultar “Consolidação final — 09/12/2026” ao final deste
arquivo. As seções anteriores são registros incrementais preservados, inclusive
as limitações e tentativas que foram superadas na homologação complementar.

## Estado incremental

Escopo exclusivo: F2-23, F2-24, F2-27, F2-28 e F2-29. A referência foi
368 testes isolados + 58 testes PostgreSQL. Os gates iniciais passaram com
esses números, sem falhas, erros ou ignorados. PostgreSQL 17.12 via
Testcontainers 2.0.5. OpenAPI inicial: 19 caminhos, 25 operações, SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
Migration V1 não foi modificada. A suíte de integração acessou somente
containers/bancos descartáveis; não acessou o serviço ou volume persistente de
desenvolvimento.

## Metodologia e implementações

`PostgresQueryMeasurementIT` usa serviços, repositories e proxies Spring reais;
fixtures são criadas antes de limpar Hibernate Statistics. As medições incluem
statements/prepared queries da operação, não autenticação nem setup. A sessão
de teste é limpa entre medidas e a página vazia usa um operador sem registros.
`PostgresExplainIndexIT` popula dados sintéticos em duas etapas e roda
`ANALYZE` antes de `EXPLAIN (ANALYZE, BUFFERS)`. `PostgresSecurityBoundaryIT`
usa HTTP real, assinatura JWT e banco descartável. O teste de falha HTTP captura
Logback em memória e compara com o eventId; logs do servidor PostgreSQL são
verificados à parte. `PostgresBackupRecoveryIT` cria origem e destino em bancos
independentes do mesmo servidor PostgreSQL descartável e apaga ambos em
`finally`.

### F2-23 — statements da listagem de vendas

No serviço `VendaService.listar`, cada página não vazia mediu 3 statements:
consulta de conteúdo, contagem e única agregação agrupada de pagamentos para
os IDs da página. Tamanhos 1, 20 e 100 deram, respectivamente, 3/3, 3/3 e 3/3
prepared statements / execuções JPQL. Não houve consulta por venda para itens
ou pagamentos. A página sem registros executou 1 statement de conteúdo; Spring
Data inferiu total zero na primeira página e não executou contagem nem
agregação. O contrato limita page size; portanto 100 foi exercitado chamando o
service com o limite permitido, não simulando página pública maior.

Resultado: nenhuma tendência linear entre cardinalidade 1–100; regressão
automatizada em `PostgresQueryMeasurementIT`.

### F2-24 — EAGER e consultas N+1

Antes do ajuste, a listagem de 20 lotes com produtos distintos executou 22
statements (conteúdo + contagem + uma seleção de produto por lote), um N+1
comprovado. O histórico de movimentos tem `MovEstoque.lote` EAGER, e lote
carrega produto, formando risco equivalente. Foram adicionados `@EntityGraph`
somente às consultas paginadas de `LoteRepository.findAll(Specification,Pageable)`
(`produto`) e `MovEstoqueRepository.findAll(...)` (`lote`, `lote.produto`). Não
se alterou indiscriminadamente a estratégia JPA das associações. Depois, para
1, 20 e 100 registros distintos, ambas as listagens executaram 2 statements
(conteúdo com fetch e count), sem duplicação e mantendo a paginação no banco.
O teste `medeCarregamentoEagerEmListagensDeLotesEMovimentacoes` comprova o
resultado. Não foram medidos todos os caminhos internos de estoque/alertas; os
limites constam em riscos residuais.

Arquivos de produção alterados: `domain/repository/LoteRepository.java` e
`domain/repository/MovEstoqueRepository.java`. Não houve alteração de endpoint,
DTO, mapeamento cardinal, schema ou contrato.

### F2-27 — massa, planos e índices

Massa sintética reproduzível na classe `PostgresExplainIndexIT`, no container
PostgreSQL 17.12. Crescimento em dois estágios:

| Etapa | Usuário | Cliente | Produto | Lote | Venda | Item | Pagamento | Mov. estoque |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1.000 vendas | 10 | 5.000 | 100 | 1.000 | 1.000 | 1.000 | 500 | 2.000 |
| 10.000 vendas | 10 | 5.000 | 100 | 1.000 | 10.000 | 10.000 | 5.000 | 11.000 |

100 produtos recebem dez lotes cada; 5.000 clientes são distribuídos entre
vendas; há dez operadores sintéticos e um em cada dez vendas pertence ao
operador administrador consultado; metade das vendas recebe pagamento; cada
venda gera item e saída de estoque. Os períodos cobrem 2024–2026. A listagem
por operador/período filtra 370 vendas candidatas entre 10.000 e retorna 100;
usa `ix_venda_usuario_data` por bitmap e ordenação top-N por `created_at,id`
(0,316 ms, 129 buffers). Agregação dos pagamentos de 100 vendas retornou 100
grupos e escolheu scan sequencial dos 5.000 pagamentos (1,986 ms), decisão
razoável para a massa local. Dashboard administrativo de faturamento usou
`ix_venda_data` por bitmap (1,243 ms); custo por snapshots fez scan/hash join
de 10.000 itens (3,353 ms). Dashboard amplo de recebimentos fez seq scans de
vendas/pagamentos (2,937 ms). Estoque agregado varreu 1.000 lotes e 100 produtos
(0,572 ms). FEFO usou `ix_lote_produto_id` por bitmap (10 linhas, 0,032 ms).
Alerta de validade varreu 1.000 lotes (23 linhas, 0,167 ms). Histórico usou
`ix_mov_lote_data` por bitmap (101 candidatas; 0,192 ms). Pesquisa
`%benchmark 42%` retornou dados e fez seq scan de clientes (20 linhas,
1,485 ms) e produtos (1 linha, 0,044 ms). FK de itens por venda usou
`ix_item_venda` index-only (0,022 ms); `created_by` de pagamento, com baixa
seletividade dos 5.000 registros, fez seq scan (0,737 ms).

Os tempos são medições locais de uma execução, não metas ou garantias de
produção. O host informado pelo Docker tinha 15.675 MB de memória total; massa
e cache eram descartáveis. As estatísticas `pg_stat_user_indexes` foram
capturadas após a carga/planos, mas alguns counters mostraram zero apesar de
planos com índice; os próprios `EXPLAIN` são a evidência principal de uso.

Foram inventariados os 31 índices explícitos da V1 e as chaves PK/UNIQUE. Os
índices de auditoria são `ix_{usuario,cliente,produto,lote,venda,item,pagamento,mov}_created_by`
e os correspondentes `updated_by` (16); não são consultas de aplicação, mas
apoiam consultas de FK/ações referenciais. Índices operacionais avaliados:
`ix_lote_produto_id` (FEFO/bloqueio por produto, usado),
`ix_venda_usuario_data` (listagem por operador/período, usado), `ix_venda_data`
(dashboard por período, usado), `ix_venda_cliente` (filtro/join por cliente),
`ix_venda_cancelada_por` (FK de auditoria), `ix_item_venda` (itens por venda,
usado), `ix_item_lote` (FK/lote), `ix_pagamento_venda_status` (agregação por
venda/estado), `ix_pagamento_venda_data` (histórico por venda/data/ID),
`ix_pagamento_usuario`, `ix_pagamento_estornado_por`, `ix_mov_lote_data`
(histórico por lote, usado), `ix_mov_data` (histórico temporal global),
`ix_mov_item_lote` (reconciliação/FK composta) e `ix_mov_usuario` (filtro de
operador). Os 16 índices de auditoria são listados acima individualmente por
tabela/campo; os contadores de baixa seletividade não justificam removê-los.
PK e UNIQUE permanecem essenciais à integridade. Não foi justificada migration
de índice: a massa e uma execução local não suportam decisão estrutural de
produção. Filtros `LIKE '%...%'` não têm índice B-tree aplicável; busca
trigram/índice funcional depende de plano e massa de produção representativa.

Inventário individual dos 31 `ix_` explícitos (PK/UNIQUE são constraints
separadas). A coluna “plano” refere-se somente às consultas efetivamente
executadas acima; “reter” significa que não há base suficiente para mudança.

| Índice | Finalidade avaliada e decisão |
|---|---|
| `ix_usuario_created_by` | Auditoria/FK; sem consulta de aplicação medida; reter. |
| `ix_usuario_updated_by` | Auditoria/FK; sem consulta de aplicação medida; reter. |
| `ix_cliente_created_by` | Auditoria/FK; reter. |
| `ix_cliente_updated_by` | Auditoria/FK; reter. |
| `ix_produto_created_by` | Auditoria/FK; reter. |
| `ix_produto_updated_by` | Auditoria/FK; reter. |
| `ix_lote_produto_id` | Seleção FEFO e lote por produto; plano usou; reter. |
| `ix_lote_created_by` | Auditoria/FK; reter. |
| `ix_lote_updated_by` | Auditoria/FK; reter. |
| `ix_venda_usuario_data` | Filtro operador/período; plano usou com 370 candidatas; reter. |
| `ix_venda_cliente` | Filtro/join por cliente; consulta específica não isolada no EXPLAIN; reter. |
| `ix_venda_data` | Dashboard por período sem filtro de operador; plano usou; reter. |
| `ix_venda_cancelada_por` | FK de auditor que cancelou; reter. |
| `ix_venda_created_by` | Auditoria/FK; reter. |
| `ix_venda_updated_by` | Auditoria/FK; reter. |
| `ix_item_venda` | Busca de itens e FK por venda; plano index-only; reter. |
| `ix_item_lote` | FK e consulta por lote; não isolado no plano; reter. |
| `ix_item_created_by` | Auditoria/FK; reter. |
| `ix_item_updated_by` | Auditoria/FK; reter. |
| `ix_pagamento_venda_status` | Soma/seleção de pagamentos por venda e estado; plano de página escolheu seq scan na pequena massa; reter e medir em escala operacional. |
| `ix_pagamento_venda_data` | Histórico por venda, recebidoEm e ID; caminho de detalhe não submetido a cardinalidade alta neste benchmark; reter. |
| `ix_pagamento_usuario` | Filtro por operador; sem seletividade suficiente no fixture; reter. |
| `ix_pagamento_estornado_por` | FK/auditoria de estorno; reter. |
| `ix_pagamento_created_by` | Auditoria/FK; reter. |
| `ix_pagamento_updated_by` | Auditoria/FK; reter. |
| `ix_mov_lote_data` | Histórico de lote/data/ID; plano usou; reter. |
| `ix_mov_data` | Histórico global por data/ID; consulta correspondente não isolada por volume neste plano; reter. |
| `ix_mov_item_lote` | Referência composta movimento/item/lote e reconciliação; reter. |
| `ix_mov_usuario` | Filtro de operador; cardinalidade medida não justificou alteração; reter. |
| `ix_mov_created_by` | Auditoria/FK; reter. |
| `ix_mov_updated_by` | Auditoria/FK; reter. |

Não foram removidos índices pelo fato de um plano pequeno escolher seq scan:
isso é comportamento válido para tabelas pequenas, baixa seletividade ou leitura
de grande fração dos registros.

### F2-28 — HTTP integrado, erros e logs

`PostgresSecurityBoundaryIT` exerce com HTTP real tokens com assinatura
incorreta, `exp` ausente/expirado, `sub` ausente/vazio/malformado, emissor e
audience inválidos, usuário inexistente/inativo e perfil lido atualizado do
banco. Exercita 401 com `WWW-Authenticate`, 403, propriedade da venda,
documentação administrativa, endpoint de cadastro, health sem segredo,
CORS e ausência de estado de sessão/cookie. Os testes de boundary passaram no
PostgreSQL integrado.

`PostgresHttpPersistenceIT` instala trigger sintético que falha durante venda
após iniciar persistência e causa rollback real. A resposta 500 tem ProblemDetail
seguro/eventId; captura root Logback encontrou exatamente um evento ERROR
correlacionado, sem ThrowableProxy, token, senha, hash, segredo, marcador ou
SQLState. A próxima transação conclui operação, demonstrando recuperação. A
propriedade efetiva `hibernate.jdbc.log.errors=false` foi verificada; o log do
servidor PostgreSQL foi inspecionado separadamente. A URL do driver usa
`loggerLevel=OFF` e `org.postgresql` está especificamente em OFF; não se
desativou logging global do Hibernate/aplicação.

**F2-28 permanece PARCIAL.** A captura integrada cobre a falha inesperada
sintética e o root logger da aplicação; não foram instrumentados em separado
todos os eventos de Batch, Hikari/datasource, driver e warnings, nem correlacionada
captura para cada violação física UNIQUE/CHECK/FK e optimistic. Logs do servidor
PostgreSQL são canal separado. Não se declara sigilo universal. Essa limitação
deve ser resolvida com marcadores em homologação operacional própria antes de
qualquer alegação ampla de confidencialidade.

### F2-29 — backup e recuperação

`PostgresBackupRecoveryIT` criou base de origem por aplicação Spring real,
Flyway e Hibernate `validate`, com admin sintético, cliente, produto, lote,
vendas ativas/cancelada, itens, pagamentos recebidos/estornados e ledger. Alterou
preço corrente após a venda para verificar snapshots. `pg_dump` e `pg_restore`
17.12 usaram formato custom; arquivo foi listado por `pg_restore --list`, destino
foi uma base independente vazia e restore usou `--exit-on-error --no-owner
--no-acl`. Após restore, inicializou-se aplicação completa: Flyway reconheceu
V1 já aplicada sem reaplicar, Hibernate validou schema e bootstrap preservou
admin. Foram comparados counts, UUIDs, PK/FK/CHECK/UNIQUE/índices, versões,
snapshots, status financeiro, ledger/saldo, dashboard; login, `/auth/me`, health
e nova operação HTTP também passaram. Dump: 42.880 bytes; `pg_dump` 92 ms;
restore 80 ms no ambiente observado. Essas durações não são RTO/RPO.
Origem/destino, dump host e cópia temporária no container foram removidos em
`finally`.

Procedimento operacional reproduzível (com serviço/variáveis secretos fora do
repositório e backup em destino protegido):

```sh
export PGPASSFILE=/caminho/protegido/pgpass
BACKUP_FILE="bwserp-$(date -u +%Y%m%dT%H%M%SZ).dump"
RESTORE_DB=bwserp_restore_check
pg_dump --host="$BWSERP_DB_HOST" --port="$BWSERP_DB_PORT" \
  --username="$BWSERP_DB_USER" --dbname="$BWSERP_DB_NAME" \
  --format=custom --file="$BACKUP_FILE"
pg_restore --list "$BACKUP_FILE"
createdb --host="$BWSERP_RESTORE_HOST" --port="$BWSERP_RESTORE_PORT" \
  --username="$BWSERP_RESTORE_USER" "$RESTORE_DB"
pg_restore --host="$BWSERP_RESTORE_HOST" --port="$BWSERP_RESTORE_PORT" \
  --username="$BWSERP_RESTORE_USER" --dbname="$RESTORE_DB" \
  --exit-on-error --no-owner --no-acl "$BACKUP_FILE"
```

Host, porta, usuário e database são parâmetros do ambiente; o `PGPASSFILE` deve
ter permissões restritas e ser provisionado pelo gerenciador de segredos.
Não passar senhas ou URLs com credenciais em shell compartilhado/histórico.
Após restore, executar a aplicação com `ddl-auto=validate`, conferir Flyway e
contagens/reconciliações e somente então considerar a recuperação validada.
Este ensaio local não configura backup remoto nem política operacional de
retenção.

## Arquivos e contratos

- Criados: `PostgresQueryMeasurementIT.java`, `PostgresExplainIndexIT.java`,
  `PostgresSecurityBoundaryIT.java`, `PostgresBackupRecoveryIT.java` e este
  relatório.
- Modificados: `LoteRepository.java`, `MovEstoqueRepository.java` e
  `PostgresHttpPersistenceIT.java`.
- Removidos: nenhum. Sem dependências, migrations ou V1 alteradas.
- REST/OpenAPI: sem mudança intencional; nenhuma regressão observada.
  Hash final e número de paths/operations serão registrados após os gates finais.

## Gates finais e estado de recursos

`./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 368/368 testes isolados,
0 falhas, 0 erros, 0 ignorados.

`./mvnw -o -B -ntp -Dtest='Postgres*IT' test`: **BUILD SUCCESS**, 63/63
testes PostgreSQL (58 existentes + 5 novos), 0 falhas, 0 erros, 0 ignorados.
Total de testes distintos nos gates finais: **431**. Repetições focadas foram
adicionais, não somadas ao total. Não houve remoção, desativação ou skip de
testes.

Hash final do `target/openapi.json` igual ao inicial:
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`; 19
caminhos e 25 operações. Diferenças: nenhuma, intencional ou regressiva.

Inspeção Docker somente leitura depois do gate: nenhum container com label
Testcontainers permaneceu. `bwserp-postgres` continuou parado (`Exited (0)`,
há 29 horas no momento da inspeção); `bwserp-postgres-data` permaneceu presente
no mountpoint esperado. A suíte não conectou, iniciou ou montou esse recurso.
Ryuk limpou o container efêmero da execução. O teste F2-29 também removeu seus
databases e arquivos temporários em `finally`.

## Matriz consolidada F2-01–29

| F2 | Situação consolidada | Evidência / limite |
|---|---|---|
| 01 Inicialização | Concluído no escopo exercitado | Boot real e restore nesta etapa; não é aprovação de produção. |
| 02 Flyway/schema | Concluído no escopo | Flyway em base vazia/restore e `validate`; drift coberto em 2.3A. |
| 03 Constraints | Concluído nos casos exercitados | Constraints SQL diretas anteriores; logs integrados adicionais limitados em F2-28. |
| 04 Integridade referencial | Concluído nos casos exercitados | FKs e restore reconciliado; V1 preservada. |
| 05 Bootstrap | Concluído no escopo | Idempotência/restart e admin restaurado. |
| 06 Hidratação JPA | Concluído nos casos anteriores | Oito entidades cobertas em 2.3A. |
| 07 Persistable/callbacks | Concluído nos casos anteriores | 2.3A. |
| 08 Dirty checking | Concluído nos casos anteriores | 2.3A/2.3C. |
| 09 Cascatas | Concluído nos casos anteriores | 2.3A/2.3C. |
| 10 Versão otimista | Concluído nos cenários exercitados | 2.3B/2.3C. |
| 11 Locks | Concluído nos cenários exercitados | 2.3B/2.3C. |
| 12 Vendas concorrentes | Concluído nos cenários mínimos exercitados | 2.3B. |
| 13 Movimentações | Concluído nas interações prioritárias | 2.3B/2.3C; sem afirmação universal contra deadlock. |
| 14 FEFO | Concluído nas condições exercitadas | 2.3B. |
| 15 Pagamentos concorrentes | Concluído nos cenários exercitados | 2.3B. |
| 16 Estorno/cancelamento | Concluído nas interações exercitadas | 2.3B/2.3C. |
| 17 Último administrador | Concluído no cenário exercitado | 2.3B/2.3C. |
| 18 Idempotência venda | Concluído nos escopos/corridas testados | 2.3B/2.3C. |
| 19 Idempotência pagamento | Concluído nos escopos/corridas testados | 2.3B/2.3C. |
| 20 Atomicidade | Concluído nos pontos de falha testados | 2.3C. |
| 21 Flush/commit | Concluído nos cenários testados | 2.3C; capturas adicionais F2-28 parciais. |
| 22 Consultas/paginação | Concluído nos filtros exercitados | 2.3C; SQL quantitativo em F2-23/24 aqui. |
| 23 Contagem SQL vendas | Concluído no escopo medido | 3 statements por página 1/20/100; página vazia 1. |
| 24 EAGER/N+1 | Concluído nos caminhos medidos | N+1 de Lote/MovEstoque corrigido; outros caminhos não medidos. |
| 25 Agregações financeiras | Concluído no conjunto sintético | 2.3C e backup/restore. |
| 26 Precisão/temporal | Concluído nos limites exercitados | 2.3C. |
| 27 Planos/índices | Parcial | EXPLAIN em massa até 10k vendas; dados/ambiente ainda não representam a distribuição operacional. |
| 28 Segurança/logs integrados | Parcial | HTTP/auth/trigger e eventId; cadeia completa por logger e categorias de violações não toda instrumentada. |
| 29 Backup/restore | Concluído no ensaio sintético | PG 17.12 local; não define RTO/RPO, retenção ou automação de produção. |

## Riscos, limitações e parecer

F2-27 é evidência exploratória: 10.000 vendas é crescimento útil de ERP
pequeno, mas ainda não constitui modelagem de carga representativa de produção;
EXPLAIN depende de distribuição, cache, recursos e versão. Decisões de índices
devem ser repetidas com massa e consultas representativas do uso real. F2-28
segue parcial, especialmente quanto à observabilidade isolada de todos os
loggers e violações. F2-29 valida o procedimento técnico em bancos sintéticos,
mas produção ainda requer credenciais/armazenamento protegido, política de
retenção, cópia fora do host e exercícios periódicos.

O parecer de encerramento integral da Fase 2 depende de completar F2-28 e obter
planos/carga representativos suficientes para fechar F2-27. Este bloco não
aprova produção nem inicia a Fase 3. Condições para Fase 3: resolver as duas
pendências, revisar o relatório desta etapa e receber autorização explícita.

## Retomada autorizada em 09/12/2026 — homologação complementar em execução

O workspace já continha as implementações e conclusões anteriores deste relatório.
Foram preservadas; os resultados abaixo distinguem a execução atual do histórico.
Documentação obrigatória lida integralmente, incluindo a extensão de snapshots
do Bloco 2.3C. A autorização atual para 2.4 prevalece sobre as restrições
históricas de não iniciar esse bloco em AGENTS/relatórios anteriores.

Gates iniciais atuais: `clean verify` offline aprovou 368 testes (19,156 s);
`-Dtest='Postgres*IT' test` offline aprovou 63 testes (43,417 s), todos sem
falhas/erros/ignorados. Os 426 testes de referência estão preservados, acrescidos
dos cinco casos já presentes no workspace (431 ao iniciar esta retomada).
A primeira tentativa IT falhou por `SocketException: Operation not permitted`
no Docker do sandbox; repetição autorizada fora dele passou. Logs em
`/tmp/bwserp-f24-resume-initial-unit.log` e
`/tmp/bwserp-f24-resume-initial-pg-authorized.log`.
OpenAPI inicial atual mantém 19 caminhos/25 operações e SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
V1 SHA-256 inicial `0af1f2866d45130accc467c90ebf6602c1a758f6bf4ccec0ca9d6692726d4a2d`.
Snapshot de fontes/documentos e manifesto em
`/tmp/bwserp-f24-resume-before-1tapizfh`; `.env` não copiado nem lido.

Lacunas a completar: identificar statements por categoria e cache frio, medir
alertas/saldos e caminhos EAGER restantes, repetir planos em crescimento com
distribuição e inventário de índices/tamanhos, capturar efetivamente toda a
cadeia de logging nas violações físicas e flush/commit, e fortalecer a
comparação integral de dados/versões/constraints no restore. Não há novo defeito
de produção comprovado nesta retomada até este registro.

### Incremento de evidências — 09/12/2026

Gate focado SQL/planos aprovado (3 testes, 24,951 s). Com contextos independentes,
L2/query cache desativados e inspector sem binds, vendas 1/20/100 executaram
3/3/3 SQL; vazia executou 1, sem count/agregação. A contraprova JPQL sem graph
reproduziu 3/22/102 SQL nas seleções EAGER de Lote e MovEstoque, contra 2/2/2
nas consultas de serviço com graph. Saldos, estoque baixo e alertas mediram 2.
Planos de 46 consultas em três repetições e três volumes (1k/10k/50k vendas)
foram gravados com BUFFERS, SQL e tamanhos dos índices em
`target/validation/f24/explain.txt`. As queries financeiras de saldo preservam
as duas somas do repository; FEFO mede a seleção bloqueante por ID efetiva.

HTTP/security (1), concorrência/erro HTTP (2), logging (5) passaram no gate
combinado; backup falhou inicialmente apenas na comparação textual de CHECKs
reescritos pelo pg_dump (cast de array de varchar para text versus cast por
elemento). Normalização restrita a essa equivalência de tipos preserva os
predicados/valores; novo gate SQL/restore passou 4/4 (17,250 s). A comparação
de todas as linhas/colunas de nove tabelas, incluindo Flyway, passou. Backup
43.103 bytes, 88 ms; restore 75 ms nessa execução, sem garantia de RTO/RPO.

Logging captura mensagens, templates, argumentos, MDC, key/value e Throwable
recursivo, com falhas de asserção que omitem valores sensíveis. Foram exercitados
UNIQUE/CHECK/FK reais (23505/23514/23503), persistência/flush/commit (XX000),
BatchUpdateException de múltiplas escritas, optimistic HTTP e conexão terminada
no pool (57P01). Os 500 tiveram um evento do handler correlacionado; os 409 não.
Configuração de logging do PostgreSQL foi explicitada somente no container
descartável: verbosity terse, sem statement de erro nem parâmetros de erro,
com prefixo SQLState. O controle com canário técnico e overrides apenas na
sessão confirma que os defaults do servidor podem expor statement; a política
SLF4J da aplicação não governa esse canal. Nenhum dado pessoal foi usado no
canário. Nenhuma configuração do banco de desenvolvimento foi alterada.

Gates finais e consolidação documental ainda pendentes neste incremento.

### Ajuste de isolamento da contraprova durante o gate completo

O primeiro gate PostgreSQL final executou 69 testes com uma falha na contraprova
EAGER nova: esperava 102 statements e observou 99. A consulta JPQL de controle
selecionava globalmente linhas de outras classes, violando a premissa de 100
produtos distintos. Foi restrita aos IDs da fixture, inclusive no count; a
asserção 102 permanece intacta. A listagem de vendas também usa o cliente
específico da fixture para não misturar resultados alheios. Não houve falha da
consulta corrigida de produção. Gate isolado anterior passou 368/368 em
53,626 s; o gate PostgreSQL com falha não é considerado aprovado. Logs em
`/tmp/bwserp-f24-final-unit.log` e `/tmp/bwserp-f24-final-pg.log`. Os dois gates
serão repetidos após o ajuste.

## Consolidação final — 09/12/2026 (parecer vigente)

### 1. Resumo executivo

**Bloco 2.4 concluído no ambiente sintético delimitado. Fase 2 encerrada no
escopo de homologação técnica da matriz F2-01–29.** Gates finais: 368 isolados +
69 PostgreSQL = **437 testes**, 0 falhas, 0 erros, 0 ignorados. Os 426 da
referência e os cinco já presentes de 2.4 foram preservados; nesta retomada
foram acrescentados seis testes (cinco de logging e um de associações repetidas).
Os antigos estados parciais F2-27/28 registrados acima foram superados pelas
evidências complementares desta seção. Não é aprovação de produção.

### 2. Metodologia de homologação

PostgreSQL 17.12 real via Testcontainers 2.0.5, tmpfs, portas efêmeras e sem
volume nomeado. Java 21, Boot 4.2.0, Hibernate 7.4.15.Final e Flyway 12.11.0
preservados. Serviços, repositories, transações, filtros e HTTP são reais.
Statements de fixtures/JDBC e consulta inicial do operador ficam fora das
medições Hibernate. O teste de serviço não inclui o SELECT de usuário ativo
do filtro JWT; a autenticação é homologada separadamente por HTTP.

L1 é independente a cada chamada transacional; L2 e query cache desativados,
cache evicto e Statistics/inspector limpos a cada medida. O inspector registra
somente SQL com placeholders, sem binds. DTOs são acessados após o fechamento
do contexto de persistência; OSIV false. Não há H2 ou mocks de persistência.
Arquivos brutos reproduzíveis: `target/validation/f24/sql.txt`, `explain.txt`,
`logging-*.txt`, XML Surefire e logs Maven citados abaixo. Dados/artefatos são
sintéticos. Os planos SQL usam constantes sintéticas equivalentes aos binds
dos repositories; não se confunde isso com SQL coletado do tráfego HTTP.

### 3. Contagem SQL por operação e cardinalidade

| Operação | Registros/tamanho | Conteúdo | Count | Agregação financeira | SQL total |
|---|---|---:|---:|---:|---:|
| Vendas vazias | 0/20 | 1 | 0 (inferido) | 0 | 1 |
| Vendas | 1/1 | 1 | 1 | 1 | 3 |
| Vendas | 20/20 | 1 | 1 | 1 | 3 |
| Vendas | 100/100 | 1 | 1 | 1 | 3 |
| Lotes com graph | 1/1, 20/20, 100/100 | 1 | 1 | 0 | 2 |
| Movimentações com graph | 1/1, 20/20, 100/100 | 1 | 1 | 0 | 2 |
| Saldos, baixos, vencidos, a vencer | página de 20 | 1 | 1 | 0 | 2 |
| Lotes/produto compartilhado | 20/20 | 1 | 1 | 0 | 2 |
| Lotes/página incompleta | 40/100 | 1 | 0 (inferido) | 0 | 1 |
| Movimentos/lotes compartilhados | 1/1, 20/20, 100/100 | 1 | 1 | 0 | 2 |
| Detalhe de venda | 1 venda, 1 item, 3 pagamentos | venda + itens + histórico | — | — | 3 |
| Planejamento FEFO | 40 lotes de um produto, alocação em 17 | produto sob lock + lotes/produto sob lock | — | — | 2 |

Fixture de vendas: 101 vendas, itens e recebimentos múltiplos, incluindo
estornados. A agregação usa apenas RECEBIDO e o teste verifica os totais.
Inspector exige exatamente uma query GROUP BY de pagamentos, uma de conteúdo
paginado e count separado; não há leitura de item_venda na lista. A página
vazia não consulta pagamentos. Tamanho 100 é o máximo público: nenhum limite
foi contornado. Spring Data infere count em páginas incompletas, como descrito.

### 4. Análise de N+1

A contraprova JPQL sem graph foi restrita aos IDs da fixture para isolar
cardinalidades: Lote.produto e MovEstoque.lote→produto geram 3/22/102 SQL
(conteúdo + count + 1/20/100 carregamentos de relação). Os métodos com graph
produzem 2/2/2. Trata-se da correção mínima já existente no workspace:
`LoteRepository.findAll` carrega produto; `MovEstoqueRepository.findAll` carrega
lote/produto. Os EAGER declarativos continuam iguais, sem troca global por LAZY.

Verificadas relações repetidas (40 lotes de um produto; 120 movimentos), IDs
sem duplicação entre páginas e paginação no SQL. O teste habilita
`fail_on_pagination_over_collection_fetch=true`; os graphs são de relações
to-one e preservam paginação no banco. Saldos/baixos usam projeções; alertas
reutilizam a consulta com graph. ItemVenda.venda é LAZY e os vínculos de
pagamento/operador são UUID escalares; o detalhe lê histórico explicitamente.
FEFO usa os JOIN FETCH bloqueantes existentes e ordena validade no Java depois
dos locks por ID; não houve mudança na ordem ou duração dos locks.

### 5. Massa sintética e condições de execução

| Escala | Usuários | Clientes | Produtos | Lotes | Vendas | Itens | Pagamentos | Movimentos |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Inicial | 10 | 5.000 | 100 | 1.000 | 1.000 | 1.000 | 500 | 1.950 |
| Crescimento | 10 | 5.000 | 100 | 1.000 | 10.000 | 10.000 | 5.000 | 11.400 |
| Histórico ampliado | 10 | 5.000 | 100 | 1.000 | 50.000 | 50.000 | 25.000 | 53.400 |

`generate_series`, UUIDs determinísticos derivados do ordinal e fórmulas
modulares no código reproduzem a massa; o UUID do ADMIN e timestamps de
auditoria novos variam por execução. Há 10 lotes/produto; 10% sem entrada e
saldo zero; os outros recebem ledger ENTRADA 1.000, SAIDA por venda e
DEVOLUCAO por cancelamento. Saldo é reconciliado ao ledger após cada etapa.
Produtos: 10% inativos, 60% perecíveis. Clientes: 10% inativos. Validades
variam por produto entre vencidas, próximas e futuras em referência fixa
09/12/2026; 4% dos lotes têm validade nula (somente não perecíveis).

Dez operadores; ADMIN tem 10% das vendas, demais divididas deterministicamente
entre nove vendedores. Datas de venda/criação abrangem 1.000 dias desde
01/01/2024; cliente e produto são distribuídos pelos ordinais. 50% das vendas
têm recebimento parcial de 25/100; 5% são canceladas e 20% dos pagamentos são
estornados (incluindo os das canceladas). Custo snapshot 40, preço 100.
Essa concentração temporal/de autoria é conhecida, não uma previsão comercial.

Seletividade operador+ano: 37/1.000, 370/10.000 e 1.850/50.000 (3,7%); período
global de 2025 cobre 36,5%. FEFO por produto seleciona 10/1.000 lotes (1%).
Pesquisa de cliente contém substring e limita retorno a 20; produto retorna
1/100 nesse termo. FKs foram avaliadas individualmente, incluindo as compostas.

Host: 8 CPUs lógicas e 16.052.020 KiB RAM (~15,3 GiB); heap máximo observado
~3,83 GiB. PostgreSQL: shared_buffers 128MB, work_mem 4MB,
effective_cache_size 4GB, random_page_cost 4, max_connections 100, JIT on,
track_io_timing off. Sessão de medição UTC explícita. Sem carga concorrente;
ANALYZE após cada preparação; três passagens por consulta em cada escala.
Cache de disco/buffers não é reiniciado: primeira passagem segue a carga,
seguintes são quentes. tmpfs exclui avaliação de latência de disco durável.

### 6. Planos relevantes e resultados

46 consultas × 3 repetições × 3 escalas = **414 EXPLAIN (ANALYZE, BUFFERS)**.
Incluem conteúdo/count de vendas, pagamentos com lista de IDs da página,
dashboard (inclusive duas somas separadas do saldo), saldos, baixos, seleção
bloqueante FEFO, alertas, histórico global/por lote, pesquisa e 28 FKs. Planos
completos, SQL, estimativas/linhas reais, loops, sort, buffers e tempos estão
em `target/validation/f24/explain.txt`. Resumo final (tempo de execução, sem
somar planning):

| Consulta em 50 mil vendas | Mín.–máx. (ms; 3 vezes) | Índices observados |
|---|---:|---|
| vendas-global | 5.751–6.694 | Scan/ordenação/join conforme plano |
| vendas-operador-periodo | 0.682–0.922 | ix_venda_usuario_data |
| vendas-count | 0.512–0.689 | ix_venda_usuario_data |
| pagamentos-agregacao | 0.187–0.317 | ix_pagamento_venda_status |
| dashboard-faturamento | 3.884–4.241 | ix_venda_data |
| dashboard-custo | 14.212–15.364 | ix_venda_data |
| dashboard-recebimentos | 12.772–13.867 | Scan/ordenação/join conforme plano |
| dashboard-saldo-vendas | 8.742–9.392 | Scan/ordenação/join conforme plano |
| dashboard-saldo-pagamentos | 17.322–27.064 | Scan/ordenação/join conforme plano |
| estoque-disponivel | 0.289–0.591 | ix_lote_produto_id, pk_produto |
| estoque-baixo | 0.687–1.198 | ix_lote_produto_id, pk_produto |
| fefo-lock-produto | 0.053–0.095 | ix_lote_produto_id |
| alerta-validade | 0.227–0.333 | Scan/ordenação/join conforme plano |
| historico-lote | 0.210–0.237 | ix_mov_lote_data, pk_produto |
| historico-global | 0.337–0.379 | ix_mov_data |
| pesquisa-clientes | 1.511–1.700 | Scan/ordenação/join conforme plano |
| pesquisa-produtos | 0.041–0.046 | Scan/ordenação/join conforme plano |
| pagamento-historico | 0.008–0.011 | ix_pagamento_venda_data |

Sequential scans dos agregados amplos e tabelas pequenas são compatíveis com
a fração lida. A listagem global ordena por created_at/id e usa top-N após scan;
isso é um candidato de acompanhamento, sem requisito de latência violado
neste ensaio. Não se criou índice só para remover um scan. Nenhum
`enable_seqscan`/hint de índice foi usado. Intervalos acima são locais, sem
percentis de produção, teste de saturação, SLA ou garantia de throughput.

### 7. Avaliação individual dos índices

31 explícitos, incluindo 16 de auditoria; tamanhos finais somam
22,888,448 bytes (~21.83 MiB). Também inventariados PK/UNIQUE,
essenciais à integridade; sua inclusão seria indevida na contagem dos 31.
Cada FK teve plano de existência com todas as colunas, inclusive compostas.

| Índice | KiB a 50 mil vendas | Avaliação individual / decisão: manter |
|---|---:|---|
| `ix_cliente_created_by` | 160 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_cliente_updated_by` | 160 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_item_created_by` | 336 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_item_lote` | 528 | Prefixo lote necessário à referência de item/lote/produto; não coberto pelo unique id/lote. |
| `ix_item_updated_by` | 336 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_item_venda` | 2080 | FK e leitura de itens por venda; não coberto pelo unique id/lote. |
| `ix_lote_created_by` | 64 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_lote_produto_id` | 136 | Produto/id: seleção bloqueante, saldos e FEFO; observado nos planos. Não é cópia do unique produto/código, pois atende ordenação por ID. |
| `ix_lote_updated_by` | 64 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_mov_created_by` | 360 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_mov_data` | 2432 | Histórico global: observado. Sufixo id asc com created_at desc pode exigir sort incremental, preservado. |
| `ix_mov_item_lote` | 3168 | FK composta item/lote, acesso distinto do histórico por lote; inclui devoluções. |
| `ix_mov_lote_data` | 3832 | Histórico por lote/data: observado; prefixo cobre FK de lote. |
| `ix_mov_updated_by` | 360 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_mov_usuario` | 360 | FK de operador; massa concentrada limita seletividade, sem evidência de redundância. |
| `ix_pagamento_created_by` | 216 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_pagamento_estornado_por` | 216 | FK do estornador, esparsa; apoio referencial sem consulta comercial por esse campo. |
| `ix_pagamento_updated_by` | 216 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_pagamento_usuario` | 216 | FK de operador; autoria homogênea da massa limita avaliação de seletividade operacional. |
| `ix_pagamento_venda_data` | 2000 | Histórico ordenado venda/recebido_em/id: uso observado; preserva ordenação que o índice status não fornece. |
| `ix_pagamento_venda_status` | 1912 | Soma por página; uso observado a 50 mil vendas. Distinto do histórico por data. |
| `ix_produto_created_by` | 16 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_produto_updated_by` | 16 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_usuario_created_by` | 16 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_usuario_updated_by` | 16 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_venda_cancelada_por` | 352 | FK de cancelador, esparsa (5% canceladas); não equivale às duas FKs de autoria. |
| `ix_venda_cliente` | 600 | FK e filtro por cliente; alta seletividade possível. Prefixo não coberto pelos índices de usuário/data. |
| `ix_venda_created_by` | 352 | FK de autoria de criação; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_venda_data` | 496 | Período global/dashboard: observado; distinto do prefixo por operador. |
| `ix_venda_updated_by` | 352 | FK de autoria de atualização; um dos 16 índices de auditoria. Massa concentra autor e favorece scan; apoia checagem de referências. Campo distinto, sem índice equivalente por prefixo. |
| `ix_venda_usuario_data` | 984 | Operador/período: observado em conteúdo/count. Ordenação pública por created_at/id ainda exige sort; preservar sem especular outro índice. |

Não há índice explícito idêntico/por prefixo que justifique remoção direta.
Os dois índices de pagamento compartilham venda_id mas atendem predicados e
ordenações diferentes. Índices de auditoria possuem colunas distintas e apoiam
FKs; o baixo uso de scan em massa homogênea não basta para descartá-los.

Cada INSERT/UPDATE das colunas indexadas mantém B-trees e amplia WAL/escrita;
os 16 de autoria têm custo mesmo sem consultas de produto. Em 50k vendas,
heap/índices por tabela estão no arquivo bruto, junto ao tempo da carga por
etapa. Esse tempo engloba geração, FKs, todos os índices e reconciliação: não
isola custo marginal de cada índice nem representa TPS. Essa limitação impede
atribuir um ganho de escrita à remoção de qualquer um. Não se executou deleção
experimental de índices nem se alterou integridade para produzir benchmark.
Pesquisa substring não é beneficiada automaticamente por B-tree de nome;
extensão/trigram não foi justificada para 100 produtos/5.000 clientes.

### 8. Otimizações implementadas

Preservados os dois EntityGraph já presentes de 2.4 e comprovados seus efeitos
antes/depois. Nenhuma otimização adicional de produção ou migration foi
necessária nesta retomada. V1 integralmente preservada, sem V2 especulativa.

### 9. Segurança HTTP integrada

`PostgresSecurityBoundaryIT` passou com login JWT e banco reais: assinatura
alterada, exp expirado/ausente, sub ausente/vazio/inválido, issuer/audience
inválidos, usuário inexistente/inativo → 401/ProblemDetail/WWW-Authenticate.
Mesmo token acompanha promoção e rebaixamento no banco (documentação 403→200→403).
Perfil de token não substitui o cadastro. REAUD-001 revalidado nesse ambiente.

Propriedade: outro vendedor não consulta/recebe venda alheia (403), não a vê
na lista; dono consulta. Escritas administrativas e docs restritas; anônimo
não cadastra usuário. Health responde somente status UP. Login/rotas não
emitem cookie; requisição seguinte sem Bearer recebe 401. CORS com origem
permitida responde origem exata, sem credenciais; origem alheia recebe 403 sem
allow-origin. Não foi criado endpoint público de administração.

### 10. Cadeia de logging e REAUD-003

`PostgresLoggingChainIT` exercitou por HTTP violações físicas 23505 UNIQUE,
23514 CHECK, 23503 FK; triggers de teste alteram NEW após validação, sem
enfraquecer constraints. Todas retornam 409/CONFLITO, sem mensagem interna ou
eventId. Falhas XX000 em flush e constraint trigger diferida no commit
retornam 500/ERRO_INTERNO; um único ERROR do handler com mesmo eventId e sem
Throwable. Cada cenário verifica rollback e uma gravação posterior bem-sucedida.

Também passaram: optimistic HTTP real com um 200/um 409; BatchUpdateException
real em três INSERTs, rollback integral; conexão de datasource real terminada
pelo PostgreSQL (57P01), aviso legítimo Hikari e recuperação por outra conexão;
startup integral em banco sem ADMIN com bootstrap inválido e diagnóstico fixo.

Captura concorrente no root Logback inspeciona mensagens formatadas/templates,
argumentos, Throwable/cadeias/frames, MDC e key-values. Os inventários das
constraints são cumulativos desde o login naquele teste; não são taxas
independentes de emissão por cenário. Compara substrings com
marcadores sintéticos pessoais/payload, senhas, hashes armazenados, tokens,
segredo JWT e senha JDBC, sem imprimir valores na asserção. O servidor é
inspecionado separadamente em memória; não é encaminhado ao log de aplicação.

| Canal | Configuração efetiva / evidência |
|---|---|
| Hibernate geral, SQL/binds, JDBC error, batch | INFO; `hibernate.jdbc.log.errors=false` e warnings=false preservados. Propriedade EMF e efeitos reais verificados; sem marcador/Throwable bruto dessas falhas. Batch size 5 só no teste adicional; produção não foi alterada. |
| Hibernate JDBC warn | OFF específico, como a configuração vigente; testes isolados de warnings/clearWarnings preservados. |
| PgJDBC | org.postgresql OFF, conforme aplicação; nenhum evento sensível capturado. Não se afirma que loggerLevel da URL forneça essa proteção. |
| Datasource/pool Hikari | INFO, aviso real de conexão quebrada observado; diagnóstico operacional mantido e sem credenciais/marcadores. |
| Spring/Boot | INFO, inicialização e falha de bootstrap observadas; sem valores configurados. |
| Handler da aplicação | INFO/ERROR habilitados; 500 correlacionado uma vez, 409 sem falso erro interno. |
| Servidor PostgreSQL descartável | log_error_verbosity=terse; log_min_error_statement=panic; log_parameter_max_length_on_error=0; prefixo inclui SQLState. ERROR/SQLState e mensagem técnica preservados, sem DETAIL/statement/valores. |

Controle separado com canário técnico e configurações padrão **apenas na
sessão de teste** comprovou que o servidor pode registrar o statement. Isso
explica por que o sigilo SLF4J não governa PostgreSQL. A política explícita
acima foi aplicada somente ao servidor Testcontainers; nenhuma infraestrutura
existente foi reconfigurada. Aplicá-la/revisá-la em produção é tarefa operacional
futura, incluindo proteção de mensagens principais de funções customizadas.

F2-28 concluído para versões/canais/níveis e falhas exercitados; não é sigilo
universal de logs. TRACE/DEBUG, SQL/bind logging ativado por terceiros, proxy,
SO, coletor remoto, pgAudit e outras topologias não foram homologados. Não
houve desativação global de logging nem filtro que esconda conteúdo para
passar o teste. Diagnósticos técnicos legítimos do pool/Boot foram preservados.

### 11. Backup/restore — evidências

`PostgresBackupRecoveryIT`: origem e destino independentes no servidor
descartável, destino sem tabelas. pg_dump e pg_restore 17.12, formato custom,
SHA-256 conferido após cópia, lista de conteúdo válida, restore com
--exit-on-error/--single-transaction/--no-owner/--no-acl. Autenticação local
no socket do container usa configuração exclusiva de teste; não há senha na
linha de comando do pg_dump/restore. Na operação real usar serviço libpq/pgpass
protegidos conforme README.

Última execução: **43114 bytes; dump 88 ms; restore 70 ms**.
Tempos medem somente comandos, não startup/reconciliação. Origem pequena,
tmpfs e sem rede remota: nenhum desses tempos constitui RTO ou RPO.

### 12. Reconciliação da base restaurada

Origem via serviços reais: 2 usuários (ADMIN e vendedor), 1 cliente, 1 produto,
1 lote, 3 vendas, 3 itens, 3 pagamentos e 6 movimentos (entrada, três saídas,
duas devoluções); duas vendas canceladas e dois pagamentos estornados.
Receita confirmada 100, recebimentos válidos 20, saldo 80, custo snapshot 40,
lucro bruto 60; estoque/ledger 8. Preço corrente alterado para 99, histórico
de item mantém 50/custo 20.

Comparação de todas as linhas/colunas por representação JSON ordenada e digest
local, incluindo UUID, versões otimistas, auditoria e histórico Flyway, além de
asserts funcionais independentes. Nenhum digest/credencial é impresso em falha.
Conferidas 8 PK, 28 FK, 35 CHECK, 7 UNIQUE, 31 índices explícitos, definições
de índices/constraints e estado validado. Casts equivalentes de arrays nos
CHECKs são normalizados restritamente; nenhum predicado é removido.

Flyway reconhece V1 aplicada (histórico completo igual); Hibernate validate
inicializa. Bootstrap restaurado recebe credenciais inválidas/diferentes e
ainda preserva o ADMIN existente sem criar/substituir conta. Login e auth/me
passam. Depois da comparação, cria-se cliente e venda HTTP com pagamento
integral de 99: estoque/ledger 7, recebido válido total 119. Isso comprova
continuidade de escrita, não só leitura do arquivo restaurado.

### 13. Defeitos e correções

Defeito de produção de 2.4 já presente: N+1 nas duas listagens EAGER; solução
mínima EntityGraph mantida e regressão/contraprova ampliadas. Nenhum novo
defeito comercial/segurança de produção foi demonstrado nesta retomada.

Correções de testes: comparação textual de cast reescrito pelo pg_dump e
isolamento da contraprova EAGER frente a dados de outras suítes. Ambas
reproduzidas, causa registrada acima, assertivas mantidas e gates refeitos.
Servidor padrão demonstrou exposição de statement com canário técnico:
configuração segura explícita apenas no ambiente descartável, procedimento
operacional documentado, sem mascarar log nem alterar banco existente.

### 14. Builds e testes

| Gate atual | Resultado | Log |
|---|---|---|
| Inicial clean verify | 368/368; 0/0/0; 19,156 s | /tmp/bwserp-f24-resume-initial-unit.log |
| Inicial Postgres*IT autorizado | 63/63; 0/0/0; 43,417 s | /tmp/bwserp-f24-resume-initial-pg-authorized.log |
| Final clean verify | **368/368; 0/0/0; 16.912 s** | /tmp/bwserp-f24-final-unit-v3.log |
| Final Postgres*IT | **69/69; 0/0/0; 53.168 s** | /tmp/bwserp-f24-final-pg-v2.log |

0/0/0 = falhas/erros/ignorados. Total distinto 437; repetições não são somadas.
Os 32 cenários concorrentes e seis de rollback/finanças (com snapshots finais)
seguem ativos e aprovados. As tentativas com falha e a restrição do socket
Docker estão registradas nos incrementos acima; não contam como aprovação.
O clean verify foi repetido após a última limpeza de imports. Sem testes
removidos/desabilitados, dependências novas ou substituição por mocks/H2.

### 15. Comparação OpenAPI e V1

Documento final byte a byte igual ao snapshot inicial atual, 19 caminhos,
25 operações. SHA-256: `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
V1 final igual ao início: `0af1f2866d45130accc467c90ebf6602c1a758f6bf4ccec0ca9d6692726d4a2d`.
Sem DTO/endpoint/schema, mapeamento JPA, JPQL, transação, lock ou regra
comercial alterados nesta retomada. A produção inteira e pom/configuração
da aplicação são iguais ao manifesto anterior.

### 16. Arquivos criados, modificados e removidos

Nesta retomada criados: `PostgresLogCapture.java` e `PostgresLoggingChainIT.java`,
ambos em src/test/java/.../integration. Modificados: PostgresQueryMeasurementIT,
PostgresExplainIndexIT, PostgresHttpPersistenceIT, PostgresSecurityBoundaryIT,
PostgresBackupRecoveryIT e PostgresIntegrationTestSupport. Documentos:
este relatório, IMPLEMENTATION_REPORT, README, AGENTS, ARCHITECTURE, DATA_MODEL,
ACCEPTANCE_CRITERIA e IMPLEMENTATION_PLAN. Nenhum removido. O helper cleanup
comprovadamente sem uso em PostgresExplainIndexIT foi removido; não era teste.
Os arquivos de produção/IT já criados na primeira execução estão inventariados
na seção histórica de arquivos acima; preservados nesta retomada.

### 17. Banco de desenvolvimento

Somente inspeção de metadados Docker: bwserp-postgres permanece exited,
StartedAt 08/12/2026 15:31:57Z e FinishedAt 08/12/2026 16:33:59Z. Volume
bwserp-postgres-data mantido no mountpoint original. Nenhum início, conexão,
mount ou leitura de dados; nenhuma credencial real/.env lida. Nenhum arquivo
ou recurso de outro projeto foi alterado; sem commit/push/deploy/remoto.

### 18. Limpeza

Origem/destino de explain, bootstrap inválido e recuperação removidos em
finally; funções/triggers removidos; executores HTTP encerrados. Dump local
e cópia no container apagados. Testcontainers/Ryuk remove containers/tmpfs,
sem apagar volumes persistentes. Conferência final Docker/arquivos temporários
registrada no encerramento abaixo. Evidências textuais e relatórios permanecem
para revisão; não são backups de dados nem recursos ativos.

### 19. Matriz consolidada F2-01–29 vigente

| Cenário | Situação | Evidência / limite |
|---|---|---|
| F2-01 Inicialização integral | Concluído no escopo exercitado | Blocos anteriores preservados; gates atuais aprovados. |
| F2-02 Flyway e schema | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-03 Constraints | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-04 Integridade referencial | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-05 Bootstrap | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-06 Hidratação JPA | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-07 Persistable/callbacks | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-08 Dirty checking | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-09 Cascatas | Concluído no escopo exercitado | 2.3A; schema/FKs/JPA e gate PostgreSQL atual. |
| F2-10 Versão otimista | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-11 Locks | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-12 Vendas concorrentes | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-13 Movimentações concorrentes | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-14 FEFO | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-15 Recebimentos concorrentes | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-16 Estorno/cancelamento | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-17 Último ADMIN | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-18 Idempotência de venda | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-19 Idempotência de pagamento | Concluído no escopo exercitado | 2.3B/2.3C; cenários concorrentes finitos preservados. |
| F2-20 Rollback conjunto | Concluído no escopo exercitado | 2.3C, incluindo extensão final de snapshots; gate atual preservado. |
| F2-21 Flush/commit | Concluído no escopo exercitado | 2.3C, incluindo extensão final de snapshots; gate atual preservado. |
| F2-22 Consultas e paginação | Concluído no escopo exercitado | 2.3C, incluindo extensão final de snapshots; gate atual preservado. |
| F2-23 Contagem SQL de vendas | Concluído no escopo exercitado | Inspector + Statistics, 0/1/20/100; sem agregação vazia ou consulta por venda. |
| F2-24 EAGER/N+1 | Concluído no escopo exercitado | Contraprova 3/22/102 → graph 2/2/2, alertas/saldos, relações repetidas, detalhe e FEFO. |
| F2-25 Agregações financeiras | Concluído no escopo exercitado | 2.3C, incluindo extensão final de snapshots; gate atual preservado. |
| F2-26 Precisão monetária/tempo | Concluído no escopo exercitado | 2.3C, incluindo extensão final de snapshots; gate atual preservado. |
| F2-27 Planos e índices | Concluído no escopo exercitado | 1k/10k/50k, ANALYZE, 46 consultas × 3 repetições por escala; 31 índices avaliados. |
| F2-28 HTTP e cadeia de logging | Concluído no escopo exercitado | HTTP real, constraints, optimistic, batch, pool, bootstrap, flush/commit; canais/configurações delimitados. |
| F2-29 Backup e recuperação | Concluído no escopo exercitado | Dump/restore 17.12 independente; conteúdo, schema, reconciliação, auth e nova venda/pagamento. |

### 20. Riscos e limitações

Cenários finitos, dados sintéticos e um host não são prova formal de ausência
de deadlock, vazamento ou lentidão para toda entrada/topologia. Não houve
auditoria geral, teste de saturação, falha física de disco, HA, PITR ou captura
de logs remotos. As distribuições e caches estão delimitados na metodologia;
planos devem ser acompanhados quando volume/distribuição mudarem. Isso não
deixa pendente um caso obrigatório deste bloco, mas delimita a conclusão.

### 21. Pendências operacionais para produção

Provisionar segredos/roles e acesso restrito; revisar política do servidor e
coletores de logs sem DETAIL/statement/parâmetros sensíveis; retenção, destino
protegido e cópia fora do host de backups; retenção de WAL/PITR se requerida;
RTO/RPO formalizados e ensaio em hardware/armazenamento reais; homologar
proxy/TLS/CORS/rate-limit e observar planos com distribuição operacional.
Não implementados nem autorizados neste bloco: automação remota, mudanças
na infraestrutura existente ou dados reais. Procedimento manual no README.

### 22. Parecer definitivo sobre a Fase 2

**Favorável ao encerramento da Fase 2 no escopo técnico exercitado da matriz
F2-01–29**, sem pendência obrigatória remanescente do Bloco 2.4. Essa conclusão
substitui os estados parciais históricos F2-27/28; decorre da ampliação sintética
e das capturas reais especificadas, sem exigir dados de produção para validar
o método. Não autoriza produção, não promete throughput, RTO/RPO ou sigilo
universal e mantém as pendências operacionais separadas do aceite técnico.

### 23. Condições para iniciar a Fase 3

Revisão/aceite deste relatório e **autorização explícita do usuário**. Preservar
contratos, segurança e invariantes homologados. Fase 3 não iniciada; execução
encerrada após os gates e documentação, aguardando novas instruções.

### Conferência final de limpeza e preservação — 09/12/2026

Os sete pares PostgreSQL/Ryuk criados nesta retomada foram correlacionados
pelos IDs dos logs Maven; nenhum permanece no Docker. O último PostgreSQL
foi `831d3c22a8fd…`, Ryuk `dc05f488282c…`; ambos removidos. A listagem filtrada
de Testcontainers mostrou um único container parado **preexistente**:
`nostalgic_wiles` / `d1752daa6c15…`, criado em 09/12/2026 21:13:41Z (18:13 -03),
antes do início desta retomada (18:22 -03), encerrado às 21:16:36Z. Não pertence
a nenhum ID de execução desta retomada e não foi removido, iniciado ou acessado
em conteúdo; somente metadados para determinar propriedade. Não se confunde
essa preservação com recurso criado por estes gates.

`bwserp-postgres` manteve exatamente os instantes de início/fim registrados
na seção 17, estado exited, e seu volume/mountpoint permaneceu igual. Não
restaram arquivos `/tmp/bwserp-f2-29-*.dump`. Bases/triggers efêmeros foram
removidos pelos finally antes do encerramento dos containers.

Manifesto final em `target/validation/f24/final-manifest.json`: 14 arquivos
preexistentes modificados (8 documentos e 6 IT/suporte), 2 auxiliares de teste
criados, nenhum removido. Todos os fontes/configurações de produção, pom, V1,
testes isolados e arquivos das suítes originais não afetadas preservam os
hashes iniciais. Os 63 métodos IT preexistentes foram preservados; os seis
novos resultam em 69 IT. XML finais conferidos: 437 testes, 0 falhas, 0 erros,
0 ignorados. OpenAPI byte a byte igual ao snapshot. Execução encerrada.
