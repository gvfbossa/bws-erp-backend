package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.DashboardService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** Casos de rollback, consultas e valores com Hibernate e PostgreSQL reais. */
@SpringBootTest
@Import(PostgresRollbackAndFinancialIT.TestClockConfiguration.class)
class PostgresRollbackAndFinancialIT extends PostgresIntegrationTestSupport {

    private final JdbcTemplate jdbc;
    private final ClienteService clientes;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final VendaService vendas;
    private final DashboardService dashboard;
    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final Clock clock;
    private final List<UUID> produtoIds = new ArrayList<>();
    private final List<UUID> loteIds = new ArrayList<>();
    private final List<UUID> clienteIds = new ArrayList<>();
    private final List<UUID> vendaIds = new ArrayList<>();
    private final List<UUID> usuarioIds = new ArrayList<>();
    private Operador admin;

    @Autowired
    PostgresRollbackAndFinancialIT(JdbcTemplate jdbc, ClienteService clientes, ProdutoService produtos,
            EstoqueService estoque, VendaService vendas, DashboardService dashboard,
            UsuarioService usuarioService, UsuarioRepository usuarios, EmpresaRepository empresas, Clock clock) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.produtos = produtos;
        this.estoque = estoque;
        this.vendas = vendas;
        this.dashboard = dashboard;
        this.usuarioService = usuarioService;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.clock = clock;
    }

    @BeforeEach
    void iniciarOperadorEClock() {
        var empresa = empresas.saveAndFlush(new Empresa("Empresa sintética de finanças"));
        var operador = usuarios.saveAndFlush(new Usuario(empresa.getId(), "Admin sintético",
                UUID.randomUUID() + "@example.invalid", "hash-sintetico", Perfil.ADMIN, null));
        admin = new Operador(operador.getId(), empresa.getId(), Perfil.ADMIN);
        setClock(Instant.parse("2026-05-10T15:30:00.123456Z"));
    }

    @AfterEach
    void removerFixtures() {
        vendaIds.forEach(id -> {
            jdbc.update("delete from mov_estoque where item_venda_id in (select id from item_venda where venda_id = ?)", id);
            jdbc.update("delete from pagamento where venda_id = ?", id);
            jdbc.update("delete from item_venda where venda_id = ?", id);
            jdbc.update("delete from venda where id = ?", id);
        });
        loteIds.forEach(id -> {
            jdbc.update("delete from mov_estoque where lote_id = ?", id);
            jdbc.update("delete from lote where id = ?", id);
        });
        usuarioIds.forEach(id -> jdbc.update("delete from usuario where id = ?", id));
        produtoIds.forEach(id -> jdbc.update("delete from produto where id = ?", id));
        clienteIds.forEach(id -> jdbc.update("delete from cliente where id = ?", id));
        if (admin != null) {
            jdbc.update("delete from usuario where id = ?", admin.id());
            jdbc.update("delete from empresa where id = ?", admin.empresaId());
        }
        vendaIds.clear();
        loteIds.clear();
        produtoIds.clear();
        clienteIds.clear();
        usuarioIds.clear();
    }

    @Test
    void vendaComDoisProdutosReverteTudoQuandoSegundoMovimentoFalhaEPermiteRepetirChave() {
        UUID produtoA = criarProduto("RB-A", new BigDecimal("10.00"));
        UUID produtoB = criarProduto("RB-B", new BigDecimal("20.00"));
        UUID cliente = criarCliente("Cliente rollback múltiplo");
        UUID loteA = entrada(produtoA, "RB-LOTE-A", new BigDecimal("3.00"), 4, null, null);
        UUID loteB = entrada(produtoB, "RB-LOTE-B", new BigDecimal("7.00"), 4, null, null);
        UUID loteQueFalha = produtoA.compareTo(produtoB) < 0 ? loteB : loteA;
        String sequencia = "rollback_seq_" + UUID.randomUUID().toString().replace("-", "");
        String funcao = "rollback_fn_" + UUID.randomUUID().toString().replace("-", "");
        String trigger = "rollback_tr_" + UUID.randomUUID().toString().replace("-", "");
        criarSequenciaMovimento(sequencia, funcao, trigger, loteQueFalha);
        String chave = "rollback-sale-" + UUID.randomUUID();
        try {
            assertThatThrownBy(() -> vendas.criar(admin, chave, vendaDoisProdutos(cliente, produtoA, produtoB)))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            removerObjeto("trigger", trigger, "mov_estoque");
            removerObjeto("function", funcao, null);
            removerObjeto("sequence", sequencia, null);
        }
        assertThat(jdbc.queryForObject("select count(*) from venda where usuario_id = ? and chave_idempotencia = ?",
                Long.class, admin.id(), chave)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from item_venda where produto_id in (?, ?)", Long.class,
                produtoA, produtoB)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id in (?, ?) and tipo = 'SAIDA'",
                Long.class, loteA, loteB)).isZero();
        assertThat(saldo(loteA)).isEqualTo(4);
        assertThat(saldo(loteB)).isEqualTo(4);
        assertThat(ledger(loteA)).isEqualTo(4);
        assertThat(ledger(loteB)).isEqualTo(4);

        var criada = vendas.criar(admin, chave, vendaDoisProdutos(cliente, produtoA, produtoB));
        vendaIds.add(criada.valor().id());
        assertThat(vendas.criar(admin, chave, vendaDoisProdutos(cliente, produtoA, produtoB)).repetido()).isTrue();
        assertThat(saldo(loteA) + saldo(loteB)).isEqualTo(6);
    }

    @Test
    void recebimentoCancelamentoEEstornoRevertemEmFalhasReaisDoBanco() {
        UUID produto = criarProduto("RB-FIN", new BigDecimal("100.00"));
        UUID cliente = criarCliente("Cliente rollback financeiro");
        UUID lote = entrada(produto, "RB-FIN-LOTE", new BigDecimal("25.00"), 5, null, null);
        UUID vendaId = criarVenda(cliente, produto, 1, "rollback-financeiro");

        String triggerPay = criarTrigger("rollback_pay_", "before insert on pagamento", "begin "
                + "raise exception 'synthetic payment rollback'; end");
        try {
            assertThatThrownBy(() -> vendas.receber(admin, vendaId, "rollback-payment", pagamento("35.00")))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            removerTrigger(triggerPay);
        }
        assertThat(jdbc.queryForObject("select count(*) from pagamento where venda_id = ?", Long.class, vendaId))
                .isZero();
        assertThat(vendas.consultar(admin, vendaId).status()).isEqualTo(StatusVenda.CONFIRMADA);

        UUID produtoInicial = criarProduto("RB-PAY-INITIAL", new BigDecimal("30.00"));
        UUID loteInicial = entrada(produtoInicial, "RB-PAY-INITIAL-LOTE", new BigDecimal("10.00"), 2, null, null);
        String triggerInitialPay = criarTrigger("rollback_initial_pay_", "before insert on pagamento", "begin "
                + "raise exception 'synthetic initial payment rollback'; end");
        String chaveInicial = "rollback-initial-payment-" + UUID.randomUUID();
        var vendaComPagamentoInicial = new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(produtoInicial, 1, new BigDecimal("30.00"))), pagamento("30.00"));
        try {
            assertThatThrownBy(() -> vendas.criar(admin, chaveInicial, vendaComPagamentoInicial))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            removerTrigger(triggerInitialPay);
        }
        assertThat(jdbc.queryForObject("select count(*) from venda where chave_idempotencia = ?", Long.class,
                chaveInicial)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from item_venda where produto_id = ?", Long.class,
                produtoInicial)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from pagamento p join venda v on v.id = p.venda_id "
                + "where v.chave_idempotencia = ?", Long.class, chaveInicial)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo = 'SAIDA'",
                Long.class, loteInicial)).isZero();
        assertThat(saldo(loteInicial)).isEqualTo(2);
        assertThat(ledger(loteInicial)).isEqualTo(2);

        UUID pagamentoId = vendas.receber(admin, vendaId, "payment-after-recovery", pagamento("35.00")).valor().id();
        String triggerRefund = criarTrigger("rollback_refund_", "before insert on mov_estoque", "begin "
                + "if NEW.tipo = 'DEVOLUCAO' then raise exception 'synthetic cancel rollback'; end if; return NEW; end");
        try {
            assertThatThrownBy(() -> vendas.cancelar(admin, vendaId, "cancelamento rollback"))
                    .isInstanceOf(RegraException.class);
        } finally {
            removerTrigger(triggerRefund);
        }
        // Um recebimento válido impede cancelamento; estorná-lo permite exercitar a falha tardia da devolução.
        vendas.estornar(admin, vendaId, pagamentoId, "estorno para cenário de rollback");
        String triggerReturn = criarTrigger("rollback_return_", "before insert on mov_estoque", "begin "
                + "if NEW.tipo = 'DEVOLUCAO' then raise exception 'synthetic return rollback'; end if; return NEW; end");
        try {
            assertThatThrownBy(() -> vendas.cancelar(admin, vendaId, "cancelamento rollback"))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            removerTrigger(triggerReturn);
        }
        assertThat(vendas.consultar(admin, vendaId).status()).isEqualTo(StatusVenda.CONFIRMADA);
        assertThat(saldo(lote)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where lote_id = ? and tipo = 'DEVOLUCAO'",
                Long.class, lote)).isZero();
        assertThat(jdbc.queryForObject("select status from pagamento where id = ?", String.class, pagamentoId))
                .isEqualTo("ESTORNADO");

        UUID vendaIntegral = criarVendaComPagamento(cliente, produto, "rollback-estorno");
        UUID pagamentoIntegral = jdbc.queryForObject("select id from pagamento where venda_id = ?", UUID.class,
                vendaIntegral);
        String triggerVoid = criarTrigger("rollback_void_", "before update of status on pagamento", "begin "
                + "if NEW.status = 'ESTORNADO' then raise exception 'synthetic void rollback'; end if; return NEW; end");
        try {
            assertThatThrownBy(() -> vendas.estornar(admin, vendaIntegral, pagamentoIntegral,
                    "estorno rollback")).isInstanceOf(RuntimeException.class);
        } finally {
            removerTrigger(triggerVoid);
        }
        assertThat(jdbc.queryForObject("select status from pagamento where id = ?", String.class, pagamentoIntegral))
                .isEqualTo("RECEBIDO");
        assertThat(vendas.estornar(admin, vendaIntegral, pagamentoIntegral, "estorno após recuperação").status())
                .isEqualTo(StatusPagamento.ESTORNADO);
    }

    @Test
    void falhaDeConstraintTriggerAdiadaNoCommitReverteVendaETransacaoSeguinteFunciona() {
        UUID produto = criarProduto("RB-COMMIT", new BigDecimal("8.00"));
        UUID cliente = criarCliente("Cliente commit adiado");
        UUID lote = entrada(produto, "RB-COMMIT-LOTE", new BigDecimal("4.00"), 3, null, null);
        String funcao = "deferred_fn_" + UUID.randomUUID().toString().replace("-", "");
        String trigger = "deferred_tr_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create function " + funcao + "() returns trigger language plpgsql as $$ begin "
                + "raise exception 'synthetic deferred commit failure'; end $$");
        jdbc.execute("create constraint trigger " + trigger + " after insert on mov_estoque "
                + "deferrable initially deferred for each row execute function " + funcao + "()");
        String chave = "deferred-sale-" + UUID.randomUUID();
        try {
            assertThatThrownBy(() -> vendas.criar(admin, chave, venda(cliente, produto, 1)))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            removerObjeto("trigger", trigger, "mov_estoque");
            removerObjeto("function", funcao, null);
        }
        assertThat(jdbc.queryForObject("select count(*) from venda where usuario_id = ? and chave_idempotencia = ?",
                Long.class, admin.id(), chave)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from item_venda where produto_id = ?", Long.class, produto))
                .isZero();
        assertThat(saldo(lote)).isEqualTo(3);
        assertThat(ledger(lote)).isEqualTo(3);
        var recuperada = vendas.criar(admin, chave, venda(cliente, produto, 1));
        vendaIds.add(recuperada.valor().id());
        assertThat(recuperada.repetido()).isFalse();
    }

    @Test
    void consultasReaisEscapamCaracteresCombinamFiltrosEPaginaçãoDeterminística() {
        var produtoEscapado = produtos.criar(admin, new ProdutoDto.Criar("QUERY-ESCAPE-01", "SKU !%_ Retalhos", null,
                null, new BigDecimal("5.00"), false));
        var produtoNormal = produtos.criar(admin, new ProdutoDto.Criar("QUERY-NORMAL-01", "SKU abc Retalhos", null,
                null, new BigDecimal("6.00"), false));
        produtoIds.add(produtoEscapado.id());
        produtoIds.add(produtoNormal.id());
        var cliente1 = clientes.criar(admin, new ClienteDto.Criar("Cliente !%_ especial", null, null,
                TipoCliente.OUTRO));
        var cliente2 = clientes.criar(admin, new ClienteDto.Criar("Cliente comum", null, null, TipoCliente.OUTRO));
        clienteIds.add(cliente1.id());
        clienteIds.add(cliente2.id());
        UUID lote = entrada(produtoEscapado.id(), "QUERY-LOTE", BigDecimal.ONE, 7, null, null);
        var vendasPagina = produtos.listar(admin, "!%_", true, 0, 1);
        assertThat(vendasPagina.content()).extracting(ProdutoDto.View::id).containsExactly(produtoEscapado.id());
        assertThat(vendasPagina.totalElements()).isEqualTo(1);
        assertThat(clientes.listar(admin, "!%_", true, 0, 10).content()).extracting(ClienteDto.View::id)
                .containsExactly(cliente1.id());
        assertThat(clientes.listar(admin, "inexistente", true, 0, 10).content()).isEmpty();
        assertThat(estoque.listar(admin, produtoEscapado.id(), null, null, 5, 0, 1).content())
                .extracting(EstoqueDto.LoteView::id).containsExactly(lote);
        assertThat(estoque.listar(admin, produtoEscapado.id(), null, null, 8, 0, 10).content()).isEmpty();
        assertThat(estoque.movimentacoes(admin, lote, null, null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(estoque.saldos(admin, produtoEscapado.id(), 0, 10).content()).hasSize(1);
        assertThat(estoque.baixos(admin, 7).content()).extracting(e -> e.produtoId()).contains(produtoEscapado.id());

        var perecivel = produtos.criar(admin, new ProdutoDto.Criar("QUERY-PERISHABLE-" + UUID.randomUUID(),
                "Produto alertas validade", null, null, new BigDecimal("2.00"), true));
        produtoIds.add(perecivel.id());
        UUID vencido = entrada(perecivel.id(), "QUERY-EXP-" + UUID.randomUUID(), BigDecimal.ONE, 2,
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 5, 9));
        UUID venceBreve = entrada(perecivel.id(), "QUERY-SOON-" + UUID.randomUUID(), BigDecimal.ONE, 2,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 17));
        assertThat(estoque.alertas(admin, true).content()).extracting(EstoqueDto.LoteView::id).contains(vencido)
                .doesNotContain(venceBreve);
        assertThat(estoque.alertas(admin, false).content()).extracting(EstoqueDto.LoteView::id).contains(venceBreve)
                .doesNotContain(vencido);

        UUID vendaId = criarVenda(cliente1.id(), produtoEscapado.id(), 1, "query-sale");
        var vendedorView = usuarioService.criar(admin, new UsuariosDto.Criar("Vendedor de consulta",
                "query-vendedor-" + UUID.randomUUID() + "@example.invalid", "senha-sintetica-segura-123",
                Perfil.VENDEDOR));
        usuarioIds.add(vendedorView.id());
        var vendedor = new Operador(vendedorView.id(), admin.empresaId(), Perfil.VENDEDOR);
        var vendaDoVendedor = vendas.criar(vendedor, "query-vendedor-sale-" + UUID.randomUUID(),
                venda(cliente1.id(), produtoEscapado.id(), 1)).valor().id();
        vendaIds.add(vendaDoVendedor);
        LocalDate dataVenda = LocalDate.of(2026, 5, 10);
        var adminVendas = vendas.listar(admin, dataVenda, dataVenda, Canal.VENDA_DIRETA, StatusVenda.CONFIRMADA,
                cliente1.id(), 0, 10);
        assertThat(adminVendas.content()).extracting(VendaDto.Lista::id).contains(vendaId, vendaDoVendedor);
        assertThat(adminVendas.totalElements()).isEqualTo(2);
        assertThat(vendas.listar(vendedor, dataVenda, dataVenda, Canal.VENDA_DIRETA, StatusVenda.CONFIRMADA,
                cliente1.id(), 0, 10).content()).extracting(VendaDto.Lista::id).containsExactly(vendaDoVendedor);
        assertThat(vendas.listar(admin, dataVenda, dataVenda, Canal.VENDA_DIRETA, StatusVenda.CONFIRMADA,
                cliente1.id(), 0, 1).content()).hasSize(1);
        assertThat(produtos.listar(admin, "%", true, 0, 10).content()).extracting(ProdutoDto.View::id)
                .contains(produtoEscapado.id());
        assertThat(produtos.listar(admin, "_", true, 0, 10).content()).extracting(ProdutoDto.View::id)
                .contains(produtoEscapado.id());
        assertThat(clientes.listar(admin, "%", true, 0, 10).content()).extracting(ClienteDto.View::id)
                .contains(cliente1.id());
        assertThat(clientes.listar(admin, "_", true, 0, 10).content()).extracting(ClienteDto.View::id)
                .contains(cliente1.id());
        var vazio = vendas.listar(admin, null, null, null, null, cliente2.id(), 0, 10);
        assertThat(vazio.content()).isEmpty();
        assertThat(vazio.totalElements()).isZero();
        assertThat(vendas.consultar(admin, vendaId).financeiro().pagamentos()).isEmpty();
    }

    @Test
    void indicadoresReconciliaVendasRecebimentosCancelamentosEstornosESnapshots() {
        LocalDate dataVenda = LocalDate.of(2026, 5, 10);
        Instant inicioVenda = dataVenda.atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
        UUID produto = criarProduto("FIN-AGG", new BigDecimal("20.00"));
        UUID cliente = criarCliente("Cliente agregação");
        UUID lote = entrada(produto, "FIN-AGG-LOTE", new BigDecimal("5.00"), 12, null, null);
        UUID vendaParcial = criarVenda(cliente, produto, 2, "fin-parcial"); // R$ 40; custo snapshot R$ 10
        vendaIds.add(vendaParcial);
        setClock(Instant.parse("2026-05-11T15:00:00.000000Z"));
        vendas.receber(admin, vendaParcial, "fin-a-15", pagamento("15.00"));
        UUID vendaCancelada = criarVenda(cliente, produto, 1, "fin-cancelada");
        vendaIds.add(vendaCancelada);
        vendas.cancelar(admin, vendaCancelada, "cancelada antes de receber");
        setClock(Instant.parse("2026-05-10T18:00:00.000000Z"));
        UUID vendaPaga = criarVenda(cliente, produto, 1, "fin-paga");
        UUID pagamentoEstornado = vendas.receber(admin, vendaPaga, "fin-estorno-original", pagamento("20.00"))
                .valor().id();
        vendas.estornar(admin, vendaPaga, pagamentoEstornado, "estorno de teste sintético");

        setClock(Instant.parse("2026-05-10T23:00:00.000000Z"));
        UUID vendaPagaMesmaData = criarVenda(cliente, produto, 1, "fin-paga-mesma-data");
        vendas.receber(admin, vendaPagaMesmaData, "fin-pagamento-mesma-data", pagamento("20.00"));
        UUID vendaSemRecebimento = criarVenda(cliente, produto, 1, "fin-sem-recebimento");
        var inicioDia = dataVenda.atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
        var fimDia = dataVenda.plusDays(1).atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
        var indicadores = vendas.indicadores(admin, inicioDia, fimDia);
        assertThat(indicadores.faturamento()).isEqualByComparingTo("100.00");
        assertThat(indicadores.custoHistorico()).isEqualByComparingTo("25.00");
        assertThat(indicadores.lucroBruto()).isEqualByComparingTo("75.00");
        assertThat(indicadores.recebimentos()).isEqualByComparingTo("20.00");
        assertThat(indicadores.saldoAReceber()).isEqualByComparingTo("65.00");

        var linhas = vendas.listar(admin, dataVenda, dataVenda, null, StatusVenda.CONFIRMADA, null, 0, 20);
        var parcial = linhas.content().stream().filter(v -> v.id().equals(vendaParcial)).findFirst().orElseThrow();
        assertThat(parcial.totalPago()).isEqualByComparingTo("15.00");
        assertThat(parcial.saldoAReceber()).isEqualByComparingTo("25.00");
        assertThat(parcial.statusFinanceiro().name()).isEqualTo("PARCIAL");
        var detalhe = vendas.consultar(admin, vendaParcial);
        assertThat(detalhe.itens().getFirst().custoUnitarioSnapshot()).isEqualByComparingTo("5.00");
        assertThat(detalhe.financeiro().pagamentos()).hasSize(1);
        assertThat(detalhe.financeiro().totalPago()).isEqualByComparingTo("15.00");
        assertThat(vendas.consultar(admin, vendaPaga).financeiro().pagamentos()).extracting(PagamentoDto.View::status)
                .containsExactly(StatusPagamento.ESTORNADO);
        assertThat(vendaPagaMesmaData).isNotEqualTo(vendaPaga);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(7);
        assertThat(jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque where lote_id = ?",
                Integer.class, lote)).isEqualTo(7);
        assertThat(dashboard.consultar(admin, dataVenda, dataVenda).indicadores().faturamento())
                .isEqualByComparingTo("100.00");
        assertThat(linhas.content()).filteredOn(v -> v.id().equals(vendaSemRecebimento)).singleElement()
                .satisfies(v -> {
                    assertThat(v.totalPago()).isEqualByComparingTo("0.00");
                    assertThat(v.saldoAReceber()).isEqualByComparingTo("20.00");
                    assertThat(v.statusFinanceiro().name()).isEqualTo("PENDENTE");
                });

        produtos.editar(admin, produto, new ProdutoDto.Editar(null, null, null, null,
                new BigDecimal("99.00"), null, null));
        entrada(produto, "FIN-AGG-NOVO-CUSTO", new BigDecimal("11.00"), 1, null, null);
        var snapshotAntigo = vendas.consultar(admin, vendaParcial).itens().getFirst();
        assertThat(snapshotAntigo.valorUnitario()).isEqualByComparingTo("20.00");
        assertThat(snapshotAntigo.custoUnitarioSnapshot()).isEqualByComparingTo("5.00");
        assertThat(vendas.indicadores(admin, inicioDia, fimDia).faturamento()).isEqualByComparingTo("100.00");
    }

    @Test
    void limitesMonetariosDatasEInstantesFazemRoundTripSemArredondamentoSilencioso() {
        UUID produto = criarProduto("ROUNDTRIP", new BigDecimal("99999999999999999.99"));
        UUID cliente = criarCliente("Cliente roundtrip");
        UUID lote = entrada(produto, "ROUNDTRIP-LOTE", new BigDecimal("99999999999999999.99"), 1,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 12, 1));
        UUID venda = criarVenda(cliente, produto, 1, "roundtrip-max");
        assertThat(jdbc.queryForObject("select valor_total from venda where id = ?", BigDecimal.class, venda))
                .isEqualByComparingTo("99999999999999999.99");
        assertThat(jdbc.queryForObject("select custo_unitario from lote where id = ?", BigDecimal.class, lote))
                .isEqualByComparingTo("99999999999999999.99");
        Timestamp criado = jdbc.queryForObject("select data_venda from venda where id = ?", Timestamp.class, venda);
        Instant esperado = Instant.parse("2026-05-10T15:30:00.123456Z");
        assertThat(criado.toInstant()).isEqualTo(esperado);
        assertThat(jdbc.queryForObject("select validade from lote where id = ?", LocalDate.class, lote))
                .isEqualTo(LocalDate.of(2026, 12, 1));
        assertThatThrownBy(() -> produtos.editar(admin, produto,
                new ProdutoDto.Editar(null, null, null, null, new BigDecimal("1.001"), null, null)))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> produtos.criar(admin, new ProdutoDto.Criar("OVERFLOW", "Overflow", null, null,
                new BigDecimal("100000000000000000.00"), false))).isInstanceOf(RegraException.class);
        assertThat(jdbc.queryForObject("select preco_venda from produto where id = ?", BigDecimal.class, produto))
                .isEqualByComparingTo("99999999999999999.99");

        UUID produtoOverflow = criarProduto("OVERFLOW-SALE", new BigDecimal("99999999999999999.99"));
        UUID loteOverflow = entrada(produtoOverflow, "OVERFLOW-SALE-LOTE", new BigDecimal("0.01"), 2,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 12, 1));
        String chaveOverflow = "overflow-sale-" + UUID.randomUUID();
        assertThatThrownBy(() -> vendas.criar(admin, chaveOverflow, venda(cliente, produtoOverflow, 2)))
                .isInstanceOf(RegraException.class);
        assertThat(saldo(loteOverflow)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from venda where chave_idempotencia = ?", Long.class,
                chaveOverflow)).isZero();
    }

    private UUID criarProduto(String sku, BigDecimal preco) {
        var criado = produtos.criar(admin,
                new ProdutoDto.Criar(sku + "-" + UUID.randomUUID().toString().substring(0, 8), sku, null, null, preco,
                        false));
        produtoIds.add(criado.id());
        return criado.id();
    }

    private UUID criarCliente(String nome) {
        var criado = clientes.criar(admin, new ClienteDto.Criar(nome + " " + UUID.randomUUID(), null, null,
                TipoCliente.OUTRO));
        clienteIds.add(criado.id());
        return criado.id();
    }

    private UUID entrada(UUID produto, String codigo, BigDecimal custo, int quantidade, LocalDate fabricacao,
            LocalDate validade) {
        var lote = estoque.entrada(admin, new EstoqueDto.Entrada(produto, codigo, fabricacao, validade, custo,
                quantidade));
        loteIds.add(lote.id());
        return lote.id();
    }

    private UUID criarVenda(UUID cliente, UUID produto, int quantidade, String chave) {
        var resultado = vendas.criar(admin, chave + "-" + UUID.randomUUID(), venda(cliente, produto, quantidade));
        vendaIds.add(resultado.valor().id());
        return resultado.valor().id();
    }

    private UUID criarVendaComPagamento(UUID cliente, UUID produto, String chave) {
        var resultado = vendas.criar(admin, chave + "-" + UUID.randomUUID(),
                new VendaDto.Criar(cliente, Canal.VENDA_DIRETA, List.of(new VendaDto.Item(produto, 1, preco(produto))),
                        pagamento("20.00")));
        vendaIds.add(resultado.valor().id());
        return resultado.valor().id();
    }

    private VendaDto.Criar venda(UUID cliente, UUID produto, int quantidade) {
        return new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(produto, quantidade, preco(produto))), null);
    }

    private VendaDto.Criar vendaDoisProdutos(UUID cliente, UUID produtoA, UUID produtoB) {
        return new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(produtoA, 1, preco(produtoA)), new VendaDto.Item(produtoB, 1, preco(produtoB))), null);
    }

    private BigDecimal preco(UUID produto) {
        return jdbc.queryForObject("select preco_venda from produto where empresa_id = ? and id = ?",
                BigDecimal.class, admin.empresaId(), produto);
    }

    private static PagamentoDto.Criar pagamento(String valor) {
        return new PagamentoDto.Criar(Forma.PIX, new BigDecimal(valor));
    }

    private int saldo(UUID lote) {
        return jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote);
    }

    private int ledger(UUID lote) {
        return jdbc.queryForObject("select coalesce(sum(delta_quantidade), 0) from mov_estoque where lote_id = ?",
                Integer.class, lote);
    }

    private String criarTrigger(String prefixo, String evento, String corpo) {
        String sufixo = UUID.randomUUID().toString().replace("-", "");
        String function = prefixo + "fn_" + sufixo;
        String trigger = prefixo + "tr_" + sufixo;
        jdbc.execute("create function " + function + "() returns trigger language plpgsql as $$ begin " + corpo
                + "; end $$");
        String tabela = evento.substring(evento.lastIndexOf(' ') + 1);
        jdbc.execute("create trigger " + trigger + " " + evento + " for each row execute function " + function + "()");
        return trigger + ":" + function + ":" + tabela;
    }

    private void removerTrigger(String descriptor) {
        String[] partes = descriptor.split(":");
        removerObjeto("trigger", partes[0], partes[2]);
        removerObjeto("function", partes[1], null);
    }

    private void criarSequenciaMovimento(String sequence, String function, String trigger, UUID loteQueFalha) {
        jdbc.execute("create sequence " + sequence + " start 1");
        jdbc.execute("create function " + function + "() returns trigger language plpgsql as $$ begin "
                + "if NEW.tipo = 'SAIDA' then if nextval('" + sequence + "') = 2 and NEW.lote_id = '" + loteQueFalha
                + "'::uuid then raise exception 'synthetic second stock movement failure'; end if; end if; return NEW; end $$");
        jdbc.execute("create trigger " + trigger + " before insert on mov_estoque for each row execute function "
                + function + "()");
    }

    private void removerObjeto(String tipo, String nome, String tabela) {
        if ("trigger".equals(tipo)) {
            jdbc.execute("drop trigger if exists " + nome + " on " + tabela);
        } else if ("function".equals(tipo)) {
            jdbc.execute("drop function if exists " + nome + "()");
        } else if ("sequence".equals(tipo)) {
            jdbc.execute("drop sequence if exists " + nome);
        }
    }

    private void setClock(Instant instant) {
        ((MutableClock) clock).set(instant);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static final class MutableClock extends Clock {

        private final AtomicReference<Instant> now = new AtomicReference<>(Instant.now());

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }

        void set(Instant instant) {
            now.set(instant);
        }
    }
}
