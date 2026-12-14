# Fase 2 — Bloco 2.3B: concorrência, locks e idempotência PostgreSQL

## Resumo executivo

Bloco 2.3B validou concorrência dos fluxos comerciais usando PostgreSQL 17.12
descartável via Testcontainers, conexões e transações independentes e serviços
Spring reais. Foram adicionados 23 testes de integração concorrente; os 18
testes PostgreSQL anteriores foram preservados. Os gates finais foram aprovados:
368 testes isolados e 41 PostgreSQL, sem falhas, erros ou ignorados.

Foi corrigido um defeito de autorização sob corrida em `UsuarioService.editar`:
depois de bloquear todos os usuários, o método não revalidava o perfil e a
atividade atuais do operador. Agora a verificação ocorre sob o mesmo conjunto
ordenado de locks antes da mutação. O cenário concorrente demonstra que um
operador invalidado pelo vencedor não consegue realizar a segunda alteração.

Não houve mudança de schema, migration, contratos REST ou OpenAPI. A revisão
do SHA-256 do OpenAPI permaneceu idêntica ao contrato homologado. O parecer é
favorável ao recorte exercitado. F2-13 permanece parcial e os limites pontuais
dos demais cenários estão registrados na matriz abaixo; isso não representa
prova universal de ausência de deadlocks nem conclusão de toda a matriz Fase 2.

## Escopo, método e isolamento

Escopo exclusivo: cenários F2-10 a F2-19. A suíte usa exclusivamente o
`PostgresIntegrationTestSupport`/Testcontainers, imagem `postgres:17` (versão
observada 17.12), database `bwserp_it`, credenciais sintéticas, porta dinâmica
e `/var/lib/postgresql/data` em tmpfs. Flyway aplica a V1 e Hibernate fica em
`ddl-auto=validate`. A infraestrutura não conecta ao banco de desenvolvimento.
Ryuk/Testcontainers remove os containers de teste ao encerrar cada JVM.

Os workers usam threads e transações independentes; operações concorrentes são
sincronizadas com latches/barreiras e limites de 20 segundos. A contenção é
confirmada consultando `pg_stat_activity`/`pg_blocking_pids`, não inferida por
ordem sequencial nem por `Thread.sleep`. Cada tarefa captura sua exceção e o
estado final é consultado depois do commit/rollback. Executores são encerrados
em `finally`. O `Clock` controlável existe somente no contexto de
`PostgresConcurrencyIT` e permite avançar a data de negócio enquanto workers
estão bloqueados.

Dois testes de recuperação UNIQUE usam escrita SQL sintética parametrizada na
conexão concorrente para criar a condição precisa: a consulta da aplicação já
ocorreu, mas a inserção colide com uma linha não visível antes do commit. Os
locks e transações comerciais da aplicação permanecem habilitados. Os cenários
comprovam recuperação em nova transação e ausência de efeitos duplicados.

## Alinhamento Testcontainers

A dependência anterior `org.testcontainers:postgresql:1.20.4` misturava a linha
1.x do módulo com o Core 2.0.5 gerenciado pelo BOM Spring Boot 4.2.0. A
coordenada da linha atual é `org.testcontainers:testcontainers-postgresql`;
`2.0.5` foi resolvida pelo Maven e o teste iniciou efetivamente com Core 2.0.5,
módulo Postgres 2.0.5 e PostgreSQL 17.12. A versão do módulo não foi fixada
separadamente, permanecendo gerenciada pelo BOM. A classe/import passou para
`org.testcontainers.postgresql.PostgreSQLContainer`.

Referência oficial: [Testcontainers Java — PostgreSQL module](https://java.testcontainers.org/modules/databases/postgres/).
Após o alinhamento, os 18 testes `Postgres*IT` existentes passaram: 18 testes,
0 falhas, 0 erros e 0 ignorados.

## Evidências de concorrência e resultados

`PostgresConcurrencyIT` contém 23 testes. Os principais resultados observados:

- Cliente: duas transações com versões iguais, dois backend PIDs distintos,
  exatamente um commit e uma falha otimista; versão final incrementada uma vez,
  dados do vencedor preservados. Versão velha não altera dados; PATCH sem
  mudança efetiva não incrementa versão. `SegurancaMvcTest` verifica HTTP 409
  e resposta sem detalhe interno separadamente.
- Locks: PostgreSQL observou workers aguardando `FOR UPDATE`; operação posterior
  viu o novo preço depois do commit. `MANDATORY` falhou fora de transação,
  proxies Spring foram verificados e rollback restaurou o preço anterior e
  liberou o registro para uma edição posterior.
- Venda concorrente: estoque 10, vendedores distintos, 8 unidades cada e chaves
  diferentes: uma venda confirmada, uma `ESTOQUE_INSUFICIENTE`, saldo final 2,
  ledger conciliado em 2, sem registro parcial da rejeitada. Com estoque 20,
  ambas concluíram e saldo/ledger terminaram em 4.
- Produtos múltiplos: duas vendas concorrentes informando produtos em ordens
  opostas concluíram sem deadlock observado; saldos e movimentos conciliados.
  Entrada concorrente do mesmo código com custo divergente resultou em um lote,
  um movimento e uma rejeição `LOTE_DIVERGENTE`. Perda versus venda preservou
  saldo não negativo e ledger conciliado.
- FEFO: validade do dia inclusiva, lote vencido não consumido, empate
  determinístico por UUID e lote sem validade posicionado após os lotes datados.
  Com o clock avançado durante a espera do lock, ambos
  os workers rejeitaram lote que expirou; produto inativado durante a espera
  também foi rejeitado sem venda/baixa.
- Pagamento: venda de R$ 100,00 e duas tentativas de R$ 70,00: uma aceita e uma
  `PAGAMENTO_EXCEDENTE`, recebidos R$ 70,00. Recebimentos concorrentes permitidos
  de R$ 40,00 e R$ 50,00 persistiram ambos, total R$ 90,00. Na venda anônima
  com pagamento integral anterior estornado, dois novos pagamentos integrais
  concorrentes resultaram em uma quitação aceita e uma rejeição excedente; não
  houve pagamento parcial nem lançamento residual da rejeição.
- Eventos financeiros: recebimento contra cancelamento, recebimento contra
  estorno, dois estornos, dois cancelamentos e estorno contra cancelamento
  preservaram resultados válidos segundo a ordem observada dos locks. Não houve
  pagamento em venda cancelada, estorno duplicado ou devolução duplicada.
- Administradores: dois administradores tentaram desativar um ao outro; após
  ordenação/lock global, uma mutação venceu e o outro operador, já inativo,
  recebeu `ACESSO_NEGADO`; permaneceu pelo menos um ADMIN ativo.
- Idempotência: repetição concorrente com mesma chave/payload retornou os IDs
  originais sem nova baixa ou recebimento; payload divergente foi rejeitado,
  escopos de operadores distintos permaneceram independentes, e pagamentos
  repetidos após estorno/cancelamento retornaram o original.
- UNIQUE: a corrida controlada de venda recuperou a venda original após o
  rollback da transação conflitante, sem nova baixa; a corrida controlada de
  pagamento recuperou o pagamento original sem duplicação financeira.

Os testes provam os interleavings específicos descritos; não provam ausência
universal de deadlock nem todas as combinações imagináveis de carga/ordenação.

## Situação individual da matriz F2-10 a F2-19

| Cenário | Situação nesta execução | Evidência / limite |
|---|---|---|
| F2-10 — concorrência otimista de clientes | Validado no escopo testado | Duas transações concorrentes reais, vencedor, conflito otimista, incremento, versão stale e PATCH sem alteração. Tradução HTTP 409 verificada no teste MVC de erro; o MVC não participa da mesma transação PostgreSQL concorrente. |
| F2-11 — locks pessimistas | Validado no escopo testado | Espera confirmada no PostgreSQL, leitura posterior ao commit, `MANDATORY`, proxy, rollback e liberação. Outros pontos de lock não explicitamente exercitados mantêm validação pendente. |
| F2-12 — vendas concorrentes | Validado nos cenários mínimos | Estoque 10/duas vendas de 8 e estoque suficiente, atomicidade observada, saldo e ledger conciliados. |
| F2-13 — movimentações concorrentes de estoque | Parcialmente validado | Entrada/código divergente, perda/venda e venda multi-produto em ordem invertida cobertos. Não foram exercitadas todas as permutações de entrada, ajuste, perda, devolução, mudança de preço/atividade e criação de lote. Sem alegação de impossibilidade geral de deadlock. |
| F2-14 — FEFO sob concorrência | Validado para as condições especificadas | Validade inclusiva, vencido, desempate, lote sem validade ao final, avanço do clock e produto inativo durante espera cobertos. |
| F2-15 — pagamentos concorrentes | Validado para os cenários especificados | Duas tentativas de 70 em venda 100, parcelas permitidas e quitação integral concorrente de venda anônima após estorno anterior. |
| F2-16 — pagamento, estorno e cancelamento | Validado nas interações exercitadas | Pagamento/cancelamento, pagamento/estorno, estornos duplicados, cancelamentos duplicados e estorno/cancelamento verificam estado, histórico e estoque. |
| F2-17 — último administrador | Validado no cenário concorrente exercitado | Desativação cruzada com locks globais, revalidação do operador e pelo menos um ADMIN ativo. Não equivale a uma prova formal de qualquer sequência operacional. |
| F2-18 — idempotência de vendas | Validado para repetição e recuperação UNIQUE testadas | Mesma chave/payload concorrente, payload diferente, outro vendedor e colisão UNIQUE sincronizada recuperada após rollback. |
| F2-19 — idempotência de pagamentos | Validado para repetição e recuperação UNIQUE testadas | Mesma chave/payload, payload diferente, outro operador, pagamento estornado/cancelado, colisão UNIQUE controlada e unicidade física observada. |

## Defeitos e correções

Durante a auditoria do cenário F2-17, o método `UsuarioService.editar` foi
encontrado sem revalidar a situação atual do operador após adquirir os locks de
todos os usuários. Isso permitia que um operador autenticado com um snapshot
ADMIN antigo prosseguisse na operação que já estava sob lock, mesmo depois de
ser desativado/rebaixado por uma operação anterior. A correção mínima reconsulta
o operador na lista bloqueada e exige `ativo` e perfil `ADMIN` antes de alterar
qualquer alvo. O teste F2-17 verifica a rejeição e o estado final. Não foram
alteradas regras comerciais, schema, contratos ou ordem dos locks.

As primeiras execuções dos testes novos revelaram expectativas defeituosas da
própria fixture: código de lote exato versus sufixado, contagem global de ADMIN
incluindo o bootstrap e, no interleaving estorno/cancelamento, a expectativa de
apenas um sucesso. O PostgreSQL observou que, quando o estorno obtém o lock
primeiro, o cancelamento pode legitimamente seguir e ambos concluem; se o
cancelamento obtém o lock primeiro, ele é rejeitado enquanto o pagamento ainda
está recebido e o estorno conclui. As asserções agora verificam cada estado
final permitido. Não eram defeitos do produto. Uma tentativa anterior falhou
em compilação durante a montagem dos testes, corrigida antes dos gates finais.
Uma execução completa intermediária falhou somente na asserção estreita acima;
após a correção, três execuções completas independentes, três execuções focadas
de estorno/cancelamento e uma execução focada de quitação anônima passaram, sem
falhas intermitentes. Esses eventos não contam como execuções aprovadas.

## Dependências, contratos e arquivos

- `pom.xml`: módulo de teste alterado para `testcontainers-postgresql`, versão
  pelo BOM.
- `PostgresIntegrationTestSupport.java`: import/API do módulo Testcontainers
  2.x.
- `PostgresConcurrencyIT.java`: nova classe com 23 testes; usa serviços reais,
  transações Spring e SQL parametrizado apenas para sincronização e conflitos
  controlados.
- `UsuarioService.java`: revalidação do operador sob locks.
- Documentação: `AGENTS.md`, `ARCHITECTURE.md`, `BUSINESS_RULES.md`,
  `ACCEPTANCE_CRITERIA.md`, `IMPLEMENTATION_PLAN.md`, `IMPLEMENTATION_REPORT.md`,
  `README.md` e este relatório.
- Nenhum arquivo removido; V1 e demais migrations não alteradas. Sem mudanças
  em DTOs/controllers, APIs REST ou configurações da aplicação.

OpenAPI anterior e posterior: 19 caminhos, 25 operações e SHA-256 idêntico
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
Não há alteração contratual intencional nem regressão observada.

## Gates, repetições e estado dos recursos

| Gate | Resultado |
|---|---|
| Baseline anterior às alterações: `./mvnw -o -B -ntp clean verify` | 368 testes, 0 falhas, 0 erros, 0 ignorados |
| Baseline PostgreSQL após alinhamento Testcontainers: `./mvnw -o -B -ntp -Dtest='Postgres*IT' test` | 18 testes, 0 falhas, 0 erros, 0 ignorados |
| Classe concorrente final, três processos Maven/JVM independentes | 23 × 3 = 69 execuções, 0 falhas, 0 erros, 0 ignorados; nenhum timeout ou falha intermitente após o ajuste |
| Estorno/cancelamento, execuções focadas após ajuste | 3 execuções, 0 falhas, 0 erros, 0 ignorados; ambos os resultados compatíveis com a ordem de locks aceitos |
| Final isolado: `./mvnw -o -B -ntp clean verify` | BUILD SUCCESS; 368 testes, 0 falhas, 0 erros, 0 ignorados |
| Final PostgreSQL: `./mvnw -o -B -ntp -Dtest='Postgres*IT' test` | BUILD SUCCESS; 41 testes (18 preservados + 23 novos), 0 falhas, 0 erros, 0 ignorados |

Relatórios XML Surefire após o gate PostgreSQL registram 409 testes distintos
na execução combinada/acumulada em `target`: 368 isolados + 41 PostgreSQL,
zero falhas, erros ou skips. Repetições da classe concorrente são execuções de
estabilidade separadas e não alteram essa contagem de suíte.

Após a execução, o Docker mostrou apenas `bwserp-postgres` parado (estado
anterior, cerca de duas horas) e container alheio antigo `ecstatic_tharp`
parado; nenhum container Testcontainers permaneceu. O volume
`bwserp-postgres-data` continuava listado e não foi montado, alterado ou
removido. Nenhum recurso de outro projeto foi manipulado. Todos os testes usaram
containers efêmeros e tmpfs.

## Pendências e riscos residuais

- Completar as permutações restantes de F2-13 antes de alegar cobertura total
  desse fluxo; os limites pontuais restantes estão detalhados na matriz acima.
- Repetir carga/concorrência em dados e topologias representativos; os testes
  atuais não estabelecem throughput ou ausência universal de deadlock.
- F2-28 continua dependente da validação da cadeia JDBC/logging sob violações
  reais de constraints e integrações futuras.
- Os resultados são de PostgreSQL 17.12 em Testcontainers local. Não são
  homologação de produção, backup/restore, HA ou topologia remota.
- F2-20–29 e Blocos 2.3C/2.4 permanecem fora do escopo desta execução.

## Parecer técnico

Os fluxos concorrentes mínimos de cliente, venda, pagamento, cancelamento,
estorno, idempotência e último administrador exercitados passaram em PostgreSQL
real descartável, com contenção observada no servidor. Foi corrigida a falha
comprovada de revalidação do operador. O Bloco 2.3B está concluído para seu
escopo implementado e validado, com as limitações de matriz explicitadas; não
autoriza início automático do Bloco 2.3C.
