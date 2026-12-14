# Correções da auditoria técnica — Bloco 1

Data: **07/12/2026**. Estado: **concluído**.

## Resumo executivo

Implementados exclusivamente AUD-001, AUD-002, AUD-003, AUD-004, AUD-007,
AUD-008, AUD-009 e AUD-010. Os oito apontamentos estão **RESOLVIDOS no escopo
isolado da Fase 1**, com evidências abaixo. Não houve avanço ao Bloco 2.

Build limpo final aprovado: **119 testes, zero falhas, erros ou ignorados**,
contra **60 testes** na referência inicial. Foram acrescentados 59 casos; os
métodos e cenários anteriores foram preservados, com asserções reforçadas.
OpenAPI permanece com **19 paths e 25 operações**; a comparação integral
identificou somente as diferenças intencionais documentadas neste relatório.

Não foram alteradas dependências ou versão Boot, entidades, repositories,
consultas JPQL, schema ou ordem de locks. Sem banco, migrations, Docker,
infraestrutura, frontend, commits, push ou deploy. Os demais apontamentos da
auditoria continuam fora deste bloco. A auditoria original foi preservada.

## Referência e metodologia

Relidos integralmente AGENTS, ARCHITECTURE, BUSINESS_RULES, API_CONTRACT,
AUDITORIA_BACKEND, IMPLEMENTATION_REPORT e PACKAGING_REFACTORING_REPORT antes
das alterações; também revisadas as demais especificações aplicáveis.

Referência inicial: `./mvnw -o -B -ntp clean verify`, **BUILD SUCCESS**, 60 testes,
zero falhas/erros/ignorados, duração 9,347 s, término 12:22:15 -03:00.
Log `/tmp/bwserp-bloco01-baseline.log`. Snapshot local de fontes/documentos e
OpenAPI em `/tmp/bwserp-bloco01-before`. Trabalho anterior e outros projetos
preservados. O relatório foi atualizado após cada grupo e consolidado ao final.

Validações usam JUnit/Mockito/MockMvc, filtros e codificação/decodificação JWT
reais e metadados Hibernate sem conexão. Serviços transacionais são exercitados
com repositories/TM simulados nos testes de fluxo; isso não prova locks,
constraints, flush ou rollback efetivos em PostgreSQL.

## Situação individual e evidências

| Apontamento | Situação | Implementação e evidência |
|---|---|---|
| AUD-001 | **RESOLVIDO** | application.yml desabilita accept-float-as-int. SegurancaMvcTest verifica 15 combinações de números 1.9, -1.9 e 1.0 em venda, entrada, ajuste e peso POST/PATCH: 400 antes do serviço. Três casos de parâmetros inteiros de consulta. Sucessos verificam inteiros e BigDecimal sem truncamento. |
| AUD-002 | **RESOLVIDO** | VendaService passa a presença de cliente da venda bloqueada ao RecebimentosService MANDATORY. Novo parcial anônimo falha antes de save. Oito casos em RecebimentosAnonimosTest cobrem criação integral, estorno, rejeição sem lançamento, quitação, idempotência, excesso e cancelamento. Ordem TM/operador/lock/validação/rollback verificada. |
| AUD-003 | **RESOLVIDO** | Erros trata explicitamente as duas exceções de mídia, preservando status/cabeçalhos. MVC confirma 415/406, corpo compatível ou ausente, q=0 específico e múltiplas linhas Accept. ErrosTest confirma 406 com ProblemDetail quando aceito, sem nova falha de negociação. |
| AUD-004 | **RESOLVIDO** | Decoder exige exp futuro e válido, usa Clock injetado e preserva HS256, issuer, audience e nbf. SegurancaConfigTest executa 12 casos com assinatura real e relógio fixo. MVC rejeita token sem exp com 401. AuthServiceTest mantém emissão de 900 segundos. |
| AUD-007 | **RESOLVIDO** | Mocks Spring declarados via @MockitoBean(types=...) no tipo, recebidos no construtor com os demais colaboradores. Inspeção de todos os fontes principais/testes não encontrou injeção por campo/setter. AGENTS agora torna a regra obrigatória. Slice MVC e filtros reais preservados. |
| AUD-008 | **RESOLVIDO no escopo deste bloco** | Todas as regressões isoladas solicitadas foram adicionadas: números inteiros, HTTP, anônimos, JWT, UTF-8, limite de login, conflitos de pagamento e corpos de sucesso. 119 testes aprovados; SQL real e cenários ligados a outros blocos continuam separados nas pendências. |
| AUD-009 | **RESOLVIDO** | OpenAPI inclui 429 no login, 405/406, 415 nas escritas com corpo, cabeçalhos e três inteiros obrigatórios. Teste verifica dez schemas de entrada e os status/cabeçalhos de todas as operações. Comparação integral com o snapshot não mostrou diferença imprevista. |
| AUD-010 | **RESOLVIDO** | ErrosSeguranca e Erros.autenticacao retornam WWW-Authenticate: Bearer em 401. Erros.metodoInvalido preserva headers do Spring, incluindo Allow em 405. Regressões MVC cobrem filtro, falha de login e métodos suportados. |

## Soluções e decisões técnicas

### Inteiros e DTOs

Configurado `spring.jackson.deserialization.accept-float-as-int=false`.
O Jackson passa a rejeitar tokens JSON de ponto flutuante destinados a inteiros,
inclusive 1.0, em vez de truncá-los. Não foram trocados int/Integer por tipos
monetários ou alterados campos BigDecimal.

Revisados todos os inteiros de entrada HTTP: quantidade do item de venda,
quantidade da entrada de estoque, deltaQuantidade do ajuste, pesoGramas do
produto no POST/PATCH; page, size e saldoMin nos parâmetros de consulta. DTOs
internos de alocação/devolução e inteiros de resposta não são entradas REST.
As três propriedades numéricas obrigatórias receberam Schema.RequiredMode.REQUIRED;
peso permanece opcional. Tipos e formatos JSON dos campos não mudaram.

### Recebimentos anônimos, transação e idempotência

O fluxo comercial continua bloqueando operador e venda na transação existente.
A informação `clienteId != null` é passada ao serviço financeiro por argumento;
o financeiro não consulta repository comercial nem passa a depender de Venda.
Sua propagação MANDATORY foi mantida.

O serviço financeiro primeiro recupera repetição de chave/conteúdo. Para novo
lançamento, verifica venda confirmada, valor, limite total e, então, se a soma
resultante quita a venda sem cliente. Se ficar parcial, retorna
409/CLIENTE_OBRIGATORIO antes de construir/salvar o pagamento.

Estorno administrativo pode deixar o saldo temporariamente pendente para
cancelamento ou quitação integral. Uma repetição do original estornado retorna
o histórico sem reaplicar valor, inclusive após cancelamento. Chave com
conteúdo diferente continua 409. Recebimentos com cliente continuam parciais.

A assinatura de RecebimentosService.receber ganhou somente o booleano interno
clienteIdentificado; todos os chamadores/testes foram atualizados. Nenhuma
mudança de DTO REST, entidade ou schema foi necessária.

### JWT

JwtTimestampValidator preserva tolerância zero e passa a usar o mesmo Clock
injetado no decoder. JwtClaimValidator exige exp não nulo e estritamente futuro:
`agora < exp`. Isso fecha também o limite exato exp == agora. A validação de
audience trata ausência com rejeição, sem NullPointerException. Issuer,
algoritmo, assinatura e not-before continuam validados.

Testes usam relógio fixo: ausência/má formação de exp; exp no segundo anterior,
igual ao instante atual, um segundo à frente e 900 segundos; nbf futuro/igual;
assinatura com outra chave; issuer e audience ausentes/incorretos. O emissor
continua definindo 900 segundos e expiresIn=900. Sem refresh/revogação nova.

### Negociação e cabeçalhos HTTP

HttpMediaTypeNotSupportedException e HttpMediaTypeNotAcceptableException são
tratadas explicitamente como 415/406. Os cabeçalhos do próprio Spring são
copiados, preservando Accept e demais informações aplicáveis.

Para esses dois erros, o adapter consulta todas as linhas Accept. Sem Accept,
ou com faixa que aceite application/problem+json, envia ProblemDetail com
Content-Type explícito. Caso contrário, retorna status/cabeçalhos sem corpo,
evita forçar representação incompatível e não dispara novo erro de escrita.
Faixa específica com q=0 prevalece sobre wildcard de maior qualidade.
Um Accept restrito a application/json não admite application/problem+json e,
nesses dois erros, recebe resposta sem corpo; isso está testado e documentado.

401 de filtro e de autenticação na aplicação incluem desafio Bearer sem expor
detalhes de credenciais. 405 conserva Allow a partir da exceção do Spring.
A mensagem genérica de 500 foi preservada; observabilidade de AUD-012 não foi
implementada neste bloco.

### Injeção e testes

SegurancaMvcTest recebe colaboradores final por construtor. @MockitoBean é
apenas declaração de overrides por tipo, não ponto de injeção em campos.
Revisados os 65 fontes de produção e os testes; os únicos @Value restantes
são parâmetros de construtor/@Bean e @Autowired do teste está no construtor.
Não há injeção por campos/setters nem testes desabilitados.

Foram preenchidos os mocks das respostas de sucesso existentes. Testes agora
verificam token/expiração/usuário, página de produtos/saldos e venda criada e
repetida. Novos casos verificam corpos de entrada/ajuste e pagamento 201/200,
incluindo precisão decimal e identidade do registro. Não usam null como prova
de sucesso de um contrato com corpo.

## Contratos REST e diferenças completas do OpenAPI

Rotas, métodos, parâmetros, nomes de schemas, formatos de sucesso e status
201/200 existentes foram preservados. As alterações de comportamento são
intencionais: frações inválidas passam a 400, novo parcial anônimo passa a 409,
exp obrigatório passa a ser exigido, erros de mídia retornam 415/406 e erros
401/405 passam a carregar seus cabeçalhos.

Comparação semântica completa de `target/openapi.json` contra
`/tmp/bwserp-bloco01-before/openapi.json`: **93 diferenças por caminho JSON**,
agrupadas abaixo. Após remover apenas estas diferenças da cópia final, o JSON
resultante ficou idêntico ao anterior. Nenhuma regressão restante identificada.
Lista técnica da comparação: `/tmp/bwserp-bloco01-openapi-diff.json`.

| Diferença intencional | Quantidade | Abrangência |
|---|---:|---|
| required acrescenta quantidade | 2 | VendaItem e EstoqueEntrada; demais campos required preservados. |
| required acrescenta deltaQuantidade | 1 | EstoqueAjuste. |
| Resposta 401 documenta header WWW-Authenticate | 25 | Todas as operações. |
| Resposta 405 documentada com header Allow | 25 | Todas as operações. |
| Resposta 406 documentada | 25 | Todas as operações; descreve ausência de corpo quando incompatível. |
| Resposta 415 documentada | 13 | Somente operações com requestBody; descreve ausência de corpo quando incompatível. |
| Resposta 429 documentada | 1 | POST /auth/login. |
| Descrição do recebimento explicita quitação anônima/idempotência | 1 | POST /vendas/{id}/pagamentos. |
| **Total** | **93** | **19 paths / 25 operações preservados**. |

As treze operações com 415 são POST /auth/login, /usuarios, /produtos,
/clientes, /estoque/entradas, /estoque/ajustes, /vendas,
/vendas/{id}/cancelamento, /vendas/{id}/pagamentos e
/vendas/{id}/pagamentos/{pagamentoId}/estorno; PATCH /usuarios/{id},
/produtos/{id} e /clientes/{id}, todas sob /api/v1.

Não foram alterados campos/tipos de resposta, exemplos existentes, enum values,
paginação, dinheiro ou requisitos de autenticação das operações. Os limites
Java/JPA permanecem os anteriores. Schema obrigatório corrige documentação de
validações já existentes, sem criar campo novo.

## Testes e resultado final

Comando final exigido, executado na raiz:

```sh
./mvnw -o -B -ntp clean verify > /tmp/bwserp-bloco01-final.log 2>&1
```

**BUILD SUCCESS**, exit code 0. **119 testes, 0 falhas, 0 erros, 0 ignorados**.
Duração **10,713 s**, término **07/12/2026 12:34:19 -03:00**. JDK 21.0.7,
Maven Wrapper 3.9.11; Boot mantido em 3.5.16. JAR executável empacotado.
Resultados conferidos nos XML em target/surefire-reports; OpenAPI regenerado.

| Classe | Antes | Depois | Alteração principal |
|---|---:|---:|---|
| SegurancaMvcTest | 12 | 42 | Construtor, inteiros, HTTP/JWT, cabeçalhos, corpos e OpenAPI. |
| SegurancaConfigTest | 0 | 12 | Decoder real, assinatura e relógio fixo. |
| RecebimentosAnonimosTest | 0 | 8 | Serviços reais com repositories/TM simulados; fluxo anônimo completo. |
| VendaServiceTest | 11 | 14 | Fallback idempotente de pagamento: original, ausente, divergente. |
| RecebimentosServiceTest | 5 | 5 | Assinatura interna atualizada; parciais com cliente preservados. |
| AuthServiceTest | 3 | 5 | Login com 72 bytes UTF-8 e acima do limite. |
| UsuarioServiceTest | 4 | 5 | Cadastro no limite exato de 72 bytes. |
| LoginLimiterTest | 1 | 3 | Limite temporal 59.999/60.000 ms e capacidade 10.000 janelas. |
| ErrosTest | 7 | 8 | 406 representável como ProblemDetail. |
| Outros sete testes/classes | 17 | 17 | Pagina, Cadastros, Dashboard, Estoque, Fluxo, Mapeamento e Valores preservados. |
| **Total** | **60** | **119** | **+59 casos; zero falhas/erros/ignorados**. |

Inspeção adicional confirmou todos os arquivos e métodos de testes anteriores
preservados, ausência de @Disabled/@Ignore, pom.xml e todo domain/ idênticos
ao snapshot. A mudança de formatação ficou restrita aos trechos envolvidos;
nenhuma refatoração geral/encapsulamento de AUD-013 foi iniciado.

## Arquivos criados, modificados e removidos

Criados:

- `RELATORIO_CORRECOES_BLOCO_01.md`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosAnonimosTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfigTest.java`

Modificados:

- `AGENTS.md`
- `API_CONTRACT.md`
- `ARCHITECTURE.md`
- `BUSINESS_RULES.md`
- `IMPLEMENTATION_REPORT.md`
- `README.md`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/dto/EstoqueDto.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/dto/VendaDto.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosService.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/application/service/VendaService.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/config/OpenApiConfig.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfig.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/web/controller/VendaController.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/web/exception/Erros.java`
- `src/main/java/br/com/bossawebsolutions/bwserp/web/exception/ErrosSeguranca.java`
- `src/main/resources/application.yml`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/security/LoginLimiterTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/AuthServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/RecebimentosServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/UsuarioServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/application/service/VendaServiceTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/controller/SegurancaMvcTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/exception/ErrosTest.java`

Removidos: **nenhum**. Artefatos regenerados em target/: JAR, OpenAPI,
classes/mappers e resultados Surefire. Nenhum arquivo de outro projeto alterado.

## Pendências, limitações e riscos residuais

- PostgreSQL real: validar retenção dos locks, MANDATORY por proxy, corrida real
  de chave única, rollback integral após flush/commit, recebimentos/estornos/
  cancelamentos concorrentes e ausência de novos lançamentos em rejeições.
- Executar migrations/schema/constraints e queries/Specifications/paginação
  reais somente na Fase 2 autorizada; inicialização integral continua pendente.
  Os testes atuais não usam PostgreSQL, H2, DDL ou containers.
- AUD-005 (consultas por venda) e AUD-006 (atualizações concorrentes de clientes)
  continuam pendentes para próximos blocos. Testes de contagem SQL/planos e
  concorrência desses fluxos não foram usados para declarar resolução.
- AUD-011 (suporte Boot) permanece pendente, versão intencionalmente mantida;
  AUD-012/013 não foram implementados. Não se afirma homologação completa
  nem ausência de vulnerabilidades em dependências.
- Limitador é local ao processo/IP, como antes; validação de proxy/distribuição
  continua futura. Nenhuma funcionalidade nova de autenticação foi introduzida.
- A auditoria histórica não foi reescrita: o estado corrigido está neste
  relatório e no registro de implementação. Backups em /tmp e artefatos target
  são evidências locais temporárias; os testes persistidos permitem repetição.

## Histórico incremental dos gates



1. Jackson, campos obrigatórios, injeção por construtor e regressões MVC.
2. Regra de recebimento anônimo e regressões de idempotência/estorno.
3. JWT, erros/cabeçalhos HTTP, OpenAPI e demais regressões isoladas.
4. Build limpo final, comparação OpenAPI e consolidação das evidências.

Registro inicial: apontamentos PENDENTES antes da implementação e de seus gates.
PostgreSQL, migrations, infraestrutura e frontend não serão executados.

### Grupo 1 — aprovado

Jackson rejeita números JSON de ponto flutuante para int/Integer. Revisados
quantidade de item/entrada, delta de ajuste, peso no POST/PATCH e parâmetros
inteiros de consulta. BigDecimal preservado. Schemas declaram os três inteiros
obrigatórios; mocks Spring declarados por tipo e recebidos no construtor.
AGENTS reforçado. Gate `./mvnw -o -B -ntp test`: 76 testes aprovados, zero
falhas/erros/ignorados, log `/tmp/bwserp-bloco01-stage1.log`. Inclui 15 casos
de frações (positivas, negativas e 1.0) e sucesso com inteiro/BigDecimal.
AUD-001 e AUD-007 implementados; avaliação final após gate limpo.

### Grupo 2 — aprovado

RecebimentosService recebe a informação de cliente da venda bloqueada pelo
VendaService. Repetições são resolvidas antes da validação de novo lançamento.
Novo total parcial sem cliente gera CLIENTE_OBRIGATORIO/409 antes de save.
Estorno, cancelamento e quitação integral preservados. Adicionados sete testes
de fluxo anônimo com serviços reais/repositories simulados e três testes de
recuperação de conflito de pagamento. Gate `./mvnw -o -B -ntp test` aprovado:
86 testes, zero falhas/erros/ignorados, `/tmp/bwserp-bloco01-stage2.log`.
AUD-002 implementado; locks/rollback reais ainda dependem da Fase 2.

### Grupos 3/4 — regressões e ajustes

O primeiro gate JWT teve 102 testes, com um erro na preparação de token sem
issuer: o builder não aceita issuer(null). Corrigida a fixture para remover o
claim; não foi alterada a validação para acomodar o teste. Gate HTTP seguinte:
114 testes, uma falha de negociação q=0. O teste detectou prioridade indevida
do wildcard com maior qualidade; corrigida a seleção para priorizar a faixa
mais específica antes de q. Nenhum teste foi removido ou enfraquecido.

Gate `/tmp/bwserp-bloco01-stage4-fixed.log`: 118 testes aprovados, zero
falhas/erros/ignorados. Inclui JWT real com relógio fixo, exp obrigatório e
limites exatos, assinatura/issuer/audience/nbf, bytes de senha, janela/capacidade
do limitador, erros 415/406 e cabeçalhos, corpos de sucesso e OpenAPI.
Adicionado depois caso de múltiplas linhas Accept e alinhadas as especificações.
Gate limpo final e comparação do contrato ainda pendentes.


### Gate final — aprovado

119 testes aprovados no clean verify. Comparação integral OpenAPI conferida,
com somente as 93 diferenças intencionais acima. Os oito apontamentos estão
resolvidos no escopo autorizado. Não há falha bloqueante de compilação/testes
isolados restante. Execução encerrada; aguardar novas instruções, sem Bloco 2.

## Revalidação da solicitação repetida — 07/12/2026

Os oito apontamentos já estavam implementados ao receber a repetição desta
solicitação. Os sete documentos obrigatórios foram relidos integralmente e
as correções de produção/testes conferidas. Não foi necessário refazer ou
sobrescrever a implementação existente.

Referência desta revalidação: `./mvnw -o -B -ntp clean verify`, 119 testes,
zero falhas/erros/ignorados, BUILD SUCCESS em 10,759 s, término 13:58:32 -03:00.
Log `/tmp/bwserp-bloco01-revalidacao-baseline.log`. Diferentemente da execução
original (60 → 119), esta execução parte dos 119 testes já existentes.

Gate final desta revalidação: `./mvnw -o -B -ntp clean verify`, **BUILD SUCCESS**,
119 testes, zero falhas/erros/ignorados, duração 11,970 s, término
07/12/2026 13:59:17 -03:00. Log `/tmp/bwserp-bloco01-revalidacao-final.log`.

OpenAPI regenerado idêntico ao início desta retomada; contra a referência
pré-correções, confirmadas exclusivamente as 93 diferenças intencionais já
discriminadas, preservando 19 paths e 25 operações. Assinaturas de conteúdo
conferiram todos os fontes, application.yml e pom.xml sem alterações nesta
retomada. A revisão de injeção não encontrou campos injetados.

Nesta retomada foram modificados somente este relatório e IMPLEMENTATION_REPORT;
nenhum arquivo foi criado ou removido e nenhum teste foi alterado. Resultado
desta execução: 119 → 119 testes; resultado da implementação original continua
60 → 119. As especificações já alinhadas foram preservadas. Os oito apontamentos
mantêm situação RESOLVIDO no escopo isolado da Fase 1, com as mesmas pendências
reais de PostgreSQL explicitadas acima. Execução encerrada, sem Bloco 2.
