# Fase 04 — Bloco 04.4A — cadastro público e recuperação de senha

## Complemento cadastral PF e PJ — V6

- O mesmo POST recebe nome completo, CPF, email, telefone, senha e um
  endereço cadastral. O indicador `cadastrarComoEmpresa` seleciona PJ
  quando verdadeiro, com razão social e CNPJ obrigatórios. Em PF, o tenant
  recebe o nome do responsável. Em PJ, recebe a razão social. Ambos criam
  o primeiro ADMIN e permanecem pendentes de ativação. O plano aprovado
  de R$ 9,90 mensais tem o mesmo escopo funcional para PF e PJ, com cobrança
  e ativação reservadas à futura integração com Stripe.
- A V6 guarda CPF e telefone no usuário e os dados empresariais e de endereço
  no tenant. O CPF do responsável é globalmente único para PF e PJ. O CNPJ é
  único pelo documento completo. Ambas as chaves protegem a transação também
  em caso de concorrência. Telefones são armazenados como dígitos nacionais
  com DDD. Os documentos usam dígitos verificadores, com suporte ao CNPJ
  numérico e alfanumérico conforme o módulo 11 oficial.
  [Manual de cálculo de DV do CNPJ da Receita Federal](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/documentos-tecnicos/cnpj/manual-dv-cnpj.pdf/view).
- Legados e usuários secundários ficam sem os novos dados quando eles não
  foram cadastrados. A identidade do tenant independe de CPF e CNPJ, permitindo
  um vínculo futuro com PJ no mesmo cadastro. O sucesso do POST continua
  vazio e os erros omitem valores cadastrais. O gate PostgreSQL reutiliza a
  configuração que suprime detalhes e parâmetros de erros no servidor.
- Compilação e **98 testes direcionados aprovados**, com zero falhas,
  erros ou ignorados. O Maven rodou offline com cache somente leitura e
  isolamento de E05A-DEV-01. OpenAPI gerado e verificado, incluindo a
  obrigatoriedade condicional de razão social e CNPJ. V1–V5 conferidas
  byte a byte. [Log dos testes](target/f044a-cadastral.s2B6MVZh/testes-direcionados.log).
  A asserção final sobre CPF e telefone nulos no cadastro de usuário
  secundário também passou. [Log da verificação](target/f044a-cadastral.s2B6MVZh/usuario-secundario.log).
## Homologação externa PostgreSQL — 15/12/2026

A execução `run.vxZcJB3V` em PostgreSQL 17.12 registrou **38 testes
aprovados em cinco suítes**, com zero falhas, erros e testes ignorados.
A contagem foi conferida nos resumos e nos casos individuais do Surefire.
[Relatórios da execução externa](target/f044a-external/run.vxZcJB3V/build/target/surefire-reports).

| Suíte | Aprovados |
|---|---:|
| `PostgresContasPublicasIT` | 9 |
| `PostgresFlywayIT` | 4 |
| `PostgresSessionIT` | 12 |
| `PostgresMultiempresaIT` | 8 |
| `PostgresBootstrapIT` | 5 |
| **Total** | **38** |

O gate exercitou cadastro PF e PJ, concorrência por email, CPF e CNPJ,
recuperação de senha, rollback, revogação de sessões e isolamento
multiempresa. O Flyway aplicou V1–V6 em banco vazio e confirmou a migração
da V5 para a V6 preservando os cadastros legados.

## Implementação

- Cadastro público cria a empresa com ativação pendente e seu primeiro ADMIN
  atomicamente. O vínculo e o perfil são definidos pelo servidor. O bloqueio
  de login, Bearer e refresh reutiliza a verificação de empresa ativa. A V5
  preserva a atividade do legado e a chave única global do email normalizado.
- Recuperação usa um token de 256 bits e armazena só o SHA-256, com validade
  de 30 minutos. A nova emissão sobrescreve o digest anterior. A redefinição
  relê o token após bloquear o usuário, consome o registro, troca o BCrypt e
  revoga as sessões em uma transação. Usuários ativos de empresas pendentes
  podem redefinir sua senha. A liberação comercial continua condicionada à
  atividade da empresa.
- A solicitação devolve `202` sem corpo. Quatro workers locais processam emissão
  e envio, sem fila. Saturação ou falha de SMTP mantém a resposta pública. O
  SMTP ocorre após o commit da emissão. Em caso de falha, uma solicitação
  posterior pode emitir outro token dentro dos limites documentados. Os
  limites são locais à instância. O link usa fragmento da URL pública. As
  mensagens de diagnóstico do fluxo omitem endereço, credenciais e links.
  [Referência de recuperação de senha da OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).
- Angus Mail 2.0.5 fornece API e transporte SMTP em uma dependência direta
  gerenciada pelo BOM. Jakarta Activation e Angus Activation são transitivas.
  Todas estavam no cache local. Remetente, host, porta, autenticação e URL
  pública são configuráveis por ambiente. Os testes substituem o transporte
  SMTP e não enviam mensagens reais.

## Validação inicial — V5

- `clean verify` offline em workspace reduzido pelo Bubblewrap, com cache
  somente leitura, HOME sintético e ambiente limpo, conforme E05A-DEV-01.
  **415 testes isolados passaram, sem falhas, erros ou ignorados**. OpenAPI
  gerado e verificado pelo MockMvc. V1–V4 conferidas sem alterações.
  [Log do build aprovado](target/f044a-build.QHisPEnK/build-limpo.log).
- Após o ajuste das expectativas de schema nos testes PostgreSQL, a segunda
  execução compilou produção e testes e foi interrompida durante os testes
  isolados. As fontes de produção já estavam cobertas pelo build aprovado.
- O gate PostgreSQL inclui cadastro, conflito concorrente com rollback,
  troca e expiração do token, consumo concorrente, rollback quando a
  revogação falha, sessões de duas empresas, Flyway e regressões de sessão,
  bootstrap e isolamento.
- A tentativa inicial no sandbox parou no Docker Snap por falta de
  `cap_dac_override`, antes de criar o banco ou executar testes SQL.
  O comando usado para a homologação externa foi

  ```bash
  bash HOMOLOGAR_POSTGRES_F041A.sh contas-publicas
  ```

Contratos em [API_CONTRACT.md](API_CONTRACT.md#fase-04--bloco-044a--cadastro-público-e-recuperação-de-senha)
e configuração SMTP no [README.md](README.md#cadastro-público-e-recuperação-de-senha).
