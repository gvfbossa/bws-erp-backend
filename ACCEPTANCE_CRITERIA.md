# Aceitação
- Build backend e frontend passam; migrations executam em PostgreSQL vazio e reinício não perde dados.
- Login válido funciona; senha errada e usuário inativo rejeitados; vendedor não altera estoque/usuários nem acessa vendas de outro vendedor.
- Produto perecível exige validade no lote; lote vencido não é vendido. Entrada 100, venda 20, perda 2 resulta 78; cancelamento válido devolve 20 uma única vez.
- FEFO distribui quantidade entre dois lotes corretamente e preserva custo histórico; alteração de preço não altera venda anterior.
- Duas vendas concorrentes de 8 com saldo 10: apenas uma confirma; saldo 2. Testar com PostgreSQL real via Testcontainers, não H2.
- Falha de pagamento inicial ou estoque reverte toda venda. Repetição idempotente não duplica venda, pagamento ou saída; chave com payload diferente gera conflito.
- Venda R$120, recebimento R$50: saldo R$70 e status PARCIAL; receber R$71 rejeitado. Venda anônima a prazo rejeitada. Estorno/cancelamento preservam histórico.
- Dashboard distingue faturamento, recebimento e lucro bruto; valores coerentes com fixtures.
- E2E login admin, produto, entrada, cliente, venda, recebimento e dashboard; verificar viewport mobile. Testar estados de erro.
- README com comandos reproduzíveis, env, bootstrap, backup/restore e limitações. Nenhum segredo real. Relatório lista comandos, resultados, testes não executados e riscos. Se Docker/browser indisponível, não simular aprovação: registrar bloqueio.

## Gate da fase 1
Compilação e testes isolados aprovados; módulos e contratos implementados; regras de negócio cobertas por testes unitários; relatório com resultados e pendências. Critérios que exigem PostgreSQL real, migrations, frontend ou E2E permanecem pendentes, não dispensados. Não exigir inicialização integral nesta fase.

## Estado do Bloco 2.1 da Fase 2
A migration física inicial PostgreSQL 17 foi criada e revisada contra os
mapeamentos JPA; não foi executada. A aceitação de migrations, reinício,
integridade, transações e concorrência continua pendente de execução em
PostgreSQL real, sem usar H2 como substituto.

## Estado após Fase 2 — Bloco 2.2

O relatório `RELATORIO_FASE_02_BLOCO_02.md` registra o resultado dos critérios
F2-01, F2-02 e F2-05 após execução real com PostgreSQL 17 dedicado: Compose,
Flyway, validação do Hibernate, health, bootstrap, login/`/auth/me`, OpenAPI
restrito e reinício. O cenário F2-28 foi verificado somente para os logs dos
fluxos exercitados; a cadeia integral com violações reais de constraints ainda
é pendência. Os demais critérios F2-03–04 e F2-06–29 não são declarados
homologados por este bloco.

## Estado após Fase 2 — Bloco 2.3A

Testes PostgreSQL real em Testcontainers cobrem V1/reinicialização/drift,
constraints e FKs, bootstrap preservado, persistência/hidratação/callbacks,
dirty checking e cascatas (F2-02 a F2-09 dentro do escopo desta etapa). Os gates
e limites de concorrência/desempenho constam em
`RELATORIO_FASE_02_BLOCO_03A.md`; os demais critérios F2-10–29 não estão
homologados por esse recorte.

## Estado após Fase 2 — Bloco 2.3B

`RELATORIO_FASE_02_BLOCO_03B.md` registra os gates de 368 testes isolados e 40
testes PostgreSQL, sem falhas, erros ou ignorados. A classe concorrente contém
23 cenários e passou em três execuções independentes (69 execuções aprovadas).
F2-10 a F2-12 e F2-14 a F2-19 foram validados nos cenários descritos; F2-13
permanece parcial para interações não exercitadas. Isso
não equivale a prova universal de ausência de deadlock, validação de produção
ou conclusão de F2-20–29. O estado posterior do bloco autorizado está na
seção seguinte e no relatório específico.

## Evidência da Fase 2 — Bloco 2.3C

Os critérios F2-20, F2-21, F2-22, F2-25 e F2-26 foram exercitados nos cenários
efetivamente executados e listados em `RELATORIO_FASE_02_BLOCO_03C.md`. A
conclusão limita-se a esses casos; contagem SQL/planos, logging JDBC integral e
backup/restauração seguem para validação posterior (Bloco 2.4).

## Aceite técnico da Fase 2 — Bloco 2.4

F2-23/24/27/28/29 concluídos nas configurações/casos exercitados descritos na
consolidação final de RELATORIO_FASE_02_BLOCO_04.md: SQL por cardinalidade,
contraprova N+1, planos/índices em crescimento, HTTP/logging sob falhas reais,
backup/restore completo e escrita após recuperação. Gates 368 isolados e
69 PostgreSQL, 437 testes distintos, zero falhas/erros/ignorados. Os 426 de
referência (incluindo snapshots finais de 2.3C) preservados. OpenAPI/V1 iguais.
Aceite não equivale à aprovação de produção; política operacional de logs,
backup/retenção/RTO/RPO e topologia real permanecem para preparação operacional.
Fase 3 requer autorização explícita.

## Fase 04 — Bloco 04.2A

O gate deste bloco exige PostgreSQL 17 descartável, Flyway V3 e Hibernate
`validate`. Exercitar upgrade com dados V2 e bootstrap em base vazia.
Com dois contextos autenticados, verificar acesso por UUID conhecido,
isolamento de listagens e dashboard, permissões, estoques, vendas, pagamentos,
último ADMIN por empresa e rejeição de vínculos cruzados no banco. Ver
[relatório do bloco](RELATORIO_FASE_04_BLOCO_02A.md) para execução e resultados.
