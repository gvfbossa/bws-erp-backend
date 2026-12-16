# Fase 05 — Bloco 08B — Backend da contratação integrada

Implementação em 16/12/2026 conforme a decisão do
[Bloco 08A](RELATORIO_FASE_05_BLOCO_08A.md). A validação isolada passou. O gate
PostgreSQL 17 ficou bloqueado na inicialização do Docker. A compatibilidade
efetiva de Elements com assinatura mensal segue pendente de homologação externa.

## Alterações

- A V10 preserva tentativas V9 como hospedadas e grava o modo de cada nova
  tentativa. Elements compartilha Customer, reserva, chave idempotente e
  recuperação canônica com o checkout hospedado. Os dois modos bloqueiam
  tentativas paralelas entre si. A sessão aberta em Elements entrega o
  `clientSecret` somente após conferir tentativa, tenant, Customer, Price,
  ambiente, modo e autorização vigente. `BWSERP_STRIPE_URL_ELEMENTS` define
  o retorno HTTPS e habilita esse modo em uma integração Stripe habilitada.
- A credencial opaca de 30 minutos usa cookie restrito, antiforgery próprio
  e digest persistido. A família em `sessao` reutiliza as revogações da
  conta. A troca usa locks de usuário, credencial e assinatura, consome
  a credencial e emite a sessão comum na mesma transação.
- A confirmação usa a cobertura do ERP. Recusa e ação adicional vêm do
  Stripe.js e permitem retomar a sessão enquanto aberta. Tentativa incerta,
  vínculo sem fatura elegível e pagamento pendente têm consulta de andamento.
  A resolução de eventos, deduplicação, cobertura, carência, cancelamento,
  modalidades VIP e INTERNA e Customer Portal seguem o motor existente.

## Contratos

| Operação relativa a `/api/v1/assinatura/contratacao` | Resposta |
| --- | --- |
| `POST /acesso` | `200` com fluxo, usuário, expiração, antiforgery e cookies. Compartilha o limite do login. |
| `POST /checkout` | `200` com segredo da sessão Elements e expiração, `202` durante resolução ou `409` em conflito. |
| `GET` | `200` com estado e ações permitidas. |
| `POST /sessao` | `200` no formato do login após confirmação, ou `202` enquanto pendente. |

O contrato detalha recuperação pela sessão normal após uma resposta perdida,
confirmação em `/auth/me` e retomada das tentativas hospedadas. [API_CONTRACT.md](API_CONTRACT.md#fase-05--bloco-08b--contratação-integrada)

## Testes e pendências

- Build limpo e 330 testes direcionados em 14 suítes isoladas, zero falhas,
  erros ou ignorados. O recorte inclui segurança MVC e OpenAPI, autenticação,
  expiração, rejeição de replay e fluxo divergente, checkout, SDK Stripe
  simulado, cadastro, recuperação de senha e regras de assinatura.
- PostgreSQL 16.8 descartável em modo monousuário executou SQL V1–V10 com
  dados sintéticos inseridos na V9. Foram verificados o modo padrão do
  legado, sessões legadas e as restrições de modo, prazo, finalidade,
  formato e unicidade do digest. Esse ensaio foi SQL direto.
- `mvn -o -q -Dtest=PostgresStripeIT,PostgresFlywayIT -Dbwserp.stripe.habilitado=false test`
  compilou os testes e encerrou com oito erros de inicialização por falta
  de acesso ao Docker. Os cenários PostgreSQL 17 de Flyway, Hibernate,
  consumo concorrente, recuperação por refresh e revogação por senha
  aguardam execução com provedor simulado.
- A homologação externa deve confirmar recorrência mensal em Elements com
  o SDK e a versão de API vigentes, 3DS, recusas, retorno, leitura canônica
  da sessão e bloqueio pré-captura dos tipos de cartão excluídos. A entrega
  deste bloco se limita ao backend. A execução usou dados sintéticos, sem
  operações externas na Stripe, commit, push ou deploy.
