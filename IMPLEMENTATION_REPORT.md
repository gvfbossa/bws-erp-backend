# BWS ERP — relatório incremental da Fase 1

## Fase 06 — Bloco 05B.4A — Financeiro simplificado

UX-042 reaproveita os indicadores do dashboard e acrescenta a consulta
paginada de contas a receber, com agregação de recebimentos válidos no
banco, filtros e escopo por empresa e operador. Passaram 43 testes
direcionados e a verificação do SQL gerado no PostgreSQL 16 descartável.
A homologação HTTP em PostgreSQL 17 ficou pendente pelo bloqueio do Docker.
[Relatório do bloco](RELATORIO_FASE_06_BLOCO_05B_4A.md).

## Fase 05 — Bloco 07 — UX da homologação manual

Senha nova exige oito caracteres e as quatro classes previstas em UX-001.
Backend e frontend aplicam a mesma composição e o limite do BCrypt. O login
preserva a validação de credenciais existentes. O cadastro mostra o snackbar
de sucesso e abre o login após três segundos. A ação de Checkout ganhou
destaque no cartão do plano, com atualização secundária e aviso de
indisponibilidade. Cadastro, cobrança e plataforma receberam ícones Lucide
no seletor de tema.

Passaram 53 testes Maven direcionados e 44 testes Angular direcionados.
O OpenAPI confirmou a política nas novas senhas, e o build Angular gerou
498,53 kB iniciais. A abertura de socket de loopback foi bloqueada neste
ambiente, deixando a revisão em navegador para o host.
[Relatório do Bloco 07](RELATORIO_FASE_05_BLOCO_07.md).

## Fase 05 — Bloco 05.6 — preparação Stripe Sandbox

O harness 05.6 reaproveita o PostgreSQL 17 isolado do 05.5, acrescenta preview
HTTPS local e separa o smoke sem Stripe da futura sessão autorizada de teste.
A configuração de Stripe usa arquivo protegido externo, lido apenas na sessão
autorizada. Após o bloqueio inicial no sandbox, o operador confirmou a execução
do gate local no host. O backend obteve `BUILD SUCCESS`, o Angular gerou
`498,78 kB` iniciais, e PostgreSQL 17, bootstrap, retornos HTTPS, cookie seguro
e descarte sem remoção de volumes foram verificados. O gate não foi repetido.
O relógio de vigência foi separado dos prazos de segurança e continua em UTC
real no runtime. A rodada com Stripe e dados simulados aprovou 36 testes
direcionados, incluindo renovação, inadimplência, fronteira de 72 h,
regularização, cancelamento e recontratação. A inspeção do JAR comparou as 198
classes principais e comprovou a ausência das 90 classes de teste. A prova
de compatibilidade com Checkout e Portal reais aguarda autorização própria.
O runner opt-in passou três testes com provedor simulado e a inspeção do
JAR confirmou a ausência das 94 classes de teste compiladas. Após o
bloqueio inicial do Docker no sandbox, o operador confirmou o gate
PostgreSQL 17 no host. Passaram `PostgresCicloStripeF056IT` 1/1,
`PostgresStripeIT` 2/2 e `PostgresAssinaturasIT` 5/5, sem falhas, erros
ou ignorados. A base foi descartada sem remoção de volumes. Isso conclui
a homologação local no escopo exercitado. A rodada Stripe Sandbox fica
reservada ao responsável autorizado pela conta.
[Relatório do Bloco 05.6](RELATORIO_FASE_05_BLOCO_06.md).

## Fase 05 — Bloco 05.5 — homologação integrada local aprovada

O gate Maven offline, em cópia temporária com Java 21, passou em build limpo
com 481 testes, zero falhas, erros ou ignorados. A primeira execução teve
uma falha na fixture de prazo do webhook Stripe. O cenário agora usa relógio
fixado no instante usado na assinatura dos eventos. Os quatro testes de
`ClienteStripeTest` passaram no gate direcionado. A correção ficou no teste.

No frontend passaram typecheck, lint, 388 testes unitários e build de produção.
O operador informou `BUILD SUCCESS` no gate PostgreSQL externo `stripe`, com
Stripe simulado e sem contagens informadas. Também confirmou a aprovação de
`bash HOMOLOGAR_POSTGRES_F041A.sh integrada` com backend `BUILD SUCCESS`,
frontend de 498,78 kB iniciais e Playwright `1 passed (3.1m)`. O PostgreSQL
descartável usou a porta 32793 e foi removido sem remoção de volumes.
A jornada usou Stripe desabilitado. A homologação real em ambiente de testes
e os gates pré-comerciais seguem pendentes.
[Relatório do Bloco 05.5](RELATORIO_FASE_05_BLOCO_05.md).

## Fase 05 — Bloco 05.2 — cobrança Stripe

Foram acrescentados Checkout, Customer Portal, recepção durável de webhooks,
reconciliação no monólito e cálculo da receita recorrente contratada. A V9 é
aditiva. As rotas de cobrança usam a empresa da sessão e mantêm independente
a atividade administrativa. A recontratação é iniciada pelo ADMIN no mesmo
tenant. Gratuidades e o contrato de contagens da plataforma foram preservados.

O Bloco 05.2 está **homologado localmente em 16/12/2026**. A suíte Maven
com Java 21, Stripe Java 34.2.0 e Gson 2.14.0 aprovou **481 testes**.
O gate externo `run.CXIHexBx` aprovou **28 testes** em PostgreSQL 17.12
descartável, com Stripe simulado. Os dois gates terminaram com zero falhas,
erros ou ignorados. A homologação com a API Stripe em sandbox permanece
pendente de autorização.
[Surefire Maven](target/surefire-reports), [Surefire PostgreSQL](target/f052-external/run.CXIHexBx/build/target/surefire-reports).

A primeira execução do gate PostgreSQL aprovou 27 dos 28 testes. O único
caso com falha, em `PostgresFlywayIT`, esperava duas migrações após a V6.
O Flyway aplicou V7, V8 e V9. O teste passou a verificar essas três versões
em ordem e conservou as verificações de dados e sessões legadas.

O [relatório do Bloco 05.2](RELATORIO_FASE_05_BLOCO_02.md) registra os
contratos, as escolhas de idempotência e o bloqueio conservador de tentativas
incertas sem confirmação.

## Fase 05 — Bloco 05.1 — assinaturas e administração da plataforma

Implementadas as migrations aditivas V7–V8, a assinatura transacional no
cadastro PF/PJ, a classificação legada aprovada, as duas identidades
permanentes SUPER_ADMIN e a elegibilidade em login, Bearer e refresh.
As APIs incluem autorização curta de cobrança, consultas de assinatura,
gestão VIP idempotente, indicadores e auditoria transacional. A expiração
bloqueia acesso no prazo e é registrada pelo monólito. As contas SUPER_ADMIN
ficam restritas às operações de plataforma e à consulta da própria identidade.

Compilação concluída e 357 testes isolados com zero falhas, erros ou
ignorados. Em 16/12/2026, o gate externo `run.Td4jbWk3` em PostgreSQL
17.12 executou **26 testes de integração em quatro suítes**, com **zero
falhas, erros ou ignorados**. O Bloco 05.1 está homologado no escopo
exercitado. [Relatório do Bloco 05.1](RELATORIO_FASE_05_BLOCO_01.md#homologação-externa-postgresql).


## Fase 04 — Bloco 04.4A — cadastro público e recuperação de senha

O complemento cadastral V6 inclui CPF e telefone do responsável, endereço
único e dados empresariais condicionais. PF e PJ criam o mesmo tipo de
tenant pendente com o primeiro ADMIN. CPF e CNPJ normalizados são únicos no
PostgreSQL. A validação inclui o CNPJ alfanumérico conforme a Receita Federal.
Os novos campos são nulos no legado, e usuários secundários continuam
dispensados de CPF e telefone. O plano único aprovado de R$ 9,90 mensais
foi documentado. Cobrança e ativação continuam reservadas à integração futura.

A V6 preserva V1–V5. Foram aprovados 98 testes direcionados offline sob
E05A-DEV-01, incluindo o OpenAPI, sem falhas, erros ou ignorados.
Em 15/12/2026, a homologação externa em PostgreSQL 17.12 aprovou
**38 testes de integração em cinco suítes**, com zero falhas, erros e
testes ignorados. A execução `run.vxZcJB3V` cobriu cadastro PF e PJ,
concorrência cadastral, recuperação de senha, sessões, isolamento
multiempresa, bootstrap e migrações até a V6.
[Relatório 04.4A](RELATORIO_FASE_04_BLOCO_04A.md#homologação-externa-postgresql--15122026).

### Implementação inicial do bloco — V5

Cadastro de empresa pendente de ativação e primeiro ADMIN em uma transação,
com BCrypt e unicidade global do email normalizado. A V5 aplica o novo estado
somente ao cadastro público e cria o armazenamento do digest de recuperação,
preservando V1–V4. A redefinição valida o token sob lock do titular e consome
o token, troca a senha e revoga as sessões no mesmo commit.

A solicitação pública mantém `202` genérico e usa processamento assíncrono
local limitado, sem fila. SMTP com STARTTLS por configuração de ambiente, via
Angus Mail 2.0.5 gerenciado pelo BOM e disponível em cache. Build e testes
offline com isolamento de E05A-DEV-01. Os 415 testes isolados do build limpo
passaram sem falhas, erros ou ignorados. A primeira tentativa de executar o
gate PostgreSQL parou no Docker do sandbox, antes de iniciar o banco. Os
ajustes posteriores nas expectativas de schema foram compilados na execução
interrompida. O resultado externo consolidado consta no
[relatório 04.4A](RELATORIO_FASE_04_BLOCO_04A.md).

## Fase 04 — Bloco 04.2A — SaaS multiempresa

A autorização vigente define 04.2A como a implementação do backend multiempresa.
O Bloco 00 registra a proposta histórica de recuperação de operações. A V3
atribui o legado monoempresa integralmente à empresa inicial e conserva a
identidade e os dados originais. O principal passa a carregar a empresa
verificada pela sessão persistida. Os DTOs e JWT mantêm o formato anterior.
A unicidade de SKU e as chaves de idempotência incluem a empresa. O email
normalizado continua globalmente único. O bootstrap cria a empresa inicial
e o primeiro ADMIN sob lock advisory e transação.

Validação offline no isolamento de desenvolvimento de E05A-DEV-01.
313 testes direcionados e 392 isolados no build limpo, sem falhas, erros
ou ignorados. O gate local com duas empresas teve quatro erros de
inicialização por indisponibilidade do Docker, antes dos casos SQL.
Na homologação externa informada pelo responsável, 75 de 76 testes passaram,
com uma falha e zero erros ou ignorados. A fixture de refresh agora usa uma
geração livre na sessão de destino para exercitar a FK multiempresa e exigir
`23503`. A reexecução permanece pendente. Comando e detalhes no
[relatório 04.2A](RELATORIO_FASE_04_BLOCO_02A.md).

## Fase 04 — Bloco 04.1A — encerrado no escopo homologado

### Encerramento técnico — homologação PostgreSQL concluída

Em 15/12/2026, conferidos o log target/f041a-checks/postgres-session-external.log e
TEST-br.com.bossawebsolutions.bwserp.integration.PostgresSessionIT.xml no target
isolado. Execução manual encerrada às 14:04:16 UTC: **12 testes, zero falhas, erros
ou ignorados; BUILD SUCCESS**, PostgreSQL 17.12 real, migrations V1/V2 aplicadas em
banco vazio. XML confirma 12 casos individuais; duração de 15,619 s (17,044 s no build).

Os 390 testes isolados já aprovados não foram repetidos. Metadados locais registram
loopback, container não privilegiado, sem binds do host, tmpfs de 256 MiB e limites de
768 MiB/1 CPU/128 processos; encerramento do container confirmado pelo responsável e
conexão ativa local ausente. Maven mantido offline/isolado, sem socket Docker,
.env ou segredos reais; banco de desenvolvimento não utilizado.

**Bloco 04.1A encerrado no escopo técnico homologado.** A pendência específica dos 12
SQL foi superada; os estados pendentes abaixo são históricos. Mantidos o histórico
das tentativas e a ausência de conclusão sobre a causa interna do primeiro timeout.
Continuam pendentes integração frontend, retenção operacional e gates SEC-PRE-01–05
do 04.5A, além dos demais limites de operação/lançamento documentados. E05A-DEV-01
permanece restrita ao desenvolvimento: este encerramento não libera publicação
comercial nem certifica universalmente logs/produção.

Nesta consolidação foram editados somente este documento e o relatório04.1A.
Sem nova execução de testes ou auditorias e sem alterações de código; sem commit,
push, deploy ou início de outro bloco. Evidências e parecer final no RELATORIO_FASE_04_BLOCO_01A.md.

### Histórico — investigação de startup e pendência então existente

Em15/12/2026, após timeout do start manual, investigação limitada a15min (início
13:47:49 UTC). Diagnose executado pelo agente: snap-confine barra CLI e o socket
retorna PermissionError. Causa interna da falha PostgreSQL não confirmada, sem
acesso efetivo a logs do host. Não presumir correção ou homologação por hipótese.

Corrigidos erros ocultados pelo script e limpeza após remoção automática. Próxima
tentativa simplificada usa entrypoint padrão, sem usuário/rootfs/capabilities
customizados; preserva imagem local sem pull, container exclusivo não privilegiado,
nenhum bind do host, dados tmpfs limitados e loopback. Maven continua isolado,
offline, sem socket/.env/HOME real e seleciona somente PostgresSessionIT. A próxima
tentativa requer terminal com Docker; comandos com limpeza exclusiva e registro
de resultado estão no relatório04.1A. Nenhum mecanismo novo de infraestrutura.

bash -n e diff --check passaram; produção/pom inalterados desde o checkpoint.
Nenhum teste executado nesta investigação;390 isolados não repetidos,12 SQL ainda
pendentes. Por decisão atual do responsável, pendência bloqueante para publicação
comercial, **não para continuidade do desenvolvimento**. Sem auditoria adicional,
commit, push, deploy ou início de outro bloco. Registro anterior preservado abaixo.

### Histórico — preparação da homologação PostgreSQL externa

Autorizada execução exclusiva dos12 casos PostgresSessionIT, sem repetir os390
isolados já aprovados. Docker/imagens locais confirmados pelo responsável; o CLI
nesta sessão falha no snap-confine (cap_dac_override ausente). Não alterar permissões
nem expor daemon ao Maven. Preparado suporte externo opcional, mantendo Testcontainers
como padrão, e HOMOLOGAR_POSTGRES_F041A.sh para start/test/stop de container novo
exclusivo, PostgreSQL17.12 local (--pull=never), storage tmpfs e porta loopback.

O suporte externo valida identificação exclusiva, banco/usuário sintéticos,
PostgreSQL17 e schema vazio antes do Flyway; recusa URL arbitrária. O Maven recebe
somente arquivo de conexão sintética no isolamento existente, sem HOME real/.env/
socket Docker. Script validado com bash -n e fontes de teste compilados offline;
nenhum teste executado nesta retomada e zero arquivos de produção/pom alterados.
Aguardar execução manual do subcomando start pelo responsável antes do gate dos12.
Homologação ainda pendente; resultados e procedimento no relatório04.1A. Sem commit,
push, deploy, auditoria adicional ou próximo bloco.

### Histórico — entrega inicial e primeiro gate bloqueado

Em 15/12/2026, autorização específica para renovação segura de sessão. Baseline
limpo `a0e901b`, que já versiona o aceite/encerramento técnico com ressalvas do
04.5A, seção 22.7. Mantida E05A-DEV-01; sem reauditoria, upgrades ou novas dependências.

Implementados JWT de 900s com sid obrigatório, sessão PostgreSQL com inatividade
de 8h/teto de 24h, refresh de 256 bits persistido somente por SHA-256, rotação
atômica e histórico para detecção de reutilização. Refresh/logout-all em transação
REQUIRES_NEW com noRollbackFor da falha esperada de autenticação, preservando
revogação por replay antes do401. Locks usuário → sessão e revogação administrativa
na própria edição, sem recuperar sessões após reativação. A atividade Bearer válida
é registrada sob lock; isso serializa acessos do mesmo usuário. Preservadas as
transações comerciais e as regras do último ADMIN.

V2 aditiva, V1 íntegra. Login/me preservam seus schemas de resposta, com novo
requisito de sessão/CSRF; refresh/logout/logout-all e bootstrap GET /auth/csrf
fecham o fluxo aprovado. Bootstrap adicional é necessário para obter antiforgery
pré-login sem criar HttpSession: double-submit assinado, nonce, expiração e vínculo
ao refresh; cookies HttpOnly, Secure por padrão, SameSite=Strict, Path=/, sem Domain.
Secure=false é restrito a origens HTTP de loopback. Allowlist exata também em mesma
origem; CORS credentials restrito às cinco rotas de cookie. Matchers normalizados
impedem bypass por segmentos codificados. OpenAPI e especificações afetadas atualizados.

Validação final: clean verify offline com **390 testes isolados, zero falhas,
erros ou ignorados**, incluindo empacotamento de desenvolvimento. Evidências no
RELATORIO_FASE_04_BLOCO_01A.md. O gate PostgreSQL foi tentado: 12 erros de
inicialização, nenhum ignorado, por Docker indisponível no processo isolado;
nenhum cenário SQL executou. Não confundir compilação dos ITs com homologação.
O Maven executou offline com cache existente, ambiente limpo e filesystem reduzido;
na configuração final, settings sintéticos, HOME vazio, sem .env, repositório Git,
credenciais do usuário ou socket de daemon montados. Nenhuma aquisição/instalação,
servidor externo, container/volume ou infraestrutura existente alterada. Não foram
atestados controles de rede/quotas para aquisição de entradas externas.

**Homologação bloqueada pelo gate PostgreSQL17 real**, a executar em ambiente
compatível com22.7. Frontend segue fora do escopo e precisará integrar o novo
contrato antes de usar esta versão. Histórico de refresh sem expurgo automático;
requisições já autorizadas podem concluir. SEC-PRE do04.5A permanece vigente.
Sem commit, push, deploy, liberação comercial ou próximo bloco.

## Fase 04 — Bloco 05A — checkpoint bloqueado em 14/12/2026

Análise da coleta consultas-20261214T200609.363777Z concluída localmente:
115 respostas200 e uma406 pontual; cinco hashes de inputs correspondentes.
OSV177 sem correspondências;12 consultas GitHub Maven vazias. Zero achados
nessas coordenadas não certifica as bibliotecas internas dos plugins ou JDK.
POMs e descritores locais identificaram86 coordenadas adicionais de build
conhecidas ainda não consultadas. Não foram declaradas vulneráveis por isso.

CLI/build21.2.33 publicados mantêm pacote21.5.1 e beasties0.4.1, portanto não
foram selecionados como correção. As correções publicadas tar8.0.2,
minimatch11.0.8,glob14.0.6 e css-what8.1.0 não cabem nos ranges atuais dos
pais Angular21. Proposta: lote corretivo compatível vazio; manter baseline e
decidir upstream, estudo major ou exceção formal, sem homologar o alto pendente.
HTTP406 não bloqueou a análise; nenhuma data OSS Boot foi inventada.
Tabela completa/pendências na seção22.3 do relatório05A. Sem instalação,
manifests/lock alterados, testes funcionais, rede do agente ou início de04.1A.

Retomada com coleta externa manual: npm audit completo/runtime recebidos e
validados,18dev(1alto/17moderados)/0runtime; comparação integral idêntica aos
JSONs03.06B,29GHSA distintos(21altos/8moderados). POM efetivo manual consistente
com o modelo atual,14dependências diretas,9plugins/32gerenciados. JUnit4 apenas
gerenciado não foi confundido com JUnit6.1.3 da árvore instalada.
Sem rede do agente, versões alteradas ou suítes funcionais nesta retomada.
Criado CONSULTAS_EXTERNAS_FASE_04_BLOCO_05A.py, somente metadados, com execução
externa por ação explícita do responsável; sintaxe/plano local verificados.
Detalhes, faixas, estratégia e comando consolidado na seção22.2 do relatório05A.
Estado vigente: aguardando os resultados manuais complementares, não homologado.

Baseline confirmado: master/8f983ab, tag histórica v0.1.0 em6e860e5;
frontend master/6c1f79f, ambos inicialmente limpos. OpenAPI eV1 preservados.
Maven offline dependency:tree e dependency:list concluíram;163 dependências,
106 compile/11runtime/46test. effective-pom não foi gerado: plugin Help3.5.2
ausente do cache. Não foi feito download para contornar o bloqueio de rede.

Auditoria npm real falhou com ENOTFOUND registry.npmjs.org, sem relatório válido.
Conforme instrução explícita, etapas dependentes de rede foram interrompidas.
Nenhuma dependência foi alterada. Coletor frontend preparado para novo diretório
por execução em artifacts/bloco-04-05a, sem sobrescrever03.06B; sintaxe e quatro
probes isolados aprovados, sem nova consulta de rede nesses probes.

Backend de aplicação, pom/Wrapper, contratos e migrations inalterados; sem build
limpo, testes funcionais ou containers nesta tentativa.437/534/971 continuam
históricos. Bloco não homologado: auditorias antes/depois, correções justificadas
e gates aplicáveis pendentes. Relatório consolidado:
[RELATORIO_FASE_04_BLOCO_05A.md](RELATORIO_FASE_04_BLOCO_05A.md).
Não iniciar04.1A. Sem commit/push/deploy ou outra pendência implementada.

Retomada em 14/12/2026, 19:41:42 UTC: a sonda inicial no ambiente de execução
falhou ao resolver registry.npmjs.org, gaierror -2 / Name or service not known.
Etapas dependentes de rede interrompidas conforme pedido. Checkpoint e evidências
preservados, sem repetir inventários ou executar auditorias, downloads e gates.
Registro completo na seção 22.1 do relatório05A. Bloco continua não homologado;
nenhuma versão alterada, sem início de04.1A, commit, push ou deploy.

## Refatoração de packages aprovada — concluída

Autorizada a reorganização plana por responsabilidade, sem subpackages por
contexto. A aprovação substitui a proposta de subpackages funcionais da análise.
Escopo: enums individuais, exceções sem conceitos HTTP no domínio, projeção
SaldoProjection, DTOs fora dos serviços e testes/documentação correspondentes.
Nenhuma Fase 2 autorizada. Snapshot de fontes/documentos/OpenAPI guardado em
`/tmp/bwserp-packaging-before-ky3rzodf` para comparação local.
Gate inicial: `./mvnw -o -B clean verify`, log
`/tmp/bwserp-packaging-baseline.log`: BUILD SUCCESS; 52 testes, sem falhas.
Etapa 1: movimentação para camadas planas, oito enums individuais, extração dos
records de serviços e SaldoProjection; testes reorganizados por responsabilidade.
Uma criação de diretório da projeção foi corrigida durante a movimentação.
Gate `./mvnw -o -B clean test`, `/tmp/bwserp-packaging-stage1b.log`:
BUILD SUCCESS; 52 testes, 0 falhas, 0 erros, 0 ignorados.
Etapa 2: RegraException recebe TipoFalha de negócio, sem status
HTTP. Autenticação e limite de login têm exceções de aplicação próprias;
Erros, em web.exception, traduz essas falhas para os status originais.
Gate `/tmp/bwserp-packaging-stage2.log`: BUILD SUCCESS; 52 testes aprovados.
OpenAPI antes/depois comparado como JSON: nenhuma diferença semântica.
Etapa 3: adicionados sete cenários parametrizados de tradução HTTP e um cenário
de conversão de projeção/paginação; casos existentes de segurança, paginação
e valores realocados para suas responsabilidades. Gate clean test em
`/tmp/bwserp-packaging-stage3.log`: BUILD SUCCESS; 60 testes, sem falhas,
erros ou ignorados. Corpos/mapeamentos das oito entidades e Registro,
pom.xml e application.yml comparados ao snapshot e preservados.
Etapa final: adaptadores de erro dos filtros movidos de config para
web.exception.ErrosSeguranca, que implementa apenas contratos nativos do Spring
Security. Documentação oficial consolidada em AGENTS.md, ARCHITECTURE.md e
README.md; relatório dedicado em PACKAGING_REFACTORING_REPORT.md.

Gate final: `./mvnw -o -B clean verify`, log
`/tmp/bwserp-packaging-final.log`: **BUILD SUCCESS; 60 testes, 0 falhas,
0 erros, 0 ignorados**, duração 10,054 s, 27/11/2026 às 13:48:33 -03:00.
JAR Boot e OpenAPI gerados em target/. Os 52 casos originais foram preservados;
oito cenários de regressão foram acrescentados. Resultado final: 65 arquivos
principais em 16 packages (incluindo raiz), 14 arquivos de teste.

Auditoria final: nenhum package funcional antigo ou package vazio em src;
domínio sem referências a application/web/config ou classes HTTP; oito enums
originais preservam suas constantes. OpenAPI comparado semanticamente ao
snapshot: idêntico, 19 rotas/25 operações. Corpos/mapeamentos JPA das oito
entidades e Registro, anotações transacionais dos serviços, pom.xml e
application.yml preservados. Nenhuma dependência adicionada. Encerrado o
escopo autorizado, sem iniciar banco, migrations, infraestrutura ou frontend.

## Estado da entrega inicial — Fase 1 concluída

Backend implementado e gate final aprovado. **BUILD SUCCESS: 52 testes,
0 falhas, 0 erros, 0 ignorados; JAR Spring Boot empacotado.**
Execução encerrada no limite da Fase 1. Não iniciar a Fase 2 sem nova
autorização explícita. Isso não declara o MVP integral homologado.

## Ajuste solicitado — raiz Maven em bws-erp (concluído)

Por solicitação explícita do usuário após a Fase 1, o conteúdo de
`bwserp-backend/` foi movido para a raiz deste workspace, `bws-erp/`, que já
fica em `workspace/backend/`. A orientação anterior de usar uma subpasta é
substituída somente quanto à localização. Não há autorização de nova fase.
Verificação prévia não encontrou conflitos entre os nomes dos arquivos na
origem e no destino. Foram movidos todos os nove itens, inclusive arquivos
ocultos e target; 207 arquivos foram conferidos por SHA-256 e permissões antes
das alterações documentais/build. A pasta antiga foi removida com rmdir após
ficar vazia. A configuração existente da IDE foi preservada.
Packages/imports e coordenadas Maven não precisaram mudar: permanecem
br.com.bossawebsolutions.bwserp e artifactId bwserp-backend. Fontes, testes,
scripts e configuração de aplicação foram mantidos sem alteração de conteúdo.
README, AGENTS, PHASE_1_BACKEND, PROMPT e ARCHITECTURE tiveram somente suas
referências de localização ajustadas para evitar recriação da subpasta.

Validação na nova raiz: `./mvnw -o -B clean verify`, log
`/tmp/bwserp-root-move-verify.log`. **BUILD SUCCESS; 52 testes, 0 falhas,
0 erros, 0 ignorados**, em 27/11/2026 às 13:30:53 -03:00 (9,896 s).
JAR, OpenAPI e relatórios regenerados em `target/` na raiz.

Referências à subpasta nos comandos históricos abaixo descrevem as execuções
originais; novos comandos e artefatos passam a ser relativos à raiz.

## Escopo e ponto de retomada

Revisão documental posterior: criado `PACKAGING_ANALYSIS.md` como registro
histórico da análise e dos acoplamentos. A análise foi aprovada com ajustes:
camadas planas, sem subpackages funcionais, enums individuais e domínio sem
HTTP. A execução autorizada e seus gates estão registrados no início deste
relatório e em PACKAGING_REFACTORING_REPORT.md.

Somente backend na raiz `bws-erp/`. Leitura integral realizada: PROMPT, AGENTS,
PHASE_1_BACKEND, REQUIREMENTS, ARCHITECTURE, BUSINESS_RULES, DATA_MODEL,
API_CONTRACT, ACCEPTANCE_CRITERIA, IMPLEMENTATION_PLAN e FRONTEND.
Documentos originais preservados na entrega inicial; referências de estrutura
alinhadas ao ajuste solicitado. O repositório pai tem trabalho preexistente
em outros projetos; nenhum deles será alterado.

## Etapas 1 e 2 — estrutura, core, cadastros e estoque

Ambiente observado: Java 21.0.7 e Maven 3.8.7. Backend inexistente na inspeção.
Planejamento: core/segurança/cadastros; estoque; comercial/financeiro;
dashboard/API; revisão e testes isolados. Compilar e testar a cada etapa.

Implementados Maven Wrapper 3.3.4/Maven 3.9.11, Java 21, Boot 3.5.16,
MapStruct 1.6.3, Springdoc 2.10.1 e dependências da arquitetura. As versões
foram resolvidas pelo Maven. Configuração externa, ddl-auto=validate,
Flyway habilitado sem migrations, sem tentativa de inicialização integral.
Springdoc compatível: https://springdoc.org/v2/faq.html

Core: DTOs explícitos, erros seguros ProblemDetail, BCrypt custo 12, JWT HS256
de 15 minutos com emissor/audiência e segredo Base64 de ao menos 32 bytes,
consulta do usuário ativo/perfil em cada autenticação, CORS allowlist e limite
local de 10 tentativas/IP/minuto (mapa limitado). Sem registro público.
Usuários: email normalizado, auditoria, proteção do último admin com lock.
Catálogo e clientes: CRUD sem exclusão física, paginação e filtros.
Estoque: lotes, entrada, ajuste, perda, movimentos e saldo físico/vendável.
Bloqueio de produtos por UUID antes dos lotes por UUID; FEFO aplicado após
os locks, validade local revalidada, saldo não negativo e versionamento.

Validação real: primeira compilação encontrou incompatibilidade de assinatura
de ProblemDetail, corrigida. Tentativa offline seguinte compilou, mas não
executou testes porque dependências do Surefire ainda não estavam no cache.
Após download autorizado, comando em bwserp-backend:
`./mvnw -B test > /tmp/bwserp-stage1.log 2>&1`.
Resultado: **BUILD SUCCESS; 14 testes, 0 falhas, 0 erros, 0 ignorados**.
São testes unitários com mocks, não provas de concorrência/rollback em banco.

## Etapa 3 — comercial e financeiro

Entidades, DTOs, repositories, serviços e rotas implementados. Comercial
coordena transação explícita com TransactionTemplate: operador bloqueado,
consulta de idempotência, cliente, locks/FEFO, cálculo de total/snapshots,
validação do pagamento inicial, persistência de itens, baixa e recebimento.
Pagamento/estorno/cancelamento bloqueiam a venda e verificam propriedade.
Violação da chave única é tratada fora da transação revertida, com nova
transação para recuperar o resultado persistido e comparar o payload.
Estorno e cancelamento preservam autor, instante, motivo e histórico.
Cancelamento repetido não devolve estoque novamente.

Revisão corrigiu ordem de persistência: planejar a alocação sob locks,
persistir itens antes dos movimentos que referenciam seus IDs e aplicar baixa
na mesma transação. Consultas escalares identificam produto antes do lock
sem carregar saldo antigo no contexto JPA. IDs atribuídos usam Persistable
para persistência explícita de registros novos, sem merge desnecessário.

Gate: `./bwserp-backend/mvnw -o -B -f bwserp-backend/pom.xml test`,
log `/tmp/bwserp-stage3-fixed.log`: **BUILD SUCCESS; 30 testes,
0 falhas, 0 erros, 0 ignorados**. Uma tentativa restrita anterior falhou
porque o Mockito inline não conseguiu anexar agente à JVM. A repetição
autorizada fora do sandbox passou; depois o mock maker de subclasses foi
configurado somente em testes (nenhum mock final é necessário), e o mesmo
gate passou também no sandbox. Nenhum teste foi desabilitado.

## Etapa 4 — dashboard, HTTP e revisão

Dashboard implementado: períodos locais inclusivos convertidos para UTC,
receita e custo histórico por data de venda, recebimentos por data própria,
saldo atual sem filtro de período e lucro bruto; escopo do vendedor aplicado.
Alertas de estoque baixo/vencido/a vencer em páginas de 20 com totais.
Snapshot transacional de leitura REPEATABLE_READ no serviço de dashboard.
Testes MVC com segurança real/JWT e serviços simulados, e validação de
metadados/JPQL sem conexão implementados. Gate intermediário em
`/tmp/bwserp-stage4d.log`: **44 testes aprovados**. A revisão do OpenAPI
gerado encontrou colisão de nomes entre records Criar/View de módulos
distintos; corrigido com nomes únicos de schemas e verificações explícitas dos
contratos de produto/venda/pagamento/dashboard. O teste grava o documento real
em `bwserp-backend/target/openapi.json`.

Gate seguinte, `/tmp/bwserp-stage4e.log`: **BUILD SUCCESS; 45 testes,
0 falhas, 0 erros, 0 ignorados**. Inclui fluxo entre serviços reais com
repositories simulados: dois lotes/custos, entrada total 100, venda 20,
recebimento 50 de 120, saldo 70, perda 2, alteração de preço preservando
snapshot, estorno e cancelamento repetido com saldo final 98.

Serviços internos de locks/alocação/baixa/recebimentos agora exigem transação
existente (MANDATORY). Mockito usa agente no início da JVM; a configuração de
mock maker de subclasses foi removida. Revisões também ajustaram saldo a
receber de venda cancelada para zero, limites monetários e códigos seguros
para rota inexistente e método inválido.

README backend escrito com comandos, configuração, contratos concretos,
limitações, plano de backup/restore para fase futura e pendências.
Cobertura adicional de cadastros, limites monetários/paginação e resposta
HTTP 429 concluída. Uma ambiguidade de overload no teste de ausência de
delete foi corrigida com tipo explícito. Falhas intermediárias de sintaxe
nos testes HTTP/configuração OpenAPI também foram corrigidas antes do gate.

## Gate final e evidências da entrega inicial (antes da movimentação)

1. Na raiz: `./bwserp-backend/mvnw -o -B -f bwserp-backend/pom.xml clean verify`
   (log `/tmp/bwserp-final-verify.log`). Compilação e **52 testes aprovados**;
   empacotamento Boot bloqueado por duas dependências de plugin ausentes
   do cache offline. Não se declarou build aprovado nessa tentativa.
2. Em `bwserp-backend/`:
   `./mvnw -B clean verify > /tmp/bwserp-final-verify-online.log 2>&1`.
   Download autorizado de dependências Maven, seguido de **BUILD SUCCESS**
   em 27/11/2026 às 13:25:08 -03:00, duração 10,899 s.
   **52 testes executados, 0 falhas, 0 erros, 0 ignorados.**

| Classe | Testes |
|---|---:|
| AuthServiceTest | 4 |
| UsuarioServiceTest | 4 |
| CadastrosTest | 5 |
| EstoqueServiceTest | 7 |
| VendaServiceTest | 11 |
| RecebimentosServiceTest | 5 |
| DashboardServiceTest | 2 |
| FluxoIsoladoTest | 1 |
| SegurancaMvcTest | 12 |
| MapeamentoTest | 1 |

Artefatos locais:

- `target/bwserp-backend-0.1.0-SNAPSHOT.jar`, executável Boot.
- `target/openapi.json`, gerado dos contratos reais em teste MVC.
- `target/surefire-reports/`, resultados XML/texto.
- `README.md`, execução, env, API e limitações.

O Wrapper fixa Maven 3.9.11 e checksum SHA-256 da distribuição.
Nenhuma nova dependência funcional fora da arquitetura foi adicionada.
Nenhuma inicialização integral, conexão/DDL em banco, migration, frontend,
Docker, push, deploy ou alteração de infraestrutura foi realizada.

## Decisões e divergências

- A Fase 1 prevalece sobre os critérios globais: sem banco físico, migrations,
  H2, Testcontainers, frontend, Docker, deploy ou push. Inicialização integral,
  constraints efetivas, rollback e concorrência reais aguardam a Fase 2.
- Bootstrap com persistência é explicitamente uma tarefa da Fase 2 no plano;
  não criar usuário padrão ou seed nesta fase.
- Perecibilidade fica imutável após criação para impedir que lotes existentes
  sem validade se tornem perecíveis; nova classificação exige outro produto.
- Financeiro não depende de comercial. Rotas de pagamentos ficam no controller
  de vendas; comercial coordena estoque e recebimentos na mesma transação.
- Idempotência de vendas é por usuário; a de pagamentos é por venda e operador.
  Chaves aceitam até 100 caracteres ASCII documentados. Duplicatas de produto
  são agrupadas; preços divergentes no mesmo produto são rejeitados.
- Referências escalares entre agregados evitam ciclos; migrations futuras
  deverão criar FKs de venda→usuário/cliente, item→lote/produto,
  pagamento→venda/usuário e movimento→item/usuário. JPA declara relações
  internas lote→produto, movimento→lote e venda→itens.
- Estorno administrativo de pagamento anônimo é permitido para viabilizar o
  cancelamento exigido pelas regras. A exigência de cliente para prazo é
  aplicada na criação da venda; após correção administrativa, venda anônima
  pode ficar pendente até ser cancelada. Não bloquear o fluxo de correção.
- A paginação de alertas no dashboard retorna as primeiras 20 ocorrências e
  os totais; listas completas podem ser consultadas nas rotas de estoque.
- A documentação oficial consultada informa que 3.5.16 é o último patch OSS
  da linha 3.5, cujo suporte OSS terminou. Preservar a linha 3.5 solicitada e
  registrar esta divergência com a exigência de versão suportada; não migrar
  silenciosamente para 4.x. Versões e resultados de build registrados acima.
  Fonte: https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/

## Validação executada

Gates e resultados reais registrados acima. Testes unitários usam mocks;
MVC usa filtros/JWT reais com serviços simulados; o fluxo entre serviços
usa repositories e gerenciador transacional simulados. O teste de mapeamento
compila metadados/JPQL com provedor que lança erro se conexão for solicitada.
Ele não executa SQL, DDL ou validação de schema. Nenhum teste usa H2.

## Pendências

Nenhuma falha bloqueante de compilação/teste isolado permanece. A decisão sobre
suporte da linha Boot 3.5 está registrada como divergência antes da homologação.

Para a retomada, aguardar autorização da Fase 2 e então implementar migrations
PostgreSQL 17 para todas as entidades, FKs, checks (saldos/quantidades/valores),
índices e unicidades. Implementar bootstrap sem senha padrão, inicializar com
ddl-auto=validate e validar queries/locks contra PostgreSQL real.

Testes de integração pendentes, não dispensados: duas vendas concorrentes de
8 com saldo 10 (uma confirma e saldo 2); operações de estoque concorrentes;
último admin sob concorrência; corrida de idempotência em venda/pagamento;
rollback integral de estoque/venda/pagamento; excesso de recebimento concorrente;
estorno/cancelamento concorrentes; FKs, precisão e constraints; migrations em
base vazia e reinício sem perda; backup/restore. Frontend e E2E pertencem às
fases posteriores. Sem credenciais reais ou dados reais nesta entrega.

## Auditoria técnica de 07/12/2026 — sem correções

Auditoria solicitada concluída em [AUDITORIA_BACKEND.md](AUDITORIA_BACKEND.md),
com leitura direta dos 65 fontes principais e 14 fontes de testes. Build
`./mvnw -o -B -ntp clean verify`: BUILD SUCCESS, 60 testes, zero falhas, erros
ou ignorados; log `/tmp/bwserp-auditoria-verify.log`, término 12:11:41 -03:00.
Probes temporários isolados documentados no relatório confirmaram desvios de
coerção de quantidade, recebimento parcial anônimo pós-estorno e tratamento
HTTP, além de risco de validação JWT sem expiração. A decisão anterior permite
pendência anônima após estorno para cancelamento, mas não justifica aceitar
novo recebimento parcial sem cliente (AUD-002). A ausência do banco continua
planejada para a Fase 2. Nenhum fonte/contrato foi alterado, nenhuma correção
foi implementada e nenhuma fase posterior foi iniciada. Aguardar aprovação.

## Correções autorizadas — Bloco 1 da auditoria

Escopo exclusivo AUD-001/002/003/004/007/008/009/010, conforme solicitação
posterior à auditoria. Evidências incrementais em
[RELATORIO_CORRECOES_BLOCO_01.md](RELATORIO_CORRECOES_BLOCO_01.md).
Referência limpa: 60 testes aprovados, log `/tmp/bwserp-bloco01-baseline.log`.
Gates por grupo: 76 e 86 testes aprovados; regressões HTTP/JWT e demais testes
isolados: 118 aprovados, zero falhas/erros/ignorados no gate corrigido.

Decisões: rejeitar JSON float para inteiros sem alterar BigDecimal; propagar
informação de cliente da venda bloqueada ao recebimento MANDATORY; tratar
repetições antes de validar um novo lançamento. Novo parcial anônimo retorna
409 antes de save; estorno, cancelamento e quitação integral preservados.
JWT exige exp futuro, com relógio injetado e limites temporais determinísticos.
Erros 415/406 preservam cabeçalhos e ficam sem corpo se Accept não admitir
ProblemDetail; faixa específica q=0 prevalece sobre wildcard. Desafio Bearer
em 401 e Allow em 405. Mocks de contexto por tipo, dependências por construtor.
AGENTS, ARCHITECTURE, BUSINESS_RULES, API_CONTRACT e README alinhados.

Não foram tratados os demais apontamentos, nem atualizadas dependências/Boot.
Entidades, repositories, JPQL, schema, locks e infraestrutura preservados.
Gate final: `./mvnw -o -B -ntp clean verify`, log
`/tmp/bwserp-bloco01-final.log`: BUILD SUCCESS, **119 testes, zero falhas, erros
ou ignorados**, duração 10,713 s, término 07/12/2026 12:34:19 -03:00.
JAR executável e OpenAPI regenerados. Comparação integral contra a referência:
19 paths/25 operações preservados; somente 93 diferenças intencionais
(required, respostas/cabeçalhos HTTP e descrição de recebimento), discriminadas
no relatório. Nenhuma regressão contratual restante. Os oito apontamentos estão
RESOLVIDOS no escopo isolado autorizado; SQL, locks/rollback reais e cenários
dos demais blocos permanecem pendentes. Encerrado o Bloco 1, sem iniciar Bloco 2.

### Revalidação após repetição da solicitação — 07/12/2026

Documentos obrigatórios relidos e correções existentes conferidas. Referência
desta retomada: 119 testes aprovados, log
`/tmp/bwserp-bloco01-revalidacao-baseline.log`. Gate final exigido novamente
executado: `./mvnw -o -B -ntp clean verify`, BUILD SUCCESS, **119 testes, zero
falhas, erros ou ignorados**, duração 11,970 s, término 13:59:17 -03:00; log
`/tmp/bwserp-bloco01-revalidacao-final.log`. OpenAPI idêntico ao início da
retomada e somente as 93 diferenças intencionais em relação à referência
pré-correções. Fontes, configuração e dependências preservados; somente os
relatórios foram atualizados. Os oito apontamentos permanecem RESOLVIDOS no
escopo isolado da Fase 1. Nenhuma correção adicional ou fase posterior iniciada.

## Correções autorizadas — Bloco 2 da auditoria

Somente AUD-005 e AUD-006. Documentos obrigatórios lidos; referência limpa com
119 testes aprovados, `/tmp/bwserp-bloco02-baseline.log`. Progresso e evidências
em [RELATORIO_CORRECOES_BLOCO_02.md](RELATORIO_CORRECOES_BLOCO_02.md).

AUD-005: projeção TotalRecebidoProjection e query agrupada por venda, status
RECEBIDO e IDs da página. Conversão no serviço financeiro, listagem sem histórico
por venda. Validações que só necessitam do total também usam agregação, mantendo
histórico para respostas de detalhe. EAGERs de estoque avaliados e preservados,
sem benefício SQL demonstrado nesta fase. Gate inicial: 127 testes aprovados.

AUD-006: @Version apenas em Cliente, version exigida no PATCH e exposta no
ClienteView. Comparação antes de alterar e flush antes do mapper. Version
ausente/inválida retorna 400; desatualizada 409; exceções de concorrência Spring
ou OptimisticLockException traduzidas para 409 seguro no adapter web.
Gate AUD-006: 156 testes aprovados; gate conjunto posterior: 157 aprovados,
zero falhas, erros ou ignorados. SQL, incrementos/locks/rollback efetivos e
concorrência real continuam pendentes da Fase 2. Nenhuma migration ou alteração
de dependência/Boot.

Gate final: `./mvnw -o -B -ntp clean verify`, BUILD SUCCESS, **157 testes,
zero falhas, erros ou ignorados**, 11,506 s, término 07/12/2026 14:19:46 -03:00.
Log `/tmp/bwserp-bloco02-final.log`. OpenAPI mantém 19 paths/25 operações;
comparação integral encontrou somente quatro adições intencionais nos schemas
ClienteEditar/ClienteView (version e required). Nenhuma regressão contratual
restante identificada. AUD-005 e AUD-006 RESOLVIDOS quanto à implementação
isolada; homologação SQL/concorrência/rollback continua PENDENTE na Fase 2.
Fontes finais: 66 principais e 18 classes de teste; 38 casos acrescentados.
Encerrado o Bloco 2; aguardar novas instruções, sem iniciar Bloco 3.

## Correções autorizadas — Bloco 3 da auditoria

Escopo AUD-012 e AUD-013; referência limpa de 157 testes aprovados. Relatório
incremental em [RELATORIO_CORRECOES_BLOCO_03.md](RELATORIO_CORRECOES_BLOCO_03.md).
AUD-012: um único ERROR SLF4J por exceção inesperada, correlacionado ao
ProblemDetail 500 por eventId UUID, com classe técnica e operação confiável.
Sem Throwable, mensagens/causas/stack trace ou dados de requisição/identidade.
Sem MDC ou dependências novas; erros esperados continuam sem log interno.

AUD-013: revisão/formatação de todos os fontes Java de produção/testes;
imports limpos, declarações separadas e chaves. Campos privados nas oito
entidades e Registro, construtores protegidos para JPA e operações de domínio
para atualizações, saldo, composição de itens, cancelamento e estorno. IDs,
versões, snapshots e auditoria sem setters públicos. Coleção de itens não
modificável; MapStruct usa getters. Autorização, ordem de locks, transações e
idempotência mantidas nos serviços. Fixtures reais, reflexão restrita a estados
normalmente hidratados pelo ORM. Decisão: não adotar Lombok, novas interfaces
ou ferramentas no build; formatador usado apenas temporariamente em /tmp.

Gates intermediários aprovados: 161 testes após diagnóstico e após cada grupo
de entidades; 176 após novas regressões e revisão final. Metadados JPA e
annotations dos repositories/JPQL iguais aos originais; proxies das oito
entidades leem UUID sem SQL. OpenAPI: somente 25 adições eventId em respostas
500, mantendo 19 caminhos e 25 operações. Especificações e AGENTS atualizados.
Homologação com PostgreSQL permanece na Fase 2.
AUD-011, dependências/Boot, migrations, infraestrutura e demais blocos não
foram implementados.

Gate limpo final: `./mvnw -o -B -ntp clean verify`, BUILD SUCCESS, **177 testes,
zero falhas, erros ou ignorados**, 11,762 s, término 07/12/2026 14:59:46 -03:00;
log `/tmp/bwserp-bloco03-final.log`. Cinco regressões de diagnóstico e 15 de
encapsulamento acrescentadas; as 18 suítes originais mantêm suas contagens.
Artefatos finais novamente comparados: JPA/JPQL/locks/transações/enums
equivalentes; OpenAPI com somente as 25 adições eventId previstas. Pom idêntico.
AUD-012 e AUD-013 **RESOLVIDOS** no escopo isolado; PostgreSQL/dirty checking/
cascatas/callbacks e garantias concorrentes reais continuam pendentes de
homologação. 66 fontes principais e 21 de teste/fixture. Bloco 3 encerrado;
aguardar novas instruções, sem iniciar Bloco 4.

## Correções autorizadas — Bloco 4 da auditoria

Escopo exclusivo AUD-011. Documentos obrigatórios lidos; build inicial offline
aprovado com 177 testes (11,166 s, 17:42:18 -03:00). Snapshot e evidências em
[RELATORIO_CORRECOES_BLOCO_04.md](RELATORIO_CORRECOES_BLOCO_04.md).
API oficial de suporte, requisitos, guias de migração, BOMs e matriz Springdoc
confirmaram a viabilidade: Boot 4.2.0 suportado OSS até 31/12/2027, com Java 21
mantido. Isso substitui a divergência histórica de manter Boot 3.5 sem OSS.

Parent/BOM atualizado e starters MVC/resource-server/Flyway/testes modularizados;
Springdoc 3.2.1, MapStruct 1.6.3 preservado, sem overrides de dependências
gerenciadas. Jackson 3.1.8/JsonMapper, sem ponte 2. Imports de WebMvcTest e API
JsonNode adaptados. Configuração de erro migrada para spring.web.error; probes
explicitamente false; fail-on-null-for-primitives false mantém a validação
anterior. Trailing tokens inválidos recebem 400 antes do serviço. Segurança,
JWT, regras, encapsulamento, locks, transações e idempotência preservados.

Gate após migração: 177 testes; gate de regressões: 188 aprovados, zero falhas/
erros/ignorados (12,011 s, 17:59:13 -03:00). Onze casos adicionais: defaults JSON,
precisão/nomes/nulos, datas/enums, extensões ProblemDetail, propriedades de
sigilo/health, quantidades nulas/omissas, trailing tokens, ausência de sessão e
BCrypt real. OpenAPI idêntico; atributos anteriores de JPA/JPQL/locks/transações
iguais, com somente defaults novos neutros da API Persistence 3.2.

Árvore Maven 125 → 150 JARs, sem conflitos mediados/pre-releases. Consulta OSV
para 150 coordenadas + processador MapStruct retornou sem advisories; controle
positivo reconheceu oito registros. Não é certificação de ausência de CVEs.
Plugins/JDK/SO/reachability não cobertos. Builds limpos online e offline concluídos, conforme registro final abaixo. Nada da Fase 2,
infraestrutura, migrations, frontend, commits/push/deploy ou reauditoria geral.

A conferência identificou createQuery(String) depreciado no Session do Hibernate
7. MapeamentoTest passou à variante tipada, sem alterar JPQL; gate focado e
novo clean verify completo aprovados. Gate final: `./mvnw -o -B -ntp clean verify`,
**BUILD SUCCESS, 188 testes, zero falhas, erros ou ignorados**, 12,798 s; término
07/12/2026 18:10:50 -03:00, `/tmp/bwserp-bloco04-final.log`. Todos os 177 casos
anteriores mantidos; 11 acrescentados. OpenAPI final idêntico e atributos
anteriores de JPA/JPQL/locks/transações/enums preservados; apenas 244 defaults
neutros novos da API Persistence 3.2. Artefatos em target/validation/bloco04.
AUD-011 **RESOLVIDO** no escopo autorizado. Validator 9.1 tem suporte limitado
no projeto de origem e foi mantido conforme BOM compatível, sem override;
acompanhar próximos patches. PostgreSQL/SQL/concorrência/rollback reais não
homologados. Execução encerrada; aguardar instruções, sem reauditoria ou Fase 2.

## Correções finais autorizadas — reauditoria da Fase 1

Escopo exclusivo REAUD-001/002/003; documentos obrigatórios/especificações
relidos. REAUDITORIA_FINAL_BACKEND.md preservado como histórico. Evidências
incrementais em [RELATORIO_CORRECOES_REAUDITORIA.md](RELATORIO_CORRECOES_REAUDITORIA.md).
Referência `./mvnw -o -B -ntp clean verify`: BUILD SUCCESS, 188 testes,
zero falhas/erros/ignorados, 14,633 s, término 18:53:35 -03:00.
Snapshot `/tmp/bwserp-reauditoria-fixes-before-5voj949c`.

Contraexemplos reproduzidos antes das alterações: NPE com subject ausente/vazio,
enum/booleano numérico aceito no binding e mensagem bruta JDBC capturada.
REAUD-001: subject UUID canônico obrigatório no decoder/converter; catch
restrito a AutenticacaoException da consulta de usuário. Serviço de usuários
real com repository simulado verifica inexistente/inativo/perfil atual;
decoder/filtros reais preservam 401/ProblemDetail/Bearer. Gate: 206 aprovados.

REAUD-002: customizer nativo Jackson 3 sem desserializador próprio; desabilita
coerção escalar e ordinais, rejeita números/booleanos em textos e vazios não
textuais/datas numéricas. Null/PATCH/texto vazio válidos preservados. Gate:
349 testes aprovados; regressões adicionais incluem o ordinal 1 do contraexemplo.

REAUD-003: hibernate.jdbc.log.errors/warnings=false, categoria específica de
warnings OFF para falhas em clearWarnings e driver org.postgresql OFF para
logs brutos/URL. Demais logs Hibernate/batch/aplicação e eventId mantidos.
Helper/batch reais com JDBC simulado, falhas de warnings e parse de URL pelo
driver real aprovados. Gate: 355 testes; zero falhas/erros/ignorados, 14,269 s,
término 19:07:16 -03:00; /tmp/bwserp-reauditoria-fixes-jdbc-03.log.

Sem mudança de Java/Boot/pom/entidades/regras/transações/locks/idempotência.
Gate final `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS, 363 testes,
zero falhas/erros/ignorados**, 15,045 s; término 07/12/2026 19:09:17 -03:00;
/tmp/bwserp-reauditoria-fixes-final.log. 188 → 363 (+175); as 21 suítes
anteriores preservadas, duas novas (23 no total). OpenAPI idêntico antes/depois,
inclusive SHA-256: 19 caminhos/25 operações. Os três apontamentos estão
RESOLVIDOS no escopo isolado; evidências e limites no relatório final.
PostgreSQL e cadeia integral de logging com constraints reais continuam
obrigatórios na Fase 2/F2-28, sem certificação de sigilo integral agora.

Encerramento destas correções finais: Fase 1 concluída no escopo autorizado;
aguardar novas instruções. Não foi iniciada a Fase 2 nem outra auditoria geral.

## Fase 2 — Bloco 2.1: modelagem física e migrations PostgreSQL

Autorização explícita posterior ao encerramento da Fase 1. O escopo desta
execução é exclusivamente criar/revisar a migration inicial PostgreSQL 17 e
ajustar mapeamentos JPA estritamente necessários; não iniciar o Bloco 2.2.
AGENTS.md, ARCHITECTURE.md, BUSINESS_RULES.md, API_CONTRACT.md,
IMPLEMENTATION_REPORT.md, DATA_MODEL.md, IMPLEMENTATION_PLAN.md,
ACCEPTANCE_CRITERIA.md e os relatórios de auditoria/correções foram lidos.

### Referência e inspeção

Build de referência `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS, 363
testes, 0 falhas/erros/ignorados**, 15,110 s. OpenAPI de referência SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
Inspeção direta das oito entidades, `Registro`, enums persistidos, repositories,
JPQL, specifications e serviços confirmou colunas/tipos e escopos de uso.

### Modelo e implementação

Criada `src/main/resources/db/migration/V1__modelo_fisico_inicial.sql` com as
oito tabelas na ordem de dependência, PKs UUID, colunas de auditoria, FKs
RESTRICT, unicidades, checks e índices. Tipos: UUID, timestamptz(6) para
`Instant`, date para validade/fabricação, varchar para enums, numeric(19,2),
integer e bigint de versões. Nenhum seed, usuário, senha ou credencial.

As FKs compostas garantem coerência de produto/lote no item e item/lote no
movimento. Checks incluem não negatividade de saldo/versões/custos, quantidades
e preços, enums, datas, sinais dos movimentos e coerência dos campos de
cancelamento/estorno. Unicidades seguem código efetivo: email/SKU canônicos,
lote por produto+código, venda por usuário+chave e pagamento por venda+usuário+
chave. `Pagamento.chaveIdempotencia` e `payloadHash` passaram a NOT NULL no JPA,
pois todos os fluxos observados os preenchem e NULL não participa da unicidade
no PostgreSQL.

Índices redundantes simples foram removidos/substituídos por chaves/índices
compostos compatíveis com lock/listagem/ordenação/agregação observados. A
efetividade de todos os índices continua pendente de EXPLAIN ANALYZE (F2-27).
Não foi alterado nenhum contrato REST; OpenAPI posterior ainda será comparado.

### Limites e gates

`./mvnw -o -B -ntp -Dtest=MapeamentoTest test`: **BUILD SUCCESS, 1 teste**, sem
conexão ou DDL; compilou metadados Hibernate/JPQL depois dos ajustes de versão,
chaves candidatas e índices. Esse teste não executa nem analisa a migration SQL.
Migration ainda não executada; sintaxe no servidor, Flyway, `ddl-auto=validate`,
constraints/FKs, SQL, rollback e concorrência com PostgreSQL continuam pendentes.

### Consolidação final — Bloco 2.1

O mapeamento de movimentações também foi alinhado à paginação existente
(`createdAt DESC, id`) com índices `(lote_id, created_at, id)` e
`(created_at, id)`. A migration contém 8 tabelas, 28 FKs, 35 checks e 31 índices
explícitos. As FKs compostas ligam produto↔lote↔item e item↔movimento; todas as
FKs são indexadas diretamente ou por prefixo composto. Checks monetários
rejeitam `NaN`; não foram criados triggers ou procedures.

Gate final executado: `./mvnw -o -B -ntp clean verify` — **BUILD SUCCESS, 363
testes, zero falhas, erros ou ignorados**, 15,197 s. OpenAPI preservado, 19
caminhos/25 operações, hash idêntico ao baseline:
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`.
Migration incluída no classpath do build. Nenhum teste foi removido ou alterado.

Status: Bloco 2.1 implementado estaticamente; **não homologado em PostgreSQL**.
`ddl-auto=validate`, execução Flyway, constraints/índices/SQL e cenários da
matriz F2-01–29 seguem pendentes de ambiente PostgreSQL 17. Bloco 2.2 não
iniciado; execução encerrada aguardando nova instrução.

## Fase 2 — Bloco 2.2: PostgreSQL local e bootstrap

Autorização explícita posterior ao Bloco 2.1. Compose local dedicado ao projeto
`bwserp`, somente PostgreSQL 17.12 (`postgres:17`), database `bwserp`, bind
127.0.0.1:5433, container `bwserp-postgres`, volume persistente
`bwserp-postgres-data`, healthcheck `pg_isready`. A inspeção prévia confirmou
que os nomes/porta estavam livres; imagem oficial foi baixada. Nenhum recurso
de outro projeto foi acessado ou alterado. O container final foi parado sem
apagar o volume; ver `RELATORIO_FASE_02_BLOCO_02.md` para comando/estado.

Foi criado `.env` local com valores exclusivamente sintéticos, modo 0600 e
ignorado pelo Git existente. `.env.example` documenta nomes e porta/URL sem
credenciais. README e instruções agora registram inicialização e encerramento.
Hikari tem limites de pool/timeout explícitos; datasource/JWT/CORS seguem
externalizados. Flyway enabled e clean-disabled; Hibernate validate, OSIV false,
UTC, Jackson estrito, logging JDBC e health seguro preservados.

`BootstrapAdminRunner` usa construtor e chama serviço transacional após
Flyway/JPA. `BootstrapAdminService` adquire `pg_advisory_xact_lock`, verifica
ADMIN ativo, valida o DTO e limite 72 bytes UTF-8, normaliza email, BCrypt e
recusa email ocupado sem substituir usuários. Sem ADMIN e configuração inválida
falha com mensagem fixa. `created_by/updated_by` do primeiro usuário ficam NULL,
coerente com `Registro` e FK autorreferente. Sem endpoint REST ou senha padrão.

PostgreSQL 17.12 aplicou V1 na primeira inicialização: Flyway validou 1
migration/aplicou versão 1; Hibernate 7.4.15.Final subiu com `ddl-auto=validate`.
No reinício, Flyway validou e declarou schema atualizado, EntityManagerFactory
inicializou e processo HTTP subiu novamente. Metadata real conferida contra
migration/entidades: 8 tabelas/100 colunas, tipos/nullability e timestamps
compatíveis, PK 8, FK 28 RESTRICT (incluindo duas compostas), UNIQUE 7, CHECK 35,
31 índices explícitos; dinheiro numeric(19,2), instante timestamptz(6), datas
date, enum textual e versão bigint. Não se alterou V1 e não há linhas comerciais.

Cinco testes unitários do bootstrap e cinco testes reais `PostgresBootstrapIT`
passaram separadamente. A suíte de integração provou duas inicializações
concorrentes sem ADMIN (só uma conta criada), persistência/BCrypt/no-op,
Flyway/schema, health, login JWT, `/auth/me`, OpenAPI admin e 401/Bearer anônimo.
Smoke no processo reiniciado repetiu essas rotas. Varredura em memória dos logs
contra os segredos sintéticos e hash armazenado não encontrou correspondências;
isso não substitui F2-28 com exceções JDBC/constraints reais.

Gates desta execução: baseline clean verify **363/363**; final clean verify
isolado **368/368**, sem falhas/erros/ignorados; integração PostgreSQL separada
**5/5**, sem falhas/erros/ignorados. OpenAPI idêntico ao baseline, SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`, 19 paths/
25 operações. Sem mudança de REST, `pom.xml` ou V1. F2-01 executado neste
ambiente; F2-02 validado quanto à aplicação/reinício (drift não ensaiado); F2-05
validado, inclusive concorrência do bootstrap; F2-28 permanece parcial e
obrigatório. Ver `RELATORIO_FASE_02_BLOCO_02.md` para evidências e limites.

Arquivos de produção adicionados: `BootstrapAdminService.java`,
`BootstrapAdminRunner.java`; `UsuarioRepository` adiciona busca de ADMIN ativo.
Teste unitário `BootstrapAdminServiceTest`, integração separada
`PostgresBootstrapIT`, `compose.yaml` e configuração `.env.example`/Hikari.
Especificações atualizadas: AGENTS, ARCHITECTURE, DATA_MODEL, BUSINESS_RULES,
API_CONTRACT, ACCEPTANCE_CRITERIA, IMPLEMENTATION_PLAN e README. Nenhum fonte de
outro projeto, dependência, API, migration, entidade comercial ou OpenAPI foi
alterado. Backup/restore, constraints inválidas e demais fluxos F2-03–29 seguem
nos próximos blocos; não avançar automaticamente ao Bloco 2.3.

## Fase 2 — Bloco 2.3A: integridade física e persistência JPA

Escopo autorizado: validações de F2-02–09 em bancos PostgreSQL 17 descartáveis;
não iniciar 2.3B. `PostgresIntegrationTestSupport` usa Testcontainers, porta
dinâmica, tmpfs e dados/credenciais sintéticos. Ryuk remove os recursos ao sair
da JVM. Testes de drift criam databases independentes e os apagam em `finally`;
V1 não é editada. Sem Docker, a suíte falha em vez de ignorar os testes.

Novos testes `PostgresConstraintsIT`, `PostgresFlywayIT` e
`PostgresJpaPersistenceIT` somam 13 cenários; os cinco cenários de
`PostgresBootstrapIT` foram preservados e isolados da conexão de desenvolvimento.
Cobertura real: todas as 28 FKs e exclusões restritas; NOT NULL/UNIQUE/CHECK,
normalização, NaN, overflow numeric, datas, estados e sinais; rollback de escrita
quando constraint falha; migration vazia, reinício, checksum drift, coluna
ausente, Hibernate `validate`, callbacks, `Persistable`, dirty checking, versão,
rollback, hidratação das oito entidades e proxy lazy, DTO sem OSIV, cascade de
itens e preservação do histórico/saldo após cancelamento.

SQLStates observados: 23502, 23505, 23514, 22003 e 23503. Gate isolado final
`./mvnw -o -B -ntp clean verify`: **368/368**, zero falhas/erros/ignorados.
Gate PostgreSQL separado `./mvnw -o -B -ntp -Dtest='Postgres*IT' test`:
**18/18**, zero falhas/erros/ignorados. Referência de 368 testes isolados
preservada. OpenAPI antes/depois idêntico, SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`, 19 paths
e 25 operações. Sem alterações em código de produção, contratos, mapeamentos
JPA ou migration.

No Bloco 2.3A, a coordenada antiga `org.testcontainers:postgresql:1.20.4` foi
mantida por falta de resolução da coordenada incorreta `postgresql:2.0.5` à
época. No Bloco 2.3B, a investigação confirmou a coordenada da linha 2.x
`org.testcontainers:testcontainers-postgresql:2.0.5`, gerenciada pelo BOM
Spring Boot 4.2.0. Core e módulo estão alinhados; imports atualizados e 18
testes anteriores aprovados após a mudança.

Após os gates, Docker não mostrou containers Testcontainers remanescentes. O
container de desenvolvimento `bwserp-postgres` seguiu parado e o volume
`bwserp-postgres-data` permaneceu presente. A suíte não montou esse volume nem
conectou ao banco dev. V1 continuou inalterada. Concorrência avançada, contenda
de locks, integridade/rollback de todos os fluxos, F2-28 integral e desempenho
seguem para próximos blocos. Relatório detalhado: `RELATORIO_FASE_02_BLOCO_03A.md`.

## Fase 2 — Bloco 2.3B: concorrência, locks e idempotência PostgreSQL

Executado exclusivamente o recorte F2-10 a F2-19 com PostgreSQL 17.12
descartável via Testcontainers. Adicionado `PostgresConcurrencyIT` com 23
cenários, usando serviços/proxies reais, transações, conexões e threads
independentes, timeouts, propagação de erros e confirmação de contenção em
`pg_stat_activity`. A classe passou três vezes em processos independentes
(69/69 execuções).

Gates finais: `./mvnw -o -B -ntp clean verify` passou 368/368 testes isolados;
`./mvnw -o -B -ntp -Dtest='Postgres*IT' test` passou 41/41 testes PostgreSQL
(18 anteriores + 23 novos). Ambos sem falhas, erros ou ignorados. Os relatórios
Surefire finais totalizam 409 testes entre os dois gates.

F2-10 a F2-12 e F2-14 a F2-19 foram cobertos nos cenários descritos no relatório
do bloco; F2-13 permanece parcialmente coberto. A corrida de quitação anônima
integral após estorno também foi adicionada. Foi corrigida em
`UsuarioService.editar` a ausência de revalidação do estado/perfil ADMIN depois
do lock ordenado de todos os usuários; a corrida de desativação cruzada
comprova rejeição de operador já inativo. Colisões UNIQUE controladas também
confirmam rollback e recuperação em nova transação sem duplicar vendas, baixa
ou pagamentos.

OpenAPI manteve 19 caminhos, 25 operações e SHA-256
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`; nenhum
contrato, schema, migration ou mapeamento JPA foi alterado. O volume
`bwserp-postgres-data` continuou listado, sem montagem, conexão ou alteração.
Nenhum container Testcontainers permaneceu após os gates. Limites da cobertura
e pendências F2-13 estão em `RELATORIO_FASE_02_BLOCO_03B.md`; não avançar
automaticamente ao Bloco 2.3C.

## Fase 2 — Bloco 2.3C (concluído no escopo exercitado)

Foram adicionados testes PostgreSQL descartáveis para lacunas funcionais de
F2-13, concorrência HTTP otimista de Cliente e idempotência isolada por venda,
além de rollback real, consultas/paginação, agregações financeiras e round-trip
monetário/temporal. Os gates finais passaram 368 testes isolados e 58 testes
PostgreSQL, 426 testes no total, sem falhas, erros ou ignorados. Os novos casos
usam serviços e proxies reais; triggers criados pelo teste simulam falhas no banco e
são removidos após cada cenário. Nenhum fonte de produção, contrato REST, schema
ou migration foi alterado. Três processos independentes passaram os 32 testes
concorrentes (96/96). Evidências detalhadas em
`RELATORIO_FASE_02_BLOCO_03C.md`.

## Fase 2 — Bloco 2.4: homologação final de persistência

Escopo: F2-23, F2-24, F2-27, F2-28 e F2-29, somente com PostgreSQL 17.12
descartável. Os gates iniciais passaram (368 isolados e 58 IT). A listagem de
vendas foi medida com 3 SQL para páginas de 1, 20 e 100 registros e 1 SQL para
página vazia. A medição separa setup/autenticação. Em estoque, foi reproduzido
N+1: 20 lotes custavam 22 SQL; `@EntityGraph` específico nas queries paginadas
de lotes e movimentações reduziu ambas a 2 SQL para páginas de 1/20/100, sem
mudar contratos ou cardinalidade JPA. Correções e limites estão em
`RELATORIO_FASE_02_BLOCO_04.md`.

Também foram executados `EXPLAIN (ANALYZE, BUFFERS)` com massa sintética de até
10.000 vendas, HTTP/autenticação real, captura de um erro inesperado com
`eventId` e ensaio `pg_dump`/`pg_restore` 17.12 em databases independentes.
F2-29 foi concluído no ensaio sintético, sem definir RTO/RPO. F2-28 permanece
parcial: captura não isolou todos os loggers nem cada tipo de violação real.
F2-27 permanece parcial para fins de decisão operacional, pois os planos locais
não substituem distribuição e carga de produção. V1 e dependências foram
preservadas. OpenAPI permanece sem mudanças.

### Retomada do Bloco 2.4 — 09/12/2026 (em execução)

Encontrado trabalho preexistente de 2.4; preservado antes de editar, snapshot
`/tmp/bwserp-f24-resume-before-1tapizfh`. Gates iniciais atuais: 368 isolados e
63 PostgreSQL aprovados, zero falhas/erros/skips; os 426 originais permanecem,
incluindo snapshots finais de 2.3C. A restrição do Docker no sandbox exigiu
repetição autorizada. OpenAPI inicial mantém o hash histórico. Complementação
restrita a F2-23/24/27/28/29, sem nova auditoria geral ou avanço de fase.

### Encerramento da homologação complementar do Bloco 2.4 — 09/12/2026

Gates finais offline: 368 testes isolados (16.912 s) e 69 PostgreSQL
(53.168 s), 437 distintos, zero falhas/erros/ignorados. Os 426 de
referência e cinco casos já existentes de 2.4 preservados; seis acrescentados.
Produção, dependências, V1 e OpenAPI byte a byte preservados na retomada.
N+1 contraprova isolada: 3/22/102 contra graph 2/2/2; saldos/alertas e FEFO
medidos. Planos: 46 consultas × 3 repetições × 3 escalas até 50 mil vendas;
31 índices avaliados individualmente e mantidos. HTTP/JDBC/batch/pool/bootstrap
e logging por canais validados em falhas reais, sem alegação de sigilo universal.
Política de logs PostgreSQL explícita só no container efêmero; default pode
expor statement. Produção requer configuração operacional própria.
Backup/restore 17.12 comparou todo conteúdo/schema/histórico e permitiu nova
venda/pagamento: 43114 bytes, 88/70 ms, sem garantia RTO/RPO.
Correções de teste documentadas: cast equivalente reescrito pelo pg_dump e
fixture da contraprova contaminada por linhas de outras classes; gates refeitos.
Relatório vigente: RELATORIO_FASE_02_BLOCO_04.md, seção Consolidação final.
F2-23/24/27/28/29 concluídos no escopo sintético delimitado; parecer favorável
a encerrar Fase 2 técnica. Pendências de produção permanecem operacionais.
Fase 3 depende de autorização explícita; não iniciada.

Conferência final: nenhum dos sete pares PostgreSQL/Ryuk desta retomada
permaneceu. Um Testcontainers parado criado às 18:13 (antes desta execução)
foi identificado apenas por metadados e preservado. Nenhum dump sintético
restante; desenvolvimento exited e volume intacto. Manifesto final comprova
14 modificados (somente documentos e testes), 2 criados, 0 removidos e produção
byte a byte igual. 63 métodos IT anteriores mantidos; 437 testes aprovados.

## Fase 04 / Bloco05A — estudo Angular22, 14/12/2026

Estudo autorizado, implementação não autorizada. Criado
RELATORIO_VIABILIDADE_ANGULAR_22.md e acrescentado checkpoint22.4 ao relatório05A,
preservando os anteriores. Matriz candidata22.3.3 core/Material/CDK,
22.3.1 CLI/build,22.8.0 angular-eslint,TS6.0.3 exige patch Node22>=22.22.3;
sem motivo demonstrado para alterar as outras16 diretas. Mudanças de API/migrações,
cinco publicações Angular e segurança complementar ainda requerem evidências.
Parecer: INCONCLUSIVA POR FALTA DE EVIDÊNCIAS para liberar implementação.

Criado CONSULTAS_COMPLEMENTARES_FASE_04_BLOCO_05A.py para execução manual pública,
sem instalação e com retomada somente de falhas. Não executado com rede no sandbox.
As86 coordenadas adicionais e cinco CVEs Spring foram delimitados, não declarados
seguros; ferramentas/binários e fechamento de realm seguem pendentes.29GHSA
conhecidos permanecem; potencial da cadeia22 não equivale a nova auditoria aprovada.
Sem mudanças funcionais/manifests/lock/pom/migrations/contratos, frontend intocado
nesta retomada; checkpoints recebidos preservados. Apenas verificação estática,
hashes e probes locais do coletor;437/534/971 históricos. Bloco05A não homologado;
aguardar resultados/análise e aprovação, sem commit/push/deploy ou04.1A.

## Fase04 / Bloco05A — redirecionamento estratégico, 14/12/2026

Decisão humana: manter Angular21/arquitetura, adiar22 para backlog e não ampliar
seu estudo. Checkpoint22.5 do relatório05A substitui o encaminhamento vigente,
preservando todos os relatórios anteriores. Coletor complementar remove consultas
exclusivas22/TS6 e piso Node da migração; mantém somente triagem pública de segurança
pendente, com reaproveitamento por hash. Versão anterior preservada em checkpoint
manual específico. Nenhuma nova evidência externa foi recebida ou consultada aqui.

Exposição estática confirma parser CSS no build, distingue metadados CLI de extração
tar/instalador npm e separa tooling de dados comerciais em runtime. Alto continua;
exceção E05A-DEV-01 proposta com prazo/escopo/isolamento, **não aprovada**, sem
autorizar lançamento ou aceitar riscos desconhecidos. Cinco CVEs Spring,86novas
coordenadas e patch/toolchain dependem da coleta manual. Classificadas operações
impedidas, requisitos comerciais e backlog; sem paralisação global inferida para
análise/edição estática.05A ainda não homologado; aguardar resultados e aprovação.
Sem mudanças de dependências/código/contratos/migrations/frontend, sem suites
funcionais, rede, instalação, commit/push/deploy ou início de outro bloco.

## Fase04 / Bloco05A — conclusão da coleta complementar

Checkpoint22.6 do relatório05A:242requisições,5falhas analisadas (3POMs válidos
sem namespace rejeitados pelo coletor;2lacunas Ubuntu não impedem desenvolvimento).
Cinco CVEs Spring fora das faixas de7.2.0 e sem recursos afetados no ERP.
Quatro GHSA de plugins e58 do npm separados do runtime; crítico tar do npm
aplicável à extração maliciosa Linux, crítico cross-spawn específico Windows.
E05A-DEV-01 revista proposta, não aprovada. Parecer favorável a encerramento
com ressalvas após aceite explícito/controles; correção imediata da aplicação não
demonstrada, contenção de aquisições/extração necessária e gates comerciais mantidos.
Angular21 preservado. Sem alterações funcionais/dependências/coletores, sem rede,
testes funcionais, commit/push/deploy ou04.1A. Aguardar decisão humana.

## Fase04 / Bloco04.5A/05A — encerramento técnico aprovado com ressalvas

Em14/12/2026, o responsável aprovou expressamente o encerramento técnico e a
E05A-DEV-01 revista na22.6, incluindo riscos do frontend, plugins Maven e npm,
somente para desenvolvimento controlado. Registro vigente: relatório05A,22.7.
Prazo30dias do aceite (revisão-limite13/01/2027), ou primeiro build de lançamento
ou mudança relevante do risco, o que ocorrer primeiro; sem renovação automática.
Não há aprovação comercial, aceite de novos riscos ou autorização para04.1A.

Confirmados nesta etapa: somente edição dos dois documentos backend; sem instalação,
extração, execução funcional ou acesso a dados/segredos; Angular21/arquitetura/
dependências/código/frontend preservados. Loopback é configuração anteriormente
documentada, sem verificação de bind agora. Isolamento completo, quotas e ausência
de privilégios/segredos para futuros processos **não estão comprovados**. Permanecem
restringidas aquisição/resolução/extração externa e processamento de novas entradas
sem suas contenções; build/teste rotineiro exige contexto revisado e confirmado,
sem instalações implícitas. Nenhum controle foi implementado ou presumido.

Backlog obrigatório pré-lançamento SEC-PRE-01–05: patch Java21/fornecedor, segurança
Node/npm, plugins conforme uso real, integridade/empacotamento/auditoria da entrega
e suporte/decisão comercial dos riscos residuais. Angular22 fica no backlog futuro;
manter21 e arquitetura, sem novos estudos ou upgrades por novidade. Histórico e
evidências preservados. Sem novas auditorias/rede/testes funcionais, commit/push/
deploy ou outro bloco. Aguardar autorização específica para trabalho posterior.

## Fase 04 — Bloco 04.3A — robustez das operações comerciais

A V4 acrescenta o registro multiempresa de intenções e os nomes históricos dos
operadores. A preparação explícita e o POST direto usam o mesmo registro
imutável. Um rollback preserva a preparação para recuperação posterior. O
snapshot do resultado e os efeitos de venda, recebimento, cancelamento,
estorno ou estoque compartilham uma transação. A conclusão serializa pela mesma
linha de usuário já usada nos fluxos comerciais. Os locks de venda, produto e
lote mantêm a ordem existente.

A API requer chave nas escritas de estoque, cancelamento e estorno, e preço
esperado em cada item de venda. O replay resolve o resultado antes da checagem
do preço atual. O modo de recuperação compatível de vendas e recebimentos
legados preserva os hashes originais e usa o preço gravado nos itens quando
o hash antigo foi calculado com o catálogo. A V4 conserva como nulos os nomes
históricos indisponíveis. O resultado comercial persistido e a leitura do
recurso atual têm endpoints próprios. O frontend fica para adaptação ao
contrato atualizado.

O build limpo offline aprovou 394 testes isolados. O responsável concluiu e
aprovou a homologação da V4 em PostgreSQL 17.12 real. Os relatórios Surefire
da execução externa `run.czIFO1Mm` registram 80 testes de integração em
9 suítes, com zero falhas, erros ou ignorados.
[Relatório do Bloco 04.3A](RELATORIO_FASE_04_BLOCO_03A.md).

A política de retenção das operações, incluindo expiração, descarte de
payload e tratamento de rejeições terminais, permanece obrigatória antes
do lançamento. Os demais gates pré-comerciais, incluindo SEC-PRE-01–05 do
Bloco 04.5A, também permanecem obrigatórios.
[Pendências de segurança pré-lançamento](RELATORIO_FASE_04_BLOCO_05A.md#2272-backlog-obrigatório-de-segurança-pré-lançamento).

## Fase 05 — Bloco 08B — Backend da contratação integrada

O checkout hospedado e o Elements compartilham reserva, idempotência,
Customer e reconciliação. A V10 fixa o modo da tentativa e atribui
`HOSPEDADO` ao legado. O retorno HTTPS de Elements usa a configuração
`BWSERP_STRIPE_URL_ELEMENTS`. Valores ausentes mantêm esse modo indisponível.

A credencial de contratação reaproveita a tabela `sessao` para herdar as
revogações de senha, perfil, atividade e saída. Um digest distingue a
finalidade, impede seu uso como Bearer e associa o cookie ao fluxo, usuário
e empresa. O consumo sob lock e a emissão normal de sessão ocorrem na
mesma transação. A primeira cobertura pode avançar a geração da assinatura
sem invalidar a troca final. Na recuperação após perda da resposta, o
frontend pode usar o refresh normal e confirmar a identidade por `/auth/me`.
O pagamento recusado e o desafio adicional são resultados do SDK para a
interface. O ERP fornece a tentativa aberta, a resolução pendente e a
confirmação de cobertura.

O build limpo direcionado aprovou 330 testes isolados. A V10 foi exercitada
em SQL no PostgreSQL 16.8 monousuário, com upgrade sintético da V9. O gate
PostgreSQL 17 com Testcontainers parou na inicialização por falta de acesso
ao Docker. A validação de recorrência em Elements segue pendente até a
homologação externa. [Relatório do Bloco 08B](RELATORIO_FASE_05_BLOCO_08B.md)

## Fase 05 — Bloco 08D — Preparação da homologação integrada

O harness 05.6 agora prepara o retorno HTTPS e a chave publicável de teste
em cópia descartável. O novo gate integra Angular, API, PostgreSQL e
fixtures Stripe locais, exercitando retomada e reconciliação com webhook
assinado. A escolha por simuladores nas duas fronteiras Stripe mantém o
adaptador Java e os contratos HTTP do ERP em exercício. O frontend foi
alinhado ao Stripe.js Endive e à exigência de ler e exibir o total da sessão,
com e-mail informado à confirmação quando ausente no provedor.

Build limpo do backend com 504 testes isolados, prova do SDK Java com a
fixture e 62 testes direcionados do frontend aprovados. Docker, TCP de
loopback e Chromium impediram a execução do gate completo neste runner.
O resultado final informado pelo operador consta na consolidação abaixo.
O roteiro e os critérios estão no [relatório 08D](RELATORIO_FASE_05_BLOCO_08D.md).

### Incidente externo do Bloco 08D

O ERP retornou 202 depois de o Sandbox criar a Checkout Session. O SDK Java
e o adaptador aceitaram a reconstrução dos atributos confirmados. A causa
raiz ficou pendente de comprovação dos campos internos do item e das demais
validações da sessão e da tentativa. A fixture passou a representar a
sessão aberta e não paga. O frontend diferencia espera pelos campos de
pagamento e confirmação após envio. Os testes e os dados sanitizados
necessários para concluir o diagnóstico constam no
[relatório 08D](RELATORIO_FASE_05_BLOCO_08D.md#incidente-externo--checkout-do-erp-retorna-202).

### Diagnóstico temporário do Checkout 202

O modo externo do harness aceita `--diagnostico-202` para isolar em um
arquivo privado a etapa e o motivo dos retornos vazios, as validações e a
forma da resposta Stripe antes da desserialização do SDK. A instrumentação
fica desligada por padrão, exclui o modo live e conserva as regras e
respostas do ERP. A validação dirigida passou com 267 testes. O uso e os
limites estão no [relatório 08D](RELATORIO_FASE_05_BLOCO_08D.md#diagnóstico-temporário-do-http-202).

### Correção da validação do client_secret

A captura autorizada no Sandbox localizou o 202 no filtro de alfabeto e
comprimento do segredo. O adaptador agora preserva o valor opaco recebido
da Stripe e exige uma string presente, não em branco e sem controles ISO.
As validações da sessão e a instrumentação do 08D foram preservadas. A
regressão usou apenas valores sintéticos. [Relatório 08D](RELATORIO_FASE_05_BLOCO_08D.md#correção-do-client_secret)

### UX-008 e UX-009 — Cobertura assíncrona e confirmação no dashboard

Após o pagamento, o frontend mantém a consulta sequencial de cobertura
por até 150 s, incluindo o estado de processamento com Portal disponível.
A autenticação e a navegação seguem a verificação da identidade da sessão.
O snackbar de sucesso abre no dashboard após a navegação. A regressão usa
relógio simulado para validar cobertura tardia e recuperação de um 202
explícito da troca. [Relatório 08D](RELATORIO_FASE_05_BLOCO_08D.md#ux-008-e-ux-009--confirmação-assíncrona)

### Consolidação da homologação 08D

O operador aprovou todos os cenários Playwright controlados após UX-008 e
UX-009, o gate integrado-simulado (PostgreSQL 17, HTTPS, cookies seguros,
Playwright 1/1, inbox reconciliada e limpeza sem remoção de volumes) e o
fluxo principal no Stripe Sandbox até o dashboard automático. O snackbar
passou na automação e segue pendente de confirmação visual manual. UX-007,
UX-009 e UX-010 ficaram registradas para a Fase 06. As pendências
pré-comerciais e a autorização de lançamento permanecem em aberto.
[Consolidação do Bloco 08D](RELATORIO_FASE_05_BLOCO_08D.md#resultado-final-informado-pelo-operador)

## Fase 06 — Bloco 04A — Levantamento jurídico e técnico

Minutas e análise estática concluídas. O relatório registra os tratamentos
observados, a diferença entre cancelamento e arrependimento, a ausência de
aceite versionado e as decisões de publicação e operação ainda pendentes.
A proposta destina versionamento e prova ao 06.4B e publicação e jornada ao
06.4C. Etapa documental, sem execução de testes de aplicação.
[Relatório do Bloco 04A](RELATORIO_FASE_06_BLOCO_04A.md)

## Fase 06 — Bloco 04B — Documentos e manifestações jurídicas

Minutas atualizadas com as decisões institucionais e comerciais. V11 e API de
catálogo, aceite e recuperação da cópia, com exigência no cadastro e nos
dois checkouts. O catálogo de produção segue sem documentos semeados. O gate
final direcionado passou com 32 testes. O ensaio SQL em PostgreSQL 16.8 foi
complementar, e a homologação PostgreSQL 17 ficou bloqueada pelo acesso ao
Docker. Pendências legais, operacionais e de frontend estão registradas.
[Relatório do Bloco 04B](RELATORIO_FASE_06_BLOCO_04B.md)

## Fase 06 — Bloco 05B.2A — Gerencie+Fácil

A V12 amplia os canais e registra chaves de cadastro de produto por empresa
e autor. O cadastro com estoque inicial exige a chave e reutiliza a entrada
de estoque na transação do produto. O replay devolve a representação atual
do produto. O build limpo passou com 28 testes selecionados e o ensaio SQL
descartável em PostgreSQL 16.8 aprovou as constraints exercitadas. A
homologação com PostgreSQL 17 permanece pendente pelo bloqueio do socket Docker.
[Relatório do Bloco 05B.2A](RELATORIO_FASE_06_BLOCO_05B_2A.md)

## Fase 06 — Bloco 05B.6A — Minha conta

A V13 vincula o titular ao cadastro público original e preserva a ausência
de titular quando a evidência histórica é insuficiente. A conversão PF para
PJ ocorre na mesma empresa. O CPF do responsável permanece no usuário.
A auditoria cadastral guarda apenas empresa, autor, operação e momento.
O build limpo passou 29 testes direcionados. A V13 foi exercitada em
PostgreSQL 16.8 descartável. A homologação PostgreSQL 17 informada registrou
quatro aprovações e um erro causado pela inversão dos UUIDs da fixture de
produto. A chamada foi corrigida e o vínculo verificado em PostgreSQL 16.8.
A reexecução PostgreSQL 17 segue pendente pelo bloqueio do socket Docker.
[Relatório do bloco](RELATORIO_FASE_06_BLOCO_05B_6A.md)


### Correção UX-046 — Troca voluntária de senha

O Bearer e o refresh da mesma sessão autorizam a troca. Uma transação invalida
a recuperação pendente, revoga as credenciais anteriores e cria a sucessora
com o prazo absoluto original. A recuperação por e-mail mantém a revogação
integral. Build e 295 testes direcionados aprovados. PostgreSQL 17 bloqueado
pelo acesso ao socket Docker.

Na homologação PostgreSQL 17, a sucessora misturava a data de criação da
troca com a expiração original. O flush violava `ck_sessao_prazos` e revertia
cada tentativa, produzindo dois 409. A sucessora agora herda a data que
ancora o prazo e atualiza sua atividade, com novo identificador. O ensaio
SQL isolado em PostgreSQL 16.8 reproduziu o SQLSTATE 23514 para o estado
anterior e aceitou o corrigido. A `IllegalStateException` do relatório
pertence ao teste que injeta falha na emissão e verifica o rollback.

## Fase 06.6C.2 — Consolidação das minutas jurídicas

As três minutas consolidam a identificação institucional, os prestadores, a
conservação de dados, a política de backup e as regras de reajuste e
arrependimento. A guarda legal dos registros de acesso tem prazo próprio.
Divulgação do endereço físico, transferências internacionais e procedimentos
pendentes seguem para revisão jurídica e operacional. A validação foi documental.
[Relatório do Bloco 06.6C.2](RELATORIO_FASE_06_BLOCO_06C_2.md)

## Fase 06.6C.3A — Backend do direito de arrependimento

A V14 registra uma solicitação por tentativa de Checkout, com protocolo
imediato após a transação e histórico das decisões administrativas. O registro
do pedido e de sua conclusão não modifica a cobrança ou a cobertura. O build
limpo passou 279 testes direcionados. As restrições da V14 foram exercitadas
em PostgreSQL 16.8 descartável. O responsável pelo projeto informou sucesso
na execução manual de `PostgresArrependimentoIT` e `PostgresFlywayIT` no host
com PostgreSQL 17. Frontend, notificações e homologação operacional Stripe
seguem pendentes.
[Relatório do Bloco 06.6C.3A](RELATORIO_FASE_06_BLOCO_06C_3A.md)
