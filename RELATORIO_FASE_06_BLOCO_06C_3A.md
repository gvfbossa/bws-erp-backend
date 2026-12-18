# Fase 06.6C.3A · Backend do direito de arrependimento

## Contratos HTTP

As rotas abaixo usam o prefixo `/api/v1` e `Cache-Control: no-store`. As rotas de assinatura aceitam Bearer de ADMIN ou Bearer restrito de cobrança. As rotas de plataforma exigem SUPER_ADMIN.

| Operação | Contrato |
| --- | --- |
| `GET /assinatura/arrependimentos/contratacoes` | Lista paginada de tentativas da própria empresa com assinatura Stripe vinculada ou sessão de Checkout aberta e identificada. Cada item traz `tentativaId`, `iniciadaEm` e `vinculada`. A data é a de início da tentativa e pode ser nula em registros legados. |
| `POST /assinatura/arrependimentos` | Recebe `{ "tentativaId": "<uuid>" }`. Confirma o recebimento após a transação com `201`, `Location` e protocolo. Repetir para a mesma contratação retorna `200` com o protocolo original e a situação atual. |
| `GET /assinatura/arrependimentos` e `GET /assinatura/arrependimentos/{protocolo}` | Listam as solicitações da empresa ou consultam um protocolo. O retorno inclui protocolo, tentativa, data UTC de recebimento, situação, datas das etapas e, após conclusão, resultado e fundamentação. |
| `GET /plataforma/arrependimentos` e `GET /plataforma/arrependimentos/{protocolo}` | Listagem paginada com filtro opcional `situacao` e detalhe administrativo. O detalhe inclui os atores, o ambiente e IDs Stripe disponíveis e a referência de reembolso registrada. |
| `POST /plataforma/arrependimentos/{protocolo}/analise` | Passa de `RECEBIDA` para `EM_ANALISE`. Repetições durante a análise conservam o primeiro analista e o instante original. |
| `POST /plataforma/arrependimentos/{protocolo}/conclusao` | Requer `EM_ANALISE`, `resultado` e `fundamentacao` de até 1.000 caracteres. Resultados `ACOLHIDA_COM_REEMBOLSO`, `ACOLHIDA_SEM_REEMBOLSO` e `NAO_ACOLHIDA`. Somente o primeiro exige `referenciaReembolso` Stripe no formato `re_…`. A mesma conclusão reenviada pelo mesmo operador é idempotente. A conclusão registra o resultado administrativo informado, com evidência conferida pelo operador no painel. |

As listas usam `page=0` e `size=20` por padrão, com máximo de 100 itens. Um identificador inexistente ou de outra empresa retorna `404` nas rotas do ADMIN. Entrada inválida retorna `400`. Tentativa sem sessão de pagamento identificável, transição incompatível ou referência de reembolso já usada retorna `409`. O pedido dispensa justificativa e a análise do prazo cabe à administração.

## Persistência e auditoria

A V14 cria `solicitacao_arrependimento`. Chaves estrangeiras compostas vinculam a empresa, o solicitante, a assinatura e a tentativa de Checkout. O protocolo é único por tentativa e a recontratação tem sua própria tentativa. O cadastro serializa solicitações sob o lock existente da assinatura depois da revalidação do ADMIN. As transições bloqueiam a linha do protocolo e conservam os atores e instantes UTC de análise e conclusão. A operação registra o pedido e a decisão administrativa, sem chamadas Stripe nem alteração de cobertura, cobrança ou cancelamento convencional.

## Procedimento administrativo

1. Abrir o protocolo em plataforma e iniciar a análise. Confirmar a empresa, a tentativa, o ambiente Stripe e a assinatura correspondente. Conferir a prova de contratação, as faturas e os pagamentos daquela assinatura. Usar as datas efetivas do caso para avaliar a hipótese legal. [CDC, art. 49](https://www.planalto.gov.br/ccivil_03/leis/l8078compilado.htm)
2. Quando cabível, atuar de imediato no painel Stripe para cancelar a assinatura correspondente e impedir cobranças futuras. Conferir faturas abertas, tentativas de cobrança, prorrata e fatura final antes de confirmar. Verificar se já houve estorno ou reembolso para evitar repetição. Impedir o lançamento de pagamento ainda não concluído ou executar o reembolso manual aplicável e acompanhar o estado no painel. [Decreto nº 7.962/2013, art. 5º](https://www.planalto.gov.br/ccivil_03/_ato2011-2014/2013/decreto/d7962.htm) · [Cancelamento na Stripe](https://docs.stripe.com/billing/subscriptions/cancel) · [Reembolsos na Stripe](https://docs.stripe.com/refunds)
3. Conferir a reconciliação da assinatura pelo fluxo Stripe já existente e verificar a cobertura resultante no ERP. Manter a solicitação em análise enquanto houver confirmação pendente ou divergência. Registrar a conclusão com fundamentação redigida para o contratante, sem dados pessoais, detalhes de cartão ou credenciais. Para declarar reembolso, conferir sucesso e valor no painel e registrar a referência `re_…`. [Acompanhamento de reembolsos na Stripe](https://docs.stripe.com/refunds)

### Checkout aberto sem assinatura vinculada no ERP

1. Usar o `stripeSessionId` do protocolo no ambiente Stripe correspondente. Consultar o estado atual da sessão e verificar se ela já gerou assinatura, fatura ou pagamento. A falta de vínculo local exige essa conferência, pois a reconciliação pode estar pendente.
2. Se a sessão ainda estiver `open` e a análise indicar interromper a contratação, expirar manualmente aquela sessão por meio operacional autorizado e confirmar o estado `expired`. Se a expiração falhar por mudança de estado, consultar a mesma sessão novamente. Se ela já estiver `complete` ou houver cobrança associada, tratar somente a assinatura e os pagamentos vinculados àquela sessão. [Expiração de sessão de Checkout na Stripe](https://docs.stripe.com/api/checkout/sessions/expire) · [Estados do pagamento na Stripe](https://docs.stripe.com/payments/paymentintents/lifecycle)
3. Acompanhar a reconciliação da tentativa no ERP e manter o protocolo em análise enquanto houver pagamento em processamento ou divergência. Registrar `ACOLHIDA_SEM_REEMBOLSO` quando o pedido for acolhido e a conferência confirmar ausência de valor a restituir. Se uma contratação posterior estiver ativa, preservar sua sessão, assinatura e cobertura. [Acompanhamento de reembolsos na Stripe](https://docs.stripe.com/refunds)

## Testes e pendências

- Build limpo Java 21 com 279 testes direcionados aprovados, zero falhas, erros ou ignorados. Cobertura isolada inclui autorização, contrato de protocolo, escopo da empresa, repetição, tratamento de contratação antiga, transições e regressões de assinatura e Checkout.
- PostgreSQL 16.8 descartável em modo single-user aplicou V1–V14 em SQL e confirmou persistência, unicidade, integridade multiempresa e exigência de referência para conclusão com reembolso.
- O gate PostgreSQL 17 foi concluído com sucesso no host, conforme informado pelo responsável pelo projeto. A tentativa anterior no ambiente restrito está registrada abaixo.
- Pendentes a interface em **Minha assinatura** e na administração, as notificações por e-mail do 06.6C.3B e a homologação operacional do procedimento Stripe em ambiente de teste. A confirmação deste bloco é a resposta HTTP com protocolo. Os ensaios usaram dados sintéticos.

### Reexecução da homologação técnica em 18/12/2026

| Verificação | Resultado |
| --- | --- |
| Docker e Testcontainers | O cliente Docker via Snap falhou por falta de `cap_dac_override`. A consulta direta ao socket retornou `Operation not permitted`. O Testcontainers não encontrou um ambiente Docker válido. |
| Gate PostgreSQL 17 no ambiente restrito | `PostgresArrependimentoIT` e `PostgresFlywayIT` foram acionados. O Maven reportou dois e cinco erros de inicialização, respectivamente. A execução parou antes dos cenários. |
| Verificações isoladas | Seis testes passaram, com zero falhas, erros ou ignorados. Foram executados `ArrependimentoServiceTest`, `SolicitacaoArrependimentoTest` e o cenário de autorização e protocolo de `SegurancaMvcTest`. |
| Reutilização de referência de reembolso | Ensaio complementar em PostgreSQL 16.8 descartável aplicou V1–V14 em SQL. A segunda conclusão com a mesma referência sintética foi rejeitada por unicidade (`23505`). O segundo pedido permaneceu `EM_ANALISE`, sem referência. A evidência cobre a restrição do banco. A tradução da colisão para HTTP `409` ainda precisa ser exercitada com o backend e o banco integrados. |
| Contratação histórica e posterior | No mesmo ensaio, duas tentativas da empresa mantiveram protocolos distintos. Após a conclusão do pedido histórico, a linha da assinatura vigente, incluindo cobertura e revisão Stripe, e a linha da tentativa posterior permaneceram idênticas às cópias anteriores. A revisão do serviço confirmou que o detalhe administrativo obtém os IDs Stripe pela tentativa do protocolo. |
| Efeitos financeiros e cobertura | A revisão dos caminhos de registro, início da análise e conclusão confirmou que o serviço persiste somente a solicitação e seus dados administrativos. Nenhuma das operações examinadas invoca a Stripe ou modifica a cobertura. O procedimento para Checkout aberto foi revisado em documentação. Nenhuma operação financeira foi realizada. |

A tentativa no ambiente restrito não exigiu correções de código ou migrations.

### Homologação manual no host e encerramento

O responsável pelo projeto informou que executou manualmente, no terminal do host com PostgreSQL 17, o comando abaixo e que a execução foi concluída com sucesso. O relato do responsável é a fonte desse resultado. A saída do Maven e os totais de testes dessa execução não foram fornecidos.

```bash
./mvnw -o -B -ntp -Dtest=PostgresArrependimentoIT,PostgresFlywayIT test
```

O bloco 06.6C.3A fica encerrado com o resultado informado para essas duas suítes. Permanecem pendentes o frontend, as notificações por e-mail do 06.6C.3B e a homologação operacional do procedimento no ambiente de teste da Stripe.
