# Fase 06.6B · Stripe simulado

O modo `integrado-simulado` deixava o catálogo jurídico vazio após as migrações. O cadastro atual exige os três documentos vigentes para exibir os aceites. Sem eles, o POST de cadastro e o POST de acesso à contratação aguardado pelo Playwright não ocorriam. O `error-context.md` não estava disponível. O runner remove o diretório temporário da execução.

Somente o runner simulado foi ajustado. Ele seleciona documentos `SINTETICO` e carrega a fixture existente, em transação no PostgreSQL descartável, após o bootstrap e antes do navegador. Os aceites da interface e as verificações do Playwright foram mantidos.

A verificação isolada confirmou a ordem do runner com chamadas simuladas. PostgreSQL 16 descartável confirmou zero documentos aprovados e três sintéticos vigentes após a carga. A jornada PostgreSQL 17/HTTPS/Stripe simulado aguarda a reexecução pelo operador.

## Homologação pelo operador — 18/12/2026

- PostgreSQL 17, HTTPS e cookies seguros verificados.
- Jornada Playwright integrada: 1 passed (2.0m).
- Inbox deduplicada e reconciliada.
- Ambiente descartado corretamente.
- Correção do runner aprovada.
