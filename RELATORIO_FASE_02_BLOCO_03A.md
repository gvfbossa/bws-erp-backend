# Fase 2 — Bloco 2.3A: integridade física e persistência JPA

## Estado incremental

Escopo autorizado: testes de integração reais PostgreSQL para F2-02 a F2-09.
Não iniciar Bloco 2.3B. A auditoria será executada somente em bases efêmeras
criadas pela suíte; o container/volume persistente de desenvolvimento
`bwserp-postgres` / `bwserp-postgres-data` não será iniciado, alterado ou
removido.

### Referência inicial

- Documentação obrigatória em leitura; inspeção direta de migration V1,
	entidades, repositories, serviços, DTOs e teste `PostgresBootstrapIT`.
- `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 368 testes,
	0 falhas, 0 erros e 0 ignorados (8/12/2026).
- Docker Engine 29.8.0 / Compose 5.5.1 disponíveis. A porta 5434 está livre.
	O único recurso Compose `bwserp` encontrado é o container de desenvolvimento
	desligado; o volume persistente será preservado.
- Testcontainers PostgreSQL adicionado somente no escopo de teste. Container com
	imagem postgres:17, armazenamento tmpfs e porta efêmera; nenhum volume persistente.
- Teste `PostgresBootstrapIT` redirecionado para datasource controlado pela suíte.
	Nenhum teste da suíte alcança o datasource local de desenvolvimento.

## Estratégia e gates

Provisionamento Testcontainers sem extensão JUnit: o container PostgreSQL 17 é
iniciado estaticamente pelo suporte comum, compartilha o banco efêmero entre os
ITs daquela JVM e é removido pelo Ryuk ao término. A indisponibilidade do Docker
falha a inicialização da suíte (sem skip). Cenários de drift criam databases
separados com nomes aleatórios, aplicam V1 sem editá-la, corrompem apenas a cópia
descartável e a removem em `finally`.

### Evidências intermediárias

- `PostgresBootstrapIT`: 5 aprovados, 0 falhas/erros/ignorados.
- `PostgresFlywayIT`: 3 aprovados, 0 falhas/erros/ignorados: vazio, migrate
	idempotente/restart/clean-disabled, checksum divergente e coluna removida.
- `PostgresConstraintsIT`: 6 aprovados, 0 falhas/erros/ignorados: NOT NULL,
	UNIQUE, CHECK/NaN, overflow numeric, rollback, 28 FKs e restrição de exclusão.
- `PostgresJpaPersistenceIT`: 4 aprovados, 0 falhas/erros/ignorados: callbacks,
	Persistable, auditoria, dirty checking/versão, rollback, hidratação das oito
	entidades, snapshots, serialização sem OSIV e cascata/histórico de cancelamento.

## Resultado final

Gates finais, ambos offline:

- `./mvnw -o -B -ntp clean verify`: **BUILD SUCCESS**, 368 testes, 0 falhas,
	0 erros e 0 ignorados. Relatórios Surefire conferidos após o clean.
- `./mvnw -o -B -ntp -Dtest='Postgres*IT' test`: **BUILD SUCCESS**, 18 testes
	PostgreSQL, 0 falhas, 0 erros e 0 ignorados (5 bootstrap + 6 constraints +
	3 Flyway + 4 JPA).

Constraints diretamente verificadas por SQL parametrizado geraram SQLStates
23502 (NOT NULL), 23505 (UNIQUE), 23514 (CHECK), 22003 (overflow numeric) e
23503 (FK/restrição de exclusão). O rollback transacional removeu a primeira
escrita quando a seguinte violou CHECK. As tentativas inválidas mantiveram os
registros anteriores intactos.

Testcontainers usou Docker Engine 29.8.0 e imagem PostgreSQL 17, identificada
na execução como 17.12, com porta dinâmica, DB/credenciais sintéticos, `tmpfs`
e sem volume persistente. A suíte falha na inicialização se Docker não puder ser
usado; os testes não são marcados `@Disabled`. O Testcontainers 2.0.5 foi
identificado pelo log do runtime fornecido pelo stack Boot; o artefato Java
`org.testcontainers:postgresql:1.20.4` é a versão disponível nessa coordenada
no cache e executou os testes. Tentativa de resolver `postgresql:2.0.5` falhou
porque não há artefato nessa coordenada; pom mantido no 1.20.4 efetivamente
testado. A integração do módulo antigo com core/runtime novo funcionou nos 18
testes; essa versão deve ser reavaliada quando houver coordenada compatível
disponível, sem bloqueio funcional observado neste bloco.

Docker foi consultado após a execução. Não havia containers com label de
Testcontainers; o único `bwserp-postgres` encontrado continuou parado
(`Exited (0)`) e `bwserp-postgres-data` continuou presente. A suíte utilizou
somente containers próprios sem volume nomeado. O processo não montou nem
conectou ao banco de desenvolvimento; por isso, sua preservação decorre do
isolamento verificado, sem inspeção de conteúdo do banco parado.

OpenAPI antes/depois: SHA-256 idêntico
`012af10704fdb141297627ed792a849a23dbd091a880c78146b345d9f224b7d0`, 19
caminhos e 25 operações. Sem alteração de produção, REST, JPA mapping, JPQL ou
migration V1.

### Matriz de situação F2-02–F2-09

| Cenário | Situação no escopo 2.3A | Evidência/limite |
|---|---|---|
| F2-02 Flyway/schema | Executado | Banco vazio, migrate/restart, histórico, checksum divergente, coluna ausente, clean-disabled e `validate`; schemas corrompidos eram databases descartáveis separados. |
| F2-03 Constraints | Executado | NOT NULL, normalização de email/SKU, UNIQUE, CHECK, NaN, overflow numeric, datas, estados e sinais por SQL; SQLStates e persistência prévia verificados. |
| F2-04 Referencial | Executado | Todas as 28 FKs descobertas por catálogo e violadas em atualizações; incluindo coerência composta item/lote/produto e movimento/item/lote; exclusões restritas. |
| F2-05 Bootstrap | Reexecutado | 5 cenários PostgreSQL existentes preservados: conta persistida/BCrypt, não duplicação/substituição, corrida de duas inicializações, health/login/`/auth/me`/OpenAPI e Flyway/schema. A suíte isolada mantém os casos de configuração ausente/inválida e email ocupado; credenciais reais não foram usadas. |
| F2-06 Hidratação | Executado | Leitura por novos contextos das oito entidades, enums, relacionamentos, proxy lazy, valores, datas/snapshots; DTO serializado após serviço com OSIV falso. |
| F2-07 Persistable/callbacks | Executado | `isNew`, `PostPersist`, `PostLoad`, `PreUpdate`, auditoria e versão observados em linhas persistidas. |
| F2-08 Dirty checking | Executado no escopo | Atualização real, versão/auditoria, PATCH sem mudança, alteração/restauração de saldo e rollback vistos após commit/rollback; concorrência otimista avançada não pertence a este bloco. |
| F2-09 Cascatas | Executado no fluxo coberto | Venda real persiste itens e movimentos; cancelamento não apaga venda, itens ou trilha de estoque. Não houve alteração de cascade. |

### Arquivos

Criados: `PostgresIntegrationTestSupport`, `PostgresFixtures`,
`PostgresConstraintsIT`, `PostgresFlywayIT`, `PostgresJpaPersistenceIT`.
Modificados: `pom.xml` (dependência apenas de teste), `PostgresBootstrapIT`
(mesmos cenários com datasource descartável), `AGENTS.md`, `README.md`,
`ARCHITECTURE.md`, `DATA_MODEL.md`, `ACCEPTANCE_CRITERIA.md`,
`IMPLEMENTATION_PLAN.md`, `IMPLEMENTATION_REPORT.md` e este relatório.
Removidos: nenhum. Fontes de produção, V1, contratos REST e OpenAPI não foram
modificados.

### Ajustes durante os testes

As falhas intermediárias da cobertura JPA decorreram de premissas incorretas
nos novos testes, sem defeito reproduzido em produção: PATCH sem alteração não
incrementa a versão; venda anônima parcial é recusada pela regra vigente; uma
coleção lazy exige contexto aberto, então a leitura foi movida para transação
real e a serialização do DTO foi mantida fora dela. O teste do proxy `getReference`
foi ordenado antes da primeira consulta do produto no contexto, para verificar
inicialização lazy real. O fluxo de cancelamento usa cliente identificado e
verifica saldo antes/depois além das linhas históricas. Nenhum teste existente
foi removido, ignorado ou relaxado e nenhum fonte de produção foi corrigido.

### Limites e próximos passos

F2-08 não cobre concorrência simultânea; F2-05
concorre apenas inicialização do bootstrap coberta pelo teste anterior. Ainda
pendem para próximos blocos: concorrência de vendas/estoque/pagamentos/clientes,
proteção concorrente do último ADMIN, ordem/contenda de locks, idempotência sob
concorrência, falhas reais e rollback ao longo de todos os fluxos, logging de
violação JDBC, contagem de SQL, agregações e `EXPLAIN ANALYZE` com dados. V1 não
foi alterada; nenhuma migration adicional foi necessária. REST/OpenAPI e
produção permaneceram intactos.

Parecer: **Bloco 2.3A concluído no escopo isolado e integrado PostgreSQL coberto**.
Isso não homologa concorrência avançada, desempenho nem produção. Encerrar aqui,
sem iniciar o Bloco 2.3B automaticamente.
