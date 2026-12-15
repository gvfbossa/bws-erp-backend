package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Pedido;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Mede statements Hibernate na operação, sem incluir preparação das fixtures. */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=false",
        "spring.jpa.properties.hibernate.cache.use_query_cache=false",
        "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
                + "br.com.bossawebsolutions.bwserp.integration.PostgresQueryMeasurementIT$SqlCapture"
})
class PostgresQueryMeasurementIT extends PostgresIntegrationTestSupport {

    private final JdbcTemplate jdbc;
    private final VendaService vendas;
    private final EstoqueService estoque;
    private final UsuarioRepository usuarios;
    private final Statistics statistics;
    private final EntityManagerFactory entityManagerFactory;
    private final TransactionTemplate tx;
    private final List<UUID> vendaIds = new ArrayList<>();
    private final List<UUID> produtoIds = new ArrayList<>();
    private final List<UUID> loteIds = new ArrayList<>();
    private UUID produtoId;
    private UUID loteId;
    private UUID clienteId;

    @Autowired
    PostgresQueryMeasurementIT(JdbcTemplate jdbc, VendaService vendas, EstoqueService estoque,
            UsuarioRepository usuarios,
            EntityManagerFactory entityManagerFactory,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.vendas = vendas;
        this.estoque = estoque;
        this.usuarios = usuarios;
        this.statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        this.entityManagerFactory = entityManagerFactory;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void limpar() {
        vendaIds.forEach(id -> {
            jdbc.update("delete from mov_estoque where item_venda_id in (select id from item_venda where venda_id = ?)", id);
            jdbc.update("delete from pagamento where venda_id = ?", id);
            jdbc.update("delete from item_venda where venda_id = ?", id);
            jdbc.update("delete from venda where id = ?", id);
        });
        if (loteId != null) {
            jdbc.update("delete from mov_estoque where lote_id = ?", loteId);
            jdbc.update("delete from lote where id = ?", loteId);
        }
        loteIds.forEach(id -> {
            jdbc.update("delete from mov_estoque where lote_id = ?", id);
            jdbc.update("delete from lote where id = ?", id);
        });
        produtoIds.forEach(id -> jdbc.update("delete from produto where id = ?", id));
        if (produtoId != null) {
            jdbc.update("delete from produto where id = ?", produtoId);
        }
        if (clienteId != null) {
            jdbc.update("delete from cliente where id = ?", clienteId);
        }
        vendaIds.clear();
        loteIds.clear();
        produtoIds.clear();
    }

    @Test
    void listagemUsaConsultaDeConteudoContagemEAggregacaoConstantePorPagina() {
        var adminRecord = usuarios.findByEmail(adminEmail()).orElseThrow();
        var admin = new Operador(adminRecord.getId(), ID_INICIAL, Perfil.ADMIN);
        var fixtures = new PostgresFixtures(jdbc, admin.id());
        clienteId = fixtures.cliente();
        produtoId = fixtures.produto("SQL-" + UUID.randomUUID().toString().replace("-", "").toUpperCase());
        loteId = fixtures.lote(produtoId, "SQL-LOTE", new BigDecimal("4.00"), 101);
        fixtures.movimento(loteId, null, 101, "ENTRADA", null);
        for (int index = 0; index < 101; index++) {
            UUID vendaId = fixtures.venda(clienteId, "sql-measure-" + UUID.randomUUID());
            vendaIds.add(vendaId);
            UUID itemId = fixtures.item(vendaId, loteId, produtoId, 1, new BigDecimal("100.00"),
                    new BigDecimal("4.00"));
            fixtures.movimento(loteId, itemId, -1, "SAIDA", null);
            if (index % 2 == 0) {
                fixtures.pagamento(vendaId, "sql-payment-" + UUID.randomUUID());
                fixtures.pagamento(vendaId, "sql-payment-second-" + UUID.randomUUID());
                UUID estornado = fixtures.pagamento(vendaId, "sql-payment-reversed-" + UUID.randomUUID());
                jdbc.update("update pagamento set status='ESTORNADO', motivo_estorno='Correção sintética', "
                        + "estornado_em=now(), estornado_por=? where id=?", admin.id(), estornado);
            }
        }
        jdbc.update("update lote set saldo_atual=0 where id=?", loteId);

        var cardinalidades = List.of(new Caso(1, 1), new Caso(20, 20), new Caso(100, 100));
        for (var caso : cardinalidades) {
            iniciarMedicao();
            var pagina = vendas.listar(admin, null, null, null, null, clienteId, 0, caso.tamanho());
            long statements = statistics.getPrepareStatementCount();
            assertThat(pagina.content()).hasSize(caso.registros());
            assertThat(statements).as("statements para página de %d vendas", caso.tamanho()).isEqualTo(3);
            assertThat(statistics.getQueryExecutionCount()).isEqualTo(3);
            var sql = SqlCapture.statements();
            assertThat(sql.stream().filter(s -> s.contains("from pagamento") && s.contains("group by"))).hasSize(1);
            assertThat(sql.stream().filter(s -> s.contains("count(") && s.contains("from venda"))).hasSize(1);
            assertThat(sql.stream().filter(s -> s.contains("from venda") && s.contains("fetch first"))).hasSize(1);
            assertThat(sql.stream().anyMatch(s -> s.contains("item_venda"))).isFalse();
            pagina.content().forEach(v -> assertThat(v.totalPago()).isIn(new BigDecimal("0.00"),
                    new BigDecimal("20.00")));
            registrar("vendas", caso.tamanho(), statements);
        }

        iniciarMedicao();
        var vazia = vendas.listar(new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR), null, null, null, null,
                null, 0, 20);
        assertThat(vazia.content()).isEmpty();
        // Spring Data infere total zero da primeira página vazia sem count SQL.
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(statistics.getQueryExecutionCount()).isEqualTo(1);
        assertThat(SqlCapture.statements().stream().anyMatch(s -> s.contains("pagamento") || s.contains("count(")))
                .isFalse();
        registrar("vendas-vazia", 0, 1);

        iniciarMedicao();
        var detalhe = vendas.consultar(admin, vendaIds.getFirst());
        assertThat(detalhe.itens()).hasSize(1);
        assertThat(detalhe.financeiro().pagamentos()).hasSize(3);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
        registrar("venda-detalhe", 1, 3);
    }

    @Test
    void medeCarregamentoEagerEmListagensDeLotesEMovimentacoes() {
        var adminRecord = usuarios.findByEmail(adminEmail()).orElseThrow();
        var admin = new Operador(adminRecord.getId(), ID_INICIAL, Perfil.ADMIN);
        var fixtures = new PostgresFixtures(jdbc, admin.id());
        for (int index = 0; index < 120; index++) {
            UUID produto = fixtures.produto("EAGER-" + UUID.randomUUID().toString().replace("-", "").toUpperCase());
            produtoIds.add(produto);
            UUID lote = fixtures.lote(produto, "LOTE-" + index, new BigDecimal("4.00"), 1);
            loteIds.add(lote);
            fixtures.movimento(lote, null, 1, "ENTRADA", null);
            if (index < 80) {
                jdbc.update("update lote set validade=? where id=?",
                        LocalDate.now().plusDays(index < 40 ? -1 : 1), lote);
            }
        }

        for (var caso : List.of(new Caso(1, 1), new Caso(20, 20), new Caso(100, 100))) {
            // Contraprova: a mesma seleção de entidades sem graph reproduz o EAGER original.
            for (String entidade : List.of("Lote", "MovEstoque")) {
                iniciarMedicao();
                try (var em = entityManagerFactory.createEntityManager()) {
                    em.getTransaction().begin();
                    String filtro = entidade.equals("Lote") ? "e.id in :ids" : "e.lote.id in :ids";
                    var entidades = em.createQuery("select e from " + entidade + " e where " + filtro
                                    + " order by e.id", Object.class)
                            .setParameter("ids", loteIds).setMaxResults(caso.tamanho()).getResultList();
                    assertThat(entidades).hasSize(caso.registros());
                    em.createQuery("select count(e) from " + entidade + " e where " + filtro, Long.class)
                            .setParameter("ids", loteIds).getSingleResult();
                    em.getTransaction().commit();
                }
                assertThat(statistics.getPrepareStatementCount()).isEqualTo(2 + caso.tamanho());
                registrar(entidade + "-sem-graph", caso.tamanho(), statistics.getPrepareStatementCount());
            }
            iniciarMedicao();
            var lotes = estoque.listar(admin, null, null, null, null, 0, caso.tamanho());
            long loteStatements = statistics.getPrepareStatementCount();
            assertThat(lotes.content()).hasSize(caso.registros());
            assertThat(loteStatements).as("SQL para listar %d lotes com produtos distintos", caso.tamanho())
                    .isEqualTo(2);
            assertThat(lotes.content().stream().map(v -> v.id()).distinct().count()).isEqualTo(caso.registros());
            assertThat(SqlCapture.statements().getFirst()).contains("join produto", "fetch first");
            registrar("lotes-com-graph", caso.tamanho(), loteStatements);

            iniciarMedicao();
            var movimentos = estoque.movimentacoes(admin, null, null, null, 0, caso.tamanho());
            long movimentoStatements = statistics.getPrepareStatementCount();
            assertThat(movimentos.content()).hasSize(caso.registros());
            assertThat(movimentoStatements).as("SQL para listar %d movimentos com lotes distintos", caso.tamanho())
                    .isEqualTo(2);
            assertThat(SqlCapture.statements().getFirst()).contains("join lote", "join produto", "fetch first");
            registrar("movimentos-com-graph", caso.tamanho(), movimentoStatements);
        }
        medirConstante("saldos", () -> estoque.saldos(admin, null, 0, 20), 2);
        medirConstante("estoque-baixo", () -> estoque.baixos(admin, 10), 2);
        medirConstante("alerta-vencidos", () -> estoque.alertas(admin, true), 2);
        medirConstante("alerta-vencer", () -> estoque.alertas(admin, false), 2);
    }

    @Test
    void associacoesRepetidasEPaginasFinaisPreservamCardinalidadeELocks() {
        var adminRecord = usuarios.findByEmail(adminEmail()).orElseThrow();
        var admin = new Operador(adminRecord.getId(), ID_INICIAL, Perfil.ADMIN);
        var fixtures = new PostgresFixtures(jdbc, admin.id());
        produtoId = fixtures.produto();
        for (int index = 0; index < 40; index++) {
            UUID lote = fixtures.lote(produtoId, "SHARED-" + index, BigDecimal.ONE, 3);
            loteIds.add(lote);
            for (int movimento = 0; movimento < 3; movimento++) {
                fixtures.movimento(lote, null, 1, "ENTRADA", null);
            }
        }
        iniciarMedicao();
        var primeira = estoque.listar(admin, produtoId, null, null, null, 0, 20);
        assertThat(primeira.totalElements()).isEqualTo(40);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        registrar("lotes-produto-repetido", 20, 2);
        iniciarMedicao();
        var segunda = estoque.listar(admin, produtoId, null, null, null, 1, 20);
        assertThat(segunda.totalElements()).isEqualTo(40);
        assertThat(segunda.content().stream().map(v -> v.id()).toList())
                .doesNotContainAnyElementsOf(primeira.content().stream().map(v -> v.id()).toList());
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        iniciarMedicao();
        var todos = estoque.listar(admin, produtoId, null, null, null, 0, 100);
        assertThat(todos.content()).hasSize(40);
        assertThat(todos.totalElements()).isEqualTo(40);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        registrar("lotes-pagina-incompleta", 40, 1);
        for (int size : List.of(1, 20, 100)) {
            iniciarMedicao();
            assertThat(estoque.movimentacoes(admin, null, null, null, 0, size).content()).hasSize(size);
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
            registrar("movimentos-lotes-repetidos", size, 2);
        }
        iniciarMedicao();
        var plano = tx.execute(status -> estoque.alocar(admin, Map.of(produtoId,
                new Pedido(50, new BigDecimal("12.34")))));
        assertThat(plano).hasSize(17);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        registrar("alocacao-fefo-40-lotes", 40, 2);
    }

    private void medirConstante(String operacao, Supplier<?> consulta, long esperado) {
        iniciarMedicao();
        assertThat(consulta.get()).isNotNull();
        assertThat(statistics.getPrepareStatementCount()).as(operacao).isEqualTo(esperado);
        registrar(operacao, 20, esperado);
    }

    private void iniciarMedicao() {
        // Serviços readOnly abrem/fecham transação/contexto a cada chamada, sem OSIV.
        entityManagerFactory.getCache().evictAll();
        statistics.clear();
        SqlCapture.clear();
    }

    private void registrar(String operacao, int tamanho, long statements) {
        LoggerFactory.getLogger(getClass()).info("F2-23/24 operação={} tamanho={} SQL={}",
                operacao, tamanho, statements);
        try {
            var output = Path.of("target/validation/f24/sql.txt");
            Files.createDirectories(output.getParent());
            Files.writeString(output, operacao + " tamanho=" + tamanho + " SQL=" + statements
                    + "\n" + String.join("\n", SqlCapture.statements()) + "\n\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException exception) {
            throw new IllegalStateException("Não foi possível gravar evidência SQL sem parâmetros.", exception);
        }
    }

    /** Captura somente SQL com placeholders; nunca valores de bind. */
    public static final class SqlCapture implements StatementInspector {
        private static final ThreadLocal<List<String>> SQL = ThreadLocal.withInitial(ArrayList::new);

        @Override
        public String inspect(String sql) {
            SQL.get().add(sql.toLowerCase(java.util.Locale.ROOT));
            return sql;
        }

        static void clear() {
            SQL.remove();
        }

        static List<String> statements() {
            return List.copyOf(SQL.get());
        }
    }

    private record Caso(int registros, int tamanho) {
    }
}
