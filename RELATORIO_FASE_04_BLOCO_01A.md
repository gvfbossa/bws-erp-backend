# BWS ERP — Fase 04 — Bloco 04.1A

15/12/2026. **Bloco 04.1A encerrado no escopo homologado: 390 testes isolados
já aprovados e 12 testes PostgreSQL aprovados, sem falhas, erros ou ignorados.**

## Encerramento — evidências da execução manual final

Conferidos o log `target/f041a-checks/postgres-session-external.log` e o XML
`target/f041a-build/target/surefire-reports/TEST-br.com.bossawebsolutions.bwserp.integration.PostgresSessionIT.xml`.
Execução manual concluída em **15/12/2026 às 14:04:16 UTC**: **12 testes, 0 falhas,
0 erros, 0 ignorados; BUILD SUCCESS**. XML: 12 casos individuais, duração de 15,619 s;
log: tempo total de 17,044 s, **PostgreSQL 17.12**, V1/V2 aplicadas com sucesso em banco
vazio e schema final v2. A execução efetiva substitui os bloqueios operacionais
registrados nas tentativas anteriores, preservadas abaixo como histórico.

Os 12 cenários SQL/HTTP descritos neste relatório foram efetivamente exercitados,
incluindo rotação, replay com revogação durável após rollback do chamador, expiração,
logout, alterações administrativas e concorrência com observação de locks reais.
Os 390 isolados permanecem evidência da execução anterior; não foram repetidos.

Metadados locais da execução registram loopback, container não privilegiado,
sem binds do host, dados em tmpfs limitado a 256 MiB e limites de 768 MiB/1 CPU/128 processos.
Container descartável encerrado conforme confirmação do responsável; diretório
local de conexão ativa ausente na conferência. Não houve nova consulta ao Docker.

Nesta consolidação: somente este relatório e IMPLEMENTATION_REPORT.md atualizados.
Nenhum teste, auditoria, alteração de código, commit, push, deploy ou outro bloco.
**Homologação técnica concluída no escopo exercitado; não constitui liberação
comercial.** Pendências de frontend, operação e SEC-PRE do 04.5A continuam vigentes.

## Base e alterações

Estado inicial limpo em `a0e901b`, que versiona o encerramento técnico com
ressalvas do04.5A e o aceite E05A-DEV-01, seção22.7. A autorização atual permite
implementar04.1A. Sem reauditoria ou mudança de dependências/infraestrutura.

- JWT mantém HS256, issuer/audience/subject e900s; sid UUID obrigatório. Cada
  autenticação valida usuário/sessão e registra atividade: inatividade8h, teto24h.
- Refresh SecureRandom de256bits, somente SHA-256 persistido. Rotação, consumo e
  sucessor atômicos; histórico consumido permite revogar a família por reutilização.
- Refresh/logout-all com REQUIRES_NEW e noRollbackFor restrito a AutenticacaoException:
  revogação comita antes do401, mesmo com rollback da transação chamadora.
- Locks usuário → sessão; consultas iniciais escalares evitam snapshots obsoletos.
  Autenticações do mesmo usuário são serializadas; BCrypt no login ocorre sob lock.
- Logout individual idempotente; global exige refresh atual válido e revoga somente
  o próprio usuário. Token consumido no logout-all revoga sua família e retorna401.
- Desativação/alteração efetiva de perfil revogam sessões na transação administrativa;
  preservados locks globais/último ADMIN. Nome isolado não revoga; reativação exige login.
- Cookies HttpOnly, Secure, SameSite=Strict, Path=/, sem Domain/Max-Age persistente.
  Secure=false só é aceito com allowlist HTTP exclusivamente de loopback.
- CSRF assinado HMAC-SHA256 com nonce, expiração e vínculo ao refresh. Origem exata,
  matchers normalizados, CORS credentials restrito às cinco rotas de cookie.
  Respostas de autenticação no-store; refresh/digests fora de logs/JSON e erros seguros.

## Migration e contratos

V2 aditiva: `V2__sessoes_e_refresh_tokens.sql`, tabelas `sessao`/`refresh_token`, FKs
restritivas, digest único, geração única por família, checks e índices de usuário/
expiração. **V1 e pom.xml íntegros**, conferidos por diff. Sem dados iniciais ou tenancy.

OpenAPI atualizado: POST `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/logout-all`
e GET `/auth/me`. Adicionado GET `/auth/csrf` para fechar o bootstrap pré-login
previsto no04.0 sem criar HttpSession. Antiforgery por JSON no bootstrap e pelo
header X-CSRF-TOKEN após login/refresh; o cookie antiforgery também é HttpOnly.

Login/refresh mantêm UsuarioToken; me mantém seu schema. Logout204; refresh
inválido401; origem/CSRF inválidos403. JWT antigo sem sid recebe401. Demais módulos
preservados. API_CONTRACT.md detalha sequência, cookies, allowlist mesmo em mesma
origem e ausência de Authorization nos endpoints de cookie. Frontend não alterado.

## Testes e resultados efetivos

| Verificação | Resultado |
|---|---|
| `clean verify` offline, execução anterior preservada | **390 testes isolados; 0 falhas/erros/ignorados**, JAR de desenvolvimento gerado; sem repetição |
| Gate PostgreSQL inicial — histórico | **12 erros de inicialização; 0 ignorados**: Docker indisponível no processo isolado |
| Gate externo final `-Dtest=PostgresSessionIT test` | **12 testes; 0 falhas/erros/ignorados**, PostgreSQL17.12, V1/V2 aplicadas e BUILD SUCCESS |
| `git diff --check`; comparação V1/pom.xml | Sem problemas de whitespace; arquivos preservados |

Evidências: `target/f041a-checks/final-verify.log` (isolados), `postgres-gate.log`
(tentativa inicial), `postgres-session-external.log` (execução final, no mesmo diretório)
e XML final em `target/f041a-build/target/surefire-reports`. OpenAPI no mesmo target.
Compilação inicial e testes dirigidos precederam o gate limpo. Falhas intermediárias
de adaptação foram corrigidas; os números acima são das execuções indicadas.

Isolados cobrem emissão, rotação/replay, limites, sid inválido/tipo incorreto,
sessão revogada/alheia, revogação administrativa, filtros reais de CSRF/JWT,
cookies/CORS/origem, caminhos codificados, OpenAPI, proxies/mapeamentos/JPQL e
regressões dos demais módulos. ITs existentes ajustados apenas por autenticação/V2.

PostgresSessionIT compila e define12 casos: V2/digest, rotação/replay com rollback
do chamador, expiração, logout individual/global, desativação/perfil/reativação,
renovação concorrente com observação de pg_blocking_pids, corridas com logout/
logout-all/perfil/desativação e HTTP com persistência. Na primeira tentativa,
**nenhuma asserção SQL foi executada**, por falha na inicialização Testcontainers.
A execução externa final aprovou os12 casos; a homologação agora se apoia no log
real e no XML, além da compilação anteriormente registrada.

## Retomada autorizada — preparação externa anterior (histórico)

O responsável confirmou Docker funcional e imagens locais postgres:17/17.12 e
ryuk:0.14.0. O CLI desta sessão falhou no snap-confine por ausência de
cap_dac_override; nenhuma mudança de permissões ou tentativa de contornar essa
restrição foi feita. Isso não comprova indisponibilidade do daemon do host.

Adaptado somente PostgresIntegrationTestSupport: conexão externa opcional via
arquivo explicitamente montado, exclusiva de PostgresSessionIT. Sem configuração,
o comportamento Testcontainers anterior permanece. O modo externo constrói URL
somente loopback e verifica PostgreSQL17, banco/usuário sintéticos, identificador
exclusivo do servidor e schema público vazio antes do Flyway. Não aceita uma URL
arbitrária ou reaproveitamento de banco já migrado.

Adicionado HOMOLOGAR_POSTGRES_F041A.sh, com subcomandos start/test/stop. Start usa
somente ID de imagem17.12 local e --pull=never, container com nome/labels exclusivos,
usuário postgres, capabilities removidas, rootfs somente leitura, porta loopback
aleatória, limites de memória/CPU/processos e dados em tmpfs limitado. Nenhum volume
persistente ou mount do host. Credenciais sintéticas geradas em arquivos novos
privados, sem exibição. Metadados de contenção sem credenciais são registrados.
Test mantém Maven isolado/offline, sem socket Docker, HOME real ou .env; monta
somente a conexão sintética adicional. Stop verifica a identidade do único container
criado antes de encerrá-lo, sem remover volumes.

Executados nesta retomada: bash -n do script, test-compile offline (**BUILD SUCCESS,
nenhum teste executado**), git diff --check e comparação de todos os arquivos de
produção/pom (**zero alterações nesta retomada**). Os390 isolados não foram repetidos.
Nenhum dos12 casos pendentes foi executado novamente; aguardando ação manual:

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh start
```

Depois da confirmação de prontidão, executar exclusivamente o subcomando test e
registrar seus resultados efetivos; manter o container ativo até a conclusão.
**Parecer ainda pendente**, sem antecipar aprovação SQL ou encerramento do bloco.

## Investigação limitada da falha de startup — 15/12/2026 (histórico)

Investigação iniciada às13:47:49 UTC e encerrada dentro do limite de15min. O
responsável informou timeout no start externo. Executei diagnose nesta sessão:
o CLI foi barrado pelo snap-confine (cap_dac_override ausente); consulta restrita
ao socket também retornou PermissionError. Não houve acesso efetivo ao estado ou
aos logs do PostgreSQL. **A causa da falha inicial do servidor não foi comprovada**;
não atribuir o timeout a memória, usuário, permissões internas ou imagem sem evidência.
Evidência local: target/f041a-external/diagnostico-<run.id>.txt, sem credenciais.

Defeitos confirmados no script anterior: erros do probe eram ocultados; --rm
podia apagar o container e seus logs antes do diagnóstico; stop falhava se o
container já tivesse sido removido automaticamente. Corrigidos: diagnóstico com
status de erro, término antecipado se o processo sair, logs preservados e limpeza
que aceita ausência já confirmada do único container identificado. Nenhum prune,
remoção de volume ou alteração de permissões do host/Docker.

Simplificação da próxima tentativa: entrypoint padrão da imagem PostgreSQL local,
retirados usuário forçado, rootfs somente leitura, capabilities customizadas e
mounts auxiliares. Permanecem --pull=never, ID local da imagem, container não
privilegiado, nenhum bind do host, porta loopback aleatória, dados tmpfs de256MiB
e limites de768MiB/1CPU/128processos. Nenhum mecanismo de infraestrutura novo.
Essa tentativa simplificada **ainda não foi executada**; não comprova qual opção
anterior teria causado a falha. Maven mantém integralmente o isolamento/offline
anterior e a seleção exclusiva de PostgresSessionIT.

Verificados nesta investigação: bash -n, git diff --check e comparação de fontes
principais/pom com checkpoint (zero alterações). Nenhum teste executado; os390
isolados não foram repetidos e os12 PostgreSQL continuam pendentes. Sem auditoria,
commit, push, deploy ou próximo bloco. Por decisão expressa do responsável, essa
pendência **impede publicação comercial**, mas **não a continuidade do desenvolvimento**.

Comandos no terminal que efetivamente tem Docker, na raiz do backend (limpeza
restrita ao nome/label/run.id registrado; test executa somente os12 casos):

```bash
(
    bash HOMOLOGAR_POSTGRES_F041A.sh stop || exit
    trap 'bash HOMOLOGAR_POSTGRES_F041A.sh stop' EXIT
    bash HOMOLOGAR_POSTGRES_F041A.sh start || exit
    bash HOMOLOGAR_POSTGRES_F041A.sh test > target/f041a-checks/postgres-session-external.log 2>&1
)
```

Se start falhar, o diagnóstico é salvo antes da limpeza. Se os testes executarem,
os resultados ficam no log acima e no XML PostgresSessionIT do target isolado.
Atualizar o parecer somente após receber esses resultados efetivos.

## Contenções, riscos e parecer final

Execução manual pelo responsável usando a imagem local e o fluxo externo
simplificado, com Maven offline/isolado, cache existente, settings sintéticos,
HOME vazio, src/pom e saída dedicada. Somente a conexão sintética adicional foi
montada; sem socket Docker, .env ou segredos reais no processo Maven. Banco novo,
PostgreSQL17.12 real, Flyway e ddl-auto=validate. Não foi usado banco de desenvolvimento
nem PostgreSQL16 como substituto. As contenções não autorizam por extensão novas
aquisições/extrações externas ou ambientes sem os controles de22.7.

**Parecer: Bloco 04.1A encerrado no escopo homologado.** O gate PostgreSQL pendente
foi atendido; a pendência específica dos12 testes deixa de ser bloqueante. Tentativas
anteriores permanecem como evidência histórica, sem alterar o resultado final.
A causa interna do primeiro timeout não foi retrospectivamente comprovada e não
é atribuída por inferência ao sucesso da configuração simplificada.

Permanecem os limites: histórico sem expurgo automático; resposta perdida/rotação
concorrente pode exigir login, sem tolerância de replay; requisições já autorizadas
podem concluir. Cookies Strict pressupõem topologia same-site. Frontend precisa
integrar o novo contrato antes de usar esta versão. **Gates SEC-PRE-01–05 do04.5A,
integração frontend e demais pendências pré-lançamento permanecem**; a exceção
E05A-DEV-01 é de desenvolvimento e não equivale a aceite comercial. Não há certificação
universal de logs, segurança, desempenho ou produção. Sem próximo bloco autorizado.

## Arquivos modificados e Git status

M=modificado; ??=novo. Estado consolidado do bloco; nesta atualização documental,
somente os dois relatórios foram editados. Evidências em target são ignoradas pelo
Git. O estado inicial da implementação estava limpo; trabalho posterior preservado.

```text
 M .env.example
 M API_CONTRACT.md
 M ARCHITECTURE.md
 M DATA_MODEL.md
 M IMPLEMENTATION_REPORT.md
 M README.md
 M src/main/java/br/com/bossawebsolutions/bwserp/application/dto/UsuariosDto.java
 M src/main/java/br/com/bossawebsolutions/bwserp/application/service/AuthService.java
 M src/main/java/br/com/bossawebsolutions/bwserp/application/service/UsuarioService.java
 M src/main/java/br/com/bossawebsolutions/bwserp/config/OpenApiConfig.java
 M src/main/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfig.java
 M src/main/java/br/com/bossawebsolutions/bwserp/domain/repository/UsuarioRepository.java
 M src/main/java/br/com/bossawebsolutions/bwserp/web/controller/AuthController.java
 M src/main/resources/application.yml
 M src/test/java/br/com/bossawebsolutions/bwserp/application/service/AuthServiceTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/application/service/FluxoIsoladoTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/application/service/UsuarioServiceTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/config/SegurancaConfigTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/domain/entity/EncapsulamentoTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/domain/repository/MapeamentoTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresBackupRecoveryIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresBootstrapIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresFlywayIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresHttpPersistenceIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresIntegrationTestSupport.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresLoggingChainIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresSecurityBoundaryIT.java
 M src/test/java/br/com/bossawebsolutions/bwserp/web/controller/JwtSubjectMvcTest.java
 M src/test/java/br/com/bossawebsolutions/bwserp/web/controller/SegurancaMvcTest.java
?? HOMOLOGAR_POSTGRES_F041A.sh
?? RELATORIO_FASE_04_BLOCO_01A.md
?? src/main/java/br/com/bossawebsolutions/bwserp/application/dto/SessaoEmitida.java
?? src/main/java/br/com/bossawebsolutions/bwserp/application/security/AuthCookieFilter.java
?? src/main/java/br/com/bossawebsolutions/bwserp/domain/entity/RefreshToken.java
?? src/main/java/br/com/bossawebsolutions/bwserp/domain/entity/Sessao.java
?? src/main/java/br/com/bossawebsolutions/bwserp/domain/repository/RefreshTokenRepository.java
?? src/main/java/br/com/bossawebsolutions/bwserp/domain/repository/SessaoRepository.java
?? src/main/resources/db/migration/V2__sessoes_e_refresh_tokens.sql
?? src/test/java/br/com/bossawebsolutions/bwserp/application/security/AuthCookieFilterTest.java
?? src/test/java/br/com/bossawebsolutions/bwserp/domain/entity/SessaoTest.java
?? src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresAuthHttp.java
?? src/test/java/br/com/bossawebsolutions/bwserp/integration/PostgresSessionIT.java
```
