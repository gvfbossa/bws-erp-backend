# Fase 05 — Bloco 05.2 — Stripe e ciclo comercial

**Homologado localmente em 16/12/2026.** A homologação com a API Stripe em
ambiente de testes permanece pendente.

## Entrega

- Checkout hospedado de R$ 9,90 mensais por tenant. Uma unidade, cartão,
  sem trial, cupons ou conversão automática de moeda. A tentativa é registrada
  antes das chamadas. A sessão aberta é recuperada para retomada e a expirada
  é encerrada após confirmação canônica. Uma assinatura vigente bloqueia
  Checkout adicional e pode ser regularizada no Portal.
- O Portal recebe o Customer vinculado ao tenant autenticado. O cliente exige
  histórico de faturas, atualização do meio de pagamento e cancelamento no
  fim do período habilitados na configuração Stripe. A possibilidade de
  desfazer cancelamento agendado é oferecida pelo Portal conforme as condições
  da Stripe. Alterações de plano no Portal ficam bloqueadas.
- Webhook com validação de assinatura, prazo, ambiente e escopo da conta.
  Recepção e deduplicação persistentes. O agendador trata entregas repetidas,
  busca os objetos canônicos, reconcilia assinaturas periodicamente e
  reagenda eventos com vínculo ainda pendente. A leitura canônica e a
  revisão local protegem a assinatura vigente de entregas fora de ordem.
- A primeira ativação comercial exige confirmação de cobrança de crédito.
  A cobertura vem da linha da fatura do plano. A renovação inadimplente
  concede 72 horas após a cobertura paga. Regularização restaura a
  cobertura. Cancelamento voluntário encerra no limite pago, preservando
  tenant, dados e situação administrativa. O encerramento confirmado
  permite recontratação expressa. O retorno do navegador acompanha o estado.
- VIP vigente e INTERNA ficam fora da cobrança. A concessão VIP continua
  bloqueada para cobranças e tentativas incompatíveis. Após revogação ou
  expiração, o próprio ADMIN pode iniciar nova contratação, com registro
  da expiração antes da mudança de modalidade. O término do benefício por
  si só não inicia cobrança.
- O novo indicador soma 990 centavos por assinatura comercial ativa com
  cobertura paga vigente. Ele é exposto separadamente das contagens
  existentes e representa receita mensal recorrente contratada.

## Dependência e dados

O `pom.xml` fixa `com.stripe:stripe-java:34.2.0`, versão estável da linha
Endive, com suporte do fornecedor a Java 21. O cliente usa a instância
`StripeClient` e os serviços `v1()` gerados pelo SDK. A constante
`Stripe.API_VERSION` do JAR 34.2.0 identifica a API `2026-11-18.endive`.
A transitiva Gson fica sob o gerenciamento
do parent Spring Boot. O backend continua usando Jackson 3. [Release do SDK](https://github.com/stripe/stripe-java/releases/tag/v34.2.0), [Guia de migração da v34](https://github.com/stripe/stripe-java/wiki/Migration-guide-for-v34).

O Checkout usa `UiMode.HOSTED_PAGE` e `addAllowedPaymentMethodType(AllowedPaymentMethodType.CARD)`.
Foi verificada offline, com o SDK 34.2.0, a serialização de `ui_mode=hosted_page`,
`mode=subscription` e `allowed_payment_method_types=[card]`.

A V9 acrescenta campos de reconciliação na assinatura e na tentativa,
um índice único para assinatura externa no histórico de Checkout e a fila
`evento_stripe`. V1–V8 foram preservadas. A fila guarda ID, tipo,
referência, ambiente e dados de processamento. Payload bruto, cartão e
URLs de sessão ficam fora do banco. Os logs operacionais usam apenas
contagens e metadados técnicos.

O Checkout reserva a intenção sob o mesmo lock usado pela concessão VIP.
Usa chaves estáveis separadas para Customer e Checkout. POSTs Stripe são
repetidos somente nas primeiras 22 horas de uma tentativa. O Checkout tem
expiração fixa de 23 horas a partir da intenção. Depois da janela, consultas
canônicas tentam recuperar os objetos. Uma ambiguidade sem confirmação
permanece bloqueada para evitar outra cobrança. As consultas automáticas
recuperam tentativas existentes. [Idempotência Stripe](https://docs.stripe.com/api/idempotent_requests).

O preço configurado é conferido antes da criação. A cobertura só avança
com período de assinatura, preço e moeda válidos, fatura liquidada e pagamento
efetivamente capturado em crédito pela Stripe. Faturas zeradas, pagas fora da
Stripe ou incompatíveis aguardam política específica e ficam fora da
ativação. Estorno, contestação e emissão fiscal ficaram fora deste bloco.

## Configuração

| Variável | Valor ou regra |
| --- | --- |
| `BWSERP_STRIPE_HABILITADO` | `false` por padrão |
| `BWSERP_STRIPE_AMBIENTE` | `teste` por padrão ou `producao` |
| `BWSERP_STRIPE_CHAVE` | Chave de servidor do ambiente, com permissões para Customer, Checkout, Portal e leituras de faturamento |
| `BWSERP_STRIPE_SEGREDO_WEBHOOK` | Segredo do endpoint, separado por ambiente |
| `BWSERP_STRIPE_PRECO` | ID de um Price ativo, recorrente mensal, BRL 990 centavos |
| `BWSERP_STRIPE_CONFIGURACAO_PORTAL` | ID da configuração de Portal do ambiente |
| `BWSERP_STRIPE_URL_SUCESSO` | URL HTTPS fixa de retorno do Checkout |
| `BWSERP_STRIPE_URL_CANCELAMENTO` | URL HTTPS fixa de retorno após abandono do Checkout |
| `BWSERP_STRIPE_URL_PORTAL` | URL HTTPS fixa de retorno do Portal |
| `BWSERP_STRIPE_TIMEOUT_CONEXAO_MS` | 3000 ms por padrão, faixa 100–10000 |
| `BWSERP_STRIPE_TIMEOUT_LEITURA_MS` | 5000 ms por padrão, faixa 100–10000 |

Para a futura homologação, o endpoint direto da conta recebe eventos
snapshot `checkout.session.completed`, `checkout.session.expired`,
`invoice.paid`, `invoice.payment_failed`, `invoice.payment_action_required`
e `customer.subscription.created/updated/deleted`. Usar as URLs hospedadas
padrão `checkout.stripe.com` e `billing.stripe.com`. Confirmar no ambiente
Stripe a configuração que recusa pagamentos com débito, pré-pago ou fonte
desconhecida antes da captura. O tipo `card` do Checkout, sozinho, é mais
amplo que cartão de crédito. A configuração externa de Radar e seu eventual
custo ficam para a homologação autorizada. [Atributos de cartão no Radar](https://stripe.com/guides/radar-rules-101), [Configuração do Portal](https://docs.stripe.com/api/customer_portal/configurations/create).

## Endpoints

| Método e caminho | Resultado |
| --- | --- |
| `POST /api/v1/assinatura/checkout` | ADMIN próprio. URL e expiração em 200, ou 202 durante resolução. |
| `POST /api/v1/assinatura/portal` | ADMIN próprio. URL de sessão hospedada em 200. |
| `POST /api/v1/webhooks/stripe` | Autenticação Stripe. 204 após confirmação, 400 para requisição inválida, 503 se a confirmação durável falhar. |
| `GET /api/v1/assinatura` | Detalhe próprio com ações de cobrança disponíveis. |
| `GET /api/v1/plataforma/indicadores/receita-recorrente` | SUPER_ADMIN. Moeda BRL, número de assinaturas incluídas e receita contratada em centavos. |

## Validação em 16/12/2026

| Gate | Aprovados | Falhas | Erros | Ignorados | Evidência |
| --- | ---: | ---: | ---: | ---: | --- |
| Maven com Java 21, Stripe Java 34.2.0 e Gson 2.14.0 | 481 | 0 | 0 | 0 | [Surefire do projeto](target/surefire-reports) |
| PostgreSQL 17.12 descartável com Stripe simulado | 28 | 0 | 0 | 0 | [Surefire de `run.CXIHexBx`](target/f052-external/run.CXIHexBx/build/target/surefire-reports) |

O gate Maven exerceu os contratos MVC/OpenAPI, autorização de ADMIN,
retomada com chave estável, janela de incerteza, confirmação de liquidação,
validação da assinatura webhook, carência, regularização, cancelamento e
gratuidades. O gate PostgreSQL verificou concorrência em transações
independentes, exclusão mútua com VIP, deduplicação, eventos fora de ordem,
reativação e histórico.

Na primeira execução externa, `run.vz8IjfVk`, passaram 27 dos 28 testes.
A única falha ocorreu em `PostgresFlywayIT.v3AtribuiEmpresaAosDadosDaV2PreservandoRegistrosESessao`.
O teste esperava duas migrações após a V6, e o Flyway aplicou V7, V8 e V9.
A terceira entrada no histórico era a V9 de cobrança Stripe, prevista na
cadeia de migração. A correção substituiu a contagem pela verificação das
versões V7, V8 e V9, nessa ordem, e preservou as verificações de dados e
sessões legadas. O teste corrigido passou na repetição do gate.
[Falha anterior](target/f052-external/run.vz8IjfVk/build/target/surefire-reports/br.com.bossawebsolutions.bwserp.integration.PostgresFlywayIT.txt).

## Homologação com Stripe

A execução no sandbox Stripe depende de autorização. Ela deve validar preço,
Radar, cartão e 3DS, cancelamento e reversão no Portal, pagamento de fatura
e entrega de webhooks.
