# API REST v1
Base /api/v1. JSON camelCase, UUID, datas ISO-8601, dinheiro decimal com duas casas. Paginação page=0&size=20 (máximo 100), resposta content,totalElements,totalPages,number,size. ProblemDetail com status,title,detail,code,fieldErrors quando aplicável. 400 validação, 401 autenticação, 403 autorização, 404 ausente, 409 conflito. Documentar DTOs e exemplos no OpenAPI.

| Método e rota | Contrato |
|---|---|
| POST /auth/login | email,senha -> accessToken,expiresIn,usuario |
| GET /auth/me | perfil atual |
| GET/POST /usuarios | admin; criar com nome,email,senha,perfil |
| PATCH /usuarios/{id} | admin da empresa; nome,perfil,ativo; proteger último ADMIN ativo da empresa |
| GET/POST /produtos | listar/criar; sku,nome,descricao,pesoGramas,precoVenda,perecivel,estoqueInicial opcional no POST |
| GET/PATCH /produtos/{id} | consultar/editar/inativar |
| GET/POST /clientes | listar/criar; nome,documento,telefone,tipo |
| GET/PATCH /clientes/{id} | consultar/editar/inativar |
| GET /estoque/lotes | filtro produto, validade, saldo |
| POST /estoque/entradas | `Idempotency-Key`, produtoId,codigoLote,fabricacao,validade,custoUnitario,quantidade |
| POST /estoque/ajustes | `Idempotency-Key`, loteId,deltaQuantidade,motivo,tipo AJUSTE/PERDA |
| GET /estoque/movimentacoes | filtros lote e período |
| GET /estoque/saldos | saldo físico e vendável por produto |
| POST /vendas | Idempotency-Key obrigatório; clienteId,canal,itens[{produtoId,quantidade,precoEsperado}],pagamentoInicial opcional {forma,valor} |
| GET /vendas | filtros período,canal,status,cliente |
| GET /vendas/{id} | itens por lote, totais, pagamentos e status financeiro |
| POST /vendas/{id}/cancelamento | `Idempotency-Key` e motivo, acesso ADMIN |
| POST /vendas/{id}/pagamentos | Idempotency-Key obrigatório; forma,valor |
| POST /vendas/{id}/pagamentos/{pagamentoId}/estorno | `Idempotency-Key` e motivo, acesso ADMIN |
| GET/POST /operacoes | listar intenções próprias ou preparar uma intenção |
| GET /operacoes/{id} | consultar intenção e resultado próprios |
| GET /dashboard | inicio,fim; indicadores conforme regras e perfil |
| GET /financeiro/contas-a-receber | saldo positivo por venda confirmada; filtros cliente,statusFinanceiro e paginação |

Criações 201, repetição idempotente 200, consultas/alterações 200. Não expor senha_hash. Listagens vendedor respeitam propriedade; estoque consultável por vendedor, alterações admin. Documentar contratos concretos gerados e alinhar frontend a eles. Bootstrap local da empresa inicial por variáveis explícitas. Configuração obrigatória ausente impede o startup com mensagem segura.

## Fase 06 — Bloco 05B.4A — Financeiro simplificado

- `GET /dashboard?inicio=2026-05-01&fim=2026-05-31` fornece
  `indicadores.recebimentos` e `indicadores.saldoAReceber`. O primeiro soma
  pagamentos atualmente `RECEBIDO` de vendas confirmadas pela data do
  recebimento, com dias inclusivos em `America/Sao_Paulo`. Por padrão,
  `inicio` é o primeiro dia do mês corrente e `fim` é hoje. O segundo
  representa o saldo atual acumulado de todas as vendas confirmadas,
  independentemente do período.
- `GET /financeiro/contas-a-receber?cliente=<uuid>&statusFinanceiro=PARCIAL&page=0&size=20`
  retorna a paginação padrão. Os filtros opcionais por cliente e situação
  (`PENDENTE` ou `PARCIAL`) podem ser combinados e afetam apenas a lista.
  São incluídas vendas confirmadas de qualquer data com saldo positivo,
  ordenadas pela criação mais recente e, no empate, pelo ID crescente.
  `PENDENTE` significa total recebido válido igual a zero e `PARCIAL`
  indica recebimento válido abaixo do total. Pagamentos estornados ficam fora
  dos valores. `PAGO` retorna `400 STATUS_FINANCEIRO_INVALIDO`.
- Cada item contém `vendaId`, `clienteId`, `clienteNome`, `dataVenda`,
  `valorTotal`, `totalPago`, `saldoAReceber` e `statusFinanceiro`.
  `clienteId` e `clienteNome` são nulos em vendas anônimas. O nome é o do
  cadastro atual. Os valores monetários são números decimais com duas casas.
- As duas consultas usam a empresa autenticada. ADMIN tem visibilidade de
  toda a empresa. VENDEDOR tem visibilidade das vendas que realizou.
  Use `vendaId` em `GET /vendas/{id}` e no fluxo existente de
  `POST /vendas/{id}/pagamentos`, com `Idempotency-Key`.

## Fase 06 — Bloco 05B.2A — Gerencie+Fácil

### Canais de venda

`POST /vendas` aceita os nove valores de `canal` abaixo. Use os mesmos valores no
filtro `GET /vendas?canal=WHATSAPP`. A listagem e o detalhe retornam o valor
gravado na venda. Valores desconhecidos retornam 400.

`VENDA_DIRETA`, `PORTA_A_PORTA`, `LOJA_FISICA`, `WHATSAPP`, `REDES_SOCIAIS`,
`LOJA_VIRTUAL`, `MARKETPLACE`, `TELEFONE`, `OUTROS`.

### Cadastro com estoque inicial

`POST /produtos` exige perfil ADMIN na empresa autenticada. Envie
`Idempotency-Key` quando incluir `estoqueInicial`. Exemplo de corpo:

```json
{
  "sku": "PROD-SINTETICO-01",
  "nome": "Produto demonstrativo",
  "precoVenda": 6.50,
  "perecivel": true,
  "estoqueInicial": {
    "quantidade": 25,
    "custoUnitario": 2.30,
    "fabricacao": "2026-12-01",
    "validade": "2027-01-01"
  }
}
```

- `estoqueInicial` omitido ou nulo cadastra apenas o produto e permite omitir
  o cabeçalho. Um objeto de estoque exige `quantidade` inteira entre 1 e
  2.147.483.647 e `custoUnitario` entre 0 e 99.999.999.999.999.999,99, com até
  duas casas decimais.
- `codigoLote` omitido ou nulo recebe `INICIAL-<id-do-produto>`. Se enviado,
  aceita até 80 caracteres e precisa conter texto. `fabricacao` e `validade`
  usam `YYYY-MM-DD`. Envie validade para perecíveis. Quando ambas as datas
  forem informadas, a fabricação deve ser anterior ou igual à validade.
- O cabeçalho aceita de 1 a 100 caracteres no conjunto `[A-Za-z0-9._:-]`.
  Conserve a mesma chave e o mesmo corpo para reenvios da mesma intenção.
  A chave tem escopo de cadastro de produto, empresa e operador. O cadastro
  sem estoque também pode enviar a chave para habilitar recuperação.
- O primeiro sucesso retorna `201` com `ProdutoView`. O reenvio com a mesma
  chave e conteúdo retorna `200` com a representação atual do mesmo produto.
  Chave com conteúdo divergente retorna `409 CHAVE_REUTILIZADA`. SKU duplicado
  na mesma empresa gera `409 CONFLITO`. A chave obrigatória ausente ou inválida
  gera `400 CHAVE_INVALIDA`.
- Falhas de entrada revertem o cadastro completo. Perecível sem validade retorna
  `400 VALIDADE_OBRIGATORIA`. Datas invertidas retornam `400 DATAS_INVALIDAS`.
  Código de lote em branco retorna `400 CODIGO_LOTE_INVALIDO`.
- Consulte o lote em `GET /estoque/lotes?produto=<id>`. Após o cadastro, use as
  rotas de estoque para entradas e ajustes. `PATCH /produtos/{id}` rejeita
  `estoqueInicial`.

## Correções de contrato — Bloco 1

- Campos inteiros de entrada não aceitam números JSON de ponto flutuante,
  inclusive 1.0; erro 400. BigDecimal monetário permanece decimal. Quantidade
  de item/entrada e deltaQuantidade de ajuste são obrigatórios; pesoGramas
  continua opcional. Parâmetros inteiros de consulta rejeitam frações.
- Novo recebimento em venda anônima após estorno deve quitar todo o saldo.
  Caso deixe saldo parcial, responder 409/CLIENTE_OBRIGATORIO sem lançamento.
  Estorno/cancelamento e repetição idempotente do original permanecem válidos.
- JWT recebido exige expiração futura válida; exp ausente, inválido, vencido ou
  igual ao instante atual resulta em 401. Emissão permanece em 900 segundos.
- Respostas 401 incluem WWW-Authenticate: Bearer; respostas 405 preservam Allow.
- 415 para Content-Type não suportado e 406 para representação não aceitável,
  preservando cabeçalhos do Spring, incluindo Accept quando disponível.
  Nesses dois erros, responder ProblemDetail em application/problem+json somente
  se Accept admitir essa representação (ou estiver ausente); caso contrário,
  responder sem corpo. Respeitar q=0 específico, mesmo com wildcard permitido.
- Login pode retornar 429/LIMITE_LOGIN após o limite local de tentativas.
  OpenAPI documenta 429 no login, 405/406 nas operações, 415 nas operações com
  corpo, os cabeçalhos 401/405 e os campos inteiros obrigatórios.

## Correções de contrato — Bloco 2

- GET /clientes, GET /clientes/{id}, POST /clientes e PATCH /clientes/{id}
  retornam ClienteView com `version`, inteiro int64 não negativo gerenciado
  pelo servidor. Na listagem, o campo pertence a cada elemento de content.
  POST mantém os campos de criação anteriores; enviar version no POST é 400.
- PATCH /clientes/{id} exige `version` não nulo e não negativo, inclusive para
  desativar/reativar. Os demais campos permanecem opcionais. Exemplo:
  `{"ativo":false,"version":7}`. Retorna a versão atual após flush; ela só é
  incrementada pelo JPA se ocorrer alteração persistida.
- Version ausente, nulo, negativo, fracionário, malformado ou fora de int64:
  400. Version diferente da versão lida: 409/VERSAO_DESATUALIZADA. Corrida
  detectada na persistência: 409/CONFLITO, sem mensagem interna do provedor.
  Consumidor deve consultar o estado atual antes de decidir reenviar.
- GET /vendas preserva JSON, paginação, filtros, ordenação e propriedade. A
  listagem usa totais agregados em lote; histórico de pagamentos permanece
  nas respostas de detalhe. Vendas sem pagamentos válidos têm totalPago zero;
  canceladas têm saldoAReceber zero. Nenhuma alteração nos DTOs de vendas.

## Correções de contrato — Bloco 3

Respostas 500/ERRO_INTERNO do handler global acrescentam `eventId`, string UUID
gerada no servidor. Esse identificador permite localizar o único registro
interno do evento. Status, title, code e detail seguro permanecem; nenhuma
mensagem interna, classe de exceção ou stack trace é enviada. Exemplo dos
campos relevantes: `{"status":500,"code":"ERRO_INTERNO","detail":"Não foi possível concluir a operação.","eventId":"00000000-0000-4000-8000-000000000001"}`.

OpenAPI documenta eventId como string/uuid somente nos schemas 500 das 25
operações existentes. Não é ID fornecido pelo cliente nem cabeçalho novo.
Erros esperados não recebem eventId. Nenhuma alteração em rotas, parâmetros,
DTOs, validações, códigos HTTP, cabeçalhos ou respostas de sucesso; o
encapsulamento das entidades não participa do contrato REST.

## Compatibilidade de stack — Bloco 4

Migração para Boot 4.2/Jackson 3 preserva as 19 rotas e 25 operações, DTOs,
OpenAPI, respostas de sucesso, status/cabeçalhos de erro, autenticação e eventId.
Valores BigDecimal mantêm precisão; LocalDate e Instant continuam strings ISO.
Inteiros nulos/omissos mantêm o caminho de validação anterior (quantidades com
@Min retornam 400/VALIDACAO com fieldErrors); frações continuam 400 sem truncar.
O parser exige um único objeto JSON: conteúdo adicional após o objeto é
requisição inválida, 400/REQUISICAO_INVALIDA antes de executar o serviço.

## Precisões finais — reauditoria

- JWT com subject ausente, vazio ou UUID malformado recebe 401/NAO_AUTENTICADO,
  ProblemDetail e WWW-Authenticate: Bearer. Subject deve ser UUID textual
  canônico, com hexadecimal em qualquer caixa. Usuário inexistente/inativo
  também recebe 401; atividade e perfil atuais vêm do servidor. Assinatura,
  exp/nbf/emissor/audiência e emissão de 900 segundos permanecem.
- Nos corpos JSON, enums exigem seus nomes textuais; ordinais numéricos e
  strings numéricas não são aceitos. Booleanos exigem true/false JSON, não
  números ou strings. Números, inclusive dinheiro, não aceitam strings;
  campos textuais não aceitam números/booleanos. Datas não aceitam números.
  String vazia não representa null para enum, número, booleano, data ou UUID.
  Incompatibilidades retornam 400/REQUISICAO_INVALIDA antes dos serviços.
- Null real e omissões preservam as regras anteriores de campos opcionais e
  PATCH; quantidades obrigatórias continuam sujeitas a Bean Validation.
  Texto opcional pode continuar vazio. BigDecimal numérico preserva precisão;
  datas ISO, UUIDs e nomes válidos dos enums permanecem. Parâmetros de query
  mantêm a conversão textual própria de HTTP, sem confundi-la com corpo JSON.
- Não há mudança em rotas, DTOs, schemas, status de sucesso ou campos de erro.
  O endurecimento rejeita entradas incompatíveis com os tipos já documentados.

## Bootstrap administrativo — configuração local

Em banco vazio, configurar `BWSERP_EMPRESA_NOME` para criar a empresa inicial.
Quando a empresa inicial ativa ainda não tem ADMIN ativo, configurar
`BWSERP_ADMIN_NOME`, `BWSERP_ADMIN_EMAIL` e `BWSERP_ADMIN_SENHA`. Senhas
de contas novas seguem a política do Bloco 05.7. O email é normalizado e a senha
é armazenada com BCrypt. O provisionamento é executado no startup sob lock
transacional e preserva empresas e usuários existentes. Uma configuração
obrigatória inválida produz uma mensagem segura e impede a inicialização.

## Fase 04 — Bloco 04.1A: sessões e antiforgery (contrato vigente)

Esta seção substitui o fluxo anterior de autenticação sem cookies. Demais
contratos e perfis permanecem. JWTs antigos sem `sid` recebem 401.

| Método e rota `/api/v1` | Entrada/autenticação | Sucesso |
|---|---|---|
| GET `/auth/csrf` | Cookies atuais; `Origin` exato ou `Referer` da allowlist | 200 `{csrfToken}` e cookie antiforgery HttpOnly |
| POST `/auth/login` | JSON `{email,senha}`, cookie antiforgery, `Origin`, `X-CSRF-TOKEN` | 200 `{accessToken,expiresIn,usuario}`; novos cookies e header `X-CSRF-TOKEN` |
| POST `/auth/refresh` | Sem corpo; cookies de refresh/antiforgery, `Origin`, `X-CSRF-TOKEN` | Mesmo JSON do login; rotação de ambos os cookies/header |
| POST `/auth/logout` | Sem corpo; cookies e proteção antiforgery | 204; revoga família atual e remove cookies; idempotente |
| POST `/auth/logout-all` | Sem corpo; refresh atual válido, cookies e proteção antiforgery | 204; revoga todas as sessões do próprio usuário e remove cookies |
| GET `/auth/me` | Somente Bearer com `sid` válido | 200, mesmo `UsuarioUsuarioView` anterior |

Bootstrap `/auth/csrf` fecha o requisito pré-login sem sessão HTTP adicional.
Nos cinco endpoints que usam cookies, enviar `credentials: include` e omitir
Authorization (um Bearer vencido seria rejeitado antes do controller). POST
exige `Origin` explicitamente; ausência, `null`, origem externa ou antiforgery
inválido/expirado resultam em 403. Apenas GET `/auth/csrf` admite `Referer` como
alternativa, para fetch de mesma origem. Sem ambos, falha fechado. A allowlist
`BWSERP_CORS_ORIGINS` deve incluir a origem pública exata, mesmo com proxy de
mesma origem; vazia bloqueia esses fluxos. CORS credentials e exposição do
header antiforgery ficam restritos às cinco rotas; `/me` e demais módulos
preservam CORS sem credentials e exigem Bearer.

O antiforgery é double-submit **assinado** HMAC-SHA256, com nonce de 256 bits,
prazo de 24h e vínculo ao digest do refresh atual (contexto pré-login quando
inexistente). Comparação constante; cookies duplicados não são aceitos como
uma credencial única. Bootstrap entrega o token pelo JSON; login/refresh o
substituem pelo header exposto `X-CSRF-TOKEN`. O cookie antiforgery também é
HttpOnly, pois não precisa ser lido por script.

Cookies padrão: `__Host-bwserp-refresh` e `__Host-bwserp-csrf`, HttpOnly, Secure,
SameSite=Strict, Path=/, sem Domain/Max-Age persistente. Refresh só em cookie,
nunca JSON/header próprio/URL. `BWSERP_AUTH_COOKIE_SECURE=false` habilita os
nomes sem prefixo `__Host-` apenas com allowlist exclusivamente HTTP de loopback;
outros casos impedem startup. Produção mantém o padrão `true` e HTTPS. Não há
suporte default a topologia cross-site (`SameSite=None`).

Access permanece 900s e contém `sid`; a sessão é validada no PostgreSQL a cada
autenticação. Atividade Bearer válida e refresh atualizam a inatividade de 8h;
a sessão nunca ultrapassa 24h da criação. Instantes exatos dos limites já são
inválidos. Reter token consumido permite detectar reutilização e revogar a
família inteira com commit anterior ao 401, sem tolerância. Resposta perdida
após rotação pode exigir novo login. Logout-all com token consumido retorna
401 e revoga a família identificada, sem autorizar revogação global por uma
credencial consumida. Reativação não recupera sessões antigas; nome isolado
não revoga, desativação/alteração efetiva de perfil revogam na transação da edição.

Respostas de autenticação têm `Cache-Control: no-store`. Refresh inválido e
logout removem cookies quando processados pelo controller. Erros continuam
ProblemDetail seguros, sem tokens/digests; 401 preserva WWW-Authenticate: Bearer.
OpenAPI gerado documenta cookie/header/origem, novos endpoints e respostas.

## Fase 04 — Bloco 04.2A: contexto da empresa

O login continua por email normalizado globalmente único. O backend obtém o
usuário, a empresa e o perfil no servidor e verifica o vínculo com a sessão.
Empresa inativa recebe 401 em login, Bearer e refresh. As rotas, os DTOs e o
formato do JWT de 04.1A continuam válidos. Os corpos rejeitam campos extras,
inclusive `empresaId`. Headers e parâmetros de consulta jamais selecionam a
empresa.

Listagens, contagens, estoque, vendas, recebimentos e dashboard retornam dados
da empresa autenticada. ADMIN administra somente a própria empresa, inclusive
o último ADMIN ativo. VENDEDOR mantém as permissões e a propriedade anteriores
dentro da empresa. Um recurso de outra empresa é tratado como ausente (404)
em operações por ID. Filtros por referência externa retornam página vazia.
Falta de permissão por perfil ou propriedade dentro da própria empresa mantém
403. SKU é único por empresa. Email duplicado mantém 409 global. Idempotência
de venda usa empresa, operador e chave. Recebimento usa empresa, venda,
operador e chave. Chaves e hashes legados mantêm os mesmos valores.

## Fase 04 — Bloco 04.3A — recuperação comercial

A API usa a empresa e o usuário do Bearer. A chave obrigatória aceita de 1 a
100 caracteres em `[A-Za-z0-9._:-]`. Seu escopo inclui empresa, usuário e o
tipo de operação. Recebimento e cancelamento incluem a venda. Estorno inclui a
venda e o pagamento. Entrada, ajuste e perda compartilham o escopo ESTOQUE.

1. `POST /operacoes` com a chave no header e um corpo da tabela abaixo prepara
   a intenção e retorna sua referência (200), inclusive em repetição idêntica.
2. Execute a rota comercial com a mesma chave e o corpo `dados`. Os POSTs
   comerciais também registram a preparação quando chamados diretamente.
3. Após autenticação, `GET /operacoes?chave=…&page=0&size=20` localiza as
   referências do próprio operador. A chave é um filtro opcional. Cada
   referência contém `id`, `chave`, `escopo`, alvos quando aplicáveis,
   `criadaEm` e `concluidaEm`.
4. `GET /operacoes/{id}` retorna `operacao`, `versaoConteudo`, `intencao` e
   `resultado`. Com conclusão pendente, `concluidaEm` e `resultado` são
   nulos. Se a tentativa anterior estiver em voo ou seu resultado for
   desconhecido, repita a mesma intenção com a mesma chave. A consulta
   é somente leitura. Para conhecer o estado comercial atual, consulte
   a venda ou estoque pelos endpoints regulares.

| `tipo` na preparação | Outros campos além de `dados` | Rota comercial relativa a `/api/v1` |
|---|---|---|
| `VENDA` | | `POST /vendas` |
| `RECEBIMENTO` | `vendaId` | `POST /vendas/{id}/pagamentos` |
| `CANCELAMENTO` | `vendaId` | `POST /vendas/{id}/cancelamento` |
| `ESTORNO` | `vendaId`, `pagamentoId` | `POST /vendas/{id}/pagamentos/{pagamentoId}/estorno` |
| `ENTRADA` | | `POST /estoque/entradas` |
| `AJUSTE` | | `POST /estoque/ajustes`, com `dados.tipo` igual a `AJUSTE` ou `PERDA` |

Exemplo de preparação de recebimento:

```json
{
  "tipo": "RECEBIMENTO",
  "vendaId": "00000000-0000-4000-8000-000000000002",
  "dados": {"forma": "PIX", "valor": 50.25}
}
```

- Mesmo escopo e chave com conteúdo diferente retornam `409 CHAVE_REUTILIZADA`.
  Vendas, recebimentos e estoque retornam 201 na criação e 200 na repetição.
  Cancelamento e estorno retornam 200 e preservam o primeiro ato, mesmo se uma
  nova chave solicitar uma transição já concluída. A recuperação de dados
  legados de venda e recebimento continua disponível por repetição do POST
  compatível. Apenas intenções registradas aparecem na listagem.
- As escritas de estoque retornam `movimento` (com ID, tipo, delta e lote) e
  `loteAposOperacao` (snapshot após a escrita). O replay conserva ambos mesmo
  após mudanças de saldo.
- Para confirmar a venda, cada item exige `precoEsperado`, decimal positivo
  com até duas casas. O campo de entrada `valorUnitario` foi removido. O
  servidor calcula o total e retorna `409 PRECO_DIVERGENTE` quando a
  expectativa difere do preço vigente sob lock. Revise o preço e confirme
  conteúdo alterado com outra chave após receber a rejeição. Replays
  concluídos devolvem o resultado gravado mesmo após alterações de catálogo.
- Venda, recebimento e movimentação exibem `usuarioNomeNoEvento` com
  `usuarioId`. Cancelamento acrescenta `canceladaPorNomeNoEvento` e estorno
  acrescenta `estornadoPorNomeNoEvento`. Nome nulo indica ausência de
  snapshot histórico. Administração continua condicionada à autorização
  vigente, e o acesso a intenções pertence ao próprio operador.

## Fase 04 — Bloco 04.4A — cadastro público e recuperação de senha

Envie `application/json` e omita Bearer, cookies e antiforgery. Os corpos
rejeitam campos desconhecidos. As respostas têm `Cache-Control: no-store`
e os sucessos têm corpo vazio.

| Rota relativa a `/api/v1` | Campos obrigatórios do JSON | Sucesso |
|---|---|---|
| `POST /auth/cadastro` | `nomeResponsavel`, `cpf`, `email`, `telefone`, `senha`, `endereco`. Para PJ, também `cadastrarComoEmpresa: true`, `razaoSocial` e `cnpj`. | `201 Created` |
| `POST /auth/recuperacao-senha/solicitacoes` | `email` | `202 Accepted` |
| `POST /auth/recuperacao-senha/redefinicao` | `token`, `senha` | `204 No Content` |

- Cadastro cria um tenant pendente de ativação e seu primeiro ADMIN na mesma
  transação, com vínculo e perfil definidos pelo servidor. Para PF, o nome
  cadastral do tenant é o nome completo do responsável. Para PJ, é a razão
  social. `cadastrarComoEmpresa` ausente, nulo ou falso seleciona PF. Nesse
  caso, deixe `razaoSocial` e `cnpj` ausentes ou nulos. O acesso comercial
  fica bloqueado e o cadastro não emite sessão.
- Nome completo tem até 120 caracteres e razão social até 160. Email tem
  até 254 caracteres e segue a normalização do login. A senha segue a política
  do Bloco 05.7. CPF e CNPJ são strings com ou
  sem máscara e precisam de dígitos verificadores válidos. O CNPJ aceita
  letras de A a Z, em qualquer caixa, nas primeiras 12 posições. As duas
  últimas são dígitos. O telefone é uma string brasileira com DDD, com
  10 ou 11 dígitos nacionais. Aceita formatação e o prefixo opcional 55,
  com ou sem sinal de mais. O backend guarda os dígitos nacionais.
- O objeto `endereco` contém `cep`, `logradouro`, `numero`, `bairro`,
  `cidade` e `uf`, todos obrigatórios e em texto. `complemento` é opcional.
  O CEP tem oito dígitos e aceita hífen após o quinto. O número aceita
  `S/N`. A UF é uma sigla brasileira de dois caracteres. Os limites de
  logradouro, número, bairro, cidade e complemento são 160, 20, 120, 120 e
  120 caracteres, respectivamente.
- Email, CPF do responsável e CNPJ são globalmente únicos após normalização,
  inclusive sob concorrência. Duplicidade retorna `409 EMAIL_DUPLICADO` ou
  `409 DOCUMENTO_DUPLICADO`, com mensagens sem os valores cadastrados.
  O contrato de criação de usuários secundários continua sem CPF e telefone.
- Solicitação retorna o mesmo `202` para email cadastrado, desconhecido ou
  inativo, inclusive quando o envio falha ou é suprimido. A emissão ocorre
  fora da requisição HTTP. Uma emissão confirmada substitui o token anterior,
  mesmo se a entrega falhar. O token tem 43 caracteres Base64URL e vence
  exatamente 30 minutos após a emissão. A mensagem usa a URL de recuperação
  configurada com o fragmento `#token=…`. O cliente envia o valor no JSON da
  redefinição.
- Token bem formado inexistente, substituído, expirado ou consumido produz
  `400 TOKEN_RECUPERACAO_INVALIDO`. Em caso de sucesso, o backend consome o
  token, troca a senha e revoga todas as sessões do titular na mesma
  transação. O consumidor volta ao fluxo normal de login.
- Por instância e endereço remoto do servlet, permitem-se 5 cadastros, 10
  solicitações e 10 redefinições a cada 15 minutos, em janelas independentes.
  Exceder o limite da rota retorna `429 LIMITE_CONTA_PUBLICA`. Solicitações
  também têm limite de 3 por email normalizado em 30 minutos, com o mesmo
  `202` quando excedido.

## Fase 05 — Bloco 05.1 — assinaturas e plataforma

O cadastro PF/PJ mantém a resposta `201` vazia e inclui, na mesma transação,
a assinatura `COMERCIAL/PENDENTE_PAGAMENTO`. Login, Bearer e refresh da sessão
completa exigem usuário ativo, empresa ativa e cobertura elegível. O login de
plataforma conserva o fluxo de sessão e devolve o perfil `SUPER_ADMIN`. Esse
perfil tem acesso à plataforma e a `GET /auth/me`. As operações comerciais
continuam reservadas a ADMIN e VENDEDOR no próprio tenant. As operações
comuns de usuário só aceitam esses dois perfis.

| Rota relativa a `/api/v1` | Autorização e resposta |
| --- | --- |
| `POST /assinatura/acesso` | JSON com `email` e `senha`, sem cookies nem antiforgery. ADMIN ativo de empresa pendente ou comercialmente bloqueada recebe `200` com `accessToken` e `expiresIn: 300`. Credenciais ou condição inválidas retornam `401` genérico. Compartilha o limite por origem do login, com `429`. |
| `GET /assinatura` | ADMIN do próprio tenant com sessão completa ou Bearer de cobrança. Os dados vêm da empresa da sessão. O Bearer de cobrança vence em cinco minutos e não tem refresh. Suas outras rotas de cobrança estão na seção do Bloco 05.2. |
| `GET /plataforma/empresas` | SUPER_ADMIN. Página com `id`, `nome`, `ativo`, `ativacaoPendente`, `modalidade`, `situacao` e `elegivel`. Filtros opcionais `modalidade` e `situacao`, `page` padrão 0 e `size` padrão 20, máximo 100. |
| `GET /plataforma/empresas/{id}/assinatura` | SUPER_ADMIN. Detalhe da assinatura e da elegibilidade da empresa alvo. |
| `POST /plataforma/empresas/{id}/vip/concessao` | SUPER_ADMIN. JSON com `motivo` obrigatório de até 240 caracteres e `terminaEm` opcional, em ISO 8601. Ausente ou nulo concede gratuidade permanente. Sucesso `200` vazio. |
| `POST /plataforma/empresas/{id}/vip/revogacao` | SUPER_ADMIN. JSON com `motivo` obrigatório de até 240 caracteres. Sucesso `200` vazio. |
| `GET /plataforma/indicadores` | SUPER_ADMIN. Lista de combinações existentes de `modalidade` e `situacao` com `total`. A contagem inclui empresas administrativamente inativas. |

O detalhe retorna `empresaId`, modalidade, situação, atividade, pendência,
elegibilidade, vigência da gratuidade, cobertura paga, carência, cancelamento
agendado e término efetivo. `acoesPermitidas` informa as ações de cobrança disponíveis para o próprio ADMIN. O detalhe
omite referências Stripe e informações de cartão. Datas finais são exclusivas.

As mutações VIP exigem `Idempotency-Key`. A repetição com mesmo tenant, ator,
operação e conteúdo retorna o sucesso confirmado sem repetir a mudança. A
reutilização incompatível retorna `409 CHAVE_REUTILIZADA`. Tenant ausente
retorna `404`. Conflitos com modalidade INTERNA, cobrança existente,
Checkout aberto/incerto ou revogação sem VIP vigente retornam `409 VIP_INCOMPATIVEL`.
O motivo deve conter somente a justificativa operacional.

As rotas de assinatura e plataforma usam `Cache-Control: no-store` e
`ProblemDetail`. Credencial ausente ou inválida retorna `401` e autorização
insuficiente retorna `403`. As contas permanentes seguem fora da recuperação
pública, que preserva o `202` genérico.

## Fase 05 — Bloco 05.2 — Stripe

O corpo do Checkout hospedado passa a seguir o Bloco 06.4B para novas tentativas e retomadas sem prova.

| Rota relativa a `/api/v1` | Contrato |
| --- | --- |
| `POST /assinatura/checkout` | ADMIN do próprio tenant, com sessão completa ou Bearer de cobrança. Sem parâmetros de contratação. `200` com `url` e `expiraEm` quando a sessão hospedada pode ser usada. `202` vazio enquanto a tentativa está em resolução, inclusive após o encerramento do Checkout anterior. Repetir a rota para recuperar a sessão ou contratar quando permitido. `409 CHECKOUT_INCOMPATIVEL` para condição incompatível com contratação. |
| `POST /assinatura/portal` | Mesma autorização. Sem parâmetros. `200` com `url` hospedada. `409 PORTAL_INDISPONIVEL` se o tenant não tem assinatura Stripe vinculada ou se a modalidade ou o ambiente impedem o acesso. |
| `POST /webhooks/stripe` | JSON snapshot original de até 256 KiB e cabeçalho `Stripe-Signature`. `204` para evento irrelevante, já registrado ou confirmado em armazenamento. `400 STRIPE_WEBHOOK_INVALIDO` para assinatura, corpo ou ambiente inválido. `503 STRIPE_INDISPONIVEL` quando a integração ou o registro durável estiver indisponível. |
| `GET /plataforma/indicadores/receita-recorrente` | SUPER_ADMIN. Objeto com `moeda` (`BRL`), `assinaturasAtivas` e `receitaMensalRecorrenteContratadaCentavos`. O contrato de contagens de `GET /plataforma/indicadores` continua disponível. |

Checkout e Portal também respondem `503 STRIPE_INDISPONIVEL` com a
integração desabilitada. A sessão do solicitante determina o tenant. Customer,
Price, URLs de retorno e chaves de idempotência são resolvidos no servidor.
As respostas usam `Cache-Control: no-store`. O detalhe próprio anuncia
`CHECKOUT` e `PORTAL` conforme disponibilidade local. As condições são
conferidas novamente no POST. O detalhe para SUPER_ADMIN não oferece ações
do tenant. A página de retorno pode consultar o detalhe próprio para acompanhar
a confirmação assíncrona da cobertura.

## Fase 05 — Bloco 05.7 — Senhas novas

Cadastro público, redefinição de senha, criação de usuários e provisionamento
de contas novas aplicam a mesma política.

> Mínimo de 8 caracteres, com letras maiúsculas e minúsculas, pelo menos um número e um caractere especial.

A composição reconhece letras maiúsculas e minúsculas, dígitos decimais e
pontuação ou símbolos Unicode. Espaços não contam como caractere especial.
O backend mantém o limite técnico de 72 bytes UTF-8 antes de aplicar BCrypt.
O login continua aceitando as senhas existentes dentro dos limites técnicos.

## Fase 05 — Bloco 08B — Contratação integrada

O cadastro e o corpo do Checkout Elements passam a seguir o Bloco 06.4B.

O cadastro PF/PJ continua em `POST /auth/cadastro` com `201` vazio. Na mesma
jornada, use as credenciais já informadas para pedir acesso à contratação.
Se a resposta do cadastro se perder ou a conta já existir com cobertura
bloqueada, a retomada começa pela mesma prova de credenciais. O servidor
resolve empresa, ADMIN, Customer, plano e tentativa.

| Rota relativa a `/api/v1` | Entrada | Sucesso |
| --- | --- | --- |
| `POST /assinatura/contratacao/acesso` | JSON `{email,senha}`, `Origin` e antiforgery de `GET /auth/csrf`. ADMIN ativo de empresa pendente de ativação ou bloqueada comercialmente. | `200 {fluxo,usuarioId,expiraEm,csrfToken}` e cookies restritos. Uma nova emissão substitui a credencial anterior deste navegador. |
| `POST /assinatura/contratacao/checkout` | Sem corpo. Cookie restrito, `X-Contratacao-Fluxo`, `Origin` e `X-CSRF-TOKEN` da contratação. | `200 {clientSecret,expiraEm}` para uma sessão Elements aberta e válida. `202` vazio enquanto a tentativa ou a confirmação está em resolução. |
| `GET /assinatura/contratacao` | Cookie restrito e `X-Contratacao-Fluxo`. | `200 {estado,acoesPermitidas}`. Consulta local sem efeitos comerciais. |
| `POST /assinatura/contratacao/sessao` | Sem corpo. Cookie restrito, `X-Contratacao-Fluxo`, `Origin` e `X-CSRF-TOKEN` da contratação. | `202` vazio enquanto a empresa está inelegível. `200` no formato de `/auth/login` quando elegível, com consumo da credencial, remoção dos cookies restritos e novos cookies normais e header `X-CSRF-TOKEN`. |

`fluxo` é um UUID enviado no header das três rotas após o acesso. Mantenha
`usuarioId` para conferir a identidade em `GET /auth/me` com o Bearer da
sessão normal antes do dashboard. Use `credentials: include` na jornada,
omita Authorization e use a mesma origem para frontend e API. POST exige
`Origin` exato da allowlist. Quando o navegador envia `Sec-Fetch-Site`,
somente `same-origin` é aceito nessas mutações. `csrfToken` do acesso
acompanha o cookie antiforgery da contratação, em contexto distinto do
antiforgery de login e refresh.

Os cookies `__Host-bwserp-contratacao` e `__Host-bwserp-csrf-contratacao`
são HttpOnly, Secure, SameSite=Strict e Path=/, sem Domain. A exceção de
loopback segue `BWSERP_AUTH_COOKIE_SECURE` e usa os nomes sem `__Host-`.
A credencial é opaca e tem validade máxima de 30 minutos. A troca atômica
revalida perfil, atividade, tenant e elegibilidade. Logout, redefinição de
senha e revogação do acesso invalidam a continuação conforme o vínculo
vigente. Use `GET /auth/csrf` para o antiforgery normal nas rotas de
logout e refresh.

| Estado | Ações e comportamento |
| --- | --- |
| `DISPONIVEL` | `INICIAR_CHECKOUT`. Criar a próxima tentativa quando a anterior estiver resolvida. |
| `CHECKOUT_ABERTO` | `RETOMAR_CHECKOUT`. Repetir o POST recupera a sessão existente. Stripe.js informa recusa ou ação adicional ao navegador. Após recusa, corrija o cartão na sessão aberta. |
| `CHECKOUT_HOSPEDADO` | `RETOMAR_CHECKOUT_HOSPEDADO`. Obter Bearer de cobrança pela rota legada `/assinatura/acesso` e usar `POST /assinatura/checkout` para recuperar a URL original. |
| `PROCESSANDO` | `RECUPERAR_CHECKOUT` quando a tentativa está incerta ou aguarda confirmação de expiração. `USAR_PORTAL` quando há assinatura vinculada e o Portal do fluxo legado está disponível. Consulte o estado antes de tentar outra contratação. |
| `APROVADA` | `CONCLUIR_ACESSO`. A confirmação de cobertura depende do ERP. A conclusão da Checkout Session vincula a assinatura e ainda pode deixar a cobertura pendente. |
| `INDISPONIVEL` | Lista de ações vazia. A modalidade, o ambiente ou a configuração impedem a operação naquele momento. |

Os `202` anunciam `Retry-After: 2`. A preparação dos campos de pagamento
tem uma janela de consulta de até 60 segundos. A confirmação da cobertura
tem uma janela de até 150 segundos, limitada pela expiração da credencial
restrita, para acomodar os ciclos de reconciliação. As consultas são
sequenciais e espaçadas em pelo menos 2 segundos. A consulta manual
permanece disponível como recuperação. A consulta de cobertura não confirma
o pagamento novamente. Um `202` explícito na troca mantém a consulta de
estado, com nova troca somente quando o ERP autorizar. Após perda da
resposta da troca, tente obter a sessão
pelos cookies normais com `GET /auth/csrf` e `POST /auth/refresh`.
Confira `/auth/me` antes de navegar. Se faltarem cookies válidos, peça as
credenciais novamente. Para conta já elegível, use o login normal.

As respostas usam `Cache-Control: no-store`. Erros da API usam
`ProblemDetail`. Credenciais de acesso inválidas ou condição de conta
incompatível retornam o mesmo `401 CREDENCIAIS_INVALIDAS`. Cookie restrito
ausente, expirado, consumido ou fluxo divergente retornam
`401 NAO_AUTENTICADO` após as validações de requisição aplicáveis.
Origem ou antiforgery rejeitado retorna `403`. Header de fluxo exigido
ausente ou malformado retorna `400`. O limite por origem é compartilhado
com o login e o acesso de cobrança, com `429 LIMITE_LOGIN`.
O checkout Elements devolve `409 CHECKOUT_HOSPEDADO_EM_ANDAMENTO` enquanto
houver tentativa hospedada. A rota de checkout legado devolve
`409 CHECKOUT_ELEMENTS_EM_ANDAMENTO` na situação inversa. As demais
incompatibilidades usam `409 CHECKOUT_INCOMPATIVEL` e a indisponibilidade de
integração usa `503 STRIPE_INDISPONIVEL`.

`BWSERP_STRIPE_URL_ELEMENTS` define o retorno HTTPS fixo para a jornada
incorporada. Com o valor ausente, Elements fica indisponível. A sessão
segue o Price recorrente fixado no backend e a tentativa mantém seu modo
durante a recuperação. Mantenha `clientSecret`, senhas, dados do cartão e
tokens fora de URLs do ERP, logs, telemetria e armazenamento legível pelo
JavaScript. A compatibilidade efetiva de Elements com recorrência, 3DS,
recusas e controles pré-captura aguarda homologação externa.

## Fase 06 — Bloco 06.4B — Documentos jurídicos e manifestações

| Rota relativa a `/api/v1` | Contrato |
| --- | --- |
| `GET /documentos-juridicos` | Público. `200 {documentos, oferta}`. A lista tem até um documento vigente por tipo. A oferta tem `{valorCentavos:990, moeda:"BRL", periodicidade:"MENSAL"}`. Uma lista incompleta indica que a jornada de aceite ainda está indisponível. |
| `GET /documentos-juridicos/{id}` | Público. `200 {versao, conteudo}` para uma versão publicada e com vigência iniciada, inclusive histórica. `404` para rascunho, versão futura ou catálogo de outro ambiente. Conteúdo Markdown em UTF-8. |
| `GET /assinatura/aceites?page=0&size=20` | Bearer ADMIN ou Bearer restrito de cobrança da própria empresa. Página de manifestações, com ID, empresa, usuário, tipo, instante UTC, referência opcional de tentativa, versão e oferta quando aplicável. Ordenação por momento decrescente e ID crescente. |
| `GET /assinatura/aceites/{id}` | Mesma autorização. `200 {manifestacao, conteudo}` para a versão exata registrada. `404` se o ID não existir na própria empresa. Ambas as rotas privadas usam `Cache-Control: no-store`. |
| `POST /auth/cadastro` | PF e PJ acrescentam `manifestacoes` ao JSON existente. A criação do tenant, administrador, assinatura pendente e manifestações é atômica. Mantém `201` sem corpo. |
| `POST /assinatura/checkout` e `POST /assinatura/contratacao/checkout` | Os controles de Bearer ou cookie/antiforgery/fluxo existentes continuam aplicáveis. Para iniciar nova tentativa ou retomar uma tentativa anterior sem prova, enviar `{manifestacoes, oferta}`. Em retomada com prova, enviar POST sem corpo para reutilizá-la ou reenviar os dados exatos registrados para a tentativa. Mantêm as respostas `200`/`202`. A tentativa nova, inclusive recontratação, nunca usa automaticamente o aceite de cadastro ou de outra tentativa. |

`manifestacoes` contém `aceiteTermos`, `aceiteCondicoes` e `cienciaPrivacidade`. Cada campo recebe `{documentoId, versao, hashSha256, confirmado:true}`. A referência vem de `documentos[].versao`, que contém `{id,tipo,versao,estado,hashSha256,vigenciaEm}`. Usar `id` como `documentoId`. Obter ciência da Política como manifestação separada. Ela não constitui consentimento para outras finalidades. O servidor define empresa, ator, instante e oferta persistida. Para nova tentativa, o backend compara versão e hash com o catálogo vigente e a oferta com os valores do servidor. Se a versão mudar após uma tentativa gravada, seu conteúdo histórico continua disponível pela prova.

`409 MANIFESTACOES_OBRIGATORIAS` indica ausência, recusa ou tentativa sem prova cujo POST não contém as confirmações. `409 DOCUMENTO_DIVERGENTE` indica ID, versão ou hash incompatível. `409 OFERTA_DIVERGENTE` indica condições diferentes da oferta esperada. `409 DOCUMENTOS_INDISPONIVEIS` indica catálogo incompleto ou inelegível. Erros de formato retornam `400`. A V11 não cria documentos aprovados nem aceita minutas automaticamente. O parâmetro `BWSERP_JURIDICO_DOCUMENTOS_SINTETICOS=true` usa somente versões `SINTETICO`, em ambiente controlado e incompatível com Stripe em modo produção. O catálogo padrão usa somente `APROVADO`. O Portal e a reconciliação de cobranças existentes mantêm seus contratos.

## Fase 06 — Bloco 05B.6A — Minha conta

Rotas sob `/api/v1/minha-conta`. Use Bearer de sessão completa de ADMIN ou
VENDEDOR. As respostas usam `Cache-Control: no-store`. Empresa e usuário vêm da
sessão autenticada. Corpos JSON rejeitam campos desconhecidos.

| Rota | Corpo | Sucesso |
|---|---|---|
| `GET /minha-conta` | — | `200` Dados pessoais |
| `PATCH /minha-conta` | `nome` e/ou `telefone` | `200` Dados pessoais atualizados |
| `POST /minha-conta/senha` | `senhaAtual`, `novaSenha` | `200 {accessToken,expiresIn,usuario}`, novos cookies HttpOnly e `X-CSRF-TOKEN` |
| `GET /minha-conta/empresa` | — | `200` Dados cadastrais |
| `PATCH /minha-conta/empresa/endereco` | Objeto de endereço do cadastro público | `200` Dados cadastrais atualizados |
| `POST /minha-conta/empresa/conversao-pj` | `razaoSocial`, `cnpj` | `200` Dados cadastrais PJ |

- Dados pessoais contêm `id`, `nome`, `telefone`, `cpf`, `email` e
  `titularContratacao`. CPF e e-mail são somente leitura. CPF e telefone
  podem ser nulos em contas sem esses dados. O PATCH mantém campos omitidos
  ou nulos e exige ao menos um valor. Nome tem até 120 caracteres e telefone
  segue o formato do cadastro público.
- A troca voluntária exige Bearer completo e o refresh vigente da mesma sessão,
  em cookies, além de `Origin` permitido e `X-CSRF-TOKEN` vinculado ao refresh.
  Obtenha o antiforgery em `GET /auth/csrf` e envie a requisição com credenciais.
  A sessão e o vínculo Bearer/refresh são conferidos sob lock. Credenciais
  inválidas retornam `401` e falhas de origem ou antiforgery retornam `403`.
- A troca valida a senha atual e aplica a política vigente à nova senha, com
  limite de 72 bytes UTF-8. Senha atual incorreta retorna
  `400 SENHA_ATUAL_INVALIDA`. Na mesma transação, a API troca a senha,
  invalida a recuperação pendente, revoga as credenciais anteriores e demais
  sessões do usuário e emite uma sucessora para a sessão atual. A sucessora
  preserva o prazo absoluto original. Reutilizar um refresh anterior nunca
  autoriza acesso à sucessora. O refresh novo segue apenas no cookie.
- Ao receber `200`, o navegador recebe os novos cookies e o cliente confirma
  a identidade em `GET /auth/me` usando o Bearer recebido. Depois instala o
  Bearer em memória e permanece em Minha conta. Se não puder confirmar a renovação após o envio,
  deve descartar as credenciais locais em caso de resultado incerto e pedir
  novo login, sem repetir o POST. A redefinição por e-mail mantém a revogação
  integral das sessões e não emite sucessora.
- Somente o titular consulta ou altera dados da empresa. O perfil ADMIN por
  si só não concede acesso cadastral. Empresas sem titular reconhecido e
  outros usuários recebem `403 ACESSO_NEGADO`. Contas da plataforma e
  credenciais de cobrança ou contratação também ficam fora dessas rotas.
  `GET /auth/me` mantém o contrato existente.
- Dados cadastrais contêm `id` da empresa, `pessoaJuridica`, `razaoSocial`,
  `cnpj` e `endereco`. Em PF, razão social e CNPJ são nulos. O PATCH de
  endereço substitui o endereço completo. A conversão exige razão social
  de até 160 caracteres e CNPJ válido e globalmente único, normalizado
  como no cadastro público.
- CNPJ inválido retorna `400 CNPJ_INVALIDO`, duplicado retorna
  `409 DOCUMENTO_DUPLICADO` e tentativa em uma empresa já PJ retorna
  `409 EMPRESA_JA_PJ`. A conversão atualiza o cadastro da mesma empresa
  e preserva o CPF do responsável, a assinatura, os usuários e os dados
  comerciais. CPF, e-mail, perfil, titularidade e modalidade da assinatura
  ficam fora dos corpos de escrita.
