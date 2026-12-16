# Fase 05 — Bloco 08A — Análise do redesenho da contratação

**Decisão proposta.** Usar Checkout Sessions em modo Elements com Payment
Element dentro do BWS ERP. Cadastro, pagamento e confirmação ficam na mesma
jornada. A adaptação fica no início da contratação e na entrega da sessão
ao navegador. A cobertura continua a ser confirmada pelo backend.

## Referência RecebeFácil

| Camada | Fluxo encontrado |
| --- | --- |
| Frontend | O formulário combina cadastro, plano e cartão. Um componente independente monta Stripe Elements para número, validade e CVC e chama `createPaymentMethod`. O cadastro envia o identificador do método de pagamento ao backend. O sucesso mostra snackbar e encaminha ao login após três segundos. A falha de pagamento tem mensagem própria. [Registro](../../frontend/recebefacil/src/app/auth/register/register.component.ts) · [Cartão](../../frontend/recebefacil/src/app/auth/card-input/card-input.component.ts) |
| Backend | `POST /rf/usuario/register` cadastra a conta, resolve o Price no servidor, cria ou reutiliza Customer, anexa o método de pagamento e cria a assinatura com `ERROR_IF_INCOMPLETE`. A resposta `201` depende do fluxo síncrono. Webhooks de fatura e assinatura atualizam o estado depois. [Cadastro](../facil-products/src/main/java/br/com/bws/facilproducts/modules/recebefacil/application/service/UsuarioRFService.java) · [Cliente Stripe](../facil-products/src/main/java/br/com/bws/facilproducts/core/application/service/stripe/StripeClient.java) · [Webhook](../facil-products/src/main/java/br/com/bws/facilproducts/core/application/service/stripe/StripeWebhookService.java) |

Reaproveitar o desenho de um formulário único, o componente Stripe isolado
com montagem e destruição explícitas, a seleção de Price no servidor e o
feedback contextual. Usar os controles PF/PJ, a política de senha 05.7 e os
componentes visuais já existentes no BWS ERP.

No RecebeFácil, o componente lê `_complete` interno do SDK e pode reutilizar
um `PaymentMethod` em cache após edição do cartão. O submit depende de
spinner e a cobrança síncrona pode separar o efeito remoto do rollback
local. `ERROR_IF_INCOMPLETE` não oferece continuação no navegador para
3DS ou processamento. O estado local é ativado por `active` e soma 30 dias
ao relógio local. O webhook consultado atualiza por Customer a partir do
evento recebido e não mostra registro durável de deduplicação. Há mensagens
brutas de erro e o cancelamento combina agendamento e cancelamento imediato.
Manter no ERP callbacks públicos do SDK, prazo da fatura canônica,
reconciliação durável, erros sanitizados e cancelamento pelo Portal. PIX,
dados bancários e planos do RecebeFácil pertencem ao outro produto.
[Fluxo de assinatura](../facil-products/src/main/java/br/com/bws/facilproducts/core/application/service/stripe/SubscriptionService.java)

## Mudança proposta no BWS ERP

1. **Cadastro e retomada na mesma página.** Manter o cadastro PF/PJ e a
   empresa pendente. A mesma submissão de interface solicita acesso restrito
   à contratação com as credenciais já preenchidas e as descarta depois.
   Se a resposta do cadastro se perder, a recuperação exige prova das
   credenciais antes de localizar ou retomar a contratação. A tela também
   oferece retomada para conta já cadastrada com cobertura bloqueada.
2. **Pagamento incorporado.** O backend reserva ou recupera a Checkout Session.
   O frontend monta o Payment Element com Stripe.js e o `clientSecret` da
   sessão, em memória. A página hospeda os campos seguros da Stripe com
   identidade visual esmeralda, sem encaminhar para a página hospedada de
   Checkout. Se o cartão exigir 3DS, processar o desafio pelo SDK e retomar na
   mesma jornada. PAN, validade e CVC ficam nos campos Stripe. O servidor
   resolve o Price de R$ 9,90 mensais, a quantidade unitária, o Customer e
   o tenant. A configuração pública do SDK é segregada por ambiente.
3. **Confirmação e autenticação.** Distinguir recusa, ação adicional e
   processamento. O callback da Stripe conduz a interface, enquanto as
   consultas de estado ao ERP têm prazo e frequência limitados. Ao confirmar
   a elegibilidade, trocar uma credencial temporária de contratação pela
   sessão comum do ERP e validar a identidade em `GET /auth/me` antes de abrir
   o dashboard. O caminho feliz elimina o snackbar com espera e o segundo
   login. Ao perder o contexto de autenticação, a retomada pede as
   credenciais novamente.

### Preservação da cobrança e da sessão

- Reaproveitar `TentativaCheckout`, reserva sob lock, chave idempotente
  persistida, Customer por tenant e metadados de empresa e tentativa na
  Session e Subscription. Persistir o modo de interface da tentativa em
  migração aditiva, com o modo hospedado para o legado. O modo permanece
  fixo durante retomadas, inclusive após timeout. Uma tentativa aberta ou
  incerta bloqueia cobranças paralelas e continua recuperável no mesmo modo,
  pelo fluxo legado quando ela já tiver sido emitida como hospedada.
  Uma recusa permite corrigir o cartão na sessão aberta, quando suportado.
  Uma nova tentativa depende da resolução da anterior.
- Adaptar `ClienteStripe` para validar a Session de ambos os modos. A leitura
  atual exige URL hospedada quando aberta. No incorporado, o `clientSecret`
  é entregue apenas ao navegador autorizado e somente para sessão válida.
  Preservar `WebhookStripeService`, a inbox deduplicada, o job e
  `CicloStripeService`. Evento assinado e leitura canônica continuam
  confirmando tenant, Customer, tentativa, assinatura, Price, captura
  elegível e período faturado. `complete` vincula a assinatura. A cobertura
  vem da fatura elegível e governa acesso, carência, cancelamento e MRR.
  Manter Portal, VIP e INTERNA conforme as regras atuais.
- Emitir uma credencial opaca curta de contratação em cookie HttpOnly,
  Secure e SameSite=Strict. Guardar apenas digest e vínculo ao ADMIN, tenant
  e contexto do fluxo, com expiração e consumo atômico na troca. Uma
  referência do fluxo pode detectar troca de contexto em outra aba. O
  Bearer de cobrança atual depende da elegibilidade e geração de acesso e
  perde autorização após a ativação. A credencial da jornada tem finalidade
  própria e só autoriza cobrança e a troca final. Na troca, revalidar perfil,
  atividade, vínculo e cobertura, e reaproveitar a criação de sessão,
  refresh rotativo e antiforgery. Vincular o CSRF ao contexto da jornada e
  revogar a continuação na saída, troca de senha ou perda de acesso. Usar
  mesma origem e allowlist nas mutações com cookies. Manter o access token
  em memória e validar a revisão da sessão antes de navegar. Se a resposta da troca se perder, tentar
  recuperar a sessão existente antes de pedir novo acesso.

O SDK Java local `34.2.0` expõe `UiMode.ELEMENTS` e `Session.getClientSecret()`.
Essa inspeção confirma a superfície do SDK. A combinação de parâmetros,
suporte a recorrência mensal, desafio 3DS, retornos e formato das leituras
canônicas em `2026-11-18.endive` exige prova futura em sandbox. O frontend
precisará do Stripe.js aprovado para essa fase. O bloqueio pré-captura de
débito, pré-pago e funding desconhecido precisa ser comprovado também no
Checkout incorporado, no Portal e nas renovações.
[Checkout atual](src/main/java/br/com/bossawebsolutions/bwserp/application/support/ClienteStripe.java)
· [Autenticação atual](src/main/java/br/com/bossawebsolutions/bwserp/application/service/AuthService.java)
· [Gate 05.6](RELATORIO_FASE_05_BLOCO_06.md)

## Contratos propostos

Rotas relativas a `/api/v1`. Os contratos atuais de cadastro `201` vazio,
Checkout hospedado, Portal, recuperação de senha e webhooks convivem durante
a transição.

| Rota aditiva | Entrada e resposta |
| --- | --- |
| `POST /assinatura/contratacao/acesso` | E-mail e senha com verificação de origem, CSRF e limite de login. Emite o cookie restrito e a referência do fluxo. Falha de credenciais mantém resposta genérica. |
| `POST /assinatura/contratacao/checkout` | Cookie e contexto do fluxo. Prepara ou recupera a mesma tentativa. `200` com `clientSecret` e `expiraEm` para uma sessão utilizável, `202` enquanto existe incerteza e `409` para condição incompatível. |
| `GET /assinatura/contratacao` | Consulta autenticada por cookie restrito, sem mutação. Retorna estado da jornada e ações permitidas para continuar, tentar novamente ou concluir o acesso. O estado de aprovação exige cobertura no ERP. |
| `POST /assinatura/contratacao/sessao` | Cookie, contexto e CSRF. Após confirmação, consome a credencial de contratação uma vez e responde no formato de `/auth/login`, com refresh e CSRF rotacionados. `202` enquanto aguarda confirmação. Credencial expirada ou consumida exige recuperação segura. |

Respostas da jornada usam `Cache-Control: no-store` e `ProblemDetail` para
erros. O cliente não escolhe identificadores de tenant, Customer, plano
ou assinatura. Senhas, `clientSecret`, tokens e dados de cartão ficam fora
de URLs do ERP, logs, telemetria e armazenamento legível por JavaScript.
[Contrato vigente](API_CONTRACT.md)

## Plano e testes após aprovação

1. **Prova de compatibilidade em sandbox autorizado.** Confirmar Session
   recorrente em modo Elements, Payment Element no site, 3DS, recusa,
   abandono e retorno no mesmo tenant. Conferir eventos, fatura, captura,
   defesa do tipo de cartão e retomada da mesma Session. Interromper se
   alguma exigência bloquear o uso dos contratos e da reconciliação atuais.
2. **Backend.** Adaptar a tentativa para os dois modos, manter a validação
   canônica e implementar a troca de sessão. Executar testes direcionados
   de contrato, CSRF, expiração, replay, concorrência, resposta perdida,
   reordenação de eventos e isolamento entre tenants. Exercitar a ausência
   de cobrança em INTERNA e VIP vigente, a conversão expressa após expiração
   do VIP e os locks e a idempotência em PostgreSQL descartável com provedor
   simulado.
3. **Frontend.** Implementar a jornada em uma página, com carregamento
   sob demanda do componente Stripe. Testar montagem, descarte, foco e
   responsividade, dupla submissão, recusa, 3DS, estado pendente, retomada,
   troca de sessão e navegação após `/auth/me`. Usar Stripe.js simulado
   nos testes locais e reservar os casos reais ao sandbox autorizado.
   Exercitar a integração nova e a retomada das tentativas hospedadas já
   abertas antes de ampliar o fluxo.

Análise estática dos projetos e do SDK local. Nenhum build, teste ou
operação externa foi executado. A implementação aguarda aprovação.
