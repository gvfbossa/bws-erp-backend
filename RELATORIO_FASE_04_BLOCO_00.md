# BWS ERP — Fase 04 — Bloco 00

Diagnóstico arquitetural e plano de robustez pré-comercial. Data: 14/12/2026.

**Natureza: análise estática e planejamento. Nenhuma implementação ou nova homologação funcional.** As propostas abaixo dependem de aprovação humana; não autorizam o Bloco 04.1, publicação ou SaaS.

## 1. Resumo executivo

O baseline informado foi confirmado nos dois repositórios. A arquitetura existente é adequada ao produto monoempresa: monólito simples, autorização no servidor, transações comerciais, locks ordenados, ledger de estoque e precisão monetária explícita. As oito pendências são reais e compatíveis com o backlog reconhecido no encerramento da Fase 03. Não se justifica reescrever a aplicação ou introduzir Redis, filas, microserviços, framework de workflows ou abstração de tenancy nesta fase.

As prioridades comerciais são impedir perda de recuperação, duplicação de operações e confirmação de preços diferentes dos revisados. Renovar sessão melhora continuidade, mas não substitui recuperação durável. A cadeia de build também requer manutenção: existe evidência histórica de dependência transitiva com severidade alta em desenvolvimento; zero runtime naquela consulta não equivale a ausência de risco no artefato produzido.

Recomendações principais:

1. Manter access token curto em memória; acrescentar sessão persistida, refresh opaco em cookie HttpOnly, rotação de uso único, detecção de reutilização e revogação verificável em cada autenticação. Preferir frontend e API na mesma origem pública por proxy `/api`.
2. Preparar intenções imutáveis no backend antes de permitir a escrita de negócio. Recuperar lista/referências após autenticação, consultar por chave e executar explicitamente a mesma intenção. Não persistir tokens ou payload comercial no navegador.
3. Exigir preço esperado por produto e compará-lo ao catálogo sob os locks existentes. Divergência rejeita integralmente a venda antes dos efeitos; o operador revisa e confirma outra intenção.
4. Estender o registro de operações ao estoque manual, com chave/hash, unicidade e conclusão na mesma transação de saldo e movimento. Replay identifica o movimento original e separa resultado histórico de saldo atual.
5. Tratar dependências em sub-bloco próprio; registrar nomes históricos a partir da adoção, paginar alertas e oferecer GET individual de lote com contratos pequenos.

Plano definitivo proposto: 04.1 sessões; 04.2 recuperação; 04.3 preços; 04.4 estoque idempotente; 04.5A dependências, 04.5B operadores, 04.5C alertas, 04.5D lote; 04.6 reauditoria/homologação. Por risco de build, executar **04.5A antes dos blocos de implementação 04.1–04.4**, após aprovação do plano. Numeração identifica o assunto, não impõe uma dependência inexistente. O próximo bloco funcional recomendado continua sendo 04.1, após esse gate de manutenção.

Os 437 testes backend e 534 frontend, total 971, são **resultados históricos**, não reexecutados aqui. A análise não libera comercialização ou produção. Preparação operacional, custos reais do plano de R$ 9,90, cobrança, onboarding e multi-tenancy permanecem fora deste bloco.

## 2. Estado inicial dos repositórios

Validação realizada antes da análise: leitura dos dois `AGENTS.md`, `git status --short`, `git status --porcelain=v1 --untracked-files=all`, `git branch --show-current`, `git rev-parse HEAD`, `git rev-parse 'v0.1.0^{commit}'` e último commit. Nenhuma consulta a remoto.

| Item | Backend | Frontend |
|---|---|---|
| Raiz autorizada | `/home/gvfbossa/Bossa Web Solutions/workspace/backend/bws-erp` | `/home/gvfbossa/Bossa Web Solutions/workspace/frontend/bws-erp` |
| Branch | `master` | `master` |
| HEAD | `6e860e5a9bdebd174936f13b2dc6f57999ba81e1` | `6c1f79fb104d805908442e17768e70fe459fe4f3` |
| Tag `v0.1.0`, commit resolvido | Igual ao HEAD | Igual ao HEAD |
| Mensagem | `feat: establish homologated BWS ERP backend baseline` | `feat: establish homologated BWS ERP frontend baseline` |
| Alterações rastreadas/arquivos não rastreados visíveis ao Git | Nenhuma | Nenhuma |
| Divergência impeditiva do baseline | Nenhuma | Nenhuma |

`git status` limpo não inventaria arquivos ignorados. Não foi lido conteúdo de `.env` real. Não se inferiu ausência de caches, dependências instaladas ou artefatos ignorados a partir do Git.

Conferência adicional anterior à escrita, sem gerar manifesto em disco: SHA-256 de cada arquivo rastreado regular, agregado sobre JSON ordenado de caminho→digest. Backend: **146 arquivos**, agregado `f617171aae62727e40448028d21112f2a8a23b891b126aa32e2ce3daf1afa4a9`. Frontend: **323 arquivos**, agregado `7545072345d811dea4dc0427fe7dc03095f91c1b2febf3e484971404bede343d`. Nenhum `.env` real apareceu nessa lista. Esses números são inventário Git desta análise, não os manifestos históricos de 421/422 arquivos dos relatórios anteriores.

### 2.1. Divergências documentais e precedência

- `README.md:8–11,353–355`, `ARCHITECTURE.md:235` e `IMPLEMENTATION_PLAN.md:71` do backend conservam referências a aguardar Fase 3. O frontend e seu relatório 06B registram conclusão em 14/12/2026. São referências históricas, não diferença de HEAD/tag ou impedimento para este diagnóstico expressamente autorizado.
- `REAUDITORIA_FINAL_BACKEND.md:8–12` descreve 188 testes e três ressalvas da Fase 1. `IMPLEMENTATION_REPORT.md:450–489,732–751` e a consolidação de `RELATORIO_FASE_02_BLOCO_04.md:393–403,712–735` registram correções e homologação posteriores. Não reabrir automaticamente achados já tratados nem somar rodadas históricas.
- `IMPLEMENTATION_REPORT.md:245–246` sugere consultar listas de estoque para alertas completos. Os contratos reais não substituem integralmente a projeção de estoque baixo; conferir lotes não fornece a lista agregada completa de produtos ativos com vendável baixo. A limitação permanece P04-007.
- O backend permite preço manual em `valorUnitario`; o frontend comercial o omite. Isso é diferença deliberada de capacidades, não proteção de preço esperado. Alterar esse contrato exigirá decisão explícita em 04.3.
- A orientação geral de atualizar `IMPLEMENTATION_REPORT.md` e compilar/testar etapas foi subordinada ao pedido específico deste bloco: **apenas este relatório pode ser escrito; sem alteração de existentes, build ou suíte completa**. Decisões e divergências ficam neste documento. Os gates de implementação estão planejados, não executados.

## 3. Documentação, código e método

Convenções de referência: `B:` relativo à raiz backend; `F:` relativo à raiz frontend; `J:` = `B:src/main/java/br/com/bossawebsolutions/bwserp/`; `T:` = `B:src/test/java/br/com/bossawebsolutions/bwserp/`. Intervalos indicam linhas do baseline atual. Nomes de arquivos ainda inexistentes são sempre identificados como **propostos**.

Documentação prioritária consultada:

| Projeto | Documentos e recortes determinantes |
|---|---|
| Backend | `AGENTS.md`; `README.md`; `ARCHITECTURE.md`; `DATA_MODEL.md`; `BUSINESS_RULES.md`; `API_CONTRACT.md`; `IMPLEMENTATION_REPORT.md`; `REAUDITORIA_FINAL_BACKEND.md`, especialmente baseline/segurança/dependências/limitações; `RELATORIO_FASE_02_BLOCO_04.md`, especialmente consolidação final, SQL, segurança, índices e limites |
| Frontend | `AGENTS.md`; `README.md`; `IMPLEMENTATION_REPORT.md`, encerramento e checkpoints pertinentes; `RELATORIO_FASE_03_BLOCO_02.md`, sessão/contratos/ressalvas; `RELATORIO_FASE_03_BLOCO_05A.md`, preço/idempotência/recuperação; `RELATORIO_FASE_03_BLOCO_05B.md`, financeiro/identidades; `RELATORIO_FASE_03_BLOCO_05C.md`, resultados incertos/backlog; `RELATORIO_FASE_03_BLOCO_06A.md`, indicadores/alertas; `RELATORIO_FASE_03_BLOCO_06B.md`, gates e limites finais |
| Especificações adicionais backend | `REQUIREMENTS.md`, `ACCEPTANCE_CRITERIA.md`, `PHASE_1_BACKEND.md`, `IMPLEMENTATION_PLAN.md`, `FRONTEND.md`, `PROMPT.md`; padrão de organização em `PACKAGING_REFACTORING_REPORT.md` |

Código confrontado diretamente: configuração Security/JWT/JSON e aplicação; serviços Auth/Usuario/Venda/Recebimentos/Estoque/Produto/Dashboard; suporte Idempotencia/Valores/Operador; DTOs e controllers correspondentes; entidades e repositories relacionados; V1; `pom.xml`/Wrapper. No frontend: sessão/auth/interceptadores/escopo da API, stores e HTTP de venda/financeiro/estoque, adaptadores monetários utilizados pelos fluxos, apresentação de autores, seleção/reconsulta de lote, alertas e configuração HTTP/ambiente. Inspecionadas evidências JSON de auditoria 06B, `package.json`, `package-lock.json`, coletor de dependências e testes dirigidos existentes.

Leitura de testes e relatórios não equivale a executá-los. A presença de um teste representa uma referência para regressão futura, não uma aprovação nova. O inventário do JAR local foi obtido apenas pela lista ZIP de `BOOT-INF/lib/*.jar`; a aplicação não foi iniciada e sua correspondência integral com HEAD não foi revalidada por build.

## 4. P04-001 — Autenticação e sessões

### 4.1. Estado real e evidências

| Comportamento | Evidência |
|---|---|
| Login normaliza email, compara BCrypt e exige usuário ativo; emite HS256 por 900 segundos com issuer/audience/subject | `J:application/service/AuthService.java:45–60` |
| Segredo externo Base64 de pelo menos 32 bytes; BCrypt custo 12 | `J:config/SegurancaConfig.java:55–75` |
| Validação de algoritmo, exp obrigatório e estritamente futuro, nbf, issuer, audience e UUID canônico | `J:config/SegurancaConfig.java:79–90,125–148` |
| Atividade e perfil vêm do banco por autenticação; token não carrega papel como autoridade | `J:config/SegurancaConfig.java:129–134`; `J:application/service/UsuarioService.java:40–59` |
| Somente login e me em AuthController; sem refresh/logout remoto/sessões | `J:web/controller/AuthController.java:33–42`; `J:application/service/AuthService.java:55–60` |
| Stateless, CSRF desabilitado, sem cookie de autenticação; CORS allowlist, credentials false | `J:config/SegurancaConfig.java:94–121` |
| Token privado em memória; deadline, timer/foco/visibilidade, invalidação por geração | `F:src/app/core/services/auth-session.service.ts:9–30,35–75,92–125` |
| Login só estabelece identidade após /me; logout chama apenas session.end | `F:src/app/core/services/auth.service.ts:38–106,150–152` |
| Bearer restrito por origem/caminho; credentials omit/redirect error; 401 invalida geração correspondente | `F:src/app/core/interceptors/auth.interceptor.ts:8–47`; `api-error.interceptor.ts:31–48`; `F:src/app/core/services/api-scope.service.ts:14–34` |
| Perfil alterado revalidado sob locks globais na edição de usuários; regras do último ADMIN | `J:application/service/UsuarioService.java:80–96` |

Consequências: reload/nova aba requerem login; não existe coordenação de sessões entre abas. Logout apaga estado local, mas uma cópia do access token continua válida até expirar enquanto o usuário permanecer ativo. Inativação bloqueia próximas autenticações; **reativação dentro do prazo pode tornar novamente utilizável um JWT antigo**, pois não existe sid/versão de revogação. Alteração de perfil é percebida no próximo acesso pelo banco, sem invalidar criptograficamente o token. Uma requisição já autorizada não é desfeita pela mudança; os fluxos comerciais revalidam operador sob lock, sem promessa de revogação retroativa de commits.

O modelo atual evita persistência de credenciais no navegador. Isso reduz janela de exfiltração persistente, mas XSS executando na origem ainda pode usar tokens em memória e realizar ações autorizadas. CSRF desabilitado é coerente com Bearer fornecido explicitamente e cookies omitidos; introduzir cookie exige redesenhar essa fronteira.

### 4.2. Alternativas

| Alternativa | Benefícios | Custo/risco | Parecer |
|---|---|---|---|
| Manter login a cada 15 minutos/reload | Menor mudança; ausência de cookie de autenticação | Interrompe jornada; sem revogação por sessão; não atende continuidade | Insuficiente para objetivo |
| Aumentar duração ou persistir JWT/refresh em localStorage, sessionStorage ou IndexedDB | Conveniência aparente | Credencial acessível a scripts; exfiltração e replay; revogação continua difícil; sessionStorage também perde contexto ao fechar | Rejeitar |
| Sessão opaca única em cookie HttpOnly, estado no PostgreSQL | Revogação simples; sem JWT acessível a JS | Todas as APIs passam a autenticar por cookie/CSRF; muda toda a fronteira Bearer; sem necessidade de refresh JWT | Alternativa válida, inclusive mais simples se o produto optar por autenticação exclusivamente cookie |
| Access curto em memória + refresh opaco HttpOnly + sessão no PostgreSQL | Reaproveita resource server, geração e contratos Bearer; renova sem expor refresh ao JS | Exige rotação, coordenação de abas, CSRF nos endpoints cookie e consulta de sessão por acesso | **Recomendação para a base existente** |
| BFF ou provedor de identidade externo | Centraliza fluxos complexos e futuras federações | Novo serviço/provedor/custo e operação; sem necessidade demonstrada para o escopo | Adiar |

A consulta de sid por requisição reduz a característica stateless do JWT, mas permite revogação efetiva. O motivo de manter JWT é reaproveitar o contrato/resource server existentes; não se alega vantagem de desempenho sobre uma sessão opaca. Aprovar essa troca conscientemente, considerando simplicidade operacional e o preço comercial baixo.

### 4.3. Desenho recomendado para aprovação

- Sessão de navegador identificada por UUID `sid`, vinculada ao usuário; todas as abas da mesma origem compartilham a família de refresh. Não prometer sessões independentes por aba com um único cookie.
- Access token mantém validações atuais e validade máxima de 900s, adicionando sid. Em cada acesso, validar sessão não revogada/não expirada e usuário ativo/perfil atual. Rejeitar tokens sem sid no corte coordenado; nenhuma compatibilidade artificial com sessões antigas. Não aumentar prazo de access para contornar recuperação.
- Refresh aleatório de pelo menos 256 bits, gerado por fonte criptográfica; armazenar apenas digest do token aleatório no servidor. Isso é distinto de senha: BCrypt continua para senha. Nunca devolver refresh no JSON/URL nem registrar token/digest de credencial.
- Tabelas propostas de sessão e tokens de refresh: usuário, sid/família, digest único, geração/parent, emissão, uso, expiração, revogação. Reter tokens consumidos pelo tempo necessário para detectar replay da família; não apagar histórico imediatamente após rotação. Índices por digest, usuário/sessões e expiração; FKs e checks de coerência. Não coletar IP/User-Agent completos por conveniência.
- Refresh sob transação e lock da sessão: validar usuário/família, consumir token exatamente uma vez, registrar sucessor e emitir novo access. Uso de token já consumido revoga toda a família, inclusive access via sid. Revogação deve **commitar antes** de devolver 401; não lançar exceção que reverta a própria revogação.
- Política proposta: access 15min, inatividade de sessão 8h e teto absoluto 24h, cookie sem Max-Age persistente. São valores de planejamento sujeitos a aceite humano; refresh nunca estende teto absoluto. Fechar navegador não é garantia de exclusão do cookie por restauração de sessão do navegador. Servidor é autoridade temporal.
- Cookie de refresh proposto `__Host-bwserp-refresh`, `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/`, sem Domain. Prefixo `__Host-` exige Path=/; não combiná-lo com Path=/auth. Somente endpoints específicos devem consumir o cookie. O cookie não autentica endpoints comerciais, que continuam exigindo Bearer.
- Preferir origem pública única: SPA e `/api/v1` via proxy. Subdomínios distintos podem ser same-site e ainda cross-origin; exigem CORS credentials e cookies host-only do host da API. Domínios de sites distintos exigiriam SameSite=None/Secure e dependeriam de restrições de cookies de terceiros; não adotar essa topologia como default. Nenhum proxy/domínio é configurado neste bloco.
- Adicionar proteção CSRF explícita em login, refresh, logout e demais rotas que usem cookie: origem exata validada, método/conteúdo esperados e token antiforgery enviado em header. Preferir mecanismo de framework com token vinculado ao contexto, bootstrap controlado e renovação no login; se usar double-submit, fazê-lo assinado e vinculado à sessão, não comparação ingênua entre dois valores controláveis. Cookie CSRF legível por JS não é cookie de refresh. Definir fluxo pré-login e tratamento de ausência de Origin no contrato 04.1A; os endpoints browser devem falhar fechados para origem não autorizada. SameSite e CORS são camadas adicionais, não substitutos do antiforgery.
- CORS com origem exata, allowCredentials apenas onde necessário, header CSRF autorizado e sem wildcard. Credenciais no Angular apenas no conjunto fechado de endpoints de autenticação; manter `omit` nos demais e `redirect:error`. Não habilitar withCredentials globalmente.
- Contratos propostos: POST `/auth/refresh`; POST `/auth/logout` da sessão atual; GET `/auth/sessoes` do próprio usuário com metadados mínimos; DELETE `/auth/sessoes/{sid}` própria; POST `/auth/logout-todos`; bootstrap antiforgery a fechar em 04.1A. DELETE exigirá atualização explícita do CORS. Login/me continuam, com metadados mínimos de sessão/prazo. Respostas de autenticação/sessões com Cache-Control:no-store.
- Revogação individual verifica posse; revogação global atua sobre todas as sessões do próprio usuário. Alteração de perfil ou inativação revoga sessões do alvo na mesma transação da edição; nome isolado atualiza identidade sem encerrar sessão. Último ADMIN e locks globais continuam. Reactivação exige novo login. Não criar administração global da plataforma.

### 4.4. Renovação concorrente, abas e falhas

No Angular, separar **geração da identidade** de revisão do access token: renovar o mesmo sid/usuário não deve limpar carrinho, diálogos e stores que hoje dependem de revision. Logout, usuário diferente, revogação e futura troca de empresa incrementam geração e descartam respostas antigas.

Uma renovação em voo por aba; chamadas simultâneas aguardam o mesmo resultado. Entre abas, usar lock de navegador por origem, se suportado, e mensagens BroadcastChannel limitadas a geração/eventos de logout/identidade. Não transmitir tokens ou payloads comerciais pelo canal. Uma aba que necessita de access pode, sob lock, renovar usando o cookie atual compartilhado; não precisa receber o token da outra aba. Revalidar contexto após adquirir o lock. Suspensão/encerramento da aba deve liberar o mecanismo; ausência da API de lock requer fallback seguro previamente especificado e testado, podendo exigir login, sem rotação concorrente improvisada.

Recomendação inicial: **sem janela permissiva de reutilização de refresh**. Resposta de refresh perdida depois do commit pode deixar o navegador com token consumido; nova tentativa revoga a família e pede login. Aceitar essa perda de disponibilidade controlada preserva segurança; operações comerciais continuam recuperáveis em 04.2. Não chamar esse caso de ataque comprovado. Uma tolerância de replay exigiria contrato adicional capaz de distinguir tentativas e proteger a entrega do sucessor, aumentando complexidade.

Renovar antes da próxima escrita quando necessário. Após 401, GETs podem ser repetidos uma única vez sob contexto atual; mutações enviadas passam pela recuperação explícita da mesma intenção. Não criar interceptor de retry genérico para POST/PATCH. Logout invalida UI imediatamente e solicita revogação; falha de rede significa revogação remota não confirmada. Não reabrir silenciosamente a sessão após logout falho; exigir ação de autenticação. Para preservar essa decisão em reload, aprovar marcador local mínimo de logout pendente, sem token, identificador pessoal ou payload, verificado antes do bootstrap por cookie e compartilhado entre abas. Remover só após revogação confirmada ou login explícito concluído. Se armazenamento estiver indisponível/apagado, não prometer preservação dessa decisão após fechar a página nem revogação remota offline; usar continuidade de sessão por ação explícita como fallback seguro. Esse marcador de controle não é persistência de credencial ou de intenção comercial. Refresh em corrida com logout jamais pode tornar sid revogado válido, mesmo que um Set-Cookie atrasado reapareça.

## 5. P04-002 — Recuperação de operações

### 5.1. Diagnóstico e evidências

Venda usa chave por usuário e hash canônico de cliente/canal/itens agrupados/pagamento. Consulta repetição antes de catálogo/estoque, sob lock do operador; há fallback em transação nova após violação de integridade. Recebimento usa venda+operador+chave e resolve replay antes de validar novo saldo/estado. Chaves ficam nos registros históricos, sem TTL implementado.

Referências: `J:application/service/VendaService.java:68–146,212–227`; `RecebimentosService.java:78–113`; `J:application/support/Idempotencia.java:14–35`; `J:domain/repository/VendaRepository.java:16`; `PagamentoRepository.java:26`; `B:src/main/resources/db/migration/V1__modelo_fisico_inicial.sql:105–117,173–181`.

O frontend congela bytes/chave e preserva incerteza em recuperações subsequentes, mas limpa tudo ao trocar geração/destruir o estado. `F:src/app/features/vendas/services/carrinho.service.ts:26–30,200–208,258–305,311–317`; `operacao-financeira.service.ts:37–43,108–118,183–203,267–285,352–364`. Os HTTPs têm timeout de 20s (`vendas.service.ts:156–160`; `financeiro-venda.service.ts:56–61`). Timeout/cancelar Observable não cancela transação do servidor.

| Evento | Comportamento atual/limite |
|---|---|
| Rede/timeout/resposta perdida após commit | Venda/recebimento ficam incertos em memória; repetir a mesma chave/corpo pode recuperar ou concluir sem duplicar |
| ACK seguido de GET falho | Financeiro marca needsCheck; não deve reenviar escrita: `operacao-financeira.service.ts:223–253,333–336` |
| Reload, fechar navegador ou saída | Referência da intenção perdida; lista de vendas é conferência manual, não prova por chave |
| Expiração/logout/usuário diferente | Geração descarta dados, corretamente protegendo outro usuário, mas também elimina recuperação local |
| GET encontra saldo esperado ou pagamento semelhante | Não prova qual intenção gerou o resultado; outro operador/requisição pode produzir estado semelhante |
| Cancelamento/estorno incerto | GET de estado; mensagem não atribui autoria: `operacao-financeira.service.ts:307–327` |
| Futuro tenant | Não existe hoje. Persistência/consulta sem empresa no futuro causaria mistura de intenções e autorização |

### 5.2. Alternativas e escolha

| Alternativa | Limite |
|---|---|
| Só aumentar sessão/memória | Não cobre reload, falha de dispositivo ou logout |
| Guardar corpo e chave no navegador | Possibilita repetir após reload, mas expõe IDs/valores/motivos e dados de terceiros em dispositivo compartilhado e a XSS; logout precisaria apagar ou deixar resíduos. Criptografia com chave igualmente acessível ao JS não resolve o problema |
| Persistir somente referência opaca local e consultar resultado por chave | Bom mínimo de minimização, mas não recupera intenção ainda não commitada sem o corpo; ausência em GET não comprova que a transação terminou |
| **Preparação durável no servidor, seguida de execução explícita** | Uma etapa adicional de escrita, mas resolve payload, login/reload e correlação sem persistência comercial no navegador |

Recomenda-se a última. Não implementar modo offline ou execução automática de fila. Persistência local opcional de referência não é necessária se a API lista operações próprias recentes. Preferir **zero armazenamento persistente de intenções no browser**; a lista autenticada no servidor é a fonte de recuperação.

### 5.3. Contrato e ciclo de vida propostos

1. Após revisão humana, gerar chave aleatória e enviar POST `/operacoes` com tipo fechado e payload tipado, validado e limitado. Preparar não altera saldo, venda ou pagamento. A operação fica vinculada ao usuário autenticado; usuário/URL de destino nunca vêm do payload. Resposta: id, tipo, chave, alvo, estado, criação/expiração e versão do conteúdo.
2. Confirmada a preparação, executar pelos POSTs de negócio existentes, exigindo a preparação correspondente e a mesma chave/conteúdo. Na recuperação, recuperar corpo autenticado da intenção preparada, mostrar resumo e exigir decisão antes de executar. Não confiar em nome/total enviados como autoridade. Não manter dois caminhos de escrita com garantias diferentes por compatibilidade fictícia; corte backend/frontend coordenado e documentado.
3. GET `/operacoes` paginado, próprio usuário, filtros fechados por tipo/estado/chave/alvo; GET `/operacoes/{id}` retorna detalhe autorizado; consulta por chave exige tipo e alvo quando aplicável. Resultado inclui recurso original e situação atual separada. Um ADMIN não assume a chave/intenção privada de outro operador. Sua consulta de vendas da equipe não equivale a executar intenção alheia.
4. Estados persistidos mínimos: PREPARADA, CONCLUIDA, REJEITADA e EXPIRADA. Execução mantém lock transacional; não precisa de worker nem estado EM_PROCESSAMENTO persistido que fique abandonado após crash. Na UI, EM_ENVIO/RESULTADO_DESCONHECIDO/CONFIRMADA_COM_LEITURA_PENDENTE representam conhecimento local, separado do estado do servidor.
5. Uma preparação é imutável. Mesmo escopo/chave e mesmo conteúdo retorna a existente; conteúdo distinto é 409/CHAVE_REUTILIZADA. Expiração impede **primeira execução** depois do prazo; nunca apaga conclusão nem autoriza reutilizar chave. Corpo alterado exige outra preparação somente após resolver a original e obter nova revisão humana.
6. Lock proposto nas escritas: usuário → operação → venda, quando aplicável → produtos ordenados → lotes ordenados. Preservar ordens já existentes. Conclusão/recurso original e escrita de negócio commitam juntos. Adaptar `TransactionTemplate(REQUIRES_NEW)` para não separar inadvertidamente journal e domínio em commits distintos. Não colocar um wrapper transacional externo esperando que participe de um REQUIRES_NEW já existente.
7. Rejeição de negócio só pode virar REJEITADA quando a transação correspondente estiver definitivamente revertida e o registro puder ser atualizado sem corrida com nova execução. Falha de commit/desconexão/timeout não vira rejeição definitiva. Persistir erro sanitizado, nunca Throwable/payload em logs. Recuperar em nova transação após rollback como a base já faz; não reutilizar EntityManager abortado.
8. GET mostrando PREPARADA ou não encontrando uma chave **não é prova de ausência de escrita em voo**. Não liberar nova intenção equivalente por isso. Repetir explicitamente a mesma intenção serializa e resolve o resultado. Consulta bloqueante limitada pode responder indicação de consulta pendente, sem inventar rollback ou novo recurso. Resultado de leitura e momento de consulta devem ser claros.

Tabela proposta `operacao`, enxuta: id, tipo, usuário, alvo opcional, chave, hash/versão do formato, conteúdo canônico limitado, estado, instantes, referência de resultado e código seguro de rejeição. DTOs tipados e dispatch pequeno por tipo; nenhum executor de URL arbitrária, engine genérica ou repository dependente de DTO da aplicação. Conteúdo pode ser texto JSON canônico, com decimais exatos e serialização versionada; não reconverter dinheiro por ponto flutuante.

Escopos: VENDA=(usuário,chave); RECEBIMENTO=(usuário,venda,chave); CANCELAMENTO=(usuário,venda,chave); ESTORNO=(usuário,pagamento,chave); ESTOQUE=(usuário,chave), com subtipo no hash. Pode-se materializar unicidade `(usuario_id,tipo,alvo_id,chave)` com **NULLS NOT DISTINCT** no PostgreSQL 17 ou índices parciais equivalentes: um UNIQUE comum com alvo NULL permitiria duplicatas. Validar FKs/checks tipo→alvo. Na fase SaaS acrescentar empresa ao escopo e à coerência referencial; não criar empresa fictícia agora.

Para vendas/recebimentos anteriores ao journal, consulta por chave pode usar os índices/repositories existentes, devolver recurso efetivo e indicar ausência de preparação histórica. Não reconstruir payload original inexistente a partir de catálogo atual. Preservar hashes anteriores; versionar nova canonicalização e testar replay histórico. Adição de preço esperado em 04.3 não pode invalidar os hashes de vendas já concluídas.

### 5.4. Retenção, segurança e estados incertos

Proposta inicial sujeita a aceite: preparação executável por 24h; corpo de intenção pendente/rejeitada por até 7 dias para conferência; depois expirar e remover corpo dispensável, conservando referência, escopo/hash, estado e tombstone. Conclusões mantêm vínculo/chave pelo prazo de histórico comercial, sem apagar unicidades por TTL. Prazo operacional não é definição de retenção legal; aprovar política antes de implementação. Limitar tamanho, paginação e número de preparações pendentes por usuário para conter abuso/armazenamento. A expiração deve arbitrar com execução sob o mesmo lock.

Logout apaga memória e encerra sessão, mantendo intenção no servidor. Login do mesmo usuário lista pendências; outro usuário não vê corpo, valores ou referência privada. Recuperação nunca executa automaticamente após login/refresh/reativação. Usuário inativo não recupera; no SaaS, acesso depende também do vínculo/empresa/assinatura conforme política futura. Não usar email como identificador de escopo.

| Observação | Classificação correta | Próximo passo |
|---|---|---|
| Validação local antes de qualquer envio | Não enviada | Corrigir rascunho |
| Resposta de rejeição de negócio da primeira tentativa, com garantia de rollback | Definitivamente rejeitada daquela tentativa | Revisar; nova intenção quando conteúdo mudar |
| 0, timeout, 408, 5xx, resposta inválida após envio | Desconhecida | Consultar/recuperar mesma intenção |
| 401/403 no retry de tentativa antes incerta | Retry rejeitado; resultado original continua desconhecido | Reautenticar/autorização atual; recuperar a referência original |
| 409 de chave com outro corpo | Referência associada a conteúdo diferente | Bloquear substituição silenciosa; consultar resultado original |
| ACK válido seguido de GET falho | Escrita confirmada; leitura pendente | Repetir apenas leitura |
| GET vazio/PREPARADA enquanto pedido pode estar em voo | Sem confirmação de conclusão | Mesma chave, sem duplicar intenção |

Cancelamentos/estornos já são idempotentes por transição sob lock, preservando primeiro autor/data/motivo (`VendaService.java:231–258`; `RecebimentosService.java:116–127`; `J:domain/entity/Pagamento.java:74–82`). GET prova o estado atual, nunca a autoria da tentativa perdida. Em 04.2C, registrar também a intenção desses atos e formalizar chave de correlação/idempotência nos respectivos POSTs, vinculada ao journal real. Essa é **mudança contratual proposta**, não um header que o servidor atual reconheça. Se outro ato já concluiu a transição, registrar resultado “já efetivado anteriormente”, mantendo autor original; não atribuir a nova tentativa à alteração. Não reverter automaticamente venda/pagamento por falha de transporte e não encadear estorno+cancelamento ocultamente.

## 6. P04-003 — Consistência de preços

### 6.1. Estado atual

`CarrinhoService.prepare` revisa `l.preco`, porém monta item somente com produtoId/quantidade (`F:src/app/features/vendas/services/carrinho.service.ts:200–224`). `saleBody` também omite preço (`vendas.service.ts:25–46`). O backend permite `valorUnitario` opcional (`J:application/dto/VendaDto.java:26–34`) e, se ausente, usa catálogo bloqueado (`J:application/service/EstoqueService.java:121–154`). A edição de preço adquire o mesmo lock de produto (`ProdutoService.java:62–68`; `J:domain/repository/ProdutoRepository.java:14–16`).

A transação atual assegura snapshot internamente coerente, mas não a igualdade com a revisão do operador. Exemplo histórico do frontend: 11,00 revisados, 12,00 gravados, pagamento 11,00 e saldo 1,00 com cliente (`F:RELATORIO_FASE_03_BLOCO_05A.md:57–61`). Venda anônima com pagamento insuficiente é rejeitada; isso não protege venda identificada contra mudança comercial não confirmada.

### 6.2. Comparação e recomendação

| Alternativa | Análise |
|---|---|
| Mandar `valorUnitario` atual | Congela número, mas servidor o trata como preço manual autorizado. Não valida igualdade com catálogo; pode permitir preço arbitrário |
| Versionar Produto com @Version e enviar versão | Detecta mais alterações, inclusive nome/descrição irrelevantes; exige coluna/contratos e não elimina validação transacional. Útil se futuramente houver edição otimista de catálogo |
| Cotação com prazo/preços reservados | Atende compromisso comercial temporário, mas exige entidade, expiração e política de preço/estoque; necessidade não demonstrada |
| **Preço esperado obrigatório e comparação sob lock** | Usa infraestrutura já existente e expressa exatamente o que o operador confirmou, sem nova tabela/versionamento de produto |

Recomendar `precoEsperado` BigDecimal por produto, obrigatório na nova intenção e no POST de venda. Substituir o uso de `valorUnitario` como override no contrato comercial público; remover preço manual desse fluxo após aceite explícito da mudança da regra documentada. Não manter fallback de catálogo quando o campo falta: omissão/escala inválida é 400. Sem retrocompatibilidade artificial, atualizar frontend/OpenAPI/testes no mesmo corte.

Dentro da transação, primeiro resolver replay concluído. Para venda nova, bloquear produtos na ordem existente, validar atividade e comparar `precoEsperado` com preço de catálogo por `compareTo`, ambos após validação exata. Divergência gera 409/PRECO_DIVERGENTE com IDs e valores autorizados mínimos, sem venda/itens/movimentos/pagamento parcial. Backend calcula total com o catálogo verificado; não aceita total arbitrário. Verificar todos os itens antes de aplicar efeitos. Pagamento inicial continua valor explícito confirmado, sujeito à regra anônima/integral.

A API não promete reserva futura: se o preço muda novamente após a reconsulta, uma nova tentativa também conflita. O frontend mostra diferenças, recalcula pagamento/saldo exatos, requer nova revisão e gera outra intenção após rejeição definitiva. Não atualizar silenciosamente payload preparado nem aceitar “preço mudou, continuar” reutilizando chave. Se a venda já concluiu, replay devolve o original mesmo depois de preço/inatividade mudarem; consulta separa snapshot de estado atual.

`Valores.dinheiro/total` exige limite 19,2 e `RoundingMode.UNNECESSARY` (`J:domain/support/Valores.java:14–26`); `Venda.adicionarItem` multiplica/soma BigDecimal (`J:domain/entity/Venda.java:87–93`). Preservar strings/BigInt e JSON numérico exato no frontend, inclusive em `precoEsperado` (`F:src/app/shared/utils/money.ts:2–26`; `exact-json.ts:12–49,55–74`). Não introduzir Number/parseFloat para dinheiro ou permitir arredondamento SQL como validação. Incluir preço esperado no hash canônico versionado e na preparação durável. Intenções ainda não executadas preparadas antes desse campo exigem resolução sob lock: se concluídas, replay histórico; se comprovadamente sem efeito, encerrar a preparação antiga e exigir nova revisão/preparação com preço esperado. Resultado desconhecido nunca autoriza substituir a chave ou preencher preço novo silenciosamente. **Banco: sem coluna nova necessária para esta solução.**

## 7. P04-004 — Idempotência de estoque

### 7.1. Diagnóstico

Os POSTs de entrada/ajuste retornam 201/LoteView sem header de idempotência (`J:web/controller/EstoqueController.java:43–52`). Entrada pode ser aditiva no mesmo lote; repetir o payload é uma segunda entrada válida (`J:application/service/EstoqueService.java:74–102`). Ajuste/perda aplica delta novamente (`105–118`). Saldo e movimento são alterados pela mesma transação via `mover` (`68–71`); produto precede lote nos locks. Version de lote existe, porém não é pré-condição desses POSTs e não fornece idempotência.

Frontend envia sem chave (`F:src/app/features/estoque/services/estoque.service.ts:121–136`), bloqueia localmente durante envio e pede conferência manual após incerteza (`pages/entrada/entrada.component.ts:205–224`; `pages/movimento-form/movimento-form.component.ts:262–286`). Saldo conferido não identifica uma intenção específica. Os handlers locais classificam 0/5xx; a ausência explícita de 408 é lacuna a cobrir no contrato/estado unificado futuro, sem afirmar um incidente reproduzido.

A V1 não tem chave/hash de operação manual em `mov_estoque` (`B:src/main/resources/db/migration/V1__modelo_fisico_inicial.sql:195–227`). A unicidade produto+código de lote evita lote duplicado, mas não entradas duplicadas no lote existente.

### 7.2. Solução proposta

Reusar o registro enxuto de operação de 04.2 com namespace ESTOQUE por usuário/chave. Incluir subtipo ENTRADA/AJUSTE/PERDA e todo conteúdo efetivo no hash, de modo que mesma chave em endpoint/subtipo/alvo diferente conflite. Operadores distintos têm escopos distintos; no SaaS empresa precederá usuário. ID de lote não é chave suficiente de intenção: várias entradas legítimas no mesmo lote devem ser possíveis com chaves diferentes.

Canonicalização deve ser inequívoca: JSON de campos ordenados/tipados ou encoding com tamanhos; custo com duas casas exatas, datas ISO/null, UUID canônico, quantidade inteira, código/motivo normalizados **igual à regra aplicada**. Não concatenar texto livre com delimitadores ambíguos. Hash SHA-256 não é autorização e não contém segredo.

Execução: exigir ADMIN atual; bloquear usuário/operação antes de produto/lote; resolver replay concluído antes de revalidar elegibilidade de nova entrada. Para operação nova validar regras homologadas, aplicar saldo, persistir movimento e concluir journal com resultado imutável na mesma transação, com flush nos pontos necessários para constraints. Violação de unicidade concorrente exige rollback e nova transação para consultar resultado/hash; não continuar usando transação abortada. Entrada em lote existente continua aditiva para **outra** chave; produto inativo impede nova entrada e não impede perda/descarte autorizado.

Contrato proposto: Idempotency-Key obrigatório nos dois POSTs; 201 na primeira execução, 200 no replay; 409 para chave/conteúdo divergentes. Preferir resposta de operação contendo `operacaoId`, `movimentoId`, `loteId`, tipo/delta e dados históricos do lançamento, e, se necessário, `loteAposOperacao` explicitamente snapshot. Reconsultar saldo atual por GET. Devolver apenas o LoteView atual como replay não é uma resposta original estável e oculta a identidade do lançamento. Não incluir `repetido` variável dentro de um payload declarado imutável; status/header pode informar replay.

Banco previsto: extender tipos/checks da tabela de operação; FK única operação↔movimento manual (ou referência de movimento no journal com UNIQUE), garantia de uma conclusão por intenção e índices de consulta por operador/estado/data. Se usar vínculo em movimento, validar que somente tipos manuais o exigem e manter SAIDA/DEVOLUCAO vinculadas à venda. Não aplicar a nova obrigatoriedade retroativamente a movimentos históricos; migration de expansão admite origem histórica sem inventar chaves. Nenhum índice especulativo de saldo. Constraints de soma entre linhas continuam responsabilidade transacional e de reconciliação.

A alternativa de adicionar chave/hash só a MovEstoque é menor isoladamente, mas não guarda intenção pré-commit nem recuperação de tentativa não concluída. Duplicar esse mecanismo após 04.2 causaria duas fontes de verdade. Reaproveitar journal/Idempotencia e casos de uso concretos é suficiente; evitar superclasse genérica de serviços.

## 8. P04-005 — Dependências vulneráveis

### 8.1. Inventário e qualidade das evidências

**Não houve consulta externa, nova auditoria ou resolução de dependências.** A restrição de não acessar servidores remotos e de preservar frontend/arquivos foi aplicada também a registries/advisory APIs. Informação atualizada de vulnerabilidade/patch/suporte fica pendente para execução autorizada com acesso externo. Links existentes em evidências históricas não foram abertos e não são verificação contemporânea.

| Área | Inventário estático observado | Limite |
|---|---|---|
| Maven declarado | Boot parent 4.2.0/Java21; starters MVC/JPA/Security/resource-server/Validation/Actuator/Flyway; módulo Flyway PostgreSQL; driver runtime; MapStruct1.6.3/Springdoc3.2.1; testes MVC/Security/Testcontainers PostgreSQL | `B:pom.xml:5–82`; versões transitivas seguem BOM, sem resolver árvore nova |
| Build Maven | Wrapper3.3.4/Maven3.9.11 com checksum; compiler/MapStruct processor, Surefire com agente Mockito, Boot plugin | `B:.mvn/wrapper/maven-wrapper.properties:1–4`; `B:pom.xml:84–110`; plugins e JDK não cobertos pelo OSV histórico |
| JAR local, leitura de ZIP | 104 entradas `BOOT-INF/lib/*.jar`: inclui Boot4.2.0, Framework7.1.0, Security7.2.0, Hibernate7.4.15.Final, Jackson core/databind3.1.8, Flyway12.11.0, PG42.7.14, Tomcat11.0.27, Nimbus10.9.1, Logback1.6.6 | Fotografia do artefato local, sem executar nem reconstruir; não inventário completo de build/testes |
| Frontend direto runtime | Angular21.2.27; CDK/Material21.2.14; Inter5.2.8, Lucide1.89.0, Chart.js4.6.3, RxJS7.8.2, tslib2.8.1 | `F:package.json:24–37` |
| Frontend direto dev | build/CLI21.2.32, compiler-cli21.2.27, angular-eslint21.4.0, ESLint10.16.0, Playwright1.65.2, Tailwind/PostCSS4.3.5/8.5.34, TS5.9.3, Vitest4.1.12, jsdom28.0.0 e auxiliares | `F:package.json:39–58`; Node/npm históricos22.13.1/10.9.2 no README:19 |
| Lock frontend | lockfileVersion3; 718 entradas de pacotes além da raiz; 701 com dev=true, 17 sem dev=true; opcionais/plataformas incluídos | Contagem por leitura JSON de `F:package-lock.json`; não equivale a pacotes instalados neste SO nem ao grafo final do bundle |

O JAR contém `jackson-annotations-2.21.jar`, namespace preservado pelo Jackson3; não confundir esse artefato com ponte/databind Jackson2. Não foi observada razão estática para trocar mapper. Preservar contrato numérico estrito.

Backend: `REAUDITORIA_FINAL_BACKEND.md:109–114` registra consulta OSV em 07/12 para 150 JARs+processador, sem advisory naquela ocasião, com controle positivo; `IMPLEMENTATION_REPORT.md:431–447` explicita limites e observação de suporte do Validator. A suíte ganhou Testcontainers após essa auditoria (`IMPLEMENTATION_REPORT.md:645–650`). Logo, **essa consulta não cobre automaticamente toda a árvore de testes atual**. Não existe certificação atual de runtime/build/JDK/SO.

Frontend: `RELATORIO_FASE_03_BLOCO_06B.md:83–91` registra auditoria em 14/12; os JSONs salvos confirmam 18 registros de pacotes vulneráveis, 17 moderados/1 alto, zero runtime na consulta omit=dev (`F:artifacts/bloco-03-06b/npm-audit.json:829–845`; `npm-audit-runtime.json:1–20`). São evidências da rodada anterior, mesmo com a mesma data do diagnóstico; não uma consulta executada neste bloco. “18” não significa 18 CVEs distintas: vários registros são metapacotes/transitivos com múltiplos advisories.

### 8.2. Cadeias identificadas e correções candidatas

| Cadeia/pacote no lock | Evidência histórica/risco | Caminho de manutenção a avaliar |
|---|---|---|
| CLI21.2.32 → pacote21.5.1 → tar7.5.24; node-gyp12.4.0 também depende de tar | Auditoria marca tar alto; inclui escape por symlink/extrator e consumo de recursos. Lock:9969–9984; audit:449–464 e demais entradas de tar | Atualizar pais para versão suportada que resolva tar corrigido; não forçar tar major fora do range do pai. Evidência salva contém faixas <8.0.0 e <8.0.2: isso é limite histórico de advisory, **não escolha automática de versão8.0.2** |
| build21.2.32 → beasties0.4.1 → css-select6/css-what7 | Problemas reportados de seleção/serialização CSS e exaustão por nesting | Patch compatível do build/beasties que incorpore correção; verificar CSS crítico gerado e build real |
| CLI → pacote → npm-packlist10.0.4 → ignore-walk8 → minimatch10.2.6; sigstore4.1.1 → @sigstore/tuf4.0.2 → tuf-js4.1 → @tufjs/models4.1 → minimatch | Metavulnerabilidades moderadas propagadas; glob13.0.7 também inclui minimatch10.2.6 | Upgrade seletivo dos pais, confirmar todas as instâncias; atualizar só minimatch do topo não resolve cópias aninhadas |
| glob13.0.7 via cacache20.0.4 e @npmcli/package-json7.0.5 | Depreciação e advisories sobre ignore/expansão/validação de padrões | Revisar pais/ranges, não substituir API por suposição |
| Rolldown1.0.0-rc.4 via @angular/build e Gensync1.0.0-beta.2 via Babel | Pré-lançamentos transitivos existentes, risco de manutenção; não prova de vulnerabilidade por si só | Buscar cadeia estável oficialmente compatível; documentar exceção transitiva se fornecedor ainda a exigir |

Os 18 registros são @angular-eslint/builder, @angular-eslint/schematics, @angular/build, @angular/cli, angular-eslint, @sigstore/tuf, @tufjs/models, beasties, css-select, css-what, glob, ignore-walk, minimatch, npm-packlist, pacote, sigstore, tar e tuf-js. A enumeração é de evidência local; não atribui exploração ao runtime do ERP.

O JSON salvo sugere em vários `fixAvailable` downgrade para Angular18.2.21 ou mudança major de angular-eslint. **Não aceitar essas sugestões mecanicamente**. Não usar audit fix/force/legacy-peer-deps, overrides arbitrários ou migração de linha sem matriz oficial. Ordem proposta: consulta atual autorizada → matriz Angular/Node/TS/ESLint e Boot/Springdoc → patches dos pais → análise de alterações do lock/árvore → gates → eventual major somente com decisão própria e justificativa. Se não houver patch suportado, documentar risco residual concreto e submeter exceção humana antes de disponibilização.

### 8.3. Build e aprovação

Dev=true não significa irrelevante: CLI instala/extrai pacotes, compiladores/processadores executam código e podem alterar artefatos. Ambiente de build deve usar entradas confiáveis, isolamento, privilégios mínimos e nenhuma credencial de produção. Não recomendar executar teste malicioso com ambiente real. Revisar integridade do lock, scripts de instalação, plugins, JDK/Node/npm e binários nativos; não declarar que flags de audit omit=dev avaliam todos esses componentes.

`F:scripts/dependency-evidence.mjs:4–19` sobrescreve destinos 06B. **Não executá-lo como está no futuro bloco**: primeiro apontar a novo diretório autorizado de evidências 04.5A e preservar histórico. Backend: gerar árvore efetiva runtime/test/build quando autorizado, incluir Testcontainers/processor/plugins e consultar fontes públicas. Sem nova ferramenta obrigatória; justificar qualquer dependência/ferramenta adicional antes da adoção. Conferir suporte oficial na data de cada atualização, não repetir como fato atual o prazo OSS registrado em consulta histórica.

## 9. P04-006 — Identificação histórica de operadores

UUIDs atuais preservam autoria referencial, mas não o nome no momento do fato. DTOs de venda/pagamento/movimento retornam usuarioId/canceladaPor/estornadoPor sem nome histórico (`J:application/dto/VendaDto.java:46–54`; `RecebimentosService.java:65–67`; `J:application/dto/EstoqueDto.java:40–42`). `Usuario.atualizar` permite renomear (`J:domain/entity/Usuario.java:67–80`). Registro de updatedBy/updatedAt não é trilha de todas as mudanças nominais.

O frontend usa o nome **atual da própria sessão** quando o UUID coincide e “Outro usuário” nos demais casos (`F:src/app/features/vendas/vendas.component.ts:151–152`; `pages/venda-detail/venda-detail.component.ts:292–293`; `F:src/app/features/estoque/pages/movimentacoes/movimentacoes.component.ts:174–175`). Isso é consulta/apresentação atual, não identificação histórica. Nome da sessão também pode ficar desatualizado até revalidação.

Alternativas: enriquecer por lookup atual de usuário resolve legibilidade, mas perde fidelidade histórica e pode gerar N+1/abrir diretório de usuários a VENDEDOR. Event sourcing ou histórico completo de nomes seria desproporcional. **Recomendar snapshot nominal mínimo no momento do evento**, junto ao UUID já existente.

Eventos cobertos: venda confirmada, recebimento, cancelamento, estorno e movimentação, inclusive SAIDA/DEVOLUCAO. Capturar nome da fonte autorizada no servidor, na mesma transação e sob os locks de operador quando aplicáveis. Não confiar no nome enviado pelo frontend. Alterar nome/atividade depois não modifica snapshot; snapshot não serve de autorização.

Novas colunas propostas nos registros correspondentes: nome do autor da venda/recebimento/movimento e dos atos de cancelamento/estorno, limitadas ao tamanho da regra de usuário. Para o passado, **não preencher nome atual como se fosse histórico**. Manter NULL/origem histórica indisponível; opcional nome atual claramente rotulado, se houver necessidade e autorização, sem substituir snapshot inexistente. Backfill fiel só com fonte histórica demonstrada, ausente nesta análise.

DTO pode expor `operadorHistorico {id,nomeNoEvento,origem}` por evento; ativo/inativo atual só se necessário, explicitamente atributo atual e resolvido em lote. Evitar email, documento, telefone e dados da conta. ADMIN vê autores dos fatos que já pode consultar; VENDEDOR vê identificação mínima dos eventos autorizados nas próprias vendas e no histórico de estoque já compartilhado, sem permissão para listar usuários. Aprovar a exposição nominal do ator de recebimentos administrativos na venda própria e de estoque compartilhado.

Snapshots eliminam necessidade de query nominal por item. Não adicionar associação EAGER de usuário. Se houver enriquecimento atual opcional, uma consulta por conjunto de IDs/página, com repository/projeção de domínio independente de DTO. Medir SQL por 1/20/100 e preservar as medições históricas de listagem. No SaaS, UUID e autorização devem pertencer à empresa correta, mesmo se uma identidade tiver vínculos em várias empresas; não usar nome global de plataforma como autor de empresa.

## 10. P04-007 — Alertas de estoque

`EstoqueService.baixos` fixa página0/tamanho20/ordem por id; `alertas` fixa0/20 pela paginação padrão createdAt DESC/id (`J:application/service/EstoqueService.java:247–256`; `J:application/dto/Pagina.java:16–20`). Dashboard consulta ambas na transação REPEATABLE_READ e retorna totais (`DashboardService.java:36–52`). Há paginação no repository/DTO, mas **não parâmetros públicos para avançar essas três projeções**.

Regras a preservar: baixos = produtos ativos com soma vendável ≤ limite inclusivo configurado, incluindo produto sem lote com zero; vencido = saldo>0 e validade<hoje; próximo = saldo>0 e hoje≤validade≤hoje+7, incluindo produtos inativos nos dois alertas de lote. Hoje é São Paulo via Clock do servidor. Físico inclui vencidos/inativos; físico−vendável não é sinônimo de vencido. `LoteRepository.java:36–42`; `EstoqueService.java:59–60,251–255`; `F:RELATORIO_FASE_03_BLOCO_06A.md:29–36`.

Frontend consome GET/dashboard e enriquece IDs limitados, concorrência4 (`F:src/app/features/estoque/services/estoque.service.ts:86–118,152–158`); página de alertas não possui paginação efetiva (`pages/alertas/alertas.component.ts:55–84`). Dashboard mostra prévia3 dos primeiros20, corretamente explicitada; ausência de resultado nessa prévia não significa ausência no conjunto.

Alternativas: parâmetros independentes no dashboard tornariam endpoint financeiro pesado e acoplado à navegação; varrer páginas de lotes/calcular baixos no JS reproduziria negócio e não recuperaria contrato agregado. **Propor leituras específicas** GET `/estoque/alertas/baixo`, `/estoque/alertas/vencidos`, `/estoque/alertas/a-vencer`, reutilizando Pagina<Saldo>/Pagina<LoteView> em envelope pequeno com `dataReferencia`, `limite` ou janela quando aplicáveis.

page≥0, size1..100, padrão20; filtro `produto` opcional nos três, aplicado igualmente em conteúdo/count. Sem busca/sort arbitrários ou novo limiar editável na UI. Ordem fixa determinística: baixo por produto.id; alertas de lote por validade ASC/id ASC, priorizando vencimento e desempatando. Documentar mudança de ordem conscientemente. Offset é suficiente no volume atual; alterações simultâneas podem deslocar páginas entre consultas, sem promessa de snapshot entre cliques. Dentro de cada resposta, mesma referência de data e transação consistente para conteúdo/count. UI volta à primeira página ao filtrar e oferece atualização.

Dashboard continua resumo, delegando aos mesmos predicados/serviços e evitando divergência de regra. Não é necessário inserir seletor de período financeiro, notificações push ou limiar por produto. Novas consultas retornam somente página solicitada; enrich de produto continua limitado a IDs da página ou projeção explícita se justificado.

Índices atuais de lote por produto/id e graphs já existentes são reaproveitáveis (`J:domain/repository/LoteRepository.java:21–27`; V1:237). Não existe índice específico de validade/saldo na V1. A Fase2 mediu alertas/saldos e manteve índices após evidência (`B:RELATORIO_FASE_02_BLOCO_04.md:425–463,540–590`). **Não concluir que novo índice é necessário só por haver filtro**: medir consultas novas com 1/20/100, páginas profundas e distribuição sintética. Índice parcial `(validade,id) WHERE saldo_atual>0` é apenas candidato; agregação vendável por produto exige análise distinta e não é resolvida por um B-tree isolado de saldo. No SaaS, empresa será prefixo/filtro obrigatório do conjunto.

## 11. P04-008 — Consulta individual de lote

Não há GET `/estoque/lotes/{id}` no controller atual (`J:web/controller/EstoqueController.java:35–65`). A UI reconsulta a página de origem e procura o UUID; se o lote muda de página, exige nova seleção (`F:src/app/features/estoque/pages/movimento-form/movimento-form.component.ts:158–193`). Isso cria dependência desnecessária de ordenação/filtros, mesmo quando o identificador é conhecido. O repository já possui findById herdado, produtoId e consulta bloqueante por ID, porém leitura comum não deve usar PESSIMISTIC_WRITE (`LoteRepository.java:19–34`).

Recomendar GET `/api/v1/estoque/lotes/{id}`, autenticado ADMIN/VENDEDOR, retornando `EstoqueDto.LoteView` existente: id/produtoId/código/fabricação/validade/custo/saldo/version (`J:application/dto/EstoqueDto.java:35–37`). Custo já faz parte da leitura de lote para ambos os perfis; manter esse contrato não autoriza exibir margem em outras telas. UUID inválido400, ausente404, anônimo401. Futuro tenant alheio deve ser tratado como não encontrado sem revelar existência.

Serviço readOnly, conversão dentro da transação com OSIV false. Carregar produto junto quando necessário para DTO; medir 1 consulta com fetch/projeção específica se justificado. Não reutilizar a query bloqueante como atalho. UUID inexistente não exige buscar todos os lotes. A resposta é referência atual, não reserva de saldo ou permissão de mutação.

Frontend acrescenta `getLote(id)` com parse exato de custo/version, reconsulta seleção pelo ID e consulta produto por produtoId quando a apresentação precisar do nome. Integra detalhe/resumo, histórico e formulário de ajuste/perda sem reproduzir lista inteira. GET não determina se uma entrada incerta aconteceu: isso exige operação/movimento de 04.4. Sem edição/exclusão de lote e sem novo modelo de estoque. **Não requer migration ou índice além da PK para a consulta individual.**

## 12. Preparação para SaaS e decisões que evitam retrabalho

| Decisão da Fase04 | Exigência futura | Evitar agora |
|---|---|---|
| Sessão vinculada à identidade e contexto validado | Empresa, vínculo usuário↔empresa e perfil por vínculo; troca de contexto invalida geração e exige novo access contextual | Transformar ADMIN local em administrador global ou confiar em empresa enviada livremente no body |
| Journal/chave/resultado com autorização centralizada | Empresa em filtros/locks/UNIQUE/FKs, incluindo vínculo resultado↔empresa | Chave global sem escopo; usar sessão como proprietário permanente; persistir payload sensível por tenant no browser |
| Preço esperado/locks no produto | Catálogo/preço/estoque do tenant escolhido no servidor | Produto de outra empresa aceito por conhecer UUID; “consertar” com filtro apenas frontend |
| Snapshot nominal mínimo | Nome do ator no contexto de empresa; retenção e permissões | Lookup universal de usuário com email; backfill falso |
| Alertas/lote paginados por caso de uso | Predicados obrigatórios de empresa antes dos filtros opcionais e contagens | Filtro de tenant opcional que expõe conjunto global |
| Revogação e autorização no servidor | Suspensão/reativação de empresa, associação e assinatura; impedir novas escritas/renovação conforme política | Considerar JWT válido suficiente para empresa suspensa; retomar operações automaticamente na reativação |
| Limites/retensão de sessão e operação | Controle de custo por cliente no plano de R$9,90; limpeza indexada e limitada | Infraestrutura distribuída especulativa, payloads eternos, polling constante e auditoria nominal desnecessária |

Não criar Entidade Empresa, tenant_id vazio, vínculo fictício, assinatura, cadastro público ou painel da plataforma em 04.1–04.6. Há retrabalho futuro inevitável em constraints/índices/queries para incluir empresa; documentar onde, sem esconder isso atrás de TenantContext que não isola dados. Preparar métodos de aplicação para receber principal/contexto confiável e manter autorização centralizada é suficiente agora.

Na fase SaaS, decidir identidade global vs por empresa e membership antes de migrar usuários; plataforma deve ter autoridade separada de ADMIN da empresa. Onboarding automatizado substituirá bootstrap monoempresa, com transação/provisionamento próprios; cobrança e suspensão não devem ser encaixadas em regras de preço, saldo ou ledger. Leitura de histórico/recuperação durante suspensão exige política própria: não presumir acesso global nem apagamento. Nenhuma política de cobrança foi implementada.

## 13. Matriz de prioridades e dependências

| Pendência | Prioridade | Razão | Entrega/dependências |
|---|---|---|---|
| P04-001 | Alta | Continuidade e revogação por sessão | 04.1A→B→C; depende de topologia/política aprovadas |
| P04-002 | Alta | Duplicidade após perda de contexto/commit | 04.2A→B→C, após identidade de04.1; não depende de token continuar válido |
| P04-003 | Alta | Preço/total não confirmados pelo operador | 04.3; usa journal04.2 e locks existentes |
| P04-004 | Alta | Repetição aplica delta novamente | 04.4; reaproveita04.2 e preserva regras de estoque |
| P04-005 | Alta para gate de build; demais conforme triagem atual | tar alto no histórico; efeito possível sobre artefato | 04.5A primeiro, antes de novos builds de implementação; qualquer risco runtime atual muda prioridade |
| P04-006 | Média | Auditoria nominal fiel e minimização | 04.5B; coordenar captura com locks/auth04.1, sem depender de04.5C/D |
| P04-007 | Média | Acesso ao conjunto além20 | 04.5C; independente de escritas04.4; testar integração dashboard |
| P04-008 | Média | Reconsulta por ID conhecida | 04.5D; pequena, útil para UI04.4; não bloqueia idempotência backend |

Ordem de execução proposta: **aprovação do00 → 04.5A → 04.1A/B/C → 04.2A/B/C → 04.3 → 04.4 → 04.5B → 04.5D → 04.5C → 04.6**. Uma entrega complementar pode antecipar-se após autorização própria se não depender das demais. Cada sub-bloco possui aceite próprio e não libera comercialização isoladamente. Todas as escritas serão homologadas novamente na combinação final.

## 14. Plano definitivo de implementação

Todas as alterações desta seção são futuras. Organização plana por responsabilidade, DI por construtor, enums individuais, entidades encapsuladas, exceções de domínio sem HTTP e tradução em web permanecem obrigatórios. Documentar mudanças em README/contratos/modelo/IMPLEMENTATION_REPORT/relatório de cada bloco quando a escrita desses arquivos for autorizada. Migrations novas e progressivas; **V1 imutável**. Backend e frontend podem mudar juntos por contrato, sem prometer suporte a consumidor inexistente.

### 14.1. Bloco 04.1 — Autenticação e sessões

- **Objetivo/escopo:** sessões renováveis/revogáveis, cookie/CSRF/CORS, coordenação de abas, logout individual/global e manutenção das permissões atuais. Sem recuperação de senha, provedor externo, tenant ou assinatura.
- **Dependências/ordem:** aprovação de topologia/prazos e gate04.5A; A define contratos e modelo/backend; B integra frontend; C homologa concorrência/segurança completa. A/B são incrementos internos, só C libera a combinação.
- **Arquivos backend:** `config/SegurancaConfig`, `application/service/AuthService`, `UsuarioService`, `application/security/Operador`, `web/controller/AuthController`, DTOs/erros/OpenApiConfig; propostos `Sessao`, `TokenRenovacao`, repositories e serviço de sessão nos packages oficiais.
- **Frontend:** core/models/auth, AuthService/AuthSessionService/ApiScopeService, auth/api-error interceptors e contextos, guards, login/header; coordenador de renovação/abas pequeno, telas/ações de sessões próprias; não misturar geração de identidade com renovação do token. Harness/proxy de teste precisará exercer cookie Secure/CSRF fielmente.
- **Banco/contratos:** migrations de sessão/refresh/índices e revogação; endpoints/cookie/CSRF descritos em4.3; atualizar CORS DELETE; access sem sid recusado após corte. Nome de migration definido sequencialmente na implementação.
- **Riscos:** lock de sessão vs usuários, revogação revertida por exceção, cookie atrasado, falsa detecção de reutilização por abas, restrições de cookies/domínios, overhead do sid, mudança de comportamento de profile promotion/rebaixamento. Definir ordem usuário→sessão/token consistente com bloquearTodos, sem caminho inverso.
- **Testes/aceite:** emitir/validar token e prazos; refresh único; replay revoga família de forma durável; access sid revogado negado; logout/promoção/rebaixamento/inativação/reativação; CSRF/CORS/origem/cookies; duas abas e múltiplas requisições; sem token persistente/logs. Regressão de autorização de todos os módulos. Zero falhas bloqueantes.
- **Complexidade/divisão:** alta; A contrato/modelo/backend, B cliente/abas, C homologação real. Não somar tentativas como testes distintos.
- **Rollback:** aplicação e cliente voltam como par aprovado; parar tráfego antes de versão antiga que ignora sid; invalidar sessões e exigir login. Expansão de schema fica, sem DROP/desfazer V1. Se versão antiga não entende revogação, não apresentá-la como rollback seguro em produção. Validar restauração em destino separado se indispensável.
- **Commit/push:** aplicar critérios comuns14.8 após C ou checkpoint interno identificado; nunca publicar incremento só de cookie sem CSRF. Push somente sob autorização humana específica.

### 14.2. Bloco 04.2 — Recuperação de operações

- **Objetivo/escopo:** preparação imutável no servidor, lista/detalhe/consulta por chave, recuperação após login e correlação transacional. Venda/recebimento em A/B; cancelamento/estorno em C com resultado distinto de autoria. Sem operação offline, worker ou execução automática.
- **Dependências/ordem:** 04.1C; A backend/journal/atomicidade, B UI de preparação/recuperação e troca de usuário, C atos administrativos e testes cruzados. Definir schema de payload versionado para receber precoEsperado em04.3.
- **Backend/arquivos:** `VendaService`, `RecebimentosService`, `Idempotencia`, `VendaController`, DTOs/repositories existentes; propostos Operacao, enums/Repository/DTO/Service/Controller e projeção de listagem. Transações serão reorganizadas explicitamente para conclusão atômica, preservando locks.
- **Frontend/arquivos:** `features/vendas/services/{carrinho,operacao-financeira,vendas,financeiro-venda}.service.ts`, modelos, nova-venda/review/detalhe/diálogo financeiro, shared navegação, área pequena de operações próprias e fluxo pós-login. Auth central somente conecta identidade confirmada à consulta; nada é executado pelo login.
- **Banco:** journal/constraints e índices por proprietário/chave/estado/tempo, FKs/vínculos de resultado, TTL executável e tombstone; não apagar histórico das chaves existentes. Sem duplicar ledger financeiro.
- **Contratos:** novos POST/GET operacoes, pré-condição de preparação nos POSTs de venda/recebimento, consulta por chave/tipo/alvo, extensão formal aos atos administrativos noC. OpenAPI diferencia rejeição, consulta pendente, replay e estado atual.
- **Riscos:** commit separado do journal, classificação falsa de falha, migração do hash histórico, PII no corpo, pendências abusivas, expiry×execução, retries de duas abas e intenção pertencente a usuário anterior. Chave de sessão não pode virar dona permanente da operação.
- **Testes/aceite:** falhar antes/depois de preparação, durante flush/commit e perder resposta de cada etapa; reiniciar página/navegador e reautenticar; listar apenas próprias; recuperar mesma chave sem novo efeito; preço/estado podem mudar na recuperação e devem ser revalidados para operação ainda não concluída; ACK+GET falho não reenvia. GET vazio/403 de retry não apagam incerteza. Cancelamento/estorno preservam primeiro fato, resultado alheio é rotulado sem autoria falsa.
- **Complexidade/divisão:** alta, três sub-blocos necessários. AceiteA exige atomicidade real antes de UI; aceiteB cobre venda/recebimento; aceiteC encerra a pendência completa.
- **Rollback:** suspender novas execuções/preparações, preservar journal/chaves/conclusões e oferecer somente consulta até retomar par compatível. Nunca limpar tabela ou voltar para cliente que gere chave nova para pendência existente. Correção progressiva para estados desconhecidos, sem executar compensação financeira automática.
- **Commit/push:** por sub-bloco homologado com limites explícitos; liberar corte de contrato somente com cliente correspondente; condições14.8.

### 14.3. Bloco 04.3 — Consistência comercial de preços

- **Objetivo/escopo:** impedir venda em valor distinto da revisão; preço esperado obrigatório, comparação sob lock, revisão explícita do conflito e replay preservado. Sem cotação/reserva/descontos/preço manual.
- **Dependências/ordem:**04.2 completo; A contrato/backend/hash, B frontend/jornada real, sem distribuição separada do contrato incompatível.
- **Arquivos backend/frontend:** VendaDto.Item, EstoqueDto.Pedido, VendaService.agrupar/hash, EstoqueService.alocar, OpenAPI/testes; carrinho.models/venda.models, `saleBody`, CarrinhoService, revisão/nova-venda e utilitários exatos. Documentar mudança de BUSINESS_RULES/API_CONTRACT antes do corte.
- **Banco/contrato:** sem migration de Produto; preço esperado no payload versionado do journal e hash. Remover override público valorUnitario neste fluxo, com400 por omissão/tipo/escala inválidos e409/PRECO_DIVERGENTE por catálogo distinto.
- **Riscos:** usar campo de preço manual como expectativa, arredondamento, validar antes do lock, revalidar replay contra catálogo, conflito apenas após pagamento, canonicalização incompatível com registros antigos.
- **Testes/aceite:** dois caminhos de corrida preço×venda, alteração antes e durante espera de lock, múltiplos produtos/duplicatas/preços divergentes, cliente/anônima, pagamento inicial, limites19,2, replay após edição/inatividade/cancelamento e recuperação após perda de201. Diferença de preço não deixa qualquer efeito; aceite só após confirmação humana do preço novo.
- **Complexidade/divisão:** média, duas etapas curtas por dependência contratual; sem subprojeto de catálogo.
- **Rollback:** parar novas vendas, voltar backend/cliente/payload como conjunto capaz de preservar chave e histórico; pendências com formato novo não são executadas por versão velha. Não remover snapshot nem recalcular venda já concluída. Preferir correção progressiva; não reliberar silenciosamente contrato que aceita preço não confirmado.
- **Commit/push:** somente conjunto contrato/cliente validado ou checkpoints identificados não publicáveis;14.8.

### 14.4. Bloco 04.4 — Idempotência manual de estoque

- **Objetivo/escopo:** entrada/ajuste/perda recuperáveis, sem duplicar delta, preservando regras de lote/saldo. Reaproveitar journal04.2.
- **Dependências/ordem:**04.2C e regressão04.3; A backend/constraint/replay, B frontend e falhas reais. GET lote04.5D é conveniência para leitura, não dependência de atomicidade.
- **Arquivos:** EstoqueService/Controller/DTO, MovEstoque/Repository, Operacao e Idempotencia, OpenAPI; frontend EstoqueService, entrada, movimento-form, models/state/resumo/recuperação e shared navegação.
- **Banco/contratos:** expansão dos tipos do journal/vínculo único ao movimento manual; novos checks/índices justificados; preservar movimentos antigos sem chave. POSTs com chave/preparação obrigatórias,201/200/409 e resultado com movimento original separado de saldo corrente.
- **Riscos:** lote atualizado apresentado como resposta original, namespace separado por endpoint permitindo reuso indevido, operação commitada sem movimento ou vice-versa, saldo/versão antigos devolvidos como atuais, perda de permissões durante espera e inversão dos locks.
- **Testes/aceite:** mesma chave/corpo simultâneos geram um movimento/delta; corpo/endpoint diferente conflita; chaves distintas no mesmo lote somam legitimamente; código/custo/datas divergentes continuam rejeitados. Rollback tardio, recuperação após commit/resposta perdida/reload/logout, autorização atual, perda negativa, ajuste± e estoque insuficiente; reconciliar soma dos deltas e saldo em transação independente.
- **Complexidade/divisão:** média/alta, A/B necessários para homologar contrato e UI juntos.
- **Rollback:** suspender escritas manuais e preservar journal/movimentos; manter consulta, corrigir progressivamente. Não voltar endpoint não idempotente sobre pendências nem reexecutar delta por saldo visual. Schema de expansão mantido.
- **Commit/push:** A/B com evidência PostgreSQL e frontend correspondente;14.8.

### 14.5. Bloco 04.5 — Pendências complementares

Os quatro sub-blocos são entregas independentes, com autorização e relatório próprios. Manter toda mudança de dependência emA, evitando confundir regressão funcional com atualização da stack.

| Item | 04.5A — Dependências | 04.5B — Operadores | 04.5C — Alertas | 04.5D — Lote individual |
|---|---|---|---|---|
| Objetivo | Reduzir vulnerabilidades/build, com compatibilidade sustentada | Identificação histórica mínima e fiel | Navegar todo conjunto de alertas | Reconsultar lote conhecido sem depender da página |
| Dependências/ordem | Aprovação00 e acesso externo autorizado; primeiro gate de implementação | Após04.1 e coordenação com04.2/04.4 | Pode ser independente; executar apósD na ordem proposta | Pode antecederC; sem dependência de nova escrita |
| Backend | pom/BOM/Wrapper só se atualização justificada; adaptações compatíveis e testes; árvore efetiva | Venda/Pagamento/MovEstoque e serviços de captura; DTOs/projeções/consultas em lote | EstoqueService/LoteRepository/Controller e envelope de referência; Dashboard delega | Método readOnly/GET no EstoqueController/Service, fetch/projeção se necessário |
| Frontend | package/lock; scripts de evidências com novo destino; mudanças de API de tooling só necessárias | Modelos e autores em vendas/detalhe/pagamentos/movimentos | EstoqueService/models/state/página/paginadores; links do dashboard | EstoqueService.getLote; seleção/formulário/histórico/resumo |
| Banco | Nenhuma migration esperada; se ORM atualizado exigir mudança, parar e replanejar | Novas colunas de snapshots; NULL legado explícito | Nenhuma obrigatória; índice só após EXPLAIN das consultas novas | Nenhuma; PK existente |
| Contratos | Intenção é preservar; qualquer diferença precisa justificativa e revalidação | Objeto nominal histórico/origem; dados pessoais mínimos | GETs por tipo/page/size/produto e metadata de referência; ordenação fixa | GET/lotes/{id}, LoteView atual,400/401/404 |
| Riscos | Downgrade sugerido por audit, transitivo fora de range, Node/JDK/plugin não coberto, histórico sobrescrito | Backfill enganoso, nome atual tratado como passado, divulgação excessiva, N+1 | Predicados/count divergentes, janela de datas errada, inferência do físico, paginação local | Lock indevido na leitura, saldo visto como reserva, bypass de autorização futura |
| Testes | Árvores/auditorias atuais, suporte/matrizes, builds limpos backend/frontend, PostgreSQL e seis suítes reais se stack afeta runtime | Renomear/inativar ator, reenviar operação, origem legada, autor cancel/estorno, ADMIN/VENDEDOR; SQL1/20/100 | >20 e >100 registros, filtros/count/ordem, empates, hoje/+7/+8/vencido/null/zero/inativo/sem lote; SQL/plano | Existente/inativo/zero/vencido/UUID inválido/ausente/anônimo, DTO exato e reconsulta após mudança de página |
| Aceite | Nenhuma vulnerabilidade alta/crítica aplicável sem correção ou exceção humana formal; limitações/reachability registradas; nenhum gate necessário falho | Nome não muda após evento; passado não falsificado; permissão mínima e SQL sem crescimento linear | Todas as páginas acessíveis, regra idêntica ao resumo, limites válidos e UI acessível sem varredura global | Leitura por ID funciona nos fluxos e não escreve/edita/exclui |
| Complexidade | Média/alta, condicionada ao resultado de consulta atual | Média | Média | Baixa |
| Divisão adicional | Triagem→patch compatível→gates; major exige decisão própria | Modelo/contrato→apresentação e legado | Contrato→UI/medição | Não necessária, salvo impedimento real |
| Rollback | Restaurar manifests/lock e par de build previamente aprovado; versão vulnerável exige exceção/isolamento, não aprovação automática | Manter colunas/valores novos; reverter apresentação como conjunto, sem apagá-los | Reverter novo endpoint/UI como par; resumo segue; não mudar regras para contornar falha | Reverter uso do GET e endpoint como par, preservando demais funções |
| Commit/push | Relatório com advisories antes/depois e versões exatas,14.8 | Contrato/snapshots/testes juntos,14.8 | Backend/cliente homologados,14.8 | Mudança pequena integral com gates dirigidos,14.8 |

### 14.6. Bloco 04.6 — Reauditoria e homologação final

- **Objetivo/escopo:** verificar integração das oito pendências e regressões, corrigir apenas falhas autorizadas decorrentes e consolidar parecer pré-comercial técnico. Não é deploy, teste com dados reais ou autorização de produção.
- **Dependências/ordem:** todos os sub-blocos concluídos/aceitos; baseline atualizado identificado por commit/manifesto, sem trabalho desconhecido. Reauditoria dirigida às novas superfícies, sem repetir narrativas antigas como execução nova.
- **Arquivos/componentes:** testes/backend/frontend/harness e relatórios; produção apenas para correção demonstrada dentro do escopo aprovado. Evidências em novos destinos, sem sobrescrever fases anteriores.
- **Banco/contratos:** executar todas as migrations progressivas em base vazia e upgrade a partir daV1/população sintética; comparar OpenAPI e mapping/JPQL, constraints/índices e formato de hash. Nenhuma migration destrutiva como limpeza de teste.
- **Riscos:** passar controlados e falhar real, JAR de outra versão, repetir número971 como prova nova, credenciais em traces/logs, renovação escondendo estado incerto, gaps de retenção/tenant.
- **Testes/aceite:** gates completos isolados+PostgreSQL separados; frontend strict/lint/unit/build, Playwright controlado e seis suítes reais incluindo dashboard; cenários novos de abas/reload/crash/revogação/resultado perdido. Logs sanitizados e eventId; validação de frontend sem persistência sensível. Zero falhas/erros/skips de cenários obrigatórios. Quantidades reais novas documentadas sem meta artificial de contagem.
- **Complexidade/divisão:** alta; A regressão/segurança/contratos e B consolidação independente, apenas se volume justificar. Gates não são dispensados por subdividir.
- **Rollback:** sem nova superfície funcional; se falha integrada bloquear, suspender aceite e retornar ao bloco causador, mantendo evidências. Se migrations já aplicadas em homologação, preservar dados/estado e corrigir progressivamente; nunca ocultar falha com remoção de teste.
- **Commit/push:** freeze dos inputs, gates correlacionados ao conteúdo final, revisão humana;14.8. Disponibilização comercial continua dependendo de aprovação operacional separada.

### 14.7. Regras transversais de rollback

Rollback de aplicação não é rollback financeiro. Nunca apagar venda/pagamento/movimento ou reutilizar chave para desfazer uma tentativa. Toda mudança de estado usa operação de domínio autorizada, preservando primeiro fato/histórico. Migrations aplicadas não são editadas; expansão permanece no banco. Se uma reversão exigir restauração, fazê-la em destino independente, com autorização operacional, suspensão de escritas e reconciliação/RPO conhecidos. Não propor restaurar snapshot antigo por cima de transações recentes como rotina.

Contratos incompatíveis exigem corte coordenado e contenção de clientes antigos; versão velha de frontend não deve operar silenciosamente contra endpoint novo/antigo com garantias diferentes. Se não for seguro voltar sem perder garantia comercial, rollback significa suspender o caso de uso e aplicar correção progressiva.

### 14.8. Critérios comuns para commit e push futuros

1. Autorização humana explícita do bloco e das decisões de contrato/schema/política; revisão do diff concreto, sem arquivos de outro trabalho.
2. Objetivo/escopo atendidos, documentação/IMPLEMENTATION_REPORT atualizados quando autorizado; riscos/limitações e plano de reversão registrados. Fonte formatada, DI/encapsulamento/package oficial preservados.
3. Compilação/gates pertinentes aprovados e correlacionados aos inputs finais; PostgreSQL real nas mudanças transacionais, segurança e migrations. Sem testes ignorados para obter aprovação, resultados inventados ou artefatos de versão diferente.
4. Sem segredos, credenciais, dados reais, logs de token/payload, traces/HAR sensíveis ou evidências anteriores sobrescritas. Revisar o que será incluído no commit.
5. Commit local somente após autorização para commit; push é **aprovação distinta e específica**, com destino/branch conhecidos. Não pressupor push por aprovar plano ou implementação. Deploy/infraestrutura/branches/tags também dependem de autorização própria.

**Neste Bloco00: nenhum commit ou push foi executado e nenhum está autorizado.**

## 15. Estratégia de testes detalhada

Todos os testes desta seção são futuros. Reaproveitar a suíte existente, acrescentando cenários relevantes, sem replicar implementação em assertions triviais. Mocks validam política/estado; somente PostgreSQL real prova constraint, commit/rollback e contenção. Playwright controlado prova UX/contrato simulado; integração real prova o conjunto HTTP→segurança→serviço→banco.

| Pendência | Unitários/contrato | PostgreSQL real/concorrência/segurança | Frontend e Playwright |
|---|---|---|---|
|001| Clock nos limites, digest/expiração, sid/roles, DTO/headers/cookie/CSRF | Refresh simultâneo com uma geração vencedora, replay revogando família duravelmente, refresh×logout/edição/inativação; prazos e token anterior negado; CORS/preflight e ausência de vazamento | Single-flight, geração de identidade estável na renovação, usuário novo descarta respostas, abas/suspensão/foco, cookie HttpOnly não visível ao JS, logout em outra aba, refresh perdido e login exigido |
|002| Máquina de estados, canonicalização/escopos e retenção; ausência/GET não implica rejeição | Falhas antes/depois de cada commit, rollback tardio, execução×expiry, mesma intenção em conexões independentes; impossibilidade de domínio sem conclusão; propriedade por operador | Reload/fechar e reabrir contexto autenticado, logout/login mesmo/outro usuário, ACK+GET falho, 401/403 durante recuperação, duas abas executando mesma intenção sem novo efeito |
|003| Serialização exata/escala/limites/hash,400 e409 com detalhe mínimo | Preço alterado antes e depois da espera de lock; venda primeiro vs edição primeiro; vários produtos; rejeição atômica e replay após novo catálogo | Operador vê diferença e confirma novamente; parcial/anônima/integral, extremos monetários; perda de201 e replay original |
|004| Normalização/canonicalização inequívoca, subtipo/alvo/mesma chave | Replays simultâneos, unique/rollback, entrada aditiva legítima vs duplicata, ajuste/perda×venda/cancelamento; delta/ledger final independente | Timeout0/408/5xx, corpo inválido, fechar/reautenticar, replay com movimento original, leitura atual separada, VENDEDOR negado |
|005| Inventários/lock/relatório de auditoria válidos e data/escopo explícitos | Regressão de Security/Jackson/BigDecimal/JPA/JPQL/locks/Flyway/logging se stack muda | npm ci reproduzível quando autorizado; strict/lint/build/budgets; seis suítes reais com JAR novo correlacionado; advisories antes/depois |
|006| Snapshot/legado/mapeamento sem PII adicional | Renomear/inativar não altera fatos; cancel/estorno preservam primeiro nome/autor; consultas nominais limitadas por página | Nomes longos, legado indisponível, sem substituir por nome atual da sessão; permissões e logs sem dados pessoais |
|007| Predicados/código de paginação/envelope/ordem | >20/>100, empates, páginas finais, ativo/inativo/sem lote/saldo0; fronteiras de dataClock; count/SQL/EXPLAIN com massa sintética | Paginador/filtros reset, vazio/erro/loading, atualização e resposta obsoleta, preview3/resumo20 vs lista completa |
|008| GET/DTO/status/path/UUID | Leitura readOnly, fetch sem N+1, ausente/inativo/vencido/zero; nenhuma atualização de versão por GET | Reconsulta porID após deslocar página, ajuste/perda/histórico, custo/version exatos e geração de sessão |

Referências de regressão existentes: `T:integration/PostgresConcurrencyIT.java:197–459,485–820,853–899` cobre estoque, preços internamente coerentes, recebimentos, repetição e usuários; não prova o novo preço esperado ou refresh inexistentes. `T:integration/PostgresQueryMeasurementIT.java:104–105,166–167,226–227` e relatórioF2.4 documentam SQL/cardinalidade. `T:application/service/{VendaServiceTest,EstoqueServiceTest,RecebimentosServiceTest,AuthServiceTest}.java`, testes MVC/segurança/JSON e `PostgresRollbackAndFinancialIT` são bases. Frontend: specs de auth/stores/carrinho/financeiro/estoque e `F:tests/{auth,sales,financial,stock,dashboard,commercial}.spec.ts`, mais `tests/integration/real-*.spec.ts`.

Gates futuros previstos:

- Backend isolado: build limpo `./mvnw -o -B -ntp clean verify` se cache suficiente; se download necessário, autorização de rede antes, sem alegar aprovação offline inexistente.
- PostgreSQL separado: `./mvnw -o -B -ntp -Dtest='Postgres*IT' test`, Testcontainers17 descartável, Flyway/validate, falha explícita sem Docker. Novos ITs seguem convenção e organização existente. Confirmar colisões e nunca montar/consultar volume dev.
- Frontend: typecheck, lint, unitários, build/budgets; controlados e integração real auth/commercial/stock/sales/financial/dashboard. Preservar destinos antigos; preparar novos outputs antes de executar scripts atuais. Não reutilizar JAR de antes dos contratos como se validasse backend novo.
- Concorrência: workers/transações/conexões independentes, barreiras e observação de locks no PostgreSQL, timeouts limitados, propagação de erros, shutdown/finally e leituras finais fora das transações concorrentes. Sem sleep para substituir sincronização nem retries que escondam falhas.
- Navegador: requests com resposta perdida **depois de confirmar commit** e verificações independentes de recurso/ledger; duas páginas no mesmo contexto para abas/cookie, contexto separado para outro navegador. Cookies Secure/CSRF devem ser exercitados em topologia local fiel explicitamente autorizada, sem afrouxar produção para acomodar o harness.
- Segurança/observabilidade: capturas sanitizadas com valores sintéticos, sem Throwable/payload/token/identidade nos logs; um ERROR/eventId no500 inesperado conforme regra. Não gravar traces/HAR com cookies ou credenciais. Screenshots não são requisito deste diagnóstico; futuras capturas só se autorizadas no bloco correspondente.

## 16. Critérios de aceite consolidados

| Entrega | Condição objetiva de encerramento |
|---|---|
|04.1A| Contrato/modelo revisados; sessão/refresh/revogação/CSRF backend com testes isolados e PostgreSQL; nenhuma rotação que perca a revogação no rollback |
|04.1B/C| Cliente integrado; abas/logout/refresh perdido/perfil/revogação exercitados; memórias comerciais preservadas apenas na renovação da mesma identidade; nenhum token sensível persistido pelo JS |
|04.2A| Journal e domínio atômicos, imutabilidade/hash/escopos/expiração corretos; consulta por chave autorizada; legado identificado sem reescrever hashes |
|04.2B| Venda/recebimento recuperados após reload/login sem payload no browser e sem nova intenção implícita; rejeição definitiva distinta de desconhecido |
|04.2C| Cancel/estorno com referência durável real; primeiro fato preservado, resultado já existente não atribuído à tentativa nova; ACK+GET falho repete só leitura |
|04.3| Todo novo preço confirmado na UI é igual ao persistido ou há409 sem efeito; total exato e replay anterior preservado |
|04.4| Uma operação manual produz no máximo um movimento/delta; replay identifica original e não se confunde com saldo atual; recuperação e concorrência real aprovadas |
|04.5A| Consulta atual com escopos/data e árvore completa pertinente; patches compatíveis/gates aprovados ou exceção humana fundamentada; sem downgrade/force/override não aprovado |
|04.5B| Nome histórico preservado para novos fatos; passado indisponível explícito; permissão mínima e SQL constante por página |
|04.5C| Acesso completo por páginas, contagens/filtros/ordem corretos, regras/datas preservadas e resumo coerente; índices só com evidência |
|04.5D| GET porID autorizado/preciso/readOnly; reconsulta do formulário não depende da página; nenhum endpoint de edição/exclusão |
|04.6| Todos os gates obrigatórios combinados aprovados, evidências associadas ao conteúdo final e nenhuma falha bloqueante; ressalvas operacionais e decisão de disponibilização separadas |

## 17. Riscos e decisões que exigem aprovação humana

Antes de implementar, aprovar o resultado concreto deste diagnóstico e os seguintes pontos de produto/segurança:

1. Arquitetura de sessão híbrida vs sessão opaca única; sid verificado por acesso, política8h/24h, encerramento em mudança de perfil, sessão compartilhada entre abas e reautenticação após perda de refresh sem janela de tolerância.
2. Origem pública única e política de cookies/CSRF; qualquer opção cross-site implica nova avaliação. Infraestrutura/TLS/domínios não serão modificados por essa aprovação arquitetural.
3. Preparação durável obrigatória antes da escrita, retenção24h/7dias/tombstones, limites de pendências e UX de consulta/recuperação explícita; extensão real de correlação aos atos administrativos.
4. Remoção da capacidade de preço manual no contrato de confirmação e adoção de precoEsperado obrigatório. O frontend já não oferece preço manual, mas BUSINESS_RULES/API ainda o permitem.
5. Novo resultado de operação de estoque com movimento original, alterando o retorno LoteView isolado; corte coordenado sem compatibilidade artificial.
6. Exposição mínima de nomes históricos ao vendedor nos fatos que ele já consulta, retenção e tratamento transparente do legado. Não adotar backfill de nome atual como histórico.
7. Ordem proposta com04.5A antecipado, necessidade de acesso externo para auditoria atual e eventual exceção de risco quando não existir atualização compatível. Nenhuma versão corretiva foi homologada neste relatório.
8. Qualquer push, deploy, infraestrutura, cobrança ou multi-tenancy terá autorização própria. Aprovar este plano não executa nem aprova essas ações.

Riscos residuais: XSS ainda pode agir na sessão mesmo com HttpOnly; refresh estrito pode exigir novo login em falha legítima; abas legadas podem não ter lock de navegador; journal armazena dados comerciais e precisa de acesso/retenção; revogação não desfaz commits já autorizados; snapshots não recuperam fatos nominais antigos; migração SaaS ainda exigirá empresa em constraints/queries. Testes finitos não são prova universal de ausência de deadlock/exfiltração. A tarifa R$9,90 exige decisão comercial posterior sobre custos e operação; não foi feita simulação de infraestrutura ou margem.

## 18. Limitações da análise

- Análise estática dirigida, sem execução da aplicação, suíte completa ou testes novos. Nenhum comportamento novo foi validado experimentalmente. Os resultados437/534/971 e auditorias citados pertencem aos relatórios anteriores.
- Nenhum container iniciado, Docker consultado, banco de desenvolvimento acessado, dado real utilizado, `.env` real lido ou configuração local alterada. Não houve inspeção de servidores, registry/advisories externos, infraestrutura, terceiro projeto ou conta conectada.
- Não foi possível afirmar vulnerabilidades/patches/suporte **atuais** sem consulta externa, excluída deste recorte. Inventário do lock/pom/JAR local é evidência estática; auditoria salva é evidência histórica. Reachability, plugins/JDK/Node/SO e topologia produtiva exigem avaliação própria.
- Nenhum teste de carga, custo por assinante, TLS de produção, navegadores além do histórico Chromium, compliance legal, LGPD ou backup operacional foi homologado aqui. Não se fez auditoria geral repetida de tudo o que já foi aprovado.
- Referências de linha são do baseline atual. As propostas de endpoints/nomes/tabelas/prazos representam contratos recomendados para revisão, não recursos já existentes nem migrations criadas.
- Integridade criptográfica adicional cobre arquivos rastreados; não foi produzido manifesto completo de caches/arquivos ignorados. O frontend permaneceu somente leitura por todas as ações deste bloco.

## 19. Estado final dos repositórios

Conferência final efetivamente executada: branch/HEAD/tag iguais ao início, `git diff --exit-code` e `git diff --cached --exit-code` sem diferenças nos dois projetos; status backend com somente `?? RELATORIO_FASE_04_BLOCO_00.md`, frontend limpo. Os agregados SHA-256 dos146 arquivos backend e323 frontend são idênticos aos da seção2. A conferência é de integridade, não execução de testes funcionais.

| Projeto | Estado final da entrega |
|---|---|
| Backend | `master`, HEAD/tag de referência preservados; nenhum arquivo rastreado alterado; somente `RELATORIO_FASE_04_BLOCO_00.md` novo e não rastreado |
| Frontend | `master`, HEAD/tag de referência preservados; status limpo, nenhum arquivo rastreado alterado ou novo arquivo visível ao Git |

Nenhum código-fonte, teste, migration, dependência, lockfile, configuração ou documento existente foi alterado. V1 foi apenas lida. Não houve build, instalação, auditoria externa, screenshot, branch/tag, commit, push ou deploy. A única escrita deste trabalho é este relatório; nenhum arquivo intermediário foi produzido.

## 20. Próximo bloco recomendado e encerramento

**Submeter este relatório à análise humana.** Recomenda-se aprovar primeiro o plano e as decisões da seção17, tratar a cadeia de build no sub-bloco04.5A e iniciar o bloco funcional04.1 pelos contratos/backend de sessão. Se a numeração sequencial for condição do aceite, o gate de dependências deve ser explicitamente antecipado como pré-requisito de04.1, mantendo as mesmas responsabilidades e evidências.

O Bloco04.1 **não foi iniciado**. O frontend permanece inalterado. Encerrada a execução analítica do Bloco00, aguardando avaliação e autorização humana para qualquer implementação.
