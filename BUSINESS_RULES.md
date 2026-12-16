# Regras e invariantes
1. Entrada cria lote ou adiciona quantidade a lote existente com mesmo custo/validade; divergências exigem novo lote. Lote inicia saldo zero. Movimentação e saldo na mesma transação. Ajuste exige motivo e delta não zero. Perda reduz saldo. Não vender lote vencido (validade anterior à data local) ou produto inativo. FEFO: validade mais próxima primeiro, sem validade por último, desempate por ID. Bloquear lotes em ordem determinística com lock pessimista; revalidar saldo e validade após lock. Não permitir saldo negativo, inclusive sob concorrência.
2. Venda confirmada em uma transação: validar itens, agrupar quantidades por produto, alocar lotes, copiar preço/custo, calcular total no servidor, criar movimentos negativos. O preço esperado é obrigatório. Sob o lock de produto, comparar com o preço de catálogo e rejeitar divergências antes dos efeitos. O total usa o preço de catálogo validado. Sem descontos separados. Idempotência: mesma chave e payload retorna venda original, payload diferente retorna 409; tratar corrida de chave única. Falha reverte tudo. Não aceitar total do cliente.
3. Pagamento é recebimento registrado manualmente, não transação bancária. Pode ser parcial; soma válida não excede total. Bloquear venda durante registro/estorno. Venda sem pagamento ou parcial exige cliente identificado; venda anônima exige pagamento integral na criação. Recebimento inicial opcional no mesmo commit. Derivar PENDENTE/PARCIAL/PAGO. Estorno administrativo registra correção, não executa reembolso real. Cancelamento administrativo exige motivo, venda sem pagamentos válidos (estornar antes), reverte estoque uma única vez, preserva histórico. Produto devolvido impróprio deve ser registrado como perda; sem fluxo de devolução parcial no MVP.
4. Dashboard: vendas confirmadas por data, recebimentos por data de pagamento, saldo a receber atual, custo histórico dos itens, lucro bruto = vendas - custo; não chamar de lucro líquido. Excluir vendas canceladas e pagamentos estornados. Exibir estoque baixo (limite configurável, padrão 10) e lotes vencidos/a vencer (7 dias). Estoque físico e vendável separados. Sem impostos ou despesas no cálculo.
5. Autorizações por perfil e propriedade da venda, inclusive consultas por ID. Usuários inativos não acessam. Não aceitar identidade do operador do payload. Auditar autor e instante das operações. Erros de domínio previsíveis, sem stack trace na resposta.

## Precisões do Bloco 1 da auditoria

- Quantidades, deltas de estoque e peso em gramas são inteiros. Números JSON
  de ponto flutuante (inclusive 1.0) são rejeitados com 400, sem truncamento.
- Estorno administrativo pode deixar venda anônima temporariamente pendente
  para cancelamento. Novo recebimento só é permitido se quitar integralmente
  seu saldo; parcial sem cliente é conflito 409 e não cria lançamento.
  A validação usa a venda bloqueada e a mesma transação do recebimento.
- A verificação idempotente antecede a validação de novo recebimento: a mesma
  chave/conteúdo retorna o registro original, inclusive se estornado ou se a
  venda foi cancelada, sem reaplicar valor. Conteúdo diferente continua 409.

## Precisões do Bloco 2 da auditoria

- Listagem de vendas deriva totalPago apenas dos pagamentos RECEBIDO, em lote
  para os IDs da página. Sem pagamentos válidos, totalPago é zero; saldo de
  venda confirmada é total - totalPago; saldo de cancelada é zero. Status
  financeiro continua derivado do total válido, como no detalhe. Não carregar
  histórico completo para montar a listagem ou apenas validar um total.
- Edição, desativação e reativação de cliente exigem version consultada pelo
  consumidor. Versão ausente/inválida é 400; versão desatualizada ou conflito
  concorrente é 409. Não alterar campos/auditoria quando a versão enviada já
  divergir da versão lida. @Version protege também alterações concorrentes
  posteriores à leitura, com rollback transacional a homologar na Fase 2.
- A versão é gerenciada pelo JPA. Retornar o estado após flush; o consumidor
  deve reutilizar a versão retornada ou consultar novamente após conflito.
  PATCH sem alteração efetiva pode manter a versão; não incrementar manualmente.

- Alterações de usuários ADMIN sob concorrência revalidam o perfil e a atividade
  atuais do operador dentro da transação, depois da aquisição ordenada dos locks
  de usuários. Um token/snapshot de operador que era ADMIN antes do lock não
  autoriza a operação se o cadastro já foi desativado ou rebaixado.

## Precisões do Bloco 3 da auditoria

As invariantes anteriores permanecem. Encapsulamento impede atribuição direta
a saldo, custos/preços históricos, total, estados, identificadores, versões e
auditoria. Construção de itens pertence à venda ainda nova; a coleção exposta
não permite inclusão/remoção externa. Cancelamento e estorno mantêm o primeiro
registro em repetições. Serviços continuam a verificar perfil, propriedade,
pagamentos válidos e estoque, sob as mesmas transações e ordem de locks.

Falha inesperada devolve somente o detalhe seguro existente e um eventId
para diagnóstico; não apresenta mensagens internas, stack traces ou causas.
O log correspondente contém exclusivamente identificação do evento e metadados
técnicos confiáveis. Falhas esperadas de negócio/validação não são registradas
como erros inesperados.

## Bootstrap administrativo — Fase 2

No startup, depois de Flyway e validação JPA, consultar sob lock transacional se
existe ADMIN ativo. Se existir, não validar/aplicar novamente credenciais de
bootstrap nem alterar nenhum usuário. Se não existir, nome, email e senha
configurados são obrigatórios e passam pelas validações de usuário existentes;
email é normalizado e senha limitada também a 72 bytes UTF-8 antes de BCrypt.
Usuário existente com o email configurado nunca é sobrescrito. O primeiro
registro tem auditoria sem autor (NULL, permitido antes da existência de
operador), sem enfraquecer a auditoria de operações posteriores. Configuração
ausente/inválida sem ADMIN ativo impede inicialização com mensagem segura.

## Homologação transacional — Bloco 2.3C

Os testes PostgreSQL do bloco verificam atomicidade de operações comerciais,
repetição idempotente após rollback, consistência entre movimentações/saldos e
valores financeiros derivados de recebimentos válidos, cancelamentos,
estornos e snapshots históricos. Não houve mudança nas regras comerciais; ver
`RELATORIO_FASE_02_BLOCO_03C.md` para os cenários e limites de homologação.

## Escopo empresarial — Bloco 04.2A

Atividade da empresa e do usuário é exigida em login, Bearer e refresh.
O escopo empresarial antecede os filtros por perfil, propriedade ou período.
O último ADMIN ativo é protegido por empresa. As consultas e os alertas do
dashboard usam apenas os dados da própria empresa e preservam a visibilidade
financeira do vendedor. O bootstrap atende à empresa inicial e reutiliza a
empresa criada para o legado, preservando seu nome e seus usuários existentes.

## Cadastro público e recuperação de senha — Bloco 04.4A

Todo cadastro público cria um tenant pendente de ativação. Seu primeiro
usuário recebe ADMIN do servidor e informa nome completo, CPF, email,
telefone e senha. PF e PJ têm um endereço cadastral. O tenant PF usa o
nome do responsável e pode receber dados PJ futuramente mantendo sua
identidade. O tenant PJ usa sua razão social e tem CNPJ. Email, CPF do
responsável e CNPJ são globalmente únicos. Usuários secundários podem ser
criados sem CPF e telefone.

PF e PJ têm as mesmas funcionalidades e compartilham o plano aprovado de
R$ 9,90 mensais. A ativação comercial depende da confirmação da cobertura paga.

Usuários ativos podem redefinir sua senha também enquanto a empresa aguarda
ativação. A recuperação exige token temporário de uso único e revoga todas as
sessões do titular na transação da troca de senha. A atividade da empresa
segue sendo verificada nos fluxos de autenticação.

## Fase 05 — Bloco 05.1 — elegibilidade por assinatura

A atividade administrativa da empresa é independente da cobertura comercial.
O tenant INTERNA tem gratuidade permanente. VIP tem início em UTC e término
opcional, exclusivo. COMERCIAL libera acesso até o fim da cobertura paga. A
carência de 72 horas começa ao término da cobertura paga e se aplica
exclusivamente à renovação inadimplente. Cancelamento voluntário encerra o
acesso ao término da cobertura paga.

Conceder VIP ativa o tenant aguardando ativação. Um tenant já desativado
administrativamente permanece desativado. Expirar ou revogar VIP mantém o
tenant, seus dados e a modalidade com situação SEM_COBERTURA. A trilha registra
o fim efetivo e nenhuma cobrança é iniciada. A próxima entrada em uma
gratuidade descontínua ou reativada exige autenticação válida. A autorização
curta de cobrança permite ao ADMIN ativo consultar a própria assinatura quando
a empresa está pendente ou bloqueada comercialmente.

SUPER_ADMIN administra assinaturas e indicadores da plataforma. ADMIN e
VENDEDOR operam comercialmente apenas no próprio tenant. As duas contas de
plataforma são permanentes e ficam no tenant INTERNA. A recuperação pública de
senha segue disponível para os demais perfis.

## Fase 05 — Bloco 05.2 — ciclo comercial Stripe

O plano comercial mensal custa BRL 990 centavos por tenant. O Checkout usa
uma unidade, cartão de crédito e preço fixado pelo backend, sem período de
teste nem cupons. O ADMIN pode retomar uma sessão aberta e reutilizar o
cadastro ao contratar novamente. Uma sessão concluída correlaciona o Stripe
ao tenant. Apenas a fatura do plano em BRL com cobrança confirmada no Stripe
comprova cobertura. O período vem da linha de assinatura da fatura.

Uma renovação inadimplente mantém a cobertura já paga e concede 72 horas a
partir de seu término. A regularização amplia a cobertura conforme o novo
período pago e restabelece a elegibilidade. O cancelamento voluntário encerra a
cobertura no fim pago, sem carência. Enquanto a Stripe ainda mantiver a
assinatura, a regularização segue pelo Portal. Uma assinatura encerrada pode
ser substituída por contratação expressa, no mesmo tenant. Eventos anteriores
não mudam a assinatura vigente.

VIP vigente e INTERNA não geram Checkout. O ADMIN pode iniciar uma contratação
expressa após o fim registrado da gratuidade VIP, aproveitando o mesmo tenant.
A expiração e a revogação continuam auditadas. Conversões VIP que envolveriam
cobranças existentes ou tentativas incertas ficam bloqueadas. A confirmação
de cobertura ativa um cadastro inicial pendente e preserva a decisão sobre
desativação administrativa.

A receita recorrente contratada soma o preço mensal das assinaturas
COMERCIAL/ATIVA dentro da cobertura paga vigente. Cancelamentos agendados
permanecem contabilizados até o fim da cobertura ou do agendamento, o que
ocorrer primeiro. VIP, INTERNA, pendências, carência sem cobertura paga e
cancelamentos efetivos ficam fora. O indicador representa valor contratado.
