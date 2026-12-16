# Fase 05 — Bloco 05.6 — Preparação da homologação integrada Stripe Sandbox

**Homologação local do Bloco 05.6 concluída.** O operador confirmou o smoke
integrado no host e o gate opt-in com PostgreSQL 17 real e provedor simulado.
O gate PostgreSQL aprovou os oito testes e descartou a base sem remover
volumes. A validação com Stripe Sandbox permanece pendente e fica reservada
ao responsável autorizado pela conta. O Bloco 05.5 permanece homologado no escopo
registrado nas seções [Gate local automatizado](RELATORIO_FASE_05_BLOCO_05.md#gate-local-automatizado)
e [Roteiro Stripe](RELATORIO_FASE_05_BLOCO_05.md#roteiro-stripe-para-execução-autorizada).

## Ambiente descartável

`HOMOLOGAR_STRIPE_F056.py` reaproveita `HOMOLOGAR_POSTGRES_F041A.sh` para
empacotar o backend com Maven offline e executar `start` e `stop` em um
diretório exclusivo `target/f056-external/run.<id>`. O Docker usa o socket local
e a imagem `postgres:17.12` já instalada, com `--pull=never`. O container tem
nome e labels próprios, diretório de dados em tmpfs e porta aleatória em
`127.0.0.1`. Antes de iniciar a aplicação, o script confirma versão 17,
identificador da rodada, usuário, nome da base e schema público vazio. Flyway
aplica as migrations existentes e o Hibernate valida o schema no startup.

O backend fica em HTTP numa porta dinâmica de loopback. O Angular é compilado
em diretório temporário com as dependências locais já instaladas. O preview
existente serve em `https://127.0.0.1:4303`, com fallback para as rotas do
Angular e proxy de mesma origem para `/api`. O certificado local tem SAN
para `127.0.0.1`. CORS usa essa origem exata e os cookies preservam `Secure`.
O smoke confere health, bootstrap de um ADMIN interno e dois SUPER_ADMIN,
fallback das três rotas de retorno e emissão do cookie antiforgery seguro
via proxy HTTPS. O smoke usa Stripe desabilitado.

O harness usa somente variáveis explicitamente definidas para cada processo.
Ele gera senhas, segredos locais e três endereços `example.invalid` para o
bootstrap. As contas ficam em JSON temporário com modo `0600`. Os arquivos de
runtime ficam em diretórios privados e o harness descarta stdout/stderr da
aplicação. A configuração externa de Stripe só é lida no modo autorizado e
chega apenas ao processo do backend. O `.env` de desenvolvimento ficou fora
da execução. Contratos, código da aplicação, V1–V9, dependências e infraestrutura
existente foram preservados.

## Comandos locais

O host de homologação precisa ter Python 3.9 ou superior,
Docker local com `postgres:17.12`, espaço para os builds, Bash, Bubblewrap,
Maven com cache offline em `~/.m2/repository`, Java 21, `psql`, OpenSSL, Node
compatível com o projeto e `node_modules` no frontend. A porta 4303 precisa
estar disponível. Os dois repositórios devem manter a disposição atual.

Execute na raiz do backend.

```bash
python3 HOMOLOGAR_STRIPE_F056.py verificar
python3 HOMOLOGAR_STRIPE_F056.py local
```

`verificar` executa o smoke e limpa a rodada ao terminar. `local` executa as
mesmas verificações e mantém os processos no primeiro plano para inspeção
manual, com a Stripe desabilitada. Ao iniciar, mostra as portas e os caminhos
do certificado e do arquivo de contas. Para inspeção pelo navegador, confie
apenas nesse certificado de loopback em um perfil descartável, após conferir
sua impressão digital. Remova essa confiança ao final da sessão.

```bash
openssl x509 -in /caminho/exibido/frontend.crt -noout -sha256 -fingerprint
```

`Ctrl+C` ou `SIGTERM` encerra os processos locais, elimina os arquivos de
runtime e descarta o container pelo nome exclusivo e pelo label da rodada.
Para uma interrupção forçada, confirme que a sessão e seus processos Java e
Node foram encerrados. Se sobrar o container, execute o `stop` indicado no
erro com o caminho exato da rodada. Depois do `stop` confirmado, remova apenas
o diretório privado dessa rodada, caso tenha restado. A limpeza não usa
`prune` nem remoção de volumes ou de recursos de outros projetos.

```bash
env -u DOCKER_CONTEXT DOCKER_HOST=unix:///var/run/docker.sock \
    bash HOMOLOGAR_POSTGRES_F041A.sh stop "$PWD/target/f056-external/run.<id>"
```

## Roteiro mínimo da validação externa

Execução pelo responsável autorizado pela conta Stripe, no sandbox dedicado,
com o harness já homologado no host. A rodada usa `sandbox-autorizado` e os
relógios em UTC real. O gate `ciclo-stripe-f056` é exclusivo do provedor simulado.

1. Confirmar conta direta e dedicada em modo de teste, `livemode=false`, Stripe
   CLI `1.56.4` e eventos snapshot `2026-11-18.endive`, versão já confirmada
   para a integração antes deste bloco. Preparar Price BRL `990`, mensal,
   intervalo e quantidade `1`, ativo, sem trial, cupons ou ajustes. Preparar
   Portal com histórico, pagamento de fatura, atualização do cartão e cancelamento
   ao fim do período, com troca de plano desabilitada. Confirmar os controles de
   funding para bloquear débito, pré-pago e funding desconhecido antes da captura,
   inclusive no Portal e em renovações. Conferir cartões de teste de recusa e 3DS.
2. Criar um diretório privado novo fora dos repositórios e um arquivo
   `stripe.properties` com modo `0600`. Inserir os valores num editor local
   protegido, sem exportar para o shell, passar em argumentos ou imprimir.
   Use uma chave de teste com as permissões mínimas exigidas pela integração.
   O segredo de assinatura deve corresponder exatamente à origem da entrega
   escolhida. Os valores abaixo são marcadores para preenchimento posterior.

   ```bash
   umask 077
   config_f056=$(mktemp -d /tmp/bwserp-f056-config.XXXXXXXX)
   install -m 600 /dev/null "$config_f056/stripe.properties"
   ```

   ```properties
   BWSERP_STRIPE_CHAVE=<chave de teste rk_test_ ou sk_test_>
   BWSERP_STRIPE_SEGREDO_WEBHOOK=<segredo whsec_ do listener de teste>
   BWSERP_STRIPE_PRECO=<Price price_ do plano de teste>
   BWSERP_STRIPE_CONFIGURACAO_PORTAL=<configuração bpc_ de teste>
   ```

3. Com o smoke local aprovado e a rodada Stripe autorizada, obter em sessão
   privada o segredo da CLI autenticada na conta de teste aprovada. `stripe listen --latest --print-secret`
   imprime um segredo, portanto capture a saída diretamente no armazenamento
   protegido caso use essa opção. Iniciar `sandbox-autorizado` com esse
   arquivo. O processo aplica `BWSERP_STRIPE_AMBIENTE=teste`, rejeita chaves
   `live` e define URLs HTTPS locais para Checkout e Portal.

   ```bash
   python3 HOMOLOGAR_STRIPE_F056.py sandbox-autorizado "$config_f056/stripe.properties"
   ```

4. Em outro terminal autenticado na mesma conta de teste, substituir o valor
   de `api_f056` pela API local exibida pelo harness e iniciar o encaminhamento.
   Confirmar a versão configurada e a conta de teste antes de pagar. O roteiro
   usa `--latest` na CLI `1.56.4`
   para a combinação já confirmada. Interromper a rodada se a entrega
   anunciar uma versão diferente de `2026-11-18.endive`.
   O encaminhamento usa loopback e preserva corpo e `Stripe-Signature`. A
   saída inicial da CLI pode conter o segredo. Mantenha-a fora das evidências.
   Na primeira entrega genuína do fluxo, confirme que o evento é snapshot
   com `api_version=2026-11-18.endive` e `livemode=false`, e que a API
   responde `204`. Confira a reconciliação no ERP antes de avançar para a
   próxima etapa.

   ```bash
   api_f056='http://127.0.0.1:<porta-exibida>'
   eventos_f056='checkout.session.completed,checkout.session.expired,invoice.paid,invoice.payment_failed,invoice.payment_action_required,customer.subscription.created,customer.subscription.updated,customer.subscription.deleted'
   stripe listen --latest --skip-update --events-from @self --events "$eventos_f056" \
       --forward-to "$api_f056/api/v1/webhooks/stripe" >/dev/null 2>&1
   ```

5. Exercite primeiro Checkout e ativação de um tenant, usando o segundo como
   controle de isolamento. Siga com a mesma assinatura no ciclo mensal de
   renovação, falha de renovação, regularização pelo Portal, cancelamento e
   recontratação. Confira idempotência e MRR ao longo da jornada. Registre
   os resultados na [lista de critérios externos pendentes](#critérios-externos-pendentes).
6. Ao concluir ou interromper, pare primeiro o listener e encerre a sessão
   local. Mantenha somente evidências sanitizadas de cenário, horário, código
   HTTP, estados, contagens e centavos. Descarte o arquivo temporário e a
   autenticação de teste conforme a rodada aprovada. Feche apenas recursos
   Stripe identificados como pertencentes à rodada, depois da conferência de
   evidências e respeitando a retenção da conta de testes. Fora desse escopo,
   obtenha autorização para mudanças nos recursos compartilhados.

## Critérios externos pendentes

Os itens abaixo exigem execução com o provedor real em sandbox. Criar pela UI
dois tenants dedicados, um PF e um PJ, com responsáveis,
documentos de teste, endereços e emails `example.invalid` distintos. O [fluxo
Playwright do 05.5](../../frontend/bws-erp/tests/integration/real-platform-055.spec.ts)
é a referência de cadastro e isolamento. Preservar os tenants para a sequência
de cobrança e manter um lote de evidências sem tokens, assinaturas de webhook,
URLs de sessão, payloads, dados de cartão ou hashes. Usar duas sessões de
navegador independentes e conferir também logout e troca no mesmo navegador.

| Cenário | Ação e critério de aceite |
| --- | --- |
| Conta, Price, Portal e webhook | Confirmar conta dedicada em modo de teste, Price mensal de BRL 990 centavos, recursos do Portal, eventos snapshot com `api_version=2026-11-18.endive` e `livemode=false`, entrega assinada aceita com `204` e reconciliação correspondente no ERP. |
| Checkout | Abrir como ADMIN pendente e confirmar R$ 9,90 mensais. Verificar login completo `401`, sessão restrita por 300 s, acesso comercial `403` e MRR inicial zero. Abandonar e tentar acesso direto à rota de sucesso. O estado segue pendente. Retomar em duas abas com a mesma sessão aberta, ou receber `202` enquanto a intenção é resolvida. Após expiração confirmada, obter uma nova sessão. |
| Ativação | Exercitar aprovação, recusa, 3DS e os tipos de cartão excluídos. Uma cobrança elegível confirmada via webhook `204` e reconciliação ativa somente o tenant alvo. Conferir uma única assinatura cobrável, cobertura do período faturado e novo login completo. Conferir +1 assinatura ativa e +990 centavos. Recusa, abandono e cobrança sem confirmação não ativam. Bloquear o gate se o provedor capturar cartão excluído. |
| Renovação | Na assinatura criada pelo ERP, aguardar uma fatura de renovação aprovada. Confirmar o avanço de `pagoAte`, acesso comercial contínuo e o mesmo MRR. Conferir uma captura para a fatura da intenção testada. |
| Inadimplência e recuperação | Na mesma assinatura, provocar falha real de renovação em teste. Acompanhar fatura, retentativas, `INADIMPLENTE`, `pagoAte` e carência de 72 h contada do fim pago. Conferir acesso antes do limite e bloqueio na fronteira exclusiva. Validar o indicador após a perda de cobertura. Regularizar a fatura de teste pelo Portal do tenant, conferir cobertura, novo login completo e preservação do catálogo. |
| Cancelamento | Agendar no Portal e conferir data de fim, acesso até o término e MRR durante a cobertura vigente. Reverter antes do prazo e verificar a retirada do agendamento no ERP e na Stripe. Agendar novamente, acompanhar término efetivo e confirmar bloqueio sem carência voluntária. |
| Recontratação | Após confirmação terminal da assinatura antiga, contratar novamente no mesmo tenant. Conferir identidade, histórico, catálogo e apenas uma assinatura cobrável vigente. O MRR volta uma única vez. |
| Idempotência e reconciliação | Exercitar requisições simultâneas de Checkout, retomada após resultado desconhecido e entrega repetida do mesmo `event.id`. Conferir uma intenção pagável, uma ativação, uma captura por fatura e ausência de incrementos extras no MRR. Exigir origem e assinatura válidas na reentrega. Se o listener disponível não permitir um replay verificável, registrar esse critério como pendente. |
| Isolamento multiempresa | Ativar A e confirmar que B permanece pendente e sem o Portal de A. Depois de ativar B, usar o mesmo SKU com nomes distintos, consultar o UUID alheio e obter `404`. Conferir Checkout e Portal no Customer do respectivo tenant, negar seleção do tenant pelo cliente e acompanhar que eventos de A não mudam cobertura, catálogo ou sessão de B. Confirmar que VIP e INTERNA não contribuem para o MRR. |
| Aceleração com Test Clocks | A aprovação local é da simulação. A aceleração fica pendente até comprovar o vínculo ao mesmo Customer da assinatura do ERP, Checkout e Portal hospedados e a sincronização do avanço com a reconciliação. O roteiro mínimo tem como referência o ciclo mensal real em sandbox. |

## Ciclo acelerado com Stripe Test Clocks

**Viabilidade condicionada ao Checkout hospedado e ao Customer Portal.** Há
suporte à associação na criação do Customer no SDK local `34.2.0`. O builder
de atualização não oferece o campo. O fluxo atual do ERP cria o Customer
sem `test_clock`. A análise foi feita nos fontes e no SDK locais. O
comportamento real das páginas hospedadas na conta de sandbox e na API
`2026-11-18.endive` permanece por verificar pelo responsável autorizado.
O modo externo já disponível cria o Customer sem `test_clock`. As etapas
abaixo descrevem os critérios de uma eventual prova acelerada.

### Customer e compatibilidade com as páginas hospedadas

- Usar um relógio Stripe por rodada e tenants novos no PostgreSQL descartável.
  Criar o relógio a partir do UTC real no início. No cenário local, o
  adaptador do SDK simulado acrescenta `test_clock` somente à criação de
  Customer feita por `ClienteStripe.criarCliente`. Preserva `bwserp_tenant`, a chave
  idempotente, a tentativa do ERP e o mesmo Customer em recuperação, Portal
  e recontratação. Conferir `livemode=false` e o `test_clock` esperado no
  Customer criado ou recuperado antes de prosseguir. O relógio fica definido
  para toda a rodada e o adaptador pertence exclusivamente ao código de teste.
- Começar com uma prova curta no ambiente autorizado. Usar o `customer`
  explícito do Checkout atual, completar uma sessão hospedada de assinatura
  mensal e conferir que a assinatura e a primeira fatura pertencem ao mesmo
  Customer sob simulação. Confirmar também a recuperação por Customer e por
  tentativa, a recuperação após resposta perdida e a listagem de faturas por
  assinatura usada na reconciliação. A disponibilidade dos métodos no SDK
  não comprova que o provedor aceite a combinação nem que suas buscas
  devolvam todos os objetos de simulação necessários ao ERP.
- Abrir o Portal pelo fluxo do ERP para esse mesmo Customer antes e depois
  de avançar o Test Clock. Conferir a sessão hospedada, atualização do meio
  de pagamento, histórico, pagamento de fatura aberta, agendamento de
  cancelamento e reversão. A geração da URL isoladamente é insuficiente.
  Confirmar também que o provedor aceita a expiração real da sessão Checkout
  ao recontratar com o relógio remoto adiantado. Se qualquer dessas operações
  for incompatível, registrar o ponto exato e o alcance parcial. Uma
  assinatura criada fora do fluxo não fecha a homologação integrada. Para o
  restante, manter o ciclo mensal real na conta de testes. Como o PostgreSQL
  atual usa tmpfs, uma rodada longa exige janela contínua ou decisão separada
  sobre persistência descartável.

### Relógios e sincronização

Os serviços reaproveitam `java.time.Clock`. O bean `relogioVigencia` é
qualificado e, no runtime normal, aponta para o mesmo UTC real já disponível.
O teste pode substituí-lo por um relógio que só avança em memória sem alterar
a injeção do relógio padrão. A vigência é usada em `CicloStripeService`, na
elegibilidade avaliada por `AuthService`, nas consultas e indicadores de
`PlataformaService` e nas verificações de elegibilidade em `CheckoutService`.
O fluxo usa as mesmas transações, locks e regras de correlação de preço,
Customer, tentativa e assinatura.

Manter UTC real para `Stripe-Signature` e sua tolerância de 300 segundos,
JWT, sessão, antiforgery, limites de requisições, fila de webhooks e as
reservas e a expiração da sessão Checkout. `CheckoutService` deve usar o
tempo de negócio para decidir se a empresa pode contratar e o tempo real
para montar `expires_at` e comparar os prazos da tentativa. Trocar o bean
global quebraria a validação de assinaturas de webhook e poderia confundir
perda de cobertura com expiração do token. A reconciliação periódica de
assinaturas usa o tempo de vigência para selecionar os ciclos vencidos. O
agendamento de disparos e o backoff da fila de webhooks seguem em tempo real.

1. Deixar o endpoint receber e persistir os eventos genuínos durante o
   avanço. No contexto de teste, controlar o disparo do consumidor agendado
   para evitar reconciliação antes de alinhar os dois relógios. O teste usa
   a rotina existente de `CobrancaStripeJob`, sem introduzir uma fila ou
   um agendador novo. Um `204` valida o recebimento, e a projeção definitiva
   depende da reconciliação.
2. Avançar primeiro o Test Clock da Stripe e aguardar, com timeout real,
   a confirmação de `ready` e do `frozen_time` retornado pelo provedor.
   Só então copiar esse instante para o relógio de negócio do ERP. Drenar
   o trabalho pelos caminhos de reconciliação existentes e conferir as
   faturas e a assinatura canônicas. A ordem evita concluir cedo um evento
   cuja fatura inicia depois do instante de negócio que o ERP ainda usa.
3. Comparar estado, cobertura, acesso e indicadores a cada passo antes de
   avançar novamente. Selecionar instantes UTC com precisão de segundos,
   incluindo o segundo anterior e o próprio limite exclusivo. Em caso de
   timeout, assinaturas divergentes ou evento faltante, suspender o cenário
   no último passo conhecido. O teste só permite avanços do relógio em memória.
   Para voltar no tempo, iniciar uma nova rodada descartável.

### Aceite dos cenários de ciclo

| Cenário | Evidência esperada |
| --- | --- |
| Renovação | Na assinatura criada pelo Checkout, avançar até a virada do período e aguardar a fatura elegível efetivamente paga. Conferir avanço de `pagoAte`, mesma assinatura e Customer, continuidade do acesso e MRR de 990 centavos para o tenant. Reentregar o evento em teste e confirmar ausência de nova captura ou incremento de MRR. |
| Inadimplência | Provocar falha real de renovação na Stripe de teste. Confirmar fatura tentada e em aberto ou estado equivalente canônico, preservar `pagoAte` e observar `INADIMPLENTE`. Acompanhar as retentativas para distinguir recusa persistente, regularização e encerramento remoto. |
| Carência de 72 horas | Conferir `carenciaAte = pagoAte + 72h`, acesso um segundo antes e bloqueio no instante exato, inclusive login, Bearer, refresh e acesso restrito à cobrança conforme o contrato. Usar credenciais válidas no UTC real para demonstrar a causa da rejeição. Verificar que encerramento remoto por inadimplência não encurta a carência e que a carência sem cobertura paga não contribui para o MRR. Quando a assinatura remota permanecer regularizável, pagar a fatura pelo Portal e confirmar novo login e preservação do tenant. |
| Cancelamento voluntário | Agendar pelo Portal, verificar cobertura até o fim pago, reverter antes do prazo e comprovar a retirada do agendamento. Agendar novamente e observar a fronteira exclusiva, sem carência. Após confirmação terminal, recontratar no mesmo Customer e tenant e conferir uma única assinatura cobrável vigente. |

### Isolamento e bloqueio em produção

O relógio controlável, a associação simulada de `test_clock` e o disparo
manual do consumidor existem em `src/test`. O JAR tem os dois relógios em
UTC real, sem rota, perfil ou propriedade para ativar a simulação. A troca
de relógio foi exercitada apenas em contexto de teste. A inspeção do JAR
comparou `BOOT-INF/classes` com a compilação principal e a de testes e
buscou referências à simulação no bytecode da aplicação. O SDK original
continua empacotado com suas APIs de teste, sem chamadas a Test Clocks pelo
código de produção do ERP.

O runner opt-in aceita apenas o provedor simulado no gate PostgreSQL do
harness. Uma futura rodada externa continua condicionada à conta Stripe de
testes e à prova de compatibilidade com Checkout e Portal. O runner local
rejeita configuração da Stripe e não oferece um modo para operar a conta.

## Consolidação da homologação local

| Verificação executada | Resultado |
| --- | --- |
| Sintaxe e formatação dos scripts afetados | `bash -n`, compilação sintática Python, Black, `node --check`, Prettier e `git diff --check` aprovados. |
| Configuração e guardas, com dados sintéticos | Uma configuração válida aceita e 12 entradas inválidas rejeitadas, incluindo chave live, variável fora da lista, duplicata, permissões incorretas, link simbólico, hard link, FIFO e caminho dentro do repositório. A sonda isolada aceitou a identidade esperada e rejeitou schema preenchido e a porta 5432. Isso exercitou os guardas, sem conexão PostgreSQL. |
| TLS e preview na preparação | Geração local e verificação OpenSSL com IP `127.0.0.1` e chave `0600` aprovadas. Fallback das três rotas e encaminhamento de método, rota e cabeçalho do webhook exercitados em HTTP e HTTPS com socket simulado. |
| Limpeza em falha | Teste isolado confirmou que uma falha de prontidão aciona `stop`. Na simulação de falha desse comando, os arquivos de runtime e credenciais foram removidos e a identificação foi preservada para recuperação. |
| Build backend | `package` do harness 05.6 em cópia descartável e Maven offline, `BUILD SUCCESS` com Java 21. Suites Maven fora desse empacotamento. |
| Build frontend | Build de produção em cópia descartável aprovado, `498,78 kB` iniciais e `125,25 kB` estimados, com `index.html` gerado. Suites Angular e Playwright fora deste gate. |
| Compatibilidade CLI | O binário instalado informou `1.56.4` e a ajuda local de `listen` confirmou as opções do comando. A consulta de versão anunciou checagem automática de atualização. Nenhuma captura de rede dessa consulta foi realizada. A API `2026-11-18.endive` foi adotada conforme a confirmação anterior, sem consultar conta ou entrega. |
| Tentativa inicial no sandbox de desenvolvimento | Bloqueada na inspeção da imagem. O launcher Snap não obteve a capability exigida e o binário Docker direto recebeu `permission denied` no socket local. A abertura de porta em loopback também foi bloqueada em sonda separada. |
| Gate local do Bloco 05.6 no host, confirmado pelo operador | Backend `BUILD SUCCESS`, build Angular aprovado com `498,78 kB` iniciais, PostgreSQL 17, bootstrap, retornos HTTPS e cookie seguro verificados. PostgreSQL descartado. Nenhum volume removido. Os resultados foram registrados a partir da execução informada, sem repetir o gate. |

### Implementação simulada e verificação de 16/12/2026

| Verificação | Resultado |
| --- | --- |
| `CicloStripeSimuladoTest` | 2 testes aprovados. Os serviços reais de Checkout, recepção de eventos e reconciliação foram exercitados com repositórios, transações e Stripe simulados. Cobrem ativação, renovação, manutenção de `pagoAte` após falha, carência exclusiva de 72 h, regularização, agendamento e reversão, cancelamento sem carência e recontratação com o mesmo Customer. O evento da assinatura antiga foi conciliado sem alterar a nova. A fila usou UTC real e a recontratação preservou a expiração da sessão no relógio real. |
| `AuthServiceTest` e `JwtSubjectMvcTest` | 23 testes aprovados. Cobrem login, Bearer e refresh com a janela real de sessão ainda válida no fim exato da carência, acesso restrito à cobrança, emissão de JWT no UTC real e regressões do slice MVC de JWT. |
| `StripeConfigTest`, `CheckoutServiceTest` e `ClienteStripeTest` | 11 testes aprovados. Cobrem o UTC padrão, a substituição apenas do bean qualificado no teste, a retomada do Checkout e a inclusão de `test_clock` na criação simulada, preservando metadados e idempotência. A recuperação rejeitou Customer associado a outro relógio e a criação rejeitou resposta live. |
| Maven e JAR publicável | `BUILD SUCCESS` em cópia temporária com Maven offline e Java 21. **36 testes, zero falhas, erros ou ignorados.** `BOOT-INF/classes` coincidiu em nomes e bytes com as 198 classes da compilação principal e não continha nenhuma das 90 classes de teste compiladas. O bytecode da aplicação não continha referências a `test_clock`, `setTestClock`, `RelogioVigenciaTeste` ou `StripeCustomerTestClock`. SHA-256 do JAR inspecionado `d61f35dfe2c7acc112976d7542519f5a90a49180dd65ff2ce32f3e0ffd27bccd`. |

As primeiras tentativas do gate direcionado apontaram problemas nas fixtures
de configuração do Spring e no tipo de retorno da busca do SDK. As fixtures
foram corrigidas e o gate final passou. A simulação não exercita persistência
e locks em PostgreSQL, entrega real de webhooks, cobrança, ou compatibilidade
do Customer com Test Clocks no Checkout e no Portal. O gate já aprovado no
host e as suítes amplas não foram repetidos.

### Gate opt-in de integração com PostgreSQL 17

O comando abaixo usa o harness existente, a imagem local `postgres:17.12`
e uma base nova em tmpfs. O runner em `src/test` exige o opt-in, o seletor
exato e o arquivo de conexão montado pelo harness. A sonda existente
confere o PostgreSQL 17 vazio e o identificador da rodada antes de Flyway.
O processo do Maven recebe ambiente isolado. A saída publica somente
contagens por suíte e estado da limpeza, sem logs brutos dos testes.

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh ciclo-stripe-f056
```

| Critério | Resultado desta revisão |
| --- | --- |
| Runner com provedor simulado | `StripeF056RunnerTest` aprovado, 3 testes, zero falhas, erros ou ignorados. A vigência avança antes do job existente. O relógio de segurança não acompanha o salto. As recusas de execução sem opt-in e com configuração de produção foram verificadas também pelo entry point JUnit, antes da conexão. |
| Evidências e limpeza | O harness foi exercitado com Docker e Surefire simulados. Em sucesso e falha, mostrou as contagens, omitiu o log bruto e executou a limpeza. |
| Artefato publicável | O `package` offline comparou as 198 classes principais com `BOOT-INF/classes`. Nenhuma das 94 classes de teste compiladas entrou no JAR. A verificação incluiu referências ao runner, opt-in, relógio controlável e Test Clock no bytecode da aplicação. |
| PostgreSQL 17 real no host, confirmado pelo operador | `PostgresCicloStripeF056IT` 1/1, `PostgresStripeIT` 2/2 e `PostgresAssinaturasIT` 5/5. **8/8 aprovados, zero falhas, erros ou ignorados.** PostgreSQL descartado. Nenhum volume removido. |

`PostgresCicloStripeF056IT` cobre a renovação com o job existente e verifica
no banco a expiração do Checkout e os instantes de recebimento e conclusão
do webhook em UTC real. A execução no host concluiu o gate que havia sido
bloqueado no sandbox pelo acesso ao Docker. Os resultados foram registrados a
partir da confirmação do operador, sem reexecutar testes ou realizar
operações externas.

### Reproduzir o gate simulado

Na raiz do backend, use Java 21 e o cache Maven local. Faça o build em uma
cópia contendo somente `pom.xml` e `src`, com settings mínimos, como no
gate executado.

```bash
umask 077
build_f056=$(mktemp -d /tmp/bwserp-056-ciclo.XXXXXXXX)
cp -a pom.xml src "$build_f056/"
printf '%s\n' '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"/>' > "$build_f056/settings.xml"
testes_f056=StripeConfigTest,CicloStripeSimuladoTest,AuthServiceTest,CheckoutServiceTest,ClienteStripeTest,JwtSubjectMvcTest
(
    cd "$build_f056"
    env -i PATH="$PATH" LANG=C.UTF-8 SPRING_MAIN_LOG_STARTUP_INFO=false \
        mvn -o -gs settings.xml -s settings.xml -Dmaven.repo.local="$HOME/.m2/repository" \
        -Dtest="$testes_f056" package
)
```

Para conferir a separação entre código publicável e teste no JAR gerado.

```bash
python3 - "$build_f056/target" <<'PY'
from pathlib import Path
from zipfile import ZipFile
import sys

target = Path(sys.argv[1])
prefixo = 'BOOT-INF/classes/'
principal = target / 'classes'
testes = target / 'test-classes'
with ZipFile(target / 'bwserp-backend-0.1.0-SNAPSHOT.jar') as jar:
    classes = {p.removeprefix(prefixo) for p in jar.namelist()
               if p.startswith(prefixo) and p.endswith('.class')}
    assert classes == {p.relative_to(principal).as_posix() for p in principal.rglob('*.class')}
    assert not classes.intersection(p.relative_to(testes).as_posix() for p in testes.rglob('*.class'))
    for nome in classes:
        bytecode = jar.read(prefixo + nome)
        assert bytecode == (principal / nome).read_bytes()
        assert not any(marca in bytecode for marca in
                       (b'test_clock', b'setTestClock', b'RelogioVigenciaTeste', b'StripeCustomerTestClock'))
    print(f'{len(classes)} classes de produção conferidas.')
PY
```

A homologação local cobre a integração com PostgreSQL 17 e provedor simulado.
A compatibilidade com a conta e as páginas hospedadas da Stripe permanece
no escopo da validação externa.
