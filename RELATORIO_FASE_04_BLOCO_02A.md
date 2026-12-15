# BWS ERP — Bloco 04.2A — SaaS multiempresa

## Entrega

- Uma aplicação Spring Boot e um schema PostgreSQL compartilhado. Empresa tem UUID, nome, situação e auditoria. Usuários têm um único vínculo e o email normalizado é globalmente único.
- O backend deriva a empresa da sessão autenticada. Consultas, paginação, locks e agregações de clientes, produtos, lotes, movimentos, vendas, recebimentos, usuários e dashboard usam esse vínculo. ADMIN e VENDEDOR conservam suas permissões dentro da empresa. A proteção do último ADMIN usa locks ordenados por empresa.
- A V3 mantém V1/V2 e atribui todos os registros legados à `Empresa inicial` com UUID reservado, preservando IDs, valores, auditoria, versões e sessões. Chaves estrangeiras compostas impedem vínculos cruzados, inclusive para autoria. SKU e idempotência incluem a empresa nos escopos aplicáveis. O bootstrap transacional cria a empresa inicial em banco vazio com `BWSERP_EMPRESA_NOME` e reutiliza a empresa migrada.
- OpenAPI e documentação descrevem o contexto autenticado e o comportamento para referências externas. Formatos de DTOs, rotas e JWT foram preservados.

## Validação

| Verificação | Resultado |
|---|---|
| Testes Maven direcionados de serviços, autenticação, MVC e HQL | 313 aprovados, sem falhas, erros ou ignorados |
| Maven offline `clean verify` | 392 testes isolados aprovados, sem falhas, erros ou ignorados. ITs compilados |
| Gate local `PostgresMultiempresaIT` | 4 erros de inicialização por Docker indisponível. Nenhum cenário executou no PostgreSQL |
| Verificações estáticas | `git diff --check` e `bash -n` passaram. V1, V2 e POM preservados. OpenAPI com mudanças apenas nas descrições |
| Homologação PostgreSQL informada pelo responsável | 76 executados, 75 aprovados, 1 falha, 0 erros e 0 ignorados |

Os testes PostgreSQL cobrem duas empresas com UUIDs conhecidos, autorização e revogação, cadastros, estoque, vendas, pagamentos, dashboard, último administrador e FKs. O teste de migração popula a V2 antes de executar a V3 e verifica a continuidade de uma sessão legada.

## Pendência

Em `PostgresMultiempresaIT.postgresRecusaVinculosEAuditoriaEntreEmpresas`, mover o refresh da geração 0 para a sessão da outra empresa colidia com `uk_refresh_geracao` e retornava `23505`. A fixture agora renova a sessão de origem e tenta mover somente o refresh da geração 1, que está livre na sessão de destino. A asserção da FK continua exigindo `23503`.

**Reexecução da homologação PostgreSQL 17 pendente.** Execute na raiz em ambiente com Docker disponível, imagem local `postgres:17.12`, Bubblewrap, Java 21 e cache Maven preparado conforme E05A-DEV-01. O comando reutiliza o container descartável em loopback e executa o Maven offline, sem montar o socket Docker ou o ambiente de desenvolvimento no runner.

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh multiempresa
```
