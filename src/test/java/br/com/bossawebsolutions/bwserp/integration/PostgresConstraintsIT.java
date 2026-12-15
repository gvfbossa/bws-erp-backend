package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class PostgresConstraintsIT extends PostgresIntegrationTestSupport {

    private final JdbcTemplate jdbc;

    private final UsuarioRepository usuarios;

    private final TransactionTemplate transaction;

    private PostgresFixtures fixtures;

    private Graph graph;

    @Autowired
    PostgresConstraintsIT(JdbcTemplate jdbc, UsuarioRepository usuarios,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void criarGrafoValido() {
        UUID operatorId = usuarios.findByEmail(adminEmail()).orElseThrow().getId();
        fixtures = new PostgresFixtures(jdbc, operatorId);
        UUID product = fixtures.produto();
        UUID customer = fixtures.cliente();
        UUID lot = fixtures.lote(product, "LOTE-" + UUID.randomUUID(), new BigDecimal("3.21"), 12);
        UUID sale = fixtures.venda(customer, "venda-" + UUID.randomUUID());
        UUID item = fixtures.item(sale, lot, product, 2, new BigDecimal("12.34"), new BigDecimal("3.21"));
        UUID payment = fixtures.pagamento(sale, "pagamento-" + UUID.randomUUID());
        UUID movement = fixtures.movimento(lot, item, -2, "SAIDA", null);
        graph = new Graph(operatorId, customer, product, lot, sale, item, payment, movement);
    }

    @Test
    void notNullUniqueEmailSkuLoteEVinculosDeIdempotenciaUsamEstadosSqlCorretos() {
        String emailExistente = usuarios.findByEmail(adminEmail()).orElseThrow().getEmail();
        UUID duplicateUser = UUID.randomUUID();
        assertSqlState("23505", () -> jdbc.update("insert into usuario (empresa_id, id, created_at, updated_at, nome, email, "
                + "senha_hash, perfil, ativo) values (?, ?, ?, ?, 'Duplicado', ?, 'hash-sintetico', 'ADMIN', true)",
                ID_INICIAL, duplicateUser, java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()),
                emailExistente));

        String sku = jdbc.queryForObject("select sku from produto where id = ?", String.class, graph.produto());
        assertSqlState("23505", () -> fixtures.produto(sku));
        assertSqlState("23505", () -> fixtures.lote(graph.produto(),
                jdbc.queryForObject("select codigo from lote where id = ?", String.class, graph.lote()),
                new BigDecimal("3.21"), 1));
        assertSqlState("23505", () -> fixtures.venda(graph.cliente(),
                jdbc.queryForObject("select chave_idempotencia from venda where id = ?", String.class, graph.venda())));
        assertSqlState("23505", () -> fixtures.pagamento(graph.venda(),
                jdbc.queryForObject("select chave_idempotencia from pagamento where id = ?", String.class,
                        graph.pagamento())));

        assertSqlState("23502", () -> jdbc.update("update produto set sku = null where id = ?", graph.produto()));
        assertSqlState("23502", () -> jdbc.update("update pagamento set chave_idempotencia = null where id = ?",
                graph.pagamento()));
        assertSqlState("23502", () -> jdbc.update("update pagamento set payload_hash = null where id = ?",
                graph.pagamento()));
        assertThat(jdbc.queryForObject("select count(*) from usuario where id = ?", Integer.class, duplicateUser))
                .isZero();
    }

    @Test
    void checksRejeitamEnumQuantidadeDinheiroNaNSaldoDatasVersaoESinaisInvalidos() {
        assertSqlState("23514", () -> jdbc.update("update produto set peso_gramas = 0 where id = ?", graph.produto()));
        assertSqlState("23514", () -> jdbc.update("update usuario set email = ? where id = ?",
                "Admin.Maiusculo@bwserp.invalid", graph.usuario()));
        assertSqlState("23514", () -> jdbc.update("update produto set sku = ? where id = ?",
                "sku-minusculo", graph.produto()));
        assertSqlState("23514", () -> jdbc.update("update produto set preco_venda = 0 where id = ?", graph.produto()));
        assertSqlState("23514", () -> jdbc.update("update produto set preco_venda = cast(? as numeric) where id = ?",
                "NaN", graph.produto()));
        assertSqlState("23514", () -> jdbc.update("update usuario set perfil = ? where id = ?", "DESCONHECIDO",
                graph.usuario()));
        assertSqlState("23514", () -> jdbc.update("update cliente set tipo = ? where id = ?", "INVALIDO",
                graph.cliente()));
        assertSqlState("23514", () -> jdbc.update("update cliente set version = -1 where id = ?", graph.cliente()));

        assertSqlState("23514", () -> jdbc.update("update lote set saldo_atual = -1 where id = ?", graph.lote()));
        assertSqlState("23514", () -> jdbc.update("update lote set custo_unitario = cast(? as numeric) where id = ?",
                "NaN", graph.lote()));
        assertSqlState("23514", () -> jdbc.update("update lote set fabricacao = ?, validade = ? where id = ?",
                java.sql.Date.valueOf("2026-12-10"), java.sql.Date.valueOf("2026-12-09"), graph.lote()));
        assertSqlState("23514", () -> jdbc.update("update lote set version = -1 where id = ?", graph.lote()));

        assertSqlState("23514", () -> jdbc.update("update venda set canal = ? where id = ?", "INVALIDO",
                graph.venda()));
        assertSqlState("23514", () -> jdbc.update("update venda set status = 'CANCELADA' where id = ?",
                graph.venda()));
        assertSqlState("23514", () -> jdbc.update("update venda set valor_total = cast(? as numeric) where id = ?",
                "NaN", graph.venda()));
        assertSqlState("23514", () -> jdbc.update("update venda set version = -1 where id = ?", graph.venda()));

        assertSqlState("23514", () -> jdbc.update("update item_venda set quantidade = 0 where id = ?", graph.item()));
        assertSqlState("23514", () -> jdbc.update("update item_venda set valor_unitario = cast(? as numeric) "
                + "where id = ?", "NaN", graph.item()));
        assertSqlState("23514", () -> jdbc.update("update item_venda set custo_unitario_snapshot = -0.01 "
                + "where id = ?", graph.item()));

        assertSqlState("23514", () -> jdbc.update("update pagamento set forma = ? where id = ?", "INVALIDO",
                graph.pagamento()));
        assertSqlState("23514", () -> jdbc.update("update pagamento set status = 'ESTORNADO' where id = ?",
                graph.pagamento()));
        assertSqlState("23514", () -> jdbc.update("update pagamento set valor = cast(? as numeric) where id = ?",
                "NaN", graph.pagamento()));
        assertSqlState("23514", () -> jdbc.update("update pagamento set payload_hash = ? where id = ?", "xyz",
                graph.pagamento()));

        assertSqlState("23514", () -> jdbc.update("update mov_estoque set tipo = ? where id = ?", "INVALIDO",
                graph.movimento()));
        assertSqlState("23514", () -> jdbc.update("update mov_estoque set delta_quantidade = 1 where id = ?",
                graph.movimento()));
        assertSqlState("23514", () -> jdbc.update("update mov_estoque set delta_quantidade = 0 where id = ?",
                graph.movimento()));
        assertSqlState("23514", () -> jdbc.update("update mov_estoque set tipo = 'AJUSTE', "
                + "delta_quantidade = -2, motivo = ' ' where id = ?", graph.movimento()));

        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class,
                graph.produto())).isEqualByComparingTo("12.34");
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, graph.lote()))
                .isEqualTo(12);
        assertThat(jdbc.queryForObject("select count(*) from item_venda where id = ?", Integer.class, graph.item()))
                .isEqualTo(1);
    }

    @Test
    void numericPreservaEscalaDeCentavosERejeitaOverflow() {
        UUID product = fixtures.produto();
        BigDecimal max = new BigDecimal("99999999999999999.99");
        jdbc.update("update produto set preco_venda = ? where id = ?", max, product);
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, product))
                .isEqualByComparingTo(max);
        assertSqlState("22003", () -> jdbc.update("update produto set preco_venda = ? where id = ?",
                new BigDecimal("100000000000000000.00"), product));
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, product))
                .isEqualByComparingTo(max);
    }

    @Test
    void falhaDeConstraintReverteEscritasAnterioresNaMesmaTransacao() {
        String sku = "ROLLBACK-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        UUID firstId = UUID.randomUUID();
        Throwable failure = catchThrowable(() -> transaction.executeWithoutResult(status -> {
            Instant now = Instant.now();
            jdbc.update("insert into produto (empresa_id, id, created_at, updated_at, sku, nome, preco_venda, perecivel, ativo) "
                    + "values (?, ?, ?, ?, ?, 'Primeiro produto', 1.00, false, true)",
                    ID_INICIAL, firstId, java.sql.Timestamp.from(now), java.sql.Timestamp.from(now), sku);
            jdbc.update("update produto set peso_gramas = 0 where id = ?", graph.produto());
        }));
        assertSqlState("23514", failure);
        assertThat(jdbc.queryForObject("select count(*) from produto where id = ?", Integer.class, firstId)).isZero();
    }

    @Test
    void todasAsFksRejeitamAtualizacaoParaReferenciasInexistentes() {
        List<ForeignKey> foreignKeys = jdbc.query("select c.conname, c.conrelid::regclass::text, "
                + "array_agg(a.attname order by keys.ordinality) from pg_constraint c "
                + "cross join lateral unnest(c.conkey) with ordinality as keys(attnum, ordinality) "
                + "join pg_attribute a on a.attrelid = c.conrelid and a.attnum = keys.attnum "
                + "where c.contype = 'f' and c.conrelid in ('usuario'::regclass, 'cliente'::regclass, "
                + "'produto'::regclass, 'lote'::regclass, 'venda'::regclass, 'item_venda'::regclass, "
                + "'pagamento'::regclass, 'mov_estoque'::regclass) group by c.conname, c.conrelid order by c.conname",
                (rs, rowNum) -> new ForeignKey(rs.getString(1), rs.getString(2),
                        (String[]) rs.getArray(3).getArray()));
        assertThat(foreignKeys).hasSize(36);

        Map<String, UUID> rowIds = Map.of("usuario", graph.usuario(), "cliente", graph.cliente(),
                "produto", graph.produto(), "lote", graph.lote(), "venda", graph.venda(),
                "item_venda", graph.item(), "pagamento", graph.pagamento(), "mov_estoque", graph.movimento());
        for (ForeignKey foreignKey : foreignKeys) {
            assertSqlState("23503", () -> violarFk(foreignKey, rowIds.get(foreignKey.tabela())));
        }

        UUID otherProduct = fixtures.produto();
        assertSqlState("23503", () -> jdbc.update("update item_venda set produto_id = ? where id = ?",
                otherProduct, graph.item()));
        UUID otherLot = fixtures.lote(otherProduct, "LOTE-OUTRO-" + UUID.randomUUID(), BigDecimal.ONE, 1);
        assertSqlState("23503", () -> jdbc.update("update mov_estoque set lote_id = ? where id = ?",
                otherLot, graph.movimento()));
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where contype='f' "
                + "and conname in ('fk_item_lote_produto', 'fk_mov_item_lote')", Integer.class)).isEqualTo(2);
    }

    @Test
    void referenciasHistoricasImpedemExclusaoFisicaDosRegistrosPais() {
        assertDeleteRejected("usuario", graph.usuario());
        assertDeleteRejected("cliente", graph.cliente());
        assertDeleteRejected("produto", graph.produto());
        assertDeleteRejected("lote", graph.lote());
        assertDeleteRejected("venda", graph.venda());
        assertDeleteRejected("item_venda", graph.item());
    }

    private void violarFk(ForeignKey foreignKey, UUID rowId) {
        if (foreignKey.nome().equals("fk_venda_cancelada_por")) {
            jdbc.update("update venda set status = 'CANCELADA', motivo_cancelamento = 'Teste sintético', "
                    + "cancelada_em = now(), cancelada_por = ? where id = ?", UUID.randomUUID(), rowId);
            return;
        }
        if (foreignKey.nome().equals("fk_pagamento_estornado_por")) {
            jdbc.update("update pagamento set status = 'ESTORNADO', motivo_estorno = 'Teste sintético', "
                    + "estornado_em = now(), estornado_por = ? where id = ?", UUID.randomUUID(), rowId);
            return;
        }
        List<String> colunas = Arrays.stream(foreignKey.colunas())
                .filter(coluna -> foreignKey.colunas().length == 1 || !coluna.equals("empresa_id"))
                .toList();
        String assignments = colunas.stream().map(coluna -> coluna + " = ?")
                .collect(java.util.stream.Collectors.joining(", "));
        Object[] values = new Object[colunas.size() + 1];
        Arrays.fill(values, 0, colunas.size(), UUID.randomUUID());
        values[values.length - 1] = rowId;
        String sql = "update " + foreignKey.tabela() + " set " + assignments + " where id = ?";
        jdbc.update(sql, values);
    }

    private void assertDeleteRejected(String table, UUID id) {
        assertSqlState("23503", () -> jdbc.update("delete from " + table + " where id = ?", id));
        assertThat(jdbc.queryForObject("select count(*) from " + table + " where id = ?", Integer.class, id))
                .isEqualTo(1);
    }

    private static void assertSqlState(String expected, Runnable operation) {
        assertSqlState(expected, catchThrowable(operation::run));
    }

    private static void assertSqlState(String expected, Throwable failure) {
        assertThat(failure).isNotNull();
        SQLException sqlException = sqlException(failure);
        assertThat(sqlException != null).isTrue();
        assertThat(sqlException.getSQLState()).isEqualTo(expected);
    }

    private static SQLException sqlException(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof SQLException sqlException) {
                return sqlException;
            }
        }
        return null;
    }

    private record Graph(UUID usuario, UUID cliente, UUID produto, UUID lote, UUID venda, UUID item,
            UUID pagamento, UUID movimento) {
    }

    private record ForeignKey(String nome, String tabela, String[] colunas) {
    }
}
