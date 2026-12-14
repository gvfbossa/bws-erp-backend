# Auditoria técnica do backend BWS ERP

Data: **07/12/2026**. Estado: **concluída**. Escopo: backend, Fase 1.
Nenhuma correção implementada; fontes e contratos REST preservados.

## Resumo executivo

O backend tem uma base coerente para a Fase 1: organização por responsabilidade,
DTOs explícitos, autorização no servidor, valores monetários em BigDecimal,
FEFO, snapshots históricos e coordenação transacional explícita. O build limpo
passou com **60 testes, zero falhas, erros ou ignorados**.

Foram identificados **13 apontamentos: 0 CRÍTICOS, 1 ALTO, 7 MÉDIOS,
3 BAIXOS e 2 MELHORIAS**. Os defeitos funcionais mais relevantes são a conversão
silenciosa de quantidades fracionárias em inteiros e a aceitação de novo
recebimento parcial em venda anônima após estorno. Também foram reproduzidos
retornos 500 para erros de negociação HTTP. Há riscos delimitados na validação
de expiração JWT, concorrência de edição de clientes e desempenho de consultas.

O resultado dos testes é válido para o escopo isolado. Não constitui homologação
de persistência, concorrência ou rollback no PostgreSQL. A ausência do banco,
migrations e bootstrap persistente é uma pendência planejada da Fase 2,
**não um defeito da Fase 1**. Recomenda-se corrigir os defeitos funcionais e
fechar as lacunas de testes antes da homologação com persistência.

## Escopo e metodologia

1. Leitura integral de AGENTS.md, ARCHITECTURE.md, IMPLEMENTATION_REPORT.md e
   PACKAGING_REFACTORING_REPORT.md; também README, REQUIREMENTS, BUSINESS_RULES,
   DATA_MODEL, API_CONTRACT, ACCEPTANCE_CRITERIA, PHASE_1_BACKEND,
   IMPLEMENTATION_PLAN, PROMPT, FRONTEND e PACKAGING_ANALYSIS.
2. Leitura direta de **todos os 65 arquivos Java de produção e dos 14 arquivos
   Java de testes**, sem restringir a análise aos relatórios anteriores.
   Conferidos também pom.xml, application.yml, .env.example, .gitignore,
   Maven Wrapper e seus scripts, mappers gerados e OpenAPI regenerado.
3. Rastreamento dos fluxos de autenticação, cadastros, entrada/ajuste/perda,
   alocação/baixa/devolução, venda, recebimento, estorno, cancelamento e dashboard.
   Revisados imports entre camadas, DTOs, enums, queries, locks e transações.
4. Build Maven limpo e testes existentes; probes adicionais temporários,
   usando as dependências existentes, MockMvc e mocks, sem modificar src/.
5. Conferência externa pontual do suporte da versão Boot e da semântica HTTP.
   Não foi executado scanner de CVEs/SCA; não se afirma ausência de
   vulnerabilidades em dependências nem se atribui CVE sem evidência.

Os apontamentos distinguem **defeito comprovado**, **risco potencial**,
**lacuna de testes** e **melhoria opcional**. A severidade considera impacto
plausível no MVP interno, sem pressupor exposição pública ou grande escala.
Complexidade: baixa = alteração localizada; média = coordenação de fluxo ou
vários testes; alta = mudança transversal. Não são estimativas de horas.

Nas localizações abaixo, arquivos de produção são relativos a
`src/main/java/br/com/bossawebsolutions/bwserp/` e testes a
`src/test/java/br/com/bossawebsolutions/bwserp/`. As linhas correspondem ao
código auditado nesta data. O relatório foi salvo incrementalmente durante a
leitura, execução do build e confirmação das evidências.

## Diagnóstico geral

| Área | Diagnóstico fundamentado |
|---|---|
| Arquitetura | Packages planos aderentes ao padrão vigente. Domínio não importa application, web ou config. Repositories/projeção não dependem de DTOs. Exceções de domínio não carregam HTTP. Config compõe adaptadores web de segurança, conforme arquitetura. Sem necessidade de interfaces por serviço ou novos módulos. |
| Dependências | Coordenação Dashboard → Venda/Estoque; Venda → Usuário/Cliente/Estoque/Recebimentos; Estoque → Produto. Sem ciclo de serviços encontrado. Lote → Produto e consultas Venda/Pagamento são acoplamentos deliberados já documentados. |
| Injeção | Beans de produção recebem dependências por construtor ou parâmetros dos métodos @Bean; @Value está nos parâmetros. O teste MVC usa injeção por campos, contrariando o critério solicitado (AUD-007). Testes unitários instanciam os objetos explicitamente. |
| Segurança | JWT HS256 com segredo externo Base64 de pelo menos 32 bytes, emissor/audiência e expiração dos tokens emitidos em 900 segundos; BCrypt custo 12 e limite de 72 bytes UTF-8. Usuário ativo/perfil consultado em cada autenticação; sem registro público, cookie de autenticação ou identidade aceita do payload. Risco residual em AUD-004. |
| Autorização | Escritas administrativas protegidas no filtro e/ou serviço; propriedade aplicada em consulta, recebimento e listagem de vendas. Dashboard limita indicadores ao vendedor e compartilha estoque, conforme especificação. Não foi encontrado bypass comprovado de perfil ou propriedade. |
| Entradas e exposição | DTOs validados, campos desconhecidos rejeitados, paginação até 100, buscas parametrizadas e escape de curingas LIKE. Nenhuma SQL dinâmica por concatenação de valores, segredo real, hash de senha ou entidade serializada nos contratos foi encontrado. A coerção numérica é uma falha efetiva (AUD-001). Textos livres não exigem remoção indiscriminada de HTML em uma API JSON; a futura interface deverá tratar saída como texto. |
| API | 19 paths e 25 operações OpenAPI; schemas explícitos sem colisões observadas, sucesso idempotente 201/200 e ProblemDetail. Há lacunas de HTTP e documentação (AUD-003, 009 e 010). CSRF desabilitado é coerente com bearer sem cookies; CORS usa allowlist. |
| Estoque | Entrada compara custo/datas do lote; perecível exige validade, lote começa com zero. Ajuste exige motivo/delta e perda negativa. FEFO por validade, nulos ao final e ID no desempate; saldo/validade reavaliados sob locks. Soma inteira usa Math.addExact e bloqueia saldo negativo. |
| Comercial/financeiro | Quantidades agrupadas, preço padrão obtido sob lock, preço/custo copiados para item, total calculado no servidor. Venda anônima exige pagamento integral na criação. Recebimentos bloqueiam venda e limitam soma; cancelamento exige estorno e devolve uma vez; motivos/autores/instantes preservados. Exceção pós-estorno em AUD-002. |
| Indicadores | JPQL exclui canceladas/estornados, separa data de venda da data de recebimento e usa custo histórico. Saldo atual não é limitado pelo período. Lucro bruto é faturamento menos custo; não é denominado líquido. Mocks verificam parâmetros e aritmética, não os resultados SQL. |
| Persistência | UUID, enums STRING, dinheiro numeric(19,2), @Version em Lote/Venda, cascata PERSIST de itens sem remoção física. Referências escalares exigem FKs futuras. JPQL compila no Hibernate sem conexão; isso não valida SQL final, índices ou schema. |
| Qualidade | Records para DTOs e auxiliares, Java 21, transações nos serviços e sem abstrações artificiais. Serviços/entidades frequentemente comprimidos em linhas muito longas e campos mutáveis públicos dificultam manutenção (AUD-013). |

### Transações e concorrência revisadas

VendaService usa TransactionTemplate com REQUIRES_NEW para criação, recebimento,
estorno e cancelamento. Falhas propagam para rollback; recuperação de violação
de integridade ocorre depois da tentativa revertida, em nova transação. O catch
captura DataIntegrityViolationException de forma ampla, mas só retorna sucesso
se encontrar a chave original com hash compatível; não foi comprovado sucesso
indevido quando nenhum original existe.

Fluxos comerciais bloqueiam operador antes da venda/produtos/lotes; estoque
bloqueia produtos em ordem de UUID antes dos lotes. Alocação bloqueia produtos
antes de aplicar FEFO; persistência de venda/itens antecede movimentos que
referenciam os itens. A nova consulta dos lotes na baixa ocorre quando os locks
já estão retidos. Cadastro de usuários bloqueia a lista ordenada para proteger
o último administrador. Não foi identificado ciclo demonstrável de locks nos
fluxos revisados. A efetividade dessas garantias aguarda PostgreSQL real.

Serviços internos usam MANDATORY para compartilhar a transação; dashboard usa
REPEATABLE_READ para snapshot dos indicadores. Testes unitários com `new` não
ativam esses interceptadores. Idempotência compara hash canônico, tem escopo
por operador na venda e por venda/operador no pagamento, complementada por
unicidades declaradas. Datas locais são convertidas por America/Sao_Paulo.

## Resultado da compilação e dos testes

Comando executado na raiz:

```sh
./mvnw -o -B -ntp clean verify > /tmp/bwserp-auditoria-verify.log 2>&1
```

**BUILD SUCCESS**, exit code 0. OpenJDK **21.0.7**, Maven Wrapper fixado em
**3.9.11**. Duração **9,985 s**; encerrado em **07/12/2026 12:11:41 -03:00**.
Compilados 65 fontes principais e 14 fontes de testes. Nenhum teste desabilitado.

| Classe | Testes | Falhas/erros/ignorados |
|---|---:|---|
| PaginaTest | 1 | 0/0/0 |
| LoginLimiterTest | 1 | 0/0/0 |
| AuthServiceTest | 3 | 0/0/0 |
| CadastrosTest | 3 | 0/0/0 |
| DashboardServiceTest | 2 | 0/0/0 |
| EstoqueServiceTest | 8 | 0/0/0 |
| FluxoIsoladoTest | 1 | 0/0/0 |
| RecebimentosServiceTest | 5 | 0/0/0 |
| UsuarioServiceTest | 4 | 0/0/0 |
| VendaServiceTest | 11 | 0/0/0 |
| MapeamentoTest | 1 | 0/0/0 |
| ValoresTest | 1 | 0/0/0 |
| SegurancaMvcTest | 12 | 0/0/0 |
| ErrosTest | 7 | 0/0/0 |
| **Total** | **60** | **0/0/0** |

Artefatos regenerados: `target/bwserp-backend-0.1.0-SNAPSHOT.jar`,
`target/openapi.json` e `target/surefire-reports/`. Os números acima foram
conferidos nos XML Surefire, não copiados dos relatórios anteriores.

Os testes são úteis: exercitam FEFO, custo/preço histórico, parcial/excesso,
estorno/cancelamento, propriedade, respostas de segurança e contratos de DTO.
O fluxo isolado integra serviços reais com repositories e gerenciador
transacional simulados. MapeamentoTest instala ConnectionProvider que lança
AssertionError caso uma conexão seja solicitada; compila HQL e countQueries.
Não houve SQL, DDL, H2, banco externo, Testcontainers ou inicialização integral.
Não foi medida cobertura por linhas/branches; nenhum percentual é estimado.

### Verificações adicionais executadas

Probe temporário `/tmp/BwserpAuditProbe.java`, compilado com javac e executado
com o classpath extraído do XML Surefire e o mesmo agente Mockito já disponível.
Reutilizou o slice SegurancaMvcTest por TestContextManager, sem servidor HTTP
real ou banco. Log `/tmp/bwserp-auditoria-probes.log`, exit code 0. Não integra a
contagem dos 60 testes nem foi incorporado ao código do projeto.

| Verificação | Resultado observado |
|---|---|
| Venda com quantidade JSON 1.9 | ArgumentCaptor capturou quantidade **1** no serviço; deveria rejeitar a fração. |
| POST /produtos com Content-Type application/xml | **500**, em vez de 415. |
| GET /auth/me com DTO não nulo e Accept application/xml | **500**, em vez de 406. |
| PUT /produtos autenticado | 405, **sem Allow**. |
| GET /produtos sem autenticação | 401, **sem WWW-Authenticate**. |
| JWT sintético HS256 válido, iss/aud/sub válidos, sem exp | Decoder real **aceitou**, getExpiresAt retornou null. |
| Venda confirmada sem cliente, pagamento original estornado; novo recebimento de 50 em total 100 | Serviços Venda/Recebimentos reais, com repositories/TM simulados, **aceitaram**; resumo PARCIAL, cliente null. |
| OpenAPI regenerado | Login sem resposta 429; quantidade de VendaItem não aparece em required; ausência de senhaHash/payloadHash nos schemas conferida. |

No probe de quantidade, o serviço MVC é mockado: a evidência é o valor entregue
a ele, não uma venda persistida. No cenário financeiro, o estado inicial após
estorno foi preparado em memória; não houve persistência nem rollback real.
Tokens, segredo sintético e hashes não foram impressos nos logs do probe.

## Tabela consolidada dos apontamentos

| ID | Título | Severidade | Categoria / natureza | Complexidade | Depende de PostgreSQL? |
|---|---|---|---|---|---|
| AUD-001 | Quantidades fracionárias truncadas silenciosamente | ALTO | Validação / defeito comprovado | Baixa | Não |
| AUD-002 | Novo recebimento parcial de venda anônima após estorno | MÉDIO | Negócio financeiro / defeito comprovado | Média | Não; integração posterior |
| AUD-003 | Erros 415/406 convertidos em 500 | MÉDIO | REST / defeito comprovado | Baixa | Não |
| AUD-004 | Decoder não exige expiração JWT | MÉDIO | Segurança / risco potencial confirmado no decoder | Baixa | Não |
| AUD-005 | Listagem de vendas consulta e carrega pagamentos por venda | MÉDIO | Persistência/desempenho / padrão comprovado | Média | Não para corrigir; sim para medir |
| AUD-006 | Edição de clientes sem proteção contra perda de atualização | MÉDIO | Concorrência / risco potencial | Média | Sim para provar concorrência real |
| AUD-007 | Teste MVC recebe dependências por campos | BAIXO | Arquitetura de testes / desvio comprovado | Baixa | Não |
| AUD-008 | Regressões críticas de validação e segurança ausentes | MÉDIO | Testes / lacuna comprovada | Média | Não para cenários isolados |
| AUD-009 | OpenAPI omite 429 e obrigatoriedade de quantidade | BAIXO | Contrato / defeito documental | Baixa | Não |
| AUD-010 | Respostas 401/405 omitem cabeçalhos de protocolo | BAIXO | REST/segurança / defeito comprovado | Baixa | Não |
| AUD-011 | Linha Boot sem suporte OSS | MÉDIO | Dependências / risco de manutenção | Média | Não |
| AUD-012 | Falhas inesperadas sem diagnóstico interno no advice | MELHORIA | Observabilidade / melhoria opcional | Baixa | Não |
| AUD-013 | Código excessivamente comprimido e mutabilidade ampla | MELHORIA | Manutenibilidade / melhoria opcional | Média, incremental | Não |

## Detalhamento individual

### AUD-001 — Quantidades fracionárias truncadas silenciosamente

**ALTO · Validação/negócio · Defeito comprovado.**
Localização: `application/dto/VendaDto.java:13`, `application/dto/EstoqueDto.java:10-12`,
`application/dto/ProdutoDto.java:8-10`; `src/main/resources/application.yml:19-21`.

Evidência: venda com `quantidade: 1.9` chegou ao serviço como `1` no MVC real.
Os campos int/Integer e @Min/@Positive validam o valor já desserializado;
a configuração apenas rejeita propriedades desconhecidas e mantém a coerção
float → inteiro do Jackson. Entrada, ajuste e peso usam o mesmo tipo/configuração.

Impacto: operação de estoque ou venda pode ser aceita com quantidade diferente
da enviada, comprometendo a integridade da intenção do lançamento. Total e
saldo podem ficar internamente coerentes com o número truncado, ocultando o erro.

Recomendação: rejeitar coerção de ponto flutuante para tipos inteiros na
configuração Jackson e acrescentar regressões MVC para venda, entrada e ajuste,
inclusive valores negativos. Manter campos inteiros e contrato atual.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-002 — Novo recebimento parcial de venda anônima após estorno

**MÉDIO · Regras de negócio/financeiro · Defeito comprovado.**
Localização: `application/service/VendaService.java:56-60,79-82` e
`application/service/RecebimentosService.java:29-33`.

A criação verifica cliente/pagamento integral. O recebimento posterior passa
somente ID, total e status; não verifica cliente. Probe com venda anônima de
100 e recebimento integral já estornado aceitou novo recebimento de 50,
produzindo PARCIAL sem cliente.

BUSINESS_RULES regra 3 e README exigem cliente para parcial. A decisão anterior
permite estorno anônimo para viabilizar cancelamento e uma pendência temporária;
isso não justifica aceitar um novo recebimento parcial durante essa pendência.
Impacto: reintroduz crédito sem devedor identificado e desvia do fluxo de correção.

Recomendação: na coordenação do recebimento, sob o lock da venda, impedir novo
pagamento que deixe venda anônima parcialmente paga. Preservar estorno e
cancelamento e permitir eventual quitação integral se mantida essa política.
Testar também repetição idempotente sem novo lançamento.
**Complexidade média. PostgreSQL: não para corrigir/testar a regra; validar
atomicidade depois.**

### AUD-003 — Erros de negociação HTTP convertidos em 500

**MÉDIO · API REST · Defeito comprovado.**
Localização: `web/exception/Erros.java:44-51`.

HttpMediaTypeNotSupportedException e HttpMediaTypeNotAcceptableException não têm
tratamento específico e caem em `@ExceptionHandler(Exception.class)`.
POST de produto com XML e GET /auth/me com Accept XML retornaram 500 no probe.
Impacto: erros do consumidor aparentam falha do servidor, prejudicando retries,
monitoramento e entendimento do contrato.

Recomendação: preservar os status 415 e 406 e seus cabeçalhos aplicáveis, com
tratamento compatível com negociação de conteúdo e ProblemDetail quando
possível. Adicionar testes MVC com DTO de resposta não nulo.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-004 — Decoder aceita token sem expiração

**MÉDIO · Segurança JWT · Risco potencial, aceitação reproduzida.**
Localização: `config/SegurancaConfig.java:33-35`;
`application/service/AuthService.java:21-22`.

JwtTimestampValidator valida expiração quando presente, mas a composição atual
não exige exp. JWT sintético assinado com a chave de testes, iss/aud/sub válidos
e sem exp foi aceito pelo decoder real. O login atual sempre inclui exp;
o probe não demonstra falsificação, acesso sem assinatura ou exploração por
um portador comum de token.

Impacto: o consumidor não impõe integralmente o contrato de tokens curtos;
um token emitido incorretamente por mudança futura não teria prazo obrigatório.
Recomendação: exigir exp e testar ausência, limite de expiração e expiração
válida, mantendo assinatura/issuer/audience. Não introduzir refresh token ou
revogação distribuída fora do escopo.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-005 — Consulta de pagamentos por venda na listagem

**MÉDIO · Persistência/desempenho · Padrão comprovado; custo não medido.**
Localização: `application/service/VendaService.java:68,71-77`,
`application/service/RecebimentosService.java:22-24`,
`domain/repository/PagamentoRepository.java:8`.

O map da página chama financeiro/resumo para cada venda. Cada chamada busca
todos os pagamentos e constrói seus DTOs, embora VendaDto.Lista use só valores
agregados/status. Uma página de N vendas adiciona N consultas de pagamentos,
além das consultas da página/count; o histórico carregado por venda não tem limite.

Impacto: latência e memória crescem com o número de vendas e recebimentos.
Recomendação: obter somas válidas em lote para os IDs da página e derivar status
no serviço; reservar lista completa para o detalhe. Avaliar também EAGER em
`domain/entity/Lote.java:9` e `MovEstoque.java:7`, que pode gerar carregamentos
adicionais nas listagens, sem trocar fetches indiscriminadamente.
**Complexidade média. PostgreSQL: não para corrigir; medir contagem SQL/planos
na Fase 2.**

### AUD-006 — Clientes sujeitos a perda de atualização concorrente

**MÉDIO · Concorrência · Risco potencial, não reproduzido em banco.**
Localização: `application/service/ClienteService.java:17,27-31`,
`domain/entity/Cliente.java:5-10` e `domain/entity/Registro.java:5-17`.

editar carrega por findById, altera a entidade e depende de dirty checking.
Não há @Version, lock ou atualização condicional para Cliente. Dois vendedores
podem carregar o mesmo estado e salvar edições sobrepostas sem detecção.

Impacto: uma alteração pode substituir a outra silenciosamente; até PATCHes
de campos distintos podem se perder com updates da entidade inteira.
Recomendação: definir concorrência do cadastro de maneira simples, por exemplo
lock de escrita no fluxo de edição, ou versionamento otimista com conflito 409.
Não é necessário generalizar locks comerciais ou criar novo framework.
**Complexidade média. PostgreSQL: necessário para comprovar o entrelaçamento e
a solução real; ajustes de versão/schema, se escolhidos, pertencem à Fase 2.**

### AUD-007 — Injeção por campos no teste MVC

**BAIXO · Arquitetura/testes · Desvio comprovado do critério solicitado.**
Localização: `web/controller/SegurancaMvcTest.java:40-41` em src/test/java.

MockMvc/JwtEncoder usam @Autowired nos campos e os sete serviços são recebidos
por @MockitoBean nos campos. A criação dos objetos de produção é por construtor;
o desvio está no teste Spring. Impacto: dependências menos explícitas e
inconsistência com a exigência de construtor inclusive nos testes.

Recomendação: receber os colaboradores no construtor do teste; declarar os
bean overrides pela configuração/tipo de teste suportada, evitando usar os
campos como ponto de injeção. Manter o slice e seus filtros reais.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-008 — Lacunas de regressão isolada nos fluxos críticos

**MÉDIO · Testes · Lacuna comprovada, sem afirmar falha de produção adicional.**
Localização: testes `web/controller/SegurancaMvcTest.java:43-99`,
`application/service/AuthServiceTest.java:20-32`,
`VendaServiceTest.java:46-84`, `RecebimentosServiceTest.java:21-43`,
`application/security/LoginLimiterTest.java:9-11` e
`domain/repository/MapeamentoTest.java:25-32`.

Ausentes: frações em campos inteiros, negociação 415/406, novo parcial anônimo
após estorno, exp ausente, assinatura incorreta/issuer/audience divergentes,
limite de senha UTF-8 no login e renovação/capacidade da janela de login.
O fallback de corrida idempotente de pagamento não tem cenário equivalente ao
de venda. Listagens/filtros e agregados são pouco verificados com dados efetivos.

Os 200 dos testes MVC de login/consulta podem vir de serviço mockado retornando
null (linhas 70 e 95-99); provam roteamento/segurança/limite, não login funcional
ou corpo correto. Verificar rollback no TM mockado prova chamada, não reversão.
O teste HQL não executa Specifications, paginação/ordenação adicionada pelo
Spring Data nem SQL; essas limitações estão corretamente reconhecidas no projeto.

Recomendação: acrescentar regressões isoladas para os defeitos encontrados e
casos negativos de JWT/pagamento, verificar DTOs de sucesso não nulos quando
esse for o objetivo e manter o escopo de cada asserção explícito.
**Complexidade média. PostgreSQL: não para esses casos; queries, filtros,
locks e rollback reais aguardam integração.**

### AUD-009 — OpenAPI incompleto para erros e campo obrigatório

**BAIXO · Contratos OpenAPI · Defeito documental comprovado.**
Localização: `config/OpenApiConfig.java:23-32`,
`application/dto/VendaDto.java:13`, `web/controller/AuthController.java:15`;
teste `web/controller/SegurancaMvcTest.java:48-62`.

No JSON regenerado, login tem respostas 200/400/401/403/404/409/500, sem 429,
embora o limite seja implementado e testado. VendaItem tem quantidade integer
minimum 1, mas required contém apenas produtoId. Omissão vira zero e é rejeitada
em runtime. Teste OpenAPI verifica referências de schemas e alguns status,
sem detectar essas divergências.

Impacto: consumidores/geradores de clientes recebem contrato incompleto.
Recomendação: documentar 429 no login, marcar quantidade obrigatória no schema
e verificar esses pontos no OpenAPI gerado; incluir status específicos corrigidos
em AUD-003/010 onde aplicáveis, sem alterar o JSON funcional da API.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-010 — Cabeçalhos ausentes em 401 e 405

**BAIXO · REST/segurança · Defeito de protocolo comprovado.**
Localização: `web/exception/ErrosSeguranca.java:23-38` e
`web/exception/Erros.java:50`.

401 do filtro é escrito sem WWW-Authenticate; o handler de 405 descarta Allow.
Ambas as ausências foram confirmadas no slice real. Impacto: interoperabilidade
com clientes HTTP e ferramentas de autenticação/descoberta de métodos.

Recomendação: preservar desafio Bearer e métodos suportados mantendo o corpo
seguro. Não se trata de bypass de autenticação.
Base normativa: [RFC 6750, seção 3](https://www.rfc-editor.org/rfc/rfc6750.html#section-3)
e [RFC 9110, seção 15.5.6](https://www.rfc-editor.org/rfc/rfc9110.html#section-15.5.6).
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-011 — Dependência de linha Boot sem suporte OSS

**MÉDIO · Segurança/manutenção · Risco de ciclo de vida.**
Localização: `pom.xml:4`; decisão já registrada em IMPLEMENTATION_REPORT.md e README.

O parent fixa Boot 3.5.16. A publicação oficial foi consultada novamente em
07/12/2026 e confirma que essa é a última versão OSS da geração 3.5, indicando
upgrade ou suporte comercial. [Release oficial](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/).
Não há evidência de suporte contratado/configurado neste projeto; tampouco se
atribui uma vulnerabilidade específica à versão apenas pelo fim de suporte.

Impacto: caminho de correções futuras precisa ser definido antes da homologação.
Recomendação: resolver a divergência da arquitetura que pede linha suportada,
selecionando versão suportada e compatível ou suporte apropriado. Revisar BOM,
Springdoc e testes na mudança. Não impor compatibilidade com código inexistente.
**Complexidade média. PostgreSQL: não depende, embora integração posterior seja
necessária para homologar o conjunto.**

### AUD-012 — Diagnóstico de falhas inesperadas no advice

**MELHORIA · Observabilidade · Opcional.**
Localização: `web/exception/Erros.java:51`.

O handler genérico retorna mensagem segura, mas ignora a exceção e não produz
registro diagnóstico. Não foi encontrado outro registro nesse fluxo; pode haver
telemetria externa futura, que não foi presumida. Impacto: investigação de 500
fica difícil quando o advice resolve a exceção sem diagnóstico da causa.

Recomendação: acrescentar identificação de evento/correlação e diagnóstico
interno sanitizado; não registrar payload, senha, token, hash, dados pessoais ou
mensagens SQL que contenham valores. Preservar a resposta genérica ao cliente.
**Complexidade baixa. PostgreSQL: não depende.**

### AUD-013 — Código comprimido e mutabilidade ampla

**MELHORIA · Qualidade/manutenibilidade · Opcional.**
Localização: `application/service/VendaService.java:47-64`,
`EstoqueService.java:27-39`, `UsuarioService.java:25-36`,
`config/SegurancaConfig.java:35-48` e entidades como `domain/entity/Lote.java:9-18`.

Várias declarações, condições e efeitos transacionais dividem linhas muito
longas; entidades expõem campos mutáveis que permitem contornar métodos de
invariantes. Isso não prova alteração inválida nos fluxos atuais, que foram
revisados, mas torna a leitura de ordem de locks/validações mais difícil.

Recomendação: formatação convencional e nomes locais claros primeiro;
encapsulamento seletivo de saldo/snapshots e estados quando houver benefício
concreto. Não criar interfaces por serviço, hierarquias ou subpackages novos.
Após eventual refatoração, preservar REST/JPA/JPQL e executar build limpo.
**Complexidade média, incremental. PostgreSQL: não depende para a limpeza;
integração será necessária se a alteração afetar persistência.**

## Ordem recomendada de correção

1. **AUD-001 e AUD-002:** corrigir validação de quantidade e regra pós-estorno,
   com regressões MVC/serviço correspondentes.
2. **AUD-003 e AUD-004:** preservar erros HTTP e exigir expiração no decoder;
   incluir regressões negativas de JWT de AUD-008.
3. **AUD-011:** decidir versão/suporte antes de homologação; não adiar a decisão
   de manutenção até exposição com dados reais.
4. **AUD-005 e AUD-006:** reduzir leituras por venda e definir concorrência dos
   clientes; confirmar comportamento e desempenho com PostgreSQL na Fase 2.
5. **AUD-007 a AUD-010:** concluir aderência de injeção, testes e contratos,
   em conjunto com as correções correspondentes.
6. **AUD-012 e AUD-013:** melhorias opcionais, sem expansão arquitetural.

Nenhuma dessas recomendações foi implementada nesta auditoria.

## Pendências específicas da Fase 2

### Schema, constraints e índices

Implementar Flyway como fonte do schema e inicializar com ddl-auto=validate.
Preservar numeric(19,2), UUID, strings de enums, nulabilidade e unicidades de
email normalizado, SKU, produto/código de lote, venda/operador/chave e
pagamento/venda/operador/chave. Pagamento declara chave/hash anuláveis no JPA
apesar de o fluxo atual preenchê-los; avaliar NOT NULL na migration e alinhar o
mapeamento, sem tratar isso como ausência de proteção já explorada.

Criar/conferir FKs também nas referências escalares: venda → usuário/cliente;
item → lote/produto; pagamento → venda/usuário; movimento → item/usuário,
além das associações JPA. Revisar vínculos de auditoria e consistência
item.produto/lote.produto, sem hard delete/cascata destrutiva de histórico.

Checks: saldo não negativo, quantidade de item positiva, valores monetários
nos limites, preço/recebimento positivos, custo não negativo, delta não zero,
PERDA/SAIDA negativos, ENTRADA/DEVOLUCAO positivos e fabricação <= validade
quando presentes. Regras entre linhas/tabelas, como soma de recebimentos e
validade de perecível, continuam exigindo coordenação transacional; não são
resolvidas por um CHECK simples.

Índices declarados cobrem parte das FKs; revisar item.produto_id e demais FKs
escalares/auditoria conforme uso. Medir consultas de listagem/alertas/indicadores
e acesso a pagamentos por venda: candidatos incluem venda(usuario_id,data_venda),
pagamento(venda_id,recebido_em,id), filtros de validade/saldo e histórico de
movimentos. Decidir índices compostos/parciais com EXPLAIN e dados sintéticos;
não criar índices para toda coluna por convenção.

### Integração e concorrência obrigatórias

- Migrations em banco vazio, reinício com validação e ausência de perda; bootstrap
  explícito sem senha padrão, configuração ausente com falha segura.
- Executar repositories Spring Data reais, JPQL/countQueries, Specifications,
  paginação/ordenação, precisão monetária e serialização de relacionamentos.
- Duas vendas de 8 sobre saldo 10: uma confirma, outra falha, saldo final 2.
  Entradas, ajustes, perdas e devoluções concorrentes sem saldo negativo;
  FEFO após espera do lock e virada de data local.
- Rollback real após baixa e falha no recebimento inicial, sem venda/itens,
  movimentos ou saldos parciais. Testar falha no flush/commit e não só antes dele.
- Mesma chave simultânea em venda/pagamento, payload igual e divergente;
  recuperar após violação real da unicidade, sem duplicar lançamentos.
- Recebimentos concorrentes sem exceder total; estorno/recebimento/cancelamento
  concorrentes; cancelamento repetido devolvendo estoque uma única vez.
- Proteção do último admin sob alterações concorrentes; comportamento de
  atualização concorrente de clientes após a solução de AUD-006.
- Reconciliação saldo = soma de deltas, indicadores com canceladas/estornados,
  filtros por vendedor e datas locais, preservação de custo/preço histórico.
- Contagem de consultas e planos para AUD-005; backup/restore em ambiente isolado.

São validações pendentes, não testes aprovados. Nenhum PostgreSQL foi
provisionado, nenhuma migration/DDL foi escrita e nenhuma infraestrutura foi
alterada. Frontend e E2E completos continuam nas fases posteriores.

## Parecer técnico sobre a maturidade atual

**Base de Fase 1 consistente, compilável e com testes isolados úteis; ainda
requer correções funcionais e homologação com persistência.** A arquitetura
atual é suficiente para o MVP e não justifica aumento de complexidade.

Não foi comprovada falha crítica de autenticação, acesso indevido por perfil ou
saldo negativo nos fluxos revisados. Isso não certifica segurança integral nem
concorrência em banco. Os defeitos AUD-001/002 devem ser resolvidos antes de
aceitar lançamentos reais; os demais apontamentos têm prioridade e limites
explícitos neste relatório.

A auditoria está encerrada. Aguardar aprovação do responsável para implementar
qualquer correção; não iniciar a Fase 2 por consequência deste parecer.
