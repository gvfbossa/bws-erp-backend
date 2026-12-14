# Fase 2 — Bloco 2.1: modelagem física e migrations PostgreSQL

Data: **08/12/2026**.

## Estado incremental

Execução iniciada conforme autorização explícita para a Fase 2, limitada ao
Bloco 2.1. Não iniciar o Bloco 2.2.

### Referência antes das alterações

- Documentação obrigatória lida: AGENTS, REQUIREMENTS, ARCHITECTURE, DATA_MODEL,
  BUSINESS_RULES, API_CONTRACT, IMPLEMENTATION_PLAN, ACCEPTANCE_CRITERIA,
  IMPLEMENTATION_REPORT, REAUDITORIA_FINAL_BACKEND e
  RELATORIO_CORRECOES_REAUDITORIA.
- `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 363 testes, 0 falhas,
  0 erros, 0 ignorados; 15,110 s. Java 21.0.7, Maven Wrapper 3.9.11, Spring
  Boot 4.2.0. PostgreSQL não foi iniciado nem acessado.
- OpenAPI de referência gerado em `target/openapi.json`; comparação final
  pendente.
- Inspeção direta concluída antes de definir o schema; detalhes e contagem de
  entidades/consultas consolidados abaixo.

### Decisões pendentes de evidência no código

- Inventariar todos os campos persistentes e nomes efetivos das colunas,
  incluindo `Registro`, tipos Java/JPA e nulabilidade.
- Confirmar escopos de unicidade/idempotência, sinais de movimentos, escalares
  referenciais e associação produto/lote dos itens.
- Somente depois da revisão, elaborar a primeira migration e confrontar o
  mapeamento com `ddl-auto=validate`/metadados sem conectar ao banco.

Nenhum fonte Java, configuração, dependência ou migration foi alterado até
esta atualização incremental.

### Inspeção direta e decisões de modelagem

Foram lidos os nove tipos persistentes (incluindo `Registro`), nove enums,
repositories, projections, consultas JPQL, specifications e fluxos de serviço
de cadastros, estoque, vendas e recebimentos. A inspeção confirmou UUIDs
atribuídos pela aplicação; `Instant` para auditoria/instantes e `LocalDate` para
fabricação/validade; enums `STRING`; `numeric(19,2)` nos seis campos monetários;
`int`/`long` para quantidades/versões; nenhuma geração de ID pelo banco.

Decisões adotadas para o schema:

- FKs `ON DELETE RESTRICT` (sem cascatas destrutivas), inclusive para IDs
  escalares e autoria de auditoria. `created_by`/`updated_by` permanecem
  anuláveis conforme `Registro`. Todas as FKs recebem índice direto ou são
  cobertas pelo prefixo de índice composto; os índices de auditoria atendem à
  integridade referencial, embora não haja consulta de aplicação por esses campos.
- FKs compostas `(lote_id, produto_id)` de item para lote e
  `(item_venda_id, lote_id)` de movimento para item garantem coerência das
  referências escalares; as chaves candidatas correspondentes são declaradas.
- Unicidades mantêm escopos efetivos: email normalizado, SKU, produto+código do
  lote, venda+operador+chave, pagamento+venda+operador+chave. Chave e hash de
  pagamento serão obrigatórios: serviço sempre os preenche, inclusive no fluxo
  inicial; sem `NOT NULL` a unique permite múltiplas chaves nulas.
- Checks protegem valores e estados locais (sinais do movimento, saldo,
  quantidades, valores, enum, datas e consistência dos campos de cancelamento/
  estorno). Os checks monetários também rejeitam PostgreSQL numeric `NaN`, que
  poderia satisfazer uma comparação ingênua `> 0`. Regras entre linhas e políticas de aplicação permanecem nos
  serviços.
- Índices foram alinhados às FKs e filtros/joins/ordenações observados;
  índices unitários redundantes foram substituídos/removidos. Medições por
  plano real seguem pendentes e não são presumidas.

Nenhuma migration foi aplicada. A comparação estática com metadados Hibernate,
OpenAPI e testes isolados foi executada; Flyway/schema validation e qualquer
teste PostgreSQL permanecem pendentes.

## 1. Resumo executivo

Bloco 2.1 implementado no escopo autorizado: uma migration inicial versionada
para PostgreSQL 17 cobre oito entidades persistentes e `Registro`, com tipos,
PKs/FKs, unicidades, checks e índices. Ajustes JPA foram limitados a chaves
candidatas/FKs compostas, nulabilidade explícita de versões e obrigatoriedade
das duas colunas de idempotência de pagamento. Java 21, Boot 4.2.0 e Flyway
12.11.0 não foram atualizados.

Build inicial: **363 testes aprovados**. Gate focado `MapeamentoTest`: aprovado,
sem conexão. Gate final clean verify e comparação final OpenAPI estão registrados
na seção 11. **A migration não foi executada**; não se declara comprovada sua
sintaxe no servidor, `ddl-auto=validate`, constraints, FKs ou índices reais.
Nenhum PostgreSQL foi iniciado/acessado, nenhum DDL executado e nenhum dado
comercial inserido.

## 2. Escopo e metodologia

Leitura integral dos documentos listados na solicitação. Inspeção direta dos
nove tipos Java persistentes (oito entidades mais `Registro`), nove enums,
repositories/projeções/consultas JPQL, specifications de cadastro/estoque/venda
e serviços de cadastro, estoque, venda e recebimento. Foram conferidos nomes
físicos pela estratégia CamelCase→underscores já usada pelo teste de metadados,
tipos Java/JPA, nulabilidade, `@Version`, relacionamentos e escopos efetivamente
consultados. Revisados também `application.yml`, `pom.xml`, OpenAPI gerado e
configuração de Flyway/`ddl-auto`.

O desenho prioriza os invariantes observáveis nos serviços. A migration é uma
fonte versionada para banco novo, não uma alteração aplicada em banco existente.
Checks SQL protegem valores/estados de uma linha; regras que dependem de outras
linhas, locks ou transações permanecem na aplicação. Não foram introduzidos
triggers, procedures, usuário padrão, extensão, dependência ou migration de
bootstrap.

## 3. Diagnóstico e modelo físico implementado

IDs UUID são criados pela aplicação (`Registro` e IDs pré-alocados de itens),
sem sequence/identity/default SQL. `Instant` usa `timestamp(6) with time zone`
com Hibernate configurado para UTC; `LocalDate` usa `date`. O instante fica
representado pelo PostgreSQL como ponto temporal absoluto; o timezone original
não é armazenado. A precisão timestamp(6) equivale a microssegundos, cuja
perda de nanossegundos precisa de round-trip em F2-26.

Os seis campos `BigDecimal` usam `numeric(19,2)`: produto.preco_venda,
lote.custo_unitario, venda.valor_total, item_venda.valor_unitario,
item_venda.custo_unitario_snapshot e pagamento.valor. PostgreSQL `numeric`
aceita `NaN`, ordenando-o acima de valores finitos; cada check monetário inclui
rejeição explícita desse valor. `int`/`Integer` usam `integer`; `long @Version`
usa `bigint`; boolean permanece boolean. Enums persistidos usam `varchar` com
os valores textuais atuais; `StatusFinanceiro` é derivado e não tem coluna.

| Tabela | Colunas de negócio (além de id/auditoria) | Observações de nullability/tipo |
|---|---|---|
| usuario | nome, email, senha_hash, perfil, ativo | strings limitadas; perfil/textos e ativo NOT NULL |
| cliente | nome, documento, telefone, tipo, ativo, version | documento/telefone opcionais; versão bigint NOT NULL DEFAULT 0 |
| produto | sku, nome, descricao, peso_gramas, preco_venda, perecivel, ativo | descrição/peso opcionais; peso integer; preço numeric NOT NULL |
| lote | produto_id, codigo, fabricacao, validade, custo_unitario, saldo_atual, version | datas opcionais; custo numeric; saldo integer NOT NULL DEFAULT 0; versão bigint NOT NULL DEFAULT 0 |
| venda | usuario_id, cliente_id, data_venda, canal, status, valor_total, chave_idempotencia, payload_hash, motivo_cancelamento, cancelada_em, cancelada_por, version | cliente/campos cancelamento opcionais conforme estado; data timestamptz; versão bigint |
| item_venda | venda_id, lote_id, produto_id, quantidade, valor_unitario, custo_unitario_snapshot | quantidade integer; preços/custo numeric; referências NOT NULL |
| pagamento | venda_id, usuario_id, valor, forma, recebido_em, status, motivo_estorno, estornado_em, estornado_por, chave_idempotencia, payload_hash | dados de estorno condicionais ao estado; chave/hash NOT NULL |
| mov_estoque | lote_id, item_venda_id, usuario_id, tipo, delta_quantidade, motivo | item/motivo opcionais só conforme tipo; delta integer |

Todas têm `id uuid PRIMARY KEY`, `created_at`/`updated_at timestamptz(6) NOT NULL`
e `created_by`/`updated_by uuid` opcionais herdados de `Registro`.

## 4. Ordem da migration, chaves e integridade referencial

Arquivo: `src/main/resources/db/migration/V1__modelo_fisico_inicial.sql`,
localização convencional `classpath:db/migration`. Ordem: `usuario`, `cliente`,
`produto`, `lote`, `venda`, `item_venda`, `pagamento`, `mov_estoque`. A tabela
de usuário cria referências de autoria para si mesma; essa auto-FK aceita NULL
para o primeiro registro e não exige bootstrap nesta migration.

PKs: `pk_usuario`, `pk_cliente`, `pk_produto`, `pk_lote`, `pk_venda`,
`pk_item_venda`, `pk_pagamento`, `pk_mov_estoque`. Unicidades:

| Constraint | Colunas/escopo | Justificativa |
|---|---|---|
| uk_usuario_email | usuario.email | Email normalizado pela aplicação; check exige lowercase e sem espaços de borda, índice único impede repetição |
| uk_produto_sku | produto.sku | SKU canônico uppercase e sem espaços de borda |
| uk_lote_produto_codigo | lote.produto_id,codigo | Impede reutilização ambígua do código no mesmo produto |
| uk_venda_usuario_chave | venda.usuario_id,chave_idempotencia | Escopo de idempotência da venda |
| uk_pagamento_idempotencia | pagamento.venda_id,usuario_id,chave_idempotencia | Escopo de idempotência de pagamento |
| uq_lote_id_produto | lote.id,produto_id | Chave candidata exigida pela FK composta do item |
| uq_item_venda_id_lote | item_venda.id,lote_id | Chave candidata exigida pela FK composta do movimento |

Todas as FKs usam `ON DELETE RESTRICT`, sem cascata destrutiva:

| Tabela dependente | Referências |
|---|---|
| usuario | created_by/updated_by → usuario |
| cliente, produto | created_by/updated_by → usuario |
| lote | produto_id → produto; created_by/updated_by → usuario |
| venda | usuario_id/cancelada_por/created_by/updated_by → usuario; cliente_id → cliente |
| item_venda | venda_id → venda; (lote_id,produto_id) → (lote.id,produto_id); created_by/updated_by → usuario |
| pagamento | venda_id → venda; usuario_id/estornado_por/created_by/updated_by → usuario |
| mov_estoque | lote_id → lote; (item_venda_id,lote_id) → (item_venda.id,lote_id); usuario_id/created_by/updated_by → usuario |

As duas FKs compostas protegem a coerência que IDs escalares isolados não
garantiriam. A aplicação continua validando a associação durante o fluxo; o
banco também rejeitará inserção direta incompatível. FKs de autoria e operadores
preservam a referência histórica a usuários sem permitir exclusão física.

## 5. Constraints CHECK e regras preservadas na aplicação

Checks por tabela:

- `usuario`: nome não vazio, email lowercase/sem espaços nas bordas e perfil
  dentro de ADMIN/VENDEDOR.
- `cliente`: nome não vazio, tipo dentro do enum e `version >= 0`.
- `produto`: SKU uppercase/sem bordas em branco, nome não vazio, peso nulo ou
  positivo, preço positivo e diferente de NaN.
- `lote`: código não vazio, custo não negativo/diferente de NaN, saldo não
  negativo, fabricação não posterior à validade, versão não negativa.
- `venda`: canal/status enumerados, total positivo/diferente de NaN, formato de
  chave/hash, versão não negativa; status CONFIRMADA exige campos de cancelamento
  nulos e CANCELADA exige motivo não vazio, instante e autor.
- `item_venda`: quantidade positiva, preço positivo e custo não negativo; campos
  monetários rejeitam NaN.
- `pagamento`: valor positivo/diferente de NaN, forma/status enumerados,
  chave/hash válidos; RECEBIDO exige dados de estorno nulos e ESTORNADO exige
  motivo não vazio, instante e autor.
- `mov_estoque`: tipo enumerado; entrada/devolução positiva, saída/perda
  negativa, ajuste não zero; motivo obrigatório para perda/ajuste/devolução;
  saída/devolução exigem item, demais tipos não o aceitam.

Regras mantidas nos serviços porque atravessam linhas/tempo: saldo materializado
igual à soma do ledger; limite total recebido por venda; cliente obrigatório
para venda a prazo; cliente/produto ativo, FEFO e vencimento sob lock;
integridade do último administrador; transações/rollback e idempotência por
recuperação; snapshot de custo/preço. Não se tentou simular essas políticas em
CHECK, trigger ou procedure.

`Pagamento.chaveIdempotencia` e `payloadHash` eram nullable no JPA. Foram
marcados NOT NULL e o SQL também exige esses valores: inspeção de todos os
construtores/fluxos mostrou que o serviço cria ambos para recebimentos manuais
e iniciais (`"inicial:" + venda UUID` e hash SHA-256). Isso fecha o bypass de
unicidade causado por NULL no escopo existente, sem alterar API.

## 6. Índices e consultas relacionadas

PostgreSQL não cria automaticamente índices nos lados dependentes das FKs; por
isso a migration fornece índices diretos ou um índice composto cujo prefixo
cobre a FK. Há **31 índices explícitos** (fora os índices automáticos de PK e
UNIQUE):

- Auditoria por tabela: `ix_*_created_by` e `ix_*_updated_by` em todas as oito
  tabelas. Não são consultas atuais da aplicação; apoiam verificação eficiente
  das referências em operações referenciadas.
- Lote: `ix_lote_produto_id` para `bloquearProduto` filtrado/ordenado por produto
  e id. O índice simples anterior `ix_lote_produto` foi removido; `uk_lote_produto_codigo`
  já começa por produto para unicidade/entrada.
- Venda: `ix_venda_usuario_data`, `ix_venda_cliente`, `ix_venda_data` para filtros
  de dono, cliente e período; índice simples `ix_venda_usuario` foi substituído
  pelo composto. `ix_venda_cancelada_por` suporta sua FK.
- Item: `ix_item_venda` para carregar itens por venda e `ix_item_lote` para
  consulta/checagem por lote.
- Pagamento: `ix_pagamento_venda_status` para soma agrupada de pagamentos
  RECEBIDO (`PagamentoRepository.totaisRecebidos`) e
  `ix_pagamento_venda_data` para `findByVendaIdOrderByRecebidoEmAscIdAsc`;
  `ix_pagamento_usuario` para sua FK. O índice simples anterior
  `ix_pagamento_venda` foi substituído pelos dois acessos reais.
- Movimento: `ix_mov_lote_data`, `ix_mov_data`, `ix_mov_item_lote`,
  `ix_mov_usuario` para filtros, joins/checagem de referências e acessos
  existentes. Os dois primeiros atendem filtros por lote+período e listagem
  global, ambos ordenados por criação/ID; o índice de item inclui lote para a
  FK composta.

Índices compostos incluem prefixos úteis às FKs correspondentes; não foi criado
índice isolado redundante. Não foram incluídos índices especulativos por
validade/saldo, status isolado, texto, partials ou dashboard. F2-27 deve medir
consultas e índices com `EXPLAIN (ANALYZE, BUFFERS)` e dados sintéticos antes de
manter/alterar esse conjunto. Índices de auditoria também podem ser revistos
com cardinalidade real, sem retirar FKs.

## 7. Ajustes JPA

Arquivos modificados:

- `Lote`: `version` explicitamente `nullable=false`; chave candidata
  `(id,produto_id)` declarada para coerência do item; índice produto+id
  substitui o índice unitário redundante; nome de FK `fk_lote_produto` alinhado.
- `Venda`: `version nullable=false`; índice de usuário torna-se usuário+data;
  índices por cliente/data permanecem.
- `ItemVenda`: chave candidata `(id,lote_id)` para integridade do movimento;
  FK da relação com Venda nomeada `fk_item_venda`.
- `Pagamento`: chave de idempotência e hash explicitamente NOT NULL; índices
  compostos de status/agregação e data/histórico substituem o simples de venda;
  índice de usuário permanece.
- `MovEstoque`: FK da relação com lote nomeada `fk_mov_lote`; índice de item
  inclui lote para a FK composta.

`Cliente.version` já era NOT NULL e mantém DEFAULT 0/CHECK SQL. Nenhum campo,
relacionamento, fetch, cascade, enum, tipo de Java ou contrato REST foi removido.
Os FKs compostos e os índices de autoria são complementos físicos da migration
para IDs escalares/auditoria; Hibernate continua com acesso por campo e
`ddl-auto=validate`. Sem triggers, procedures ou anotação de cascade delete.

## 8. Decisões técnicas e fontes

- Uma V1 cria todas as tabelas em ordem topológica, incluindo constraints já no
  CREATE TABLE. Não há `IF NOT EXISTS`, `DROP`, `clean`, seed ou manipulação de
  dados; banco divergente deve falhar, não ser “corrigido” destrutivamente.
- `numeric(19,2)` reproduz a precisão JPA e valores BRL sem floating point.
  Checks excluem NaN porque comparação positiva simples não basta no PostgreSQL.
- `timestamp(6) with time zone` é adequado a `Instant` e configuração Hibernate
  UTC; `date` preserva datas civis de lote sem timezone.
- Versões têm BIGINT NOT NULL DEFAULT 0 CHECK >= 0; JPA/ORM controla incremento.
- `Pagamento` tem chave/hash NOT NULL porque todos os construtores de aplicação
  os fornecem; sem isso unique PostgreSQL aceitaria várias chaves nulas.
- Checks são invariantes locais e não duplicam cálculos/fluxos transacionais.

Documentação oficial consultada:

- [PostgreSQL 17 — Constraints](https://www.postgresql.org/docs/17/ddl-constraints.html): FKs, ações de delete e ausência de índice automático no lado referenciante.
- [PostgreSQL 17 — Numeric types](https://www.postgresql.org/docs/17/datatype-numeric.html): exact numeric e ordenação de NaN.
- [PostgreSQL 17 — Date/time types](https://www.postgresql.org/docs/17/datatype-datetime.html): timestamp com timezone e precisão fracionária.
- [PostgreSQL 17 — Data types](https://www.postgresql.org/docs/17/datatype.html): UUID, integer, bigint, boolean e date.

## 9. Arquivos criados, modificados e removidos

Criados:

- `RELATORIO_FASE_02_BLOCO_01.md`.
- `src/main/resources/db/migration/V1__modelo_fisico_inicial.sql`.

Modificados:

- Especificações/instruções: `AGENTS.md`, `ACCEPTANCE_CRITERIA.md`,
  `ARCHITECTURE.md`, `DATA_MODEL.md`, `IMPLEMENTATION_PLAN.md`,
  `IMPLEMENTATION_REPORT.md`, `README.md`.
- Mapeamentos JPA: `domain/entity/ItemVenda.java`, `Lote.java`,
  `MovEstoque.java`, `Pagamento.java`, `Venda.java`.

Removidos: nenhum. `pom.xml`, dependências, `application.yml`, DTOs, services,
repositories, JPQL, testes existentes e API_CONTRACT permaneceram inalterados.
Não houve mudança em outros projetos. Artefatos `target/` foram regenerados pelo
build. Testes não foram alterados nem adicionados; gate focal existente foi
reutilizado.

## 10. Testes, contratos e comparação OpenAPI

| Gate | Resultado |
|---|---|
| Baseline antes de alterações | `./mvnw -o -B -ntp clean verify`: BUILD SUCCESS; 363 testes; zero falhas, erros e ignorados; 15,110 s |
| Após ajustes JPA/schema (focal) | `./mvnw -o -B -ntp -Dtest=MapeamentoTest test`: BUILD SUCCESS; 1 teste; sem conexão, DDL ou teste de SQL |
| Final solicitado | `./mvnw -o -B -ntp clean verify`: BUILD SUCCESS; 363 testes; zero falhas, erros e ignorados; 15,197 s |

O teste focal compilou Hibernate 7.4.15.Final, metadados das entidades e todas
as consultas JPQL declaradas, com `ConnectionProvider` que falha se uma conexão
for solicitada. Não executa migrations nem testa `ddl-auto=validate` contra
schema PostgreSQL.

Nenhum endpoint, DTO, validação ou resposta foi alterado. OpenAPI de referência:
19 paths/25 operations, SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`. Hash final
igual à referência. Diferenças de caminhos, operações, DTOs, schemas, parâmetros,
respostas e segurança: nenhuma.

## 11. Limitações, pendências e parecer

O Bloco 2.1 cria schema e constraints, mas não homologa execução no PostgreSQL.
Continuam pendentes:

- Flyway migrate/validate em PostgreSQL 17 vazio e reinício; comparação integral
  de colunas, tipos, chaves e constraints com `ddl-auto=validate` (F2-01/02).
- Escrita inválida para cada check/FK/unique, SQLState/tradução segura, precisão
  e rejeição real de NaN; validação de todas as relações inclusive autoria
  (F2-03/04/26).
- Bootstrap administrativo separado, sem senha padrão; hidratação de campos
  privados, callbacks, Persistable, dirty checking e cascatas (F2-05–09).
- Versionamento, locks, vendas/estoque/pagamentos concorrentes, último admin,
  idempotência sob corrida, rollback e erros tardios (F2-10–21).
- Consultas reais JPQL/Specifications, agregações financeiras, contagem de SQL,
  EXPLAIN/índices, logging integral e reinício/recuperação (F2-22–29).
- Confirmar no PostgreSQL que a propriedade Hibernate temporal gera/valida
  timestamptz(6), que colunas escalares e FKs adicionais não entram em conflito
  com o schema e que todas as constraints compostas são aceitas.

**Parecer:** implementação do modelo físico e migration estática concluída; o
Bloco 2.1 só pode ser considerado homologado após os gates com PostgreSQL real,
Flyway e `ddl-auto=validate`. Os testes isolados mantêm o baseline; não há
evidência de regressão de Java ou contrato. Bloco 2.2 não iniciado. Fase 2 não
foi concluída e nenhuma aprovação para produção é inferida.

### Consolidação do gate final

- Compilação Java release 21 e empacotamento Boot 4.2.0 concluídos; a V1 está
  disponível em `target/classes/db/migration/` no classpath do build.
- Surefire: 23 suítes, 363 testes executados, 0 falhas, 0 erros, 0 ignorados.
  `MapeamentoTest` passou no gate final sem conexão.
- OpenAPI antes/depois idêntico pelo hash acima; 19 caminhos e 25 operações.
- Maven offline; dependências inalteradas. PostgreSQL não foi iniciado, migration
  não foi aplicada e Flyway não foi executado.
- Arquivos criados: este relatório e `V1__modelo_fisico_inicial.sql`.
  Modificados: AGENTS.md, ACCEPTANCE_CRITERIA.md, ARCHITECTURE.md, DATA_MODEL.md,
  IMPLEMENTATION_PLAN.md, IMPLEMENTATION_REPORT.md, README.md e as entidades
  ItemVenda, Lote, MovEstoque, Pagamento e Venda. Removidos: nenhum.

O gate confirma compilação/testes isolados e comparação do contrato; não confirma
a execução da migration no servidor nem a correspondência física real com
Hibernate. Homologação no PostgreSQL 17 vazio com Flyway e `ddl-auto=validate`
continua obrigatória. Não avançar ao Bloco 2.2 sem nova instrução.
