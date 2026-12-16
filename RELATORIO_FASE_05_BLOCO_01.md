# Fase 05 — Bloco 05.1 — Fundação de assinaturas e administração da plataforma

## Entrega

- A V7 cria a assinatura 1:1, os campos de cobertura, carência, gratuidade e
  referências Stripe, a reserva de tentativas de Checkout e o escopo de
  sessão de cobrança. V1–V6 permanecem intactas. A empresa inicial reservada
  recebe INTERNA com o mesmo UUID e cadastro. As demais empresas legadas
  recebem COMERCIAL/PENDENTE_PAGAMENTO. Atividade administrativa, usuários e
  dados comerciais são preservados, com campos financeiros vazios. Cadastros
  PF/PJ continuam respondendo 201 e incluem a assinatura na transação.
- A V8 acrescenta SUPER_ADMIN, reserva de emails, proteção de identidade e
  auditoria. O bootstrap provisiona as duas contas em uma transação sob lock,
  com BCrypt e configuração externa. Reexecuções preservam as senhas.
  Colisões abortam sem promoção. Operações comuns e recuperação pública
  preservam as identidades permanentes. Com todas as variáveis de plataforma
  ausentes, o provisionamento fica desabilitado.
- Login, Bearer e refresh agora revalidam a elegibilidade. Renovação
  inadimplente admite carência de 72 horas após a cobertura paga. Cancelamento
  voluntário encerra o acesso no fim da cobertura. O ADMIN bloqueado ou
  pendente pode emitir um Bearer de cobrança de cinco minutos, sem refresh,
  para consultar exclusivamente a própria assinatura.
- As rotas de plataforma oferecem lista paginada com filtros, detalhe,
  indicadores por modalidade e situação, concessão e revogação VIP idempotentes.
  Conceder VIP ativa o cadastro pendente na mesma transação da auditoria.
  INTERNA, cobrança registrada e Checkout aberto/incerto impedem conversões
  incompatíveis. Revogação e expiração preservam dados e retiram a cobertura.
  A expiração vale no prazo e é materializada na auditoria pelo monólito.
- SUPER_ADMIN opera a plataforma e consulta a própria identidade em `/auth/me`.
  O acesso comercial continua sob os perfis do tenant. Os indicadores desta
  etapa são contagens. Veja os [contratos REST](API_CONTRACT.md#fase-05--bloco-051--assinaturas-e-plataforma).

## Validação em 16/12/2026

- Compilação Maven e compilação dos testes concluídas com Java 21.
- Gate direcionado com **357 testes isolados, zero falhas, erros ou ignorados**.
  Incluiu bootstrap, cadastro, vigência VIP, autenticação, segurança MVC,
  OpenAPI, encapsulamento, metadados JPA e compilação das consultas JPQL.
### Homologação externa PostgreSQL

A execução `run.Td4jbWk3`, de 16/12/2026, aprovou o gate do Bloco 05.1
em PostgreSQL 17.12 descartável. Os relatórios Surefire registram os
seguintes resultados. [Evidências da execução](target/f051-external/run.Td4jbWk3/build/target/surefire-reports).

| Suíte | Executados | Falhas | Erros | Ignorados |
| --- | ---: | ---: | ---: | ---: |
| `PostgresAssinaturasIT` | 5 | 0 | 0 | 0 |
| `PostgresContasPublicasIT` | 9 | 0 | 0 | 0 |
| `PostgresFlywayIT` | 4 | 0 | 0 | 0 |
| `PostgresMultiempresaIT` | 8 | 0 | 0 | 0 |
| **Total** | **26** | **0** | **0** | **0** |

O gate cobriu a migração da V6 e as sessões legadas, cadastro público,
bootstrap concorrente e proteção de contas permanentes, acesso de cobrança,
isolamento multiempresa, carência, cancelamento e operações VIP auditadas.

O bloco está homologado no escopo exercitado. Checkout, Portal, webhooks,
reconciliação Stripe e rotação das contas permanentes ficam para etapas posteriores.
