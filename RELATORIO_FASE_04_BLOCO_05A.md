# BWS ERP — Fase 04 — Bloco 05A

Auditoria e atualização controlada de dependências — checkpoint de 14/12/2026.

**Estado vigente — encerramento técnico aprovado com ressalvas:** em14/12/2026, o responsável aprovou expressamente o encerramento do Bloco04.5A/05A e a E05A-DEV-01 revista na22.6, exclusivamente para desenvolvimento controlado. Registro, controles confirmados/restrições e backlog na22.7. **Sem autorização comercial, sem liberação de operações com controles não comprovados e sem autorização para iniciar o próximo bloco.** Angular21 e arquitetura mantidos.

**Checkpoint anterior22.6 — conclusão da coleta complementar:** seção22.6. Cinco CVEs Spring Security não aplicáveis ao baseline7.2.0; nenhum impedimento técnico geral identificado para desenvolvimento local controlado. Achados de tooling incluem alto em plugins e crítico de extração no npm. **Parecer favorável ao encerramento técnico com ressalvas, condicionado à aprovação explícita da E05A-DEV-01 revista e confirmação de suas contenções; não é homologação comercial nem autorização para iniciar04.1A.** Angular21 mantido.

**Checkpoint anterior22.5 — redirecionamento estratégico:** manter Angular21 e arquitetura; migração22 adiada para backlog, sem novos estudos. Seção22.5 apresenta exposição concreta, contenções, classificação das pendências e proposta de encerramento. Coletor complementar reduzido à segurança do baseline. Faltam resultados externos específicos e decisão sobre exceção de risco; **Bloco05A ainda não homologado**.

**Checkpoint anterior22.4:** estudo Angular22 e complemento da auditoria na seção22.4 e em `RELATORIO_VIABILIDADE_ANGULAR_22.md`. Parecer de viabilidade: **INCONCLUSIVA POR FALTA DE EVIDÊNCIAS** para liberar implementação. Coleta complementar única preparada; nenhuma migração executada. Bloco05A não homologado.

**Checkpoint anterior22.3:** análise da coleta externa concluída na seção 22.3; nenhum lote corretivo compatível com Angular 21 foi identificado. Proposta: manter versões, sem instalação corretiva nesta retomada; decidir encaminhamento dos bloqueios. Bloco não homologado.

**Checkpoint anterior após recebimento das evidências manuais:** auditoria npm atual fornecida pelo responsável validada (18 dev / 0 runtime); POM efetivo validado; análise preliminar e consultas consolidadas na seção 22.2. Nenhuma atualização aplicada; bloco ainda não homologado. Os checkpoints anteriores abaixo permanecem como histórico.

**Estado do checkpoint inicial: BLOQUEADO / NÃO HOMOLOGADO.** A etapa dependente de rede foi interrompida conforme a instrução do usuário. Não foi aplicada nenhuma atualização de dependência. Há trabalho preparatório verificável, mas não há auditoria atual completa nem parecer favorável ao encerramento do bloco.

## 1. Resumo executivo

Baseline confirmado, inicialmente limpo, em ambos os projetos. Foram lidos os dois AGENTS.md e as recomendações/critério de aceite de 04.5A em `RELATORIO_FASE_04_BLOCO_00.md`. Entre a tag histórica e o HEAD backend, a única diferença rastreada é o relatório do Bloco00. Não houve divergência não autorizada que impedisse começar a inspeção.

A consulta real de auditoria npm ao registry oficial falhou com **`getaddrinfo ENOTFOUND registry.npmjs.org`**, código de saída 1 e ausência de metadata válida de auditoria. Não é um resultado de zero vulnerabilidades. Nenhum mecanismo alternativo de acesso, elevação de permissões, proxy, download manual ou nova tentativa de registry foi utilizado depois do bloqueio. Foram interrompidas auditorias/downloads/atualizações dependentes de rede, inclusive as consultas de advisories backend ainda não realizadas.

Concluídos sem rede: árvore e lista Maven efetivas de dependências, inventário do lock/frontend, `npm ls` offline, captura de hashes e preparação do coletor de evidências para novos diretórios. O POM efetivo não foi gerado: Maven Help3.5.2 não está no cache. Esse bloqueio é de resolução offline do plugin, não falha de compilação da aplicação.

Nenhuma versão, fonte da aplicação, teste funcional, contrato REST/OpenAPI, migration, budget ou regra de negócio foi alterado. Apenas o coletor de auditoria frontend, READMEs e IMPLEMENTATION_REPORTs receberam mudanças preparatórias/documentais, além deste relatório. A verificação de sintaxe do coletor e quatro probes isolados em memória passaram; **nenhuma suíte funcional foi executada neste bloco**.437 backend / 534 frontend / 971 total continuam históricos.

Não existe contagem atual válida de vulnerabilidades antes/depois. O histórico permanece18 registros de pacotes vulneráveis de desenvolvimento, 17 moderados / 1 alto, e 0 runtime; não foi possível confirmar sua situação atual ou a existência de patches compatíveis. O risco alto histórico não foi resolvido nem recebeu exceção humana formal. O bloco está apto à revisão do checkpoint, **não à aprovação de homologação ou avanço para04.1A**.

## 2. Estado inicial dos repositórios

| Item | Backend | Frontend |
|---|---|---|
| Raiz | `/home/gvfbossa/Bossa Web Solutions/workspace/backend/bws-erp` | `/home/gvfbossa/Bossa Web Solutions/workspace/frontend/bws-erp` |
| Branch | master | master |
| HEAD | `8f983abd6c5f586b5be7d38f6f11862ae5316ed5` | `6c1f79fb104d805908442e17768e70fe459fe4f3` |
| Tag histórica v0.1.0 | `6e860e5a9bdebd174936f13b2dc6f57999ba81e1` | `6c1f79fb104d805908442e17768e70fe459fe4f3` |
| git status inicial | Limpo | Limpo |
| Diferença autorizada da tag | Inclusão de RELATORIO_FASE_04_BLOCO_00.md | Nenhuma |

Comandos de validação: `git status --porcelain=v1 --untracked-files=all`, `git branch --show-current`, `git rev-parse HEAD`, `git rev-parse 'v0.1.0^{commit}'` e `git diff --name-status v0.1.0 HEAD`. Sem consulta a remoto Git.

Antes de editar arquivos rastreados, foram preservados manifestos de hashes em `target/validation/bloco-04-05a/baseline.json` no backend e `artifacts/bloco-04-05a/baseline.json` no frontend:147 arquivos rastreados backend e 323 frontend. O manifesto frontend também acompanha 682 arquivos de evidências anteriores em artifacts, excluindo o diretório novo do bloco. `.env` real não foi lido; o inventário exclui nomes reais de arquivos de ambiente. Arquivos `.env.example` versionados podem ser conferidos sem acessar credenciais reais.

Os bloqueios de rede não justificaram alterar manifests ou descartar trabalho. Instruções históricas de não alterar dependências/backend nos AGENTS de fases anteriores são superadas exclusivamente pelo escopo autorizado deste bloco; contratos, negócio, migrations e demais pendências continuam preservados. Não foram iniciados04.1A, autenticação, recuperação, preços, estoque idempotente ou SaaS.

## 3. Inventário inicial

### 3.1. Ferramentas efetivamente executadas

| Ferramenta | Versão/estado observado | Método |
|---|---|---|
| JDK | OpenJDK21.0.7, build21.0.7+6-Ubuntu-0ubuntu124.04,amd64 | `java -version` e `./mvnw -v` |
| Maven |3.9.11| Wrapper existente, `./mvnw -v` |
| Maven Wrapper |3.3.4, only-script; distribuição3.9.11 com checksum configurado| `.mvn/wrapper/maven-wrapper.properties` |
| Node.js |22.13.1| `node --version` |
| npm |10.9.2| `npm --version`; corresponde a packageManager do projeto |
| Ambiente |Linux6.8.0-51-generic, UTF-8| saída Maven |

Não houve atualização de ferramentas ou instalação no sistema. JDK/Node/npm utilizados são identificados, mas seu estado atual de patches/suporte de segurança não foi homologado por essa identificação.

### 3.2. Backend — dependências efetivas e escopos

`dependency:tree` e `dependency:list` executaram offline pelo plugin 3.11.0 já disponível. Lista de **163 coordenadas distintas**:106 compile, 11 runtime e 46 test. Compile e runtime participam do modelo de execução; compile não significa exclusivamente ferramenta de build. O processador e os plugins são inventariados separadamente.

Evidências completas: `target/validation/bloco-04-05a/dependency-tree-before.txt`, `dependency-list-before.txt` e `inventory-before.json`. A árvore preserva caminhos transitivos e indica duplicatas omitidas pela mediação. A inspeção não encontrou `omitted for conflict` ou dependências pré-release nas coordenadas resolvidas; o próprio produto tem versão 0.1.0-SNAPSHOT e não é uma dependência externa vulnerável por esse rótulo.

| Componente | Versão efetiva inicial | Escopo/origem |
|---|---|---|
| Spring Boot parent/starters |4.2.0| parent e BOM; starters de aplicação e testes |
| Spring Framework/core/MVC |7.1.0| compile, por Boot |
| Spring Security |7.2.0| compile, starters Security/resource-server |
| Spring Data JPA |4.2.0| compile |
| Hibernate ORM |7.4.15.Final| compile, Data JPA |
| Hibernate Validator |9.1.6.Final| compile, Validation |
| Jackson core/databind |3.1.8| compile, namespace tools.jackson |
| Jackson annotations |2.21| artefato de annotations mantido pelo Jackson3; não é ponte databind2 |
| Flyway/core/PostgreSQL |12.11.0| compile, starter/módulo PostgreSQL |
| PostgreSQL JDBC |42.7.14| runtime |
| Tomcat embed |11.0.27| compile, starter webmvc/Tomcat |
| Nimbus JOSE JWT |10.9.1| compile, Security JOSE |
| Logback classic/core |1.6.6| compile, logging |
| Springdoc |3.2.1| compile, versão externa explícita |
| MapStruct |1.6.3| compile; processor1.6.3 configurado no compiler |
| Testcontainers/core/JDBC/PostgreSQL |2.0.5| test, coordenada testcontainers-postgresql |
| JUnit Jupiter/Platform |6.1.3| test, starters de teste |
| Mockito/core/Jupiter |5.24.0| test; agente Surefire existente |

A leitura ZIP do JAR local encontrou 104 bibliotecas, contra 117 coordenadas compile/runtime: 14 starters do modelo não aparecem no JAR, que inclui adicionalmente spring-boot-jarmode-tools4.2.0. A diferença foi explicitamente inspecionada, não convertida em falsa contagem de vulnerabilidades. O JAR não foi executado/recriado nem usado para uma homologação nova.

### 3.3. Plugins, processadores e Wrapper

O pom declara Boot Maven Plugin, Compiler com MapStruct processor e Surefire com javaagent Mockito. As propriedades dos POMs Boot4.2.0 já em cache informam Compiler3.16.0, Surefire/Failsafe3.6.1, Dependency3.11.0, Resources3.5.0, Jar3.5.1, Clean3.5.0 e Help3.5.2. **Propriedades gerenciadas não são prova de execução de todos esses plugins nem inventário completo de suas dependências transitivas**. MapStruct processor1.6.3 permanece explícito no pom.

`help:effective-pom` offline retornou1: org.apache.maven.plugins:maven-help-plugin3.5.2 ausente no cache. Maven também informou descritores de outros plugins gerenciados indisponíveis offline. Não foram baixados nem habilitados plugins para preencher o inventário após o bloqueio. Inventário efetivo completo de build/processor transitivo permanece pendente.

Wrapper mantém distributionSha256Sum configurado: `0d7125e8c91097b36edb990ea5934e6c68b4440eef4ea96510a0f6815e7eeadb`. Os scripts/properties foram comparados por hash ao baseline; não foi feita nova verificação externa da distribuição ou dos seus bytes em cache. A presença do checksum é uma proteção configurada, não uma auditoria atual do Maven/JDK.

### 3.4. Frontend — manifests, lock e instalação existente

| Grupo | Versões iniciais principais |
|---|---|
| Runtime direto | Angular21.2.27; CDK/Material21.2.14; Inter5.2.8; Lucide1.89.0; Chart.js4.6.3; RxJS7.8.2; tslib2.8.1 |
| Compilação/empacotamento | Angular CLI/build21.2.32; compiler-cli21.2.27; TypeScript5.9.3; Tailwind/PostCSS4.3.5/8.5.34 |
| Lint/formatação | angular-eslint21.4.0; ESLint/@eslint/js10.16.0/10.0.1; typescript-eslint8.75.0; Prettier3.8.1 |
| Testes/tipos | Playwright1.65.2; Vitest4.1.12; jsdom28.0.0; @types/node22.20.7 |

LockfileVersion 3, 718 entradas além da raiz: 701 dev e 17 runtime/compartilhadas. São entradas de resolução incluindo opcionais de plataformas; não são quantidade de pacotes instalados no Linux ou de bibliotecas incorporadas ao bundle. `npm ls --all --json --offline` retornou0, sem problems. Evidências: `artifacts/bloco-04-05a/npm-ls-before.json` e `inventory-before.json`.

Raiz do lock corresponde exatamente a dependencies/devDependencies do package.json.712 entradas possuem resolved/integrity; as 6 sem campos são opcionais `inBundle` dentro de @tailwindcss/oxide-wasm32-wasi (@emnapi/core/runtime/wasi-threads, @napi-rs/wasm-runtime, @tybys/wasm-util e tslib). Esse metadado explica a diferença; não foi tratada como lock corrompido. Não se verificaram novamente os bytes de tarballs, assinaturas ou proveniência no registry.

Hashes iniciais: package.json `696abcae75f09cf52c054fadefa880d32cb2e8803dc667d95c590cc91e1b0042`; package-lock.json `c3142dfabbf1220f39d26a667e128a035e5cfa3fe98eaedb55cc02c7684e17d8`.

Scripts de instalação indicados no lock: @parcel/watcher2.6.0, esbuild0.28.1, fsevents2.3.3, lmdb3.5.1 e msgpackr-extract3.0.7. Incluem componentes nativos/opcionais, não foram executados nesta tentativa. Rolldown1.0.0-rc.4 e Gensync1.0.0-beta.2 são pré-lançamentos transitivos existentes, sem introdução neste bloco. Não presumir vulnerabilidade só pelo rótulo, nem estabilidade homologada de uma atualização que não ocorreu.

## 4. Fontes consultadas e datas

Data da execução:14/12/2026; tentativa npm registrada em 19:28:21 UTC / 16:28:21 São Paulo.

| Fonte | Consulta/resultado | Alcance |
|---|---|---|
| [Matriz oficial Angular](https://angular.dev/reference/versions) | Acessada antes do bloqueio npm,14/12/2026 | Angular21 admite Node^20.19/^22.12/^24, TypeScript>=5.9<6 e RxJS^6.5.3 ou^7.4; a combinação atual está nesses intervalos. Não seleciona versão corretiva |
| [API oficial de gerações Spring Boot](https://api.spring.io/projects/spring-boot/generations) | Ferramenta de navegação informou URL inacessível antes da tentativa npm | Não foi obtida resposta válida de suporte; não reafirmar prazo OSS histórico como consulta atual |
| [Registry oficial npm](https://registry.npmjs.org/) — endpoint de audit | npm audit real, falha de DNS ENOTFOUND | Sem metadata válida; nenhum resultado atual de advisories |
| POM/árvore Maven e POMs Boot em cache local | Inspeção offline nesta execução | Versões/resolução locais, sem atualização de advisories ou suporte |
| AGENTS, relatório00/P04-005, READMEs/IMPLEMENTATION_REPORTs, relatóriosF2.4/03.06B | Documentação local; contexto já lido e recortes dirigidos reconferidos | Especificações e evidências históricas, não auditoria atual |
| artifacts/bloco-03-06b/npm-audit.json e npm-audit-runtime.json | JSONs preservados, lidos localmente | Histórico18dev/0runtime |

OSV/GitHub Advisories/CVEs, Maven Central para seleção de novos patches e matrizes adicionais de Springdoc/Boot/Node/npm não foram consultados depois do bloqueio. Não houve fallback pelo navegador para substituir o acesso npm negado ao ambiente. Ausência de advisory em uma fonte histórica não é garantia absoluta; esta tentativa sequer concluiu a consulta atual necessária.

## 5. Auditoria inicial backend

Inventário atual de dependências foi gerado, porém **auditoria externa atual não concluída**. A consulta OSV de 07/12 registrada em REAUDITORIA_FINAL_BACKEND/relatório00 alcançava150 JARs + processador e não demonstrava advisories naquela data. Não equivale ao inventário 163 atual, não cobre automaticamente todos os testes/plugins/JDK e não foi reutilizada como scan novo.

Para cada componente da tabela3.2 permanecem pendentes: confirmação de CVE/advisory, severidade, aplicabilidade, versão corretiva e matriz de suporte contemporânea. Não foi inventada vulnerabilidade nem declarada ausência com base em número de versão. Caminhos e escopos estão na árvore para a retomada. Plugins/processadores também executam código durante build e não são dispensados por estarem fora do runtime.

Nenhum override do BOM, exclusão Maven, mudança de Boot, Java, Jackson ou Springdoc foi realizado. O bloqueio não justificou upgrade preventivo sem evidência.

## 6. Auditoria inicial frontend

Comando real tentado:

```sh
npm audit --json --registry=https://registry.npmjs.org --fetch-retries=0 --fetch-timeout=15000 --logs-dir=artifacts/bloco-04-05a/npm-logs
```

Código1; erro: `npm warn audit request to https://registry.npmjs.org/-/npm/v1/security/audits/quick failed, reason: getaddrinfo ENOTFOUND registry.npmjs.org`. O JSON retornado contém erro e não contém contagem válida de vulnerabilidades. A execução foi capturada antes de editar o coletor.

Evidências: `npm-audit-before.json`, `npm-audit-before.stderr.txt`, `npm-audit-before.execution.json` e log npm no diretório novo. A saída do subprocesso de auditoria é1; o wrapper de captura Python concluiu 0 por ter salvo o bloqueio, não por aprovar a auditoria.

Não foi executada consulta omit=dev depois da falha: seria repetir uma etapa dependente da mesma rede indisponível. A separação dev/runtime **atual** ficou pendente; o inventário estático separa escopos, não contagens de vulnerabilidade. Histórico: 18 registros dev, 17 moderados / 1 alto, 0 runtime.

## 7. Vulnerabilidades e caminhos transitivos

A tabela abaixo conserva o diagnóstico **histórico** e o confronto com versões ainda presentes no lock. Não é confirmação atual de advisory, exploit ou patch disponível.

| Cadeia/versão presente | Evidência histórica | Aplicabilidade/pendência |
|---|---|---|
| CLI21.2.32 → pacote21.5.1 → tar7.5.24; node-gyp12.4.0 também depende de tar | tar alto, múltiplos advisories; por exemplo GHSA-mhqm-9wj8-w7r4 nos JSONs antigos | Extração/instalação de pacotes pode afetar build; não é descartável por dev=true. Atualizar pais/ranges somente após consulta atual |
| CLI → pacote → npm-packlist10.0.4 → ignore-walk8.0.0 → minimatch10.2.6 | Registros moderados/metavulnerabilidades no histórico | Existem minimatch 11.0.12 no topo e 10.2.6 aninhados em ignore-walk,glob e@tufjs/models. Atualizar só o topo não corrige as cópias |
| CLI → pacote → sigstore4.1.1 → @sigstore/tuf4.0.2 → tuf-js4.1.0 → @tufjs/models4.1.0 | Moderados propagados pelo histórico | Verificar compatibilidade dos pais e funções efetivamente usadas; ausência de dados atuais impede aprovar |
| cacache20.0.4 / @npmcli/package-json7.0.5 → glob13.0.7 → minimatch10.2.6 | glob deprecado e registros moderados | Padrões/expansão/ignore no tooling; sem experimento de exploração |
| build21.2.32 → beasties0.4.1 → css-select6.0.0 / css-what7.0.0 | Moderados relacionados a CSS/parser no histórico | Build/otimização pode processar conteúdo; futura correção requer regressão do CSS crítico/bundle |
| angular-eslint21.4.0 e @angular-eslint/builder/schematics | Metavulnerabilidades associadas ao CLI | Compatibilidade Angular/ESLint/TypeScript deve preceder qualquer atualização |

Os 18 registros históricos incluem também os pais das cadeias; não representam18 CVEs distintas. As faixas históricas de tar incluem correções fora de7.x, mas não se definiu uma versão nova adequada sem registry/matriz. Não executar major transitiva por override para silenciar audit.

Risco remanescente principal: **tar alto no histórico, ainda instalado no mesmo lock, sem correção ou exceção formal**. A explorabilidade específica do ERP não foi provada; tampouco foi provada irrelevância. O inventário atual de build permite continuidade da investigação, não aprovação comercial.

## 8. Estratégia de atualização

A estratégia aprovada pelo pedido foi mantida: patch compatível → dependência direta que resolva transitiva → minor oficialmente compatível quando necessário → manter versão sem justificativa de mudança. Mudanças major/linha/Java principal ou schema exigem autorização própria/interrupção.

Na presente execução, o bloqueio aconteceu **antes da seleção de versões corretivas**. Por isso, não houve grupo de atualizações aplicado, npm install/ci, downloads, audit fix, force, legacy-peer-deps, downgrade Angular, override arbitrário ou exclusão Maven.

Para retomar: validar baseline e diff deste checkpoint; obter conectividade pelos meios normais autorizados do ambiente; executar consulta atual completa e omit=dev em destinos novos; consultar múltiplas fontes e matrizes oficiais; fechar grupo mínimo de patches e seu impacto; só então alterar manifests/lock e executar gates. Não alterar DNS/proxy/permissões por conta deste relatório.

## 9. Alterações efetivamente realizadas e checkpoints

| Etapa | Resultado real |
|---|---|
| Baseline e hashes | Confirmados antes de edições |
| Fontes oficiais iniciais | Matriz Angular obtida; API Boot inacessível pela ferramenta |
| Audit npm | Falhou ENOTFOUND; etapas dependentes de rede interrompidas |
| Inventário Maven offline | tree/list concluídos; effective-pom falhou por plugin fora do cache |
| Inventário npm offline | Lock/manifests/resolução existente inspecionados; npm ls0 |
| Coletor | Ajustado exclusivamente para evidências04.5A e classificação de sucesso/falha; sem nova consulta real depois do bloqueio |
| Probes do coletor | Quatro cenários isolados aprovados após corrigir um stub do probe inicial |
| Checkpoint documental | Este relatório, READMEs e IMPLEMENTATION_REPORTs; sem novas funcionalidades |

Mudança de `scripts/dependency-evidence.mjs`:

- Novo diretório por execução: `artifacts/bloco-04-05a/audit-<instante-UTC>`. Saídas brutas criadas com flagwx; nenhuma escrita em 03.06B.
- Registry público explícito, sem retries de fetch e com limites de15s/30s para chamada/processo. Isso limita duração, não contorna falha de rede.
- Saída JSON preservada e arquivo `.execution.json` com exitCode/signal/validAudit. JSON inválido/erro/timeout não vira zero vulnerabilidades nem comparação aprovada.
- Exit1com metadata válida de vulnerabilidades continua aceito como auditoria concluída com achados, não árvore segura.
- Comparação histórica passa a usar03.06B e explicita que mudanças de advisories não comprovam alterações de dependências.

`scripts/run-gates.mjs` e runners Playwright continuam com destinos históricos. **Não executar npm run verify como está na retomada**; preparar novos destinos antes. Não houve necessidade de alterar esses runners enquanto os gates permanecem bloqueados. Essa pendência evita sobrescrever evidências antigas sob pretexto de homologar.

## 10. Versões anteriores e posteriores

**Nenhuma versão foi alterada.** Todas as versões da seção 3 permanecem idênticas; o inventário posterior de dependências é o mesmo porque pom.xml/package.json/package-lock.json não mudaram. Não se afirma ter executado uma auditoria posterior de vulnerabilidades.

| Grupo | Antes | Depois |
|---|---|---|
| Java/Boot/BOM/Framework/Security/Hibernate/Jackson/Flyway/PG/Tomcat/Nimbus/Logback | Versões em3.1/3.2 | Iguais |
| Springdoc/MapStruct/Testcontainers/JUnit/Mockito | Versões em3.2 | Iguais |
| Maven/Wrapper/plugins/processor | Versões e limites em3.1/3.3 | Iguais; inventário completo de plugins pendente |
| Angular/Material/CLI/build/ESLint/TS/Tailwind/test tooling | Versões em3.4 | Iguais |
| tar e demais cadeias transitivas | Versões em7 | Iguais |

## 11. Compatibilidade e suporte

A matriz Angular consultada sustenta os intervalos Node/TS/RxJS do conjunto existente. Não sustenta um upgrade de CLI/ESLint ainda não selecionado. Não se trocou versão para aproveitar o suporte de outra major.

Boot4.2.0/Jackson3/Java21 e Springdoc3.2.1 seguem o baseline local. A validade temporal de suporte registrada historicamente precisa de consulta atual válida; a API oficial de gerações não pôde ser lida nesta tentativa. JDK21.0.7/Node22.13.1/npm10.9.2não foram certificados como os patches seguros mais recentes.

Sem alterações de stack, não houve adaptação de JSON, JPA, DI, contracts, transações ou locks. Não foi aplicada atualização que exigisse schema. Qualquer exigência de schema em tentativa futura deve parar essa atualização conforme o pedido.

## 12. Auditoria posterior

**Não executada.** A consulta inicial atual não terminou e nenhuma atualização foi aplicada; repetir audit após o bloqueio contrariaria a instrução de interromper a etapa dependente de rede.

| Escopo | Histórico | Atual antes | Atual depois |
|---|---|---|---|
| Frontend runtime |0 registros em 03.06B| Indeterminado | Indeterminado |
| Frontend desenvolvimento |18 registros, 17 moderados / 1 alto em 03.06B| Indeterminado, audit inválido | Indeterminado |
| Backend runtime/test/build/JDK | Consulta histórica limitada sem advisory encontrado | Não concluído | Não concluído |

Vulnerabilidades corrigidas neste bloco: **nenhuma correção aplicada**. Novas vulnerabilidades introduzidas por atualização: não houve atualização, mas isso não permite certificar ausência de vulnerabilidades novas na base pública para o mesmo código/lock. Inventários estáticos iguais não substituem consultas atualizadas.

## 13. Vulnerabilidades remanescentes

As cadeias da seção 7 permanecem sem tratamento nesta tentativa. A situação atual de cada advisory/severidade/faixa precisa ser reconfirmada. Não foram omitidos achados altos por escopo dev.

| Item | Alternativas/impedimento | Medidas possíveis e aprovação |
|---|---|---|
| tar alto histórico | Atualizar pais para resolver versão corrigida compatível; major/override sem validação não autorizado. Registry indisponível impede selecionar patch sustentado | Usar entradas confiáveis e build isolado sem credenciais de produção reduz exposição; não elimina falha. Correção ou exceção humana formal antes de aceite |
| glob/minimatch e cadeia pacote/sigstore/tuf | Múltiplas instâncias/ranges, metapacotes e compatibilidade pendentes de dados atuais | Revisão dos pais e transitivas; sem forçar topo ou reduzir ferramentas de teste |
| CSS/build | Patch de build/beasties/seletores deve manter CSS crítico/semântica | Regressão de build/bundle/visual funcional quando atualizado; nenhuma mitigação alegada como executada |
| Backend/plugins/JDK/Node | Inventário parcial de build e advisories não consultados | Auditoria atual específica; ausência de achado histórico não autoriza encerramento |

Não houve pedido de exceção baseado em “somente desenvolvimento”, nem aprovação tácita de risco por timeout. Medidas desta seção são propostas de contenção futura, não infraestrutura alterada.

## 14. Resultados dos testes e verificações

| Comando/verificação | Resultado efetivo | Limite |
|---|---|---|
| java/node/npm/Wrapper --version | Versões registradas | Não é teste funcional/suporte atual |
| `./mvnw -o -B -ntp dependency:tree -Dverbose -DoutputFile=target/validation/bloco-04-05a/dependency-tree-before.txt` |0, BUILD SUCCESS,1.862s| Goal de inventário; nenhum teste executado |
| `./mvnw -o -B -ntp dependency:list -DoutputFile=target/validation/bloco-04-05a/dependency-list-before.txt` |0, BUILD SUCCESS,2.117s| Goal de inventário; nenhum teste executado |
| `./mvnw -o -B -ntp help:effective-pom -Doutput=target/validation/bloco-04-05a/effective-pom-before.xml` |1, BUILD FAILURE,0.861s| Plugin3.5.2não disponível offline; POM efetivo não gerado |
| npm audit completo com registry oficial/sem retry |1, ENOTFOUND| Auditoria inválida; não há contagem atual |
| `npm ls --all --json --offline` com logs no destino04.5A |0, problems vazio| Instalação existente, sem npm ci ou verificação externa de tarballs |
| `node --check scripts/dependency-evidence.mjs` |0| Sintaxe apenas |
| Probe NodeVM em memória do coletor com subprocesso/FS controlados |4 cenários aprovados| Teste isolado do coletor; sem rede, instalação ou escrita real dos mocks; não é auditoria atual |
| `git diff --check` |Sem erro nas alterações| Formatação/diff, não regressão funcional |

Os quatro probes conferiram: exit 1 com advisory e runtime exit 0 é consulta válida; falha de registry interrompe antes da segunda consulta/comparação; JSON inválido não vira zero; timeout sem status não aprova auditoria. Usaram JSONs históricos como fixtures, explicitamente simulados. Não se somam a 437/534/971 nem à homologação real.

O primeiro probe falhou por stub de readFileSync que admitia apenas o JSON histórico e não o arquivo corrente virtual. O stub foi corrigido para ler também o arquivo produzido na memória do próprio teste; nenhuma regra de produção/expectativa funcional foi relaxada. A rodada final passou4/4 com exit0. Essa falha de teste auxiliar não foi apresentada como resultado aprovado da auditoria.

Gates **não executados**: backend clean verify/ITs/Flyway/Hibernate/segurança/JSON/monetário/transacional; frontend npm ci/typecheck/lint/unitários/build/budgets/Playwright controlados/integração real. Sem mudança de código/dependência backend, os gates de implementação backend não foram repetidos desnecessariamente; caso haja atualização na retomada, serão obrigatórios. A mudança de tooling frontend não está declarada plenamente homologada; os gates solicitados para o conteúdo final permanecem pendentes.

## 15. Comparação dos contratos e migrations

| Artefato | Hash inicial e final preservado |
|---|---|
| target/openapi.json existente | `012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0` |
| src/main/resources/db/migration/V1__modelo_fisico_inicial.sql | `0af1f2866d45130accc467c90ebf6602c1a758f6bf4ccec0ca9d6692726d4a2d` |
| pom.xml | `699857e2bf405b8048cd06aab56b6203a1b517a1faac08789d95be1e27c2fc96` |
| mvnw | `cae96cef89ebea3531221f4ae17c23cf8edf67d00eae8306d4186ae1bbed4d02` |
| .mvn/wrapper/maven-wrapper.properties | `bb0b8f16b2661c3676ed5a6a15f5b11d864460c4e77cfb50c583f54708f944e7` |

Nenhum controller/DTO/configuração de aplicação foi editado. OpenAPI existente foi comparado por hash, **não regenerado**. Nenhuma migration nova, Flyway executado ou validação física realizada. Preservação estática não substitui gates futuros se a stack mudar.

## 16. Impactos no bundle e build

Sem mudança de dependências, src, angular.json ou budgets. Não foi feito build novo nem medição do bundle.489,22 kB / 122,20 kB estimados e dashboard 178,55 kB são métricas históricas03.06B, não resultado atual.

Budgets mantidos: inicialwarning500kB/error1MB; estilos de componente4kB/8kB. O coletor não é importado pelo frontend de produção. Seu impacto verificado é na coleta de evidências, sem alteração de features/identidade esmeralda/Angular standalone/strict/Tailwind/Material.

Build Maven de aplicação não foi executado. As mensagens BUILD SUCCESS dos goals de inventário não homologam build limpo ou testes. Scripts nativos/pós-instalação não rodaram; npm ci será necessário após alterações futuras, sem usar credenciais ou dados reais.

## 17. Arquivos criados e modificados

Rastreados modificados backend: `README.md`, `IMPLEMENTATION_REPORT.md`. Novo: `RELATORIO_FASE_04_BLOCO_05A.md`.

Rastreados modificados frontend: `README.md`, `IMPLEMENTATION_REPORT.md`, `scripts/dependency-evidence.mjs`. Nenhum arquivo rastreado removido. Os relatórios históricos, inclusive00, permanecem intactos.

Evidências novas ignoradas pelo Git, preservadas localmente:

- Backend `target/validation/bloco-04-05a/`: baseline.json, dependency-tree-before.txt, dependency-list-before.txt, inventory-before.json e conferência de encerramento. O POM efetivo pedido não foi produzido.
- Frontend `artifacts/bloco-04-05a/`: JSON/stdout/stderr/metadata da tentativa audit, log npm, npm-ls-before.json/stderr, inventory-before.json, baseline.json e conferência de encerramento. Não são evidências de uma atualização aplicada.

Nenhum artefato anterior foi sobrescrito pelo coletor; ele não foi executado contra a rede após ser alterado. Nenhum screenshot, trace/HAR, container, banco ou arquivo de configuração local foi criado/modificado. Nenhum conteúdo de .env real foi lido. Não houve acesso a outro projeto, infraestrutura da empresa/clientes ou credencial real.

## 18. Riscos residuais

1. Sem auditoria atual, não há base para afirmar versão segura ou selecionar menor patch compatível. Um pacote sem alteração pode ganhar novo advisory.
2. tar alto histórico continua sem resolução/exceção. Dependência de desenvolvimento pode afetar build/artefato; exposição não foi descartada.
3. POM efetivo e dependências de plugins/processor incompletos; JDK/Node/npm e binários nativos sem revisão atual de suporte/patch.
4. Coletor aprovado apenas por sintaxe/probes; comportamento com registry real e gates completos pendentes.
5. npm run verify e demais runners ainda apontam a diretórios03.06B; adaptar antes da execução futura para preservar evidências.
6. Nenhum gate funcional foi reconfirmado; contagens históricas não constituem aceite deste bloco.
7. Manifestos de evidências ficam em diretórios ignorados. Preservá-los na retomada; não limpar target/artifacts indiscriminadamente nem sobrescrever o prefixo04.5A existente.

## 19. Decisões que exigem aprovação humana

A autorização existente já cobre patches/minors compatíveis justificados e consultas públicas necessárias. **Não é necessário pedir novamente autorização para essa mesma categoria de trabalho.** O impedimento aqui é técnico, de conectividade do ambiente; eventual ajuste dessas restrições cabe ao responsável e não foi tentado.

Exigem decisão específica se surgirem na retomada: mudança major/linha/Java principal, atualização que demande schema, ausência de correção compatível e exceção formal de risco alto/crítico. Não há candidato de major selecionado nem justificativa para pedir aprovação abstrata agora. Nenhuma exceção foi concedida neste checkpoint.

Commit/push/deploy/branch/tag não foram autorizados para o agente. A revisão do checkpoint não deve ser confundida com aprovação para disponibilização ou para implementar as outras pendências.

## 20. Estado final dos repositórios

Branches, HEADs e tags permanecem os da seção 2. Status final efetivamente conferido no encerramento:

Backend:

```text
 M IMPLEMENTATION_REPORT.md
 M README.md
?? RELATORIO_FASE_04_BLOCO_05A.md
```

Frontend:

```text
 M IMPLEMENTATION_REPORT.md
 M README.md
 M scripts/dependency-evidence.mjs
```

Os arquivos de evidências novos estão ignorados pelos .gitignores existentes e por isso não aparecem nesse status. Nada foi staged. Manifests/lock/Wrapper/migrations e todos os fontes/testes/configurações da aplicação foram preservados. A conferência final compara os manifestos da seção 2 e os 682 arquivos de evidências anteriores frontend. Os resultados de verificação constam em `closure.json` de cada diretório novo.

## 21. Parecer de homologação

**NÃO HOMOLOGADO. Bloco05A interrompido em checkpoint por bloqueio de rede.** O inventário offline e o preparo do coletor são revisáveis; o objetivo de auditar vulnerabilidades atuais e aplicar correções compatíveis não foi concluído.

Não há números atuais antes/depois nem versão efetivamente atualizada a apresentar. Não foram corrigidas vulnerabilidades nesta tentativa. O risco alto histórico não foi resolvido ou formalmente excepcionado. Não se recomenda aprovar integralmente o bloco, avançar para04.1A ou liberar comercialização a partir deste checkpoint.

## 22. Próximo bloco recomendado e retomada

O próximo trabalho é **retomar este mesmo Bloco05A**, sem começar04.1A:

1. Confirmar HEAD/status/diff deste checkpoint e preservar evidências anteriores; não descartar as mudanças documentais/coletor.
2. Com conectividade normal autorizada disponível, executar o coletor em nova pasta audit-<UTC> e obter auditorias completa/runtime válidas. Não interpretar a tentativa falha npm-audit-before como baseline de vulnerabilidades.
3. Completar inventário efetivo de build/plugins e auditoria backend em fontes atuais; consultar suporte/matrizes e registrar CVE/advisory, severidade, caminho, escopo e aplicabilidade.
4. Selecionar menor grupo corretivo compatível; se major/schema forem necessários, parar essa mudança e submeter a decisão concreta. Não usar force/overrides/downgrade automáticos.
5. Antes de gates, adaptar destinos dos runners; aplicar alterações incrementais, verificar diffs e homologar conteúdo final. Backend: clean verify e PostgreSQL descartável se alterado. Frontend: npmci,strict/lint/unit/build,budgets,controlados e **auth/commercial/stock/sales/financial/dashboard reais**, sem omitir dashboard.
6. Repetir auditorias pertinentes depois das correções, comparar inventários/contratos/migrations e atualizar este relatório sem apagar o histórico do checkpoint. Só concluir com gates aprovados e sem alto/crítico aplicável não resolvido ou sem exceção formal.

Execução encerrada após registrar o bloqueio e o estado recuperável. Sem commit,push,deploy,novasbranches/tags ou implementação de outro bloco. Análise/aprovação e futuros commit/push ficam com o responsável pelo projeto.

### 22.1. Retomada — 14/12/2026, 19:41:42 UTC

O responsável informou testes externos ao sandbox bem-sucedidos de DNS, HTTP no
registry npm e Maven Central, além de npm ping. Conforme solicitado, a primeira
ação desta retomada foi uma sonda dentro do ambiente efetivo de execução, antes
de auditar, baixar ou alterar dependências.

Resultado real da sonda Python, usando o resolvedor normal do ambiente:

```text
Instante: 2026-12-14T19:41:42.274076+00:00
Operação: socket.getaddrinfo('registry.npmjs.org', 443, type=socket.SOCK_STREAM)
DNS: ERROR
Tipo: gaierror
Código: -2
Erro: [Errno -2] Name or service not known
```

A captura Python encerrou com código 0 porque imprimiu o resultado da sonda;
**a conectividade falhou**. Não foi possível identificar a causa específica
apenas com esse erro. A configuração de rede anunciada para a sessão não foi
alterada ou inspecionada para contornar a restrição.

Seguindo a instrução de interromper se a conectividade continuasse indisponível,
a sonda parou no primeiro erro de DNS. Não foram executados HTTP, teste de Maven
Central ou npm ping nesta retomada. Não houve consulta alternativa por navegador,
mudança de DNS/proxy, elevação, nova auditoria ou tentativa de download.

Branches e HEADs foram reconferidos: backend master/8f983ab e frontend
master/6c1f79f. O status de ambos corresponde ao checkpoint da seção 20; todas
as alterações preexistentes foram preservadas. Inventários e gates não foram
repetidos. As únicas escritas desta retomada acrescentam este registro ao
relatório e uma nota ao IMPLEMENTATION_REPORT.md backend. Nenhuma escrita
adicional no frontend ou nas evidências anteriores.

**Parecer mantido: bloqueado, não homologado.** Auditorias externas, correções
compatíveis e gates aplicáveis continuam pendentes. Nenhuma versão alterada;
sem commit, push, deploy ou início do Bloco 04.1A. Execução novamente encerrada.


### 22.2. Retomada com evidências fornecidas pelo responsável — 14/12/2026

#### 22.2.1. Escopo, procedência e validação

A estratégia autorizada mudou: consultas externas serão executadas manualmente
pelo responsável no terminal normal. O agente não fez nova tentativa de DNS,
HTTP, npm, Maven remoto ou navegação. Esta retomada limita-se a leitura/análise,
preparo de consultas e documentação, sem alterar manifests, dependências,
código da aplicação ou testes funcionais.

Foram validados JSON/schema/contagens das duas auditorias, os caminhos afetados
contra o lockfile e o XML/identidade do POM efetivo. O responsável informou
registry oficial npm e BUILD SUCCESS com Help 3.5.2. O agente valida os arquivos
recebidos; não atribui a si a execução externa nem inventa logs de comandos que
não recebeu. A data/hora exata de execução não consta nos próprios JSONs.

| Evidência recebida | SHA-256 |
|---|---|
| Frontend artifacts/bloco-04-05a/manual/npm-audit.json | `d9c68978a65d79cacfa4b51666eda737276c2c75af48550452eb73535968cb6e` |
| Frontend artifacts/bloco-04-05a/manual/npm-audit-runtime.json | `9a88f3bb20bd24a2227674a298b9ca35a8c77ed6e178ed39831c3acda814dfdd` |
| Backend target/validation/bloco-04-05a/manual/effective-pom.xml | `9813c3ac5ac80017fb959585102d7d4c58c54c011743d53b1a3a51dde00d89e8` |

Auditoria completa: 0 críticos, 1 alto, 17 moderados, 0 baixos, 18 registros de
pacotes. Runtime: zero registros. Todos os caminhos apontados no audit existem
no lock e estão marcados dev. As dependências diretas afetadas são exatamente
**@angular/build, @angular/cli e angular-eslint**; as demais são transitivas
ou metapacotes relacionados. A cadeia de build continua relevante para segurança.

Comparação integral com artifacts/bloco-03-06b/npm-audit.json e o respectivo
runtime: **objetos JSON semanticamente idênticos**, inclusive todos os IDs,
títulos, severidades, faixas, via/effects, nodes, fixAvailable e metadata.
Adicionados: 0; removidos: 0; registros modificados: 0. O resultado não se limita
à igualdade das contagens. Isso não demonstra que a consulta antiga tenha sido
reutilizada: a procedência da reexecução é a informação do responsável, e o
conteúdo retornado coincide.

Os 18 registros agregam **29 advisories distintos**: 21 altos e 8 moderados.
Todos os 21 altos são de tar; esse pacote também tem 1 advisory moderado.
Os outros são css-what (3 moderados), glob (2) e minimatch (2). Os metapacotes
não devem ser contados novamente como novos CVEs.

Comparação e inventário de advisories preservados em
`target/validation/bloco-04-05a/manual/analise-manual-recebida.json`.

#### 22.2.2. Análise detalhada dos advisories atuais

A tabela usa as faixas de cada objeto `via`, não apenas o campo agregado
`range` do pacote. O limite de exclusão indica onde aquela faixa deixa de
se aplicar; **não comprova versão publicada, backport, primeira versão corrigida
ou compatibilidade**. As consultas propostas obterão esses dados do registry
e dos detalhes GHSA/OSV. Não há CVE explicitado nesses objetos npm: os IDs GHSA
são as identificações disponíveis; aliases CVE continuam pendentes.

| Pacote | Advisory | Severidade | Faixa vulnerável informada | Limite fora da faixa |
|---|---|---|---|---|
| css-what | [GHSA-4x64-245j-54h4](https://github.com/advisories/GHSA-4x64-245j-54h4) | moderate | `>=3.0.0 <8.1.0` | `>=8.1.0` |
| css-what | [GHSA-2xp8-p559-r942](https://github.com/advisories/GHSA-2xp8-p559-r942) | moderate | `>=2.0.0 <8.1.0` | `>=8.1.0` |
| css-what | [GHSA-9j36-46c5-8qff](https://github.com/advisories/GHSA-9j36-46c5-8qff) | moderate | `>=3.0.0 <8.1.0` | `>=8.1.0` |
| glob | [GHSA-qxr8-q827-836c](https://github.com/advisories/GHSA-qxr8-q827-836c) | moderate | `>=13.0.5 <=14.0.5` | `>14.0.5` |
| glob | [GHSA-c6wh-w8c3-cv3g](https://github.com/advisories/GHSA-c6wh-w8c3-cv3g) | moderate | `<=14.0.5` | `>14.0.5` |
| minimatch | [GHSA-g3hv-75wg-m249](https://github.com/advisories/GHSA-g3hv-75wg-m249) | moderate | `>=7.0.0 <11.0.1` | `>=11.0.1` |
| minimatch | [GHSA-c859-jr93-m5j4](https://github.com/advisories/GHSA-c859-jr93-m5j4) | moderate | `>=7.4.0 <=11.0.7` | `>11.0.7` |
| tar | [GHSA-25mm-r35j-6hgm](https://github.com/advisories/GHSA-25mm-r35j-6hgm) | high | `>=7.5.22 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-mhqm-9wj8-w7r4](https://github.com/advisories/GHSA-mhqm-9wj8-w7r4) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-jmj2-9c5q-vw73](https://github.com/advisories/GHSA-jmj2-9c5q-vw73) | high | `>=7.5.5 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-hqgx-p3r3-2cfg](https://github.com/advisories/GHSA-hqgx-p3r3-2cfg) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-gvrf-jx37-rjv5](https://github.com/advisories/GHSA-gvrf-jx37-rjv5) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-6wwr-g865-f46r](https://github.com/advisories/GHSA-6wwr-g865-f46r) | high | `>=7.5.22 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-4pf9-5fpx-xmr6](https://github.com/advisories/GHSA-4pf9-5fpx-xmr6) | high | `>=7.5.5 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-3wwj-8j6r-q339](https://github.com/advisories/GHSA-3wwj-8j6r-q339) | high | `>=7.5.5 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-98v3-7xjr-fg83](https://github.com/advisories/GHSA-98v3-7xjr-fg83) | high | `>=7.5.22 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-wpwg-r92p-fjjh](https://github.com/advisories/GHSA-wpwg-r92p-fjjh) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-rgjp-p5j7-w36x](https://github.com/advisories/GHSA-rgjp-p5j7-w36x) | high | `>=7.5.0 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-qv2w-fc3h-pm27](https://github.com/advisories/GHSA-qv2w-fc3h-pm27) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-p96f-8xj2-g85p](https://github.com/advisories/GHSA-p96f-8xj2-g85p) | moderate | `>=7.0.0 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-mpg7-vg3p-wc3m](https://github.com/advisories/GHSA-mpg7-vg3p-wc3m) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-ffhw-4r4q-5cwv](https://github.com/advisories/GHSA-ffhw-4r4q-5cwv) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-7c32-79xj-j3jp](https://github.com/advisories/GHSA-7c32-79xj-j3jp) | high | `<8.0.2` | `>=8.0.2` |
| tar | [GHSA-72fp-85cc-g945](https://github.com/advisories/GHSA-72fp-85cc-g945) | high | `>=7.5.22 <8.0.0` | `>=8.0.0` |
| tar | [GHSA-xm6h-2993-3ch9](https://github.com/advisories/GHSA-xm6h-2993-3ch9) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-9hmx-4f52-v64x](https://github.com/advisories/GHSA-9hmx-4f52-v64x) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-9239-v992-p74f](https://github.com/advisories/GHSA-9239-v992-p74f) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-5qxq-cgm8-6j7r](https://github.com/advisories/GHSA-5qxq-cgm8-6j7r) | high | `<8.0.0` | `>=8.0.0` |
| tar | [GHSA-343g-5v7x-x325](https://github.com/advisories/GHSA-343g-5v7x-x325) | high | `<8.0.0` | `>=8.0.0` |

**tar 7.5.24 — 22 advisories.** Os problemas abrangem fuga de diretório e
contenção de symlinks (GHSA-mhqm/jmj2/hqgx/gvrf/6wwr/4pf9/3wwj), divergências de
nomes/metadados NUL/PAX e enquadramento de arquivos (wpwg/rgjp/qv2w/p96f/ffhw),
exaustão de CPU/memória (7c32/xm6h/9hmx/9239/5qxq/343g), deadlocks na extração
(25mm/98v3), crash associado a zstd (72fp) e injeção em PAX com consequência de
RCE de postinstall descrita para Windows (mpg7). Esses são resumos dos objetos
recebidos, não provas de exploração executadas. A condição Windows de um advisory
não elimina os demais problemas, inclusive os descritos para hosts não Windows.
A disponibilidade de zstd nativo e o alcance de cada função na cadeia de build
não foram experimentalmente verificados.

A faixa mais restritiva para cobrir **todos** os advisories tar fornecidos é
`<8.0.2` (GHSA-7c32-79xj-j3jp). Portanto, apenas chegar a 8.0.0 não resolve todo
o conjunto indicado. **8.0.2 é limite conhecido, ainda sem comprovação nesta
retomada de publicação e compatibilidade.** Pais atuais: pacote 21.5.1 aceita
`tar ^7.4.3`; node-gyp 12.4.0 aceita `^7.5.4`. Um refresh de lock respeitando
esses ranges não incorpora tar 8.x. É necessário verificar releases dos pais e
quem os introduz; não forçar tar por override.

**minimatch — 2 advisories.** GHSA-g3hv trata amplificação de globparts/DoS;
GHSA-c859 trata escape de literal que produz correspondência maior ou menor
que a pretendida. O primeiro exclui >=11.0.1; o segundo continua até 11.0.7.
A instância 11.0.12 do topo já está fora das duas faixas fornecidas. As três
instâncias afetadas são 10.2.6, sob @tufjs/models, glob e ignore-walk, todos com
ranges ^10.x. Dedupe ou atualizar somente minimatch do topo não resolve; requer
pais que admitam a linha corrigida ou um backport comprovado em fonte atual.

**glob 13.0.7 — 2 advisories próprios, mais propagação minimatch.** GHSA-qxr8
aponta ausência do limite de expansão em padrões ignore; GHSA-c6wh aponta bypass
de ignore absoluto quando root/cwd contém chaves. Ambas as faixas terminam em
14.0.5 inclusive; o arquivo não identifica uma versão corretiva publicada.
Pais incluem cacache 20.0.4 e @npmcli/package-json 7.0.5, ambos com glob ^13.
Não inferir que trocar 13.0.7 por outro patch 13.x encerre o risco descrito.

**css-what 7.0.0 — 3 advisories.** GHSA-4x64 aponta delimitadores estruturais
reemitidos e escape de escopo/injeção CSS; GHSA-2xp8 e GHSA-9j36 apontam estouro
de pilha no parser e na serialização de seletores profundamente aninhados.
O limite conjunto informado é 8.1.0. beasties 0.4.1 depende de css-what ^7 e
css-select ^6; css-select 6.0.0 também depende de css-what ^7. O build Angular
21.2.32 fixa beasties em 0.4.1. Logo, atualizar só o lock dentro desses ranges
não satisfaz o limite; investigar primeiro o pai direto @angular/build.

**Propagação da cadeia npm.** CLI 21.2.32 fixa pacote 21.5.1; este depende de
npm-packlist ^10.0.1, sigstore ^4.0.0 e tar ^7.4.3. npm-packlist 10.0.4 depende
de ignore-walk ^8; sigstore 4.1.1 usa @sigstore/tuf ^4.0.2; este usa tuf-js
^4.1.0; tuf-js 4.1.0 fixa @tufjs/models 4.1.0; models usa minimatch ^10.1.1.
As faixas agregadas atuais incluem pacote 17.0.2–21.5.3, npm-packlist
8.0.1–10.0.4, ignore-walk 6.0.2–9.0.0, sigstore 1.6.0–4.1.1,
@sigstore/tuf <=4.0.2, tuf-js 1.1.2–6.0.2 e models 1.0.1–5.0.2.
São metadados de vulnerabilidade transitiva, não oito novos defeitos independentes.

Os registros @angular-eslint/builder/schematics e angular-eslint propagam o CLI,
inclusive por peerDependencies. angular-eslint 21.4.0 exige CLI >=21 <22 e
ESLint ^8.57/^9/^10; não atualizar apenas o CLI para 22 ignorando os peers.
O audit propõe Angular CLI/build 18.2.21 (`isSemVerMajor:true`) e angular-eslint
22.8.0 como algumas soluções. O downgrade Angular 18 está explicitamente vedado;
a troca para major 22 também não está autorizada. `fixAvailable:true` sem número
em tar/glob não especifica patch compatível nem dispensa análise de ranges.

#### 22.2.3. Complemento do inventário pelo POM efetivo

XML válido e correspondente a br.com.bossawebsolutions:bwserp-backend:
0.1.0-SNAPSHOT, parent Boot 4.2.0, java.version e maven.compiler.release 21.
As 14 dependências diretas e seus scopes correspondem ao pom.xml vigente,
resolvendo as propriedades de MapStruct/Springdoc. Não foi necessário repetir
os inventários tree/list já concluídos. A informação de BUILD SUCCESS com
Help 3.5.2 veio do responsável, não de execução Maven pelo agente nesta retomada.

| Plugin em build/plugins | Versão efetiva | Observação |
|---|---|---|
| maven-surefire-plugin | 3.6.1 | Fase test; agente Mockito existente |
| spring-boot-maven-plugin | 4.2.0 | Repackage |
| maven-compiler-plugin | 3.16.0 | Compile/testCompile; parameters=true; MapStruct processor 1.6.3 |
| maven-clean-plugin | 3.5.0 | Default clean |
| maven-resources-plugin | 3.5.0 | Resources/testResources |
| maven-jar-plugin | 3.5.1 | Package |
| maven-install-plugin | 3.2.0 | Declarado no lifecycle; não executado nesta retomada |
| maven-deploy-plugin | 3.2.0 | Declarado no lifecycle; nenhuma autorização ou execução de deploy |
| maven-site-plugin | 3.12.1 | Site/site-deploy declarados; não executados |

Existem 32 plugins em pluginManagement; gerenciado não significa executado.
Dependency 3.11.0 foi usado no inventário anterior; Help 3.5.2 é o gerador manual
informado. O processador MapStruct 1.6.3 aparece em configurações de compiler e
execuções; é a mesma coordenada, contada uma vez. Versões de Framework 7.1.0,
Security 7.2.0, Hibernate 7.4.15.Final, Jackson BOM 3.1.8, Flyway 12.11.0,
PostgreSQL 42.7.14, Tomcat 11.0.27, Logback 1.6.6, Mockito 5.24.0 e
Testcontainers 2.0.5 coincidem com o inventário anterior. Nimbus 10.9.1 continua
confirmado pela árvore; ausência de propriedade com aquele nome não altera isso.

O POM contém junit.version=4.13.2 em gerenciamento, mas a árvore efetiva usa
JUnit Jupiter/Platform 6.1.3. Não tratar uma versão apenas gerenciada como
biblioteca instalada ou achado de runtime. Repositories e pluginRepositories
apontam a Maven Central. A análise estruturada fica em
`target/validation/bloco-04-05a/manual/pom-efetivo-analisado.json`.

O POM efetivo resolve o modelo do projeto, **não a árvore interna de bibliotecas
de cada plugin**. Essa lacuna permanece explícita. Os POMs públicos dos plugins,
processador e pais estão incluídos na coleta seguinte para resolver a análise
sem instalar plugins/JARs. Dependências internas ainda não identificadas poderão
exigir uma coleta adicional dirigida dos seus POMs; não serão marcadas livres
de vulnerabilidade pelo scan das coordenadas principais.

#### 22.2.4. Estratégia mínima proposta, sem alteração nesta etapa

1. Obter metadados de versões estáveis/engines/peers/dependencies dos pais,
   partindo de @angular/cli, @angular/build e angular-eslint na linha 21.
   Não trocar Angular runtime/Material/TypeScript por conveniência de tooling.
2. Verificar se patch ou minor compatível do pai incorpora transitivas fora das
   faixas indicadas, incluindo todas as cópias aninhadas. CLI/build possuem pins
   exatos relevantes; um refresh de lock sozinho não demonstra solução.
3. Se não houver conjunto suportado na linha atual, documentar os impedimentos
   concretos e alternativas. Não executar major, downgrade, override arbitrário
   ou exceção de risco sem aprovação específica. Uma major transitiva via novo
   release do fornecedor também exige verificar o contrato e o escopo autorizado;
   não tratá-la como automaticamente segura só por vir de patch do pai.
4. No backend, não atualizar o BOM ou versões avulsas antes dos advisories.
   Correlacionar OSV e outra fonte pública com as versões efetivamente usadas;
   priorizar correção pelo Boot/BOM quando pertinente. Suporte e Springdoc devem
   ser checados na data da decisão. Sem schema ou mudança de Java principal.
5. Após aprovação de um grupo concreto, uma etapa posterior aplicará a menor
   alteração e executará os gates previstos. **Nada foi atualizado agora.**

As mitigadoras de build (entradas confiáveis, isolamento, ausência de credenciais
produtivas) reduzem exposição, mas não resolvem o pacote alto por decreto.
A auditoria runtime zero não certifica segurança do build ou do artefato final.

#### 22.2.5. Informações externas ainda necessárias e coleta consolidada

| Informação pendente | Consulta preparada | Decisão que permitirá |
|---|---|---|
| Versões publicadas e tags dos 31 pacotes selecionados | Registry oficial npm; lista estável completa e metadados das linhas atual/anterior/seguinte e tags | Saber se existe correção no pai compatível; não inventar publicação a partir de limite de range |
| Engines, peers e dependências das versões candidatas | Mesmos documentos npm, incluindo pins/optional/peers | Checar Node 22.13.1/npm 10.9.2/TS 5.9.3/Angular 21 e impedir conflitos transitivos |
| Primeiro patch, CVE aliases, withdrawn/updated e alcance dos 29 advisories | GitHub Advisory API, sem token | Correlacionar os limites npm aos releases indicados na fonte |
| Advisories das bibliotecas backend, plugins e processor identificados | OSV querybatch para 177 coordenadas públicas, seguido do detalhe dos IDs encontrados | Separar runtime/test/build, fixed ranges e aplicabilidade real |
| Verificação complementar dos componentes backend principais | GitHub Advisory API por pacote+versão e advisories oficiais Spring | Confrontar outra consulta; OSV/GitHub podem compartilhar a mesma origem GHSA, não são garantia de independência absoluta |
| Versões Maven corretivas | maven-metadata.xml de Boot parent/BOM, Springdoc e componentes afetados encontrados pelo OSV | Selecionar candidatos a partir de evidência; nenhum download de JAR |
| Bibliotecas internas dos plugins e processador | POMs dos plugins/processor e pais no Maven Central | Complementar resolução de propriedades/gerenciamento; árvore transitiva completa ainda pode exigir POMs adicionais |
| Suporte/matrizes e advisories do ambiente | Angular versions/releases, Boot 4.2 requirements/generations, Springdoc, Node releases, Ubuntu OpenJDK notices e Maven security | Verificar suporte e riscos de JDK/Node/Maven além de simples scan de coordenadas |

O roteiro local revisável é `CONSULTAS_EXTERNAS_FASE_04_BLOCO_05A.py`, na raiz do
backend. Usa somente Python 3.9+ e biblioteca padrão. Executa consultas HTTPS a
serviços públicos; não executa npm/Maven, não baixa JAR/tarball, não instala
pacotes e não executa scripts obtidos pela rede. As consultas npm de versões,
engines, peers e dependências usam diretamente a API do registry oficial,
equivalente aos metadados consultados por npm view, sem ler .npmrc.

Não lê .env, código da aplicação ou dados comerciais; ao OSV transmite somente
nomes/versões de dependências públicas. A coordenada do produto é rejeitada e
não enviada. Não envia Authorization, cookies ou credenciais de proxy; HTTPS
é direto, sem alterar configurações locais. Os scripts presentes nos metadados
npm são apenas texto salvo para análise de instalação, nunca executados.

**Executar uma única vez no terminal normal do responsável, fora do sandbox:**

```sh
cd '/home/gvfbossa/Bossa Web Solutions/workspace/backend/bws-erp'
python3 -B CONSULTAS_EXTERNAS_FASE_04_BLOCO_05A.py --executar
```

Saídas unificadas em:
`target/validation/bloco-04-05a/manual/consultas-<instante-UTC>/`.
Cada execução cria pasta nova, arquivos em modo exclusivo e hashes dos inputs.
A consulta não sobrescreve os JSONs recebidos, o POM efetivo, o inventário anterior
ou as evidências 03.06B. Não é necessário repetir npm audit agora.

O roteiro salva metadados npm, OSV com relação ordenada das coordenadas, detalhes
GHSA, POMs/XMLs e páginas oficiais, além de request-summary.json e summary.json.
Há limites por resposta/chamada e nenhuma repetição automática. Erros 403/429
interrompem novas chamadas ao host limitado; falhas de conectividade também
impedem insistência automática nesse host. Outros hosts públicos independentes
podem completar. Paginação pendente ou scan incompleto são registrados, nunca
convertidos em zero vulnerabilidades. Páginas oficiais podem mudar de endereço;
HTTP 404/inacessibilidade serão evidências de coleta parcial, não suporte aprovado.
Uma falha não pede instalar ferramenta ou contornar restrições.

Quando terminar, disponibilizar a pasta que o comando imprimir. Em caso de saída1,
fornecer também os arquivos de erro/request-summary em vez de repetir o lote
inteiro. O agente analisará os resultados e indicará consultas residuais dirigidas,
se necessárias. Releases/changelogs específicos de candidatos ainda não escolhidos
podem exigir consulta posterior a partir do repository oficial informado pelo
registry; não é apropriado aprovar compatibilidade apenas pelos ranges de peers.

#### 22.2.6. Verificações locais, preservação e encerramento

Executados nesta retomada: validação dos três arquivos recebidos, confronto
semântico completo de audit e runtime, verificação de nodes/scopes contra o lock,
validação do modelo POM e sintaxe/execução **somente do modo de planejamento** do
roteiro. O plano informou 31 metadados npm, 177 coordenadas OSV e 29 advisories
npm; não realizou chamadas HTTP nem escreveu saídas de coleta externa.
Não são testes funcionais ou resultados de auditoria remota do agente.

Nenhum pom.xml, package.json, package-lock.json, migration, código-fonte da
aplicação ou teste funcional foi alterado; sem instalações, containers, suítes,
screenshots, commit, push ou deploy. Os checkpoints anteriores e evidências
manuais recebidas foram preservados. Nesta retomada foram criados o roteiro e
as duas análises estruturadas, e atualizados este relatório e as notas documentais.
A alteração de tooling do coletor feita no checkpoint anterior permanece sem
nova edição nesta retomada.

**Parecer vigente: análise preliminar concluída; aguardando metadados externos;
Bloco 05A não homologado.** O alto de tar está agora confirmado na auditoria
manual fornecida, ainda sem correção ou exceção formal. Não iniciar 04.1A.
Execução encerrada para aguardar os resultados do comando manual acima.


### 22.3. Análise da coleta externa e proposta concreta — 14/12/2026

#### 22.3.1. Resultado executivo e decisão recomendada

A coleta externa foi analisada integralmente, sem acesso de rede do agente.
**Nenhuma atualização corretiva compatível com Angular 21 foi identificada no
conjunto recebido. O menor lote de atualizações justificadas e instaláveis no
escopo autorizado é vazio.** Recomenda-se manter as versões atuais enquanto o
responsável decide entre obter correção upstream da linha 21, autorizar estudo
específico de migração major ou avaliar formalmente um risco residual concreto.
Manter o baseline não resolve o alto; não é aprovação comercial nem exceção tácita.

CLI e build **21.2.33 estão publicados e são compatíveis com a matriz atual**,
mas preservam exatamente os pins `pacote 21.5.1` e `beasties 0.4.1` causadores
das cadeias identificadas. Instalar esses patches apenas para obter um diff não
é uma correção de segurança fundamentada. Nenhuma contagem posterior foi prevista
como se um novo grafo tivesse sido instalado e auditado.

Backend: zero correspondências nos scans efetivamente recebidos, sem fundamento
para atualizar Boot/BOM ou Springdoc preventivamente. A revisão dos plugins
identificou cobertura adicional ainda necessária. **Não há vulnerabilidade
backend confirmada por essa lacuna; também não há certificação de toda a cadeia.**
A falha 406 não bloqueou a análise ou a seleção; os impedimentos abaixo são
independentes dela.

#### 22.3.2. Integridade e cobertura da coleta

Diretório de origem preservado:
`target/validation/bloco-04-05a/manual/consultas-20261214T200609.363777Z/`.

- 116 requisições registradas: 115 HTTP 200/validPayload=true e um HTTP 406.
- Cinco hashes de inputs correspondem aos arquivos atuais: POM efetivo,
  inventário backend, audit completo/runtime e lockfile frontend.
- Todos os destinos de sucesso existem e JSON/XML/POMs foram parseados. A falha
  possui arquivo de erro. Nenhuma paginação por Link foi registrada nas APIs.
- 31 documentos npm, um batch OSV, 29 detalhes GHSA npm, 12 consultas GHSA Maven,
  três metadados Maven, 31 POMs de plugins/pais e nove consultas de compatibilidade.
- 177 coordenadas públicas únicas correspondem a 177 resultados OSV em ordem.
  Todas as 163 dependências do inventário do projeto estão representadas; as
  14 adicionais são plugins/processador/ferramentas e parent/BOM.
- Os 29 IDs GHSA npm coincidem com os IDs do audit. Todos possuem CVE no detalhe
  recebido e nenhum está withdrawn. GitHub usa medium e npm moderate para os
  mesmos oito advisories; os 21 altos permanecem altos.

Foi gerado um manifesto dos 121 arquivos regulares da coleta em
`target/validation/bloco-04-05a/manual/analise-cobertura-20261214T200609.363777Z.json`.
Os hashes comprovam preservação local e correspondência dos inputs; não são
assinatura de autenticidade do serviço remoto ou verificação independente de TLS.
A procedência das consultas continua sendo a execução manual informada pelo
responsável. O agente não repetiu qualquer consulta externa.

HTTP 200 e JSON parseável não equivalem a cobertura ilimitada. A página Spring
é um índice com Load more e não contém as faixas individuais de todos os CVEs.
A página Ubuntu recebida contém avisos de vários pacotes e paginação HTML; não
foi demonstrado que o parâmetro package filtrou exclusivamente OpenJDK 21.
Ausência de Link na resposta não elimina paginação no HTML. Esses documentos
não certificam JDK 21.0.7 nem toda vulnerabilidade Spring.

#### 22.3.3. Backend: runtime, testes e build

| Escopo efetivamente consultado | Resultado | Conclusão permitida |
|---|---|---|
| 106 compile + 11 runtime do projeto | Resultados OSV vazios | Nenhuma correspondência encontrada para essas coordenadas; não prova ausência universal |
| 46 dependências test | Resultados OSV vazios | Nenhum achado retornado, sem dispensar segurança das ferramentas |
| 14 coordenadas adicionais de modelo/build | Resultados OSV vazios | Scan das coordenadas centrais, não de todas as bibliotecas internas |
| 12 consultas GitHub por pacote Maven e versão | Todas retornam [] | Evidência complementar nos componentes selecionados; bases podem compartilhar GHSA |
| POMs/descritivos de plugins | Análise estática complementar abaixo | Bibliotecas adicionais precisam de triagem; não são automaticamente cobertas pelo resultado177 |
| JDK/Node/distribuição e binários nativos | Páginas gerais e inventários | Sem comprovação de patch de segurança específico para cada binário instalado |

Foram conferidas as consultas de Framework, Security core, Hibernate, Jackson 3,
Flyway, PostgreSQL JDBC, Tomcat, Nimbus, Logback, Springdoc, MapStruct processor e
Testcontainers. Nenhum advisory aplicável foi retornado nessas consultas.
Os resultados do OSV não continham IDs; portanto a ausência de diretório
osv-details é esperada, não falha de download.

O índice oficial Spring lista CVE-2026-59273, CVE-2026-59329, CVE-2026-59330,
CVE-2026-59331 e CVE-2026-59333 para Spring Security, mas apenas conta versões
corretivas, sem suas faixas individuais no HTML recebido. Não classificá-los
como aplicáveis a 7.2.0 só pelo nome do projeto, nem como resolvidos só porque
core retornou vazio no GitHub. Os detalhes dessas cinco páginas ainda precisam
ser confrontados com módulos/configuração quando a auditoria final for fechada.
Isso é triagem residual específica; não há justificativa para trocar o BOM agora.

Maven Central apresenta Boot parent e BOM4.2.0 como latest/release na coleta.
Springdoc 3.3.0 está publicado, mas3.2.1 não teve advisory retornado e consta na
matriz de compatibilidade de Boot 4.2. Não foi selecionada atualização de Springdoc.
Framework 7.1.0, Security 7.2.0, Hibernate 7.4.15.Final, Jackson 3.1.8,
Flyway 12.11.0, JDBC 42.7.14, Tomcat 11.0.27, Nimbus 10.9.1, Logback 1.6.6,
MapStruct 1.6.3, Testcontainers 2.0.5, JUnit 6.1.3 e Mockito 5.24.0 permanecem
sem alteração justificada pelos achados disponíveis.

#### 22.3.4. Plugins/processadores: complemento e limite real

Foram analisados os31 POMs fornecidos com herança, propriedades e
versionamento gerenciado. A expansão estática encontrou220 declarações de
bibliotecas em contextos dos plugins/processador:76 compile,13 runtime,
70 provided e61 test. São declarações por contexto, não 220 bibliotecas únicas
instaladas na aplicação.

É importante separar test do próprio plugin de testes do ERP: harnesses
alpha, Mockito 4.11 ou JUnit antigo nos POMs dos fornecedores não se tornam
runtime do projeto por essa leitura. APIs Maven provided também não significam
que o runtime Maven 3.9.11 foi substituído pela versão mínima usada para compilar
um plugin. MapStruct processor 1.6.3 declara MapStruct/JAXB como provided,
com JAXB opcional; isso não autoriza incluir JAXB ou outro mapper na aplicação.

Além dos POMs, foram lidos somente os descritores META-INF/maven/plugin.xml dos
11 JARs de plugins pertinentes já no cache local, sem carregar classes, executar
Maven ou baixar artefatos. Essa evidência complementa dependências internas,
como surefire-api/booter/common, compiladores Plexus/ASM, jsoup/XStream no Help
e bibliotecas do Dependency Plugin. O descritor Boot 4.2.0 não enumera dependências;
a lista vazia não foi tratada como ausência de bibliotecas: seus POMs continuam
necessários.

Para clean verify e as ferramentas de inventário já utilizadas, a união
conservadora das declarações e descritores identifica **86 coordenadas adicionais
conhecidas ainda não presentes no scan177**. A lista está em
`analise-plugins-declarados-20261214T200609.363777Z.json`, campo
`knownUnscannedBuildForVerifyAndInventory`, ao lado da pasta da coleta.
Não é uma nova resolução/medição de realm Maven: pode haver versões declaradas
alternativas, mediação e dependências transitivas adicionais.

Site/install/deploy aparecem no lifecycle do modelo, mas não foram executados
nem fazem parte dos gates clean verify. O Site Plugin tem inclusive uma cadeia
Jetty própria; ela não foi confundida com o Tomcat da API. Uma futura autorização
para esses goals exigiria sua própria avaliação. Para este bloco, falta concluir
a triagem da cadeia realmente usada no build e inventário antes de declarar
homologação integral. Não há versão corretiva de plugin selecionada sem advisory.

#### 22.3.5. Frontend: versões corretivas publicadas e obstáculos

Os detalhes GitHub confirmam:

| Raiz dos advisories | Primeira versão corretiva publicada para o conjunto conhecido | Observação |
|---|---|---|
| tar, 22 advisories |8.0.2|21 são excluídos a partir de8.0.0; GHSA-7c32/CVE-2026-140240 exige8.0.2; o conjunto completo precisa desse limite |
| minimatch, 2 advisories |11.0.8|11.0.1 não basta para GHSA-c859/CVE-2026-140006;11.0.12 do topo já está fora das duas faixas |
| glob, 2 advisories próprios |14.0.6|Seu range minimatch^11.0.5 ainda admite versões vulneráveis;14.0.9 publicado eleva mínimo para^11.0.8 |
| css-what, 3 advisories |8.1.0|Corrige as três faixas; os pais atuais aceitam apenas^7 |

A publicação foi confirmada pela presença dessas versões em
availableStableVersions e seus metadados; não foi inferida de um número de
versão posterior. Todos os 29 detalhes e CVEs continuam preservados, vinculados
à tabela da seção 22.2.2. Não se afirma que esses candidatos estejam livres de
outros advisories fora desse conjunto, pois não houve instalação/audit posterior.

Obstáculos diretos, confirmados nos metadados de21.2.32 e21.2.33:

- CLI fixa pacote 21.5.1; o patch 21.2.33 mantém esse pin. Até pacote 21.5.3 a
  cadeia permanece tar^7.4.3, npm-packlist^10, sigstore^4 e cacache^20.
- Mesmo pacote 22.0.2, major disponível, ainda declara tar^7.4.3. Logo,
  trocar apenas pacote para latest não corrige automaticamente tar.
- node-gyp 12.4.0 e13.0.0 usam tar^7; node-gyp 13.2.0 publicado usa^8.0.2,
  mas exige Node^22.22.2/^24.15/>=26 e é major do pai. Node 22.13.1 não satisfaz.
- build 21.2.33 mantém beasties 0.4.1 e Rolldown 1.0.0-rc.4. beasties 0.4.3
  ainda exige css-what^7/css-select^6; não existe0.4.4 nos metadados coletados.
- beasties 0.5.0 está publicado e admite css-what^8/css-select^7, compatível
  com Node 22.13.1 pelos engines. Porém o pin do build 21 impede sua adoção por
  atualização normal do lock. Compatibilidade de engines não prova compatibilidade
  da API beasties com aquele build, e versão0.x minor pode ser mudança incompatível.
- angular-eslint21 termina em21.4.0 na evidência.21.4.1/21.5.0 não estão
  publicados nessa lista. A linha21 mantém peer CLI>=21<22. A versão22.8.0
  usa Devkit 22; não foi comprovado suporte desse conjunto ao frontend Angular 21.
- As cadeias npm-packlist11, ignore-walk9.0.1, sigstore 5, @sigstore/tuf5,
  tuf-js 6.0.3 e models 5.0.3 existem publicamente, mas são mudanças major dos
  pais e exigem Node mais novo. Não se encaixam nos ranges dos pais atuais.

Portanto, não foi identificada correção completa por patches/minors compatíveis
dos pais diretos Angular 21, refresh de lock ou dedupe. Não remover ferramentas,
fixar tar como dependência direta artificial ou forçar major transitiva para
produzir audit verde. Overrides não foram selecionados; não existe prova de
compatibilidade de APIs que justificasse tratá-los como solução pronta.

#### 22.3.6. Compatibilidade confirmada e HTTP406

- Angular 21: matriz oficial permite Node^20.19/^22.12/^24, TS>=5.9<6 e
  RxJS^6.5.3/^7.4. A combinação Node 22.13.1/npm10.9.2/TS5.9.3/RxJS7.8.2
  atende os limites registrados dos CLI/build21.2.33 e dos peers já usados.
- Material/CDK 21.2.14 e core/compiler 21.2.27 continuam nas tags v21-lts.
  Não precisam acompanhar o número de patch21.2.33 das ferramentas CLI/build.
- CLI/build22.3.1 publicados exigem Node^22.22.3/^24.15/>=26. build 22 exige
  Angular^22 e TS>=6<6.1. O Node 22.13.1 e o TypeScript 5.9.3 atuais não atendem.
  TS 6.0.3 está publicado, mas é major; não é um patch de tooling isolado.
- npm 10.9.2 satisfaz o engine npm>=8 das versões de CLI/build examinadas.
  Isso não certifica o próprio npm contra vulnerabilidades e não resolve Node/TS.
- Boot 4.2: a página oficial recebida exige Java>=17, aceita até27 e Maven>=3.6.3;
  Java 21/Maven3.9.11 atendem. A matriz Springdoc recebida associa Boot 4.2.x a
  Springdoc 3.2.1–3.3.x; a versão atual está contemplada.
- A página Angular releases marca21como LTS e término2027-06. Não foi inventado
  dia específico. A página Node indica linha22LTS; não certifica o patch22.13.1.

HTTP406 de boot-generations é falha pontual de negociação/consulta. O arquivo de
erro foi preservado. As páginas oficiais de requisitos Boot e matriz Springdoc
são suficientes para a compatibilidade do baseline, por isso não se bloqueou
esta análise nem se solicitou repetir aquela chamada. **Nenhuma data de término
de suporte OSS Boot foi confirmada por essa API**; esse ponto fica isolado e
precisará de fonte válida se uma decisão futura depender do prazo. Não é a causa
da ausência de uma correção Angular 21 nem motivo isolado para reprovar o build.

#### 22.3.7. Tabela da proposta e necessidade de aprovação

As linhas abaixo distinguem candidatos publicados de um lote aprovado para
instalação. A coluna corretiva não é autorização de execução. Corrigir os
advisories conhecidos não equivale a homologar o grafo novo.

| Dependência | Atual | Versão corretiva/candidato proposto | Vulnerabilidades corrigidas | Compatibilidade | Impacto esperado | Aprovação humana |
|---|---|---|---|---|---|---|
| @angular/cli |21.2.32|Manter;21.2.33 analisado e descartado como correção|Nenhuma correção demonstrada pelo patch; pacote 21.5.1 permanece|Patch compatível com Node/npm atuais|Troca de Devkit sem eliminar o alto; evitada|Revisar a decisão de manter; não é exceção de risco |
| @angular/build |21.2.32|Manter;21.2.33 analisado e descartado como correção|beasties 0.4.1/CSS vulnerável permanece|Patch compatível com Angular 21/TS5.9|Sem ganho de segurança demonstrado; evitado|Mesma condição |
| angular-eslint/builder/schematics |21.4.0|Manter; não há patch21 mais novo publicado na evidência|Metavulnerabilidades CLI não resolvidas|Peering atual CLI>=21<22|Evita mistura de Devkits sem suporte demonstrado|Major22 precisa autorização própria |
| tar |7.5.24|8.0.2 é primeiro corretivo conhecido; não instalável nos pais atuais|22GHSA/21altos+1moderado|Engine>=22 atende Node atual; ranges/API dos pais7não atendem|Mudança major transitiva; não adicionar ao topo ou forçar|Necessária para qualquer estratégia incompatível/major; não proposta como override |
| minimatch aninhado |10.2.6em três locais|11.0.8mínimo;11.0.12já usado no topo pode ser reaproveitado por pais compatíveis|2GHSA|Node atual atende; pais^10rejeitam11|Major das cópias afetadas; exige novos pais|Não autorizado forçar |
| glob |13.0.7|14.0.9candidato publicado preferível ao piso14.0.6por exigir minimatch>=11.0.8|2GHSA próprios e evita piso conhecido vulnerável de minimatch|Node atual atende; pais atuais^13não atendem|Major transitiva/path-scurry novo|Não autorizado forçar |
| css-what |7.0.0|8.1.0publicado|3GHSA|Node>=20.19 atende; beasties/css-select atuais^7não atendem|Major do parser|Exige cadeia oficialmente compatível, não override |
| css-select / beasties |6.0.0 /0.4.1|7.0.0 /0.5.0 ou posterior publicado como cadeia de estudo|Propagação CSS, com css-what 8.1.0resolvido no lock|Engines atuais atendem; build 21fixa beasties 0.4.1|Mudanças de API/0.x; compatibilidade com build 21não demonstrada|Necessária para desvio; sem lote autorizado |
| node-gyp |12.4.0|13.2.0publicado aceita tar^8.0.2|Cadeia tar se resolvida fora das faixas|Node atual não atende engine>=22.22.2na linha22|Major e atualização de toolchain|Específica; não selecionado |
| pacote |21.5.1|22.0.2não resolve tar: ainda^7.4.3|Pode mudar parte da cadeia, não demonstra correção do alto|Node atual não atende; CLI 21fixa21.5.1|Major sem solução completa|Não recomendar instalar |
| npm-packlist / ignore-walk |10.0.4 /8.0.0|11.3.2 /9.0.1publicados, apenas candidatos de cadeia|Parte de glob/minimatch, conforme resolução final|Node>=22.22.2na linha22; ranges atuais incompatíveis|Majors transitivas|Aprovação específica, não lote atual |
| sigstore / @sigstore/tuf / tuf-js / models |4.1.1 /4.0.2 /4.1.0 /4.1.0|5.0.2 /5.0.2 /6.0.3 /5.0.3publicados, candidatos|Propagação minimatch conforme resolução final|Node atual não atende; pais atuais incompatíveis|Várias majors|Não selecionados no escopo atual |
| AngularCLI/build e Devkit 22 |21.x|22.3.1é candidato para estudo de migração, não implementação|CLI remove pacote direto; build passa a beasties 0.5.5; grafo inteiro precisa de novo audit|Requer Node>=22.22.3na linha22, Angular 22/TS6no build|Migração de linha, sem garantia prévia de zerar audit|Obrigatória, específica; escopo atual não autoriza |
| angular-eslint22 |21.4.0|22.8.0publicado, candidato de migração|Altera cadeia Devkit e propagação CLI|Devkit 22; suporte à aplicação atual não demonstrado|Major de lint/schematics|Obrigatória; não instalar isoladamente |
| Angular runtime/Material/CDK/TS/RxJS |21.2.27 /21.2.14 /5.9.3 /7.8.2|Manter no escopo atual|Nenhum advisory runtime retornado no audit recebido|Matriz21atendida|Preserva aplicação/identidade/contratos|Major só com nova autorização |
| Boot/BOM e bibliotecas backend consultadas |Baseline da seção3.2|Manter|Nenhum advisory aplicável retornado|Requisitos Java/Maven e baseline coerentes|Evita upgrade sem evidência|Nenhuma alteração proposta |
| Springdoc |3.2.1|Manter;3.3.0publicado não foi selecionado|Nenhum advisory retornado para3.2.1|Ambos contemplados na matriz4.2|Sem motivo corretivo para alterar contrato/OpenAPI|Nenhuma alteração proposta |
| Plugins/processor/Maven/JDK |Baseline identificado|Sem versão corretiva selecionada|Triagem interna e toolchain ainda incompleta|Não inferir segurança do binário pela linha suportada|Atualização só após achado e matriz|Decisão futura baseada em evidência concreta |

**Correções compatíveis selecionadas: nenhuma.**
**Candidatos que exigem major/desvio: separados acima e não autorizados.**
**Sem solução compatível identificada: as cadeias vulneráveis mantidas pelos pais
Angular 21.**
**Manter por ausência de justificativa corretiva: dependências backend consultadas,
Springdoc e runtime frontend.**

#### 22.3.8. Comandos de instalação e encaminhamento para aprovação

O lote corretivo selecionado é vazio. **Não há comando npm install ou alteração
Maven a liberar com base nesta proposta.** Emitir um comando para21.2.33 como se
resolvesse o audit seria incorreto; emitir instalação major misturando Angular 21
e22violaria peers/escopo. Essa ausência de comando mutador é uma conclusão da
análise, não falha de conectividade ou recusa de executar algo já autorizado.
Nenhuma versão foi instalada, manifest/lock alterado ou comando de instalação
executado nesta retomada.

Proposta concreta para revisão humana:

1. Aprovar a manutenção temporária do baseline **sem declarar Bloco 05A homologado**.
2. Priorizar um patch upstream suportado de CLI/build21 que altere os pins
   vulneráveis. Não há tal solução no catálogo recebido; não esperar que o patch
   21.2.33 a forneça. Uma nova evidência upstream pode reabrir essa opção sem
   autorizar migração por antecipação.
3. Se necessário avançar sem patch21, decidir separadamente entre **autorizar
   estudo de migração major** e **avaliar uma exceção formal de risco**. A coleta
   não sustenta uma exceção automática para o alto por ser dev, nem uma instalação
   completa Angular 22 pronta. Metadados de todos os pacotes runtime22 e changelogs
   ainda seriam necessários antes de elaborar seu comando consolidado e gates.
4. Concluir somente as lacunas de segurança identificadas: as86 coordenadas novas
   de build e suas dependências efetivas, os cinco detalhes Spring Security e a
   triagem específica do JDK/Node. Não repetir o lote 116nem a API 406para isso.

As versões corretivas publicadas e pré-requisitos estão concretamente registrados
na tabela para futura seleção. Um comando de instalação consolidado deverá ser
emitido **após existir um conjunto compatível aprovado**, com versões exatas,
sem force/legacy-peer-deps/audit fix, instalação reproduzível e nova auditoria.
Não existe comando tecnicamente responsável que transforme a evidência atual
em correção Angular 21sem quebrar um dos limites identificados.

#### 22.3.9. Pendências que realmente impedem homologação

- Alto de tar confirmado no build e ainda presente, sem correção compatível
  identificada ou exceção humana formal. Runtime 0não elimina esse impedimento.
- Demais cadeias dev conhecidas sem tratamento/decisão explícita; não basta
  mudar CLI/build para um patch que mantém os pins.
- Cobertura de bibliotecas internas de build/toolchain incompleta, com86novas
  coordenadas conhecidas ainda não triadas. As zero correspondências177 não
  abrangem automaticamente esse conjunto.
- Detalhes de advisories Spring indexados e segurança do patch JDK/Node ainda
  não encerrados. Não há achado confirmado nessa categoria, e não se inventa
  uma versão corretiva para cobrir a lacuna.
- Gates do conteúdo final continuam pendentes; os 437/534/971 são históricos.
  Suítes não foram executadas sem mudança funcional para gerar aprovação aparente.

**Não são impedimentos isolados:** HTTP406, ausência de data exata de fim OSS
Boot para uma decisão de manter o baseline, patch mais novo disponível sem
advisory e nomes de versões de teste dos fornecedores que não executam no ERP.

#### 22.3.10. Preservação e encerramento desta retomada

Somente análise local e documentação. Nenhuma rede, instalação, suíte funcional,
container, screenshot, commit, push, deploy ou novo bloco. Nenhum pom.xml,
package.json, package-lock.json, código funcional, contrato, migration, budget
ou roteiro externo anterior foi alterado. As evidências recebidas permaneceram
intactas. Foram acrescentadas análises de cobertura/plugins em arquivos novos
fora da pasta original da coleta e esta seção, com notas documentais de estado.

**Parecer vigente: diagnóstico concluído; proposta de manter versões e decidir
encaminhamento apresentada; Bloco 05A não homologado.** Aguardar aprovação do
responsável para o próximo passo, sem iniciar 04.1A.

### 22.4. Estudo autorizado Angular22 e auditoria complementar — 14/12/2026

#### 22.4.1. Autorização e preservação

O responsável aprovou o diagnóstico22.3 e autorizou **somente o estudo de
viabilidade**, sem autorizar implementação major. Documento completo criado:
`RELATORIO_VIABILIDADE_ANGULAR_22.md`. Esta seção complementa os checkpoints;
não converte suas observações históricas em resultados de consultas novas.
Não houve rede dentro do sandbox nem nova tentativa de conectividade.

Confirmados master/HEAD/tag anteriores: backend8f983ab/tag6e860e5;
frontend6c1f79f/tag mesmo HEAD. Preservadas alterações de checkpoint recebidas
(README/IMPLEMENTATION_REPORT nos dois e dependency-evidence.mjs no frontend),
coletor externo anterior, relatório e evidências.121/121 arquivos da coleta
externa original continuam com hashes idênticos ao manifesto de cobertura.

#### 22.4.2. Composição candidata e arquitetura

Core/compiler-cli/Material/CDK22.3.3, CLI/build22.3.1, angular-eslint22.8.0 e
TS6.0.3 estão publicados nos metadados existentes. Cinco pacotes do grupo
Angular runtime ainda não tiveram sua publicação/peers22.3.3 consultados.
O piso de Node é^22.22.3 na linha22;22.13.1 instalado não atende. Selecionar
patch publicado e seguro após índice/boletins, sem mudança automática do SO.

Matriz completa das29 diretas (13runtime/16dev) no relatório específico. Menor
lote candidato:13 mudanças diretas e patch Node; outras16 diretas mantidas por
ausência de motivo corretivo. Peers locais de Lucide1.89 aceitam Angular>=17;
typescript-eslint8.75 aceita TS<6.1 e ESLint10; Vitest4 aceita Vite8/jsdom atual;
build22 aceita Tailwind4/PostCSS8/Vitest4. Essa compatibilidade declarativa não
é validação experimental da aplicação. Sem razão demonstrada para trocar RxJS,
Lucide, Chart.js, Tailwind, Vitest, Playwright ou jsdom indiscriminadamente.

Signals, Reactive Forms, standalone, interceptors/guards funcionais e construtores
permanecem a arquitetura proposta. Não converter formulários/injeção ou redesenhar
o tema. Quebras já demonstradas: enginesNode, TS6 e alinhamento22/CDK/Devkit.
Quebras de APIs/scheduling/Sass/diagnósticos e migrations oficiais ainda exigem
release notes; não foram inventadas remoções específicas do Angular22.

#### 22.4.3. Segurança e situação backend

As vulnerabilidades atuais permanecem18 registros dev (17moderados/1alto),
0runtime,29GHSA únicos. CLI22 não declara pacote diretamente: pode eliminar
os caminhos tar/glob/minimatch/sigstore associados, mas outra transitiva pode
reintroduzi-los. build22 usa beasties0.5.5/css-select7/css-what^8.0.0;8.1.0
publicado satisfaz, mas8.0.0 vulnerável também. Portanto **não afirmar que22
elimina29advisories**; exigir lock resolvido e audit posterior individual.

Backend mantém resultados177OSV e12GitHub sem correspondências, com cobertura
limitada registrada22.3. Foram delimitadas as86 coordenadas adicionais e os
POMs/transitivas ainda pendentes; consulta incremental preparada. Permanecem
pendentes as faixas dos cinco CVEs Spring Security e triagem de JDK/Node/npm/Maven.
Inspeção de SegurancaConfig mostrou JWT stateless e matchers efetivos; isso não
exclui CVE desconhecido sem ler suas pré-condições. dpkg-query identificou jdk/jre
21.0.7+6~us1-0ubuntu1~24.04; não foi feita atualização nem certificação de patch.
POMs/descritivos não foram apresentados como realm plenamente resolvido.

HTTP406 da API Boot segue documentado, sem repetição nem bloqueio global.
Matrizes oficiais existentes sustentam requisitos, não datas inventadas de suporte.
Alternativa oficial de suporte e fontes específicas de ferramentas solicitadas.
Nenhuma atualização backend/plugin foi proposta sem achado aplicável.

#### 22.4.4. Entrega da coleta complementar

Criado `CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py`: biblioteca padrão,
somente novas lacunas públicas, sem instalação/execução de respostas/credenciais.
Modo sem --executar não faz rede nem escrita. Execução manual fora do sandbox
gera manual/complementares-UTC, com respostas/hash, requests, inputs e cobertura.
--retomar reutiliza sucessos íntegros em novo diretório e repete só falhas/ausentes.
OSV86, detalhes de achados e paginação; cinco CVEs via Spring/GitHub; campos
ng-update e cinco publicações Angular; changelogs/guia/TS6; Node/boletins;
npm10.9.2/bundle público; Maven/Wrapper, POMs novos/pais e JDK Ubuntu/CPU.
HTML/realm/paginação não fechados ficam explicitamente pendentes.
Não repetir lote116 ou API406. Comando para o responsável:

```bash
cd "$HOME/Bossa Web Solutions/workspace/backend/bws-erp"
python3 -B CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py --executar
```

#### 22.4.5. Plano, gates e parecer

Relatório específico contém matriz, referências de código/linhas, impactos,
comandos condicionais ng update, rollback por backup verificável sem reset/clean,
esforço preliminar3–6dias e critérios objetivos. Comandos de instalação/migração
**não estão liberados nesta etapa**. Sem schemas, REST, migrations ou SaaS novos.

Antes dos gates futuros, redirecionar hardcodes de scripts/run-gates.mjs,
real-auth-integration.mjs e três configs Playwright, que ainda apontam Fase03.
Destino proposto: artifacts/bloco-04-05a/migracao-angular22-UTC e equivalente
backend em target/validation; não criados/rodados agora. Manter budgets500kB/1MB
e4kB/8kB; inicial histórico489,22kB deixa pouca margem, não é medição Angular22.
Instalação limpa/npm ci, typecheck, lint,335unitários,176controlados e23reais
como base histórica, incluindo **auth/commercial/stock/sales/financial/dashboard**;
regressão responsiva claro/escuro; audit completo/runtime; comparação OpenAPI/V1.
Não confundir contagens históricas437/534/971 com testes desta retomada.

Verificação efetiva desta etapa: estática, hashes/status, sintaxe/plano do coletor
e11 verificações locais aprovadas de validação/reaproveitamento/erros, sem rede;
git diff --check aprovado nos dois projetos. Nenhuma suíte
funcional, container, build, screenshot, instalação, código/manifests/lock/pom,
contrato ou migration foi alterado/executado para simular homologação.

**Parecer vigente: INCONCLUSIVA POR FALTA DE EVIDÊNCIAS para a implementação
Angular22.** Há potencial técnico, sem incompatibilidade arquitetural demonstrada;
faltam evidências essenciais descritas. Bloco05A continua não homologado e não
apto a avanço04.1A. Aguardar coleta complementar/análise e aprovação específica.

Estado final conferido desta retomada: backend preserva README e
IMPLEMENTATION_REPORT modificados do checkpoint, coletor anterior e relatório05A;
acrescenta este checkpoint, nota de decisão em IMPLEMENTATION_REPORT, relatório
de viabilidade e coletor complementar. Frontend conserva exatamente os três
arquivos já modificados, sem qualquer nova edição nesta etapa. HEADs/tags intactos.
Comparação com baselines147backend/323frontend: só esses rastreados diferentes,
nenhum ausente;682 evidências históricas frontend e121 da coleta intactas.
Git status completo reproduzido no relatório de viabilidade, seção11.

### 22.5. Redirecionamento: Angular21 mantido e fechamento proporcional de segurança

#### 22.5.1. Decisão vigente e limite desta conclusão

O responsável decidiu manter Angular21, arquitetura e versões sem justificativa
corretiva concreta; Angular22 fica no backlog. Essa decisão **não aceita o alto
automaticamente**. O estudo22 e seus comandos são históricos, não roteiro ativo.
Não há motivo para exigir TS6 ou Node>=22.22.3 nesta estratégia: esse piso era
da migração. Node22.13.1 atende à compatibilidade Angular21/package.json atual;
isso não atesta seu estado de segurança.

Não foram fornecidos resultados complementares novos: só existe a coleta externa
original116, com115 respostas válidas e um406, já analisada. Portanto, **não é
possível concluir factualmente os cinco CVEs/86 coordenadas/JDK/Node/npm/Maven
sem a coleta manual pendente**. Esta etapa conclui a avaliação estática de exposição,
reduz a coleta e define exatamente quais decisões faltam. Não declara segurança
por ausência de resposta, nem inicia outra auditoria geral ou estudo de migração.

Preservados todos os checkpoints e o relatório de viabilidade, sem editá-lo.
A versão anterior do coletor e o manifesto do estado recebido foram preservados
em `target/validation/bloco-04-05a/manual/checkpoint-redirecionamento-20261214T204432.722309Z/`.
Não houve rede dentro do sandbox ou nova consulta externa pelo agente.

#### 22.5.2. Aplicabilidade backend: conclusão disponível e pendências exatas

Mantêm-se177 coordenadas OSV sem correspondências retornadas e12 consultas GitHub
Maven vazias, nos escopos anteriores. Isso não cobre as86 novas coordenadas de
build nem prova inexistência de CVEs. Spring Security efetivo7.2.0 não pode ser
classificado por CVE a partir de um índice sem faixas.

| Advisory Spring Security | Severidade no índice recebido | Situação de7.2.0 neste checkpoint | Dado necessário para encerrar |
|---|---|---|---|
| CVE-2026-59273 | medium | Aplicabilidade não determinada | Módulo, faixa afetada/corretiva e pré-condições oficiais |
| CVE-2026-59329 | low | Aplicabilidade não determinada | Mesmos dados, com confronto da configuração usada |
| CVE-2026-59330 | high | Aplicabilidade não determinada | Mesmos dados; não aceitar como resolvido por scan vazio de core |
| CVE-2026-59331 | high | Aplicabilidade não determinada | Mesmos dados; não excluir pelo rótulo stateless |
| CVE-2026-59333 | high | Aplicabilidade não determinada | Mesmos dados; avaliar módulos realmente utilizados |

Referência concreta: `src/main/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfig.java:94`.
Há JWT resource server, matchers por rota/verbo e revalidação de usuário;
formLogin/httpBasic/requestCache desabilitados, sessão stateless, CORS sem
credenciais. Uma falha restrita a recurso ausente poderá ser não aplicável **após**
conhecer o advisory; uma falha em matchers/JWT pode alcançar funções utilizadas.
Não foi inferido qual desses cenários pertence a cada CVE.

| Ferramenta / dependências efetivas conhecidas | Pendência de segurança, sem atualização presumida |
|---|---|
| JDK21.0.7 Ubuntu, pacote21.0.7+6~us1-0ubuntu1~24.04 | Confrontar avisos Ubuntu/noble e CPU, respeitando backports do pacote. Linha Java21 não garante patch seguro. Não confundir JDK de desenvolvimento com futuro binário de produção |
| Node22.13.1 | Confrontar boletins e patch instalado. Compatível com21; remover exigência de piso22 da migração. Trocar patch somente por achado/suporte justificado |
| npm10.9.2 | Triar ferramenta e bibliotecas do bundle público; não confundir lock ERP com dependências do próprio npm. Lock público não certifica conteúdo do binário local |
| Maven3.9.11 / Wrapper3.3.4 only-script | Confrontar coordenadas e advisories; distinguir distribuição, scripts/checksum e jar wrapper que não necessariamente executa |
| Plugins/processador e86 coordenadas novas | Triar somente conjunto conhecido clean/verify/inventário e detalhes dos achados. POMs/descritivos têm limitações de mediação; investigar caminho efetivo quando um achado exigir, sem construir outro resolvedor Maven |

Site/deploy/install não foram executados e não são requisito de clean verify.
Testes/provided do fornecedor não viram runtime ERP. Nenhuma versão backend foi
selecionada para mudança sem achado concreto. Matrizes existentes Boot4.2/Java21/
Maven/Springdoc foram reaproveitadas; API Boot406 não será repetida nem impedirá
uma decisão independente. Lacunas documentais de suporte não equivalem a CVE
aplicável; confirmar suporte das linhas escolhidas antes do lançamento.

#### 22.5.3. Exposição concreta do frontend mantido

Estado de vulnerabilidades **inalterado**:18 registros de pacotes dev,17moderados/
1alto,0runtime;29GHSA distintos (tar22, minimatch2, glob2, css-what3). As identidades,
faixas e caminhos, não apenas as contagens, foram comparadas nos checkpoints22.2/22.3.
Nenhuma prova de exploração foi executada. O preço comercial orienta o esforço,
não altera severidade ou transforma integridade de pacote em garantia de segurança.

| Cadeia e alcance verificado | Exposição realista e limite da conclusão | Contenção proporcional proposta |
|---|---|---|
| CLI21.2.32→pacote21.5.1→tar7.5.24; node-gyp também depende de tar | Extração de arquivo controlado por atacante pode atingir filesystem, disponibilidade e integridade do build. A CLI instalada usa pacote em utilities/package-metadata.js:191,222,237 para packument/manifest; essas chamadas não comprovam extração pelo simples ng build. O npm instalador tem sua própria cadeia a triar. Um caso específico Windows não elimina os demais riscos Linux | Não adicionar pacotes, ng add/update, tarballs/git URLs ou executar instalação não revisada em ambiente com segredos/privilégios. Instalações necessárias em ambiente descartável com isolamento real, lock revisado e registry oficial |
| glob13.0.7/minimatch10.2.6, sob cacache/package-json/ignore-walk/models | DoS e exclusões/matches incorretos requerem padrões/caminhos/árvores pertinentes. Não foi identificado endpoint comercial que entregue padrões de clientes a essas ferramentas de build. Diretório atual não contém chaves; isso só reduz uma pré-condição específica de glob, não as outras falhas | Manter padrões/assets sob revisão e limitar execução ao checkout conhecido; não empacotar dados/segredos confiando só em glob ignore. Preservar fontes explícitas Tailwind em src/styles.css:5 e não incluir artefatos/dados comerciais no build |
| build21.2.32→beasties0.4.1→css-select6/css-what7 | **Parser alcançável no build otimizado.** normalize-optimization.js:11,34 liga inlineCritical; index-html-generator.js:34,130 o executa; beasties/dist/index.cjs:9,446 usa css-what.parse. CSS/HTML do código e dependências são entradas, não os cadastros recebidos em runtime. DoS por CSS malicioso é cenário relevante. Reemissão/escape de escopo depende do consumidor e seletor controlado; não foi demonstrado por dados comerciais | Revisar alterações CSS/templates/dependências e não processar CSS/template de clientes no pipeline. Compilar isoladamente, sem credenciais/arquivos de produção; manter budgets/testes. Desabilitar otimização/inlineCritical não é correção proposta sem necessidade e medição |

O frontend é CSR com entrada browser em angular.json:46, CSS local e fontes Inter;
não há SSR configurado nesse build. `npm run start` limita host a127.0.0.1,
e scripts/preview.mjs também usa loopback. Não ampliar exposição do dev server.
Não foi encontrado @import HTTP nos CSS/SCSS da aplicação na busca dirigida;
isso não certifica todas as dependências ou requests possíveis de ferramentas.
Dados comerciais recebidos depois da compilação não são enviados automaticamente
ao Node/beasties. O audit runtime0 é evidência favorável de escopo, **não** prova
de que todo módulo dev está ausente de cada byte do dist ou de que o artefato
produzido em host comprometido seja seguro. O empacotamento de produção ainda
deverá excluir node_modules/tooling/segredos e usar build de procedência conhecida.

O lock marca hooks em @parcel/watcher2.6.0, esbuild0.28.1, fsevents2.3.3,
lmdb3.5.1 e msgpackr-extract3.0.7; presença/opcionalidade/plataforma mudam sua execução.
Não foram executados aqui. `npm ci --ignore-scripts` sozinho não neutraliza bugs
de extração nem substitui validação dos nativos; não será imposto como falsa cura.
Lock/integrity/registry oficial reduzem variação e adulteração, mas não eliminam
pacote publicado malicioso ou comprometimento do fornecedor.

#### 22.5.4. Pendências classificadas por consequência

| Classificação | Pendência / decisão objetiva |
|---|---|
| **Impeditivas para continuidade do desenvolvimento**, em operações específicas | Não liberar instalação/extração ou execução de entradas não revisadas com acesso a segredos, filesystem amplo ou privilégios sem contenção adequada e decisão sobre o alto conhecido. Comprometimento de artefato/cache ou CVE alto/crítico confirmado no caminho utilizado, sem contenção viável, exige suspender a operação afetada. Não há evidência recebida de comprometimento ou vulnerabilidade runtime aplicável que justifique paralisar toda análise/edição estática |
| **Obrigatórias antes do lançamento comercial** | Fechar os cinco CVEs individualmente; triar86/toolchain e os binários/linhas realmente escolhidos para produção/build; corrigir alto/crítico aplicável ou obter exceção humana específica após avaliar exposição. Gerar build com procedência e isolamento adequados, sem tooling/segredos no pacote entregue. Encerrar decisão sobre29GHSA dev; não transportar aceite de desenvolvimento automaticamente para lançamento |
| **Obrigatórias para encerrar tecnicamente05A** | Receber a coleta complementar reduzida; registrar módulo/faixa/caminho/uso/risco dos achados e cobertura; obter decisão sobre exceção conhecida e contenções efetivas. Se houver correção compatível justificada, autorizá-la/aplicá-la com gates afetados. Sem mudança de dependências/código, não repetir437/534testes só para produzir novo número |
| **Melhorias futuras de backlog** | Angular22/TS6 e estudo de migração, upgrades por novidade, refatorações preventivas, automações de auditoria além do necessário. Reabrir atualização Angular21 apenas se surgir patch corretivo concreto. Replanejar linha suportada antes de comercializar em período sem suporte; captura existente indica fim LTS21 em2027-06, sem dia confirmado |

O desconhecimento de uma faixa de CVE é pendência de triagem, não achado alto
confirmado. Tampouco é razão para dispensar sua análise antes do lançamento.
Não se exige ausência absoluta de advisories de qualquer severidade: avaliam-se
alcance, entradas, consequências e contenção. Moderados sem alcance relevante
podem receber tratamento proporcional registrado; um alto não é aceito tacitamente.

#### 22.5.5. Exceção proposta, não aprovada

**E05A-DEV-01 — tolerância temporária das quatro famílias conhecidas no tooling
Angular21, para desenvolvimento controlado.** Só vale se aprovada explicitamente
pelo responsável e com contenções comprovadas. Não é exceção genérica para toda
a stack, para vulnerabilidades futuras/desconhecidas, runtime ou lançamento.

- Identificação:29GHSA individualizados nas tabelas22.2/22.3 e JSON originais;
  tar continua alto, inclusive risco de integridade/extração e indisponibilidade.
  Versões/caminhos: tabela22.5.3; lock SHA-256
  `c3142dfabbf1220f39d26a667e128a035e5cfa3fe98eaedb55cc02c7684e17d8`.
- Motivo: não há correção Angular21 compatível demonstrada; migrar major agora
  tem custo/risco funcional maior e foi adiado. Isso justifica avaliar tolerância,
  não reclassificar a severidade ou aceitar risco automaticamente.
- Condições mínimas: entradas/dependências revisadas; aquisição/extração de pacotes
  e processamento necessário de novas entradas externas sem privilégios e em
  contexto descartável com limite real de filesystem, sem segredos/dados reais/
  montagem de HOME/chaves/daemon Docker de host. Uma pasta
  diferente, sozinha, não contém fuga de diretório de tar. Não alterar a configuração
  local ou montar esse ambiente neste bloco. Build rotineiro sobre dependências
  já verificadas e código/CSS revisados pode receber tratamento menos restritivo,
  sem privilégios, sem credenciais acessíveis ao processo e sem instalação implícita;
  esse contexto deve ser confirmado pelo responsável, não presumido pelo agente.
  Não exigir nova plataforma de CI nem redesenhar o harness de integração para
  este aceite; o isolamento proposto é das operações vulneráveis. Servidores em
  loopback; sem ng add/update ad hoc ou pacotes não revisados.
- Evidência de implantação dessas condições **não disponível nesta etapa**;
  recomendações não foram declaradas controles já operantes. Onde não for possível
  isolar, restringir a operação vulnerável e revisar alternativa com o responsável.
- Limite sugerido:30dias a partir da aprovação, ou antes do primeiro build de
  lançamento, ou novo alto/crítico aplicável, ou correção21compatível publicada —
  o que ocorrer primeiro. Renovação exige revisão curta, sem estudo de migração.
- Aceite deve registrar responsável/data/prazo/escopo/controles e risco residual:
  probabilidade não medida; componentes vulneráveis continuam instalados.

Texto objetivo para eventual aprovação humana: “Aprovo E05A-DEV-01 somente para
desenvolvimento nas condições e no prazo registrados; reconheço que o alto de tar
permanece. Não autorizo lançamento nem aceito por extensão achados pendentes de
backend/toolchain.” Sem manifestação explícita, **exceção não aprovada**.
Se o alto ainda existir no gate comercial, será necessária decisão própria,
fundamentada no build real e nos riscos remanescentes; o adiamento22 não a substitui.

#### 22.5.6. Coleta reduzida, comandos e proposta de encerramento

Adaptado `CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py`:

- Removidas12 consultas npm destinadas à22, seis páginas de migração/changelog/TS6
  e seleção Node por piso da migração. Não solicita outros estudos Angular22.
- Permanecem apenas86 coordenadas novas OSV, detalhes necessários, cinco CVEs
  Spring/GitHub, POMs novos/pais, npm10.9.2/bundle, Maven/Wrapper e boletins/suporte
  JDK/Node/Spring ainda ausentes. O índice Node apenas confirma publicação do
  patch instalado; versão mais nova não vira proposta automática.
- Reutiliza31POMs e evidências anteriores; não repete lote116 nem API406.
  Sem --retomar explícito, detecta a última coleta complementar disponível para
  reutilizar sucessos por ID/hash; nenhuma coleta complementar executada foi
  encontrada nesta retomada. Nova execução/retry sempre gera diretório próprio.
  Sucessos de rodadas anteriores também são considerados se a última tiver
  manifesto parcial por interrupção, sem repetir respostas já obtidas.
  Cobertura registra escopo, hash do script, origem e falhas; HTML e realm ainda
  exigem revisão dirigida, sem certeza de segurança por HTTP200/scan vazio.

Executar somente pelo responsável no terminal normal (o agente não acessa rede):

```bash
cd "$HOME/Bossa Web Solutions/workspace/backend/bws-erp"
python3 -B CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py --executar
```

Se necessário apontar uma coleta específica, adicionar
`--retomar 'target/validation/bloco-04-05a/manual/complementares-<UTC-real>'`.
O modo sem --executar só mostra plano e confere entradas locais.

**Proposta objetiva de encerramento:** uma coleta de segurança reduzida; uma
análise dos resultados com aplicabilidade por achado; nenhuma atualização sem
justificativa; decisão humana sobre E05A-DEV-01 e controles, se o alto continuar.
Se não surgirem bloqueios aplicáveis no escopo exercitado, encerrar05A como
**“apto à continuidade de desenvolvimento, com ressalvas e exceção formal”**,
listando separadamente os gates comerciais. Esse é um parecer futuro condicionado,
não o estado atual. Se houver risco alto/crítico aplicável sem solução ou exceção
formal adequada, manter não homologado e restringir a operação afetada. Não abrir
investigação ilimitada para demonstrar ausência absoluta de toda vulnerabilidade.

Estado atual: **redirecionamento registrado; Angular21 mantido; auditoria externa
complementar e aceite do alto pendentes;05A não homologado e não liberado
automaticamente para o próximo bloco ou comercialização**. Análise/edição estática
não foi identificada como motivo de paralisação global. Nenhum próximo bloco iniciado.

Nesta retomada só se alteraram coletor complementar, relatório05A e nota no
IMPLEMENTATION_REPORT backend, além da cópia de preservação indicada. Frontend,
manifests/lock/pom, código funcional, contratos, migrations e relatório22 intactos.
Nove verificações locais dirigidas aprovadas do coletor (incluindo remoção de
consultas22, reutilização após interrupção, payload inválido e falha de hash),
modo plano sem rede/escrita e diff/hashes; nenhum teste funcional,
instalação, container, banco, commit, push ou deploy.437/534/971 continuam históricos.
Estado git recebido preservado: backend master8f983ab, frontend master6c1f79f;
tagsv0.1.0 intactas. Aguardar coleta e aprovação humana.

### 22.6. Conclusão da coleta complementar — 14/12/2026

#### 22.6.1. Resposta às três decisões

1. **Não foi identificado impedimento técnico geral para continuar o desenvolvimento
   local controlado.** Há riscos reais de tooling ao processar entradas maliciosas;
   aquisição/extração não controlada deve ser restringida. Isso não exige paralisar
   análise, edição ou todo build/teste local sobre entradas já revisadas.
2. **Nenhuma correção imediata no código/dependências da aplicação foi demonstrada.**
   Não atualizar Spring/Angular indiscriminadamente. A providência imediata é
   operacional: não instalar/extrair pacotes externos sem as contenções abaixo.
   Atualização de segurança/validação dos binários e tratamento do tooling são
   requisitos antes do lançamento, não migração Angular22.
3. **É tecnicamente razoável encerrar05A com ressalvas e liberar04.1A após aprovação
   humana explícita da exceção revista e confirmação dos controles.** Não há nova
   coleta geral nem suíte funcional exigida para essa decisão. Até esse aceite,
   parecer de encerramento condicionado; não declarar bloco integralmente
   homologado, nem iniciar04.1A. O aceite de desenvolvimento não libera produção.

#### 22.6.2. Evidência e efeito das cinco falhas

Fonte: `target/validation/bloco-04-05a/manual/complementares-20261214T205029.704873Z/`.
242 requisições:237 sucessos do coletor e5 falhas/resultados inválidos. Todos os
SHA-256 de respostas registradas foram conferidos, sem divergência. OSV das86
coordenadas,187 pares npm/ferramenta e3 coordenadas Maven/Wrapper concluiu sem
paginação pendente; detalhes dos achados foram recebidos. O flag automático
securityAuditConcluded=false não substitui esta análise de aplicabilidade.

| Falha registrada | Análise local e consequência |
|---|---|
| Ubuntu openjdk-21/noble HTTP404 | Endpoint indisponível; não significa pacote inexistente ou seguro |
| Ubuntu notices HTTP422 | Consulta rejeitada; persiste lacuna sobre backports/patch exato Ubuntu |
| javax.inject:javax.inject:1, HTTP200 “POM inválido” | XML válido, coordenada correta, sem namespace Maven e sem parent. Falso negativo do validador, encerrado por leitura local |
| org.jdom:jdom2:2.0.6.1, mesmo erro | Mesma condição: XML válido sem namespace, coordenada correta, sem parent |
| xmlpull:xmlpull:1.1.3.1, mesmo erro | Mesma condição: XML válido sem namespace, coordenada correta, sem parent |

**Nenhuma das cinco exige repetir a coleta para decidir continuidade.** As três
falhas de POM não invalidam o OSV dessas coordenadas nem os outros resultados.
As duas Ubuntu impedem certificar o patch JDK instalado para lançamento; essa
verificação específica fica obrigatória antes da exposição comercial, sem
pretender que o CPU Oracle prove o estado dos backports Ubuntu. Coletor e
evidências não foram corrigidos/sobrescritos para esconder as falhas.

#### 22.6.3. Cinco CVEs Spring Security: análise encerrada no baseline atual

Fontes primárias: cinco páginas `https://spring.io/security/cve-2026-...`, salvas
nas respostas e localizadas por URL em request-summary.json. Todas recebidas.
Spring Security **7.2.0** efetivo em dependency-list-before.txt:60–73. Os resultados
GitHub por CVE são auxiliares:59329 retornou[]; os demais não trouxeram faixas de
pacotes, portanto a conclusão usa as páginas oficiais Spring, não esses vazios.

| CVE | Faixa afetada mais recente publicada | Pré-condição e confronto com ERP | Conclusão |
|---|---|---|---|
| 2026-59273 |7.1.0–7.1.2; ramos7.0/6.x/5.x também listados|Binding de entrada não confiável a ELRequestMatcher e avaliação SpEL. Não há esse matcher/binding nos DTOs/configuração|7.2.0 fora das faixas; recurso não utilizado |
| 2026-59329 |7.1.0–7.1.2 e ramos anteriores listados|AuthenticationManager reativo com diferença temporal para usuário inexistente. ERP usa MVC e AuthService.login; encoder.matches também executa com dummy quando não há usuário|Fora das faixas e do mecanismo afetado |
| 2026-59330 |7.1.0–7.1.2 e7.0.0–7.0.8|WebAuthn/Webauthn4JRelyingPartyOperations e autenticador clonado. Sem WebAuthn no ERP|Fora das faixas e sem funcionalidade afetada |
| 2026-59331 |7.1.0–7.1.2 e ramos anteriores listados|RSocket com BasicAuthenticationPayloadExchangeConverter e endpoint acessível. ERP expõe REST MVC/JWT, sem RSocket|Fora das faixas e sem endpoint afetado |
| 2026-59333 |7.1.0–7.1.2|IpAddressMatcher/InetAddressMatchers/hasIpAddress com famílias IP diferentes. Autorização por perfil/rotas, sem regras por esses matchers IP|Fora da faixa e sem regra afetada |

Prefixo de todos: CVE-. Correções dos ramos afetados7.1/7.0 são7.1.3/7.0.9,
conforme cada página; **não fazer downgrade de7.2.0** para uma dessas versões.
Referências reais: SegurancaConfig.java:94 e AuthService.java:45–52;
UsuariosDto.java:32. Busca dirigida não encontrou os recursos afetados no código
de produção. Conclusão estática por versão/configuração, sem prova de exploração
ou teste de segurança novo. Reavaliar apenas se versão/recurso mudar.

#### 22.6.4. Achados efetivos: desenvolvimento/build versus produção

**Aplicação/backend runtime:** os177 resultados anteriores seguem sem
correspondência retornada; nenhum dos cinco CVEs acima é aplicável. As bibliotecas
da tabela seguinte não constam da árvore163 da aplicação: são dos plugins Maven.
Isso não certifica segurança absoluta de todo runtime/JDK.

| Achado de build confirmado | Origem/alcance e decisão proporcional |
|---|---|
| GHSA-6fmv-xxpf-w3cw /CVE-2025-67030, HIGH: plexus-utils3.6.0 e4.0.2 | Resources3.5.0 e Clean3.5.0, pelos descritores/POMs já analisados. Directory traversal em Expand.extractFile exige extração de arquivo malicioso; não é endpoint do ERP. Não foi demonstrado acionamento desse método pelos goals/entradas homologados. Correções declaradas3.6.1/4.0.3; não impor override sem avaliar plugin se a operação afetada for necessária |
| GHSA-wxr5-93ph-8wr9 /CVE-2025-48734, HIGH: BeanUtils1.9.4 | Dependency Plugin3.11.0 usado no inventário; exploração requer property path externo até PropertyUtilsBean/enum/ClassLoader. Não existe essa API na aplicação nem entrada comercial enviada ao plugin. Fix1.x declarado1.11.0; manter como risco condicionado do tooling |
| GHSA-65r4-943x-97jj /CVE-2026-75140, HIGH: jsoup1.19.1 | Help Plugin3.5.2; exaustão em XmlTreeBuilder com namespaces maliciosos. Sem serviço jsoup no ERP; não foi demonstrado esse XML não confiável no effective-pom. OSV marca fix1.23.2, embora descrição diga “through1.23.2”: não selecionar atualização só por esse texto contraditório |
| GHSA-pmhh-3w7g-xqp8 /CVE-2026-71497, MODERATE: mesmo jsoup | Requer Safelist customizada com raw-text e HTML malicioso; safelists internas não afetadas. Condição não identificada no ERP/goal exercitado; fix declarado1.23.1 |

São **4GHSA únicos** em4 pares pacote/versão do conjunto86:3HIGH e1MODERATE.
Não confundir disponibilidade da biblioteca no plugin com exploração comprovada,
nem descartá-la só por ser build. Sem necessidade de processar entradas externas
maliciosas, não há patch de produção imediato demonstrado por esses quatro casos.

**Frontend mantido:** audit recebido continua18 registros dev (17moderados/1alto),
0runtime,29GHSA únicos. Não houve nova instalação/auditoria npm do ERP nesta etapa.
Persistem as pré-condições de tar/glob/minimatch e parser CSS já documentadas22.5;
não há correção Angular21 compatível demonstrada. Angular22 permanece no backlog.

**npm10.9.2 é outra superfície, fora do lock ERP:** consulta OSV do lock público
retornou58GHSA únicos (2CRITICAL,36HIGH,17MODERATE,3LOW). Leitura somente dos
package.json do npm efetivamente utilizado confirmou13 pares pacote/versão
atingidos e todos os58IDs; pacote18.0.6 do lock público não está instalado,
mas o mesmo advisory atinge as cópias19.0.1/20.0.0 presentes. Dependências diretas
do documento npm oficial correspondem ao package.json local. Isso confirma versões,
não integridade de todos os bytes do binário. Não somar esses58 às contagens18/29
como se fossem novos registros do audit do projeto.

- **CRITICAL GHSA-23hp-3jrh-7fpw /CVE-2026-59873:** tar6.2.1/7.4.3 no próprio
  npm, DoS por extração sem limite global de recursos; faixa<7.5.19. É aplicável
  à operação de extrair pacote malicioso também em Linux. O tar7.5.24 do lock
  frontend está fora dessa faixa específica, mas conserva seus outros advisories.
  Não afirmar que npm/instalação estão seguros porque audit runtime do ERP é0.
- **CRITICAL GHSA-ghv9-86vm-4v8m /CVE-2026-137199:** cross-spawn7.0.6,
  injeção ao executar batch via cmd.exe, específico Windows. **Não aplicável ao
  Linux atual**; reavaliar se usar Windows. Não exige mudança imediata no ERP.
- Demais famílias npm: tar (integridade/DoS, alguns casos específicos Windows/macOS),
  glob/minimatch/brace-expansion (padrões/entradas maliciosos), pacote (URL git),
  sigstore/core (restrições de verificação), ip-address (entradas/métodos de IP),
  diff e parser CSS. São riscos da aquisição/execução do tooling, não endpoints
  dessas bibliotecas em produção ERP. Uso de glob CLI -c, URLs git, padrões de
  terceiros ou verificação de assinatura vulnerável não deve ser presumido seguro.
  Não confiar nessas rotinas como única barreira de segurança.

**Binários:** Maven3.9.11/core/embedder e wrapper3.3.4 não retornaram advisories
nas3 consultas, sem certificar toda distribuição. Node22.13.1 é compatível com
Angular21, mas o índice oficial registra releases de segurança posteriores,
inclusive22.24.0 (2026-12-07, security=true). Isso justifica atualizar a linha22
antes do build comercial/exposição, sem exigir Angular22; o npm10.9.9 indicado
na distribuição não foi auditado e não é declarado solução para os58GHSA.
JDK21.0.7 Ubuntu segue sem confirmação específica de backports: o CPU Oracle
recebido não certifica esse pacote. Validar/adotar atualização de segurança Java21
do fornecedor antes do runtime comercial. Páginas Spring recebidas confirmam
linhas Boot4.2.0/Security7.2.0, mas não fornecem calendário OSS exato; não inventá-lo.

#### 22.6.5. E05A-DEV-01 revista e condição de encerramento

A versão22.5 tratava29GHSA do frontend. **Não cobre por extensão os novos achados.**
Proposta revista: manter esse escopo e acrescentar os4GHSA de plugins e58 do
bundle npm acima, distinguindo os casos não aplicáveis ao Linux. Requer novo
aceite explícito, com ciência do crítico de extração; aprovação do diagnóstico
ou decisão de manterAngular21 não constitui esse aceite.

Condições proporcionais: desenvolvimento local com código/CSS/dependências
congelados e revisados, usuário sem privilégios, servidores em loopback,
sem dados reais/segredos acessíveis aos processos de tooling; evitar installs,
ng add/update e URLs/tarballs externos ad hoc. Para aquisição/extração necessária,
exigir isolamento real de filesystem **e limites de disco/memória/CPU/tempo**,
sem mounts de segredos/daemon: um container sem limites não contém a exaustão
de disco do crítico. Não se implementou isolamento ou alteração de ambiente aqui.
Build/teste rotineiro sem aquisição e com entradas conhecidas não equivale à
extração não confiável. Confirmar controles antes de liberar a operação afetada.

Prazo:30dias do aceite ou primeiro build de lançamento ou mudança relevante de
risco, o que ocorrer primeiro. Responsável deve registrar aceite/data/prazo/
controles. Texto sugerido: “Aprovo E05A-DEV-01 revista na22.6, incluindo o crítico
de extração do npm e riscos de plugins, somente para desenvolvimento controlado
no prazo e condições descritos; sem liberação comercial.” **Não aprovada agora.**

Obrigatório antes do lançamento: runtime Java21 com patch de segurança confirmado;
Node/npm de build com tratamento dos achados e evidência de procedência/limites;
reavaliar plugins conforme operações reais; resolver risco alto/crítico aplicável
ou obter exceção comercial específica fundamentada. Validar empacotamento sem
tooling/segredos e auditoria correspondente ao conteúdo de entrega. Nenhuma
promessa de zerar advisories ou suíte completa repetida sem mudança. Angular22,
upgrades por novidade e refatorações preventivas permanecem backlog.

**Parecer final desta análise:** auditoria suficiente para a decisão de continuidade
restrita, com limitações de binários/produção explicitadas; favorável a encerrar
05A com ressalvas **após** aprovação da exceção revista/controles e, separadamente,
autorização para04.1A. Se o responsável não aceitar o risco ou não puder conter a
operação relevante, restringi-la e tratar o tooling antes; não marcar homologação
integral por conveniência comercial. Nada autoriza comercialização neste parecer.

Somente relatório05A e nota no IMPLEMENTATION_REPORT backend alterados nesta
retomada. Coletores, evidências, relatório22, código, dependências, frontend,
OpenAPI/migrations intactos. Hashes/diffs conferidos; nenhuma rede, instalação,
prova de exploração, teste funcional, container, commit, push ou outro bloco.
437backend/534frontend são resultados históricos, não reexecuções desta análise.

### 22.7. Aceite humano e encerramento técnico com ressalvas — 14/12/2026

**Bloco04.5A/05A encerrado tecnicamente com ressalvas, por aprovação expressa
do responsável nesta conversa. E05A-DEV-01 revista na22.6 aprovada**, incluindo
os riscos conhecidos do frontend, plugins Maven e npm, inclusive o crítico de
extração. O aceite não elimina vulnerabilidades, não certifica binários/produção
e não autoriza lançamento comercial ou início de04.1A. Checkpoints anteriores
mantidos como histórico; os estados “não aprovada” anteriores não são o estado atual.

Validade: **30dias a partir do aceite de14/12/2026**, com data-limite de revisão
em **13/01/2027**, sem renovação automática; termina antes no primeiro build de
lançamento ou em mudança relevante do risco, o que ocorrer primeiro. Mantidos
integralmente escopo e condições da22.6.5. Não se estende o aceite a novas
vulnerabilidades, novos ambientes ou operações sem as contenções exigidas.

#### 22.7.1. Controles confirmados e operações restringidas

Não foram feitas novas auditorias ou verificações operacionais de infraestrutura.
O quadro distingue conduta efetiva desta etapa, configuração já documentada e
controles cuja implementação continua sem evidência. Aprovação de risco não
substitui comprovação dos controles.

| Controle / condição | Evidência efetivamente disponível | Consequência operacional |
|---|---|---|
| Escopo documental e ausência de aquisição/execução vulnerável nesta etapa | Confirmado: apenas dois documentos backend editados; nenhuma instalação, extração, build/teste funcional ou consulta externa executada | Encerramento registrado sem acionar essas superfícies |
| Preservação de Angular21, arquitetura, manifests/lock e código nesta etapa | Confirmado pela ausência de edição nesses arquivos; frontend sem edição nesta retomada | Sem atualização ou migração implícita; versões não são declaradas seguras só por estarem preservadas |
| Não acesso a dados reais/segredos pelo agente | Confirmado na conduta desta etapa: nenhum .env real, credencial ou banco acessado | Não comprova que um futuro processo npm/Maven esteja sem acesso a segredos do host |
| Servidores limitados a loopback | Configuração já analisada nas22.5/22.6: start/preview em127.0.0.1; nenhum servidor iniciado/inspecionado agora | Confirmar o comando/bind da execução futura; não liberar exposição externa por esse registro |
| Usuário/processos sem privilégios e sem segredos acessíveis | Não atestado para futuras execuções de tooling; nenhuma inspeção adicional feita | Build/teste rotineiro não fica automaticamente liberado: confirmar essas condições e entradas revisadas antes da execução |
| Isolamento real de filesystem, sem mounts de segredos/HOME/daemon | Não implementado nem comprovado nesta etapa; workspace-write não comprova esse conjunto de condições | Aquisição/extração de pacotes e processamento necessário de novas entradas externas permanecem restringidos até comprovação de isolamento adequado |
| Limites de disco, memória, CPU e tempo | Não implementados nem comprovados | Não executar extração externa sujeita ao crítico tar sem esses limites; container isolado sem quotas não basta |

Não se configuraram ambientes ou controles para preencher a tabela. Enquanto
faltarem evidências, manter a restrição das operações afetadas: sem npm install/ci,
ng add/update, downloads/resolução de dependências ou processamento de tarballs/
URLs git/entradas externas ad hoc. Comandos que aparentem só compilar/testar não
podem resolver/instalar dependências implicitamente para contornar a restrição.
Build/teste local sobre entradas conhecidas e dependências já disponíveis exige
confirmar o contexto menos restritivo previsto na22.6.5; não equivale à aquisição
externa, nem está autorizado nesta etapa. Análise/edição documental autorizada
continua possível. A restrição operacional não desfaz o encerramento técnico
aprovado, nem será tratada como controle já implementado.

#### 22.7.2. Backlog obrigatório de segurança pré-lançamento

| Item | Condição de encerramento antes do lançamento comercial |
|---|---|
| SEC-PRE-01 — JDK/Java21 | Confirmar patch/backports do fornecedor Ubuntu ou do runtime efetivamente escolhido e adotar atualização de segurança justificada. As duas falhas Ubuntu não certificam o pacote atual |
| SEC-PRE-02 — Node/npm de build | Tratar defasagem de segurança da linha Node22 e achados do npm, preservando compatibilidade Angular21. Demonstrar procedência do build e contenções; nenhuma versão npm candidata é considerada corrigida sem evidência |
| SEC-PRE-03 — plugins Maven | Reavaliar os quatro GHSA conforme os goals/entradas realmente utilizados. Corrigir riscos aplicáveis ou obter decisão comercial específica fundamentada, sem confundir tooling com runtime |
| SEC-PRE-04 — artefato e dependências de entrega | Verificar conteúdo/procedência do artefato e ausência de tooling/segredos; auditoria correspondente à versão entregue. Executar os gates pertinentes quando houver alterações, sem reaproveitar testes históricos como validação de outra versão |
| SEC-PRE-05 — suporte e risco residual | Confirmar suporte das linhas na data do lançamento e resolver alto/crítico aplicável ou submeter exceção comercial específica. E05A-DEV-01 não vale para lançamento; rever seu prazo/escopo no gate comercial |

**Backlog futuro, sem implementação/estudo adicional agora:** migração Angular22,
reaberta por necessidade de segurança/suporte ou benefício concreto. Manter
Angular21 e arquitetura atual; não atualizar por novidade ou fazer refatorações
preventivas. A referência histórica de LTS21 até2027-06 não dispensa confirmar
suporte na data efetiva de comercialização.

#### 22.7.3. Estado final desta etapa

Alterados exclusivamente `RELATORIO_FASE_04_BLOCO_05A.md` e
`IMPLEMENTATION_REPORT.md` backend. As mudanças anteriores de README, coletores,
documentação e frontend permanecem preservadas, sem edição nesta retomada.
Nenhuma nova auditoria, consulta externa, instalação, teste funcional, alteração
de código/dependências/contratos/migrations ou operação de infraestrutura.
Conferência limitada a leitura documental, diff/status Git e formatação.
437backend/534frontend continuam históricos. Sem commit, push, deploy ou próximo
bloco; aguardar autorização específica para qualquer trabalho posterior.
