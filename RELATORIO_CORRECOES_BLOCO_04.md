# Correções da auditoria técnica — Bloco 4

Data: **07/12/2026**. Escopo exclusivo: **AUD-011**. Estado: **concluído**.

## Resumo executivo e situação do AUD-011

**AUD-011 — RESOLVIDO no escopo autorizado.** Migrado Spring Boot **3.5.16 → 4.2.0**, com Java 21, parent/BOM oficial e suporte OSS da linha 4.2 até **31/12/2027**, conforme consulta oficial nesta data. Springdoc atualizado para **3.2.1** e MapStruct **1.6.3** mantido. Nenhuma ponte Jackson 2 ou override de versão gerenciada.

Build limpo inicial: **177 testes aprovados**. Build limpo final offline: **188 testes aprovados, zero falhas, erros ou ignorados**, JAR executável gerado. Todos os 177 casos anteriores permanecem; 11 regressões foram acrescentadas. OpenAPI final semanticamente **idêntico**, com 19 rotas e 25 operações.

Entidades, repositories/JPQL, DTOs, regras, serviços, configuração de segurança, transações, locks e handler com logging/eventId preservados. Mudanças de produção limitadas ao pom, propriedades afetadas e ao tipo JsonMapper no escritor de erros dos filtros. Mapeamentos anteriores preservados; novos atributos padrão da API Persistence 3.2 foram discriminados.

Isso resolve o uso de linha Boot sem OSS; **não homologa persistência, concorrência, rollback ou SQL em PostgreSQL**. Não houve reauditoria geral, Fase 2, migrations, infraestrutura, frontend, commit, push ou deploy.

## Escopo, referência e metodologia

Documentos obrigatórios lidos integralmente antes das alterações: AGENTS, ARCHITECTURE, AUDITORIA_BACKEND, IMPLEMENTATION_REPORT, relatórios dos blocos 1/2/3 e pom.xml; especificações aplicáveis também revisadas. Relatório salvo durante análise, migração e gates, depois consolidado nesta versão.

Referência inicial: `./mvnw -o -B -ntp clean verify`, BUILD SUCCESS, 177 testes, 11,166 s, término 17:42:18 -03:00. Snapshot em `/tmp/bwserp-bloco04-before-g5ue_n0f`: fontes, pom, documentos, classes, Surefire, OpenAPI e metadados. A autorização deste bloco substitui a decisão histórica de manter Boot 3.5; relatórios anteriores não foram reescritos.

Consultadas fontes oficiais, API de suporte, guias de migração e POMs publicados no Maven Central. Dependências novas resolvidas online com acesso autorizado ao cache Maven; gates finais offline. Usados testes isolados de serviços, MVC com filtros/JWT reais, contextos JSON/configuração e metadados Hibernate que falham se houver tentativa de conexão. Nenhuma aplicação integral ou banco iniciado.

## Análise de compatibilidade e justificativa


API oficial de suporte consultada em 07/12/2026:

| Linha | Última versão OSS | Fim OSS | Decisão |
|---|---|---|---|
| 3.5 | 3.5.16 | 30/06/2026 | Sem suporte OSS; origem do AUD-011 |
| 4.0 | 4.0.10 | 31/12/2026 | Suportada, mas janela curta restante |
| 4.1 | 4.1.3 | 31/07/2027 | Alternativa suportada |
| 4.2 | 4.2.0 | 31/12/2027 | Alvo escolhido; GA com janela OSS maior |

A wiki de versões mantidas cita apenas 4.0/4.1, mas a página atual do produto,
documentação, API de gerações e artefato Maven confirmam 4.2.0 estável e suportado.
Priorizar essas evidências atuais; não usar versões de desenvolvimento.
Java 21 permanece dentro da faixa suportada (Boot 4.2: Java 17–27, Framework 7.1).
Maven Wrapper 3.9.11 satisfaz o requisito mínimo. Springdoc 3.2.1 declara
compatibilidade 4.2 e seu POM usa parent Boot 4.2.0; MapStruct 1.6.3 é retido
(compilador de mapeamento independente de versão Boot, componente Spring).

| Componente gerenciado | Antes | Após — BOM 4.2.0 |
|---|---|---|
| spring-framework.version | 6.2.19 | 7.1.0 |
| spring-security.version | 6.5.11 | 7.2.0 |
| spring-data-bom.version | 2025.0.13 | 2026.1.0 |
| hibernate.version | 6.6.53.Final | 7.4.15.Final |
| jakarta-persistence.version | 3.1.0 | 3.2.0 |
| hibernate-validator.version | 8.0.3.Final | 9.1.6.Final |
| jakarta-validation.version | 3.0.2 | 3.1.1 |
| jackson-bom.version | 2.21.4 | 3.1.8 |
| flyway.version | 11.7.2 | 12.11.0 |
| postgresql.version | 42.7.11 | 42.7.14 |
| junit-jupiter.version | 5.12.2 | 6.1.3 |
| mockito.version | 5.17.0 | 5.24.0 |
| tomcat.version | 10.1.55 | 11.0.27 |
| logback.version | 1.5.34 | 1.6.6 |

Versões conferidas na árvore efetivamente resolvida e nos artefatos compilados.
Springdoc 2.10.1 → 3.2.1; MapStruct 1.6.3 preservado. Não fixar versões individuais
que já pertencem ao BOM, nem carregar ponte Jackson 2 por conveniência.

Compatibilidade/API: Jakarta EE 11 (Persistence 3.2, Validation 3.1, Servlet 6.1),
Hibernate 7.4 e PostgreSQL 17 previstos nas matrizes; Flyway 12 oferece módulo
PostgreSQL. Essa compatibilidade documental não equivale a execução em banco.
Jackson 3 usa tools.jackson (anotações permanecem com.fasterxml.jackson.annotation),
JsonMapper e construção por builder; revisar defaults e propriedades. JUnit 6
exige Java 17+, compatível com 21; Mockito 5 e agente de teste mantidos pelo BOM.
MockMvc continua no Framework, com slice/starter MVC real e segurança real.

Mudanças realizadas e localizadas: starters webmvc/security-oauth2-resource-server,
Flyway modular e starters de teste específicos; realocação de WebMvcTest;
JsonMapper para escritor de erros e testes, revisão da API de JsonNode.
Não existem RestTemplate, Undertow, APIs javax.persistence, geração hbm.xml,
customizações de SPI Hibernate ou auto-configurações internas no produto que
exijam reescrita. Teste de metadados adaptado à variante tipada de createQuery do Hibernate 7.

## Fontes oficiais e artefatos verificáveis

- [Suporte — API oficial](https://api.spring.io/projects/spring-boot/generations).
- [Projeto Boot](https://spring.io/projects/spring-boot/).
- [Requisitos Boot 4.2](https://docs.spring.io/spring-boot/system-requirements.html).
- [Guia de migração 4.0](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).
- [Release notes 4.1](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.1-Release-Notes).
- [Release notes 4.2](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes).
- [BOM Boot 4.2.0 — Maven Central](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom).
- [Springdoc — matriz 13.81](https://springdoc.org/).
- [POM Springdoc 3.2.1](https://repo.maven.apache.org/maven2/org/springdoc/springdoc-openapi/3.2.1/springdoc-openapi-3.2.1.pom).
- [MapStruct 1.6.3](https://mapstruct.org/documentation/stable/reference/html/).
- [Jackson 3 — migração](https://github.com/FasterXML/jackson/wiki/Jackson-Release-3.0).
- [Hibernate 7.4 — compatibilidade](https://hibernate.org/orm/releases/7.4/).
- [Hibernate — migração](https://hibernate.org/orm/documentation/migrate/).
- [PostgreSQL no Flyway](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database).


Fontes adicionais usadas para requisitos e comportamento:

- [Spring Security 7 — migração web](https://docs.spring.io/spring-security/reference/6.5/migration-7/web.html).
- [Jackson 3 — guia de migração detalhado](https://github.com/FasterXML/jackson/blob/main/jackson3/MIGRATING_TO_JACKSON_3.md).
- [JSON no Boot 4.2](https://docs.spring.io/spring-boot/reference/features/json.html).
- [Hibernate Validator 9.1 — compatibilidade e suporte](https://hibernate.org/validator/releases/9.1/).
- [Driver PostgreSQL](https://jdbc.postgresql.org/documentation/setup/).
- [JUnit 6.1 — requisitos](https://docs.junit.org/6.1.0/_exports/junit-user-guide-6.1.0.html).
- [OSV — consulta em lote](https://google.github.io/osv.dev/post-v1-querybatch/).

## Alterações e decisões técnicas

| Área | Antes | Depois / justificativa |
|---|---|---|
| Parent/BOM | Boot 3.5.16 sem OSS | Boot 4.2.0 GA, maior janela OSS dentre as linhas consideradas; Java 21 preservado |
| MVC | starter-web | starter-webmvc, módulo específico estável |
| Resource server | starter-oauth2-resource-server | starter-security-oauth2-resource-server; mesma configuração JWT |
| Flyway | flyway-core direto | starter-flyway + flyway-database-postgresql, preservando auto-configuração modular para Fase 2 |
| Testes Spring | starter-test + security-test direto | starters webmvc-test/security-test; mantêm JUnit/Mockito/MockMvc e filtros reais |
| Springdoc | 2.10.1 / Swagger Core 2 | 3.2.1 / Swagger Core 3.0.0; compatível com Boot 4.2 e Jackson 3 |
| JSON | ObjectMapper Jackson 2 | JsonMapper Jackson 3 por construtor; anotações JsonIgnore mantidas no namespace oficial |
| JsonNode | fields/asText | properties().forEach/asString; mesmas verificações, sem API depreciada |
| WebMvcTest | package antigo | org.springframework.boot.webmvc.test.autoconfigure; overrides por tipo e construtor preservados |
| Compilação HQL | createQuery(String) | createQuery(HQL, Object.class); countQuery com Long.class, sem alterar JPQL |
| Propriedades de erro | server.error.include-* | spring.web.error.include-*, ambos never |
| Health probes | false por padrão anterior | false explícito para impedir exposição adicional pelo novo default |
| Nulos em inteiros | validação posterior | fail-on-null-for-primitives=false explícito; conserva 400/VALIDACAO e fieldErrors para quantidades |

MapStruct e processador seguem 1.6.3: interfaces/mapeamentos preservados, implementações regeneradas e testes de conversão aprovados. Nenhuma interface de serviço, arquitetura ou package foi criado. O artefato do produto continua `0.1.0-SNAPSHOT`; não se trata de dependência introduzida. Todas as dependências resolvidas são estáveis, sem SNAPSHOT/milestone/RC.

### Defaults JSON revisados

Comparação de JsonMapper/ObjectMapper auto-configurados a partir dos respectivos application.yml, sem servidor/banco. Desconhecidos continuam rejeitados; ACCEPT_FLOAT_AS_INT permanece false. FAIL_ON_NULL_FOR_PRIMITIVES foi explicitado false para evitar mudança do caminho/erro de validação. BigDecimal, datas ISO, enums string, nulos opcionais e extensões ProblemDetail foram exercitados com valores concretos.

As oito diferenças restantes entre flags comuns das versões estão abaixo; não foi aplicado um modo geral de compatibilidade Jackson 2.

| Flag | Antes | Depois | Efeito sobre este projeto |
|---|---|---|---|
| FAIL_ON_TRAILING_TOKENS | false | true | Corpo com conteúdo após o objeto JSON passa a 400 antes do serviço; entrada inválida, fora do contrato de objeto único |
| FIX_FIELD_NAME_UPPER_CASE_PREFIX | false | true | Nenhum nome de DTO afetado |
| ALLOW_VOID_VALUED_PROPERTIES | false | true | DTOs não possuem propriedades Void |
| SORT_PROPERTIES_ALPHABETICALLY | false | true | Ordem de chaves JSON pode variar; conteúdo/contrato semântico preservado |
| ALLOW_FINAL_FIELDS_AS_MUTATORS | true | false | Records usam construção; não há mutação de campos finais exigida pela API |
| USE_GETTERS_AS_SETTERS | true | false | Sem hidratação REST de entidades ou dependência de getters mutáveis |
| FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY | true | false | Mapas REST usam chaves string; não há ordenação de chaves incompatíveis |
| FAIL_ON_EMPTY_BEANS | true | false | DTOs de sucesso são concretos, sem beans vazios como retorno esperado |

A rejeição adicional de trailing tokens é intencional e segura; não reintroduzido o comportamento de ignorar conteúdo extra. Nulos/omissões de quantidades continuam rejeitados por validação; configurar false não os torna válidos. Frações positivas/negativas e 1.0 continuam HTTP 400 sem truncamento, e valores monetários permanecem BigDecimal.

## Dependências, conflitos e inventário

Árvore Maven efetiva antes/depois: **125 → 150 coordenadas JAR**. Foram acrescentadas 43, removidas 18 e atualizadas 85 coordenadas comuns. Aumento decorre principalmente da modularização dos starters/autoconfigurações e respectivos módulos de teste. Inspeção não encontrou conflitos mediados, dependências de desenvolvimento ou múltiplas versões efetivamente carregadas da mesma coordenada. Ocorrências “omitted for duplicate” são referências transitivas mediadas pelo Maven, não JARs duplicados no classpath.

Jackson 2 databind/core e módulos jdk8/jsr310/parameter-names antigos saíram do classpath. `com.fasterxml.jackson.core:jackson-annotations:2.21` continua intencionalmente: é a API de anotações do próprio Jackson 3. Swagger artifacts antigos com sufixo -jakarta foram substituídos pelos correspondentes 3.0.0. Não foram adicionados módulos não usados, dependências de banco para testes ou ferramentas ao build.

Inventário integral de versões/escopos, incluindo adições/remoções: [dependency-versions.md](target/validation/bloco04/dependency-versions.md). Árvores brutas: [antes](target/validation/bloco04/dependencies-before.txt), [depois](target/validation/bloco04/dependencies-after.txt). O processador MapStruct é adicional ao classpath JAR, definido no compiler plugin, em 1.6.3 antes/depois. BOMs/POMs importados não representam JARs runtime.

Plugins usados no build, gerenciados pelo parent:

| Plugin | Antes | Depois |
|---|---|---|
| clean | 3.4.1 | 3.5.0 |
| resources | 3.3.1 | 3.5.0 |
| compiler | 3.14.1 | 3.16.0 |
| surefire | 3.5.6 | 3.6.1 |
| jar | 3.4.2 | 3.5.1 |
| spring-boot | 3.5.16 | 4.2.0 |

Maven Wrapper 3.9.11 e release Java 21 inalterados. Para comparar árvores foi usado o plugin de dependências 3.8.1 disponível no cache, sem adicioná-lo ao pom.

## Comparações finais — contratos, persistência e segurança

| Item | Resultado e limite |
|---|---|
| REST/OpenAPI | JSON OpenAPI antes/depois idêntico semanticamente: 19 rotas/25 operações, schemas, required, exemplos, status, cabeçalhos e segurança iguais |
| Entradas/saídas HTTP | Testes MVC preservados e ampliados: frações, campos desconhecidos, negociação 415/406, Bearer 401, Allow 405, version 400/409 e corpos concretos de sucesso |
| JSON válido | Precisão máxima de dinheiro, escala, nomes camelCase, datas/microssegundos, enums, nulos e ProblemDetail/eventId preservados |
| Entidades/repositories/projeções/JPQL | Fontes idênticos ao snapshot; não alterados nomes, vínculos, acesso por campo, precisão monetária, IDs, versões ou consultas |
| JPA anterior | Todos os atributos de annotations anteriores iguais; índices/uniques/callbacks/fetch/cascade preservados |
| API JPA 3.2 nova | 244 ocorrências de novos atributos padrão neutros: 78 options vazias, 59 check vazios, 59 comment vazios e 48 secondPrecision=-1; não são alterações implementadas de schema |
| Modelo Hibernate | Metadados e todas as JPQL/countQueries compilam; proxies das oito entidades leem ID sem inicialização/conexão. Queries tipadas eliminam o aviso novo de depreciação |
| Transações/locks | Annotations dos serviços e repositories iguais, incluindo propagação, isolamento/readOnly e PESSIMISTIC_WRITE; execução/rollback real ainda não testados |
| Segurança | SegurancaConfig e serviços de autenticação/usuário idênticos; decoder/encoder reais, exp/nbf/issuer/audience/assinatura e validade 900 s aprovados |
| Sessão e senha | Novo teste confirma ausência de sessão/cookie e autenticação não herdada na requisição seguinte; BCrypt real verifica custo 12, senha correta/incorreta |
| Logging/eventId | Erros.java idêntico; cinco regressões de correlação/sigilo/MDC aprovadas no Logback atualizado; escritor dos filtros mantém ProblemDetail plano |
| Injeção/encapsulamento | Construtores/parâmetros @Bean; nenhum campo/setter de injeção ou setter de teste introduzido; regressões de encapsulamento mantidas |

O único fonte de produção Java alterado foi ErrosSeguranca, por substituição do tipo do mapper. Nenhuma alteração nos controllers, DTOs, regras ou serviços. Não se confunde equivalência declarativa com SQL/DDL equivalente efetivamente homologado: a mudança de ORM requer validação com PostgreSQL na Fase 2.

## Testes, incompatibilidades e resultados dos builds

| Gate | Resultado | Log em /tmp |
|---|---|---|
| Inicial offline | BUILD SUCCESS; 177 testes; 11.166 s | `bwserp-bloco04-baseline.log` |
| Após migração online | BUILD SUCCESS; 177 testes; 10.060 s | `bwserp-bloco04-migracao-01-autorizado.log` |
| Regressões corrigidas offline | BUILD SUCCESS; 188 testes; 12.011 s | `bwserp-bloco04-regressoes-corrigido.log` |
| Limpo online / empacotamento | BUILD SUCCESS; 188 testes; 14.813 s | `bwserp-bloco04-pre-final-online.log` |
| Consulta HQL tipada — focado | BUILD SUCCESS; 1 testes; 5.602 s | `bwserp-bloco04-hibernate-tipado.log` |
| Limpo final offline | BUILD SUCCESS; 188 testes; 12.798 s | `bwserp-bloco04-final.log` |

Todos os gates aprovados acima tiveram zero falhas, erros e ignorados. Comando final exigido:

```sh
./mvnw -o -B -ntp clean verify
```

**BUILD SUCCESS: 188 testes; 12,798 s; término 07/12/2026 18:10:50 -03:00; exit code 0.** JDK 21.0.7, Maven Wrapper 3.9.11. JAR `target/bwserp-backend-0.1.0-SNAPSHOT.jar`, OpenAPI e mappers regenerados. Total: 177 → 188, +11; 20 suítes anteriores mantidas e uma nova, total 21. Nenhum teste removido, desabilitado ou enfraquecido.

| Suíte | Antes | Depois | Alteração |
|---|---:|---:|---|
| CompatibilidadeBootTest | 0 | 5 | Configuração real do projeto; defaults, precisão, datas/enums, ProblemDetail e propriedades seguras |
| SegurancaMvcTest | 55 | 60 | Dois casos de quantidade nula/omissa, dois de trailing tokens e um de ausência de sessão; filtros reais mantidos |
| SegurancaConfigTest | 12 | 13 | BCrypt real, sem imprimir hash |
| Outras 18 suítes | 110 | 110 | Casos anteriores preservados; imports/API JSON e consulta tipada adaptados onde necessário |
| **Total** | **177** | **188** | **+11** |

Incompatibilidades resolvidas: JsonNode.fields removido; imports e builders Jackson/WebMvcTest; propriedades de erro renomeadas; novos defaults de inteiros/probes; createQuery(String) depreciado no Session do Hibernate 7. Soluções públicas e estáveis, sem exclusões artificiais de bibliotecas ou ponte legada.

Ocorrências de execução: primeira resolução Maven foi bloqueada pelo sandbox no cache ~/.m2; repetição autorizada permitiu downloads. Um gate offline inicial não tinha dependências do Surefire no cache; downloads concluídos online. Primeira execução dos cinco novos testes falhou porque a fixture tentava registrar ErrorProperties isoladamente: o grupo real pertence a WebProperties. Corrigida a preparação para bindar WebProperties, sem alterar asserções. O build offline anterior ao ajuste HQL já aprovava 188; foi repetido integralmente após remover a API depreciada. Não há falha bloqueante restante.

## Análise de vulnerabilidades executada

Não foi encontrado scanner SCA binário no PATH inspecionado. Foi executada **consulta à API OSV**, sem instalar ferramenta/dependência no produto, para as 150 coordenadas Maven resolvidas e o processador MapStruct 1.6.3: **151 respostas completas, sem advisories correspondentes às versões consultadas**. Um controle positivo com log4j-core 2.14.1 retornou oito registros conhecidos; esse componente não foi instalado nem faz parte da aplicação.

Requisições/respostas em [osv-query.json](target/validation/bloco04/osv-query.json), [osv-result.json](target/validation/bloco04/osv-result.json) e arquivos de controle na mesma pasta. Foram transmitidos apenas nomes/versões públicas de bibliotecas, sem código, payloads, dados pessoais ou credenciais.

**Não se declara ausência de vulnerabilidades.** Limites: cobertura/atualização da base, identificação por versão, sem análise de alcançabilidade, plugins Maven, JDK/SO ou dependências não resolvidas. Não é auditoria geral de segurança. A consulta de suporte da linha Boot é uma evidência independente do resultado OSV.

## Arquivos criados, modificados e removidos

Criados:

- `RELATORIO_CORRECOES_BLOCO_04.md`.
- `src/test/java/br/com/bossawebsolutions/bwserp/config/CompatibilidadeBootTest.java`.

Modificados:

- `AGENTS.md`.
- `API_CONTRACT.md`.
- `ARCHITECTURE.md`.
- `DATA_MODEL.md`.
- `IMPLEMENTATION_REPORT.md`.
- `README.md`.
- `pom.xml`.
- `src/main/java/br/com/bossawebsolutions/bwserp/web/exception/ErrosSeguranca.java`.
- `src/main/resources/application.yml`.
- `src/test/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfigTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/domain/entity/EncapsulamentoTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/domain/repository/MapeamentoTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/web/controller/SegurancaMvcTest.java`.
- `src/test/java/br/com/bossawebsolutions/bwserp/web/exception/DiagnosticoErrosTest.java`.

Removidos: **nenhum**. Documentação obrigatória atualizada; API_CONTRACT e DATA_MODEL registram os efeitos de compatibilidade. Auditoria e relatórios anteriores preservados como históricos. Nenhum arquivo de outro projeto alterado.

Artefatos locais: [evidence.json](target/validation/bloco04/evidence.json), árvores/inventário de dependências, OpenAPI antes/depois, metadados antes/depois, flags JSON e resultados OSV em `target/validation/bloco04/`; Surefire em `target/surefire-reports/`. Esses artefatos e /tmp são temporários e podem ser removidos por clean. Os testes persistidos e este relatório são a referência de retomada.

## Limitações, riscos residuais e validações obrigatórias da Fase 2

- Homologar inicialização com schema real/Flyway/ddl-auto=validate, PostgreSQL 17 e driver/BOM novos. Não houve conexão, migration, DDL ou bootstrap persistente neste bloco.
- Executar JPQL/Specifications/paginação e conferir resultados financeiros, precisão monetária/temporal e SQL gerado pelo Hibernate 7. Metadados preservados não demonstram planos, índices, contagem SQL ou desempenho.
- Validar hidratação, dirty checking, callbacks, Persistable, versões, cascatas e coleção de itens com persistência real; especialmente flush/commit e tradução de conflitos.
- Reexecutar concorrência/rollback/idempotência de vendas/estoque/recebimentos/clientes/último admin conforme os blocos anteriores. Mocks e HQL sem conexão não homologam essas garantias.
- Verificar configuração efetiva de Actuator/erros, limites do servidor e CORS no ambiente futuro. A matriz isolada cobre os comportamentos observados sem iniciar a aplicação integral.
- Hibernate Validator 9.1 está em suporte limitado segundo seu projeto, mas é a versão estável gerenciada e compatível com Boot 4.2. Foi mantido o BOM e validado o comportamento, sem override para 9.2 não testado. Acompanhar atualizações do BOM; suporte OSS ativo de Boot não significa que toda dependência seja a mais recente.
- Revalidar suporte/patches antes de homologação: janela OSS 4.2 termina em 31/12/2027, conforme consulta desta execução. OSV não substitui análise contínua de dependências nem certifica segurança total.

## Parecer final

**AUD-011 RESOLVIDO**: linha Boot com OSS ativo adotada, Java 21 preservado, migração estável validada com 188 testes e comparações concretas. Sem incompatibilidade relevante pendente que exija forçar a atualização. Persistência e operação real continuam pendentes da Fase 2 planejada. Execução encerrada; aguardar novas instruções, sem iniciar reauditoria geral ou Fase 2.
