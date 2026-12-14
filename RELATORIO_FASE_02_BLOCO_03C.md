# Fase 2 — Bloco 2.3C: rollback, consultas e integridade financeira

## Estado incremental

Escopo autorizado: complementar lacunas pontuais do Bloco 2.3B e validar F2-20,
F2-21, F2-22, F2-25 e F2-26 com PostgreSQL descartável. Não iniciar Bloco 2.4.
Migration V1, banco e volume persistentes de desenvolvimento devem permanecer
inalterados. Este relatório será atualizado por etapa.

### Referência inicial

- Documentação obrigatória lida antes da implementação; inventário do código e
  testes PostgreSQL em andamento.
- `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 368 testes,
  0 falhas, 0 erros e 0 ignorados; 15,874 s, JDK 21.0.7 / Boot 4.2.0.
- `./mvnw -o -B -ntp -Dtest='Postgres*IT' test`: **BUILD SUCCESS**, 41 testes
  PostgreSQL, 0 falhas, 0 erros e 0 ignorados; 27,870 s; PostgreSQL 17.12.
  Flyway validou/aplicou V1 na base efêmera e Hibernate iniciou com validate.
- Testcontainers usou Docker Engine 29.8.0, banco `bwserp_it`, tmpfs e porta
  dinâmica. V1 aplicada sem alteração; recursos removidos pelo Testcontainers.
- OpenAPI inicial: 19 caminhos/25 operações, SHA-256 de referência
  `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
- Nenhuma alteração de fonte, teste, especificação ou migration realizada até
  este ponto.

## Plano de validação

1. Executar os dois gates iniciais e conferir XML Surefire/infraestrutura.
2. Inspecionar fluxos comerciais, repositórios, consultas, fixtures e suporte
   Testcontainers; classificar limites reais da matriz F2-10–19.
3. Acrescentar testes com serviços/proxies reais, conexões independentes e
   falhas controladas exclusivamente em infraestrutura descartável.
4. Validar rollback, consultas/paginação, agregações, dinheiro e datas; corrigir
   somente defeitos reproduzidos.
5. Executar gates finais, repetir cenários concorrentes em três processos,
   comparar OpenAPI e confirmar limpeza/preservação do banco de desenvolvimento.

## Resultados por etapa

*Gates de referência registrados. Nenhuma solução de produção foi alterada.*

### Incremento funcional e gates focados

- `PostgresConcurrencyIT`: 32 testes aprovados (9 interações complementares: entrada/venda, ajuste/venda, ajuste/perda, devolução/venda, preço/venda, atividade/movimentação, corrida de criação de lote, revalidação de administrador e chave de pagamento isolada por venda). Os cenários concorrentes usam coordenação explícita e contextos/conexões independentes.
- `PostgresHttpPersistenceIT`: 2 testes aprovados. Concorrência HTTP de atualização de cliente comprovou uma resposta 200 e uma 409 contra lock mantido por conexão PostgreSQL separada, com versão final 1. Falha SQL real foi traduzida a 500 seguro com `eventId`, sem marcador sensível no corpo, seguida de nova transação bem-sucedida.
- `PostgresRollbackAndFinancialIT`: 6 testes aprovados. Cobrem rollback de venda multiproduto, falhas em recebimento parcial e pagamento inicial, cancelamento/estorno, trigger de constraint diferida no commit, consultas, agregações e round-trip monetário/temporal. Falhas controladas usam triggers sintéticos removidos ao fim do cenário; V1 permanece inalterada.
- Estado persistido foi verificado após falhas com SQL/conexão fora do contexto original: ausência de venda, itens, pagamentos e movimentos residuais; saldo materializado igual à soma do ledger. Métricas usam valores calculados independentemente para vendas pagas, parciais, sem recebimento, canceladas e estornadas.
- Uma falha inicial de limpeza ocorreu porque o novo cenário entrada/venda introduziu lote que a fixture não registrava. A fixture foi corrigida para rastrear o lote; não foi defeito de produção. A tentativa de testes sem permissão no sandbox não acessou Docker (`Operation not permitted`); repetida com acesso autorizado ao socket, a suíte `PostgresRollbackAndFinancialIT` passou (6/6) em PostgreSQL 17.12 descartável.
- Etapas concluídas: suíte integrada focada, três repetições independentes, cenários F2-22/25/26, gates completos, comparação OpenAPI e consolidação da matriz/documentos.

### Repetições independentes de concorrência — concluídas

Antes da inclusão final do cruzamento ajuste/venda, três invocações Maven
separadas de
`./mvnw -o -B -ntp -Dtest='PostgresConcurrencyIT,PostgresHttpPersistenceIT' test`
passaram. Cada processo executou 33 testes (31 de concorrência e 2 HTTP):
99/99 execuções, 0 falhas, 0 erros e 0 ignorados. Depois da inclusão, três
processos independentes de `PostgresConcurrencyIT` executaram 32 testes cada:
96/96 aprovações, cobrindo também ajuste/venda. Não foram observados timeouts
ou instabilidade nestas repetições. Houve uma reprodução anterior de timeout no teste HTTP por
critério incompleto de observação da fila de locks; o observador foi ajustado
para confirmar a requisição que aguarda o lock inicial e duas atualizações
concorrentes no estado de espera PostgreSQL. As execuções finais passaram.

### Ampliação de consultas e finanças

`PostgresRollbackAndFinancialIT` agora também cobre busca literal independente
por `%`, `_` e `!`, contagem e página, resultados vazios, filtros combinados de
venda e visibilidade do ADMIN versus somente as vendas do VENDEDOR. O usuário
sintético é apagado após vendas e lotes para respeitar FKs de auditoria; nenhuma
restrição foi contornada. A reconciliação financeira inclui venda confirmada
sem recebimentos (status PENDENTE), com total esperado do período de R$ 100,00,
custo snapshot de R$ 25,00, lucro bruto de R$ 75,00, recebimentos elegíveis de
R$ 20,00 e saldo atual a receber de R$ 65,00. Dashboard e listagem foram
comparados aos mesmos valores de fixture independente.

A suíte focada desta classe passou 6/6 após a ampliação. Em uma execução
intermediária, a limpeza tentou apagar o VENDEDOR antes de lotes que o
referenciavam em `updated_by`; a falha evidenciou ordem incorreta apenas da
fixture. Após ordenar a remoção dependente (vendas, lotes, usuário, produtos),
o gate passou, sem alteração de schema ou produto.

### Gates finais — concluídos

`./mvnw -o -B -ntp clean verify` passou com 368 testes isolados; o gate
`./mvnw -o -B -ntp -Dtest='Postgres*IT' test` passou com 58 testes PostgreSQL.

### Complemento F2-13 — ajuste versus venda

Na revisão da lista de interações expressamente pedidas, identifiquei que o
cenário ajuste/perda estava presente, mas ajuste/venda ainda não. Adicionado
`ajusteConcorrenteComVendaConservaSaldoELedger`: ajuste de −2 e venda de 6
concorrentes sobre saldo inicial 10, sincronizados com lock de produto e
operações independentes. A asserção verifica saldo final 2, ledger 2 e presença
de um único movimento de cada tipo. A primeira execução PostgreSQL passou
(32/32 na classe); as três repetições independentes passaram, assim como os
gates limpos finais (368 isolados e 58 PostgreSQL).

## Resumo executivo e parecer

Bloco 2.3C executado com PostgreSQL 17.12 descartável via Testcontainers. Os
novos testes exercitam interações concorrentes faltantes, rollback em falhas
reais de persistência/commit, consultas das camadas repository/service,
reconciliação financeira e precisão monetária/temporal. Não foi encontrado
 defeito de produção que exigisse correção; as falhas intermediárias foram
limitações de acesso ao socket Docker no sandbox ou defeitos de setup/limpeza
de fixtures, corrigidos nos testes. Produção, V1, contratos REST e OpenAPI
permanecem inalterados.

Parecer: **BLOCO 2.3C CONCLUÍDO NO ESCOPO DOS CENÁRIOS EXECUTADOS**, sem afirmar
prova universal de concorrência nem completar os critérios reservados ao Bloco
2.4. F2-23, F2-24, F2-27, F2-28 integral e F2-29 permanecem pendentes.

## Soluções e evidências por grupo

### Complementos F2-10 a F2-19

- `PostgresConcurrencyIT` foi ampliado de 23 para 32 testes. As interações
  complementares de F2-13 cobrem entrada/venda, ajuste/venda, ajuste/perda,
  devolução de cancelamento/venda, preço/venda, atividade/movimentação,
  concorrência na criação do mesmo código de lote com datas iguais e divergentes.
  Foram preservados cenários anteriores; o novo cruzamento ajuste/venda termina
  com saldo e ledger iguais a 2 após saldo inicial 10, ajuste −2 e venda 6.
- F2-10: `PostgresHttpPersistenceIT` mantém uma transação/connection bloqueando
  o cliente e envia duas requisições PATCH HTTP independentes com a mesma versão.
  PostgreSQL mostra as requisições aguardando; resultado 200/409, versão 1 e
  estado do vencedor verificado após encerramento.
- F2-17: tentativas concorrentes de rebaixar administradores e revalidação do
  papel/atividade corrente exercitadas; ao menos um ADMIN ativo permanece.
- F2-19: mesma chave de idempotência de pagamento em vendas distintas mantém
  escopos independentes. `PostgresConcurrencyIT` também preserva os testes de
  idempotência/recovery preexistentes.
- Os cenários concorrentes usam transações e conexões separadas, serviços reais,
  latches/barreiras e observação de waits PostgreSQL; têm timeouts e verificam
  exceções e estado final em contexto novo. Não usam `Thread.sleep` como
  sincronização, nem desativam locks/constraints.
- Três processos Maven independentes executaram os 32 testes da classe:
  **96/96 aprovações**, sem falha, erro, teste ignorado ou timeout. Os dois
  testes HTTP também passaram três vezes durante as repetições anteriores da
  combinação de classes (6 execuções aprovadas). Não se infere ausência geral
  de deadlocks ou comportamento fora das combinações exercitadas.

### F2-20 — rollback e atomicidade

`PostgresRollbackAndFinancialIT` injeta falhas exclusivamente no banco de teste
por triggers temporários: falha no segundo movimento de uma venda com dois
produtos, após a primeira saída; falha no insert de pagamento inicial depois
dos efeitos da venda; falha no recebimento; falha em devolução de cancelamento;
falha ao atualizar pagamento para estornado; e constraint trigger diferida que
falha ao encerrar a transação, depois de flush. Os objetos de teste são removidos
em `finally`; nenhuma alteração foi adicionada à aplicação ou à V1.

Após cada falha, consultas independentes verificam que não há venda/item/
pagamento/movimento indevido, que saldo anterior foi restaurado e que a soma do
ledger concilia. Repetir a mesma chave após rollback cria uma venda única; nova
repetição após commit retorna o original sem segunda baixa. Após o trigger de
commit, a transação seguinte persiste normalmente. Asserções cobrem também
cancelamento bloqueado quando há pagamento recebido e sucesso após estorno.

### F2-21 — flush/commit e tradução de erros

O teste HTTP real de venda provoca erro SQL sintético durante persistência e
observa HTTP 500, ProblemDetail com código genérico e `eventId`, sem mensagem do
trigger, SQLState ou nome de tabela na resposta. O estado não persiste e a
mesma operação funciona numa transação seguinte. A corrida de versões de
Cliente exercitada por HTTP real produz 409; os testes prévios de constraints
PostgreSQL seguem cobrindo UNIQUE/CHECK/FK e as traduções isoladas existentes.
Não houve alteração da classificação existente. A cadeia de logging JDBC
completa sob constraints reais permanece F2-28 e não é declarada sigilosa por
estes testes.

### F2-22 — consultas, filtros e paginação

Consultas reais de Produto, Cliente, Lote, Saldo, estoque baixo, alertas de
vencimento/vencidos, histórico de movimentos, listagem e detalhe de venda foram
exercitadas usando repositories/specifications e serviços reais. Incluem
filtros de período/canal/status/cliente, paginação/total, vazio, busca literal
por `%`, `_`, `!`, combinações e propriedade: ADMIN vê a página de ambos os
operadores e VENDEDOR somente a própria venda. O histórico de pagamentos foi
conferido no detalhe e o resumo de listagem confrontado nas métricas.

As verificações são funcionais e não medem quantidade de statements, planos,
latência ou índices. Esses itens são F2-23/24/27.

### F2-25 — reconciliação financeira

Fixture sintética calculada independentemente: uma venda parcial de R$ 40,00
com R$ 15,00 recebidos em data posterior; cancelada antes de recebimento; venda
com R$ 20,00 recebidos e depois estornados; venda paga de R$ 20,00; venda
confirmada sem recebimentos de R$ 20,00. No período de venda de 10/05/2026 os
valores observados e esperados coincidem: faturamento elegível **R$ 100,00**,
custo histórico **R$ 25,00**, lucro bruto **R$ 75,00**, recebimentos elegíveis
no período **R$ 20,00**, saldo atual a receber **R$ 65,00**. O parcial mostra
R$ 15,00 pagos, R$ 25,00 pendentes e status PARCIAL; venda sem recebimento
mostra R$ 0,00, R$ 20,00 e PENDENTE; estornado continua no histórico como
ESTORNADO sem compor o recebido atual. Dashboard, listagem e detalhe
conciliam. Custo e preço são snapshots, independentes de alterações futuras do
cadastro; os testes de persistência anteriores complementam a comprovação.

### F2-26 — precisão monetária e temporal

O round-trip PostgreSQL confirma máximo `numeric(19,2)`
`99999999999999999.99`, custo e preço com duas casas, timestamp UTC com
microssegundos (`2026-05-10T15:30:00.123456Z`) e `LocalDate` de validade.
Escala monetária extra é rejeitada pela aplicação; criação acima do limite e
venda cuja multiplicação quantidade × preço estoura o limite são rejeitadas
sem persistir venda ou reduzir saldo. Fixture também confirma datas de
fabricação/validade. PostgreSQL armazena timestamps com resolução de
microssegundos; não foram alteradas regras de negócio, timezone ou arredondamento.

## Gates finais e comparação

- `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 368 testes isolados,
  0 falhas, 0 erros, 0 ignorados. Executado novamente após a última alteração
  concorrente.
- `./mvnw -o -B -ntp -Dtest='Postgres*IT' test`: **BUILD SUCCESS**, 58 testes
  PostgreSQL, 0 falhas, 0 erros e 0 ignorados, após a última adição.
- Total final dos gates: **426 execuções distintas** (368 isoladas + 58 IT),
  sem contabilizar repetições de estabilidade.
- OpenAPI antes/depois idêntico: 19 caminhos, 25 operações, SHA-256
  `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
  Nenhuma diferença intencional ou regressão: não houve alteração de API.
- Nenhum teste removido, desativado ou ignorado. Não houve dependência adicionada.
- Migration V1 preservada, nenhuma migration criada ou alterada; fontes de
  produção sem mudanças. A inspeção somente leitura mostrou container de
  desenvolvimento `bwserp-postgres` parado e volume `bwserp-postgres-data`
  presente no caminho Docker esperado; nenhum foi conectado, iniciado, montado
  ou removido. Testcontainers/Ryuk removeu os containers `postgres:17` e auxiliares;
  `docker ps -a` não mostrou containers descartáveis remanescentes.

## Arquivos

- Criados: `src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresRollbackAndFinancialIT.java` e `PostgresHttpPersistenceIT.java`.
- Modificado: `src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresConcurrencyIT.java`.
- Documentação criada: `RELATORIO_FASE_02_BLOCO_03C.md`.
- Documentação atualizada: `IMPLEMENTATION_REPORT.md`, `README.md`, `DATA_MODEL.md`,
  `BUSINESS_RULES.md`, `ACCEPTANCE_CRITERIA.md` e `IMPLEMENTATION_PLAN.md`.
- Sem arquivos removidos; sem mudanças em API_CONTRACT, código de produção,
  configurações, dependências, schema ou migration porque não houve alteração
  de contrato/modelo nem defeito de produto reproduzido.

## Matriz consolidada F2-01–F2-29

| Cenário | Situação após este bloco | Limite / próximo passo |
|---|---|---|
| F2-01 Inicialização integral | Concluído no escopo | Startup HTTP, Flyway, schema, auth e health registrados no Bloco 2.2; não equivale a produção. |
| F2-02 Flyway/schema | Concluído no escopo | Banco vazio, restart, histórico/drift/validate no 2.3A; V1 preservada. |
| F2-03 Constraints | Concluído no escopo | Constraints físicas e tentativas SQL no 2.3A; logging end-to-end continua F2-28. |
| F2-04 Integridade referencial | Concluído no escopo | FKs físicas, inclusive compostas e deleção restrita, no 2.3A. |
| F2-05 Bootstrap admin | Concluído no escopo | Bootstrap/restart/concorrência cobertos nos blocos 2.2 e 2.3A; preservado. |
| F2-06 Hidratação JPA | Concluído no escopo | Oito entidades, relações, tipos e DTOs no 2.3A. |
| F2-07 Persistable/callbacks | Concluído no escopo | Callbacks/auditoria no 2.3A. |
| F2-08 Dirty checking | Concluído no escopo | Commit/rollback e versão no 2.3A; concorrência estendida F2-10. |
| F2-09 Cascatas | Concluído no escopo | Persistência histórica sem cascata destrutiva no 2.3A. |
| F2-10 Versão otimista Cliente | Concluído no escopo exercitado | HTTP real 200/409 concorrente, vencedor e versão final; não é prova formal de todos interleavings. |
| F2-11 Locks pessimistas | Concluído nos pontos testados | Retenção, contenção, liberação e MANDATORY nos cenários descritos em 2.3B/2.3C. |
| F2-12 Vendas concorrentes | Concluído nos mínimos solicitados | 10 unidades/duas vendas de 8 e estoque suficiente, ledger conciliado em 2.3B. |
| F2-13 Movimentações estoque | Concluído nas interações prioritárias | Cruzamentos requeridos e saldo/ledger cobertos; não se afirma ausência universal de deadlock. |
| F2-14 FEFO | Concluído nas condições exercitadas | Validade inclusiva, desempate, lote sem validade, espera/virada de data e inativação em 2.3B. |
| F2-15 Pagamentos concorrentes | Concluído nos cenários especificados | Limite 70+70 sobre 100, parcelas permitidas e anônima em 2.3B. |
| F2-16 Receber/estornar/cancelar | Concluído nas interações exercitadas | Concorrências e rollback/history conforme relatórios 2.3B/2.3C. |
| F2-17 Último ADMIN | Concluído no cenário exercitado | Rebaixamento cruzado, revalidação de operador e ADMIN remanescente. |
| F2-18 Idempotência venda | Concluído nos escopos/corridas testados | Repetição, payload divergente e recuperação UNIQUE real em 2.3B/2.3C. |
| F2-19 Idempotência pagamento | Concluído nos escopos/corridas testados | Mesmo escopo, recuperação, estorno/cancelamento e independência entre vendas. |
| F2-20 Rollback atômico | Concluído nos pontos de falha testados | Venda multiproduto, pagamentos, cancelamento, estorno, flush e commit diferido. |
| F2-21 Flush/commit e erros | Concluído nos cenários testados | 500 seguro/eventId e 409 concorrente HTTP; casos físicos de constraint do 2.3A. |
| F2-22 Consultas/paginação | Concluído nos filtros testados | Repositories/specifications, curingas literais, filtros, visibilidade e alertas; sem medição SQL. |
| F2-23 Contagem SQL lista vendas | Pendente | Bloco 2.4: capturar contagem real e crescimento por página/cache. |
| F2-24 EAGER/N+1 restante | Pendente | Bloco 2.4: medir SQL/cardinalidade antes de qualquer mudança fetch. |
| F2-25 Agregações financeiras | Concluído no conjunto sintético | Esperados independentes, venda/cash dates, snapshots, dashboard/lista/detalhe reconciliados. |
| F2-26 Precisão/tempo | Concluído nos limites exercitados | numeric máximo/escala/overflow, UTC microssegundos e LocalDate; demais limites operacionais podem ser ampliados. |
| F2-27 Planos e índices | Pendente | Bloco 2.4: EXPLAIN ANALYZE/BUFFERS com dados representativos. |
| F2-28 Logging JDBC/autenticação integral | Parcial | HTTP 500 e eventId validados; captura de toda a cadeia sob violações reais obrigatória no 2.4. |
| F2-29 Backup/restart recuperação | Parcial | Reinício da aplicação/Flyway já coberto; backup/restore e reconciliação integral pendentes. |

## Limitações e pendências

- Cenários concorrentes finitos não estabelecem garantia matemática contra todo
  deadlock ou sequência externa possível.
- F2-23, F2-24 e F2-27 dependem de estatísticas SQL, cardinalidade e plano de
  execução; não se tirou conclusão de desempenho ou se propôs índice especulativo.
- F2-28 precisa capturar os loggers do Hibernate, driver, batch, datasource e
  handler em falhas reais de UNIQUE/CHECK/FK/optimistic, verificando ausência
  de dados sensíveis; testes sintéticos HTTP não substituem esse gate.
- F2-29 requer ensaio isolado de backup e restore. Não foi feito neste bloco.
- Cenários avançados do Bloco 2.4 continuam pendentes; nenhum PostgreSQL de
  desenvolvimento foi usado. Não iniciar o Bloco 2.4 automaticamente.

### Encerramento dos gates

- `clean verify` final: **BUILD SUCCESS**, 368 testes isolados, zero falhas,
  erros ou ignorados.
- Gate PostgreSQL final: **BUILD SUCCESS**, 58/58, sem falhas, erros ou
  ignorados.
- OpenAPI final SHA-256: idêntico à referência inicial
  `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
- Migration V1: preservada.

### Snapshots posteriores e agregações — verificação adicional

Após o cálculo independente dos indicadores, o teste altera o preço cadastrado do
produto de R$ 20,00 para R$ 99,00 e cria um lote posterior com custo R$ 11,00
(após venda com custo histórico R$ 5,00). A venda anterior ainda retorna preço
unitário snapshot R$ 20,00 e custo snapshot R$ 5,00; faturamento histórico do
período permanece R$ 100,00. `PostgresRollbackAndFinancialIT` passou 6/6 após
esta extensão.
