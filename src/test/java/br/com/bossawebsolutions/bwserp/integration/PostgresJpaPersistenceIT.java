package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.MovEstoqueRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.LoteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class PostgresJpaPersistenceIT extends PostgresIntegrationTestSupport {

    private final JdbcTemplate jdbc;
    private final ClienteRepository clientes;
    private final ProdutoRepository produtos;
    private final VendaRepository vendas;
    private final MovEstoqueRepository movimentos;
    private final PagamentoRepository pagamentos;
    private final LoteRepository lotes;
    private final UsuarioRepository usuarios;
    private final ClienteService clienteService;
    private final ProdutoService produtoService;
    private final EstoqueService estoqueService;
    private final VendaService vendaService;
    private final EntityManager entityManager;
    private final TransactionTemplate tx;
    private final JsonMapper json;

    @Autowired
    PostgresJpaPersistenceIT(JdbcTemplate jdbc, ClienteRepository clientes, ProdutoRepository produtos,
            VendaRepository vendas, MovEstoqueRepository movimentos, PagamentoRepository pagamentos,
            LoteRepository lotes, UsuarioRepository usuarios,
            ClienteService clienteService, ProdutoService produtoService, EstoqueService estoqueService,
            VendaService vendaService, EntityManager entityManager, PlatformTransactionManager tm, JsonMapper json) {
        this.jdbc = jdbc;
        this.clientes = clientes;
        this.produtos = produtos;
        this.vendas = vendas;
        this.movimentos = movimentos;
        this.pagamentos = pagamentos;
        this.lotes = lotes;
        this.usuarios = usuarios;
        this.clienteService = clienteService;
        this.produtoService = produtoService;
        this.estoqueService = estoqueService;
        this.vendaService = vendaService;
        this.entityManager = entityManager;
        this.tx = new TransactionTemplate(tm);
        this.json = json;
    }

    @Test
    void callbacksPersistableAuditoriaDirtyCheckingEAtualizacaoSemMudanca() throws Exception {
        UUID autor = adminId();
        Cliente cliente = new Cliente(ID_INICIAL, "Cliente JPA", "DOC-JPA", "11999999999", TipoCliente.MERCADO, autor);
        UUID id = cliente.getId();
        assertThat(cliente.isNew()).isTrue();
        tx.executeWithoutResult(status -> {
            clientes.saveAndFlush(cliente);
            assertThat(cliente.isNew()).isFalse();
        });
        var criado = jdbc.queryForMap("select created_at, updated_at, created_by, updated_by from cliente where id = ?", id);
        assertThat(criado.get("created_by")).isEqualTo(autor);

        tx.executeWithoutResult(status -> {
            Cliente carregado = clientes.findById(id).orElseThrow();
            assertThat(carregado.isNew()).isFalse();
            assertThat(entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(carregado))
                    .isEqualTo(id);
            carregado.atualizar(0, "Cliente JPA atualizado", null, null, null, null, autor);
            entityManager.flush();
        });
        assertThat(clientes.findById(id)).get().extracting(Cliente::getNome).isEqualTo("Cliente JPA atualizado");
        assertThat(jdbc.queryForObject("select version from cliente where id = ?", Long.class, id)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select updated_at > created_at from cliente where id = ?", Boolean.class, id))
                .isTrue();
        assertThat(jdbc.queryForObject("select created_by = updated_by from cliente where id = ?", Boolean.class, id))
                .isTrue();

        ClienteDto.View semAlteracao = clienteService.editar(new Operador(autor, ID_INICIAL, Perfil.ADMIN), id,
                new ClienteDto.Editar(null, null, null, null, null, 1L));
        assertThat(semAlteracao.version()).isEqualTo(1L);
    }

    @Test
    void rollbackDeDirtyCheckingNaoPersisteEmContextoNovo() {
        UUID autor = adminId();
        var view = clienteService.criar(new Operador(autor, ID_INICIAL, Perfil.ADMIN),
                new ClienteDto.Criar("Cliente rollback", null, null, TipoCliente.PF));
        UUID id = view.id();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            Cliente managed = clientes.findById(id).orElseThrow();
            managed.atualizar(managed.getVersion(), "Nome não confirmado", null, null, null, null, autor);
            entityManager.flush();
            throw new IllegalStateException("rollback sintético");
        })).isInstanceOf(IllegalStateException.class);
        entityManager.clear();
        assertThat(clientes.findById(id)).get().extracting(Cliente::getNome).isEqualTo("Cliente rollback");
        assertThat(jdbc.queryForObject("select version from cliente where id = ?", Long.class, id)).isEqualTo(0L);
    }

    @Test
    void vendaHidrataSnapshotsAssociaçõesEnumsESerializaComOsivDesligado() throws Exception {
        Operador admin = new Operador(adminId(), ID_INICIAL, Perfil.ADMIN);
        var produto = produtoService.criar(admin, new ProdutoDto.Criar("JPA-SNAPSHOT", "Produto snapshot", null, 100,
                new BigDecimal("8.75"), true));
        LocalDate hoje = LocalDate.now();
        LocalDate validade = hoje.plusDays(20);
        estoqueService.entrada(admin, new EstoqueDto.Entrada(produto.id(), "LOTE-JPA-01", hoje.minusDays(2),
                validade, new BigDecimal("4.25"), 10));
        var cliente = clienteService.criar(admin,
                new ClienteDto.Criar("Cliente venda", null, null, TipoCliente.RESTAURANTE));
        var resultado = vendaService.criar(admin, "it-venda-" + UUID.randomUUID(), new VendaDto.Criar(cliente.id(),
                Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(produto.id(), 2, new BigDecimal("8.75"))),
                new PagamentoDto.Criar(Forma.PIX, new BigDecimal("17.50"))));
        UUID vendaId = resultado.valor().id();
        UUID itemId = tx.execute(status -> {
            entityManager.clear();
            assertThat(usuarios.findById(admin.id())).isPresent();
            assertThat(clientes.findById(cliente.id())).isPresent();
            Produto proxy = entityManager.getReference(Produto.class, produto.id());
            assertThat(entityManager.getEntityManagerFactory().getPersistenceUnitUtil().isLoaded(proxy)).isFalse();
            assertThat(proxy.getId()).isEqualTo(produto.id());
            assertThat(proxy.getNome()).isEqualTo("Produto snapshot");
            assertThat(entityManager.getEntityManagerFactory().getPersistenceUnitUtil().isLoaded(proxy)).isTrue();
            assertThat(produtos.findById(produto.id())).isPresent();
            var venda = vendas.findById(vendaId).orElseThrow();
            assertThat(venda.getCanal()).isEqualTo(Canal.VENDA_DIRETA);
            assertThat(venda.getValorTotal()).isEqualByComparingTo("17.50");
            assertThat(venda.getItens()).hasSize(1);
            var item = venda.getItens().getFirst();
            assertThat(item.getValorUnitario()).isEqualByComparingTo("8.75");
            assertThat(item.getCustoUnitarioSnapshot()).isEqualByComparingTo("4.25");
            assertThat(item.getProdutoId()).isEqualTo(produto.id());
            assertThat(item.getLoteId()).isNotNull();
            var loteHidratado = lotes.findById(item.getLoteId()).orElseThrow();
            assertThat(loteHidratado.getValidade()).isEqualTo(validade);
            assertThat(loteHidratado.getCustoUnitario()).isEqualByComparingTo("4.25");
            return item.getId();
        });
        assertThat(movimentos.findAll().stream().filter(m -> itemId.equals(m.getItemVendaId())))
                .singleElement().satisfies(m -> assertThat(m.getTipo()).isEqualTo(Movimento.SAIDA));
        var dto = vendaService.consultar(admin, vendaId);
        assertThat(json.writeValueAsString(dto)).contains("\"VENDA_DIRETA\"", "\"custoUnitarioSnapshot\":4.25");
        List<Pagamento> pagamentosHidratados = tx.execute(status -> {
            entityManager.clear();
            return pagamentos.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(ID_INICIAL, vendaId);
        });
        assertThat(pagamentosHidratados).singleElement().satisfies(p -> {
            assertThat(p.getForma()).isEqualTo(Forma.PIX);
            assertThat(p.getValor()).isEqualByComparingTo("17.50");
            assertThat(p.getStatus()).isEqualTo(StatusPagamento.RECEBIDO);
            assertThat(p.getRecebidoEm()).isNotNull();
        });
    }

    @Test
    void cancelarVendaPreservaVendaItemETrilhaDeMovimentacao() {
        Operador admin = new Operador(adminId(), ID_INICIAL, Perfil.ADMIN);
        var produto = produtoService.criar(admin, new ProdutoDto.Criar("JPA-CANCEL", "Produto cancelamento", null, 1,
                new BigDecimal("5.00"), false));
        var lote = estoqueService.entrada(admin, new EstoqueDto.Entrada(produto.id(), "LOTE-CANCEL", null, null,
                new BigDecimal("2.00"), 3));
        var cliente = clienteService.criar(admin,
                new ClienteDto.Criar("Cliente cancelamento", null, null, TipoCliente.PF));
        var venda = vendaService.criar(admin, "it-cancela-" + UUID.randomUUID(), new VendaDto.Criar(cliente.id(),
                Canal.VENDA_DIRETA, List.of(new VendaDto.Item(produto.id(), 1, produto.precoVenda())), null)).valor();
        UUID vendaId = venda.id();
        UUID itemId = venda.itens().getFirst().id();
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote.id()))
                .isEqualTo(2);
        vendaService.cancelar(admin, vendaId, "cancelamento sintético");

        entityManager.clear();
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote.id()))
                .isEqualTo(3);
        assertThat(vendas.findById(vendaId)).isPresent();
        assertThat(jdbc.queryForObject("select count(*) from item_venda where id = ? and venda_id = ?", Integer.class,
                itemId, vendaId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from mov_estoque where item_venda_id = ?", Integer.class, itemId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select status from venda where id = ?", String.class, vendaId))
                .isEqualTo("CANCELADA");
    }

    private UUID adminId() {
        return jdbc.queryForObject("select id from usuario where email = ? and ativo = true", UUID.class, adminEmail());
    }
}
