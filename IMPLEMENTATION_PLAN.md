# Plano de execução por fases
## Fase 1 — concluída
1. Inspecionar ambiente e criar projeto Maven backend.
2. Implementar core, segurança, usuários, catálogo e clientes.
3. Implementar estoque, lotes, vendas, pagamentos, cancelamentos e idempotência.
4. Implementar dashboard e contratos REST.
5. Compilar e executar testes unitários e MVC isolados; revisar e corrigir. Atualizar relatório por módulo e encerrar.
## Fase 2 — em execução autorizada
Bloco 2.1: modelagem física e migration inicial PostgreSQL 17, sem executar banco.
O Bloco 2.2 foi autorizado para ambiente PostgreSQL/Docker dedicado, configuração
da aplicação, validação real da V1 e bootstrap administrativo.

O Bloco 2.3A validou F2-02 a F2-09 em PostgreSQL descartável. O Bloco 2.3B
executou concorrência, locks e idempotência para os cenários F2-10 a F2-19,
conforme `RELATORIO_FASE_02_BLOCO_03B.md`. O bloco subsequente foi autorizado;
seu resultado está em `RELATORIO_FASE_02_BLOCO_03C.md`.

### Bloco 2.1 — modelagem física e migrations
Criar migration Flyway versionada, alinhar mapeamentos JPA estritamente
necessários, validar estaticamente entidades, FKs, constraints, índices e
contratos. Não iniciar PostgreSQL nem alegar homologação. Gate obrigatório de
execução/`ddl-auto=validate` em PostgreSQL real fica para a homologação da Fase 2.

### Bloco 2.2 — ambiente local, inicialização e bootstrap

Compose exclusivo PostgreSQL 17 com volume persistente local; externalização
segura das variáveis; executar Flyway/`ddl-auto=validate`; implementar e testar
bootstrap inicial idempotente e protegido contra inicializações simultâneas;
validar health e autenticação/reinício. No escopo original do Bloco 2.2,
aguardar autorização para iniciar o Bloco 2.3; não declarar
homologados concorrência geral, rollback, constraints de todos os fluxos ou
planos/índices. Consultar `RELATORIO_FASE_02_BLOCO_02.md`.
## Fase 3 — aguardar autorização
Angular, interface e integração REST.
## Fase 4 — aguardar autorização
E2E, auditoria, homologação e eventual deploy autorizado separadamente.

### Estado do Bloco 2.3A

Teste descartável PostgreSQL/Flyway de constraints e persistência JPA; matriz
F2-02–09 exercitada isoladamente. Rollbacks e callbacks cobertos, mas os cenários
de concorrência avançada permanecem para o Bloco 2.3B. Evidências em
`RELATORIO_FASE_02_BLOCO_03A.md`.

### Estado do Bloco 2.3B

Os testes finais reportaram 368/368 testes isolados e 41/41 testes PostgreSQL,
sem falhas, erros ou ignorados; os 23 testes concorrentes passaram três vezes
em processos independentes. F2-13 tem cobertura parcial, com as combinações
ausentes descritas no relatório. F2-14 foi validado para todas as condições
especificadas. Índices/planos e os demais
cenários F2-20–29 permanecem em fases posteriores. O estado atual, após a
execução autorizada do Bloco 2.3C, consta em `RELATORIO_FASE_02_BLOCO_03C.md`.

## Fase 2 — Bloco 2.3C

Escopo: complementar concorrência do Bloco 2.3B e homologar rollback,
consultas, finanças e precisão no PostgreSQL real descartável. O estado e os
gates finais devem ser consultados em `RELATORIO_FASE_02_BLOCO_03C.md`. Não
iniciar o Bloco 2.4 sem autorização explícita.

## Fase 2 — Bloco 2.4: homologação técnica concluída

F2-23/24/27/28/29 executados em PostgreSQL descartável. Consulte a consolidação
final de 09/12/2026 em RELATORIO_FASE_02_BLOCO_04.md para medições, 414 planos,
31 índices, HTTP/cadeia de logs e backup/restore com reconciliação e nova venda.
Gates finais: 368 isolados + 69 PostgreSQL, zero falhas/erros/ignorados.
F2-27/28 antes parciais foram complementados no ambiente sintético delimitado.
Fase 2 encerrada nesse escopo técnico, sem aprovação para produção.

Fase 3 continua aguardando autorização explícita. Produção exigirá política de
logs no PostgreSQL/coletores, segredos/roles, retenção/cópia protegida fora do
host e exercícios com RTO/RPO próprios. Esses preparativos não foram executados
neste bloco e não autorizam infraestrutura remota automaticamente.
