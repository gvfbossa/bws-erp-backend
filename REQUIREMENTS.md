# Requisitos
Objetivo do BWS ERP: gerir vendas presenciais e B2B de produtos físicos de forma genérica. A ALHUME é o primeiro caso de validação, inicialmente com um SKU de alho triturado em pote. Aplicação interna responsiva, português brasileiro, BRL, timezone America/Sao_Paulo. Usuários autenticados ADMIN e VENDEDOR; cada usuário pertence a uma empresa e autentica com email globalmente único. ADMIN gerencia usuários, catálogo, estoque e indicadores da própria empresa. VENDEDOR consulta o catálogo e estoque da própria empresa, cadastra clientes e registra e consulta as próprias vendas e seus recebimentos. Admin cancela vendas e ajusta estoque. Cliente opcional para venda imediata; obrigatório para venda a prazo. Cadastro de produtos, clientes, lotes, entrada, perda, ajuste, venda, recebimento parcial e dashboard. Histórico e filtros paginados. Sem exclusão física de registros transacionais. O escopo do MVP excluía e-commerce, fiscal, marketplace, CRM avançado, produção industrial, gateway e assinatura. O Bloco 04.4A acrescenta cadastro público de empresas pendentes de ativação e recuperação de senha. Não é substituto de emissão fiscal ou controles sanitários obrigatórios. MVP local, sem dados reais; publicação depende de homologação.


## Fundação de assinaturas — Fase 05, Bloco 05.1

Uma assinatura por empresa, com modalidades COMERCIAL, VIP e INTERNA. O perfil
SUPER_ADMIN administra a plataforma por meio de duas contas permanentes no
tenant interno. A elegibilidade por assinatura se aplica a login, Bearer e
refresh. ADMIN de tenant pendente ou comercialmente bloqueado pode consultar
o estado da própria assinatura com uma autorização restrita. A administração
da plataforma inclui listagem, detalhe, concessão e revogação VIP, indicadores
por modalidade e situação e auditoria. O Bloco 05.2 acrescenta a integração de cobrança descrita adiante.

## Cobrança comercial — Fase 05, Bloco 05.2

O ADMIN do tenant comercial contrata pelo Stripe Checkout e gerencia
pagamentos, faturas e cancelamento no Customer Portal. O plano vale R$ 9,90
por mês, com cobrança em cartão de crédito e sem trial ou cupons. A cobertura
paga confirmada controla a elegibilidade comercial e a renovação. Há
carência de 72 horas para renovação inadimplente. VIP e INTERNA permanecem
gratuitas. O SUPER_ADMIN consulta receita recorrente contratada em indicador
distinto das contagens e dos recebimentos.
