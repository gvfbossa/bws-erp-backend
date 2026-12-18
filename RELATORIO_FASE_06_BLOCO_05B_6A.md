# Fase 06 — Bloco 05B.6A — Minha conta

- O cadastro público grava a titularidade no usuário original, independentemente
  do perfil. A V13 usa o CPF do cadastro público e o endereço da empresa para
  vincular legados com um único responsável identificável e ativo. Cadastros
  ambíguos, sem evidência suficiente ou com responsável inativo ficam sem titular.
  A empresa interna e as contas SUPER_ADMIN ficam fora da funcionalidade.
- O titular altera o endereço e pode converter PF para PJ uma vez. A conversão
  atualiza a razão social, o nome cadastral e o CNPJ no registro existente.
  Nome pessoal e nome cadastral são editados em fluxos distintos. A proteção
  da titularidade impede desvinculação, exclusão e inativação.
- As escritas usam locks existentes de usuário e lock da empresa nas alterações
  cadastrais. A restrição de unicidade do CNPJ resolve disputas entre empresas.
  A troca voluntária de senha usa BCrypt e, na mesma transação, revoga
  as credenciais anteriores e a recuperação pendente. A sessão atual recebe
  uma sucessora com o mesmo prazo absoluto. A auditoria registra somente IDs, operação e horário de
  escritas bem-sucedidas. [Contrato da API](API_CONTRACT.md#fase-06--bloco-05b6a--minha-conta)

## Ajuste UX-046

- O POST de senha exige Bearer e refresh da mesma sessão, origem permitida
  e antiforgery. O HTTP 200 entrega novo Bearer e novos cookies HttpOnly.
  O replay de um refresh antigo fica restrito à família revogada. A
  recuperação por e-mail mantém a revogação integral das sessões.
- O build do backend e 295 testes direcionados passaram, incluindo serviço,
  cookies, MockMvc, OpenAPI e recuperação. Os cenários PostgreSQL de
  concorrência, revogação e rollback foram atualizados. O Testcontainers
  parou na inicialização porque o sandbox bloqueou o socket Docker.

## Validação original

- Build limpo com 29 testes direcionados aprovados, sem falhas, erros ou
  ignorados.
- PostgreSQL 16.8 descartável em modo monousuário aplicou o SQL V1–V13 com
  dados sintéticos. Foram verificados o backfill inequívoco, a recusa de
  inativação, remoção e mudança de titularidade, a unicidade do CNPJ,
  telefone sem CPF e o vínculo multiempresa da auditoria.
- Na homologação PostgreSQL 17 informada, quatro dos cinco testes passaram.
  O teste de conversão falhou antes da concorrência porque a fixture recebeu
  os UUIDs em ordem invertida e gravou o ID do titular em `produto.empresa_id`.
  O cadastro transacional já havia retornado antes do INSERT.
- A chamada da fixture foi corrigida. Em PostgreSQL 16.8 descartável, a ordem
  anterior reproduziu `fk_produto_empresa` e a corrigida gravou o produto com
  empresa e autor corretos. A reexecução dos cinco testes em PostgreSQL 17
  compilou e parou na inicialização porque o sandbox bloqueou o socket Docker.
  A homologação da correção em PostgreSQL 17 segue pendente.

## Homologação PostgreSQL 17

Com Docker acessível ao Testcontainers, na raiz do backend:

```bash
./mvnw -B -ntp '-Dtest=PostgresMinhaContaIT,PostgresFlywayIT#migrationsAplicamNoBancoVazioReiniciamSemReaplicarEProibemClean+v13VinculaSomenteTitularesInequivocosSemDependerDoPerfilAdmin' test
```
