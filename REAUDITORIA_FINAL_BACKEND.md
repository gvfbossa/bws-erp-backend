# Reauditoria técnica completa e final — BWS ERP

Data: **07/12/2026**. Escopo: backend da Fase 1 após os quatro blocos.
Estado: **CONCLUÍDA**. Atividade exclusivamente analítica.

## 1. Resumo executivo

O build limpo independente aprovou **188 testes, sem falhas, erros ou ignorados**. Foram lidos diretamente todos os **66 fontes Java de produção e 22 de testes/fixture**. Os **13 apontamentos originais estão RESOLVIDOS no escopo isolado de implementação**; isso não homologa PostgreSQL, concorrência, rollback ou desempenho SQL.

A revisão encontrou **três novos apontamentos: dois MÉDIOS e um BAIXO**, nenhum CRÍTICO ou ALTO: falha no tratamento de JWT sem subject; aceitação de tipos JSON divergentes dos schemas; risco de exposição de mensagens JDBC nos logs do Hibernate. Os dois primeiros foram reproduzidos no slice MVC; o terceiro foi reproduzido no helper real do Hibernate com exceção sintética, sem conexão, e permanece risco potencial quanto à exposição em operação real.

**Parecer: APROVADO COM RESSALVAS PARA A FASE 2.** A base permite preparar a integração com dados sintéticos, condicionada à correção/revalidação dos novos pontos e à execução da matriz da seção 13 antes da homologação. Não há aprovação para produção. Nenhuma correção foi implementada.

## 2. Escopo e metodologia

Leitura integral de AGENTS.md, REQUIREMENTS.md, ARCHITECTURE.md, DATA_MODEL.md, BUSINESS_RULES.md, API_CONTRACT.md, ACCEPTANCE_CRITERIA.md, IMPLEMENTATION_PLAN.md, IMPLEMENTATION_REPORT.md, PACKAGING_REFACTORING_REPORT.md, AUDITORIA_BACKEND.md e RELATORIO_CORRECOES_BLOCO_01/02/03/04.md. Também conferidos README, documentos de delimitação da Fase 1, pom.xml, recursos, Wrapper, mappers gerados e OpenAPI regenerado.

Método: leitura de cada arquivo Java; rastreamento de entradas → controllers → serviços → entidades/repositories; inspeção de autorização, validações, cálculos, idempotência, locks e transações; leitura de todas as asserções; build exigido e conferência direta dos XML Surefire. Relatórios históricos não foram usados como prova de resolução. Foram procurados contraexemplos, inclusive fora dos cenários já testados.

Verificações adicionais transitórias em `/tmp`, compiladas com o classpath efetivo e, quando necessário, o agente Mockito do projeto: MockMvc com os filtros/encoder/decoder reais do slice existente e serviços simulados; SessionFactory/metadados sem conexão; captura de logging JDBC com SQLException sintética. Não houve alteração/incorporação de testes. Esses probes **não integram os 188 testes** nem comprovam persistência.

Conferência externa atual de suporte/compatibilidade em fontes oficiais e consulta OSV de coordenadas públicas. Nenhum código, credencial ou dado real foi transmitido. Não houve aplicação integral, banco, SQL, DDL, H2, migrations, infraestrutura, frontend, commit, push ou deploy.

Localizações: `main/` abaixo significa `src/main/java/br/com/bossawebsolutions/bwserp/`; `test/` significa a mesma base em `src/test/java/`. As linhas são do estado efetivamente auditado. Complexidade baixa = alteração localizada; média = vários fluxos/testes; não são estimativas em horas. Risco potencial não é apresentado como incidente ocorrido.

## 3. Inventário dos fontes auditados

Produção: **66 arquivos / 3.494 linhas**, em **16 packages**, incluindo raiz. Testes/fixture: **22 arquivos / 2.996 linhas**, dos quais 21 suítes e um auxiliar. Contagens de linhas incluem comentários e linhas vazias. Leitura integral, não apenas busca textual:

| Base/diretório | Arquivos Java auditados | Quantidade |
|---|---|---:|
| main/raiz | BwserpApplication | 1 |
| main/application/dto | ClienteDto, DashboardDto, EstoqueDto, PagamentoDto, Pagina, ProdutoDto, Resultado, UsuariosDto, VendaDto | 9 |
| main/application/exception | AutenticacaoException, LimiteLoginException | 2 |
| main/application/mapper | ClienteMapper, ProdutoMapper, UsuarioMapper | 3 |
| main/application/security | LoginLimiter, Operador | 2 |
| main/application/service | AuthService, ClienteService, DashboardService, EstoqueService, ProdutoService, RecebimentosService, UsuarioService, VendaService | 8 |
| main/application/support | Idempotencia | 1 |
| main/config | OpenApiConfig, SegurancaConfig | 2 |
| main/domain/entity | Cliente, ItemVenda, Lote, MovEstoque, Pagamento, Produto, Registro, Usuario, Venda | 9 |
| main/domain/enums | Canal, Forma, Movimento, Perfil, StatusFinanceiro, StatusPagamento, StatusVenda, TipoCliente, TipoFalha | 9 |
| main/domain/exception | RegraException | 1 |
| main/domain/repository | ClienteRepository, LoteRepository, MovEstoqueRepository, PagamentoRepository, ProdutoRepository, UsuarioRepository, VendaRepository | 7 |
| main/domain/repository/projection | SaldoProjection, TotalRecebidoProjection | 2 |
| main/domain/support | Valores | 1 |
| main/web/controller | AuthController, ClienteController, DashboardController, EstoqueController, ProdutoController, UsuariosController, VendaController | 7 |
| main/web/exception | Erros, ErrosSeguranca | 2 |
| test/application/dto | PaginaTest | 1 |
| test/application/security | LoginLimiterTest | 1 |
| test/application/service | AuthServiceTest, CadastrosTest, ClienteServiceTest, DashboardServiceTest, EstoqueServiceTest, FluxoIsoladoTest, RecebimentosAnonimosTest, RecebimentosServiceTest, UsuarioServiceTest, VendaListagemTest, VendaServiceTest | 11 |
| test/config | CompatibilidadeBootTest, SegurancaConfigTest | 2 |
| test/domain/entity | EncapsulamentoTest | 1 |
| test/domain/repository | MapeamentoTest | 1 |
| test/domain/support | EntidadesFixture, ValoresTest | 2 |
| test/web/controller | SegurancaMvcTest | 1 |
| test/web/exception | DiagnosticoErrosTest, ErrosTest | 2 |

Outros arquivos: `src/main/resources/application.yml` (único recurso de aplicação), `.env.example`, `.gitignore`, `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`, documentos citados e os três `*MapperImpl` regenerados. Wrapper fixa Maven 3.9.11 com SHA-256 da distribuição. Não foram usados segredos reais.

## 4. Resultado dos builds e testes

Comando executado nesta reauditoria, na raiz:

```sh
./mvnw -o -B -ntp clean verify > /tmp/bwserp-reauditoria-verify.log 2>&1
```

**BUILD SUCCESS; exit code 0; 188 testes; 0 falhas; 0 erros; 0 ignorados.** Duração **13,639 s**; término **07/12/2026 18:33:24 -03:00**. Compilação Java release 21, JDK 21.0.7, Maven 3.9.11, parent Spring Boot 4.2.0. JAR executável empacotado. Os totais abaixo vêm dos XML regenerados em `target/surefire-reports/`:

| Suíte | Execuções | Falhas/erros/ignorados |
|---|---:|---|
| PaginaTest | 1 | 0/0/0 |
| LoginLimiterTest | 3 | 0/0/0 |
| AuthServiceTest | 5 | 0/0/0 |
| CadastrosTest | 3 | 0/0/0 |
| ClienteServiceTest | 14 | 0/0/0 |
| DashboardServiceTest | 2 | 0/0/0 |
| EstoqueServiceTest | 8 | 0/0/0 |
| FluxoIsoladoTest | 1 | 0/0/0 |
| RecebimentosAnonimosTest | 8 | 0/0/0 |
| RecebimentosServiceTest | 6 | 0/0/0 |
| UsuarioServiceTest | 5 | 0/0/0 |
| VendaListagemTest | 8 | 0/0/0 |
| VendaServiceTest | 14 | 0/0/0 |
| CompatibilidadeBootTest | 5 | 0/0/0 |
| SegurancaConfigTest | 13 | 0/0/0 |
| EncapsulamentoTest | 15 | 0/0/0 |
| MapeamentoTest | 1 | 0/0/0 |
| ValoresTest | 1 | 0/0/0 |
| SegurancaMvcTest | 60 | 0/0/0 |
| DiagnosticoErrosTest | 5 | 0/0/0 |
| ErrosTest | 10 | 0/0/0 |
| **Total: 21 suítes** | **188** | **0/0/0** |

Nenhuma ocorrência de @Disabled/@Ignore encontrada; nenhuma configuração de exclusão/skip de testes no pom. Testes e fontes não foram alterados. Não foi medida cobertura por linhas/branches nem executado mutation testing; não se estima percentual de cobertura.

OpenAPI regenerado: **19 caminhos / 25 operações**, JSON semanticamente idêntico ao copiado antes do clean. SHA-256 do arquivo atual: `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`. Igualdade documental não exclui divergência de comportamento: REAUD-002 foi encontrado apesar dessa igualdade.

Validações adicionais efetivamente executadas:

| Verificação independente | Resultado e limite |
|---|---|
| JWT assinado sem sub / sub vazio, com iss/aud/exp válidos | Decoder aceitou; filtro deixou escapar NullPointerException. JWT com subject UUID válido retornou 200 com DTO concreto; subject textual inválido retornou 401/Bearer. Não houve falsificação de assinatura. |
| Perfil/tipo de cliente numéricos e booleano numérico | POST autenticado entregou ADMIN para perfil 0, RESTAURANTE para tipo 1 e true para perecivel 1; respostas 201 com DTOs concretos simulados. Prova de binding/contrato, não de gravação. |
| Peso com string fracionária | 400; não houve truncamento. Complementa os números JSON fracionários já cobertos pela suíte. |
| Accept malformado / qualidade inválida; Content-Type malformado | Respectivamente 406/406 sem corpo e 415 com ProblemDetail. |
| Erros 400/404/405 com Accept XML | Status originais e ProblemDetail seguro preservados; não reproduzida falha recursiva. A regra de corpo ausente é específica de 415/406 no contrato. |
| Logging JDBC Hibernate 7 | Helper real obtido de SessionFactory sem conexão registrou dois eventos WARN, incluindo a mensagem sintética integral. Nenhum dado pessoal foi usado. |
| Árvore Maven/classpath efetivo | 150 coordenadas JAR distintas, sem versões duplicadas da mesma coordenada ou conflitos mediados indicados; sem dependência SNAPSHOT/milestone/RC. SNAPSHOT é somente a versão do próprio produto. |
| OSV atual | 151 consultas/151 resultados completos sem advisory correspondente: 150 JARs + MapStruct processor. Controle positivo log4j-core 2.14.1 retornou 8 registros; componente não instalado. |

Evidências temporárias: `/tmp/bwserp-reauditoria-probes.log`, `/tmp/bwserp-reauditoria-jdbc-log.log`, `/tmp/bwserp-reauditoria-dependencies.txt` e `/tmp/bwserp-reauditoria-1bjsb1n_/` (manifesto, classpath, JSON OSV, snapshot OpenAPI e resumo Surefire). Probes em `/tmp/BwserpReauditProbe.java` e `/tmp/BwserpJdbcLogProbe.java`. Os resultados são adicionais ao build, não correções de falhas da suíte.

Não há binário osv-scanner/trivy/grype/dependency-check no PATH inspecionado. A consulta [OSV em lote](https://google.github.io/osv.dev/post-v1-querybatch/) identifica advisories por coordenada/versão e **não certifica ausência de vulnerabilidades**: não cobre alcançabilidade, plugins Maven, JDK, SO, código próprio ou futuras atualizações da base. Não foi reutilizado o resultado histórico do Bloco 4 como evidência atual.

## 5. Revalidação dos 13 apontamentos originais

**RESOLVIDO nesta seção significa que o problema original está corrigido e sustentado por código/testes isolados atuais.** PostgreSQL não foi homologado. As limitações e novos problemas não são ocultados pela classificação.

| ID | Situação atual | Limite principal |
|---|---|---|
| AUD-001 | **RESOLVIDO** | Frações em int/Integer rejeitadas; coerções de outros tipos são REAUD-002. |
| AUD-002 | **RESOLVIDO** | Regra anônima sob coordenação/lock declarados; atomicidade real pendente. |
| AUD-003 | **RESOLVIDO** | 415/406 e negociação exercitados em MockMvc. |
| AUD-004 | **RESOLVIDO** | Expiração obrigatória/temporal validada; subject é lacuna distinta, REAUD-001. |
| AUD-005 | **RESOLVIDO** | Uma chamada agregada por página no serviço; contagem SQL real pendente. |
| AUD-006 | **RESOLVIDO** | Contrato/versionamento/409 implementados; concorrência e incremento reais pendentes. |
| AUD-007 | **RESOLVIDO** | Construtores/@Bean; sem injeção por campos/setters nos 88 fontes. |
| AUD-008 | **RESOLVIDO** | Regressões originalmente solicitadas presentes; não representa cobertura integral. |
| AUD-009 | **RESOLVIDO** | 429, required e status/cabeçalhos corrigidos; divergência adicional em REAUD-002. |
| AUD-010 | **RESOLVIDO** | Bearer em 401 e Allow em 405 nos caminhos HTTP tratados. |
| AUD-011 | **RESOLVIDO** | Linha OSS ativa e build compatível; integração do novo ORM ainda pendente. |
| AUD-012 | **RESOLVIDO** | Advice seguro/correlacionado; logging JDBC externo ao advice é REAUD-003. |
| AUD-013 | **RESOLVIDO** | Encapsulamento/formatação efetivos; funcionamento persistente exige Fase 2. |

### AUD-001 — campos inteiros

**Original:** frações eram truncadas antes da validação. **Solução/evidência:** `application.yml:19–24` mantém `accept-float-as-int=false`, sem mudar BigDecimal. Revisados quantidade de venda/entrada, delta, peso POST/PATCH, version do cliente e parâmetros inteiros. Schemas obrigatórios em `main/application/dto/VendaDto.java:26–34` e `EstoqueDto.java:22–32`.

**Testes:** SegurancaMvcTest.rejeitaNumerosFracionariosAntesDoServico (15 execuções: 1.9/-1.9/1.0 em cinco entradas), parametrosInteirosDeConsultaRejeitamFracao (3), versaoClienteAusenteOuInvalidaRetorna400AntesDoServico (inclui int64), preservaQuantidadeInteiraEPrecoDecimal e quantidadeNulaOuOmitidaPreservaErroDeValidacao. CompatibilidadeBootTest confere a flag real. **Limite/regressão:** nenhuma regressão de truncamento observada; não depende de banco para a resolução.

### AUD-002 — recebimento anônimo após estorno

**Original:** novo parcial sem cliente era aceito. **Solução/evidência:** `VendaService.receber`, `main/application/service/VendaService.java:212–227`, bloqueia operador e venda antes de passar cliente/estado ao financeiro. `RecebimentosService.receber:92–113` exige transação MANDATORY, resolve repetição primeiro e rejeita soma não integral sem cliente **antes** de construir/salvar pagamento.

**Testes:** oito casos de RecebimentosAnonimosTest, especialmente parcialAposEstornoRejeitaSobLockSemNovoLancamento, quitacaoIntegralAposEstornoAceitaERepeteSemDuplicar, repeticaoDoEstornadoRetornaHistoricoSemReaplicarPagamento e canceladaRejeitaNovoRecebimentoMasPreservaRepeticaoDoOriginal. Conferem ausência de save, identidade, estado, ordem do lock e rollback solicitado ao TM. **Limite/regressão:** estorno/cancelamento e repetição preservados; TM/repositories simulados não comprovam rollback ou bloqueio real.

### AUD-003 — negociação HTTP

**Original:** exceções de mídia caíam no 500. **Solução/evidência:** `main/web/exception/Erros.java:119–146` usa status/headers da exceção, decide corpo pela faixa Accept mais específica e respeita q=0. ProblemDetail explícito apenas quando compatível nesses dois handlers.

**Testes:** SegurancaMvcTest.conteudoNaoSuportadoRetorna415ComProblemDetailEAccept, conteudoNaoSuportadoNaoForcaCorpoIncompativel (3), respostaNaoAceitavelRetorna406SemErroRecursivo e negociacaoConsideraTodasAsLinhasDoCabecalhoAccept; ErrosTest.erro406UsaProblemDetailQuandoConsumidorAceitaEssaRepresentacao. **Limite/regressão:** probes atuais também cobriram headers malformados; sem recursão reproduzida. Não é homologação de container completo.

### AUD-004 — expiração JWT

**Original:** decoder aceitava token sem exp. **Solução/evidência:** `main/config/SegurancaConfig.java:79–89` combina HS256, Clock, tolerância zero, exp não nulo/estritamente futuro, issuer e audience; mantém nbf. `AuthService.java:55–60` emite 900 s.

**Testes:** SegurancaConfigTest: ausência/má formação, exp -1/0/+1/+900, nbf futuro/igual, outra assinatura, iss/aud ausentes/incorretos; AuthServiceTest.tokenExpiraEmQuinzeMinutos; 401 no filtro em SegurancaMvcTest. **Limite/regressão:** regra de exp corrigida; REAUD-001 é um requisito distinto de identidade do token, não retorno da aceitação de exp ausente.

### AUD-005 — N+1 na listagem de vendas

**Original:** histórico completo consultado por venda. **Solução/evidência:** `VendaService.listar:201–209` consulta uma vez os IDs da página; `RecebimentosService.totaisRecebidos:40–49` evita query vazia e converte projeção independente; `PagamentoRepository.java:14–22` soma RECEBIDO agrupando por venda. Histórico só no resumo/detalhe (`RecebimentosService:70–75`). Cancelada recebe saldo zero; soma ausente vira 0.00.

**Testes:** oito execuções de VendaListagemTest: totais/status/ordem/metadados, páginas 1/20/100, vazia, detalhe incluindo estornos e filtros por perfil. verifyNoMoreInteractions impede consultas individuais no repository financeiro. MapeamentoTest compila a JPQL. **Limite/regressão:** EAGERs Lote.produto e MovEstoque.lote preservados deliberadamente; não se afirma total fixo de SQL, latência nem ausência global de N+1. Medir na Fase 2.

### AUD-006 — atualização concorrente de clientes

**Original:** edição sem versionamento/lock. **Solução/evidência:** `main/domain/entity/Cliente.java:33–35,72–96`, @Version privado e comparação antes de mudanças; `ClienteDto.java:21–29`, Long obrigatório/não negativo no PATCH e versão de saída; `ClienteService.java:55–64`, valida antes da leitura e faz flush antes do mapper. Não atribui versão do consumidor nem incrementa manualmente. `Erros.java:101–105` traduz conflitos para 409 seguro.

**Testes:** 14 execuções de ClienteServiceTest; 13 casos MVC relativos ao contrato do cliente; ErrosTest traduz Spring/JPA; MapeamentoTest confere atributo de versão. **Limite/regressão:** mudança de versão no mock de flush é explicitamente fixture; coluna, update condicional, dirty checking e duas transações reais continuam não homologados. Não generalizado a outras entidades.

### AUD-007 — injeção de dependências

**Original:** campos @Autowired/@MockitoBean no slice. **Solução/evidência:** `test/web/controller/SegurancaMvcTest.java:86–124` declara overrides no tipo e recebe dependências final por construtor @Autowired. Produção usa construtores e parâmetros @Bean/@Value, inclusive security chain. Inspeção integral e busca de anotações não encontraram injeção por campo/setter. Mocks unitários são criados explicitamente e passados aos construtores.

**Testes:** slice MVC iniciou com filtros reais e 60 casos aprovados. **Limite/regressão:** regra reforçada em AGENTS; não foi acrescentada análise arquitetural automática ao build, o que não invalida a aderência atual.

### AUD-008 — lacunas da suíte original

**Original:** faltavam casos de inteiros, negociação, anônimos pós-estorno, JWT negativo, UTF-8, janela/capacidade e recuperação idempotente; alguns sucessos MVC tinham null. **Solução/evidência:** as suítes nomeadas acima cobrem esses casos; LoginLimiterTest verifica 59.999/60.000 ms e capacidade de 10.000; AuthServiceTest/UsuarioServiceTest exercitam 72 bytes e excesso; VendaServiceTest:223–274 cobre recuperação de pagamento com original/ausente/divergente após rollback simulado.

**Testes:** 188 execuções atuais; corpos concretos de login, produto/saldos, venda, entrada/ajuste, pagamento e cliente em SegurancaMvcTest. **Limite/regressão:** lacunas originais fechadas; novos contraexemplos REAUD-001/002/003 não estavam cobertos. Mocks não homologam banco, nem todos os endpoints possuem caso de sucesso MVC completo.

### AUD-009 — OpenAPI

**Original:** omissão do 429 e required de quantidade. **Solução/evidência:** `main/config/OpenApiConfig.java:34–64` documenta 429 login, 405/406, 415 quando há body e headers; DTOs corrigem required. O teste gerador (`SegurancaMvcTest:144–203`) verifica 11 schemas de entrada, versão do cliente e respostas de todas as operações, além do eventId exclusivo de 500.

**Testes:** documento real gerado pelo Springdoc e asserts em JSON. **Limite/regressão:** nenhuma diferença após o build desta reauditoria; tipos documentados continuam sujeitos à coerção REAUD-002. Igualdade de documento não é teste completo de conformidade.

### AUD-010 — cabeçalhos

**Original:** 401 sem desafio e 405 sem Allow. **Solução/evidência:** `main/web/exception/ErrosSeguranca.java:26–30`, `Erros.java:69–72,113–116`. Reaproveita headers do Spring no 405, com corpo seguro.

**Testes:** anonimoRecebeProblemDetail401, falhaDeLoginIncluiDesafioBearer, tokenSemExpiracaoEAssinaturaInvalidaRetornam401NoFiltro, metodoInvalidoPreservaAllow e teste stateless. **Limite/regressão:** caminhos de autenticação tratados estão corretos; o escape excepcional de REAUD-001 precisa ser corrigido separadamente.

### AUD-011 — suporte da stack

**Original:** linha Boot 3.5 sem OSS. **Solução/evidência:** `pom.xml:5–9,16–20` fixa parent 4.2.0, Java 21, Springdoc 3.2.1/MapStruct 1.6.3; BOM administra o restante, com starters modulares e JsonMapper Jackson 3. Árvore atual confirma Framework 7.1.0, Security 7.2.0, Hibernate 7.4.15.Final, Validator 9.1.6.Final, Jackson 3.1.8, Flyway 12.11.0, PgJDBC 42.7.14, JUnit 6.1.3 e Mockito 5.24.0.

A [API oficial de gerações](https://api.spring.io/projects/spring-boot/generations), consultada novamente por curl, informa 4.2.0 OSS e fim da janela em **31/12/2027**. [Requisitos Boot](https://docs.spring.io/spring-boot/system-requirements.html) incluem Java 21; a [matriz Springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot) associa 4.2.x a 3.2.1; [Hibernate 7.4](https://hibernate.org/orm/releases/7.4/) declara Boot 4.2/Java 21/JPA 3.2.

**Testes:** clean verify atual, cinco casos CompatibilidadeBootTest, segurança/JSON/MVC/metadados reais isolados. **Limite/regressão:** não é garantia de inicialização com PostgreSQL. BOM pode conter patch anterior ao último do projeto de origem; não é por si só defeito. OSV limitado conforme seção 4; não se declara ausência de CVEs.

### AUD-012 — diagnóstico seguro

**Original:** 500 resolvido pelo advice sem diagnóstico interno. **Solução/evidência:** `main/web/exception/Erros.java:149–159` gera eventId UUID no servidor, loga uma vez apenas ID/tipo/operação confiável e devolve o mesmo ID com mensagem fixa. Não passa Throwable, mensagem, causa, stack, URL, headers ou payload; não cria MDC. Handlers esperados não logam falha interna.

**Testes:** cinco DiagnosticoErrosTest capturam Logback e verificam correlação, unicidade, sigilo inclusive em frames/mensagens, ausência de Throwable, erros esperados sem ERROR e MDC sem estado novo; OpenAPI verifica eventId. **Limite/regressão:** protege o advice, não todos os loggers de dependências; REAUD-003 delimita uma lacuna comprovada nesse alcance. Nenhuma regressão do mecanismo eventId observada.

### AUD-013 — qualidade e encapsulamento

**Original:** fontes comprimidos/campos mutáveis públicos. **Solução/evidência:** nove tipos incluindo Registro têm atributos privados, construtores JPA protegidos e getters/operações de domínio; sem setters genéricos, de IDs, versão ou snapshots. `Lote.movimentar:60–66` valida antes de atribuir; `Venda.adicionarItem:84–90` restringe composição e `getItens:152–154` protege coleção; Pagamento.estornar/Venda.cancelar preservam o primeiro evento. Serviços preservam coordenação/locks/transações; MapStruct usa getters.

**Testes:** 15 execuções de EncapsulamentoTest; MapeamentoTest compila modelo/queries e verifica proxies/IDs sem SQL/acesso JPA por Field. Fixtures refletem somente identidade/versão normalmente hidratadas pelo ORM (`EntidadesFixture:35–45`). **Limite/regressão:** formatação convencional presente nos 88 fontes; nenhum campo de entidade público mutável encontrado. Hidratação, cascatas, callbacks e dirty checking reais permanecem pendentes.

## 6. Novos apontamentos

| ID | Título | Severidade | Natureza | Complexidade | Correção antes da Fase 2 |
|---|---|---|---|---|---|
| REAUD-001 | JWT sem subject deixa exceção escapar do filtro | **MÉDIO** | Defeito de tratamento comprovado com token sintético assinado | Baixa | Recomendada antes do gate de inicialização/homologação; independe de banco. |
| REAUD-002 | Coerção de enums/booleanos contradiz tipos JSON documentados | **BAIXO** | Divergência de contrato comprovada | Baixa a média | Pode entrar no início da Fase 2; resolver antes de integrar consumidores. |
| REAUD-003 | Mensagem JDBC bruta passa pelo logging do Hibernate | **MÉDIO** | Mecanismo confirmado; risco potencial de exposição em operação real | Baixa a média | Proteger antes de exercitar erros com dados pessoais; validar no primeiro gate de persistência. |

Não foram criados apontamentos para ausência planejada de banco, migrations ou infraestrutura. Nenhum desses três pontos constitui comprovação de acesso indevido, perda financeira ou vazamento ocorrido em produção.

### REAUD-001 — JWT sem subject deixa exceção escapar do filtro

**Categoria:** segurança/autenticação e tratamento de entradas. **Severidade:** MÉDIO.

**Localização:** `main/config/SegurancaConfig.java`, `jwtDecoder:79–89` e `autenticar:124–132`; testes negativos em `test/config/SegurancaConfigTest.java:43–123` e `test/web/controller/SegurancaMvcTest.java:438–448` não cobrem subject ausente/vazio.

**Evidência:** decoder verifica exp/iss/aud, mas não exige sub. Converter executa `UUID.fromString(jwt.getSubject())` e captura apenas AutenticacaoException/IllegalArgumentException. Subject ausente (e vazio normalizado pelo converter de claims) resulta em NullPointerException. Probe com encoder/decoder/filtros reais confirmou o escape em ambos; subject textual inválido foi corretamente 401 e UUID válido foi 200 com DTO concreto.

**Reprodução:** assinar com a chave **sintética** do slice JWT HS256 contendo issuer bwserp, audience bwserp-api e exp futuro, omitindo sub; chamar GET /api/v1/auth/me com Bearer. `MockMvc.perform` lança NPE antes do controller/advice. Não foi observado HTTP 500 de servidor real: o retorno final do container está fora desta fase.

**Impacto:** token estruturalmente inválido pode provocar erro interno fora do contrato 401/ProblemDetail e do diagnóstico eventId. Não demonstra falsificação de assinatura, bypass nem exploração por quem possui apenas token normal; emissão atual sempre preenche sub.

**Recomendação:** exigir subject não vazio/UUID válido no decoder ou converter e traduzir invalidez explicitamente para OAuth2AuthenticationException, mantendo desafio Bearer. Acrescentar negativos com sub ausente, vazio, malformado e de usuário inexistente, sem depender de banco. Não capturar indiscriminadamente todas as falhas como credencial inválida.

**Complexidade:** baixa. **PostgreSQL:** não necessário para corrigir/reproduzir. **Prioridade:** corrigir antes da homologação integral, preferencialmente antes da Fase 2; não bloqueia desenho de schema com dados sintéticos.

### REAUD-002 — coerções fora dos schemas

**Categoria:** contrato REST/validação Jackson. **Severidade:** BAIXO.

**Localização:** `src/main/resources/application.yml:19–24` define políticas de desconhecidos/frações/nulos, sem política restritiva de enums/booleanos; `main/application/dto/UsuariosDto.java:18–19`, `ClienteDto.java:17–18`, `ProdutoDto.java:20–23`; enums `Perfil.java:3–5`, `TipoCliente.java:3–5`. Contratos observados em `target/openapi.json`, schemas UsuarioCriar.perfil e ClienteCriar.tipo como string/enum, ProdutoCriar.perecivel como boolean. `test/config/CompatibilidadeBootTest.java:67–82` verifica enums string válidos, não coerções negativas.

**Evidência/reprodução:** no slice real, com ADMIN autenticado e restante do payload válido: POST /usuarios com `perfil:0` chegou ao serviço como ADMIN; POST /clientes com `tipo:1` virou RESTAURANTE; POST /produtos com `perecivel:1` virou true. Os três retornaram 201 com mocks que produzem DTOs concretos a partir da entrada capturada. Não houve persistência real. A ordem dos enums passa a funcionar como um contrato numérico não documentado.

**Impacto:** consumidores podem enviar tipos inválidos para o contrato e obter classificações/perfil diferentes da intenção; reordenar constantes muda essa interpretação silenciosa. Não é escalada de privilégio: criação de usuário continua exclusiva de ADMIN. A rejeição de frações em inteiros de AUD-001 permanece correta.

**Recomendação:** definir rejeição de ordinais numéricos em enums (`FAIL_ON_NUMBERS_FOR_ENUMS`) e coerção numérica em booleanos, usando configuração pública do Jackson 3; testar também strings numéricas e demais enums de entrada afetados. Manter tipos string/boolean do contrato, sem publicar ordinais para acomodar o comportamento incorreto.

**Complexidade:** baixa a média, conforme abrangência das regressões. **PostgreSQL:** não. **Antes da Fase 2:** não impede preparar persistência; corrigir antes da integração dos consumidores e do aceite dos contratos.

### REAUD-003 — logging JDBC fora da sanitização do advice

**Categoria:** segurança/observabilidade. **Severidade:** MÉDIO. **Natureza:** risco potencial, com mecanismo de logging confirmado.

**Localização:** `src/main/resources/application.yml:10–15,25–28` configura UTC/sigilo HTTP, mas não controla logging JDBC; `pom.xml:25–28` incorpora JPA/Hibernate pelo starter. `main/web/exception/Erros.java:101–105,149–159` sanitiza respostas/advice depois da falha. `test/web/exception/DiagnosticoErrosTest.java:29–67` captura somente o logger Erros, não o do ORM. Dependência efetiva: `org.hibernate.orm:hibernate-core:7.4.15.Final`, `org.hibernate.engine.jdbc.spi.SqlExceptionHelper.logExceptions`.

**Evidência:** bytecode da versão resolvida chama `SQLException.getMessage()` e emite `warn` em `org.hibernate.orm.jdbc.error`. Probe obteve o helper de SessionFactory real, com ConnectionProvider que proíbe conexão, capturou o logger em memória e passou SQLException com marcador sintético: **dois WARN, um contendo a mensagem integral**. Nenhuma informação pessoal foi utilizada ou impressa. O default `LOG_JDBC_ERRORS=true` e a categoria estão descritos no [JdbcSettings oficial](https://docs.hibernate.org/orm/7.4/javadocs/org/hibernate/cfg/JdbcSettings.html#LOG_JDBC_ERRORS).

**Cenário de risco:** corrida no cadastro com mesmo email normalizado pode ultrapassar a pré-consulta e violar a unique constraint futura. Se o driver incluir o valor conflitante no detalhe da SQLException, esse valor será logado antes da tradução 409 segura. O probe comprova o caminho de mensagem bruta; não executou essa corrida nem demonstrou vazamento real em PostgreSQL.

**Impacto:** mensagens do banco podem conter dados pessoais/valores de negócio; o sigilo HTTP e o log sanitizado do handler não impedem esse registro prévio. Falhas esperadas também geram ruído fora da correlação do advice.

**Recomendação:** controlar especificamente a emissão bruta de erros JDBC do Hibernate (por exemplo `hibernate.jdbc.log.errors=false` ou política equivalente na categoria documentada), preservando o diagnóstico sanitizado. Conferir warnings/batch/driver e outros emissores relevantes com captura, sem desabilitar todo o logging da aplicação. Teste isolado deve capturar mensagem sintética; integração futura deve verificar violações reais de constraint sem dados sensíveis nos logs.

**Complexidade:** baixa a média. **PostgreSQL:** não para bloquear o caminho confirmado; necessário para validar toda a cadeia de falha real. **Antes da Fase 2:** incorporar a proteção ao gate inicial de persistência; não usar dados pessoais antes dessa revalidação. Não é regressão comprovada do código do advice; o alcance da proteção anterior era limitado a ele.

## 7. Avaliação arquitetural

Packaging plano aderente aos 16 packages aprovados, sem subpackages de contexto ou módulos artificiais. Nenhum import do domínio para application/web/config encontrado. Repositories/projeções conhecem entidades/valores de domínio, não DTOs da aplicação; SaldoProjection/TotalRecebidoProjection são convertidos nos serviços. Exceções de domínio não carregam HTTP.

Controllers concentram binding/validação/status; serviços coordenam regras, autorização e transações; entidades protegem estado; config compõe segurança/OpenAPI. Dashboard → Venda/Estoque, Venda → Usuário/Cliente/Estoque/Recebimentos e Estoque → Produto não formam ciclo de serviços. Acoplamentos JPA/Spring Data no domínio e associações Lote→Produto são escolhas aprovadas do monólito, não motivo para reescrita.

Construtores/@Bean são os pontos de DI. Atributos privados/coleção não modificável e ausência de setters de versão/snapshots são efetivos. IDs atribuídos/Persistable, acesso JPA por campo e construtores protegidos mantêm compatibilidade declarativa com proxies. Formatação convencional e extrações pequenas tornam a ordem dos efeitos legível. Não encontrado código morto/duplicação relevante que justifique apontamento adicional; similaridade entre filtros de cadastros e DTOs não exige abstração comum.

## 8. Avaliação de segurança

- JWT HS256 com segredo Base64 externo de ao menos 32 bytes; emissão de 15 minutos, exp/issuer/audience/nbf validados. Perfil/atividade consultados no servidor a cada autenticação; papéis não são aceitos do payload do token para conceder acesso. REAUD-001 limita o tratamento de tokens sem identidade.
- BCrypt custo 12, limite UTF-8 de 72 bytes antes do encode/matches; senha/hash ausentes dos DTOs e @JsonIgnore também no getter. Login inexistente usa hash dummy; resposta de credenciais é genérica. Teste BCrypt real e testes negativos/limites atuais passaram.
- ADMIN nas escritas de catálogo/estoque, usuários, cancelamento e estorno; VENDEDOR limitado ao dono de vendas/recebimentos. Operador.exigirDono e filtro por usuarioId cobrem consultas/listas; métodos comerciais revalidam operador sob lock. Não identificado bypass de autorização nos fluxos revisados.
- Último administrador: UsuarioService.editar bloqueia todos os usuários ordenados e conta admins ativos antes da alteração (`81–90`); sem exclusão física. Garantia concorrente requer o teste F2-17, não é provada por mock.
- LoginLimiter é sincronizado, local, 10/IP/60 s e capacidade 10.000, com remoção de expirados; usa remoteAddr, não X-Forwarded-For arbitrário. Distribuição/proxy/clock operacional ainda precisam de validação no ambiente futuro; não são defeito por si só no MVP mono-processo.
- Stateless, sem sessão/cookies/form/basic, CSRF desabilitado coerente com Bearer; CORS com origens exatas, wildcard descartado, credenciais false. Testes reais de origem e ausência de sessão passaram. Efetividade de health/TLS/proxy em servidor completo permanece futura.
- Configuração externa sem fallback de segredo; .env.example sem valores secretos; health sem detalhes, probes false e apenas health exposto. OpenAPI/Swagger exigem ADMIN na chain. Nenhum endpoint público de cadastro.
- Consultas parametrizadas/Specifications e escape de curingas LIKE; não identificada concatenação de entrada em SQL/JPQL. Textos livres não são renderizados como HTML pelo backend; não há justificativa para sanitização destrutiva genérica.
- Advice retorna mensagens seguras/eventId e não registra Throwable. REAUD-003 impede estender essa conclusão aos logs do ORM. Consulta OSV atual limitada à seção 4; suporte ativo não certifica segurança total.

## 9. Avaliação das regras de negócio

| Fluxo | Evidência atual e avaliação |
|---|---|
| Produtos/clientes | DTOs limitam textos/valores, SKU normalizado, inativação sem delete. Produto.atualizar preserva perecibilidade imutável; Cliente.atualizar valida versão antes de campos/auditoria. Proteção autor/perfil vem do principal do servidor. |
| Entrada/lote | EstoqueService.entrada:74–102 bloqueia produto ativo, exige quantidade/custo e validade quando perecível, verifica fabricação≤validade, reutiliza código apenas com custo/datas iguais e movimenta saldo inicial zero. Vencido pode entrar, mas não é vendável. |
| Ajuste/perda | ajustar:105–118 exige motivo, delta não zero e AJUSTE/PERDA negativa; bloqueia produto antes do lote. Lote.movimentar usa soma exata e rejeita saldo negativo antes de atribuir. |
| FEFO | alocar:121–161 bloqueia produtos ordenados, revalida atividade, carrega lotes sob lock e ordena validade/nulos por último/ID. Ignora vencidos/zero; divide alocação sem alterar saldo. baixar revalida vendabilidade/data antes da saída. |
| Venda/snapshots | VendaService agrupa duplicatas com soma exata e preço coerente; preço padrão lido sob lock; item recebe custo/preço imutáveis; total calculado no servidor. Persiste itens antes de movimentos que os referenciam. Cliente obrigatório se não houver integralidade inicial. |
| Recebimentos | Repetição antes de elegibilidade de novo pagamento; soma só RECEBIDO; não excede total; anônimo precisa quitar. Cliente permite parcial. Sem operação bancária/reembolso real. |
| Estorno/cancelamento | ADMIN, motivo/autor/instante; estorno conserva valores/histórico. Cancelar exige ausência de pagamentos válidos, devolve estoque uma vez e zera saldo de cancelada. Repetição conserva primeiro evento. |
| Indicadores | VendaRepository:22–35 filtra CONFIRMADA e RECEBIDO; custo vem do snapshot; faturamento/custo por data da venda, recebimentos por data própria; saldo atual sem limite de período; dono em todos os agregados. Dashboard usa intervalo local inclusivo e REPEATABLE_READ. |
| Dinheiro/quantidades | BigDecimal/numeric(19,2), limite 17 inteiros+2 decimais, sem arredondamento silencioso; Math.addExact para soma inteira. Não encontrado uso de double/float em cálculos monetários. |
| Idempotência | Chave ASCII 1–100, hash SHA-256 canônico de itens agrupados/ordenados e pagamento normalizado. Venda por operador/chave; pagamento por venda/operador/chave; chave divergente 409. Recuperação ocorre em nova transação após falha de integridade. |

Fluxos reais em memória de FluxoIsoladoTest/RecebimentosAnonimosTest verificam FEFO, snapshots, saldos e estados. Não se presume que SUM/EXISTS, constraints ou rollback produzam esses resultados em PostgreSQL antes da seção 13. Não encontrado novo defeito comprovado de cálculo financeiro/estoque nesses fluxos.

## 10. Avaliação da persistência e transações

Oito entidades + Registro: UUID, auditoria, enums STRING, valores monetários 19,2, versões privadas em Cliente/Lote/Venda. ItemVenda.venda LAZY; Venda.itens tem cascade PERSIST, sem remoção destrutiva; Lote.produto/MovEstoque.lote são EAGER deliberados. Identificadores escalares exigem FKs futuras, conforme especificação; sua ausência física nesta fase não é apontamento.

MapeamentoTest construiu o modelo no Hibernate **7.4.15.Final**, compilou todas as @Query/countQuery dos repositories declarantes e verificou proxies/IDs sem inicializar nem obter conexão. Mappers regenerados usam getters, inclusive Cliente.version, sem serializar entidades nos contratos. Isso verifica compatibilidade declarativa; não executa SQL, queries derivadas/Specifications, tipos JDBC, callbacks/cascatas ou schema validation.

VendaService usa TransactionTemplate REQUIRES_NEW, incluindo captura de falha de integridade fora da tentativa revertida. Serviços internos de bloqueio/alocação/baixa/devolução/recebimento usam MANDATORY; operações públicas de cadastros/estoque têm @Transactional de escrita; consultas são readOnly; Dashboard usa REPEATABLE_READ. Chamadas internas privadas operam na transação já aberta; não foi encontrada dependência de iniciar nova transação por self-invocation nesses fluxos.

Ordem rastreada: comercial bloqueia operador, depois venda quando existente; estoque bloqueia produtos por UUID antes dos lotes; alocação por produto já protegido; baixa reusa os locks; devolução bloqueia produtos antes dos lotes. Usuario.editar bloqueia a lista ordenada sem adquirir posteriormente locks comerciais. Não identificado ciclo demonstrável nos fluxos examinados, mas ausência de deadlocks/atualizações perdidas **não foi homologada**.

Idempotência possui defesa por lock e unicidades declaradas. Recuperação de DataIntegrityViolationException é ampla, porém só retorna repetição se localizar original com hash compatível; não encontrado sucesso indevido sem original. Flush/commit real e tradução pelo Spring/Hibernate 7 ainda podem revelar falhas que o TM simulado não cobre.

Paginação limita size a 100, com ordenação estável; agregados de saldo usam ordenação própria por ID, evitando ordenar por campo não agrupado. Listagem de vendas não percorre itens nem histórico financeiro. EAGERs e countQueries permanecem candidatos à medição, sem estimativa inventada de performance. Constraints, índices, FK/versões e SQL efetivo são gates da Fase 2.

## 11. Avaliação dos contratos REST

Os 19 caminhos/25 operações mantêm DTOs específicos, status 201/200 na criação/repetição, 400 validação, 401/Bearer, 403, 404, 409, 405/Allow, 415/406 e 429 no login. Não há entidade como entrada/saída dos controllers; total/operador/hash não são aceitos do consumidor; campos desconhecidos são rejeitados.

Inteiros fracionários e versão inválida são 400; ausência/null em quantidades vira zero apenas no binding, sendo rejeitada pela validação. Delta zero é rejeitado no serviço. PATCH de cliente exige version; demais PATCHes preservam semântica documentada de ignorar null/omissões. Valores monetários BigDecimal, datas ISO, nomes camelCase e extensões ProblemDetail no nível superior passaram nos testes Jackson 3; trailing tokens são rejeitados.

OpenAPI real inclui campos obrigatórios, segurança, idempotência, headers, 429 e eventId nas 25 respostas 500; não contém senhaHash/payloadHash. Não houve alteração intencional ou regressão documental nesta atividade; nenhuma mudança de contrato foi implementada. A coerção de REAUD-002 é discrepância atual entre schema e comportamento, sem evidência de que tenha surgido na migração. O escape de REAUD-001 não segue o contrato de erro de autenticação.

## 12. Avaliação da qualidade dos testes

A suíte tem asserções efetivas de valores, identidades, auditoria, estados, ordem de chamadas, ausência de save/duplicação e corpos de sucesso. Filtros de segurança, assinatura/decoder, Bean Validation, Jackson e OpenAPI são reais no slice; BCrypt real verifica custo/correção. Os mocks do contexto não substituem filtros nem concedem papéis diretamente sem passar pelo JWT.

Os testes de anonimato e fluxo isolado integram serviços reais e alteram entidades por operações de domínio; fixtures refletem apenas identidade/versão ORM. Regressões de encapsulamento/sigilo adicionam valor. Não encontrado teste de sucesso de contrato cujo único suporte seja mock retornando null nos fluxos anteriormente apontados.

Limites concretos:

- Repositories e PlatformTransactionManager simulados não validam dirty checking, flush, constraints ou rollback. Verificar commit/rollback no mock prova coordenação, não persistência.
- VendaListagemTest fornece projeções prontas; comprova chamada em lote/cálculos, não o resultado SQL. Criteria mocks verificam criação dos filtros, não sua execução/conjunção no PostgreSQL. MapeamentoTest compila HQL, sem SQL, queries derivadas ou paginação efetiva.
- DashboardServiceTest:27–35 usa mocks sem conteúdo para verificar datas/chamadas; não prova corpo completo nem agregações reais. VendaServiceTest.indicadoresUsamDonoECustosHistoricos verifica aritmética/parâmetros com somas preparadas. Essas asserções são válidas dentro de seus objetivos, sem promovê-las a homologação financeira.
- Não há regressão persistida para JWT sem sub, coerções enum/boolean e logging JDBC, justamente os três contraexemplos encontrados. Outros negativos úteis ainda não completos: todos os casos de bloqueioOperador/perfil desatualizado, promoção/rebaixamento concorrente e corpus de entradas inválidas. Não se afirma cobertura exaustiva ou cria novo apontamento genérico por isso.
- CORS/Actuator/container completo, inicialização e cadeia real de exceções JDBC ficam na próxima fase. Nenhum teste foi removido, desabilitado, enfraquecido ou acrescentado nesta reauditoria.

## 13. Matriz consolidada de validações da Fase 2

**Todos os cenários abaixo estão PENDENTES e NÃO FORAM EXECUTADOS.** Exigem autorização futura, PostgreSQL real (alvo especificado: 17), driver/BOM atuais e dados exclusivamente sintéticos. P0 = gate de integridade/segurança; P1 = qualidade operacional/desempenho após os gates de integridade. Prioridade de teste não é severidade de apontamento.

Estratégia comum recomendada: ambiente PostgreSQL descartável/isolado e schema criado somente pelas futuras migrations; repositories/serviços/proxies Spring reais. Concorrência com duas ou mais conexões/transações independentes e barreiras/latches determinísticos, nunca apenas sleeps. Verificações após commit/rollback por nova transação/contexto, evitando o cache de primeiro nível. Não substituir por H2. Isto é planejamento, não provisão de ambiente.

| Cenário / objetivo | Pré-condições | Resultado esperado | Prioridade | Dependência de migration/constraint | Estratégia de integração recomendada |
|---|---|---|---|---|---|
| **F2-01 — inicialização integral:** validar Boot 4.2, auto-configurações JPA/Flyway/security/Actuator | PostgreSQL vazio, env sintético, migrations/bootstrap futuros | Aplicação inicia sem erro de bean/JPQL/schema; health sem dados internos; docs restritos a ADMIN | P0 | Todas as migrations e bootstrap | Iniciar contexto/HTTP real com datasource real; exercitar login/health/rota protegida; repetir com configuração obrigatória ausente para falha segura. |
| **F2-02 — Flyway e schema validation:** banco vazio/reinício | Migrations versionadas e ddl-auto=validate | Primeira aplicação cria schema; reinício não perde dados; drift/checksum/coluna ausente impedem início; clean continua proibido | P0 | Histórico Flyway, tipos/nomes/versões de todas as tabelas | Migrar do zero, reiniciar e validar; provocar drift somente em banco de teste; conferir metadados reais, sem create/update automático. |
| **F2-03 — constraints:** null/check/unique | Schema final e fixtures de fronteira | Rejeitar email/SKU normalizados duplicados, lote produto/código repetido, saldo negativo, item/valor inválido, delta zero e sinais incoerentes; dinheiro 19,2 preservado | P0 | NOT NULL; uniques; CHECKs de quantidade/valor/estado/sinais/datas e versões quando definidos | Escritas válidas e inválidas controladas, incluindo bypass dos serviços no teste; conferir SQLState/409 seguro e ausência de efeito parcial. Regras entre linhas continuam nos serviços. |
| **F2-04 — integridade referencial:** associações e UUIDs escalares | Registros pai/filho para todos os vínculos | Nenhum órfão em venda/usuário/cliente, item/lote/produto, pagamento/venda/usuário, movimento/item/usuário e auditoria; preservar histórico sem cascata destrutiva | P0 | FKs também para referências escalares; política de auditoria/bootstrap explicitada | Inserir referências inexistentes, tentar remover pais referenciados em transação de teste e confirmar rejeição; conferir item.produto/lote.produto na coordenação. |
| **F2-05 — bootstrap de usuários:** primeiro admin e reinício | Implementação futura; banco vazio/sem admin/com admin; env sintético | Admin único inicial, BCrypt real, sem senha padrão/duplicação; ausência de configuração necessária falha segura; reinício não altera credencial | P0 | Tabela usuario, unique email e protocolo concorrente futuro | Primeiro startup, reinícios e dois bootstraps simultâneos controlados; capturar logs para não conter senha/hash/email; não expor endpoint público. |
| **F2-06 — hidratação:** entidades privadas/proxies/tipos | Oito entidades persistidas com relações, enums, nulls/datas/valores | Campos/getters corretos após clear/reload; UUID de proxy sem SQL extra; DTOs montados no limite transacional com OSIV false | P0 | Mapeamentos físicos UUID, timestamp/date, enum, numeric e FKs | Persistir/flush/clear/load, conferir cada entidade e DTO; medir inicialização das relações; fechar contexto antes de serializar DTO pronto. |
| **F2-07 — Persistable e callbacks:** detecção de novos e auditoria | Registro novo, depois persistido e recarregado | Novo usa persist; PostPersist/PostLoad tornam isNew false; PreUpdate atualiza instante; identidade/createdAt/createdBy preservados | P0 | PK e colunas de auditoria | Exercitar save/flush/reload/save e SQL emitido; comparar identidade e timestamps; testar entidade já carregada sem insert/merge indevido. |
| **F2-08 — dirty checking:** saldo/cadastros/estados | Entidades gerenciadas; operações reais de movimentar/editar/estornar/cancelar | Atualizações persistem sem setter/save artificial; auditoria e versões corretas; rollback restaura banco | P0 | Colunas e versões de Cliente/Lote/Venda | Alterar via serviços/proxies, flush/commit/clear e recarregar; repetir com falha; incluir PATCH sem alteração efetiva e retorno de version após flush. |
| **F2-09 — cascatas e ordem de persistência:** venda → itens → movimentos | Venda nova com dois lotes e IDs pré-alocados | Cascade PERSIST grava itens; movimentos referenciam itens existentes; coleção ordenada/histórico íntegros após reload | P0 | FK item→venda e movimento→item/lote | Confirmar venda, forçar flush em pontos previstos, recarregar e cancelar; conferir ausência de remoção de itens/pagamentos por cascata. |
| **F2-10 — versionamento otimista de clientes:** impedir perda de atualização | Duas transações leem a mesma versão; consumidores guardam versão anterior | Uma atualização efetiva vence; outra conflita 409; PATCH stale já rejeitado antes da mutação; sem incremento manual/perda silenciosa | P0 | cliente.version bigint NOT NULL/default 0/CHECK ≥0 | Entrelaçar edições de campos iguais/distintos, desativação/reativação; validar UPDATE condicional/versão da resposta e rollback de campos/auditoria; incluir versão válida/ausente/inválida. |
| **F2-11 — locks pessimistas:** retenção e leitura atual | Duas conexões, mesmo produto/lote/venda/operador | Segunda escrita aguarda fim da primeira e usa estado atual; locks duram toda a transação; falhas traduzidas com segurança | P0 | PKs/índices/FKs; comportamento do dialect | Barreiras após aquisição, alteração/commit/rollback da primeira e continuidade da segunda; conferir PESSIMISTIC_WRITE e propagação MANDATORY pelos proxies reais. |
| **F2-12 — concorrência de vendas:** evitar sobrevenda | Saldo 10, dois vendedores distintos, pedidos de 8 em chaves diferentes | Uma venda confirma, outra falha; saldo final 2, sem venda/itens/movimentos da rejeitada | P0 | Constraints de saldo, FKs e protocolo de locks | Disparar serviços reais em transações independentes; repetir várias vezes com barreira, conferir estoque e soma de deltas por nova transação. |
| **F2-13 — concorrência de estoque:** entrada/ajuste/perda/devolução/preço/atividade | Produto/lotes compartilhados e alterações concorrentes | Sem lost update/saldo negativo; snapshots coerentes sob lock; nenhuma mudança parcial; ordem sem deadlock nos cruzamentos testados | P0 | Versão de lote, checks de saldo/delta e uniques de lote | Cruzar operações em múltiplos produtos/lotes e ordem de payload invertida; incluir entrada no mesmo código e divergência de custo/datas; medir bloqueios/deadlocks. |
| **F2-14 — FEFO após espera/virada de dia:** validade efetiva | Lotes vencidos/hoje/futuros/null e desempate por ID; Clock controlável | FEFO com nulos por último e validade inclusiva; revalidação após lock/antes da baixa; falha não deixa saída parcial | P0 | Datas/índice a avaliar; locks de produto/lote | Segurar lock, avançar relógio local e liberar; conferir alocação ou rejeição segura, saldos e custos; incluir produto inativado enquanto outra transação aguarda. |
| **F2-15 — recebimentos concorrentes:** não exceder total | Venda 100, dois recebimentos novos de 70 por operadores habilitados | Soma válida ≤100; um 201 e outro 409 no cenário; sem lançamento da rejeição | P0 | pagamento unique/valor positivo/FKs; lock da venda | Concorrer dono/ADMIN com chaves distintas; conferir totais e histórico em novo contexto; repetir anônima, que só aceita quitação integral. |
| **F2-16 — estorno/recebimento/cancelamento concorrentes:** consistência financeira/estoque | Venda com pagamentos e saldo conhecido | Sem parcial anônimo novo; estorno mantém histórico; cancelamento apenas sem recebido válido e devolve estoque uma vez; repetição não reaplica efeito | P0 | FKs/estados e locks comerciais | Cruzar estorno×recebimento, estorno×cancelamento e dois cancelamentos; conferir auto-flush/visibilidade das agregações e estado após commit. |
| **F2-17 — último administrador sob concorrência:** preservar acesso administrativo | Exatamente dois ADMIN ativos e requisições já autenticadas | Nunca persistir zero admins ativos; uma remoção de papel/atividade deve conflitar; operador bloqueado comercialmente revalida papel/atividade | P0 | usuario e consulta ordenada com lock; bootstrap concorrente | Dois updates simultâneos removendo admins diferentes/si próprios; barreiras independentes; conferir estado final por nova transação, inclusive após espera. |
| **F2-18 — idempotência real de venda:** unicidade e recuperação | Mesmo operador/chave; payload igual e divergente | Igual: uma criação e repetição do mesmo ID, sem nova baixa; diferente: 409; recuperação só depois da transação falha | P0 | uk_venda_usuario_chave e FKs | Concorrer chamadas normais; para alcançar fallback defensivo apesar do lock por operador, forçar competidor persistente controlado no teste, sem desabilitar locks do produto. Conferir nova transação utilizável após unique violation. |
| **F2-19 — idempotência real de pagamento:** chave/escopo/payload | Mesma venda/operador/chave, incluindo original estornado/cancelada | Uma gravação; repetição retorna original; divergência 409; nenhum pagamento duplicado ou excesso | P0 | uk_pagamento_idempotencia; decidir NOT NULL de chave/hash e alinhar JPA | Mesma estratégia de corrida/fallback de F2-18; incluir ausência do original e conflito não idempotente; conferir isolamento entre operadores e vendas. |
| **F2-20 — rollback transacional conjunto:** falhas tardias | Fluxo de venda com baixa e pagamento inicial | Falha após flush/baixa/recebimento não deixa venda, itens, movimentos, pagamento nem saldo parcial | P0 | Todas as tabelas/FKs/checks; TM/JPA reais | Injetar falha de teste em pontos após efeito/flush e antes do commit; consultar por conexão/contexto novo. Não usar apenas verify(rollback). |
| **F2-21 — falha no flush/commit e tradução:** erro seguro | Constraint/versão/conexão de teste provocam falha tardia | 409 quando conflito esperado; 500 seguro com evento quando inesperado; banco consistente e transação seguinte funcional | P0 | Constraints/versões; tradução Spring/Hibernate 7 | Provocar falha real de flush/commit, verificar exceção encadeada/HTTP/corpo/headers e ausência de retry indevido; verificar valor de versão devolvido apenas no sucesso. |
| **F2-22 — JPQL, Specifications e paginação:** filtros efetivos | Dados com donos/datas/canais/status/cliente/nome/ativo variados | Resultados/count/ordem corretos em todas as páginas; sem vazamento de dono; escape !/%/_; limites e páginas vazias coerentes | P0 | Repositories reais e schema; índices não definem semântica | Exercitar endpoints/serviços e consultas derivadas reais; usar resultados esperados independentes dos predicados construídos; abranger estoque/saldos/alertas/movimentos. |
| **F2-23 — contagem SQL na listagem de vendas:** validar AUD-005 | Páginas 0/1/20/100, múltiplos pagamentos e estornos | Uma agregação para IDs da página não vazia; nenhuma para vazia; sem histórico/itens por venda na lista; count/paginação contabilizados separadamente | P1 | Não exige índice novo para comprovar padrão; migrations básicas | Capturar statements/Statistics sem bind values sensíveis; limpar caches entre medições; comparar crescimento de SQL e detalhar otimizações de count do Spring Data. |
| **F2-24 — EAGER e N+1 restante em estoque:** medir antes de mudar fetch | Páginas de lotes/movimentos com relações repetidas e distintas | Quantificar joins/queries/memória; acesso aos DTOs sem exceção fora da sessão; qualquer otimização futura mantém locks/contratos | P1 | Índices nas FKs; fetch atual preservado | Contar SQL real de listagens/ajustes/detalhes; comparar cardinalidades. Não declarar necessidade de trocar todos os EAGER sem essa evidência. |
| **F2-25 — agregações financeiras e reconciliação:** resultados SQL reais | Vendas confirmadas/canceladas, pagos/parciais/estornados, datas de venda/recebimento distintas | SUM/EXISTS excluem canceladas/estornados; saldo atual correto, lucro = faturamento−custo snapshot; lista/detalhe/dashboard conciliam | P0 | Numeric/estados/FKs; consultas atuais | Tabela de resultados esperados calculada independentemente; executar todas as queries e operações na mesma/na próxima transação para verificar auto-flush e snapshots. |
| **F2-26 — precisão e limites temporais:** persistir sem truncar | Valores 19,2/limites; UTC e datas locais nas bordas do período | Nenhuma perda monetária; escala conforme contrato; intervalos locais inclusivos e timestamp do banco compatível com serialização | P0 | Tipos numeric/date/timestamp/precisão e checks | Round-trip persist/clear/load/HTTP, centavos/limite/excesso e meia-noite local; alteração de catálogo não muda snapshots históricos. |
| **F2-27 — planos de execução e índices:** desempenho fundamentado | Volume/cardinalidade sintéticos representativos e queries reais | Planos/latência documentados; índices justificados para filtros/joins/FKs, sem índice genérico em toda coluna | P1 | Revisar índices de venda, pagamento, item, lotes/movimentos e FKs escalares | EXPLAIN (ANALYZE, BUFFERS) em ambiente de teste; avaliar pagamento(venda_id,status), venda(usuario_id,data_venda), validade/saldo e histórico; comparar antes/depois. |
| **F2-28 — logging e autenticação no contexto integral:** verificar REAUD-001/003 e segurança operacional | Correções futuras, datasource/serviços reais e logger capturável | JWT inválido 401/Bearer; inativo/alteração de perfil efetivos; conflitos JDBC sem mensagem/dado sensível; 500 correlacionado uma vez | P0 | Dados de usuário/constraints; proteção de log a implementar | HTTP completo e captura de todos os loggers relevantes, provocar duplicate/check/optimistic failures sintéticos; conferir health/docs/CORS/ausência de sessão e falha de bootstrap sem credenciais nos logs. |
| **F2-29 — reinício e recuperação de dados:** continuidade básica | Base sintética populada e backup/restore futuro isolado | Schema/versão Flyway, contagens, vínculos, saldos e acesso administrativo preservados | P1 | Migrations completas e política futura de backup | Reiniciar aplicação/banco de teste e ensaiar dump/restore isolado; reconciliar antes/depois. Nenhum backup/restore foi executado agora. |

Cliente.version deverá seguir `bigint NOT NULL`, inicial/default 0 e CHECK ≥0, sem índice isolado necessário além da PK. Revisar também versões de Lote/Venda. Unicidades de idempotência só protegem o escopo previsto se as colunas necessárias não forem nulas; Pagamento.chaveIdempotencia/payloadHash têm nullability JPA permissiva hoje, embora o serviço sempre as preencha. Decidir/alinhar na futura migration, sem afirmar bypass atual pelos endpoints.

As constraints futuras devem complementar, não substituir, regras entre linhas/tabelas (somatório de recebidos, cliente para prazo, saldo/movimentos e último admin). FKs isoladas não comprovam que item.produto corresponde a lote.produto; o teste de fluxo deve conferir essa coerência. Índices adicionais são hipóteses a medir, não migrations aprovadas por esta auditoria.

## 14. Riscos residuais

1. **Novos pontos em aberto:** REAUD-001/003 devem ser tratados prioritariamente antes da homologação integral; REAUD-002 antes do aceite/integração dos consumidores. Nenhuma correção foi implementada. O risco JDBC é potencial no uso real, não incidente confirmado.
2. **Persistência sem homologação:** metadados/JPQL/proxies aprovados não comprovam SQL, schema, constraints, hidratação, callbacks, cascatas, dirty checking, versão ou rollback. A matriz inteira continua pendente; ausência planejada desses artefatos não reprova a Fase 1.
3. **Concorrência/idempotência:** código possui estratégia coerente, mas depende dos locks/isolamento/constraints reais e de propagação pelos proxies. TM mockado não produz garantia transacional. Timeouts/deadlocks e falhas tardias precisam de critérios de retry controlados após observação, sem acrescentar retries genéricos nesta etapa.
4. **Desempenho:** listagem financeira removeu o padrão original no serviço; EAGERs, count/paginação, histórico de detalhe e planos/índices ainda não foram medidos. Não há percentual de ganho ou número total de SQL homologado.
5. **Operação/segurança:** suporte e base OSV são temporais; revalidar patches/advisories antes da homologação. Validator 9.1 é a versão do BOM; atualizações devem preservar compatibilidade. Logs de bibliotecas, health, proxy/IP real, CORS e limites do servidor completo precisam de revalidação no ambiente futuro. Limitador local não equivale a proteção distribuída.
6. **Testes:** 188 execuções úteis não significam cobertura integral; os probes encontraram casos fora da suíte. Artefatos em target e /tmp são temporários e não substituem regressões persistidas a serem implementadas sob autorização futura.

## 15. Parecer técnico final

**APROVADO COM RESSALVAS PARA A FASE 2.**

Fundamentos: build limpo independente com 188 testes ativos/aprovados; leitura integral de fontes/testes; 13 problemas originais resolvidos no escopo isolado; arquitetura simples e aderente; preservação observável das regras, DTOs, encapsulamento e proteções transacionais declaradas; stack em linha OSS ativa. Não foi identificada falha CRÍTICA/ALTA ou defeito comprovado de cálculo/estoque que inviabilize preparar integração com dados sintéticos.

As ressalvas são concretas: corrigir e acrescentar regressões para os três novos pontos, priorizando autenticação/logging; executar os gates P0 da matriz antes de declarar homologação; medir os P1 antes do aceite operacional/desempenho. REAUD-001 não permite afirmar que qualquer JWT inválido retorna 401; REAUD-003 impede afirmar sigilo global dos logs; REAUD-002 impede declarar conformidade estrita de todos os tipos de entrada com o OpenAPI.

A classificação permite preparar a próxima fase com essas pendências explícitas; **não aprova produção, não homologa PostgreSQL e não autoriza iniciar a Fase 2 automaticamente**. Não se recomenda reescrever a arquitetura nem adicionar abstrações para resolver os pontos localizados.

Conferência final por SHA-256 dos **123 arquivos preexistentes fora de target/.git**: nenhum modificado, removido ou novo além deste relatório. Fontes, testes, dependências, configurações e documentos históricos preservados. Manifesto anterior em `/tmp/bwserp-reauditoria-1bjsb1n_/manifest-before.json`. Artefatos descartáveis do build foram regenerados pelo comando clean verify autorizado.

Reauditoria encerrada. Aguardar novas instruções; nenhuma correção ou Fase 2 iniciada.
