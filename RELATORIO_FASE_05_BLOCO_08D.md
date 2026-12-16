# Fase 05 — Bloco 08D — Homologação integrada da contratação

**Fluxo principal do Bloco 08D homologado.** Após os ajustes UX-008 e
UX-009, o operador aprovou os gates controlado e integrado-simulado e
confirmou a jornada automática no Stripe Sandbox. O lançamento comercial
permanece condicionado às pendências pré-comerciais e à autorização
específica. [08A](RELATORIO_FASE_05_BLOCO_08A.md) ·
[08B](RELATORIO_FASE_05_BLOCO_08B.md) ·
[08C](../../frontend/bws-erp/RELATORIO_FASE_05_BLOCO_08C.md) ·
[Contrato](API_CONTRACT.md#fase-05--bloco-08b--contratação-integrada)

## Resultado final informado pelo operador

| Gate | Resultado |
| --- | --- |
| Playwright controlado | Todos os cenários passaram após UX-008 e UX-009. |
| Integrado-simulado | Builds backend e frontend, PostgreSQL 17, HTTPS e cookies seguros aprovados. Playwright 1/1. Inbox deduplicada e reconciliada. Limpeza concluída sem remoção de volumes. |
| Stripe Sandbox | Contratação integrada, confirmação simulada, ativação da assinatura e redirecionamento automático ao dashboard aprovados sem intervenção manual. |
| Snackbar de sucesso | Aprovado nos testes automatizados. A confirmação visual manual ficou pendente para a Fase 06 (UX-009). |

A consolidação registra as evidências informadas pelo operador. Os testes
e o Sandbox não foram reexecutados nesta atualização documental.

## Ambiente e compatibilidade

- `HOMOLOGAR_STRIPE_F056.py` reaproveita o PostgreSQL 17 em tmpfs, o build
  offline, o preview HTTPS em loopback e o proxy de mesma origem. Configura
  `BWSERP_STRIPE_URL_ELEMENTS` para
  `https://127.0.0.1:4303/assinatura/contratacao/retorno`. A chave publicável
  `pk_test_…` é inserida somente na cópia descartável do Angular. Chave
  restrita/privada e segredo do webhook vão somente ao backend.
- O novo modo `integrado-simulado` usa o SDK Java e o adaptador do ERP contra
  uma fixture HTTP de loopback. No navegador, apenas Stripe.js e sua
  confirmação são simulados. A fixture entrega ao endpoint real uma
  assinatura inválida, a fatura antes da Checkout Session e uma duplicata.
  O gate verifica PF/PJ, a retomada da mesma tentativa, o isolamento antes
  e depois do pagamento, a cobertura e o dashboard sem novo login, VIP e
  INTERNA sem cobrança, e a conclusão de quatro eventos únicos na inbox.
- O frontend chamava `initCheckoutElementsSdk` com o script Clover, em uma
  linha diferente da API Java Endive. O carregador agora usa Stripe.js
  Endive. A confirmação também exigia a leitura e exibição do total do
  SDK. O frontend lê e exibe o total, valida BRL 990 centavos e informa na
  confirmação o e-mail usado no acesso comprovado quando a sessão Stripe
  ainda não tem e-mail. O backend cria o Customer apenas com metadados.
  [Versionamento do Stripe.js](https://docs.stripe.com/sdks/stripejs-versioning) ·
  [Inicialização de Checkout Elements](https://docs.stripe.com/js/custom_checkout/init) ·
  [Confirmação de Checkout](https://docs.stripe.com/js/custom_checkout/confirm) ·
  [Coleta de e-mail](https://docs.stripe.com/payments/quickstart)
- A documentação descreve `ui_mode=elements` e `mode=subscription` para
  preços recorrentes. O fluxo inicial com o Price de teste foi exercitado
  no Sandbox. O restante do ciclo de cobrança segue no roteiro pré-comercial.
  `allowed_payment_method_types=[card]` restringe o método. O bloqueio por
  funding antes da captura requer prova na configuração de risco do provedor.
  [Checkout Sessions](https://docs.stripe.com/api/checkout/sessions/create) ·
  [Filtros Endive](https://docs.stripe.com/changelog/endive/2026-09-30/remove-payment-method-types-checkout-sessions)

## Validações locais durante a preparação

| Verificação | Resultado |
| --- | --- |
| Backend, Maven offline `clean package` em pasta descartável | 504 testes isolados, 38 suítes, zero falhas, erros ou ignorados. |
| SDK Java → fixture local via transporte em memória/stdio | Aprovados serialização, criação, idempotência, retomada, leitura canônica e cálculo de cobertura sintética. Launcher da fixture compilado contra o JAR novo. |
| Frontend | Typecheck, lint, build de produção e 62 testes direcionados aprovados. Bundle inicial de 499,54 kB. Playwright descobriu o novo cenário integrado e os 14 cenários controlados. |
| `python3 HOMOLOGAR_STRIPE_F056.py integrado-simulado` | Tentado. Docker falhou na inspeção da imagem local, antes do banco e do navegador. As sondas independentes de TCP de loopback e inicialização do Chromium também retornaram `EPERM`. |

A preparação reaproveita as migrations, dependências e contratos REST. Houve
consulta à documentação pública. Nenhuma chamada à API Stripe, leitura de
credenciais privadas ou operação em produção, commit, push ou deploy ocorreu.

## Incidente externo — Checkout do ERP retorna 202

O operador confirmou `200` na criação Stripe com API
`2026-11-18.endive`, SDK Java 34.2.0 e sessão `elements/open`, ainda
`unpaid`. O ERP retornou `202` repetidamente, antes de montar o
Payment Element. A lista expandida tinha `object=list`, `has_more=false`
e um item. A quantidade solicitada era 1. A quantidade devolvida, o
formato e conteúdo de `price` e a forma do segredo permanecem
desconhecidos. O Dashboard mascara o segredo.

- A fixture anterior devolvia explicitamente um Price completo, quantidade
  1 e um segredo sintético alfanumérico com underscores. Ela omitia os
  campos nulos explícitos, `payment_status`, o total e os tipos de pagamento.
  A fixture e o teste novo reproduzem os campos confirmados. Os valores
  internos do item e do segredo usados no teste são sintéticos.
- O novo teste entrega JSON pelo transporte local do SDK Java. A sessão
  desserializa e o `ClienteStripe` entrega o `clientSecret` na criação e
  na consulta. `url`, `subscription`, `invoice`, `customer_details` e
  `customer_email` nulos e `payment_status=unpaid` não bloqueiam a entrega.
  Variantes sintéticas com quantidade nula, `price` textual ou Price
  divergente falham com `StripeIndisponivelException`.
- Após a chamada externa, `CheckoutService.executar` reagenda a tentativa
  ao capturar `StripeIndisponivelException` e retorna vazio. A reserva do
  checkout e a revalidação posterior da tentativa também podem retornar
  vazio. O controller traduz esse resultado em `202`. Como a reconstrução
  aceitava os campos confirmados, foi acrescentado o diagnóstico
  sanitizado descrito a seguir. Ele localizou a rejeição na validação
  de formato do segredo. As validações de vínculo foram preservadas.
- O frontend agora informa que está aguardando os campos de pagamento no
  `202` de preparação ou de retomada. A confirmação do pagamento usa sua
  mensagem própria após o envio. Foi incluída uma asserção de que o `202`
  pré-cartão deixa o formulário indisponível e não chama a confirmação.

**Testes direcionados.** Maven offline passou com 263 testes em
`ClienteStripeTest`, `CheckoutServiceTest` e `SegurancaMvcTest`.
O cenário do SDK com as variantes negativas foi reexecutado isoladamente.
No frontend, 8 testes de contratação e adaptador passaram, assim como
typecheck, lint e build (499,54 kB). A investigação usou transporte
sintético e o relato sanitizado do operador, sem chamadas externas.

## Diagnóstico temporário do HTTP 202

Ative apenas durante a reprodução autorizada no Sandbox.

```bash
python3 HOMOLOGAR_STRIPE_F056.py sandbox-autorizado "$config_f058d/stripe.properties" --diagnostico-202
tail -f "/caminho/exibido/checkout-202.log"
```

O harness imprime o caminho do arquivo privado `checkout-202.log`, modo
`0600`, e descarta os logs gerais como na rodada anterior. O arquivo
desaparece quando a rodada é encerrada. Para guardar evidência, preserve
apenas as linhas desse arquivo antes de encerrar. Cada `rodada=N` é um
contador local do processo para agrupar uma chamada de contratação
integrada. A instrumentação é opt-in, se limita ao ambiente de teste e às
chamadas diretas de preparação ou retomada no fluxo integrado.

- A última linha `etapa=checkout_202` indica reserva, sessão ou revalidação
  da entrega. As linhas anteriores na mesma rodada registram o motivo
  específico e os resultados booleanos das verificações. As comparações
  de tentativa, tenant, Customer e Price são registradas quando o serviço
  chega ao vínculo. Verificações posteriores a uma rejeição podem estar
  ausentes quando a validação termina antecipadamente.
- A inspeção da resposta HTTP bem-sucedida ocorre antes da desserialização
  do SDK. Ela registra a contagem de `line_items.data` (-1 quando ausente
  ou de outro tipo), `has_more`, quantidade e formato do Price do primeiro
  item. Quantidades que não são inteiros representáveis em `long` aparecem
  somente como categoria. `stripe_desserializacao_2xx` distingue a rejeição
  pelo SDK mesmo quando o provedor respondeu com sucesso.
- `sessao.client_secret_formato` emite apenas o booleano. A validação de
  `expires_at` registra se o instante foi aceito pelo adaptador e se ainda
  está no futuro na aplicação e na entrega. Os eventos de exceção usam
  categorias fixas, sem mensagens, causas, stack traces ou dados do
  provedor.

**Validação direcionada.** 267 testes em cinco suítes Maven offline
passaram, sem falhas, erros ou ignorados. O teste do serviço distinguiu
expiração e divergência de Price com a mesma resposta vazia, e conferiu o
silêncio por padrão e em modo live. A prova do Logback com a configuração
do harness confirmou arquivo `0600`, conteúdo restrito ao logger
dedicado e exclusão de logs gerais e exceções sintéticas. A CLI rejeitou a
opção fora de `sandbox-autorizado`. A homologação completa não foi repetida.
A captura posterior localizou a rejeição descrita abaixo.

## Correção do client_secret

Na rodada Sandbox do operador, todas as verificações anteriores passaram.
O critério `sessao.client_secret_formato=false` levou ao reagendamento
em `sessao_criacao` e, em seguida, ao `202 sem_sessao_utilizavel`.
A validação exigia `[A-Za-z0-9_-]{1,1024}`. A documentação pública
define o segredo de uma Checkout Session como uma string usada pelo
Stripe.js, sem especificar alfabeto, prefixo ou comprimento. O diagnóstico
não expôs o segredo e não distingue qual aspecto da regra anterior falhou.
[Objeto Checkout Session](https://docs.stripe.com/api/checkout/sessions/object#checkout_session_object-client_secret) ·
[Inicialização do Checkout Elements SDK](https://docs.stripe.com/js/custom_checkout/init)

O ERP agora repassa o valor opaco sem alteração. Para uma sessão Elements
aberta, continua exigindo uma string presente, não em branco e sem
caracteres de controle ISO. A vinculação da sessão e as demais validações
continuam em vigor. O diagnóstico mantém o mesmo critério booleano e segue
disponível para a próxima homologação.

A regressão com o SDK Java e transporte sintético falhou na validação
antiga. Após a correção, os testes verificam criação e retomada com
pontuação e fora do padrão anterior, passagem exata de um segredo
sintético acima do limite anterior, rejeição de valores ausentes, nulos,
não textuais, em branco ou com caracteres de controle e omissão do segredo
em sessão completa. Passaram 10 testes direcionados, sem falhas, erros
ou ignorados. A rodada Sandbox seguinte confirmou a resolução do `202`
de preparação e a montagem do Payment Element.

## UX-008 e UX-009 — Confirmação assíncrona

O operador confirmou no Sandbox a resolução do `202` de preparação, a
montagem do Payment Element, o pagamento de teste, a entrega `204` de
`invoice.paid`, `checkout.session.completed` e
`customer.subscription.created`, a ativação e o acesso ao dashboard após
consulta manual.

O polling anterior encerrava ao ver `PROCESSANDO` com `USAR_PORTAL`. A
janela de 60 s também podia se esgotar antes da reconciliação, cujo job
aguarda 60 s entre execuções. O `204` confirma a entrada durável do evento.
A cobertura exige a reconciliação. A rodada externa não registrou qual
condição encerrou a consulta.

A preparação mantém a janela de 60 s. Após confirmar o pagamento, o
frontend consulta a cobertura por até 150 s, cobrindo dois intervalos
nominais do job com margem. A espera respeita a validade da credencial,
com intervalo mínimo de 2 s e um GET por vez. A espera
continua com Portal disponível e após falha transitória do GET. Um
`202` explícito na troca permite voltar à consulta e aguardar autorização
do ERP. A troca conserva a validação da identidade em `/auth/me` e a
recuperação via refresh se a resposta se perder. O botão de consulta é
alternativa após a espera. Nenhum pagamento é reenviado. O snackbar
**Assinatura realizada com sucesso!** é aberto após a navegação concluída
ao dashboard com a mesma sessão autenticada.

Os 12 testes direcionados passaram. A regressão simula cobertura após
64 s, Portal disponível, falha transitória do GET e troca que inicialmente
responde `202`. Verifica uma única confirmação e o snackbar no overlay
mesmo após desmontar a tela de contratação. Outro teste renderiza a rota
`/dashboard` com o roteador Angular sem clique adicional. A suíte também
exercita o fim da janela e a perda de autorização. Typecheck, lint e
build passaram. O cenário Playwright foi ajustado e a tentativa de
execução neste runner parou antes do teste por `EPERM` no servidor local
(porta 4301). As aprovações posteriores do operador estão na seção
[Resultado final](#resultado-final-informado-pelo-operador).

## Comandos para o operador

**Gate local com provedor simulado.** Execute na raiz do backend, no host com
Docker local, imagem `postgres:17.12`, Chromium Playwright instalado, porta
4303 livre e dependências offline do [harness 05.6](RELATORIO_FASE_05_BLOCO_06.md#comandos-locais).

```bash
python3 HOMOLOGAR_STRIPE_F056.py integrado-simulado
```

**Stripe Sandbox, em rodada autorizada.** Use conta direta dedicada de teste,
o Price mensal BRL 990 e o Portal de teste descritos no
[roteiro 05.6](RELATORIO_FASE_05_BLOCO_06.md#roteiro-mínimo-da-validação-externa).
Confirme que as chaves, Price, Portal e listener pertencem ao mesmo sandbox.
Em terminal privado, crie o arquivo protegido e preencha-o em editor local.

```bash
umask 077
config_f058d=$(mktemp -d /tmp/bwserp-f058d-config.XXXXXXXX)
install -m 600 /dev/null "$config_f058d/stripe.properties"
```

```properties
BWSERP_STRIPE_CHAVE_PUBLICAVEL=<pk_test_ do sandbox>
BWSERP_STRIPE_CHAVE=<rk_test_ ou sk_test_ do sandbox>
BWSERP_STRIPE_SEGREDO_WEBHOOK=<whsec_ do listener autorizado>
BWSERP_STRIPE_PRECO=<price_ mensal BRL 990>
BWSERP_STRIPE_CONFIGURACAO_PORTAL=<bpc_ do sandbox>
```

Obtenha o segredo do listener conforme o roteiro 05.6, em canal privado.
Inicie o harness. Confira a impressão digital do certificado e confie nele
apenas no perfil descartável do navegador usado nessa rodada.

```bash
python3 HOMOLOGAR_STRIPE_F056.py sandbox-autorizado "$config_f058d/stripe.properties"
openssl x509 -in /caminho/exibido/frontend.crt -noout -sha256 -fingerprint
```

Em outro terminal, encaminhe os eventos da conta de teste à API exibida.
O listener deve entregar eventos snapshot `2026-11-18.endive` com
`livemode=false`. Confirme a versão antes de pagar e os códigos HTTP e
estados reconciliados na primeira entrega real. A saída inicial da CLI pode
conter o segredo e deve ficar fora das evidências.

```bash
api_f058d='http://127.0.0.1:<porta-exibida>'
eventos_f058d='checkout.session.completed,checkout.session.expired,invoice.paid,invoice.payment_failed,invoice.payment_action_required,customer.subscription.created,customer.subscription.updated,customer.subscription.deleted'
stripe listen --latest --skip-update --events-from @self --events "$eventos_f058d" \
    --forward-to "$api_f058d/api/v1/webhooks/stripe" >/dev/null 2>&1
```

## Registro para a Fase 06

| Item | Pendência |
| --- | --- |
| UX-007 | Termos de Uso, Política de Privacidade e condições da assinatura, com aceite obrigatório e versionado e adequação à LGPD. |
| UX-009 | Confirmar visualmente, em teste manual, a exibição do snackbar “Assinatura realizada com sucesso!” após a navegação ao dashboard. |
| UX-010 | Exibir spinner animado e mensagem de processamento durante a confirmação da assinatura, orientando o usuário a não atualizar a página. |

## Pendências pré-comerciais preservadas

- **Stripe Sandbox.** Concluir os cenários ainda sem evidência final no
  provedor, incluindo PF e PJ, recusa, 3DS, abandono e retomada da mesma
  sessão, retorno HTTPS com recarga completa e recuperação por nova prova
  de credenciais ou login normal. Confirmar a correlação entre Customer,
  tentativa, assinatura, fatura e período nos cenários restantes e a
  proteção do acesso por cobertura.
- **Isolamento, cobrança e ciclo completo.** Confirmar no Sandbox o
  isolamento entre dois tenants, VIP e INTERNA sem cobrança, os bloqueios
  pré-captura de débito, pré-pago e funding desconhecido em Elements,
  Portal e renovação, e os cenários restantes de idempotência, MRR,
  renovação, inadimplência, regularização, cancelamento e recontratação.
  [Critérios externos do Bloco 05.6](RELATORIO_FASE_05_BLOCO_06.md#critérios-externos-pendentes)
- **Segurança, infraestrutura e operação.** Preservar SEC-PRE-01–05,
  homologação da topologia e controles do ambiente alvo, segredos e
  contas permanentes, backup e restauração, recuperação de senha com
  SMTP/STARTTLS, políticas de retenção e os demais requisitos comerciais
  e operacionais. [Pendências de liberação comercial do Bloco 05.5](RELATORIO_FASE_05_BLOCO_05.md#pendências-de-liberação-comercial) ·
  [Backlog de segurança do Bloco 04.5A](RELATORIO_FASE_04_BLOCO_05A.md#2272-backlog-obrigatório-de-segurança-pré-lançamento)

A aprovação do fluxo principal encerra a homologação técnica desse
recorte. Os gates pré-comerciais e a decisão de lançamento permanecem
pendentes.
