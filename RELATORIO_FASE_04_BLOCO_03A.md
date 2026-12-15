# Fase 04 — Bloco 03A — robustez comercial

## Implementação

- A V4 cria o registro de intenções com unicidade por empresa, operador, tipo,
  alvo aplicável e chave. Preserva V1–V3. A preparação pode ser feita por
  `POST /api/v1/operacoes` ou pelo POST comercial. Ambos usam o mesmo registro
  imutável. A consulta autenticada por chave e por ID respeita a empresa,
  o autor e as permissões vigentes.
- Venda, recebimento, cancelamento, estorno, entrada, ajuste e perda gravam o
  resultado junto aos efeitos comerciais. O lock do operador serializa a
  execução, seguido dos locks comerciais existentes. Estoque retorna o mesmo
  movimento e snapshot do lote no replay. Conteúdo divergente retorna
  `409 CHAVE_REUTILIZADA`.
- A venda exige `precoEsperado`. O catálogo é conferido sob lock e divergência
  retorna `409 PRECO_DIVERGENTE` antes da baixa ou do recebimento. O replay
  concluído precede a conferência de preço. Para vendas e recebimentos legados,
  o POST compatível usa os hashes existentes e, para vendas antigas a preço
  de catálogo, confere o preço esperado com o snapshot original dos itens.
- Os nomes dos operadores são capturados dos cadastros sob lock no momento do
  ato. A V4 deixa os nomes históricos indisponíveis como nulos. Cancelamento
  e estorno preservam autor, data e motivo do primeiro ato.

A preparação confirmada fica disponível mesmo se a execução reverter. Neste
recorte, o registro conserva a intenção e informa a conclusão quando gravada.
Expiração, descarte de payload e rejeição terminal persistida são decisões
pendentes de política de retenção. O contrato publicado em OpenAPI e
`API_CONTRACT.md` é a base para adaptar o frontend.

## Validação

- Build limpo, offline, em ambiente isolado com dependências em cache e
  entradas sintéticas, conforme E05A-DEV-01. **394 testes isolados passaram**,
  com zero falhas, erros ou ignorados. Foram verificadas a entrada tipada, a
  precisão de dinheiro, a exigência de preço, a rejeição do override e a
  geração do OpenAPI.
- O gate PostgreSQL contém cenários de corrida de duas perdas com espera
  observada no banco, replay e conflito de chave, recuperação de todos os
  fluxos, isolamento por usuário e empresa, divergência de preço, replay legado
  e rollback de venda, saldo, movimento e pagamento na falha de conclusão.
  As classes de integração foram compiladas. A tentativa de executar o gate
  parou antes de criar o banco descartável porque o Docker via Snap exigiu
  `cap_dac_override`. A homologação PostgreSQL da V4 permanece pendente.

Comando para executar o gate existente fora do sandbox, com a imagem local e o
cache previstos pelo script:

```bash
bash HOMOLOGAR_POSTGRES_F041A.sh multiempresa
```
