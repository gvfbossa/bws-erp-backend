package br.com.bossawebsolutions.bwserp.integration;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

final class PostgresFixtures {

    private final JdbcTemplate jdbc;

    private final UUID operatorId;

    PostgresFixtures(JdbcTemplate jdbc, UUID operatorId) {
        this.jdbc = jdbc;
        this.operatorId = operatorId;
    }

    UUID produto() {
        return produto("SKU-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT));
    }

    UUID produto(String sku) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into produto (id, created_at, updated_at, created_by, updated_by, sku, nome, "
                + "preco_venda, perecivel, ativo) values (?, ?, ?, ?, ?, ?, ?, ?, false, true)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, sku, "Produto sintético",
                new BigDecimal("12.34"));
        return id;
    }

    UUID cliente() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into cliente (id, created_at, updated_at, created_by, updated_by, nome, tipo, ativo, "
                + "version) values (?, ?, ?, ?, ?, ?, 'OUTRO', true, 0)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, "Cliente sintético");
        return id;
    }

    UUID lote(UUID produtoId, String codigo, BigDecimal custo, int saldo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into lote (id, created_at, updated_at, created_by, updated_by, produto_id, codigo, "
                + "custo_unitario, saldo_atual, version) values (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, produtoId, codigo, custo, saldo);
        return id;
    }

    UUID venda(UUID clienteId, String chave) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into venda (id, created_at, updated_at, created_by, updated_by, usuario_id, cliente_id, "
                + "data_venda, canal, status, valor_total, chave_idempotencia, payload_hash, version) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, 'VENDA_DIRETA', 'CONFIRMADA', 100.00, ?, ?, 0)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, operatorId, clienteId,
                timestamp(now), chave, "a".repeat(64));
        return id;
    }

    UUID item(UUID vendaId, UUID loteId, UUID produtoId, int quantidade, BigDecimal valor, BigDecimal custo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into item_venda (id, created_at, updated_at, created_by, updated_by, venda_id, lote_id, "
                + "produto_id, quantidade, valor_unitario, custo_unitario_snapshot) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, vendaId, loteId, produtoId,
                quantidade, valor, custo);
        return id;
    }

    UUID pagamento(UUID vendaId, String chave) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into pagamento (id, created_at, updated_at, created_by, updated_by, venda_id, usuario_id, "
                + "valor, forma, recebido_em, status, chave_idempotencia, payload_hash) "
                + "values (?, ?, ?, ?, ?, ?, ?, 10.00, 'PIX', ?, 'RECEBIDO', ?, ?)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, vendaId, operatorId,
                timestamp(now), chave, "b".repeat(64));
        return id;
    }

    UUID movimento(UUID loteId, UUID itemId, int delta, String tipo, String motivo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into mov_estoque (id, created_at, updated_at, created_by, updated_by, lote_id, "
                + "item_venda_id, usuario_id, tipo, delta_quantidade, motivo) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, timestamp(now), timestamp(now), operatorId, operatorId, loteId, itemId, operatorId,
                tipo, delta, motivo);
        return id;
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.from(instant);
    }
}
