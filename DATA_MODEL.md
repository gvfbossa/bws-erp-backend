# Modelo relacional
IDs UUID; created_at e updated_at quando aplicáveis. FKs indexadas; restrições no banco e validações na aplicação. Valores monetários numeric(19,2), quantidades inteiras positivas. Enums como strings. Oito entidades principais:

| Entidade | Campos principais |
|---|---|
| usuario | id, nome, email único normalizado, senha_hash, perfil ADMIN/VENDEDOR, ativo |
| cliente | id, nome, documento opcional, telefone opcional, tipo PF/RESTAURANTE/MERCADO/DISTRIBUIDOR/OUTRO, ativo, version |
| produto | id, sku único, nome, descrição opcional, peso_gramas opcional, preco_venda, ativo |
| lote | id, produto_id, codigo, fabricacao opcional, validade opcional, custo_unitario, saldo_atual, version; único produto+codigo |
| venda | id, usuario_id, cliente_id opcional, data_venda, canal PORTA_A_PORTA/VENDA_DIRETA, status CONFIRMADA/CANCELADA, valor_total, chave_idempotencia única por usuário, motivo_cancelamento, cancelada_em |
| item_venda | id, venda_id, lote_id, quantidade, valor_unitario, custo_unitario_snapshot |
| pagamento | id, venda_id, usuario_id, valor, forma PIX/DINHEIRO/CARTAO/BOLETO/TRANSFERENCIA, recebido_em, status RECEBIDO/ESTORNADO, motivo_estorno, chave_idempotencia, payload_hash |
| mov_estoque | id, lote_id, item_venda_id opcional, usuario_id, tipo ENTRADA/SAIDA/PERDA/DEVOLUCAO/AJUSTE, delta_quantidade, motivo, criado_em |

Produto 1:N lote; lote 1:N movimentação e item; venda 1:N item e pagamento; cliente 1:N venda; usuário 1:N venda. Item por lote permite distribuir uma venda entre lotes. Saldo materializado reconciliável com soma dos deltas; nunca negativo. Validade obrigatória para produtos perecíveis: acrescentar produto.perecivel boolean. Não armazenar total pago/status financeiro redundante: derivar dos pagamentos válidos. Documento opcional não é chave primária. Sem hard delete de vendas, lotes ou movimentos. Seed de produto apenas em perfil demo; nenhum usuário com senha padrão.

## Bloco 2 — versão de cliente e leitura financeira

Cliente.version é long com @Version e coluna não nula. A migration
`V1__modelo_fisico_inicial.sql` define `cliente.version` como bigint NOT NULL,
DEFAULT 0 e CHECK version >= 0. Lote.version e Venda.version também são bigint
NOT NULL, DEFAULT 0, CHECK não negativo; o JPA gerencia seus incrementos. Não há
índice isolado de version: o acesso é pela PK. A migration foi criada, mas não
foi aplicada; homologar incrementos, update condicional e rollback em PostgreSQL.

TotalRecebidoProjection é somente leitura: soma de pagamento.valor RECEBIDO,
agrupada por venda_id e restrita aos IDs da página. Não cria tabela, coluna ou
saldo financeiro redundante. A migration cria índices de pagamento por
(venda_id,status) para a agregação e (venda_id,recebido_em,id) para o histórico;
medir ambos e eventual índice parcial com EXPLAIN/dados sintéticos antes de
qualquer ajuste. Não presumir ganho sem plano real.

## Bloco 3 — encapsulamento sem mudança de schema

Os oito tipos @Entity e Registro mantêm os mesmos campos, tipos e annotations
JPA. Acesso por campo preservado: a privacidade dos atributos e os getters não
transformam o mapeamento em acesso por propriedade. Construtores JPA protegidos,
callbacks @PostLoad/@PostPersist/@PreUpdate e Persistable mantidos. Nenhuma
nova coluna, tabela, FK, constraint, índice, alteração de fetch/cascade ou
migration decorre deste bloco.

Saldo de Lote muda somente por movimentar(delta, autor), sem setter de saldo,
custo ou versão. ItemVenda preserva quantidade/preço/custo e vínculos após
construção; Venda calcula total na composição e expõe coleção não modificável.
Pagamento preserva valor original e registra estorno sem sobrescrever dados do
recebimento. MovEstoque é criado completo, com instante do Clock da aplicação
nos timestamps existentes. IDs são definidos na criação (itens usam UUID
pré-alocado); versões de Cliente/Lote/Venda permanecem sob controle do ORM.
Na Fase 2, homologar hidratação de campos privados, dirty checking, cascata de
itens e invocação dos callbacks reais, além dos testes concorrentes já previstos.

## Compatibilidade de persistência — Bloco 4

Stack: Hibernate ORM 7.4.15.Final/Jakarta Persistence 3.2 gerenciados pelo Boot
4.2.0. Fontes de entidades/repositories/projeções e JPQL preservados. A API JPA
3.2 acrescenta atributos de annotations (check/comment/options/secondPrecision)
com defaults neutros; não foram aplicados checks, opções ou precisão novos no
modelo. Mapeamento continua por campo, com IDs, versões, vínculos e locks iguais.
Comparação declarativa e compilação HQL sem conexão não homologam SQL/DDL ou
precisão temporal efetiva do novo ORM: conferir com schema real da Fase 2,
inclusive dirty checking, flush, cascatas, callbacks e concorrência. Este bloco
posterior criou a migration inicial sem executá-la; a validação física segue
pendente.

## Fase 2 — Bloco 2.1: modelo físico PostgreSQL 17

Fonte versionada: `src/main/resources/db/migration/V1__modelo_fisico_inicial.sql`.
Flyway permanece habilitado, `ddl-auto=validate` e `clean-disabled=true`; não
há `create/update`, comandos de limpeza, dados comerciais ou usuário padrão.
Todas as oito entidades e campos herdados de Registro estão descritos abaixo
e refletidos na migration.

### Tipos e campos

| Tabela | Campos próprios além de id/auditoria | Tipos principais e nulabilidade |
|---|---|---|
| usuario | nome, email, senha_hash, perfil, ativo | varchar(120/254/100/20) NOT NULL; boolean NOT NULL |
| cliente | nome, documento, telefone, tipo, ativo, version | varchar(160/30/30/30); tipo e nome NOT NULL; ativo boolean; version bigint NOT NULL DEFAULT 0 |
| produto | sku, nome, descricao, peso_gramas, preco_venda, perecivel, ativo | varchar(64/160/2000), integer opcional, numeric(19,2) NOT NULL, boolean NOT NULL |
| lote | produto_id, codigo, fabricacao, validade, custo_unitario, saldo_atual, version | UUID; varchar(80); date opcionais; numeric(19,2); saldo integer NOT NULL DEFAULT 0; bigint NOT NULL DEFAULT 0 |
| venda | usuario_id, cliente_id, data_venda, canal, status, valor_total, chave_idempotencia, payload_hash, motivo_cancelamento, cancelada_em, cancelada_por, version | UUID; timestamptz(6); varchar(25/20/100/64/500); numeric(19,2); bigint NOT NULL DEFAULT 0 |
| item_venda | venda_id, lote_id, produto_id, quantidade, valor_unitario, custo_unitario_snapshot | UUID; integer NOT NULL; numeric(19,2) NOT NULL |
| pagamento | venda_id, usuario_id, valor, forma, recebido_em, status, motivo_estorno, estornado_em, estornado_por, chave_idempotencia, payload_hash | UUID; numeric(19,2); timestamptz(6); varchar(20/500/100/64); chave/hash NOT NULL |
| mov_estoque | lote_id, item_venda_id, usuario_id, tipo, delta_quantidade, motivo | UUID; item opcional; varchar(20/500); integer NOT NULL |

`Registro` fornece em cada tabela: `id uuid` PK, `created_at` e `updated_at`
como `timestamp(6) with time zone NOT NULL`, e `created_by`/`updated_by uuid`
opcionais. Os instantes são tratados pelo JPA em UTC; validade/fabricação são
`date` sem timezone. PostgreSQL armazena timestamptz como instante e não mantém
o timezone original. A precisão física é de microssegundos; testar round-trip
temporal em F2-26. IDs são atribuídos na aplicação, sem sequence/default.

Enums persistidos como texto: Perfil, TipoCliente, Canal, StatusVenda, Forma,
StatusPagamento e Movimento. StatusFinanceiro é derivado e não tem coluna.
Valores monetários são numeric(19,2); peso/quantidades inteiros PostgreSQL.

### Chaves e integridade

Todas as tabelas têm PK UUID. FKs usam RESTRICT/NO ACTION, sem cascade delete:
auditoria e usuários; lotes→produto; vendas→usuário/cliente; itens→venda e
lote/produto; pagamentos→venda/usuário/estornador; movimentos→lote, item/lote e
usuário. A FK composta `(lote_id, produto_id)` exige que o produto do item seja
o produto efetivo do lote; `(item_venda_id, lote_id)` impede movimento apontar
para item de outro lote. Chaves candidatas `UNIQUE(id, produto_id)` em lote e
`UNIQUE(id, lote_id)` em item suportam essas FKs compostas. Exclusão de registros
com histórico referenciado é recusada.

Unicidades: `uk_usuario_email` em email canônico em minúsculas/sem espaços de
borda; `uk_produto_sku` em SKU canônico maiúsculo/sem espaços; lote por
(produto_id,codigo); venda por (usuario_id,chave_idempotencia); pagamento por
(venda_id,usuario_id,chave_idempotencia). `Pagamento.chaveIdempotencia` e
`payloadHash` passam a NOT NULL em JPA e SQL: todos os fluxos, inclusive o
recebimento inicial, criam ambos. Hash é hexadecimal SHA-256 em minúsculas.

Checks locais: enums válidos; preço de produto, total de venda, item e pagamento
positivos; custos não negativos; peso positivo quando informado; saldo de lote
não negativo; quantidade de item positiva; delta de estoque não zero e com sinal
compatível com entrada/saída/perda/devolução/ajuste; motivos exigidos onde a
regra os exige; fabricação não posterior à validade; versões não negativas;
chaves/hash dentro do formato; estados cancelado/estornado coerentes com seus
campos de auditoria. Não se tentam checks entre linhas para saldo contra soma de
movimentos, soma de recebimentos versus total, cliente obrigatório para prazo
ou último administrador; essas regras permanecem transacionais nos serviços.

### Índices e consultas

Os índices estão no SQL versionado. FKs em uso e autoria possuem índices de
referência; FKs já cobertas pelo prefixo de índice composto não recebem cópia
simples. Índices de aplicação: produto/id em lote para `bloquearProduto` e
busca ordenada; usuário/data, cliente e data em venda para specifications e
listagens; venda/status e venda/recebido_em/id em pagamento para agregação de
totais e histórico; usuário em pagamento/movimento; venda e lote em item;
lote/data/ID e data/ID nas movimentações paginadas, além de item+lote e usuário.
O índice `ix_lote_produto` e o
`ix_venda_usuario` isolados foram substituídos/removidos por índices compostos
mais úteis. `ix_pagamento_venda` simples foi substituído por dois índices
direcionados aos métodos reais do repository. Índices de FKs de auditoria
servem à integridade referencial, não a uma consulta de aplicação atualmente
existente.

Não se cria índice especulativo para validade/saldo, busca textual, partial
index de status ou dashboard. F2-27 deve usar EXPLAIN (ANALYZE, BUFFERS) e dados
sintéticos representativos antes de revisar índices; medições não foram feitas
neste bloco.

### Limites de validação

Build limpo e metadados Hibernate/JPQL foram verificados sem conexão. Não há
execução da migration, validação real de sintaxe pelo servidor PostgreSQL,
Flyway migrate/validate, `ddl-auto=validate`, constraint, FK, índices, SQL,
rollback ou concorrência. O relatório `RELATORIO_FASE_02_BLOCO_01.md` contém
decisões, inventário e evidências incrementais. Essa homologação permanece
obrigatória antes de considerar o schema pronto para integração.

## Fase 2 — Bloco 2.2: bootstrap e validação física

O relatório `RELATORIO_FASE_02_BLOCO_02.md` registra o estado atual da V1 no
PostgreSQL 17 local e a validação por `ddl-auto=validate`. No primeiro usuário,
`created_by` e `updated_by` permanecem NULL, pois ainda não existe operador e
essas colunas herdadas de `Registro` são opcionais; a FK autorreferente de
`usuario` permite essa criação. O bootstrap não inventa um autor, não cria
usuário padrão e usa lock transacional PostgreSQL antes de verificar/criar o
primeiro ADMIN. Não se estendem as conclusões do startup à concorrência geral,
rollback ou integridade de todos os fluxos.

## Homologação física e JPA — Bloco 2.3A

Em banco PostgreSQL 17 descartável, os testes confirmam Flyway/restart/drift,
constraints existentes, as 28 FKs (incluindo compostas), hydration dos oito
tipos persistentes, enum textual, valores monetários/temporais e snapshots,
callbacks de `Registro`, `Persistable`, dirty checking, versão de Cliente e
cascata de `Venda.itens` sem deleção histórica. Nenhuma coluna, constraint,
relacionamento, cascade ou migration foi alterada nesta etapa. Os testes não
homologam concorrência avançada, locks sob carga ou consultas/desempenho; ver
`RELATORIO_FASE_02_BLOCO_03A.md`.

## Evidência de persistência — Bloco 2.3C

Os cenários deste bloco exercitam rollback após flush e erro no commit,
reconciliação entre saldo de lote e ledger, agregações que usam snapshots e
round-trip de `numeric(19,2)`, `Instant` e `LocalDate` em PostgreSQL 17. Eles não
alteram o modelo físico nem a migration V1. A extensão da validação quantitativa
de consultas e planos pertence ao Bloco 2.4.

## Homologação final — Bloco 2.4

V1 e todos os mapeamentos preservados. Foram avaliados 31 índices explícitos,
incluindo 16 de auditoria, com planos/repetições até 50 mil vendas; nenhum
índice foi criado/removido sem evidência. Tamanhos e avaliação individual estão
na consolidação final de RELATORIO_FASE_02_BLOCO_04.md. Restore 17.12 preservou
conteúdo completo, UUID/versões/auditoria/snapshots, 8 PK, 28 FK, 35 CHECK,
7 UNIQUE, índices e histórico Flyway. Conciliação de estoque/ledger, finanças
e dashboard e nova operação comercial após recuperação passaram. Não houve
migration adicional ou relaxamento de constraints.

## Fase 04 — Bloco 04.1A: V2 de sessões

`V2__sessoes_e_refresh_tokens.sql` acrescenta `sessao` (UUID/família, usuário,
teto absoluto, última atividade, revogação e geração) e `refresh_token`
(sessão, SHA-256 único, geração e consumo). Ambas usam os campos de Registro.
FKs restritivas, unicidade sessão/geração, checks temporais/digest e índices por
usuário/expiração protegem a persistência. V1 preservada integralmente. Nenhum
refresh bruto, IP, User-Agent ou identidade de empresa é armazenado. O histórico
de tokens consumidos é conservado; não foi introduzida rotina de expurgo.
Homologação real da V2 permanece pendente do gate PostgreSQL 17 do 04.1A.

## Fase 04 — Bloco 04.2A: modelo vigente a partir da V3

`empresa` contém UUID, nome, ativo e auditoria. Usuário, cliente, produto,
lote, venda, item, pagamento, movimento, sessão e refresh exigem `empresa_id`.
A PK UUID permanece global. FKs compostas incluem a empresa, inclusive nos
atores de auditoria, estornos e cancelamentos, e nos pares lote/produto e
item/lote. SKU é único por empresa. Email de autenticação e digest de refresh
continuam globalmente únicos. Unicidades de lote e idempotência passam a
incluir a empresa. Índices iniciados por empresa apoiam consultas paginadas,
agregações e a busca de administradores ativos.

V1 e V2 são preservadas. A V3 vincula os registros legados à empresa
`00000000-0000-4000-8000-000000000001`, chamada `Empresa inicial`.
Preserva IDs, auditoria original, versões, valores, saldos, hashes e sessões.
Em banco vazio, o bootstrap cria a empresa reservada com o nome configurado.
A migração é transacional e valida as novas FKs no PostgreSQL.

## Fase 04 — Bloco 04.3A — V4 de operações comerciais

`operacao_comercial` registra empresa, usuário, tipo, alvos aplicáveis, chave,
hash, intenção versionada e snapshot de conclusão. A unicidade com
`NULLS NOT DISTINCT` contempla operações sem alvo e inclui a empresa e o
usuário. FKs compostas garantem integridade no escopo da empresa. Uma conclusão
de estoque tem vínculo único com o movimento original do mesmo operador e
empresa. Os nomes do operador no momento do evento são gravados em venda,
pagamento e movimento, inclusive para cancelamentos e estornos. Os novos
campos nominais ficam nulos nos registros anteriores à V4.

## Fase 04 — Bloco 04.4A — V5 de contas públicas

`empresa.ativacao_pendente` começa como `false` no legado e é `true` no
cadastro público, com `ativo = false`. O banco impede os dois indicadores
verdadeiros ao mesmo tempo. A V5 mantém a chave única global do email.

`recuperacao_senha` contém a referência composta à empresa e ao usuário,
SHA-256 hexadecimal e instante de expiração. Há somente um registro por
usuário e empresa, com digest globalmente único. A próxima emissão substitui
o digest e a expiração. Uma redefinição bem-sucedida remove o registro.
Tokens expirados são inutilizáveis e a próxima emissão sobrescreve o registro.

## Fase 04 — Bloco 04.4A — V6 de cadastro PF e PJ

`usuario.cpf` guarda 11 dígitos e `usuario.telefone` guarda 10 ou 11 dígitos
nacionais, ambos como strings. `empresa` contém `razao_social`, `cnpj` e os
campos do endereço cadastral único. CPF e CNPJ têm chaves únicas globais.
O CNPJ canônico tem 14 caracteres em maiúsculas, com dígitos nas duas
posições finais. CEP e UF também são armazenados como strings normalizadas.

Os novos campos ficam nulos no legado, inclusive nos cadastros feitos com
a V5. O modelo de usuário secundário continua sem exigência de dados do
responsável. A condição PJ decorre da presença de razão social e CNPJ.
As chaves do tenant permanecem independentes dos documentos cadastrais.

## Fase 05 — Bloco 05.1 — assinatura e auditoria administrativa

A V7 cria `assinatura`, com UUID próprio, FK única e obrigatória para
`empresa` com exclusão restrita, e versão ORM. Modalidades são COMERCIAL,
VIP e INTERNA. Situações persistidas são PENDENTE_PAGAMENTO, ATIVA,
INADIMPLENTE, CANCELADA e SEM_COBERTURA. Cobertura paga, carência, vigência
gratuita, cancelamento, término efetivo, última fatura válida e referências
Stripe são campos distintos. Customer e Subscription têm unicidade quando
preenchidos. A tabela `tentativa_checkout` reserva a correlação e limita a
uma intenção aberta ou incerta por assinatura.

A V7 mantém as empresas e os registros existentes. A empresa inicial
reservada, de UUID terminado em `0001`, recebe INTERNA e as demais recebem
COMERCIAL/PENDENTE_PAGAMENTO, preservando atividade administrativa e
pendência. A migração deixa vazios os campos financeiros e referências
Stripe. A geração de acesso da assinatura e o escopo da sessão permitem
invalidar sessões sem alterar usuários ou dados comerciais.

A V8 acrescenta SUPER_ADMIN, reserva de emails normalizados, proteção de
identidades permanentes e `auditoria_administrativa`. A auditoria contém ator
ou origem sistêmica, tenant, operação, motivo, momento, resultado aplicado e
estado anterior/posterior de modalidade, situação e vigência. Há unicidade
de chave de idempotência por empresa para mutações solicitadas. Os limites de
exclusão preservam vínculos e histórico.

## Fase 05 — Bloco 05.2 — estado canônico e registro de eventos

A V9 acrescenta o modo Stripe, a indicação de término remoto, a data da
próxima consulta e uma revisão local em `assinatura`. A revisão protege
contra aplicação de leituras concorrentes fora de ordem. O ID de assinatura
corrente fica em `assinatura`. O histórico permanece nas tentativas de
Checkout, com unicidade para a referência da assinatura Stripe.

`tentativa_checkout` ganha início, ambiente, preço e reserva temporária
de execução. A V7 mantém o índice parcial de uma tentativa em andamento por
assinatura. Tentativas legadas permanecem preservadas. `evento_stripe` tem
chave primária por modo e ID de evento. O registro conserva somente o tipo,
referência externa do objeto, momentos operacionais, número de tentativas e
reserva. Corpo do evento, URLs hospedadas, dados de cartão e credenciais
ficam fora do armazenamento.

## Fase 06 — Bloco 06.4B — V11 jurídica

`documento_juridico` tem versões imutáveis por tipo, com estado, texto UTF-8, SHA-256 verificado no banco e vigência UTC. A V11 cria as estruturas sem carga de conteúdo. Uma publicação acrescenta nova linha versionada. `manifestacao_juridica` registra autoria da empresa, aceite contratual ou ciência, referência composta à versão e, na contratação, tentativa e oferta aplicáveis. Chaves compostas garantem a pertença do usuário, da assinatura e da tentativa. A unicidade por empresa, tentativa e tipo, inclusive para tentativa nula no cadastro, evita duplicação. Ambas as tabelas têm proteção contra alteração e exclusão por linha.
