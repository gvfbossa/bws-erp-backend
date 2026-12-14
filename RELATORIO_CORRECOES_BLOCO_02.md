# Correções da auditoria técnica — Bloco 2

Data: **07/12/2026**. Estado: **concluído**. Escopo: somente AUD-005 e AUD-006.

## Resumo executivo

A listagem de vendas passou a consultar uma soma agregada dos pagamentos
válidos para os IDs da página, eliminando as consultas individuais de histórico
no serviço. Cliente recebeu controle otimista com @Version e versão obrigatória
no PATCH, protegendo tanto alterações concorrentes após a leitura quanto
solicitações de consumidores que tenham consultado uma versão anterior.

Build limpo final: **157 testes aprovados**, zero falhas, erros ou ignorados,
contra **119** na referência inicial (**+38 casos**). Os testes anteriores
permanecem ativos; fixtures e contratos foram adaptados sem remover cenários.
OpenAPI mantém **19 paths e 25 operações**, com somente quatro adições
intencionais nos schemas de cliente. Nenhuma dependência/versão Boot alterada.

## Situação individual

| Apontamento | Situação da implementação | Homologação efetiva |
|---|---|---|
| AUD-005 | **RESOLVIDO** no escopo isolado: query agregada em lote, projeção independente, página vazia protegida, cálculos e histórico separados; oito casos de VendaListagemTest e nova regressão de validação sem histórico aprovados. | **PENDENTE na Fase 2:** contagem real de SQL, exclusão de estornos na execução da query, planos, índices, cardinalidade e latência. |
| AUD-006 | **RESOLVIDO** no escopo isolado: @Version em Cliente, version exigida no PATCH e exposta na resposta, validação antecipada, flush antes do mapper e 409 seguro; testes de serviço, MVC e metadados aprovados. | **PENDENTE na Fase 2:** coluna física, update condicional efetivo, incremento/rollback e duas transações/consumidores concorrentes com PostgreSQL. |

A resolução de implementação não certifica concorrência ou desempenho SQL em
banco. Nenhum PostgreSQL, H2, migration, DDL, container, infraestrutura ou
frontend foi executado/criado. Sem commits, push, deploy ou trabalho em outros
projetos. Não foram implementados AUD-011/012/013 nem iniciado Bloco 3.

## Referência e metodologia

Lidos AGENTS, ARCHITECTURE, DATA_MODEL, BUSINESS_RULES, API_CONTRACT,
AUDITORIA_BACKEND, IMPLEMENTATION_REPORT e RELATORIO_CORRECOES_BLOCO_01, além
das demais especificações aplicáveis. Código de serviços, DTOs, mappers,
repositories, entidades, controllers e testes envolvidos revisado diretamente.

Referência executada antes das alterações:

```sh
./mvnw -o -B -ntp clean verify > /tmp/bwserp-bloco02-baseline.log 2>&1
```

**BUILD SUCCESS**, 119 testes, zero falhas/erros/ignorados; 11,362 s,
07/12/2026 14:10:20 -03:00. Snapshot local de fontes, documentos e OpenAPI:
`/tmp/bwserp-bloco02-before-qc8k85x5`, também registrado em
`/tmp/bwserp-bloco02-snapshot-path.txt`. As alterações foram feitas em grupos,
com este relatório salvo incrementalmente após os gates.

Nas localizações resumidas abaixo, fontes são relativos a
`src/main/java/br/com/bossawebsolutions/bwserp/`; testes seguem a mesma base em
src/test/java. As evidências de testes são isoladas, com mocks onde indicado.

## AUD-005 — estratégia de consultas antes e depois

### Antes

VendaService.listar obtinha a página e chamava financeiro/resumo para cada
venda. RecebimentosService.resumo buscava todos os pagamentos da venda e
construía seus DTOs para depois extrair totalPago/saldo/status. Para N vendas,
havia N chamadas adicionais de histórico, além da busca da página/count.

### Depois

- PagamentoRepository.totaisRecebidos executa JPQL com `vendaId in :vendas`,
  filtro `status = RECEBIDO`, `sum(valor)` e `group by vendaId`.
- TotalRecebidoProjection(UUID vendaId, BigDecimal totalRecebido), em
  domain.repository.projection, não conhece DTO ou outra classe da aplicação.
- RecebimentosService.totaisRecebidos converte as projeções para mapa e retorna
  mapa vazio sem acessar o repository quando a coleção de IDs está vazia.
- VendaService.listar preserva sua Specification, paginação e ordenação;
  consulta a agregação uma vez para os IDs da página e mapeia somente totais.
  Não inicializa itens ou histórico de pagamentos para construir VendaDto.Lista.
- Soma ausente vira 0.00. Para venda confirmada, saldo = total - recebido;
  para cancelada, saldo = 0.00. Status financeiro continua derivado da soma:
  zero PENDENTE, total PAGO, demais valores PARCIAL. A fórmula é compartilhada
  com o resumo de detalhe; não é armazenada nova informação redundante.
- Somente o resumo usado nas respostas de detalhe carrega o histórico completo,
  incluindo estornados. Verificações de saldo no recebimento e de pagamentos
  válidos no cancelamento agora usam totalRecebido, baseado na mesma agregação.
  Respostas detalhadas de criação/cancelamento continuam com histórico.

Em termos de chamadas no serviço, são uma busca paginada e uma agregação para
página não vazia; para página vazia não há consulta de pagamentos. SQL de count,
flush automático e outros detalhes efetivos precisam ser medidos no banco.
Não se afirma aqui um número homologado de statements ou ganho percentual.

### Evidências e limites

VendaListagemTest: oito casos aprovados. Página com cinco vendas e totais
conhecidos verifica identidade/ordem, metadata, pendente/parcial/paga,
ausência de pagamentos válidos e cancelamento. Páginas de 1, 20 e 100 vendas
fazem exatamente uma chamada agregada e nenhuma outra chamada ao repository
de pagamentos. Página vazia preserva total/índice sem chamada financeira.
Detalhe mantém histórico recebido/estornado e soma somente o válido. Dois
casos verificam filtros por ADMIN/VENDEDOR com Criteria mocks, inclusive dono,
datas locais inclusivas, canal, status, cliente e ordenação da página.

RecebimentosServiceTest acrescenta rejeição de excesso usando projeção conhecida,
sem histórico e sem save. MapeamentoTest compila a nova JPQL/construtor no
Hibernate sem conexão, incluindo PagamentoRepository no inventário.
Os testes de serviço recebem projeções preparadas; não provam o resultado
SQL do filtro RECEBIDO. Essa verificação permanece obrigatória na Fase 2.

### Avaliação dos EAGER

Lote.produto e MovEstoque.lote foram avaliados e **preservados**. Não participam
da consulta paginada de Venda, cujas referências entre agregados são escalares.
As rotas de estoque acessam esses vínculos e os fluxos de locks já usam fetch
explícito onde necessário. Sem contagem SQL real, não há benefício demonstrado
que justifique alterar esses fetches neste bloco. Uma troca indiscriminada
por LAZY exigiria ainda revisar o acesso direto a campos e proxies. As duas
entidades foram comparadas ao snapshot e permanecem idênticas.

## AUD-006 — controle de concorrência de clientes

### Contrato e estratégia adotados

Adotado o versionamento otimista solicitado, sem estratégia alternativa ou lock
pessimista de cadastro. Cliente possui `@Version @Column(nullable=false) long version`.
Não foi generalizado versionamento para outras entidades.

ClienteView agora expõe version em criação, consulta individual, listagem e
edição. ClienteEditar exige `@NotNull @PositiveOrZero Long version`, junto aos
campos opcionais existentes. O POST não aceita version; o valor inicial é
administrado pelo JPA. Nome/documento/telefone/tipo/ativo e autorização dos
perfis ADMIN/VENDEDOR mantêm suas regras anteriores.

O PATCH segue esta sequência:

1. Rejeitar version ausente/negativa; o MVC também rejeita formato inválido,
   fração e overflow. Esses casos são 400 e não chegam à atualização.
2. Carregar o cliente e comparar a versão recebida com a versão persistida.
   Divergência retorna 409/VERSAO_DESATUALIZADA antes de alterar campos ou autor.
   A versão recebida nunca é copiada para a entidade.
3. Aplicar os campos/auditoria e chamar repo.flush na mesma transação.
   O JPA é responsável pelo update com condição de versão e pelo incremento.
4. Montar ClienteView após flush para devolver a versão efetiva. Não há
   incremento manual ou retry automático que possa sobrescrever outro operador.

A comparação explícita protege o consumidor que consultou um estado anterior;
@Version complementa essa proteção quando outra transação muda o registro
entre a leitura e o update. PATCH sem mudança efetiva pode conservar a versão.
O consumidor deve usar a versão retornada e consultar novamente após conflito.

O adapter Erros preserva a tradução de ConcurrencyFailureException, incluindo
ObjectOptimisticLockingFailureException, e passa a reconhecer também a exceção
JPA OptimisticLockException diretamente. Responde 409/CONFLITO com mensagem
fixa, sem mensagem do provedor, nomes de classes, SQL ou estado interno.

### Evidências e limites

ClienteServiceTest: 14 casos, incluindo criação com versão inicial, exposição
em consulta/listagem, edição com versão válida, resposta depois do flush,
consumidor que tenta reutilizar a versão antiga, desativação/reativação,
versões anteriores/futuras/ausentes/negativas, nome inválido e falha otimista
propagada sem retry. O efeito de atualização de versão no teste de flush é
uma fixture explícita, não prova de incremento Hibernate/PostgreSQL.

SegurancaMvcTest acrescenta 13 casos: oito payloads inválidos, fluxo positivo
para cada perfil, versão desatualizada, conflito de persistência seguro e
versão indevida no POST. ErrosTest acrescenta dois casos de tradução 409,
preservando as asserções anteriores; MapeamentoTest confere o atributo @Version
no metamodelo. Não há teste de duas transações reais nesta fase.

## Impactos REST e OpenAPI

Exemplo de alteração intencional:

```json
{"ativo": false, "version": 7}
```

Ausência/invalidez de version no PATCH: 400. Valor diferente do atual:
409/VERSAO_DESATUALIZADA. Corrida detectada na persistência: 409/CONFLITO.
A resposta de sucesso inclui a versão após flush. POST continua sem version
na entrada, mas passa a devolvê-la na saída.

Comparação semântica integral com o snapshot pré-bloco encontrou somente:

| Caminho JSON acrescentado | Conteúdo |
|---|---|
| components.schemas.ClienteEditar.properties.version | integer/int64, minimum 0. |
| components.schemas.ClienteEditar.required | [version]. |
| components.schemas.ClienteView.properties.version | integer/int64, minimum 0, readOnly true. |
| components.schemas.ClienteView.required | [version]. |

São **quatro adições intencionais**. Nenhuma outra diferença em rotas, operações,
parâmetros, respostas HTTP, exemplos, segurança, schemas de vendas ou contratos
do Bloco 1. O teste OpenAPI foi ampliado para conferir versão obrigatória,
formato/limite e campo de resposta; o schema de criação continua sem version.
A comparação automatizada validou o conjunto exato dos quatro caminhos.
Evidência local: `/tmp/bwserp-bloco02-openapi-diff.json`.

## Impacto no futuro schema PostgreSQL

A futura migration deverá criar/preencher `cliente.version bigint NOT NULL`,
valor inicial/default 0 e CHECK version >= 0, conforme DATA_MODEL. A aplicação
não passa a criar/atualizar schema automaticamente: Flyway futuro e
`ddl-auto=validate` continuam preservados. Version não é único; não há índice
isolado novo, pois o update identifica o cliente pela PK.

A projeção financeira não acrescenta tabela/coluna nem valores redundantes.
Avaliar índice existente de pagamento.venda_id e eventual combinação/parcial
com status somente com EXPLAIN e dados sintéticos representativos na Fase 2.

## Gates e testes

| Gate | Resultado | Log local |
|---|---|---|
| Referência limpa | 119 testes; BUILD SUCCESS; 11,362 s; 14:10:20 -03:00. | /tmp/bwserp-bloco02-baseline.log |
| AUD-005 | 127 testes; BUILD SUCCESS; 12,587 s; 14:13:05 -03:00. | /tmp/bwserp-bloco02-aud005.log |
| AUD-006 | 156 testes; BUILD SUCCESS; 11,000 s; 14:16:13 -03:00. | /tmp/bwserp-bloco02-aud006.log |
| Complemento de leituras financeiras | 157 testes; BUILD SUCCESS; 11,255 s; 14:18:07 -03:00. | /tmp/bwserp-bloco02-completo.log |
| **Final limpo** | **157 testes; BUILD SUCCESS; 11,506 s; 14:19:46 -03:00.** | /tmp/bwserp-bloco02-final.log |

Todos os gates: zero falhas, erros ou testes ignorados. Nenhum teste removido,
desabilitado ou enfraquecido para obter sucesso. Comando final:

```sh
./mvnw -o -B -ntp clean verify > /tmp/bwserp-bloco02-final.log 2>&1
```

Exit code 0. JDK 21.0.7, Maven Wrapper 3.9.11, Boot 3.5.16 preservado.
JAR executável, mappers e OpenAPI regenerados. Resultados conferidos nos XML
em target/surefire-reports; não foram copiados dos relatórios anteriores.

| Classe com novos casos | Antes | Depois |
|---|---:|---:|
| VendaListagemTest | 0 | 8 |
| ClienteServiceTest | 0 | 14 |
| RecebimentosServiceTest | 5 | 6 |
| SegurancaMvcTest | 42 | 55 |
| ErrosTest | 8 | 10 |
| Outras 13 classes | 64 | 64 |
| **Total** | **119** | **157** |

CadastrosTest foi adaptado ao argumento version obrigatório mantendo a
inativação sem delete. FluxoIsoladoTest, RecebimentosAnonimosTest,
RecebimentosServiceTest e VendaServiceTest receberam fixtures de totais
projetados, mantendo verificações de idempotência, excesso, estorno,
cancelamento, snapshots e ordem de locks/rollback solicitado ao TM.
MapeamentoTest inclui a nova query e o atributo de versão. Contagem final:
66 fontes principais e 18 classes de testes.

## Arquivos criados, modificados e removidos

Criados:

- `RELATORIO_CORRECOES_BLOCO_02.md`
- `src/main/java/br/com/bossawebsolutions/bwserp/domain/repository/projection/TotalRecebidoProjection.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/ClienteServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/VendaListagemTest.java`

Modificados:

- `API_CONTRACT.md`
- `ARCHITECTURE.md`
- `BUSINESS_RULES.md`
- `DATA_MODEL.md`
- `IMPLEMENTATION_REPORT.md`
- `README.md`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/dto/ClienteDto.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/service/ClienteService.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosService.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/service/VendaService.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/domain/entity/Cliente.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/domain/repository/PagamentoRepository.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/web/exception/Erros.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/CadastrosTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/FluxoIsoladoTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosAnonimosTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/VendaServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/domain/repository/MapeamentoTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/controller/SegurancaMvcTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/exception/ErrosTest.java`

Removidos: **nenhum**. Artefatos em target/ regenerados pelo build.
AGENTS, pom.xml, application.yml, configuração de segurança/OpenAPI e relatórios
históricos da auditoria/Bloco 1 preservados. Documentos atualizados:
ARCHITECTURE, DATA_MODEL, BUSINESS_RULES, API_CONTRACT, README e IMPLEMENTATION_REPORT.

## Limitações, riscos residuais e validações obrigatórias da Fase 2

- Criar a coluna física e validar schema com Flyway/ddl-auto=validate, incluindo
  preenchimento inicial e constraints; nenhuma migration foi escrita aqui.
- Duas transações carregando a mesma versão de cliente e alterando campos
  iguais/distintos: somente uma persiste; outra recebe conflito seguro e não
  perde silenciosamente a atualização. Repetir com edição/desativação e
  reativação; testar consumidor que reenviou versão de consulta anterior.
- Confirmar versão incrementada antes da resposta, PATCH sem alteração, falha
  no flush/commit e rollback real de campos e auditoria. Não confundir o
  callback mockado do teste com essa garantia no banco.
- Contar SQL em páginas de 0/1/20/100 vendas; verificar uma agregação dos IDs
  corretos, SQL de count/paginação, ausência de histórico/itens inicializados
  na listagem e comportamento dos EAGER de estoque preservados.
- Executar a query com nenhum pagamento, somente estornados, mistura de
  recebidos/estornados, múltiplas vendas/operadores e canceladas; confrontar
  com detalhe e recebimentos parciais, sem dupla contagem ou vazamento de dono.
- Avaliar planos/índices com PostgreSQL real e dados sintéticos. Não se afirma
  redução de latência ou número exato de statements sem essa medição.
- Homologar agregação sob transações de recebimento/estorno/cancelamento,
  incluindo auto-flush de alterações e atomicidade. As travas comerciais do
  Bloco 1 foram mantidas; não foram validadas em PostgreSQL nesta execução.
- Não houve nova revisão de dependências ou implementação de AUD-011/012/013.
  Inicialização integral, backup/restore e demais pendências planejadas da
  Fase 2 continuam sem execução.

As evidências de /tmp e target são locais/temporárias; os testes no projeto
permitem reproduzir o gate isolado. Implementação encerrada no Bloco 2,
aguardando novas instruções. Não iniciar Bloco 3 ou Fase 2 automaticamente.
