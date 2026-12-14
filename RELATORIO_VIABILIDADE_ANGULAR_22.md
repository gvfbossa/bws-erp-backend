# BWS ERP — Viabilidade de migração para Angular 22

Estudo estático de 14/12/2026, Fase 04 / Bloco 05A. Implementação **não autorizada**.

## 1. Parecer executivo

**INCONCLUSIVA POR FALTA DE EVIDÊNCIAS**, quanto à liberação da implementação.
O conjunto candidato é tecnicamente promissor: Angular/Material/CDK 22.3.3,
CLI/build 22.3.1, angular-eslint 22.8.0 e TypeScript 6.0.3 têm publicações
registradas na coleta existente. Os peers já disponíveis se intersectam;
Node 22.13.1 atual não atende ao novo piso. Não foi demonstrada incompatibilidade
arquitetural que exija reescrever o ERP ou substituir suas bibliotecas visuais.

Faltam a confirmação das cinco publicações Angular runtime não consultadas,
os detalhes oficiais das migrações/quebras 21→22, a seleção de um patch Node 22
efetivamente publicado e a conclusão da triagem de segurança das ferramentas.
Uma matriz parcialmente compatível não equivale a um conjunto pronto para instalar.
Por isso, este parecer não é “não recomendada” nem uma aprovação condicional da
implementação. A coleta complementar e sua análise são o próximo passo concreto.

A migração **tem potencial**, mas não comprovação antecipada, de tratar os 29 GHSA
conhecidos. CLI 22 remove sua dependência direta de pacote; build 22 usa uma cadeia
CSS que admite versões corretivas. Não existe lock Angular 22 instalado/auditado.
As vulnerabilidades atuais continuam presentes: 18 registros npm de pacotes dev,
17 moderados / 1 alto / 0 críticos / 0 baixos, correspondentes a 29 GHSA únicos;
runtime 0 na auditoria recebida. O Bloco 05A continua **não homologado**.

## 2. Escopo, estado e método

Lidos os AGENTS dos dois projetos, relatório 05A e seus checkpoints, diagnóstico
00, especificações arquiteturais/contratuais, manifests/configurações frontend,
implementação dos pontos abaixo e evidências externas já fornecidas. Baselines:

| Repositório | Branch / HEAD | Tag histórica v0.1.0 | Alterações recebidas e preservadas |
|---|---|---|---|
| Backend | master / 8f983abd6c5f586b5be7d38f6f11862ae5316ed5 | 6e860e5a9bdebd174936f13b2dc6f57999ba81e1 | README.md, IMPLEMENTATION_REPORT.md; relatório 05A e coletor anterior não rastreados |
| Frontend | master / 6c1f79fb104d805908442e17768e70fe459fe4f3 | mesmo HEAD | README.md, IMPLEMENTATION_REPORT.md, scripts/dependency-evidence.mjs |

Não se exigiu limpeza destrutiva para retomar um checkpoint autorizado. Não houve
rede, instalação, compilação, suíte funcional, containers, screenshots ou consulta
a banco nesta etapa. Resultados de execução da aplicação citados são históricos.

Fonte externa reutilizada: backend
`target/validation/bloco-04-05a/manual/consultas-20261214T200609.363777Z/`.
Os **121 arquivos** continuam com os SHA-256 registrados em
`manual/analise-cobertura-20261214T200609.363777Z.json`. A coleta contém 116
requisições, 115 HTTP 200 válidas e um HTTP 406 na API de gerações Boot.
Essa API não será repetida; não se inventaram datas de suporte Boot.

Os metadados npm salvos contêm versões estáveis, engines, peers e dependências,
mas o coletor anterior omitiu `ng-update`, `dist` e as coleções de migração.
Os novos endpoints de versão solicitados para esses campos não repetem o inventário
integral. Consultas ainda não executadas estão explicitamente separadas de evidências.

## 3. Matriz completa do frontend

São **29 dependências diretas**: 13 runtime e 16 desenvolvimento. “Manter” significa
ausência de motivo técnico demonstrado para atualizar; não certifica segurança futura.
“Candidato” não significa versão autorizada para instalação.

| Dependência | Atual | Proposta para estudo | Evidência / justificativa e limite |
|---|---|---|---|
| @angular/core |21.2.27|22.3.3|Publicado; Node novo, RxJS compatível; faltam mudanças oficiais de API |
| @angular/common |21.2.27|22.3.3, publicação a confirmar|Alinhamento obrigatório; pacote não foi consultado no lote anterior |
| @angular/compiler |21.2.27|22.3.3, publicação a confirmar|compiler-cli exige versão exata; não deduzir publicação a partir de core |
| @angular/forms |21.2.27|22.3.3, publicação a confirmar|Manter Reactive Forms; conferir APIs/migração, sem migrar para Signal Forms |
| @angular/platform-browser |21.2.27|22.3.3, publicação a confirmar|Bootstrap standalone; alinhar grupo Angular |
| @angular/router |21.2.27|22.3.3, publicação a confirmar|Preservar guards, rotas lazy e isolamento das demonstrações |
| @angular/material |21.2.14|22.3.3|Publicado; peers core/forms/common/platform-browser ^22 ou ^23; CDK exato22.3.3 |
| @angular/cdk |21.2.14|22.3.3|Publicado; peers Angular ^22 ou ^23 e RxJS compatível |
| @fontsource/inter |5.2.8|Manter5.2.8|Assets locais; sem razão corretiva identificada |
| @lucide/angular |1.89.0|Manter1.89.0|package.json instalado aceita common/core >=17; não há teto21; testar ícones/renderização |
| chart.js |4.6.3|Manter4.6.3|Sem peer Angular; manter lazy, cores por tokens e ciclo de vida do canvas |
| rxjs |7.8.2|Manter7.8.2|Satisfaz ^6.5.3 ou ^7.4 de core/Material/CDK e matriz oficial |
| tslib |2.8.1|Manter2.8.1|Satisfaz peer build ^2.3; sem motivo corretivo |
| @angular/build |21.2.32|22.3.1|Publicado; TS>=6<6.1; Vitest4 e Tailwind4 aceitos; altera bundler/transitivas |
| @angular/cli |21.2.32|22.3.1|Publicado; alinhar Devkit22 e migrations oficiais; remove pacote direto |
| @angular/compiler-cli |21.2.27|22.3.3|Publicado; compiler exato22.3.3 e TS>=6<6.1 |
| @eslint/js |10.0.1|Manter10.0.1|Peer ESLint^10; Node22 atualizado atende engine |
| @playwright/test |1.65.2|Manter1.65.2|Engine Node>=20; integração via navegador não tem peer Angular |
| @tailwindcss/postcss |4.3.5|Manter4.3.5|Conservar par com Tailwind e plugin PostCSS; testar nativos |
| @types/node |22.20.7|Manter22.20.7|Linha22; Vitest aceita; patch dos tipos não precisa igualar binário |
| angular-eslint |21.4.0|22.8.0|Publicado; Devkit22; aceita ESLint^9/^10, typescript-eslint^8 e TS* |
| eslint |10.16.0|Manter10.16.0|Peers root angular-eslint22 e typescript-eslint atual aceitam10 |
| jsdom |28.0.0|Manter28.0.0|Engine ^20.19/^22.12/>=24; Vitest aceita; canvas opcional não exige instalação |
| postcss |8.5.34|Manter8.5.34|Build22 aceita ^8.4; conservar pipeline atual |
| prettier |3.8.1|Manter3.8.1|Node>=14; sem atualização motivada pela migração |
| tailwindcss |4.3.5|Manter4.3.5|Build22 declara ^2/^3/^4; não trocar linha nem tokens |
| typescript |5.9.3|6.0.3|Publicado; mudança major exigida por Angular22; ler quebras6.0 antes de implementar |
| typescript-eslint |8.75.0|Manter8.75.0|Peer TS>=4.8.4<6.1 inclui6.0.3; ESLint até10; sem troca gratuita |
| vitest |4.1.12|Manter4.1.12|Build22 aceita^4.0.8; Vitest aceita Vite6/7/8, @types/node22 e jsdom |

O menor lote candidato contém **13 mudanças diretas** (oito Angular runtime,
CLI/build/compiler-cli, angular-eslint e TS), mantendo as outras16. Há também
atualização necessária do patch Node, sem mudar sua major. Nenhum pacote transitivo
será adicionado ao topo para forçar uma correção.

| Ferramenta / stack | Atual | Direção proposta e suporte conhecido |
|---|---|---|
| Node.js |22.13.1|Manter linha22 LTS; selecionar patch publicado >=22.22.3 após consulta ao índice oficial. Piso de engine não prova publicação nem ausência de CVEs |
| npm |10.9.2|Manter preliminarmente; CLI/build22 aceitam>=8. Segurança do npm e do bundle ainda deve ser triada; não instalar npm novo sem achado |
| packageManager / engines |npm@10.9.2 / ^20.19 ou ^22.13 ou ^24|Conservar npm se auditoria permitir; declarar somente intervalo Node homologado (linha22 com novo piso), removendo promessa de Node20/patch22 antigo |
| Java / JDK Ubuntu |21 /21.0.7+6~us1-0ubuntu1~24.04|Java21 preservado; revisão específica do pacote Ubuntu pendente; sem versão corretiva inventada |
| Maven / Wrapper |3.9.11 /3.3.4 only-script|Manter por ora; checksum configurado, revisão do binário/realm distinta da do wrapper |
| Boot / Springdoc |4.2.0 /3.2.1|Manter; matriz oficial contempla combinação. Springdoc3.3.0 publicado não é motivo isolado para atualização |
| PostgreSQL |17|Preservar, somente descartável na homologação futura |

Evidências de peers adicionais foram lidas diretamente dos package.json instalados,
sem executar seus scripts: Lucide, Vitest, jsdom, ESLint, tipos Node, Playwright e
demais itens mantidos. Não se confundiram scripts de desenvolvimento do fornecedor
com hooks de instalação efetivamente executados no ERP. Nenhum script foi executado.

## 4. Quebras e migrações: fatos e pendências

**Quebras já demonstradas pelos metadados:** Node atual deixa de ser aceito;
TypeScript5.9 deixa de ser aceito; Material22 exige CDK22.3.3; Devkit21 não serve
para angular-eslint22. Não é seguro atualizar só CLI ou só ESLint e manter o resto21.

**Mudança da cadeia de build:** build22.3.1 declara Vite8.3.8, Rolldown1.3.1,
Babel8.1.0 e beasties0.5.5. Estas são versões publicadas nos metadados recebidos,
não ferramentas instaladas neste ERP. API de plugins, nativos Linux, geração de CSS,
tree shaking e mapas de fontes precisam de regressão. A compatibilidade de cada
transitiva nova não está provada apenas pelos peers das diretas.

**Ainda não conhecidos de forma suficiente:** lista oficial de remoções/deprecações
21→22, mudanças de scheduling/TestBed, semântica dos formulários/HTTP/router,
Sass/tokens Material, opções dos builders, diagnósticos novos do TS6 e migrações
oficiais de angular-eslint. Não se atribuiu a Angular22 nenhuma remoção específica
sem changelog. Documentação de versões/suporte não substitui essas release notes.

O coletor complementar obtém guia21→22 e changelogs oficiais Angular, CLI,
Components e angular-eslint, notas TS6, além de `ng-update` nos endpoints npm exatos.
Esses campos permitirão identificar os grupos/coleções oficiais e revisar as
migrações propostas. **Nenhum nome de schematic interno foi inventado e nenhuma
coleção foi executada.** Se HTML trouxer apenas shell dinâmico, a cobertura deve
permanecer parcial; HTTP200 não será tomado como leitura do guia.

## 5. Confronto com o código e arquivos potencialmente afetados

Referências relativas à raiz frontend, sem alterações nesta etapa:

| Ponto atual / evidência | Avaliação e trabalho estritamente necessário caso aprovado |
|---|---|
| src/main.ts; src/app/app.config.ts:1 | Bootstrap standalone, provideHttpClient com withFetch/interceptors, router e locale pt-BR. Preservar composição; revisar apenas API que release notes apontarem |
| src/app/core/interceptors/auth.interceptor.ts:8 | Funcional, inject em função, Bearer limitado à API, credentials omit, redirect error, revisão de sessão. Exercitar interceptação/descartes; não implementar refresh/cookies |
| src/app/core/guards/auth.guards.ts; core/services/auth-session.service.ts | Guards funcionais e sessão em memória. Preservar /me, permissões, logout/expiração e geração; nenhum SaaS novo |
| src/app/features/clientes/pages/cliente-form/cliente-form.component.ts:48 | Signals/effect e FormBuilder por construtor. Arquitetura já moderna; não converter formulários nem injeção por preferência de migration |
| src/app/shared/utils/money.ts e exact-json.ts | Manter strings/BigInt, limites e JSON numérico exato. A adaptação TS6 não pode introduzir Number/arredondamento |
| src/material-theme.scss:1; src/styles.css:9; core/services/theme.service.ts:20 | mat.theme, theme-overrides/snack-bar-overrides, tokens esmeralda, classe dark/data-theme. Compatibilidade Sass/tokens22 ainda não demonstrada; conferir release notes e renderização |
| features/dashboard/components/commercial-chart/commercial-chart.component.ts:15 | Registro Chart.js e cores reativas ao tema, teardown do canvas. Manter lazy e ciclo de vida; não trocar biblioteca |
| angular.json:46,65,113,128 | Builders application/dev-server/unit-test já atuais; não trocar para webpack/Karma. Validar schemas22, replacements de produção e budgets |
| tsconfig.json:3; tsconfig.app.json; tsconfig.spec.json; tsconfig.e2e.json | Strict, templates estritos, isolatedModules, targetES2022/modulepreserve; TS6 pode exigir ajustes concretos após diagnóstico. Não desligar verificações para passar |
| eslint.config.mjs:1 | Flat config; preservar prefer-inject off/construtores e regras de templates/acessibilidade. Revisar defaults22 sem remover regras para mascarar falhas |
| .postcssrc.json; tests/; src/**/*.spec.ts | Manter Tailwind4/PostCSS e TestBed/Vitest. Ajustes apenas se exigidos por API/scheduling comprovado; não mudar expectativas de negócio |
| package.json; package-lock.json; README.md; IMPLEMENTATION_REPORT.md | Pins, engines, lock, requisitos e evidência da atualização, somente na implementação autorizada |

Signals, Reactive Forms, standalone e interceptors/guards funcionais não justificam
refatoração arquitetural. A documentação arquitetural backend aceita Angular18+
suportado; a diretriz frontend de preservar Angular21 só poderá ser substituída
pela autorização específica de implementação Angular22. O estudo não a revogou.

## 6. Segurança dos 29 advisories e limites da inferência

A comparação anterior foi por identidade, faixas, caminhos e fixAvailable, não
apenas por contagem: os audits atuais recebidos são semanticamente iguais aos
históricos03.06B. A lista individual completa dos29 GHSA está preservada em
RELATORIO_FASE_04_BLOCO_05A.md, seção22.2 (tabela a partir dos CSS, glob,
minimatch e tar); detalhes oficiais nos29 JSON github-npm da coleta original.

| Pacote / quantidade | Situação atual e piso que cobre todos os GHSA conhecidos | Efeito possível da migração e comprovação ainda necessária |
|---|---|---|
| tar /22 (21high,1moderate)|7.5.24; correção do conjunto exige>=8.0.2;8.0.0 não cobre GHSA-7c32-79xj-j3jp|CLI22 não declara pacote. O caminho CLI→pacote→tar deixa de ser declarado diretamente; tar pode permanecer por outros pais/transitivas ou no npm da máquina. Não afirmar remoção de todas as instâncias |
| minimatch /2moderate|Cópias10.2.6 aninhadas; topo11.0.12 já fora das faixas. Piso11.0.8 cobre GHSA-g3hv-75wg-m249 e GHSA-c859-jr93-m5j4|Possível eliminação de caminhos glob/ignore-walk e sigstore→tuf→models trazidos por pacote. Demais cópias precisam aparecer no novo npm ls/lock/audit; topo seguro não corrige cópia aninhada |
| glob /2moderate|13.0.7;>14.0.5 cobre GHSA-qxr8-q827-836c e GHSA-c6wh-w8c3-cv3g.14.0.9 publicado também exige minimatch>=11.0.8|Pode sair com cadeia npm-packlist/ignore-walk/pacote; não se deve instalar glob14 arbitrariamente em um pai que exige13 |
| css-what /3moderate|7.0.0;>=8.1.0 cobre GHSA-4x64-245j-54h4, GHSA-2xp8-p559-r942, GHSA-9j36-46c5-8qff|build22→beasties0.5.5→css-select^7 e css-what^8.0.0; css-select7 também aceita^8.0.0.8.1.0 publicado satisfaz ambos; **8.0.0 ainda vulnerável também satisfaz**. Somente lock/audit confirma resolução segura |

Classificação precisa:

- **Arestas que deixariam de existir no pai consultado:** CLI22→pacote21.5.1;
  build22→beasties0.4.1. Isto não prova desaparecimento global de seus descendentes.
- **Potencialmente corrigidas:** as quatro famílias acima, via remoção dos caminhos
  ou resolução de versões fora das faixas; dependem do grafo final.
- **Permanecem hoje:** todos os29 GHSA conhecidos, porque nada foi instalado.
  Não há família comprovadamente insolúvel em Angular22 pelos dados recebidos.
- **Só confirmáveis após instalação:** ausência de outras cópias vulneráveis,
  inexistência de novos advisories, segurança dos nativos e audit completo/runtime.

angular-eslint21 propaga metavulnerabilidades da CLI/Devkit atuais. O22 muda o
grupo Devkit, mas não concede imunidade à cadeia nova. Build é superfície de
execução: dados externos de pacotes/CSS/padrões podem atingir parsers/extratores.
Dev=true não constitui exceção de risco alto. npm instalado é ferramenta separada:
eliminar pacote do lock ERP não elimina dependências do próprio npm.

## 7. Auditoria complementar backend e ferramentas

Não existem novos resultados externos nesta etapa. As177 coordenadas OSV já
consultadas continuam sem correspondências retornadas:106 compile,11runtime,
46test,14adicionais de modelo/build. Doze consultas Maven GitHub vazias são
complementares, não garantia universal; OSV/GitHub podem compartilhar a mesma base.

| Pendência22.3 | Conclusão local e próximo dado necessário |
|---|---|
| 86 coordenadas novas | Lista única validada, sem interseção com177. Coletor solicita OSV apenas para86, seus detalhes se houver IDs, POMs novos e pais literais, reutilizando31 POMs recebidos |
| Transitividade/plugins | Declarações+descritores não constituem realm Maven mediado. Cobertura do clean/verify/inventário distingue compile/runtime/provided/test do fornecedor. Faltam achados e fechamento do grafo real; não declarar todos os plugins seguros |
| Spring Security7.2.0, cinco CVEs | Índice não traz faixas individuais. Consultar páginas específicas Spring e GHSA por CVE; comparar módulos/configuração e versões fixadas antes de decidir BOM |
| MapStruct1.6.3 / processor | Preservar; JAXB/MapStruct provided/opcionais no POM do fornecedor não são automaticamente runtime. Nenhum achado corretivo demonstrado |
| Maven3.9.11 / Wrapper3.3.4 | Página geral Maven já lida; consulta adicional de core/embedder e wrapper, sem confundir jar de wrapper com modo only-script. Dependências da distribuição exigem triagem própria |
| JDK21.0.7 Ubuntu | dpkg-query confirmou jdk/jre-headless21.0.7+6~us1-0ubuntu1~24.04. Avisos anteriores eram listagem genérica, insuficiente. Consultar fonte Ubuntu por pacote/noble e CPU OpenJDK/Oracle; considerar backports Ubuntu, não usar só número upstream |
| Node22.13.1 | Linha LTS não prova patch seguro. Índice de binários e boletins oficiais pendentes; também não atende engine22. Coletor seleciona candidato publicado22>=22.22.3, sem instalar |
| npm10.9.2 | Engines permitem manter; segurança pendente. Coletar documento exato, lock público do npm e OSV de dependências não-dev do fornecedor; não ler configuração/credenciais npm locais |
| Suporte Spring/Angular | Matrizes Angular22 e Boot4.2/Java/Maven/Springdoc já reutilizadas; Angular21 LTS até2027-06,22active na captura. API Boot406 não impõe bloqueio global. Página alternativa de suporte solicitada; sem inventar prazos OSS |

CVEs Spring a concluir individualmente: CVE-2026-59273 (medium),59329(low),
59330(high),59331(high),59333(high), todos com prefixo CVE-2026-. Não há faixa
afetada/corretiva individual suficiente para7.2.0 no material disponível.
`config/SegurancaConfig.java:94` mostra resource server JWT stateless,
formLogin/httpBasic/requestCache desabilitados, CORS sem credenciais e matchers
de autorização. Essas características ajudam a examinar pré-condições, mas **não
excluem os cinco CVEs por suposição**; há matchers e módulos OAuth2 efetivamente usados.

POM de plugin que enumera JUnit/Mockito de teste não os injeta no ERP; provided
Maven não substitui o Maven instalado. Site/install/deploy não foram executados
nem fazem parte de clean verify; a cadeia Jetty do site não é Tomcat da API.
Não foi selecionado upgrade backend/plugin sem advisory aplicável demonstrado.
As pendências de segurança acima continuam abertas, em vez de serem marcadas
concluídas sem consultas. Se a análise posterior revelar outra transitiva efetiva
não coberta, será registrada como lacuna específica antes da homologação.

## 8. Única coleta complementar e execução manual

Novo arquivo: `CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py` na raiz backend.
Python padrão, HTTPS público, allowlist de hosts/redirects, sem credenciais,
.env, código da aplicação ou dados comerciais; não executa respostas, npm/Maven,
instalação, tarballs/JARs ou scripts externos. Entradas locais: coordenadas públicas
da análise de plugins e evidências recebidas, com conferência de121 hashes originais.

Cada execução efetiva cria
`target/validation/bloco-04-05a/manual/complementares-<UTC>/`, contendo
`inputs.json`, `request-summary.json`, `coverage.json` e respostas por ID/hash.
Requisições registram URL/corpo público, tipo esperado, status, validade e erro.
Sucessos são reutilizados com conferência de hash; `--retomar` cria outro diretório
e repete somente falhas, respostas inválidas ou consultas dependentes ainda ausentes.
O resumo é atualizado por requisição para permitir retomar uma interrupção.
HTTP403/429 ou falha de conectividade suspende novas chamadas ao host nessa rodada,
sem contorno. OSV/GitHub têm acompanhamento de paginação; limite ou página
Ubuntu restante permanece pendência explícita. HTML requer revisão semântica,
mesmo se transporte e formato forem válidos. Não repetir API Boot406.

Executar **somente pelo responsável, no terminal normal**, para coletar dados:

```bash
cd "$HOME/Bossa Web Solutions/workspace/backend/bws-erp"
python3 -B CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py --executar
```

Se houver falhas, usar o diretório que o comando imprimiu; exemplo estrutural
(substituir o nome entre sinais de menor/maior, sem executá-lo literalmente):

```bash
python3 -B CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py --executar \
  --retomar 'target/validation/bloco-04-05a/manual/complementares-<UTC-da-execucao>'
```

`--executar` **não foi usado pelo agente**. O modo sem essa opção só exibe o plano.
Uma consulta404/HTML incompleto não vira “sem vulnerabilidade”. O relatório de
cobertura não declara auditoria encerrada nem realm completo automaticamente.

## 9. Plano de migração proposto, condicionado à aprovação futura

1. Receber e analisar a coleta, inclusive migrações/peers dos cinco pacotes e
   CVEs/ferramentas. Fechar matriz exata e decidir implementação major Angular/TS
   e patch Node. Não atualizar backend por associação com a migração frontend.
2. Responsável preservar checkpoints, manifests/lock, scripts, documentação,
   artefatos e hashes fora da área que será substituída. Trabalhar com base revisada
   limpa para ng update; não usar allow-dirty para atravessar alterações existentes.
   Nenhum commit/tag/branch é criado pelo agente neste estudo. v0.1.0 permanece.
3. Preparar manualmente Node22 publicado que cumpra o piso, mantendo npm10.9.2
   somente se sua triagem permitir. Não se forneceu comando de atualização do SO:
   método e patch binário dependem da decisão do responsável.
4. Executar a migração oficial core+CLI+Material+ESLint na mesma atualização de
   grafo, revisando grupos `ng-update` antes. Não atualizar cada pacote Angular
   isoladamente com peers misturados. Conferir CDK, build e compiler-cli no grupo.
5. Inspecionar diff e saída das migrations: preservar construtores, standalone,
   strict, formas de dinheiro, segurança, rotas, tema e contratos. Pin TS6.0.3
   e demais versões somente se o grafo revisto confirmar os candidatos.
6. Antes de qualquer runner, adaptar exclusivamente destinos das evidências,
   conforme seção10. Depois resolver integridade/reprodutibilidade e gates.
7. Consolidar auditoria e regressão uma vez sobre o conteúdo final. Falha de peer,
   schema, budget, contrato ou segurança interrompe o avanço; não usar force,
   legacy-peer-deps, audit fix, overrides ou redução de testes.

**Roteiro condicional para a futura implementação, não liberado para executar agora.**
A sintaxe usa o comando oficial `ng update`; seus grupos/coleções ainda precisam
ser confirmados no material complementar antes de tratá-lo como lote executável:

```bash
cd "$HOME/Bossa Web Solutions/workspace/frontend/bws-erp"
npm exec -- ng update @angular/core@22.3.3 @angular/cli@22.3.1 \
  @angular/material@22.3.3 angular-eslint@22.8.0
# Somente se os grupos/peers e a migracao acima forem confirmados e aprovados:
npm install --save-dev --save-exact typescript@6.0.3
```

Depois, exigir no diff as versões exatas da matriz, sem aceitar desvios silenciosos
de build/CDK/compiler-cli nem atualizações extras. Se o esquema oficial exigir
outro agrupamento, revisar o roteiro antes, sem forçar peers. Não há comando
`npm install` geral para todas as bibliotecas:16 permanecem sem motivo para mudança.

Rollback futuro: antes de instalar, garantir cópia verificável do estado completo
conhecido, incluindo alterações hoje não commitadas. Restaurar **somente os arquivos
do lote autorizado**, por cópia validada/revisão humana; reinstalar o lock anterior
com Node/npm anteriores. Não usar git reset/clean, não apagar evidências, não mover
v0.1.0. Sem schema/contrato novo, não há rollback de banco. Voltar ao21 restaura
também as vulnerabilidades conhecidas e não torna05A homologado.

Estimativa preliminar: **3–6 dias úteis**, complexidade média/alta, após dados e
aprovação:0,5–1dia revisão/coleta;0,5–1dia migrações/manifests/configuração;
1–2dias ajustes estritamente exigidos e regressão visual/testes;1–2dias segurança,
integração e documentação. Não é prazo garantido: APIs removidas, nativos ou budget
podem ampliar trabalho e justificar novo checkpoint. Subetapas homologáveis:
matriz/segurança → migração/build dirigido → regressão final/auditoria. Nenhum
benefício do preço comercial justifica aceitar risco alto sem solução/exceção formal.

## 10. Homologação futura e proteção das evidências

Antes de executar runners, prever novo destino exclusivo
`artifacts/bloco-04-05a/migracao-angular22-<UTC>/` no frontend e
`target/validation/bloco-04-05a/migracao-angular22-<UTC>/` no backend, com subpastas
`install`, `gates`, `controlled`, `integration/{auth,commercial,stock,sales,financial,dashboard}`,
`visual`, `audit`, `bundle`, `inputs`. Esses diretórios **não foram criados agora**.

Não basta definir uma variável de ambiente inexistente. Atualmente hardcodes
precisam de adaptação futura em scripts/run-gates.mjs:4,
scripts/real-auth-integration.mjs:18, playwright.config.ts:6,
playwright.integration.config.ts:9 e playwright.dashboard.config.ts:7. Conferir
scripts/preview.mjs, scripts/run-real-integration.mjs e quaisquer snapshots de
ambiente que apontem03.06B. O coletor dependency-evidence.mjs já cria audit-UTC
em04.05A; correlacionar sua execução ao lote22, preservando comparação histórica.
Não rodar `verify` ou integração antes de remover esses destinos antigos dos runners.

Ordem dos gates após aprovação, sem executá-los nesta etapa:

1. Revisar hooks/scripts, resolução, peers, duplicatas relevantes, pré-lançamentos
   e integridade do lock. Instalação limpa com `npm ci`, lock sem variação e sem
   resolver com flags permissivas. Revisar hooks dos nativos antes da instalação.
2. `npm run typecheck`; `npm run lint`; `npm test`; `npm run build -- --stats-json`,
   com saídas/logs nos novos destinos. Manter todas as verificações estritas.
3. Medir inicial/lazy/CSS, warnings e build visual: budgets500kB/1MB inicial,
   4kB/8kB por componente permanecem. Histórico06B489,22kB inicial (margem10,78kB),
   Chart.js lazy. Não prometer ausência de aumento; qualquer warning novo exige
   investigação, sem elevar budgets nem trocar medições incomparáveis.
4. Playwright controlado completo e regressão visual responsiva claro/escuro,
   foco/contraste/diálogos/tabelas/calendário/snackbar/ícones/canvas; sem capturas
   desnecessárias, trace/HAR/tokens. Preservar identidade esmeralda e acessibilidade.
5. Integração real **das seis suítes** auth, commercial, stock, sales, financial e
   dashboard, com JAR correspondente ao backend homologado e PostgreSQL17
   descartável/sintético, cleanup finally. Não reutilizar JAR de versão diversa.
   Não consultar banco dev. Se backend ficar inalterado, distinguir homologação
   histórica437 de qualquer gate efetivamente repetido por necessidade de auditoria.
6. Auditoria npm completa e runtime, árvore resolvida e confronto individual dos29
   GHSA e novos achados. Preservar exit code e payload, separar metadados de risco.
   Revisar backend/build/toolchain conforme resultado complementar; sem alto/crítico
   aplicável sem resolução ou exceção formal humana.
7. Comparar hashes de contratos OpenAPI e migrations, manifests e inputs dos gates.
   Backend sem mudança não justifica gerar novo OpenAPI executando banco dev.

Base histórica para regressão: **335 unitários +176 controlados +23 reais=534**
frontend;437 backend,971 total. Não transformar contagem em meta artificial,
reduzir casos, ignorar suítes ou modificar expectativas financeiras/de segurança
para aprovar. Novos diagnósticos demandam correção mínima ou justificativa revisável.
Vitest4/jsdom28 e Playwright atuais só serão considerados homologados com execução
efetiva sobre o grafo22. Hoje nenhum desses gates foi executado novamente.

Critérios objetivos de aceite da futura migração:

- Matriz final com todas as versões publicadas e peers/engines suportados; nenhum
  prerelease, override arbitrário, downgrade ou lib nova sem necessidade concreta.
- Migrations oficiais identificadas/revisadas; só mudanças necessárias, sem redesign
  ou implementação de outra pendência04; Node/npm/JDK/Maven triados separadamente.
- Instalação reproduzível, todos os gates acima aprovados, sem skips/retries novos,
  budgets preservados e sem regressão visual/monetária/sessão/permissões.
- Resultado individual dos29 GHSA e risco residual registrado; alto/crítico aplicável
  resolvido ou exceção humana formal, nunca aceite automático por ser build/dev.
- Nenhuma mudança REST/schema/migrations; seis suítes reais e descarte comprovados;
  evidências antigas intactas e novas correlacionadas ao conteúdo final.

## 11. Verificações desta etapa e encerramento

Efetivamente executados: leituras estáticas, git branch/HEAD/tag/status, hashes das
121 evidências originais, comparação dos manifests/fontes com baseline, consulta
local dpkg-query dos dois pacotes OpenJDK; análise de sintaxe/plano do novo coletor
e 11 verificações locais aprovadas de sintaxe, validação, allowlist, integridade,
reaproveitamento e repetição só de falha, com fixtures temporárias removidas.
`git diff --check` passou nos dois projetos. Isso não valida Angular22
experimentalmente. Nenhuma dependência ou ferramenta foi instalada/atualizada.

Arquivos desta etapa: novo relatório de viabilidade, novo coletor complementar,
checkpoint22.4 no relatório05A e nota em IMPLEMENTATION_REPORT.md backend.
O frontend permanece exatamente no estado recebido; as três alterações nele já
existiam. Preservados manifests/lock, pom, código, OpenAPI e migrations, inclusive V1:
SHA-256 `0af1f2866d45130accc467c90ebf6602c1a758f6bf4ccec0ca9d6692726d4a2d`.

Conferência final contra baselines:147 arquivos rastreados backend, apenas README
e IMPLEMENTATION_REPORT diferentes;323 frontend, apenas os três arquivos recebidos
diferentes; nenhum arquivo ausente.682/682 evidências históricas frontend e121/121
arquivos da coleta externa preservados. Nenhuma dessas comparações é teste funcional.

Git status final backend:

```text
 M IMPLEMENTATION_REPORT.md
 M README.md
?? CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py
?? CONSULTAS_EXTERNAS_FASE_04_BLOCO_05A.py
?? RELATORIO_FASE_04_BLOCO_05A.md
?? RELATORIO_VIABILIDADE_ANGULAR_22.md
```

Git status final frontend (mesmo da entrada):

```text
 M IMPLEMENTATION_REPORT.md
 M README.md
 M scripts/dependency-evidence.mjs
```

Próximo passo: responsável executar somente a coleta complementar, disponibilizar
resultados e revisar o parecer atualizado antes de autorizar implementação major.
Riscos residuais: vulnerabilidade alta dev atual, resolução Angular22 não medida,
quebras oficiais ainda não lidas, margem pequena do bundle e cobertura de ferramentas
pendente. Nenhum commit/push/deploy ou Bloco04.1A iniciado. Aguardar análise humana.
