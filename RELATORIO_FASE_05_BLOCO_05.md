# Fase 05 — Bloco 05.5 — Homologação integrada

**Homologação integrada local aprovada no escopo exercitado.** O operador
confirmou a aprovação de `bash HOMOLOGAR_POSTGRES_F041A.sh integrada`, com
Angular, backend e PostgreSQL 17 descartável reais e Stripe desabilitado.
A homologação real com Stripe de teste e a liberação comercial seguem pendentes.

Foram usados os fontes do backend `4641e3f` e do frontend `06cb48a`, com a
correção de teste registrada abaixo. A referência é o
[contrato REST vigente](API_CONTRACT.md), especialmente sessão, multiempresa,
contas públicas, assinaturas e Stripe. As aprovações dos blocos 05.1 a 05.4
continuam como evidências históricas de seus respectivos gates.

## Execução neste bloco

| Gate | Resultado e alcance |
| --- | --- |
| Maven offline em cópia temporária, Java 21.0.7 e Maven 3.8.7 | Primeira execução de `package`: 481 executados, 1 falha, 0 erros e 0 ignorados. Após a correção, `-Dtest=ClienteStripeTest test` aprovou 4 e `clean package` aprovou os 481, ambos com zero falhas, erros ou ignorados. O gate completo gerou o JAR executável. |
| Angular com instalação existente, Node 22.13.1 e npm 10.9.2 | `npm run typecheck`, `npm run lint` e `npm test` aprovados. 388 testes em 81 arquivos. |
| Build de produção Angular em diretório temporário | Aprovado. Inicial de 498,78 kB, transferência estimada de 125,26 kB, sem aviso de orçamento. |
| Descoberta Playwright | `--list` encontrou 8 cenários de plataforma e 9 de assinatura com API controlada. Essa listagem foi feita sem executar os cenários. |
| Gate PostgreSQL informado pelo operador | `BUILD SUCCESS` em `bash HOMOLOGAR_POSTGRES_F041A.sh stripe`. Stripe simulado. Contagens não fornecidas. |
| Gate integrado informado pelo operador | Backend `BUILD SUCCESS`, PostgreSQL descartável na porta `32793`, build do frontend aprovado com 498,78 kB iniciais e Playwright `1 passed (3.1m)`. Cleanup confirmado sem remoção de volumes. Mensagem final `Gate integrado 05.5 concluído e PostgreSQL descartado.` |
| Stripe | Nenhum recurso remoto criado, credencial solicitada ou chamada realizada. |

## Correções nos testes

- **Prazo do webhook.** `ClienteStripeTest` passou a usar o mesmo relógio fixo
  na assinatura e na verificação dos eventos. A virada de um segundo podia
  trazer um evento de 301 segundos no futuro para dentro da tolerância de 300.
  Foram preservadas as verificações de bytes, assinatura, ambiente e escopo.
- **MRR zero.** A jornada localiza o valor pelo rótulo do indicador e usa
  `toHaveText('R$ 0,00')` com normalização de espaços do template. Mantém a
  verificação do valor visível e de zero assinaturas e zero centavos na API.
- **Confirmação de cadastro.** O helper agora exige o título “Conta criada” e
  o link “Entrar para contratar” para `/login`, conforme o Bloco 05.3
  (`8244cdc`). A jornada mantém as verificações de `201` com corpo vazio e
  sem cookie, assinatura pendente e acesso restrito.

Evidências desta execução em diretórios temporários. Maven em
`/tmp/bwserp-055-be.3KspxdqI/package.log` e
`/tmp/bwserp-055-be-final.xD9iNzSj/` (gate direcionado, build, Surefire e JAR).
Frontend em `/tmp/bwserp-055-fe.SRU8YJQL/` e
`/tmp/bwserp-055-ui.GCdcBaVl/`.

## Gate local automatizado

Na raiz do backend, execute:

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh integrada
```

O comando usa os dois repositórios na estrutura atual. Requer Docker local com
`postgres:17.12` já disponível, Java 21, Maven offline com cache completo,
Bash/Bubblewrap, Python 3, cliente `psql`, Node, dependências frontend e
Chromium local já provisionados, e porta 4303 livre.

O harness compila e empacota o backend sem executar testes unitários. Ele
reutiliza o PostgreSQL rotulado em tmpfs, valida a identidade e o schema vazio
da base, faz bootstrap sintético, compila o Angular e usa o preview Playwright
com proxy para o backend real em loopback. A suíte usa o navegador com acesso
restrito à origem local, Stripe desabilitado e sem captura de trace, screenshot
ou credenciais. Aguarda a expiração VIP no relógio real por cerca de dois a
três minutos. Encerra os processos e descarta o container e as credenciais
temporárias no sucesso ou em falhas tratáveis. O resultado final de sucesso é
`Gate integrado 05.5 concluído e PostgreSQL descartado.`

| Etapa automatizada | Critério |
| --- | --- |
| Plataforma e cadastro | As duas contas permanentes autenticam. A plataforma vê uma empresa interna. PF e PJ são criados pela interface com `201` vazio e aparecem como `COMERCIAL/PENDENTE_PAGAMENTO`. |
| Cobrança e autorização | Login completo pendente recebe `401`. A sessão de cobrança dura 300 segundos e recebe `403` em rotas comerciais e administrativas. O ADMIN comum também é bloqueado na plataforma. |
| VIP | A plataforma concede benefícios permanente e temporário pela interface. Ambos os responsáveis entram no dashboard. A revogação e a expiração real invalidam as sessões comerciais, com nova entrada restrita à cobrança. |
| Isolamento e preservação | Cada tenant tem um produto com o mesmo SKU, nomes distintos e visibilidade própria no Angular. Consultar o UUID alheio retorna `404`. A reconcessão preserva ambos os produtos com seus UUIDs e exige nova sessão. Logout, troca de empresa no mesmo navegador e recarga mantêm somente os dados do tenant autenticado. |
| Indicadores | As contagens acompanham cadastros, concessões e fim da cobertura. MRR fica em zero com INTERNA, pendências e VIP. O controle positivo de MRR depende da rodada Stripe. |

A suíte está em [real-platform-055.spec.ts](../../frontend/bws-erp/tests/integration/real-platform-055.spec.ts).
A jornada cobre o isolamento pelo catálogo. A variante com resposta atrasada
após a troca de tenant, a recuperação completa por e-mail e a rotação
operacional das contas permanentes continuam pendentes.

O sandbox bloqueou o Docker e o Chromium na tentativa inicial. Antes da
execução externa final, passaram as verificações de sintaxe Bash e Node,
formatação, typecheck E2E, lint direcionado e descoberta da suíte.
O [diretório de diagnóstico informado](../../frontend/bws-erp/artifacts/bloco-05-05-diagnostico-q7DP0IhZ)
está vazio nesta cópia. Os resultados do gate integrado acima foram
registrados a partir do relato do operador.

## Roteiro Stripe para execução autorizada

Reservar uma rodada separada com outra base PostgreSQL 17 descartável,
front e API reais, emails `example.invalid` e cartões de teste. Antes de
qualquer acesso à conta, criação de recursos ou exposição de endpoint, obter
autorização para a conta de testes e para a entrada HTTPS temporária. Usar uma
conta Stripe de teste direta, com `livemode=false`. Não usar credenciais,
clientes, cartões nem eventos de produção.

### Configuração

| Componente | Ajuste e conferência |
| --- | --- |
| Price | Criar no Dashboard de testes um Price ativo de BRL 990 centavos, recorrência mensal com intervalo 1, tarifa por unidade e quantidade licenciada. Oferecer uma unidade, sem trial, cupons, conversão ou ajustes que mudem o total de R$ 9,90. Preencher `BWSERP_STRIPE_PRECO` com o ID do Price. |
| Customer Portal | Configuração ativa de teste com histórico de faturas, pagamento da fatura em aberto, atualização do meio de pagamento e cancelamento ao fim do período. Desabilitar troca de plano. Conferir se a ação de reverter o cancelamento aparece antes do fim do período. Preencher `BWSERP_STRIPE_CONFIGURACAO_PORTAL` com o ID. |
| Webhook e versão | Registrar destino de eventos **snapshot** da conta direta em `https://<host-webhook-de-teste>/api/v1/webhooks/stripe`, com versão `2026-11-18.endive` confirmada no SDK 34.2.0 local. Selecionar `checkout.session.completed`, `checkout.session.expired`, `invoice.paid`, `invoice.payment_failed`, `invoice.payment_action_required` e `customer.subscription.created`, `customer.subscription.updated`, `customer.subscription.deleted`. Preservar os bytes originais e o cabeçalho `Stripe-Signature` até a API. Restringir publicação ao webhook, manter o relógio sincronizado e registrar só tipo, horário e resultado sanitizado. |
| Chaves | Configurar `BWSERP_STRIPE_HABILITADO=true` e `BWSERP_STRIPE_AMBIENTE=teste`. Carregar `BWSERP_STRIPE_CHAVE` e `BWSERP_STRIPE_SEGREDO_WEBHOOK` por armazenamento protegido local, com permissões mínimas para Customers, Checkout, configuração/sessões do Portal e leituras canônicas de preço, assinatura, fatura e cobrança. O segredo precisa corresponder à origem da entrega usada. |
| Retornos | Na origem HTTPS local e confiável do navegador, configurar `BWSERP_STRIPE_URL_SUCESSO=https://<origem-front-de-teste>/assinatura/retorno/sucesso`, `BWSERP_STRIPE_URL_CANCELAMENTO=https://<origem-front-de-teste>/assinatura/retorno/cancelamento` e `BWSERP_STRIPE_URL_PORTAL=https://<origem-front-de-teste>/minha-assinatura`. Servir as rotas pelo fallback do Angular, encaminhar `/api` na mesma origem e permitir a origem exata em `BWSERP_CORS_ORIGINS`. Manter cookies seguros. Validar somente destinos hospedados padrão `checkout.stripe.com` e `billing.stripe.com`. |
| Restrição de cartão | Checkout configurado para cartão. Aplicar por Radar ou controle Stripe equivalente o bloqueio pré-captura de débito, pré-pago e funding desconhecido, verificando a disponibilidade e o custo da regra na conta. Testar no Checkout, na atualização pelo Portal e na cobrança subsequente. O ERP só reconhece cobrança capturada com funding `credit`. Se a conta permitir capturar um cartão excluído, o gate fica bloqueado mesmo que o ERP preserve a pendência. |

Referências operacionais registradas no [Bloco 05.2](RELATORIO_FASE_05_BLOCO_02.md#configuração).
O acesso à interface da Stripe e a confirmação de disponibilidade dessas
configurações ficam para a sessão autorizada.

### Critérios de aceite com Stripe de teste

1. **Checkout, abandono e retomada.** Um ADMIN pendente abre o Checkout e
   confirma R$ 9,90 por mês. Volta sem pagar e verifica que o acesso segue
   restrito. Retoma e obtém a mesma sessão enquanto aberta. Em duas abas,
   repetir a abertura antes e durante a resolução. `202` deve exigir
   retomada explícita e não criar outra sessão pagável. Confirmar que uma
   sessão expirada pode ser sucedida por uma nova tentativa.
2. **Pagamento e webhook.** Completar a cobrança com cartão de crédito de
   teste e exercer aprovação, recusa, 3DS e os tipos não permitidos. Abrir
   também a URL de retorno sem pagar e confirmar ausência de ativação.
   Para pagamento confirmado, correlacionar entrega `204`, processamento
   assíncrono, uma única assinatura ativa, login completo e cobertura do
   período faturado. Se o Bearer restrito foi invalidado, entrar novamente.
3. **Renovação e inadimplência.** Usar faturas da mesma assinatura criada
   pelo ERP. Com renovação aprovada, conferir avanço da cobertura. Em outra
   renovação, provocar falha por método de teste, verificar inadimplência,
   cobertura paga e carência exclusiva de 72 horas a partir do fim pago,
   e o bloqueio ao término. Acompanhar as retentativas configuradas na
   Stripe. Antes de usar Test Clocks, confirmar se o Customer criado pelo
   ERP pode participar de ponta a ponta. O fluxo atual cria o Customer sem
   `test_clock`. Se a simulação não suportar esse vínculo, observar o ciclo
   mensal de teste. Eventos CLI de objetos avulsos, ajustes de banco ou
   relógios dessincronizados não fecham o cenário.
4. **Regularização.** Abrir o Portal do tenant bloqueado, atualizar para
   cartão de crédito de teste e liquidar a fatura real de teste. Verificar
   a volta da cobertura e novo login completo preservando os dados. O
   Portal e a cobrança devem pertencer ao Customer correto.
5. **Cancelamento e reversão.** Agendar o cancelamento pelo Portal,
   comprovar acesso até o fim pago e reverter antes do prazo. Conferir o
   estado remoto e a retirada do agendamento no ERP. Agendar novamente e
   acompanhar o encerramento efetivo, sem carência voluntária. Aguardar a
   confirmação remota antes de recontratar e verificar o mesmo tenant,
   histórico preservado e somente uma assinatura cobrável vigente.
6. **Duplicidade e indicadores.** Reentregar o mesmo evento no ambiente de
   testes e conferir deduplicação. À primeira cobertura comercial ativa,
   o indicador sobe em uma assinatura e 990 centavos. Renovação e replay
   não somam outra assinatura. Cancelamento agendado permanece na receita
   enquanto a regra de cobertura vigente for satisfeita. Encerramento e
   perda de cobertura removem a contribuição. A regularização ou a
   recontratação acrescenta no máximo uma assinatura. VIP e INTERNA afetam
   apenas contagens. Para cada pagamento, conferir na Stripe a quantidade
   de assinaturas ativas, faturas e capturas para a intenção testada.

## Pendências de liberação comercial

| Categoria | Estado ou condição para fechar |
| --- | --- |
| Resolvidas no Bloco 05.5 | Gates isolados revalidados, jornada integrada local aprovada e correções de prazo do webhook, MRR e confirmação de cadastro verificadas em seus respectivos gates. |
| Segurança | Fechar SEC-PRE-01–05 do [Bloco 04.5A](RELATORIO_FASE_04_BLOCO_05A.md#2272-backlog-obrigatório-de-segurança-pré-lançamento): patch e backports do JDK, Node/npm, plugins Maven conforme uso, procedência e auditoria do artefato, suporte e risco residual. Resolver achados aplicáveis ou obter aceite comercial específico. E05A-DEV-01 é restrita a desenvolvimento. Definir rotação e recuperação operacional das duas contas permanentes. |
| Infraestrutura | Homologar a topologia de proxy, TLS, origem/CORS, cookies seguros, limites por origem e filtragem dos logs no ambiente alvo. Provisionar segredos e roles restritas. Fechar backup protegido fora do host, retenção, teste de restauração, RTO/RPO e WAL/PITR quando requerido. O ensaio sintético da Fase 2 segue como evidência de laboratório. [Fase 2, Bloco 2.4](RELATORIO_FASE_02_BLOCO_04.md#21-pendências-operacionais-para-produção) |
| Stripe | Aprovar Price, Portal, versão, webhook, regras de cartão e 3DS na conta de testes e executar todo o roteiro real. Confirmar calendário de retentativas e encerramento por inadimplência. |
| Comercial e operacional | Exercitar a resposta atrasada após a troca de empresa e homologar o fluxo completo de recuperação de senha em conta ativa, com SMTP local e STARTTLS, captura do email, fragmento, redefinição e novo login. Definir retenção de operações e expiração/descarte de intenções, payloads e rejeições terminais. Formalizar retenção e exportação de dados de clientes e auditoria, tratamento de faturas zeradas ou externas, estornos, chargebacks, emissão fiscal, conciliação, margem e comunicações de cobrança. Definir adesão de legados e atendimento de exceções. [Bloco 04.3A](RELATORIO_FASE_04_BLOCO_03A.md#pendências-obrigatórias-antes-do-lançamento) · [Plano 05.0](RELATORIO_FASE_05_BLOCO_00.md#4-decisões-ainda-pendentes) · [Recuperação 04.4B](../../frontend/bws-erp/RELATORIO_FASE_04_BLOCO_04B.md#pendência-obrigatória-pré-comercial) |

## Checklist de encerramento da Fase 05

- [x] Revalidar typecheck, lint, testes unitários e build Angular.
- [x] Revalidar a suíte Maven completa após a correção da fixture.
- [x] Registrar o `BUILD SUCCESS` do gate PostgreSQL externo informado pelo operador.
- [x] Executar o comando integrado e confirmar o cleanup do PostgreSQL descartável.
- [x] Registrar a aprovação da jornada local automatizada com frontend e backend reais.
- [ ] Autorizar e homologar o ciclo completo em Stripe de teste, incluindo exclusão de cartões incompatíveis, duplicidade e MRR.
- [ ] Registrar o parecer de encerramento da Fase 05 com as evidências. A liberação comercial fica condicionada também às pendências pré-lançamento da tabela.
