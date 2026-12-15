package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Testes concorrentes com serviços/proxies reais e PostgreSQL Testcontainers.
 * Cada worker faz a operação em uma thread e transação próprias. Um lock SQL
 * controlado mantém a janela de corrida aberta; pg_stat_activity confirma a
 * contenção antes que o lock de controle seja liberado.
 */
@SpringBootTest
@Import(PostgresConcurrencyIT.ControlledClockConfiguration.class)
class PostgresConcurrencyIT extends PostgresIntegrationTestSupport {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private static final String SENHA = "Senha-sintetica-para-IT-123";

    private final JdbcTemplate jdbc;
    private final UsuarioRepository usuarios;
    private final ClienteService clientes;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final VendaService vendas;
    private final UsuarioService usuarioService;
    private final PagamentoRepository pagamentos;
    private final PasswordEncoder passwordEncoder;
    private final PlatformTransactionManager transactionManager;
    private final AdjustableClock clock;
    private final List<UUID> usersCriados = new ArrayList<>();
    private final List<UUID> clientesCriados = new ArrayList<>();
    private final List<UUID> produtosCriados = new ArrayList<>();
    private final List<UUID> lotesCriados = new ArrayList<>();
    private final List<UUID> vendasCriadas = new ArrayList<>();

    private Operador admin;

    @Autowired
    PostgresConcurrencyIT(JdbcTemplate jdbc, UsuarioRepository usuarios, ClienteService clientes,
            ProdutoService produtos, EstoqueService estoque, VendaService vendas, UsuarioService usuarioService,
            PagamentoRepository pagamentos, PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager, AdjustableClock clock) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
        this.clientes = clientes;
        this.produtos = produtos;
        this.estoque = estoque;
        this.vendas = vendas;
        this.usuarioService = usuarioService;
        this.pagamentos = pagamentos;
        this.passwordEncoder = passwordEncoder;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    @BeforeEach
    void obterAdministradorDeBootstrap() {
        clock.set(LocalDate.now(ZoneId.of("America/Sao_Paulo")));
        Usuario bootstrap = usuarios.findByEmail(adminEmail()).orElseThrow();
        admin = new Operador(bootstrap.getId(), ID_INICIAL, Perfil.ADMIN);
    }

    @AfterEach
    void removerFixturesSemTocarNoBootstrap() {
        lotesCriados.forEach(id -> jdbc.update("delete from mov_estoque where lote_id = ?", id));
        vendasCriadas.forEach(id -> {
            jdbc.update("delete from pagamento where venda_id = ?", id);
            jdbc.update("delete from mov_estoque where item_venda_id in (select id from item_venda where venda_id = ?)",
                    id);
            jdbc.update("delete from item_venda where venda_id = ?", id);
            jdbc.update("delete from venda where id = ?", id);
        });
        lotesCriados.forEach(id -> jdbc.update("delete from lote where id = ?", id));
        produtosCriados.forEach(id -> jdbc.update("delete from produto where id = ?", id));
        clientesCriados.forEach(id -> jdbc.update("delete from cliente where id = ?", id));
        if (!usersCriados.isEmpty()) {
            String marcadores = String.join(",", java.util.Collections.nCopies(usersCriados.size(), "?"));
            jdbc.update("update usuario set created_by = null, updated_by = null where id in (" + marcadores + ")",
                    usersCriados.toArray());
        }
        usersCriados.forEach(id -> jdbc.update("delete from usuario where id = ?", id));
        usersCriados.clear();
        clientesCriados.clear();
        produtosCriados.clear();
        lotesCriados.clear();
        vendasCriadas.clear();
    }

    @Test
    void duasEdicoesComMesmaVersaoProduzemUmVencedorEUmConflitoOtimista() throws Exception {
        UUID clienteId = criarCliente();
        var tr = new TransactionTemplate(transactionManager);
        var barreira = new CyclicBarrier(2);
        var backendPids = java.util.concurrent.ConcurrentHashMap.<Integer>newKeySet();
        Callable<ClienteDto.View> primeiro = () -> tr.execute(status -> {
            backendPids.add(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
            aguardar(barreira);
            return clientes.editar(admin, clienteId,
                    new ClienteDto.Editar("Vencedor A", null, null, null, null, 0L));
        });
        Callable<ClienteDto.View> segundo = () -> tr.execute(status -> {
            backendPids.add(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
            aguardar(barreira);
            return clientes.editar(admin, clienteId,
                    new ClienteDto.Editar("Vencedor B", null, null, null, null, 0L));
        });

        var tentativas = executarComLock("cliente", clienteId, primeiro, segundo, 2);

        assertThat(backendPids).hasSize(2);
        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        var errosConcorrentes = tentativas.stream().filter(t -> t.error() != null).map(Attempt::error).toList();
        assertThat(errosConcorrentes).hasSize(1);
        assertThat(cadeiaCausas(errosConcorrentes.getFirst()))
                .as("cadeia de erro do concorrente: " + cadeiaCausas(errosConcorrentes.getFirst()))
                .anySatisfy(causa -> assertThat(causa).isInstanceOfAny(
                        ObjectOptimisticLockingFailureException.class, jakarta.persistence.OptimisticLockException.class));
        var atual = jdbc.queryForMap("select nome, version from cliente where id = ?", clienteId);
        assertThat(((Number) atual.get("version")).longValue()).isEqualTo(1L);
        assertThat(Set.of("Vencedor A", "Vencedor B")).contains((String) atual.get("nome"));

        var stale = capturar(() -> clientes.editar(admin, clienteId,
                new ClienteDto.Editar("Não deve gravar", null, null, null, null, 0L)));
        assertThat(stale.error()).isInstanceOf(RegraException.class);
        assertThat(jdbc.queryForObject("select nome from cliente where id = ?", String.class, clienteId))
                .isEqualTo(atual.get("nome"));
        long version = ((Number) atual.get("version")).longValue();
        clientes.editar(admin, clienteId, new ClienteDto.Editar(null, null, null, null, null, version));
        assertThat(jdbc.queryForObject("select version from cliente where id = ?", Long.class, clienteId))
                .isEqualTo(version);
    }

    @Test
    void vendaConcorrenteNaoPermiteSaldoNegativoNemPersistenciaParcial() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "VENDA-CONCORRENTE", 10, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);
        var tentativas = executarComLock("produto", produto,
                () -> vendas.criar(vendedorA, "sale-a-" + UUID.randomUUID(), pedido(cliente, produto, 8)),
                () -> vendas.criar(vendedorB, "sale-b-" + UUID.randomUUID(), pedido(cliente, produto, 8)), 2);
        registrarVendas(tentativas);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException e
                && e.code.equals("ESTOQUE_INSUFICIENTE"))).hasSize(1);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from venda where id in (select venda_id from item_venda "
                + "where produto_id = ?)", Long.class, produto)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque where lote_id = ?",
                Integer.class, lote)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id in "
                + "(select id from venda where id in (select venda_id from item_venda where produto_id = ?))",
                Long.class, produto)).isZero();
    }

    @Test
    void vendasConcorrentesComEstoqueSuficienteAmbasPersistem() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "VENDA-SUFICIENTE", 20, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);
        var tentativas = executarComLock("produto", produto,
                () -> vendas.criar(vendedorA, "sale-ok-a-" + UUID.randomUUID(), pedido(cliente, produto, 8)),
                () -> vendas.criar(vendedorB, "sale-ok-b-" + UUID.randomUUID(), pedido(cliente, produto, 8)), 2);
        registrarVendas(tentativas);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select count(*) from venda where id in (select venda_id from item_venda "
                + "where produto_id = ?)", Long.class, produto)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque where lote_id = ?",
                Integer.class, lote)).isEqualTo(4);
    }

    @Test
    void entradaConcorrenteDoMesmoLoteRejeitaCustoDivergenteSemDuplicarCodigo() throws Exception {
        UUID produto = criarProduto(admin, false);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var tentativas = executarComLock("produto", produto,
                () -> estoque.entrada(admin, new EstoqueDto.Entrada(produto, "LOTE-RACE", null, null,
                        new BigDecimal("1.00"), 3)),
                () -> estoque.entrada(adminB, new EstoqueDto.Entrada(produto, "LOTE-RACE", null, null,
                        new BigDecimal("2.00"), 4)), 2);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException error
                && error.code.equals("LOTE_DIVERGENTE"))).hasSize(1);
        tentativas.stream().filter(t -> t.error() == null)
                .map(t -> ((EstoqueDto.LoteView) t.value()).id()).forEach(lotesCriados::add);
        assertThat(jdbc.queryForObject("select count(*) from lote where produto_id = ? and codigo = 'LOTE-RACE'",
                Long.class, produto)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select sum(saldo_atual) from lote where produto_id = ?", Integer.class,
                produto)).isIn(3, 4);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id in "
                + "(select id from lote where produto_id = ?) and tipo = 'ENTRADA'", Long.class, produto))
                .isEqualTo(1L);
    }

    @Test
    void perdaConcorrenteComVendaPreservaSaldoELedger() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "PERDA-VENDA-RACE", 10, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        var tentativas = executarComLock("produto", produto,
                () -> estoque.ajustar(admin, new EstoqueDto.Ajuste(lote, -3, "Perda concorrente sintética",
                        Movimento.PERDA)),
                () -> vendas.criar(vendedor, "sale-loss-" + UUID.randomUUID(), pedido(cliente, produto, 8)), 2);
        registrarVendas(tentativas);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException error
                && error.code.equals("ESTOQUE_INSUFICIENTE"))).hasSize(1);
        int saldo = jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote);
        int ledger = jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque where lote_id = ?",
                Integer.class, lote);
        assertThat(saldo).isIn(2, 7);
        assertThat(ledger).isEqualTo(saldo);
        assertThat(saldo).isGreaterThanOrEqualTo(0);
    }

    @Test
    void entradaConcorrenteComVendaConservaSaldoELedger() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "ENTRADA-VENDA", 10, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        var resultados = executarComLock("produto", produto,
                () -> estoque.entrada(admin, new EstoqueDto.Entrada(produto, "ENTRADA-VENDA-EXTRA", null, null,
                        BigDecimal.ONE, 5)),
                () -> vendas.criar(vendedor, "entrada-sale-" + UUID.randomUUID(), pedido(cliente, produto, 8)), 2);
        registrarVendas(resultados);
        resultados.stream().filter(t -> t.value() instanceof EstoqueDto.LoteView)
                .map(t -> ((EstoqueDto.LoteView) t.value()).id()).forEach(lotesCriados::add);

        assertThat(resultados).allSatisfy(t -> assertThat(t.error()).isNull());
        int saldo = jdbc.queryForObject("select sum(saldo_atual) from lote where produto_id = ?", Integer.class,
                produto);
        int ledger = jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque m join lote l "
                + "on l.id = m.lote_id where l.produto_id = ?", Integer.class, produto);
        assertThat(saldo).isEqualTo(7);
        assertThat(ledger).isEqualTo(saldo);
    }

    @Test
    void ajusteConcorrenteComPerdaConservaMovimentos() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID lote = entrada(admin, produto, "AJUSTE-PERDA", 10, null);
        Operador segundoAdmin = criarUsuario(Perfil.ADMIN);
        var resultados = executarComLock("produto", produto,
                () -> estoque.ajustar(admin, new EstoqueDto.Ajuste(lote, -2, "Ajuste concorrente", Movimento.AJUSTE)),
                () -> estoque.ajustar(segundoAdmin,
                        new EstoqueDto.Ajuste(lote, -3, "Perda concorrente", Movimento.PERDA)), 2);

        assertThat(resultados).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?",
                Integer.class, lote)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo in ('AJUSTE', 'PERDA')",
                Long.class, lote)).isEqualTo(2L);
    }

    @Test
    void ajusteConcorrenteComVendaConservaSaldoELedger() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "AJUSTE-VENDA", 10, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        var resultados = executarComLock("produto", produto,
                () -> estoque.ajustar(admin,
                        new EstoqueDto.Ajuste(lote, -2, "Ajuste concorrente com venda", Movimento.AJUSTE)),
                () -> vendas.criar(vendedor, "ajuste-sale-" + UUID.randomUUID(), pedido(cliente, produto, 6)), 2);
        registrarVendas(resultados);

        assertThat(resultados).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?",
                Integer.class, lote)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo = 'AJUSTE'",
                Long.class, lote)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo = 'SAIDA'",
                Long.class, lote)).isEqualTo(1L);
    }

    @Test
    void devolucaoDeCancelamentoConcorrenteComVendaMantemSaldoReconstruivel() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "DEVOLUCAO-VENDA", 10, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);
        UUID vendaOriginal = criarVenda(vendedorA, cliente, produto, 2, "venda-cancelar-race");
        var resultados = executarComLock("produto", produto,
                () -> vendas.cancelar(admin, vendaOriginal, "Cancelamento concorrente"),
                () -> vendas.criar(vendedorB, "venda-depois-devolucao-" + UUID.randomUUID(),
                        pedido(cliente, produto, 8)), 2);
        registrarVendas(resultados);

        assertThat(resultados).allSatisfy(t -> assertThat(t.error()).isNull());
        int saldo = jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote);
        int ledger = jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?",
                Integer.class, lote);
        assertThat(saldo).isEqualTo(2);
        assertThat(ledger).isEqualTo(saldo);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo = 'DEVOLUCAO'",
                Long.class, lote)).isEqualTo(1L);
    }

    @Test
    void alteracaoDePrecoConcorrenteComVendaPreservaSnapshotCoerente() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "PRECO-VENDA", 2, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var resultados = executarComLock("produto", produto,
                () -> produtos.editar(adminB, produto,
                        new ProdutoDto.Editar(null, null, null, null, new BigDecimal("125.00"), null, null)),
                () -> vendas.criar(vendedor, "price-sale-" + UUID.randomUUID(), pedido(cliente, produto, 1)), 2);
        registrarVendas(resultados);

        assertThat(resultados).allSatisfy(t -> assertThat(t.error()).isNull());
        UUID vendaId = resultados.stream().filter(t -> t.value() instanceof Resultado<?>)
                .map(t -> ((Resultado<?>) t.value()).valor()).filter(VendaDto.View.class::isInstance)
                .map(VendaDto.View.class::cast).map(VendaDto.View::id).findFirst().orElseThrow();
        BigDecimal snapshot = jdbc.queryForObject("select valor_unitario from item_venda where venda_id = ?",
                BigDecimal.class, vendaId);
        assertThat(snapshot).isIn(new BigDecimal("100.00"), new BigDecimal("125.00"));
        assertThat(jdbc.queryForObject("select valor_total from venda where id = ?", BigDecimal.class, vendaId))
                .isEqualByComparingTo(snapshot);
    }

    @Test
    void atividadeDoProdutoConcorrenteComEntradaERevalidadaSobLock() throws Exception {
        UUID produto = criarProduto(admin, false);
        Operador segundoAdmin = criarUsuario(Perfil.ADMIN);
        var resultados = executarComLock("produto", produto,
                () -> produtos.editar(segundoAdmin, produto,
                        new ProdutoDto.Editar(null, null, null, null, null, null, false)),
                () -> estoque.entrada(admin, new EstoqueDto.Entrada(produto, "ATIVIDADE-MOVIMENTO", null, null,
                        BigDecimal.ONE, 4)), 2);

        assertThat(resultados.stream().filter(t -> t.error() == null)).isNotEmpty();
        assertThat(resultados.stream().filter(t -> t.error() != null).map(Attempt::error)
                .filter(error -> !(error instanceof RegraException regra && regra.code.equals("PRODUTO_INATIVO"))))
                .isEmpty();
        var entrada = resultados.stream().filter(t -> t.value() != null && t.value() instanceof EstoqueDto.LoteView)
                .findFirst();
        if (entrada.isPresent()) {
            lotesCriados.add(((EstoqueDto.LoteView) entrada.get().value()).id());
            assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class,
                    ((EstoqueDto.LoteView) entrada.get().value()).id())).isEqualTo(4);
        } else {
            assertThat(resultados.stream().filter(t -> t.error() instanceof RegraException e
                    && e.code.equals("PRODUTO_INATIVO"))).hasSize(1);
        }
    }

    @Test
    void criacaoConcorrenteDoMesmoLoteComDatasIguaisEdivergentesEConsistente() throws Exception {
        UUID produto = criarProduto(admin, true);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        LocalDate fabricacao = LocalDate.now(ZoneId.of("America/Sao_Paulo")).minusDays(1);
        LocalDate validade = fabricacao.plusDays(30);
        var iguais = executarComLock("produto", produto,
                () -> estoque.entrada(admin, new EstoqueDto.Entrada(produto, "LOTE-DATAS-IGUAIS", fabricacao,
                        validade, BigDecimal.ONE, 2)),
                () -> estoque.entrada(adminB, new EstoqueDto.Entrada(produto, "LOTE-DATAS-IGUAIS", fabricacao,
                        validade, BigDecimal.ONE, 3)), 2);
        assertThat(iguais).allSatisfy(t -> assertThat(t.error()).isNull());
        UUID loteIgual = ((EstoqueDto.LoteView) iguais.getFirst().value()).id();
        lotesCriados.add(loteIgual);
        assertThat(jdbc.queryForObject("select count(*) from lote where produto_id = ? and codigo = ?", Long.class,
                produto, "LOTE-DATAS-IGUAIS")).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, loteIgual))
                .isEqualTo(5);

        var divergentes = executarComLock("produto", produto,
                () -> estoque.entrada(admin, new EstoqueDto.Entrada(produto, "LOTE-DATAS-DIVERGENTES", fabricacao,
                        validade, BigDecimal.ONE, 2)),
                () -> estoque.entrada(adminB, new EstoqueDto.Entrada(produto, "LOTE-DATAS-DIVERGENTES", fabricacao,
                        validade.plusDays(1), BigDecimal.ONE, 3)), 2);
        assertThat(divergentes.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(divergentes.stream().filter(t -> t.error() instanceof RegraException e
                && e.code.equals("LOTE_DIVERGENTE"))).hasSize(1);
        divergentes.stream().filter(t -> t.value() != null).map(t -> ((EstoqueDto.LoteView) t.value()).id())
                .forEach(lotesCriados::add);
        assertThat(jdbc.queryForObject("select count(*) from lote where produto_id = ? and codigo = ?", Long.class,
                produto, "LOTE-DATAS-DIVERGENTES")).isEqualTo(1L);
    }

    @Test
    void vendasConcorrentesComMultiplosProdutosMantemOrdemDeLocksELedger() throws Exception {
        UUID produtoA = criarProduto(admin, false);
        UUID produtoB = criarProduto(admin, false);
        UUID produtoInicial = produtoA.compareTo(produtoB) < 0 ? produtoA : produtoB;
        UUID cliente = criarCliente();
        UUID loteA = entrada(admin, produtoA, "MULTI-PRODUTO-A", 4, null);
        UUID loteB = entrada(admin, produtoB, "MULTI-PRODUTO-B", 4, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);
        var tentativas = executarComLock("produto", produtoInicial,
                () -> vendas.criar(vendedorA, "multi-a-" + UUID.randomUUID(), pedidoMulti(cliente, produtoA,
                        produtoB)),
                () -> vendas.criar(vendedorB, "multi-b-" + UUID.randomUUID(), pedidoMulti(cliente, produtoB,
                        produtoA)), 2);
        registrarVendas(tentativas);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, loteA)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, loteB)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?", Integer.class,
                loteA)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?", Integer.class,
                loteB)).isEqualTo(2);
    }

    @Test
    void recebimentosConcorrentesRevalidamSaldoSobLockDaVenda() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "PAGAMENTO-CONCORRENTE", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID vendaId = criarVenda(vendedor, cliente, produto, 1, "venda-pagamento");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var tentativas = executarComLock("venda", vendaId,
                () -> vendas.receber(adminA, vendaId, "pay-a-" + UUID.randomUUID(), pagamento("70.00")),
                () -> vendas.receber(adminB, vendaId, "pay-b-" + UUID.randomUUID(), pagamento("70.00")), 2);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException e
                && e.code.equals("PAGAMENTO_EXCEDENTE"))).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, vendaId)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select sum(valor) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                BigDecimal.class, vendaId)).isEqualByComparingTo("70.00");
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isZero();
    }

    @Test
    void recebimentosConcorrentesPermitidosNaoPerdemAtualizacoes() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "PAGAMENTO-PARCIAL", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID vendaId = criarVenda(vendedor, cliente, produto, 1, "venda-parcial");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var tentativas = executarComLock("venda", vendaId,
                () -> vendas.receber(adminA, vendaId, "pay-part-a-" + UUID.randomUUID(), pagamento("40.00")),
                () -> vendas.receber(adminB, vendaId, "pay-part-b-" + UUID.randomUUID(), pagamento("50.00")), 2);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, vendaId)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("select sum(valor) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                BigDecimal.class, vendaId)).isEqualByComparingTo("90.00");
    }

    @Test
    void vendaAnonimaAposEstornoSoAceitaQuitacaoIntegralConcorrente() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID lote = entrada(admin, produto, "ANONIMA-QUITACAO-RACE", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        var criada = vendas.criar(vendedor, "venda-anonima-race-" + UUID.randomUUID(),
                new VendaDto.Criar(null, Canal.VENDA_DIRETA,
                        List.of(new VendaDto.Item(produto, 1, null)), pagamento("100.00")));
        UUID vendaId = criada.valor().id();
        vendasCriadas.add(vendaId);
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        UUID pagamentoInicial = criada.valor().financeiro().pagamentos().getFirst().id();
        vendas.estornar(adminA, vendaId, pagamentoInicial, "Estorno para quitação anônima concorrente");

        var tentativas = executarComLock("venda", vendaId,
                () -> vendas.receber(adminA, vendaId, "anonimo-integral-a-" + UUID.randomUUID(), pagamento("100.00")),
                () -> vendas.receber(adminB, vendaId, "anonimo-integral-b-" + UUID.randomUUID(), pagamento("100.00")),
                2);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException error
                && error.code.equals("PAGAMENTO_EXCEDENTE"))).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'ESTORNADO'",
                Long.class, vendaId)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, vendaId)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select sum(valor) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                BigDecimal.class, vendaId)).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isZero();
    }

    @Test
    void repeticoesConcorrentesDeVendaEPagamentoRetornamOriginaisSemDuplicar() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "IDEMPOTENCIA", 5, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        String key = "same-sale-" + UUID.randomUUID();
        var vendaConcorrente = executarSimultaneamente(
                () -> vendas.criar(vendedor, key, pedido(cliente, produto, 1)),
                () -> vendas.criar(vendedor, key, pedido(cliente, produto, 1)));
        assertThat(vendaConcorrente).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(vendaConcorrente.get(0).value().valor().id()).isEqualTo(vendaConcorrente.get(1).value().valor()
                .id());
        assertThat(vendaConcorrente.stream().filter(t -> t.value().repetido()).count()).isEqualTo(1L);
        UUID vendaId = vendaConcorrente.get(0).value().valor().id();
        vendasCriadas.add(vendaId);

        var payloadVendaDiferente = capturar(() -> vendas.criar(vendedor, key,
                pedido(cliente, produto, 2)));
        assertThat(payloadVendaDiferente.error()).isInstanceOf(RegraException.class)
                .extracting(error -> ((RegraException) error).code).isEqualTo("CHAVE_REUTILIZADA");
        Operador outroVendedor = criarUsuario(Perfil.VENDEDOR);
        var outraVenda = vendas.criar(outroVendedor, key, pedido(cliente, produto, 1));
        vendasCriadas.add(outraVenda.valor().id());
        assertThat(outraVenda.repetido()).isFalse();
        assertThat(outraVenda.valor().id()).isNotEqualTo(vendaId);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(3);

        Operador adminA = criarUsuario(Perfil.ADMIN);
        var pagamentoConcorrente = executarSimultaneamente(
                () -> vendas.receber(adminA, vendaId, "same-pay-" + vendaId, pagamento("2.00")),
                () -> vendas.receber(adminA, vendaId, "same-pay-" + vendaId, pagamento("2.00")));
        assertThat(pagamentoConcorrente).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(pagamentoConcorrente.get(0).value().valor().id()).isEqualTo(pagamentoConcorrente.get(1).value()
                .valor().id());
        assertThat(pagamentoConcorrente.stream().filter(t -> t.value().repetido()).count()).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ?", Long.class, vendaId))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(3);

        var payloadPagamentoDiferente = capturar(() -> vendas.receber(adminA, vendaId, "same-pay-" + vendaId,
                pagamento("3.00")));
        assertThat(payloadPagamentoDiferente.error()).isInstanceOf(RegraException.class)
                .extracting(error -> ((RegraException) error).code).isEqualTo("CHAVE_REUTILIZADA");
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var pagamentoOutroEscopo = vendas.receber(adminB, vendaId, "same-pay-" + vendaId, pagamento("2.00"));
        assertThat(pagamentoOutroEscopo.repetido()).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ?", Long.class, vendaId))
                .isEqualTo(2L);
    }

    @Test
    void vendaRecuperaConflitoUniqueEmNovaTransacaoSemBaixaDuplicada() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "VENDA-UNIQUE-RECUPERACAO", 10, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        String chave = "unique-sale-" + UUID.randomUUID();
        var pedido = pedido(cliente, produto, 1);
        String hash = Idempotencia.resumo(cliente + "|VENDA_DIRETA|" + produto + ":1:catalogo");
        UUID vendaOriginal = UUID.randomUUID();
        UUID itemOriginal = UUID.randomUUID();

        try (Connection controle = abrirControle()) {
            controle.setAutoCommit(false);
            int blocker = bloquearLinha(controle, "produto", produto);
            var resultado = executarComRecuperacao(controle, blocker,
                    c -> inserirVendaOriginal(c, vendaOriginal, itemOriginal, vendedor.id(), cliente, produto, lote,
                            chave, hash),
                    () -> vendas.criar(vendedor, chave, pedido));

            assertThat(resultado.error()).isNull();
            assertThat(resultado.value().repetido()).isTrue();
            assertThat(resultado.value().valor().id()).isEqualTo(vendaOriginal);
            vendasCriadas.add(vendaOriginal);
        }

        assertThat(jdbc.queryForObject("select count(*) from venda where usuario_id = ? and chave_idempotencia = ?",
                Long.class, vendedor.id(), chave)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from item_venda where venda_id = ?", Long.class, vendaOriginal))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(9);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id = ?", Integer.class,
                lote)).isEqualTo(9);
    }

    @Test
    void pagamentoRecuperaConflitoUniqueSemDuplicacaoFinanceira() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "PAGAMENTO-UNIQUE-RECUPERACAO", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "venda-pagamento-unique");
        Operador operadorPagamento = criarUsuario(Perfil.ADMIN);
        String chave = "unique-payment-" + UUID.randomUUID();
        String hash = Idempotencia.resumo("PIX|25.00");
        UUID pagamentoOriginal = UUID.randomUUID();
        Future<Attempt<Resultado<PagamentoDto.View>>> futuro;

        try (Connection controle = abrirControle()) {
            controle.setAutoCommit(false);
            int blocker = backendPid(controle);
            inserirPagamentoOriginal(controle, pagamentoOriginal, venda, operadorPagamento.id(), chave, hash);
            var resultado = executarComRecuperacao(controle, blocker, c -> { },
                    () -> vendas.receber(operadorPagamento, venda, chave, pagamento("25.00")));

            assertThat(resultado.error()).isNull();
            assertThat(resultado.value().repetido()).isTrue();
            assertThat(resultado.value().valor().id()).isEqualTo(pagamentoOriginal);
        }

        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and usuario_id = ? "
                + "and chave_idempotencia = ?", Long.class, venda, operadorPagamento.id(), chave)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select sum(valor) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                BigDecimal.class, venda)).isEqualByComparingTo("25.00");
    }

    @Test
    void pagamentoECancelamentoConcorrentesPreservamUmEstadoValido() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "CANCELAMENTO-RACE", 2, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID vendaId = criarVenda(vendedor, cliente, produto, 1, "venda-cancelamento-race");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var tentativas = executarComLock("venda", vendaId,
                () -> vendas.cancelar(adminA, vendaId, "Cancelamento concorrente sintético"),
                () -> vendas.receber(adminB, vendaId, "pay-cancel-" + UUID.randomUUID(), pagamento("100.00")), 2);

        assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
        StatusVenda estado = StatusVenda.valueOf(jdbc.queryForObject("select status from venda where id = ?",
                String.class, vendaId));
        long recebidos = jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, vendaId);
        if (estado == StatusVenda.CANCELADA) {
            assertThat(recebidos).isZero();
            assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote))
                    .isEqualTo(2);
            assertThat(jdbc.queryForObject("select count(*) from mov_estoque where item_venda_id in "
                    + "(select id from item_venda where venda_id = ?) and tipo = 'DEVOLUCAO'", Long.class, vendaId))
                    .isEqualTo(1L);
        } else {
            assertThat(estado).isEqualTo(StatusVenda.CONFIRMADA);
            assertThat(recebidos).isEqualTo(1L);
            assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote))
                    .isEqualTo(1);
        }
    }

    @Test
    void recebimentoEEstornoConcorrentesPreservamSaldoFinanceiroLiquido() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "RECEBIMENTO-ESTORNO-RACE", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "venda-recebimento-estorno-race");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        UUID pagamentoAnterior = vendas.receber(adminA, venda, "pagamento-anterior-race", pagamento("50.00"))
                .valor().id();

        var tentativas = executarComLock("venda", venda,
                () -> vendas.receber(adminA, venda, "pagamento-novo-race", pagamento("50.00")),
                () -> vendas.estornar(adminB, venda, pagamentoAnterior, "Estorno concorrente"), 2);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, venda)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'ESTORNADO'",
                Long.class, venda)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select sum(valor) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                BigDecimal.class, venda)).isEqualByComparingTo("50.00");
    }

    @Test
    void estornoECancelamentoConcorrentesPreservamHistoricoEEstoque() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "ESTORNO-CANCELAMENTO-RACE", 2, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "venda-estorno-cancelamento-race");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        UUID pagamento = vendas.receber(adminA, venda, "pagamento-cancelamento-race", pagamento("40.00"))
                .valor().id();

        var tentativas = executarComLock("venda", venda,
                () -> vendas.cancelar(adminA, venda, "Cancelamento contra estorno"),
                () -> vendas.estornar(adminB, venda, pagamento, "Estorno contra cancelamento"), 2);

        assertThat(jdbc.queryForObject("select status from pagamento where id = ?", String.class, pagamento))
                .isEqualTo("ESTORNADO");
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ? and status = 'RECEBIDO'",
                Long.class, venda)).isZero();
        String estado = jdbc.queryForObject("select status from venda where id = ?", String.class, venda);
        if ("CANCELADA".equals(estado)) {
            assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
            assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote))
                    .isEqualTo(2);
        } else {
            assertThat(estado).isEqualTo("CONFIRMADA");
            assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
            assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException error
                    && error.code.equals("VENDA_COM_PAGAMENTOS")).count()).isEqualTo(1L);
            assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote))
                    .isEqualTo(1);
        }
    }

    @Test
    void cancelamentosConcorrentesDevolvemEstoqueUmaUnicaVez() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "CANCEL-DUPLO", 2, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "cancel-duplo");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);

        var tentativas = executarComLock("venda", venda,
                () -> vendas.cancelar(adminA, venda, "Cancelamento concorrente A"),
                () -> vendas.cancelar(adminB, venda, "Cancelamento concorrente B"), 2);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select status from venda where id = ?", String.class, venda))
                .isEqualTo("CANCELADA");
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where item_venda_id in "
                + "(select id from item_venda where venda_id = ?) and tipo = 'DEVOLUCAO'", Long.class, venda))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from item_venda where venda_id = ?", Long.class, venda))
                .isEqualTo(1L);
    }

    @Test
    void estornosConcorrentesPreservamUmUnicoEventoFinanceiro() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "ESTORNO-DUPLO", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "estorno-duplo");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        var recebido = vendas.receber(adminA, venda, "pagamento-estorno", pagamento("25.00"));
        UUID pagamentoId = recebido.valor().id();

        var tentativas = executarComLock("venda", venda,
                () -> vendas.estornar(adminA, venda, pagamentoId, "Estorno concorrente A"),
                () -> vendas.estornar(adminB, venda, pagamentoId, "Estorno concorrente B"), 2);

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ?", Long.class, venda))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select status from pagamento where id = ?", String.class, pagamentoId))
                .isEqualTo("ESTORNADO");
        assertThat(jdbc.queryForObject("select motivo_estorno from pagamento where id = ?", String.class, pagamentoId))
                .isIn("Estorno concorrente A", "Estorno concorrente B");
    }

    @Test
    void pagamentoRepetidoDepoisDeEstornoECancelamentoRetornaRegistroOriginal() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "IDEM-ESTORNO", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);
        UUID venda = criarVenda(vendedor, cliente, produto, 1, "venda-idem-estorno");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        var primeiro = vendas.receber(adminA, venda, "pagamento-primario", pagamento("40.00"));
        UUID pagamentoId = primeiro.valor().id();
        vendas.estornar(adminA, venda, pagamentoId, "Estorno sintético");

        var repetidoEstornado = vendas.receber(adminA, venda, "pagamento-primario", pagamento("40.00"));
        assertThat(repetidoEstornado.repetido()).isTrue();
        assertThat(repetidoEstornado.valor().status()).isEqualTo(StatusPagamento.ESTORNADO);

        var integral = vendas.receber(adminA, venda, "pagamento-integral", pagamento("100.00"));
        vendas.estornar(adminA, venda, integral.valor().id(), "Estorno para cancelar");
        vendas.cancelar(adminA, venda, "Cancelamento após estornos");
        var repetidoCancelada = vendas.receber(adminA, venda, "pagamento-primario", pagamento("40.00"));

        assertThat(repetidoCancelada.repetido()).isTrue();
        assertThat(repetidoCancelada.valor().id()).isEqualTo(pagamentoId);
        assertThat(repetidoCancelada.valor().status()).isEqualTo(StatusPagamento.ESTORNADO);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ?", Long.class, venda))
                .isEqualTo(2L);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(1);
        var novoRecebimento = capturar(() -> vendas.receber(adminA, venda,
                "pagamento-novo-apos-cancelamento", pagamento("1.00")));
        assertThat(novoRecebimento.error()).isInstanceOf(RegraException.class)
                .extracting(error -> ((RegraException) error).code).isEqualTo("VENDA_CANCELADA");
    }

    @Test
    void doisAdminsNaoPodemRebaixarUmAoOutroEEliminarTodosOsAtivos() throws Exception {
        UUID bootstrapId = admin.id();
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        jdbc.update("update usuario set ativo = false where id = ?", bootstrapId);
        admin = adminA;
        try {
            var tentativas = executarSimultaneamente(
                    () -> usuarioService.editar(adminA, adminB.id(), new UsuariosDto.Editar(null, null, false)),
                    () -> usuarioService.editar(adminB, adminA.id(), new UsuariosDto.Editar(null, null, false)));

            assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
            assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException e
                    && e.code.equals("ACESSO_NEGADO"))).hasSize(1);
            assertThat(jdbc.queryForObject("select count(*) from usuario where id in (?, ?) and perfil = 'ADMIN' "
                    + "and ativo = true", Long.class, adminA.id(), adminB.id())).isEqualTo(1L);
            assertThat(jdbc.queryForObject("select count(*) from usuario where perfil = 'ADMIN' and ativo = true",
                    Long.class)).isGreaterThanOrEqualTo(1L);
        } finally {
            jdbc.update("update usuario set ativo = true where id = ?", bootstrapId);
        }
    }

    @Test
    void rebaixamentoConcorrenteRevalidaPerfilAtualDoOperador() throws Exception {
        UUID bootstrapId = admin.id();
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        jdbc.update("update usuario set ativo = false where id = ?", bootstrapId);
        admin = adminA;
        try {
            var tentativas = executarSimultaneamente(
                    () -> usuarioService.editar(adminA, adminB.id(), new UsuariosDto.Editar(null, Perfil.VENDEDOR, null)),
                    () -> usuarioService.editar(adminB, adminA.id(), new UsuariosDto.Editar(null, Perfil.VENDEDOR, null)));

            assertThat(tentativas.stream().filter(t -> t.error() == null)).hasSize(1);
            assertThat(tentativas.stream().filter(t -> t.error() instanceof RegraException e
                    && e.code.equals("ACESSO_NEGADO"))).hasSize(1);
            assertThat(jdbc.queryForObject("select count(*) from usuario where id in (?, ?) and perfil = 'ADMIN' "
                    + "and ativo = true", Long.class, adminA.id(), adminB.id())).isEqualTo(1L);
        } finally {
            jdbc.update("update usuario set ativo = true, perfil = 'ADMIN' where id = ?", bootstrapId);
        }
    }

    @Test
    void mesmaChaveDePagamentoEmVendasDistintasPermaneceIndependente() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        entrada(admin, produto, "IDEMPOTENCIA-VENDAS", 2, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);
        UUID vendaA = criarVenda(vendedorA, cliente, produto, 1, "idempotencia-venda-a");
        UUID vendaB = criarVenda(vendedorB, cliente, produto, 1, "idempotencia-venda-b");
        Operador adminA = criarUsuario(Perfil.ADMIN);
        Operador adminB = criarUsuario(Perfil.ADMIN);
        String chave = "chave-igual-em-vendas-distintas";

        var pagamentosConcorrentes = executarSimultaneamente(
                () -> vendas.receber(adminA, vendaA, chave, pagamento("25.00")),
                () -> vendas.receber(adminB, vendaB, chave, pagamento("25.00")));

        assertThat(pagamentosConcorrentes).allSatisfy(t -> assertThat(t.error()).isNull());
        assertThat(jdbc.queryForObject("select count(*) from pagamento where usuario_id in (?, ?) "
                + "and chave_idempotencia = ?", Long.class, adminA.id(), adminB.id(), chave)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("select count(distinct venda_id) from pagamento where usuario_id in (?, ?) "
                + "and chave_idempotencia = ?", Long.class, adminA.id(), adminB.id(), chave)).isEqualTo(2L);
    }

    @Test
    void fefoUsaValidadeInclusivaDesempateDeterministicoEDeixaSemValidadeAoFinal() {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        UUID vencido = entrada(admin, produto, "FEFO-VENCIDO", 1, hoje.minusDays(1));
        UUID loteA = entrada(admin, produto, "FEFO-EMPATE-A", 1, hoje);
        UUID loteB = entrada(admin, produto, "FEFO-EMPATE-B", 1, hoje);
        UUID posterior = entrada(admin, produto, "FEFO-POSTERIOR", 1, hoje.plusDays(1));
        UUID semValidade = entrada(admin, produto, "FEFO-SEM-VALIDADE", 1, null);
        Operador vendedor = criarUsuario(Perfil.VENDEDOR);

        var resultado = vendas.criar(vendedor, "fefo-" + UUID.randomUUID(), pedido(cliente, produto, 4));
        vendasCriadas.add(resultado.valor().id());

        var empateOrdenado = List.of(loteA, loteB).stream().sorted().toList();
        assertThat(resultado.valor().itens()).extracting(VendaDto.ItemView::loteId)
                .containsExactly(empateOrdenado.get(0), empateOrdenado.get(1), posterior, semValidade);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, vencido)).isEqualTo(1);
    }

    @Test
    void fefoReavaliaDataDeNegocioDepoisDeEsperarPeloLockDoProduto() throws Exception {
        LocalDate hoje = LocalDate.of(2026, 12, 8);
        clock.set(hoje);
        UUID produto = criarProduto(admin, true);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "FEFO-DATA-RACE", 2, hoje);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);

        var tentativas = executarComLock("produto", produto,
                () -> vendas.criar(vendedorA, "fefo-race-a-" + UUID.randomUUID(), pedido(cliente, produto, 1)),
                () -> vendas.criar(vendedorB, "fefo-race-b-" + UUID.randomUUID(), pedido(cliente, produto, 1)),
                2, controle -> clock.set(hoje.plusDays(1)));

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isInstanceOf(RegraException.class)
                .extracting(error -> ((RegraException) error).code).isEqualTo("ESTOQUE_INSUFICIENTE"));
        assertThat(jdbc.queryForObject("select count(*) from venda where id in "
                + "(select venda_id from item_venda where produto_id = ?)", Long.class, produto)).isZero();
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
    }

    @Test
    void vendaRevalidaAtividadeDoProdutoDepoisDeEsperarPeloLock() throws Exception {
        UUID produto = criarProduto(admin, false);
        UUID cliente = criarCliente();
        UUID lote = entrada(admin, produto, "PRODUTO-INATIVADO-RACE", 2, null);
        Operador vendedorA = criarUsuario(Perfil.VENDEDOR);
        Operador vendedorB = criarUsuario(Perfil.VENDEDOR);

        var tentativas = executarComLock("produto", produto,
                () -> vendas.criar(vendedorA, "inactive-race-a-" + UUID.randomUUID(), pedido(cliente, produto, 1)),
                () -> vendas.criar(vendedorB, "inactive-race-b-" + UUID.randomUUID(), pedido(cliente, produto, 1)),
                2, controle -> {
                    try (PreparedStatement statement = controle.prepareStatement(
                            "update produto set ativo = false where id = ?")) {
                        statement.setObject(1, produto);
                        statement.executeUpdate();
                    }
                });

        assertThat(tentativas).allSatisfy(t -> assertThat(t.error()).isInstanceOf(RegraException.class)
                .extracting(error -> ((RegraException) error).code).isEqualTo("PRODUTO_INATIVO"));
        assertThat(jdbc.queryForObject("select count(*) from venda where id in "
                + "(select venda_id from item_venda where produto_id = ?)", Long.class, produto)).isZero();
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
    }

    @Test
    void mandatoryEProxyDeServicoDeEstoqueExigemTransacaoEConservamLockAteCommit() throws Exception {
        UUID produto = criarProduto(admin, false);
        assertThat(org.springframework.aop.support.AopUtils.isAopProxy(produtos)).isTrue();
        assertThat(org.springframework.aop.support.AopUtils.isAopProxy(estoque)).isTrue();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> produtos.bloquear(admin, produto))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);

        var tr = new TransactionTemplate(transactionManager);
        CountDownLatch alteracaoRetornou = new CountDownLatch(1);
        CountDownLatch liberarCommit = new CountDownLatch(1);
        AtomicInteger backendPid = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> primeiro = executor.submit(() -> tr.executeWithoutResult(status -> {
                backendPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                produtos.editar(admin, produto, new ProdutoDto.Editar(null, null, null, null,
                        new BigDecimal("13.00"), null, null));
                alteracaoRetornou.countDown();
                aguardar(liberarCommit);
            }));
            assertThat(alteracaoRetornou.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            Future<?> segundo = executor.submit(() -> produtos.editar(admin, produto,
                    new ProdutoDto.Editar(null, null, null, null, new BigDecimal("14.00"), null, null)));
            aguardarBloqueadores(backendPid.get(), 1);
            assertThat(segundo.isDone()).isFalse();
            liberarCommit.countDown();
            primeiro.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            segundo.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            liberarCommit.countDown();
            encerrar(executor);
        }
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, produto))
                .isEqualByComparingTo("14.00");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> tr.executeWithoutResult(status -> {
            produtos.editar(admin, produto, new ProdutoDto.Editar(null, null, null, null,
                    new BigDecimal("15.00"), null, null));
            throw new IllegalStateException("rollback sintético de integração");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, produto))
                .isEqualByComparingTo("14.00");
        produtos.editar(admin, produto, new ProdutoDto.Editar(null, null, null, null,
                new BigDecimal("16.00"), null, null));
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, produto))
                .isEqualByComparingTo("16.00");
    }

    private UUID criarCliente() {
        var view = clientes.criar(admin, new ClienteDto.Criar("Cliente IT " + UUID.randomUUID(), null, null,
                TipoCliente.OUTRO));
        clientesCriados.add(view.id());
        return view.id();
    }

    private UUID criarProduto(Operador operador, boolean perecivel) {
        var view = produtos.criar(operador, new ProdutoDto.Criar("IT-" + UUID.randomUUID(), "Produto IT", null,
                null, new BigDecimal("100.00"), perecivel));
        produtosCriados.add(view.id());
        return view.id();
    }

    private UUID entrada(Operador operador, UUID produto, String codigo, int quantidade, LocalDate validade) {
        String sufixo = "-" + UUID.randomUUID().toString().substring(0, 8);
        var lote = estoque.entrada(operador, new EstoqueDto.Entrada(produto, codigo + sufixo, null, validade,
                BigDecimal.ONE, quantidade));
        lotesCriados.add(lote.id());
        return lote.id();
    }

    private Operador criarUsuario(Perfil perfil) {
        var usuario = usuarioService.criar(admin, new UsuariosDto.Criar("Operador IT " + UUID.randomUUID(),
                "it-" + UUID.randomUUID() + "@bwserp.invalid", SENHA, perfil));
        usersCriados.add(usuario.id());
        return new Operador(usuario.id(), ID_INICIAL, perfil);
    }

    private UUID criarVenda(Operador vendedor, UUID cliente, UUID produto, int quantidade, String chave) {
        var resultado = vendas.criar(vendedor, chave + "-" + UUID.randomUUID(), pedido(cliente, produto, quantidade));
        vendasCriadas.add(resultado.valor().id());
        return resultado.valor().id();
    }

    private void registrarVendas(List<? extends Attempt<?>> tentativas) {
        tentativas.stream().filter(tentativa -> tentativa.error() == null)
                .map(Attempt::value)
                .filter(Resultado.class::isInstance)
                .map(Resultado.class::cast)
                .map(Resultado::valor)
                .filter(VendaDto.View.class::isInstance)
                .map(VendaDto.View.class::cast)
                .map(VendaDto.View::id)
                .forEach(vendasCriadas::add);
    }

    private static VendaDto.Criar pedido(UUID cliente, UUID produto, int quantidade) {
        return new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(produto, quantidade, null)), null);
    }

    private static VendaDto.Criar pedidoMulti(UUID cliente, UUID primeiro, UUID segundo) {
        return new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(primeiro, 1, null), new VendaDto.Item(segundo, 1, null)), null);
    }

    private static PagamentoDto.Criar pagamento(String valor) {
        return new PagamentoDto.Criar(Forma.PIX, new BigDecimal(valor));
    }

    private <T> List<Attempt<T>> executarComLock(String tabela, UUID id, Callable<T> primeiro, Callable<T> segundo,
            int workersBloqueados) throws Exception {
        return executarComLock(tabela, id, primeiro, segundo, workersBloqueados, controle -> { });
    }

    private <T> Attempt<T> executarComRecuperacao(Connection controle, int blocker, MutacaoLock mutacao,
            Callable<T> operacao) throws Exception {
        CountDownLatch pronto = new CountDownLatch(1);
        CountDownLatch iniciar = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Attempt<T>> futuro = executor.submit(() -> executar(operacao, pronto, iniciar));
            assertThat(pronto.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            iniciar.countDown();
            aguardarBloqueadores(blocker, 1);
            mutacao.aplicar(controle);
            controle.commit();
            return futuro.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            iniciar.countDown();
            try {
                controle.rollback();
            } catch (Exception ignored) {
                // A transação já pode ter sido confirmada após liberar a contenção.
            }
            encerrar(executor);
        }
    }

    private <T> List<Attempt<T>> executarComLock(String tabela, UUID id, Callable<T> primeiro, Callable<T> segundo,
            int workersBloqueados, MutacaoLock mutacao) throws Exception {
        try (Connection controle = abrirControle()) {
            controle.setAutoCommit(false);
            int blocker = bloquearLinha(controle, tabela, id);
            CountDownLatch prontos = new CountDownLatch(2);
            CountDownLatch iniciar = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<Attempt<T>> a = executor.submit(() -> executar(primeiro, prontos, iniciar));
                Future<Attempt<T>> b = executor.submit(() -> executar(segundo, prontos, iniciar));
                assertThat(prontos.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
                iniciar.countDown();
                aguardarBloqueadores(blocker, workersBloqueados);
                mutacao.aplicar(controle);
                controle.commit();
                return List.of(a.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS),
                        b.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            } finally {
                iniciar.countDown();
                try {
                    controle.rollback();
                } catch (Exception ignored) {
                    // A transação pode já ter sido confirmada após a liberação planejada.
                }
                encerrar(executor);
            }
        }
    }

    private <T> List<Attempt<T>> executarSimultaneamente(Callable<T> primeiro, Callable<T> segundo) throws Exception {
        CountDownLatch prontos = new CountDownLatch(2);
        CountDownLatch iniciar = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Attempt<T>> a = executor.submit(() -> executar(primeiro, prontos, iniciar));
            Future<Attempt<T>> b = executor.submit(() -> executar(segundo, prontos, iniciar));
            assertThat(prontos.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            iniciar.countDown();
            return List.of(a.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS),
                    b.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
        } finally {
            iniciar.countDown();
            encerrar(executor);
        }
    }

    private static <T> Attempt<T> executar(Callable<T> operation, CountDownLatch prontos, CountDownLatch iniciar) {
        prontos.countDown();
        aguardar(iniciar);
        try {
            return new Attempt<>(operation.call(), null);
        } catch (Throwable error) {
            return new Attempt<>(null, error);
        }
    }

    private static <T> Attempt<T> capturar(Callable<T> operation) {
        try {
            return new Attempt<>(operation.call(), null);
        } catch (Throwable error) {
            return new Attempt<>(null, error);
        }
    }

    private static List<Throwable> cadeiaCausas(Throwable error) {
        List<Throwable> causas = new ArrayList<>();
        Throwable causa = error;
        while (causa != null && !causas.contains(causa)) {
            causas.add(causa);
            causa = causa.getCause();
        }
        return causas;
    }

    private Connection abrirControle() throws Exception {
        return DriverManager.getConnection(postgresUrl(), postgresUsername(), postgresPassword());
    }

    private static int backendPid(Connection connection) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("select pg_backend_pid()")) {
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private static void inserirVendaOriginal(Connection connection, UUID vendaId, UUID itemId, UUID usuarioId,
            UUID clienteId, UUID produtoId, UUID loteId, String chave, String hash) throws Exception {
        var instante = java.sql.Timestamp.from(Instant.now());
        try (PreparedStatement statement = connection.prepareStatement("insert into venda "
                + "(empresa_id, id, created_at, updated_at, created_by, updated_by, usuario_id, cliente_id, data_venda, canal, "
                + "status, valor_total, chave_idempotencia, payload_hash, version) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'VENDA_DIRETA', 'CONFIRMADA', 100.00, ?, ?, 0)")) {
            statement.setObject(1, ID_INICIAL);
            statement.setObject(2, vendaId);
            statement.setTimestamp(3, instante);
            statement.setTimestamp(4, instante);
            statement.setObject(5, usuarioId);
            statement.setObject(6, usuarioId);
            statement.setObject(7, usuarioId);
            statement.setObject(8, clienteId);
            statement.setTimestamp(9, instante);
            statement.setString(10, chave);
            statement.setString(11, hash);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("insert into item_venda "
                + "(empresa_id, id, created_at, updated_at, created_by, updated_by, venda_id, lote_id, produto_id, quantidade, "
                + "valor_unitario, custo_unitario_snapshot) values (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 100.00, 1.00)")) {
            statement.setObject(1, ID_INICIAL);
            statement.setObject(2, itemId);
            statement.setTimestamp(3, instante);
            statement.setTimestamp(4, instante);
            statement.setObject(5, usuarioId);
            statement.setObject(6, usuarioId);
            statement.setObject(7, vendaId);
            statement.setObject(8, loteId);
            statement.setObject(9, produtoId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "update lote set saldo_atual = saldo_atual - 1, version = version + 1 where id = ?")) {
            statement.setObject(1, loteId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("insert into mov_estoque "
                + "(empresa_id, id, created_at, updated_at, created_by, updated_by, lote_id, item_venda_id, usuario_id, tipo, "
                + "delta_quantidade) values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SAIDA', -1)")) {
            statement.setObject(1, ID_INICIAL);
            statement.setObject(2, UUID.randomUUID());
            statement.setTimestamp(3, instante);
            statement.setTimestamp(4, instante);
            statement.setObject(5, usuarioId);
            statement.setObject(6, usuarioId);
            statement.setObject(7, loteId);
            statement.setObject(8, itemId);
            statement.setObject(9, usuarioId);
            statement.executeUpdate();
        }
    }

    private static void inserirPagamentoOriginal(Connection connection, UUID pagamentoId, UUID vendaId, UUID usuarioId,
            String chave, String hash) throws Exception {
        var instante = java.sql.Timestamp.from(Instant.now());
        try (PreparedStatement statement = connection.prepareStatement("insert into pagamento "
                + "(empresa_id, id, created_at, updated_at, created_by, updated_by, venda_id, usuario_id, valor, forma, "
                + "recebido_em, status, chave_idempotencia, payload_hash) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, 25.00, 'PIX', ?, 'RECEBIDO', ?, ?)")) {
            statement.setObject(1, ID_INICIAL);
            statement.setObject(2, pagamentoId);
            statement.setTimestamp(3, instante);
            statement.setTimestamp(4, instante);
            statement.setObject(5, usuarioId);
            statement.setObject(6, usuarioId);
            statement.setObject(7, vendaId);
            statement.setObject(8, usuarioId);
            statement.setTimestamp(9, instante);
            statement.setString(10, chave);
            statement.setString(11, hash);
            statement.executeUpdate();
        }
    }

    private static int bloquearLinha(Connection connection, String tabela, UUID id) throws Exception {
        if (!Set.of("cliente", "produto", "venda").contains(tabela)) {
            throw new IllegalArgumentException("Tabela de lock não permitida no teste.");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "select id from " + tabela + " where id = ? for update")) {
            statement.setObject(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException("A linha de controle não existe.");
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("select pg_backend_pid()")) {
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private void aguardarBloqueadores(int blockerPid, int esperado) throws Exception {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        int encontrados = 0;
        while (System.nanoTime() < deadline) {
            try (Connection connection = abrirControle();
                    PreparedStatement statement = connection.prepareStatement("select count(distinct pid) "
                            + "from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock' "
                            + "and cardinality(pg_blocking_pids(pid)) > 0")) {
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    encontrados = result.getInt(1);
                }
            }
            if (encontrados >= esperado) {
                return;
            }
            java.util.concurrent.locks.LockSupport.parkNanos(Duration.ofMillis(5).toNanos());
        }
        throw new AssertionError("Esperava " + esperado + " transações em contenção de lock PostgreSQL; "
                + "observado: " + encontrados + "; lock de controle mantido pelo backend " + blockerPid);
    }

    private static void aguardar(CyclicBarrier barrier) {
        try {
            barrier.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (Exception error) {
            throw new IllegalStateException("Barreira concorrente falhou.", error);
        }
    }

    private static void aguardar(CountDownLatch latch) {
        try {
            if (!latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timeout aguardando coordenação concorrente.");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread concorrente interrompida.", error);
        }
    }

    private static void encerrar(ExecutorService executor) throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            executor.shutdownNow();
            if (!executor.awaitTermination(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("Executor concorrente não encerrou no prazo.");
            }
        }
    }

    private record Attempt<T>(T value, Throwable error) {
    }

    @FunctionalInterface
    private interface MutacaoLock {

        void aplicar(Connection controle) throws Exception;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ControlledClockConfiguration {

        @Bean
        @Primary
        AdjustableClock adjustableClock() {
            return new AdjustableClock();
        }
    }

    static final class AdjustableClock extends Clock {

        private final AtomicReference<Instant> now;

        private final ZoneId zone;

        AdjustableClock() {
            this(new AtomicReference<>(Instant.now()), ZoneId.of("UTC"));
        }

        private AdjustableClock(AtomicReference<Instant> now, ZoneId zone) {
            this.now = now;
            this.zone = zone;
        }

        void set(LocalDate businessDate) {
            now.set(businessDate.atTime(12, 0).atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new AdjustableClock(now, zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }
}
