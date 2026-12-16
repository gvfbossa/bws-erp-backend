package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

final class PostgresFixtures {

    private final JdbcTemplate jdbc;

    private final UUID operatorId;

    private final UUID empresaId;

    PostgresFixtures(JdbcTemplate jdbc, UUID operatorId) {
        this(jdbc, ID_INICIAL, operatorId);
    }

    PostgresFixtures(JdbcTemplate jdbc, UUID empresaId, UUID operatorId) {
        this.jdbc = jdbc;
        this.empresaId = empresaId;
        this.operatorId = operatorId;
    }

    static void cobrirEmpresa(JdbcTemplate jdbc, UUID empresaId) {
        jdbc.update("""
                insert into assinatura (id, empresa_id, created_at, updated_at, modalidade, situacao, pago_ate)
                values (?, ?, now(), now(), 'COMERCIAL', 'ATIVA', timestamptz '2100-01-01 UTC')
                """, UUID.randomUUID(), empresaId);
    }

    UUID produto() {
        return produto("SKU-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT));
    }

    UUID produto(String sku) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into produto (empresa_id, id, created_at, updated_at, created_by, updated_by, sku, nome, "
                + "preco_venda, perecivel, ativo) values (?, ?, ?, ?, ?, ?, ?, ?, ?, false, true)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, sku, "Produto sintético",
                new BigDecimal("12.34"));
        return id;
    }

    UUID cliente() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into cliente (empresa_id, id, created_at, updated_at, created_by, updated_by, nome, tipo, ativo, "
                + "version) values (?, ?, ?, ?, ?, ?, ?, 'OUTRO', true, 0)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, "Cliente sintético");
        return id;
    }

    UUID lote(UUID produtoId, String codigo, BigDecimal custo, int saldo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into lote (empresa_id, id, created_at, updated_at, created_by, updated_by, produto_id, codigo, "
                + "custo_unitario, saldo_atual, version) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, produtoId, codigo, custo, saldo);
        return id;
    }

    UUID venda(UUID clienteId, String chave) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into venda (empresa_id, id, created_at, updated_at, created_by, updated_by, usuario_id, cliente_id, "
                + "data_venda, canal, status, valor_total, chave_idempotencia, payload_hash, version) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'VENDA_DIRETA', 'CONFIRMADA', 100.00, ?, ?, 0)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, operatorId, clienteId,
                timestamp(now), chave, "a".repeat(64));
        return id;
    }

    UUID item(UUID vendaId, UUID loteId, UUID produtoId, int quantidade, BigDecimal valor, BigDecimal custo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into item_venda (empresa_id, id, created_at, updated_at, created_by, updated_by, venda_id, lote_id, "
                + "produto_id, quantidade, valor_unitario, custo_unitario_snapshot) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, vendaId, loteId, produtoId,
                quantidade, valor, custo);
        return id;
    }

    UUID pagamento(UUID vendaId, String chave) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into pagamento (empresa_id, id, created_at, updated_at, created_by, updated_by, venda_id, usuario_id, "
                + "valor, forma, recebido_em, status, chave_idempotencia, payload_hash) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, 10.00, 'PIX', ?, 'RECEBIDO', ?, ?)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, vendaId, operatorId,
                timestamp(now), chave, "b".repeat(64));
        return id;
    }

    UUID movimento(UUID loteId, UUID itemId, int delta, String tipo, String motivo) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("insert into mov_estoque (empresa_id, id, created_at, updated_at, created_by, updated_by, lote_id, "
                + "item_venda_id, usuario_id, tipo, delta_quantidade, motivo) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                empresaId, id, timestamp(now), timestamp(now), operatorId, operatorId, loteId, itemId, operatorId,
                tipo, delta, motivo);
        return id;
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.from(instant);
    }
}
