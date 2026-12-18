# Fase 06 — Bloco 05B.4A — Gerencie+Fácil

## Contratos e decisões

- UX-042 reutiliza `GET /api/v1/dashboard` para recebimentos válidos pela data
  do pagamento e saldo atual acumulado das vendas confirmadas. O período incide
  sobre o primeiro indicador. Os filtros da listagem incidem sobre suas linhas.
- `GET /api/v1/financeiro/contas-a-receber` lista vendas confirmadas com saldo
  positivo, com filtros por cliente e situação `PENDENTE` ou `PARCIAL`.
  A projeção agrega recebimentos válidos e inclui o nome atual do cliente na
  consulta da página. Conteúdo e contagem compartilham filtros e o mesmo
  snapshot. A ordenação segue a listagem de vendas e o valor monetário usa
  `BigDecimal`. ADMIN consulta a empresa e VENDEDOR, suas próprias vendas.
- `vendaId` integra a lista ao detalhe e ao registro de recebimentos já
  existentes. [Contrato completo](API_CONTRACT.md#fase-06--bloco-05b4a--financeiro-simplificado).

## Validação

- **43 testes direcionados passaram**, sem falhas, erros ou ignorados. O gate
  cobriu cálculos e precisão JSON, permissões HTTP, OpenAPI e compilação das
  consultas de projeção e contagem.
- Em **PostgreSQL 16.8 descartável**, o SQL gerado pelo Hibernate para
  página e contagem foi exercitado com dados sintéticos. As verificações
  cobriram saldo positivo, estornos, exclusão de canceladas e quitadas,
  paginação, filtros, precisão e isolamento por empresa e dono da venda.
- **PostgreSQL 17 com Testcontainers pendente.** Os dois cenários HTTP foram
  selecionados, mas ambos tiveram erro de inicialização porque o sandbox
  bloqueou o socket do Docker. A validação SQL usou tabelas sintéticas e
  não substitui a homologação HTTP com Flyway e JPA no PostgreSQL 17.

## Homologação local

Na raiz do backend, com Docker acessível ao Testcontainers:

```bash
./mvnw -B -ntp '-Dtest=PostgresMultiempresaIT#bloco05b4a*' test
```
