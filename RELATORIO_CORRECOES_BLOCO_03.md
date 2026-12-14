# Relatório de correções — Bloco 3

## Resumo executivo

**Concluído em 07/12/2026. AUD-012 e AUD-013 RESOLVIDOS no escopo isolado da Fase 1.**
Build limpo inicial: **157 testes aprovados**. Build limpo final: **177 testes aprovados**, zero falhas, erros ou ignorados. As 18 suítes originais mantêm suas contagens; foram acrescentadas duas suítes com 20 execuções. Nenhum teste removido, desabilitado ou enfraquecido.

Falhas inesperadas agora geram diagnóstico técnico seguro correlacionado ao ProblemDetail por eventId. Todos os 87 fontes Java finais (66 principais e 21 de testes/fixture) foram revisados e formatados. As oito entidades e Registro usam campos privados e operações de domínio, com serviços/mappers/fixtures adaptados.

Metadados JPA, JPQL, locks declarados, transações e enums permanecem equivalentes. OpenAPI mantém 19 caminhos e 25 operações: única alteração intencional é eventId nos schemas 500. **Persistência, SQL, concorrência e rollback reais não foram homologados**; permanecem na Fase 2. AUD-011, Spring Boot/dependências, infraestrutura e Bloco 4 não foram implementados.

## Escopo e método

Leitura dos documentos obrigatórios e especificações do projeto antes das alterações. Snapshot original em `/tmp/bwserp-bloco03-before-vwwbfukf`; relatório atualizado durante os gates de diagnóstico, formatação e cada grupo de entidades, depois consolidado nesta versão.

Sequência executada: clean verify inicial; diagnóstico e testes; formatação/limpeza e testes; encapsulamento de Registro/cadastros, estoque e comercial/financeiro com testes após cada grupo; regressões adicionais; revisão de mappers gerados, JPA/JPQL e OpenAPI; clean verify final e comparação dos artefatos finais. Somente Maven offline, testes isolados e construção de metadados sem conexão. Nenhum banco ou DDL executado.

JavaParser já disponível no cache foi usado em ferramentas transitórias em `/tmp`, sem adicionar dependência/plugin/configuração ao projeto. Quebras de linha verificadas por igualdade de tokens; literais JPQL conferidos contra o snapshot. Abreviação de nomes qualificados foi limitada a código, preservando literais e comentários na revisão final. Nenhuma ferramenta de formatação passou a ser requisito do build.

## Situação dos apontamentos

| Apontamento | Situação | Evidência de implementação | Homologação restante |
|---|---|---|---|
| AUD-012 | **RESOLVIDO** | Erros.interno, cinco testes de diagnóstico e schemas 500 verificados no OpenAPI gerado | Operação do logging no ambiente futuro; não exige banco para a implementação |
| AUD-013 | **RESOLVIDO** | 87 fontes revisados; 67 campos declarados privados nos nove tipos; 15 regressões de encapsulamento; metamodelo/proxies/JPQL e mappers conferidos | Hidratação, dirty checking, cascatas, callbacks e transações reais com PostgreSQL |

A classificação distingue implementação isolada concluída de homologação efetiva em banco, que continua **PENDENTE**.

## AUD-012 — logging e identificação de eventos

[Erros.java](src/main/java/br/com/bossawebsolutions/bwserp/web/exception/Erros.java), método `interno`:

- Gera UUID novo no servidor para cada falha inesperada; não aceita identificador fornecido por header, query ou payload.
- Emite um único evento SLF4J ERROR: `Falha inesperada eventId={} tipo={} operacao={}`.
- Inclui somente UUID, nome técnico da classe de exceção e classe/método obtidos do HandlerMethod. Sem handler, usa `indisponivel`.
- Acrescenta o mesmo eventId ao ProblemDetail 500, conservando status, title, code ERRO_INTERNO e detail seguro.
- Não passa Throwable ao logger, nem lê/loga mensagem, causa, stack trace, URL, parâmetros, headers, payload, usuário ou credenciais. Mensagens e frames deliberadamente não são considerados seguros.
- Handlers específicos de negócio, validação, autenticação, negociação e conflitos continuam sem log de falha interna.
- Usa a infraestrutura SLF4J/Logback existente. Não introduz MDC, filtros ou ferramentas externas. Portanto, não cria estado de correlação a limpar entre requisições; teste confirma ausência de estado novo e preservação do contexto preexistente.

Decisão: correlação **por evento inesperado**, suficiente para localizar o registro pelo UUID devolvido. Não é rastreamento distribuído. A omissão de mensagens/frames reduz a granularidade de diagnóstico, uma troca deliberada por confidencialidade. Investigações posteriores devem partir do tipo/operação e reprodução sintética; não habilitar logs irrestritos de payloads/credenciais.

[DiagnosticoErrosTest.java](src/test/java/br/com/bossawebsolutions/bwserp/web/exception/DiagnosticoErrosTest.java) captura os eventos reais com ListAppender e verifica: resposta/log com mesmo UUID; único ERROR; ausência de Throwable e conteúdo sensível sintético em mensagens, causas, frames e requisição; IDs distintos; falhas esperadas sem eventos; ausência de vazamento de MDC; funcionamento sem HandlerMethod.

## AUD-013 — revisão e encapsulamento

Formatação de produção e testes: indentação de quatro espaços, chaves em condicionais/laços, instruções/declaradores separados, imports organizados e imports não usados removidos, parâmetros/encadeamentos longos distribuídos em linhas. Literais longos de exemplos/JPQL foram preservados. Nomes de arquivos, packages e classes mantidos.

Simplificações locais: status financeiro por condições explícitas; tipo permitido/perda inválida nomeados em ajustes; métodos privados `documentarOperacao` no OpenAPI e `autenticar` na configuração de segurança. Essas extrações preservam condições, respostas e ordem de efeitos. Não foram criadas interfaces por serviço, hierarquias, módulos, Lombok ou dependências novas.

| Tipo | Alterações e proteção |
|---|---|
| Registro | ID, timestamps, autores e indicador novo privados; construtores protegidos para JPA, ID pré-alocado e instante de movimento; auditar protegido. Getters e Persistable/callbacks mantidos. |
| Usuario | Construção completa; atualizar nome/perfil/atividade com validação anterior preservada. Email/hash sem setter; getter do hash também protegido por JsonIgnore. Regra do último admin continua no serviço. |
| Cliente | Construção completa; atualizar exige versão esperada e a compara antes de qualquer campo/auditoria. Sem setter/incremento manual de version; flush e tradução 409 preservados. |
| Produto | Construção/atualização normalizam dados e preservam validações de nome, SKU, preço e perecibilidade imutável; sem setters genéricos. |
| Lote | Produto, código, custo e datas definidos na construção. Saldo zero inicial; movimentar(delta, autor) verifica overflow/saldo antes de atribuir e auditar. Versão somente ORM. |
| MovEstoque | Construído completo, incluindo vínculos, delta, tipo, motivo, autor e timestamps do Clock existente. Sem métodos de reescrita de lançamento. |
| Venda | Total calculado pela inclusão de itens durante composição nova; rejeita item alheio, repetido, venda persistida/cancelada. Itens expostos por visão não modificável. Cancelar preserva primeiro evento. Versão/identidade/total sem setters. |
| ItemVenda | Construtor recebe ID pré-alocado e fixa venda/produto/lote/quantidade/preço/custo snapshot. Sem métodos públicos para sobrescrever valores históricos. |
| Pagamento | Construção completa de recebimento; valor, forma, vínculos e idempotência sem setters. Estornar preserva recebimento e primeiro motivo/autor/instante em repetição. |

Serviços continuam coordenando autorização, propriedade, elegibilidade de recebimentos/cancelamentos, fronteiras transacionais e locks. Ordem preservada: operador → venda/produtos → lotes; persistência dos itens antes da baixa; validação de novo pagamento depois da repetição idempotente e sob lock da venda. Nenhuma responsabilidade transacional foi transferida para entidades.

MapStruct: interfaces preservadas; implementações regeneradas inspecionadas usam getId/getNome/isAtivo e demais getters, incluindo Cliente.getVersion. DTOs continuam exclusivos na API; teste adicional impede reintrodução de senhaHash na serialização pelo getter.

Fixtures: EntidadesFixture concentra dados sintéticos completos. Saldo e estados são preparados por operações reais. Reflexão existe somente no código de teste para simular identidade/versão normalmente hidratadas pelo ORM; não há setters de teste nas entidades nem reflexão para alterar saldo, snapshots ou pagamentos. Testes de conflito de idempotência capturam o objeto realmente criado, sem sobrescrever hash manualmente.

### Exemplos representativos

Antes, em Lote:

```java
@Column(nullable=false) public int saldoAtual;
@Version public long version;
```

Depois:

```java
@Column(nullable = false)
private int saldoAtual;

@Version
private long version;

public void movimentar(int delta, UUID autor) {
    int novo = Valores.somar(saldoAtual, delta);
    if (novo < 0) {
        throw RegraException.conflito("ESTOQUE_INSUFICIENTE", "Saldo insuficiente.");
    }
    saldoAtual = novo;
    auditar(autor);
}
```

Antes, os serviços atribuíam diretamente `i.valorUnitario`, `i.custoUnitarioSnapshot`, adicionavam à lista pública e atualizavam `v.valorTotal`. Depois:

```java
var item = new ItemVenda(alocacao.itemId(), venda, alocacao.produtoId(),
        alocacao.loteId(), alocacao.quantidade(), alocacao.valorUnitario(),
        alocacao.custoUnitario(), operador.id());
venda.adicionarItem(item);
```

Antes, o handler 500 apenas retornava a resposta segura. Depois, além dela, registra metadados técnicos e devolve o UUID do evento:

```java
LOG.error("Falha inesperada eventId={} tipo={} operacao={}",
        eventId, e.getClass().getName(), operacao);
resposta.setProperty("eventId", eventId);
```

## Comparação JPA, JPQL e persistência

Classes originais recompiladas separadamente em `/tmp`, sem annotation processing ou banco, para comparação reflexiva com os artefatos finais. Comparação estrutural normalizada confirmou igualdade dos metadados abaixo; diferenças de ordem de chaves JSON não são diferenças de mapeamento.

| Aspecto | Resultado antes/depois |
|---|---|
| Oito entidades + Registro, 67 campos declarados | Mesmos nomes, tipos e annotations JPA; visibilidade privada intencional |
| Tabelas, colunas, precisão/escala, nullability, índices/unique constraints | Iguais |
| Relacionamentos, JoinColumn, fetch/cascade, mappedBy e OrderBy | Iguais; sem troca EAGER/LAZY |
| @Id e @Version | Mesmo acesso por campo; versões de Cliente/Lote/Venda não atribuídas por consumidores |
| PostLoad/PostPersist/PreUpdate e Transient novo | Iguais; Persistable preservado |
| Annotations de 19 métodos declarados dos repositories | Iguais, incluindo Query/countQuery e Lock |
| Annotations Transactional de classes/métodos dos oito serviços | Iguais, incluindo propagação, isolamento e readOnly |
| Nove enums | Mesmos valores e ordem |

[MapeamentoTest.java](src/test/java/br/com/bossawebsolutions/bwserp/domain/repository/MapeamentoTest.java) constrói SessionFactory com provedor que falha se houver tentativa de conexão, compila JPQL/countQuery e verifica acesso de todos os atributos por Field. Proxies das oito entidades fornecem getId correto sem inicialização e sem SQL. Isso não comprova execução das queries, cascatas, dirty checking ou rollback em PostgreSQL.

Hash SHA-256 canônico dos metadados equivalentes: `11847d0774d983c534fdec51fcf2c4da0d58e8c4cb5e68f3fd6e84fb4ba8745c`.
Snapshots temporários: `/tmp/bwserp-bloco03-jpa-before.json` e `/tmp/bwserp-bloco03-jpa-after.json`. Nenhum impacto novo no schema futuro; requisitos de constraints/versão dos blocos anteriores permanecem.

## REST e OpenAPI

Artefato final: `target/openapi.json`. Comparação integral com o documento original: **somente 25 adições intencionais**, uma em cada resposta 500, no caminho `responses.500.content.application/problem+json.schema.properties.eventId`, valor `{"type":"string","format":"uuid"}`.

As operações afetadas são todas as seguintes (prefixo `/api/v1`):

| Rota | Métodos com eventId no schema 500 |
|---|---|
| `/auth/login` | POST |
| `/auth/me` | GET |
| `/clientes` | GET, POST |
| `/clientes/{id}` | GET, PATCH |
| `/dashboard` | GET |
| `/estoque/ajustes` | POST |
| `/estoque/entradas` | POST |
| `/estoque/lotes` | GET |
| `/estoque/movimentacoes` | GET |
| `/estoque/saldos` | GET |
| `/produtos` | GET, POST |
| `/produtos/{id}` | GET, PATCH |
| `/usuarios` | GET, POST |
| `/usuarios/{id}` | PATCH |
| `/vendas` | GET, POST |
| `/vendas/{id}` | GET |
| `/vendas/{id}/cancelamento` | POST |
| `/vendas/{id}/pagamentos` | POST |
| `/vendas/{id}/pagamentos/{pagamentoId}/estorno` | POST |

Nenhuma rota/operação adicionada ou removida. Parâmetros, DTOs/required, validações, exemplos, códigos HTTP, cabeçalhos, autorização e respostas de sucesso iguais aos anteriores. Erros esperados não ganham eventId. Nenhum novo header de correlação. A comparação final também não encontrou alteração não intencional restante.

O teste MVC existente do OpenAPI agora exige formato uuid em eventId de 500 e ausência desse campo no schema 400 em todas as operações. Regressões dos blocos 1/2 permanecem ativas: inteiros, senha UTF-8, JWT, negociação, desafios HTTP, recebimentos anônimos, recuperação idempotente, agregação em lote e versionamento de clientes.

## Testes e gates

Comandos: inicial/final `./mvnw -o -B -ntp clean verify`; intermediários `./mvnw -o -B -ntp test`. Todos os gates aprovados abaixo tiveram zero falhas, erros e ignorados.

| Gate aprovado | Testes | Duração | Log em /tmp |
|---|---:|---:|---|
| Referência limpa | 157 | 11.263 s | `bwserp-bloco03-baseline.log` |
| AUD-012 | 161 | 10.812 s | `bwserp-bloco03-aud012.log` |
| Formatação | 161 | 11.222 s | `bwserp-bloco03-formatacao-final.log` |
| Registro/cadastros | 161 | 10.994 s | `bwserp-bloco03-entidades-a.log` |
| Estoque | 161 | 9.758 s | `bwserp-bloco03-entidades-b-aprovado.log` |
| Venda/itens/pagamento | 161 | 10.862 s | `bwserp-bloco03-entidades-c.log` |
| Encapsulamento/proxies | 176 | 10.073 s | `bwserp-bloco03-encapsulamento.log` |
| Revisão/formatação final | 176 | 11.021 s | `bwserp-bloco03-revisao-final.log` |
| Revisão completa + fallback de diagnóstico | 177 | 11.482 s | `bwserp-bloco03-pre-final.log` |
| Build limpo final | 177 | 11.762 s | `bwserp-bloco03-final.log` |

**Final: BUILD SUCCESS, 11,762 s, término 07/12/2026 14:59:46 -03:00.** JAR executável `target/bwserp-backend-0.1.0-SNAPSHOT.jar` e OpenAPI regenerados. JAR construído não significa inicialização integral homologada.

Ocorrências intermediárias corrigidas: compilação do primeiro ensaio de formatação detectou posição de parâmetro genérico de record e import indevido de tipo interno privado; o utilitário temporário foi ajustado. No grupo de estoque, uma chamada de fixture ainda usava a assinatura anterior de movimentar; foi adaptada mantendo a asserção original. A revisão de literais impediu abreviação indevida de referências qualificadas em JPQL; consultas restauradas ao conteúdo original e conferidas por metadados/compilação HQL. Não houve supressão de testes ou falha residual nesses pontos.

| Testes adicionados/modificados | Evidência |
|---|---|
| DiagnosticoErrosTest (novo) | 5 casos: correlação, sigilo, unicidade, falhas esperadas, MDC e ausência de handler |
| EncapsulamentoTest (novo) | 15 execuções: 9 tipos sem campos públicos/setters, construtores/proxies compatíveis; snapshots/total, coleção, saldo/auditoria, idempotência dos estados, Persistable/timestamps e JsonIgnore |
| MapeamentoTest | Preserva compilação original e acrescenta proxies/identificadores e acesso por Field em todos os atributos |
| SegurancaMvcTest | Fixtures por operações reais e verificações de eventId nos schemas 500 gerados; filtros reais de segurança mantidos |
| Testes de serviços/cadastros/fluxo | Leituras por getters e preparação por construtores/operações; mesmas asserções e contagens originais |
| Demais testes | Formatação/imports, sem alteração de expectativa |

Contagem: 157 → 177 (**+20**). As 18 suítes originais mantêm individualmente a mesma quantidade de execuções; zero skipped. Diagnóstico usa ListAppender do Logback já existente, sem dependência nova.

## Arquivos criados, modificados e removidos

Caminhos relativos à raiz deste projeto. Não foram alterados arquivos de outros projetos. Nenhum arquivo removido. Todos os 84 fontes Java originais foram modificados pela formatação; mudanças funcionais se concentram no handler/OpenAPI, entidades e seus consumidores descritos acima.

Criados:

- `RELATORIO_CORRECOES_BLOCO_03.md`.
- `src/test/java/br/com/bossawebsolutions/bwserp/web/exception/DiagnosticoErrosTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/domain/entity/EncapsulamentoTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/domain/support/EntidadesFixture.java` (auxiliar, não uma suíte).

Documentos modificados: AGENTS.md, ARCHITECTURE.md, DATA_MODEL.md, BUSINESS_RULES.md, API_CONTRACT.md, IMPLEMENTATION_REPORT.md e README.md. Auditoria e relatórios anteriores preservados como históricos. AGENTS reforça formatação, encapsulamento, fixtures e diagnóstico seguro; especificações refletem eventId e ausência de alteração de schema.

Fontes originais modificados, agrupados por diretório (bases `src/main/java/br/com/bossawebsolutions/bwserp/` e `src/test/java/br/com/bossawebsolutions/bwserp/`):

| Base | Diretório | Arquivos .java |
|---|---|---|
| main | `.` | BwserpApplication |
| main | `application/dto` | ClienteDto, DashboardDto, EstoqueDto, PagamentoDto, Pagina, ProdutoDto, Resultado, UsuariosDto, VendaDto |
| main | `application/exception` | AutenticacaoException, LimiteLoginException |
| main | `application/mapper` | ClienteMapper, ProdutoMapper, UsuarioMapper |
| main | `application/security` | LoginLimiter, Operador |
| main | `application/service` | AuthService, ClienteService, DashboardService, EstoqueService, ProdutoService, RecebimentosService, UsuarioService, VendaService |
| main | `application/support` | Idempotencia |
| main | `config` | OpenApiConfig, SegurancaConfig |
| main | `domain/entity` | Cliente, ItemVenda, Lote, MovEstoque, Pagamento, Produto, Registro, Usuario, Venda |
| main | `domain/enums` | Canal, Forma, Movimento, Perfil, StatusFinanceiro, StatusPagamento, StatusVenda, TipoCliente, TipoFalha |
| main | `domain/exception` | RegraException |
| main | `domain/repository` | ClienteRepository, LoteRepository, MovEstoqueRepository, PagamentoRepository, ProdutoRepository, UsuarioRepository, VendaRepository |
| main | `domain/repository/projection` | SaldoProjection, TotalRecebidoProjection |
| main | `domain/support` | Valores |
| main | `web/controller` | AuthController, ClienteController, DashboardController, EstoqueController, ProdutoController, UsuariosController, VendaController |
| main | `web/exception` | Erros, ErrosSeguranca |
| test | `application/dto` | PaginaTest |
| test | `application/security` | LoginLimiterTest |
| test | `application/service` | AuthServiceTest, CadastrosTest, ClienteServiceTest, DashboardServiceTest, EstoqueServiceTest, FluxoIsoladoTest, RecebimentosAnonimosTest, RecebimentosServiceTest, UsuarioServiceTest, VendaListagemTest, VendaServiceTest |
| test | `config` | SegurancaConfigTest |
| test | `domain/repository` | MapeamentoTest |
| test | `domain/support` | ValoresTest |
| test | `web/controller` | SegurancaMvcTest |
| test | `web/exception` | ErrosTest |

`pom.xml`, recursos de configuração, wrapper e dependências preservados. Artefatos gerados em target e auxiliares temporários em /tmp não são fontes novos do produto.

## Limitações, riscos residuais e Fase 2

1. Homologar persistência/hidratação de campos privados, detecção de dirty checking em saldo/cadastros/estados, cascata de persistência dos itens e substituição da coleção por PersistentCollection. A visão não modificável não altera o acesso JPA por campo, mas essa integração requer banco real.
2. Homologar callbacks em load/persist/update, identificação Persistable, versões de Cliente/Lote/Venda e atualização condicional concorrente; testes manuais de callbacks/metadados não substituem execução transacional.
3. Executar cenários concorrentes dos blocos anteriores: venda/estoque, cliente com versões antigas, recebimento/excesso, estorno/cancelamento, corrida de idempotência e rollback conjunto. Mocks apenas verificam chamadas/ordem; não comprovam isolamento, atomicidade ou rollback real.
4. Medir consultas SQL, N+1, planos/índices e constraints com PostgreSQL real, inclusive os EAGERs de estoque deliberadamente preservados. Não presumir ganho SQL a partir de getters privados ou de testes isolados.
5. No ambiente futuro, conferir destino/acesso/retenção do logging e busca por eventId; manter mensagens/causas/frames/payloads fora dos logs e não habilitar DEBUG irrestrito. Este bloco protege o diagnóstico adicionado ao advice; não certifica logs de bibliotecas ou infraestrutura futura.
6. AUD-011 continua fora do escopo. Nenhuma atualização de Boot, provisionamento, migration, frontend, commit, push ou deploy foi executada.

## Parecer final

AUD-012 e AUD-013 resolvidos quanto à implementação e regressões isoladas autorizadas, com os blocos anteriores preservados. Backend compilável e verificável com 177 testes aprovados; homologação operacional e de persistência continua limitada à Fase 2. Execução do Bloco 3 encerrada; aguardar novas instruções, sem avançar ao Bloco 4.
