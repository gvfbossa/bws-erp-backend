# Correções finais da reauditoria — Fase 1 do BWS ERP

Data: **07/12/2026**. Estado: **CONCLUÍDO**. Escopo exclusivo REAUD-001/002/003.

## Resumo executivo

Os três apontamentos estão **RESOLVIDOS no escopo isolado da Fase 1**. JWT exige subject UUID válido; a configuração nativa Jackson 3 rejeita as coerções escalares incompatíveis; o caminho de mensagem JDBC bruta identificado na reauditoria foi bloqueado, com proteção adicional específica para warnings e driver.

Referência: **188 testes aprovados**. Build limpo final: **363 testes aprovados, zero falhas, erros ou ignorados**, em 23 suítes (**+175 execuções**). OpenAPI **idêntico** ao anterior: 19 caminhos/25 operações. Java 21, Spring Boot 4.2.0 e dependências mantidos.

Não há homologação de PostgreSQL, SQL, concorrência, rollback ou sigilo integral de todos os logs JDBC. **F2-28 permanece obrigatório**. Nenhum banco, migration, infraestrutura, frontend, commit, push ou deploy foi executado. A reauditoria histórica foi preservada.

## Referência e metodologia

Leitura integral de AGENTS, ARCHITECTURE, BUSINESS_RULES, API_CONTRACT, IMPLEMENTATION_REPORT e REAUDITORIA_FINAL_BACKEND, além das demais especificações vigentes. Não foi executada nova auditoria geral: a revisão ficou nos três apontamentos e regressões diretamente relacionadas.

Snapshot antes de qualquer alteração em `/tmp/bwserp-reauditoria-fixes-before-5voj949c`: 124 arquivos preexistentes, manifesto SHA-256, fontes/documentos e OpenAPI. Build inicial e totais conferidos no Surefire; contraexemplos reproduzidos novamente usando as dependências existentes e probes temporários, sem alterar fontes. Relatório salvo após referência, primeiro gate, configuração JSON, revisão JDBC e consolidação final.

Testes: decoder/encoder/filtros reais, MVC real com serviços simulados, UsuarioService real com repository simulado, configuração JSON efetiva do Boot, e contexto restrito que carrega application.yml/propriedades/logging sem servidor ou datasource. Hibernate monta SessionFactory com ConnectionProvider que lança AssertionError caso uma conexão seja solicitada. Statements/Connection usados nos testes de batch/warnings são mocks: nenhuma instrução SQL ou DDL é executada.

## Situação individual

| Apontamento | Situação | Evidência isolada atual | Homologação restante |
|---|---|---|---|
| REAUD-001 | **RESOLVIDO** | Validador de subject no decoder e guarda no converter; negativos/positivos com JWT assinado e filtros reais, incluindo serviço real de usuários | Autenticação com persistência real no contexto integral, F2-28 |
| REAUD-002 | **RESOLVIDO** | JsonMapperBuilderCustomizer nativo; 150 negativos MVC e um sucesso PATCH adicional; regressões anteriores de valores válidos preservadas | Contratos no servidor integral; não requer PostgreSQL para a política de binding |
| REAUD-003 | **RESOLVIDO no escopo isolado** | Helper/batch/driver reais sem registro do marcador sensível; warnings/falha de limpeza protegidos; logs gerais e eventId preservados | **PENDENTE F2-28:** constraints e cadeia real de driver/pool/Hibernate/Spring/servidor; não há certificação de sigilo integral |

A pendência de integração planejada não é apresentada como defeito corrigido em banco nem dispensada pelo resultado isolado.

## Soluções implementadas e decisões técnicas

### REAUD-001 — subject JWT

Em `src/main/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfig.java:79` e `:125`:

- JwtClaimValidator exige subject não nulo e UUID textual canônico. A comparação round-trip com UUID.fromString impede formas abreviadas que o parser Java aceita; hexadecimal maiúsculo/minúsculo permanece válido.
- O converter valida subject antes de construir UUID/consultar usuário e lança OAuth2AuthenticationException/invalid_token para invalidez esperada.
- A captura de autenticação ficou restrita a AutenticacaoException. IllegalArgumentException ou outras falhas inesperadas do serviço/repository não são ocultadas como credencial inválida. O catch de IllegalArgumentException da validação está restrito ao parser de UUID.
- UsuarioService.ativo continua consultando existência/atividade e fornecendo perfil atual. Claim sintético de perfil ADMIN não concede papel ADMIN a usuário VENDEDOR; a regressão confere também acesso à listagem administrativa.
- Assinatura HS256, exp obrigatório/futuro, nbf, emissor, audiência, segredo externo, validade de 900 segundos, respostas seguras e desafio Bearer preservados. Sem nova funcionalidade de autenticação.

Testes: SegurancaConfigTest acrescenta seis sujeitos inválidos (ausente, vazio, espaço, malformado, abreviado e UUID com caractere inválido) e UUID maiúsculo válido. JwtSubjectMvcTest acrescenta 11 execuções: seis inválidos no decoder/filtro, usuário inexistente, inativo, dois perfis válidos e propagação de falha inesperada. Os inválidos não alcançam a consulta de usuário; inexistente/inativo usam o serviço real com repository simulado e recebem 401/ProblemDetail/WWW-Authenticate.

### REAUD-002 — coerção escalar Jackson 3

Criado `src/main/java/br/com/bossawebsolutions/bwserp/config/JsonConfig.java:15`, com JsonMapperBuilderCustomizer público do Boot:

| Mecanismo | Política |
|---|---|
| MapperFeature.ALLOW_COERCION_OF_SCALARS=false | Não converter strings em números/booleanos ou strings numéricas em índices de enum |
| EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS=true | Rejeitar ordinais numéricos de enums; a flag pertence a EnumFeature no Jackson 3 |
| CoercionConfig Textual | Rejeitar Integer/Float/Boolean usados em campos String |
| CoercionConfig default EmptyString=Fail | Não converter string vazia em null não textual, inclusive opcionais numéricos/enum/boolean/UUID/data |
| CoercionConfig DateTime | Rejeitar números como datas |
| Configuração anterior preservada | Frações em inteiros, desconhecidos e trailing tokens rejeitados; null em primitivos segue validação anterior |

Não foi criado desserializador próprio, módulo genérico ou dependência. Null JSON real e campos omitidos permanecem válidos onde o contrato permite. Strings vazias em campos textuais opcionais continuam possíveis; enums por nome, datas ISO, UUIDs e números BigDecimal válidos são preservados. Query/path parameters continuam usando a conversão textual HTTP do Spring, separada do binding JSON.

O slice MVC e CompatibilidadeBootTest passaram a importar a configuração de produção; não usam um mapper de teste com políticas independentes. A rejeição é comprovada por 400/REQUISICAO_INVALIDA, sem chamar os casos de uso dos endpoints; a consulta de usuário necessária à autenticação continua ocorrendo antes do binding.

Distribuição das novas execuções negativas em SegurancaMvcTest:

| Grupo | Execuções | Abrangência |
|---|---:|---|
| Enums | 56 | Perfis POST/PATCH, tipos de cliente POST/PATCH, canal, ajuste, forma manual/inicial; números 0/1/1.0, strings 0/1, vazio e boolean |
| Booleanos | 40 | Perecivel POST/PATCH e ativo em produto/cliente/usuário; números, strings true/false/1, vazio/espaço |
| Inteiros | 18 | Quantidade de venda/entrada, delta, peso POST/PATCH e version; strings numéricas/vazias e boolean |
| Dinheiro | 18 | Preço POST/PATCH, custo, preço de item, recebimento manual/inicial; strings e boolean |
| Texto | 12 | SKU, documento, senha e motivo; Integer/Float/Boolean |
| UUID/data | 6 | ClienteId opcional e validade; número/boolean/vazio |
| **Total negativo** | **150** | **Sem chamadas aos casos de uso** |

Um caso positivo novo confere PATCH com version inteiro, ativo false, documento vazio, telefone/tipo null e nome omitido, incluindo corpo e DTO capturado. As regressões anteriores de decimal, precisão, datas, quantidades, nulos e enum textual continuam aprovadas. O escopo é coerção escalar de entrada; não se introduziu um validador genérico de JSON Schema.

### REAUD-003 — logging JDBC

Configuração em `src/main/resources/application.yml:14` e `:31`:

```yaml
spring:
  jpa:
    properties:
      hibernate.jdbc.log.errors: false
      hibernate.jdbc.log.warnings: false
logging:
  level:
    org.hibernate.orm.jdbc.warn: "OFF"
    org.postgresql: "OFF"
```

Decisões justificadas pela inspeção dos fontes das versões efetivamente resolvidas, sem atualizar dependências:

1. **Erros:** Hibernate 7.4.15.Final suporta hibernate.jdbc.log.errors=false. O helper criado com as propriedades reais não emite a mensagem bruta, SQL de contexto ou Throwable. A exceção interna continua contendo sua causa para a tradução segura, sem ser registrada pelo helper.
2. **Warnings:** hibernate.jdbc.log.warnings=false evita enumerar mensagens. O helper ainda tenta clearWarnings e pode registrar Throwable se essa limpeza falhar; por isso a categoria específica `org.hibernate.orm.jdbc.warn` também fica OFF.
3. **Batch:** BatchImpl da versão usada encaminha SQLException/BatchUpdateException ao mesmo helper. Um teste executa o batch real com PreparedStatement simulado que falha e confere ausência do marcador/Throwable nos eventos. A categoria de batch continua ativa; um controle positivo captura sua mensagem INFO segura.
4. **Driver:** PgJDBC 42.7.14 possui WARN com URL/propriedades e registros detalhados fora do helper. Desabilitar só logs Hibernate não protege esses emissores. A categoria específica `org.postgresql` fica OFF pelo mecanismo do Boot; teste chama Driver.parseURL com URL inválida sintética e confirma ausência de registro. Não foi instalado filtro de conteúdo genérico nem usado o antigo loggerLevel do driver.
5. **Diagnóstico preservado:** Hibernate geral, batch e aplicação seguem habilitados; Erros/ProblemDetail/eventId não foram modificados. DiagnosticoErrosTest mantém seus cinco cenários de correlação/sigilo, incluindo ausência de Throwable e MDC novo.

LogsJdbcTest carrega a configuração real de logging e JpaProperties com Spring Boot, mas seu contexto restrito não habilita a aplicação integral, servidor ou persistência. O helper/SessionFactory/batch/driver são reais; JDBC é simulado e o provedor proíbe conexão. Captura no logger raiz verifica a emissão efetiva. Não existe silenciamento global de Hibernate/aplicação. O custo deliberado é não contar com diagnóstico bruto do driver/warnings; investigação usa o diagnóstico sanitizado e reprodução controlada.

**Não se declara sigilo integral dos logs JDBC.** Exceções que atravessarem pool, bootstrap, commit ou outros emissores ainda precisam de captura em cadeia com PostgreSQL real na Fase 2/F2-28.

## Evidências de reprodução antes e depois

Antes: probes recompilados/executados sobre o build inicial desta execução, com segredo e dados exclusivamente sintéticos. Logs `BwserpReauditProbe-before.log` e `BwserpJdbcLogProbe-before.log` no snapshot; ambos exit code 0. Depois: regressões persistidas no projeto, executadas no gate final.

| Contraexemplo | Antes, observado novamente | Depois, observado nos testes |
|---|---|---|
| JWT assinado sem subject ou com subject vazio | Decoder aceita; filtro lança NullPointerException | Decoder rejeita e filtro retorna 401/ProblemDetail/Bearer, sem consulta ao repository |
| Subject malformado | Decoder aceita; converter rejeita texto inválido | Decoder também rejeita; filtro conserva 401 seguro |
| Usuário inexistente/inativo | Casos novos não medidos pelo probe anterior | Serviço real consulta repository simulado e filtro retorna 401; UUID válido do ativo retorna 200 com perfil do servidor |
| POST /usuarios, perfil 0 | Binding ADMIN e 201 com DTO simulado concreto | 400/REQUISICAO_INVALIDA antes de usuarios.criar |
| POST /clientes, tipo 1 | Binding RESTAURANTE e 201 | 400/REQUISICAO_INVALIDA antes de clientes.criar |
| POST /produtos, perecivel 1 | Binding true e 201 | 400/REQUISICAO_INVALIDA antes de produtos.criar |
| String numérica em enum / string boolean | Lacuna confirmada por código/defaults; não medida no probe inicial | Negativos MVC atuais rejeitam com 400 antes do caso de uso |
| Helper JDBC real com SQLException sintética | Dois WARN, um com mensagem integral | Helper com propriedades reais não emite nenhum evento, inclusive conversão/encadeamento |
| Falha de warnings/batch/URL no driver | Emissores revistos nos fontes; não medidos no probe inicial | Warnings/clearWarnings/driver sem eventos; batch sem marcador/Throwable, preservando causa e logs seguros |

As respostas 201 anteriores eram prova de binding/contrato no slice com mocks, não de gravação em banco. Os resultados posteriores não são alegação de rollback/constraints reais.

## Testes e resultados dos gates

| Gate | Resultado efetivo | Log em /tmp |
|---|---|---|
| Referência limpa | BUILD SUCCESS; 188; 14,633 s; 18:53:35 -03:00 | bwserp-reauditoria-fixes-baseline.log |
| REAUD-001 | BUILD SUCCESS; 206; 13,151 s; 18:55:56 -03:00 | bwserp-reauditoria-fixes-jwt.log |
| REAUD-002 | BUILD SUCCESS; 349; 14,670 s; 19:00:20 -03:00 | bwserp-reauditoria-fixes-json-02.log |
| REAUD-003 | BUILD SUCCESS; 355; 14,269 s; 19:07:16 -03:00 | bwserp-reauditoria-fixes-jdbc-03.log |
| **Final limpo** | **BUILD SUCCESS; 363; 15,045 s; 19:09:17 -03:00** | **bwserp-reauditoria-fixes-final.log** |

Todos os gates aprovados: **zero falhas, erros ou ignorados**. Os oito casos adicionais entre 355 e 363 cobrem explicitamente ordinal 1 em cada entrada enum, incluindo o contraexemplo exato de cliente. O teste novo de perfil também confere autorização efetiva na rota de usuários, não apenas o campo da resposta /me.

Ocorrências intermediárias não ocultadas: o primeiro ensaio JSON não compilou por usar a localização antiga da flag de enum; corrigido para EnumFeature do Jackson 3. Os dois primeiros ensaios do teste JDBC não compilaram por tipo Map<String,String>/Map<String,Object> e ambiguidade AssertJ (SQLException também é Iterable); corrigidas a cópia tipada do mapa e a seleção do overload Throwable, mantendo a verificação de identidade da causa. Não houve remoção/supressão de asserção. Logs de falha: `bwserp-reauditoria-fixes-json.log`, `bwserp-reauditoria-fixes-jdbc.log`, `bwserp-reauditoria-fixes-jdbc-02.log`.

Comando final executado:

```sh
./mvnw -o -B -ntp clean verify
```

Exit code 0, JDK 21.0.7/Java release 21, Wrapper Maven 3.9.11, Boot 4.2.0. JAR executável e OpenAPI regenerados. Totais abaixo extraídos dos XML Surefire, sem copiar resultado histórico:

| Suíte | Antes | Depois | Alteração |
|---|---:|---:|---|
| SegurancaConfigTest | 13 | 20 | +7 decoder/subject; 13 anteriores preservados |
| JwtSubjectMvcTest | 0 | 11 | Novo: decoder/filtro/serviço de usuários real e autorização por perfil |
| SegurancaMvcTest | 60 | 211 | +150 negativos de coerção e um PATCH positivo |
| LogsJdbcTest | 0 | 6 | Novo: propriedades, helper/encadeamento, warnings, limpeza, batch, driver |
| Outras 19 suítes anteriores | 115 | 115 | Contagens mantidas; CompatibilidadeBootTest apenas recebe a configuração JSON de produção |
| **Total** | **188** | **363** | **+175; 21 → 23 suítes; zero skipped** |

Nenhum teste removido, desabilitado ou enfraquecido. Comparação por AST do compilador Java confirmou **177 métodos preexistentes preservados**, incluindo testes e auxiliares; as contagens das suítes também foram conferidas na revisão final. Sem percentuais inventados de cobertura e sem testes de PostgreSQL.

## Contratos REST e comparação OpenAPI

Comparação integral do JSON anterior ao build inicial com `target/openapi.json` final: **idênticos semanticamente e com o mesmo SHA-256** `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`. **19 caminhos, 25 operações**; nenhuma adição/remoção de schema, campo, enum, required, parâmetro, resposta, header, exemplo ou requisito de segurança.

Mudanças comportamentais intencionais: JWT sem identidade válida passa a falhar de forma segura; entradas JSON de tipos incompatíveis passam a 400, incluindo strings vazias antes convertidas em null não textual. Não são contratos válidos a preservar por retrocompatibilidade. Valores válidos, campos opcionais/null, semântica de PATCH, precisão monetária e JSON de sucesso/ProblemDetail/eventId permanecem. Nenhuma regressão documental identificada.

Não houve alteração de entidades, mapeamentos JPA, JPQL, enums, serviços de negócio, locks, idempotência ou annotations transacionais; hashes desses arquivos e do pom são iguais ao snapshot. Isso preserva a implementação anterior, sem transformar os testes isolados em homologação real das 13 correções originais.

## Arquivos criados, modificados e removidos

Caminhos relativos à raiz do projeto. Nenhum arquivo de outro projeto alterado.

Criados:

- `RELATORIO_CORRECOES_REAUDITORIA.md`
- `src/main/java/br/com/bossawebsolutions/bwserp/config/JsonConfig.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/config/LogsJdbcTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/controller/JwtSubjectMvcTest.java`

Modificados:

- `API_CONTRACT.md`
- `ARCHITECTURE.md`
- `IMPLEMENTATION_REPORT.md`
- `README.md`
- `src/main/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfig.java`
- `src/main/resources/application.yml`
- `src/test/java/br/com/bossawebsolutions/bwserp/config/CompatibilidadeBootTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfigTest.java`
- `src/test/java/br/com/bossawebsolutions/bwserp/web/controller/SegurancaMvcTest.java`

Removidos: **nenhum**. AGENTS.md, BUSINESS_RULES.md, DATA_MODEL.md, auditoria original, reauditoria final, relatórios dos blocos anteriores, pom/Wrapper, entidades/repositories/serviços/mappers/controllers/handlers permanecem sem alteração. As especificações afetadas de entrada e logging foram atualizadas em API_CONTRACT, ARCHITECTURE e README; IMPLEMENTATION_REPORT registra a execução.

Artefatos descartáveis em target (classes, Surefire, JAR e OpenAPI) regenerados. Fontes das bibliotecas consultados somente em arquivos temporários; não acrescentados como dependência/plugin do produto.

## Fontes técnicas verificáveis

- [Spring Security 7.2 — Resource Server JWT e validadores](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).
- [Jackson databind 3.1.8 — fontes publicadas](https://repo.maven.apache.org/maven2/tools/jackson/core/jackson-databind/3.1.8/jackson-databind-3.1.8-sources.jar): EnumFeature, CoercionConfigs, MapperBuilder e deserializadores nativos.
- [Hibernate JdbcSettings — LOG_JDBC_ERRORS/WARNINGS](https://docs.hibernate.org/orm/7.4/javadocs/org/hibernate/cfg/JdbcSettings.html#LOG_JDBC_ERRORS).
- [Hibernate ORM 7.4.15.Final — fontes publicadas](https://repo.maven.apache.org/maven2/org/hibernate/orm/hibernate-core/7.4.15.Final/hibernate-core-7.4.15.Final-sources.jar): SqlExceptionHelper, BatchImpl e JdbcBatchLogging.
- [PgJDBC 42.7.14 — fontes publicadas](https://repo.maven.apache.org/maven2/org/postgresql/postgresql/42.7.14/postgresql-42.7.14-sources.jar): Driver.parseURL, categorias e registros de URL/propriedades.

APIs/configurações confirmadas nas versões resolvidas, além da documentação; nenhuma versão foi atualizada nesta execução.

## Limitações, riscos residuais e pendências obrigatórias da Fase 2

1. **F2-28:** capturar a cadeia integral de logs com PostgreSQL real e violações reais de unique/check/FK/versão, inclusive falhas de flush/commit, operações batch, warnings/limpeza, conexão/pool, bootstrap e servidor. Conferir mensagens, parâmetros e Throwable de todos os emissores relevantes. Os testes atuais cobrem emissores específicos, não certificam sigilo integral.
2. Validar autenticação integral com usuário persistido, inativação e mudança de papel, JWT inválido 401/Bearer e diagnóstico inesperado seguro. Rejeição de subject/coerção em si está comprovada isoladamente.
3. Inicialização, Flyway/schema/constraints, hidratação/Persistable/callbacks/dirty checking/cascatas, SQL/agregações/paginação, locks/versões/concorrência, idempotência real, rollback, contagem SQL/planos/índices e recuperação continuam conforme a matriz F2-01–29 da reauditoria histórica. Nenhuma dessas validações foi implementada ou dispensada agora.
4. A política de logging reduz diagnóstico bruto de driver/warnings deliberadamente; manter o evento sanitizado, usar reprodução sintética e não habilitar DEBUG/TRACE irrestrito para investigar problemas com dados reais. Sobrescritas de configuração no ambiente futuro devem ser revisadas no gate de logging.
5. Mocks de JDBC/repositories não validam driver conectado ou transações; H2 não foi utilizado. Não foi realizada nova auditoria geral, análise de vulnerabilidades ou certificação para produção.

## Parecer técnico sobre o encerramento da Fase 1

**Fase 1 encerrada no escopo autorizado, com as três correções finais resolvidas isoladamente e build limpo aprovado.** Não permanece falha bloqueante conhecida nesses três apontamentos. Preservadas as 13 correções anteriores e os contratos válidos, sem refatoração geral ou expansão de funcionalidades.

Este parecer não substitui a homologação PostgreSQL da Fase 2, não afirma sigilo integral de todos os logs JDBC e não aprova produção. REAUDITORIA_FINAL_BACKEND.md permanece como registro histórico; este relatório documenta as correções posteriores.

Execução encerrada; aguardar novas instruções. **Fase 2 não iniciada.**
