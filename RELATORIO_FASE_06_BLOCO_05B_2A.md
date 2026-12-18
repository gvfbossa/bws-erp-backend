# Fase 06 — Bloco 05B.2A — Gerencie+Fácil

- **UX-035.** O enum, o OpenAPI e a constraint da V12 aceitam os nove canais no
  cadastro e na consulta de vendas. A V12 troca a lista permitida sem atualizar
  linhas de venda.
- **UX-038.** `POST /api/v1/produtos` aceita `estoqueInicial` para ADMIN e
  reutiliza a entrada do módulo de estoque em transação obrigatória. Produto,
  lote, saldo e movimento são confirmados juntos. A empresa e o autor vêm
  do operador autenticado. Sem código de lote, é usado `INICIAL-<id-do-produto>`.
- **Idempotência.** O cabeçalho é obrigatório com estoque inicial e opcional
  sem estoque. O lock do operador serializa a criação e o replay. A V12 garante
  unicidade por empresa, autor e chave. O hash canônico fica no produto e é
  persistido junto com a entrada. Após sucesso, o mesmo pedido retorna a
  representação atual do produto em `200`. Novo cadastro retorna `201`, e
  mudança de conteúdo sob a mesma chave retorna `409 CHAVE_REUTILIZADA`.
  [Contrato para o frontend](API_CONTRACT.md#fase-06--bloco-05b2a--gerencie-fácil)

## Validação

- Build limpo, **28 testes direcionados aprovados**, sem falhas, erros ou
  ignorados. Cobertura de OpenAPI, aceitação dos nove canais no HTTP, limites
  e validações do cadastro, autorização, reenvio, regras de estoque e
  metadados JPA.
- PostgreSQL **16.8 descartável**, em modo monousuário, executou o SQL V1–V12.
  Foram conferidos os registros integrais dos dois canais legados, a aceitação
  dos nove canais, a rejeição de valor inválido e a unicidade da chave.
- PostgreSQL **17 com Testcontainers**. Os seis cenários direcionados foram
  selecionados e reportaram seis erros de inicialização porque o sandbox
  bloqueou o socket do Docker. A homologação Flyway/JPA em PostgreSQL 17 e os
  cenários reais de cadastro, rollback, concorrência e isolamento ficam pendentes.
  A regressão completa ficou fora do gate.

## Homologação local

Execute no backend com Docker acessível e PostgreSQL 17 disponível ao
Testcontainers:

```bash
./mvnw -B -ntp '-Dtest=PostgresMultiempresaIT#bloco05b2a*,PostgresFlywayIT#migrationsAplicamNoBancoVazioReiniciamSemReaplicarEProibemClean+v3AtribuiEmpresaAosDadosDaV2PreservandoRegistrosESessao' test
```
