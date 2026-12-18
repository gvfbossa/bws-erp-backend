package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.mapper.ClienteMapper;
import br.com.bossawebsolutions.bwserp.application.mapper.ProdutoMapper;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.LoteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.MovEstoqueRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

/**
 * Integra serviços reais; apenas repositories e gerenciador transacional são mocks.
 * Não simula nem valida persistência, rollback ou concorrência de um banco.
 */
class FluxoIsoladoTest {

    @Test
    void fefoRecebimentoEstornoCancelamentoEPrecoHistorico() {
        var clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);
        var admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);
        var vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);
        var usuarioRepo = mock(UsuarioRepository.class);
        var operador = EntidadesFixture.usuario(Perfil.VENDEDOR);
        EntidadesFixture.identificar(operador, vendedor.id());
        var administrador = EntidadesFixture.usuario(Perfil.VENDEDOR);
        EntidadesFixture.identificar(administrador, admin.id());
        administrador.atualizar(null, Perfil.ADMIN, null, null);
        when(usuarioRepo.bloquear(vendedor.id(), ID_INICIAL)).thenReturn(Optional.of(operador));
        when(usuarioRepo.bloquear(admin.id(), ID_INICIAL)).thenReturn(Optional.of(administrador));
        var usuarios = new UsuarioService(usuarioRepo, mock(PasswordEncoder.class),
                Mappers.getMapper(UsuarioMapper.class),
                mock(SessaoRepository.class), clock);
        var produtoRepo = mock(ProdutoRepository.class);
        var produto = EntidadesFixture.produto(true);
        when(produtoRepo.bloquear(produto.getId(), ID_INICIAL)).thenReturn(Optional.of(produto));
        var clienteRepo = mock(ClienteRepository.class);
        var clientes = new ClienteService(clienteRepo, Mappers.getMapper(ClienteMapper.class));
        var cliente = EntidadesFixture.cliente();
        when(clienteRepo.findByIdAndEmpresaId(cliente.getId(), ID_INICIAL)).thenReturn(Optional.of(cliente));
        var loteRepo = mock(LoteRepository.class);
        var movimentoRepo = mock(MovEstoqueRepository.class);
        var estoque = new EstoqueService(loteRepo, movimentoRepo, produtoRepo, clock);
        var produtos = new ProdutoService(produtoRepo, Mappers.getMapper(ProdutoMapper.class), estoque, usuarios,
                JsonMapper.builder().build());
        var a = new Lote(produto, "A", null, LocalDate.of(2026, 11, 28), new BigDecimal("2.00"), admin.id());
        var b = new Lote(produto, "B", null, LocalDate.of(2026, 12, 1), new BigDecimal("3.00"), admin.id());
        when(loteRepo.bloquearProduto(produto.getId(), ID_INICIAL)).thenReturn(List.of(b, a));
        for (var l : List.of(a, b)) {
            when(loteRepo.bloquear(l.getId(), ID_INICIAL)).thenReturn(Optional.of(l));
            when(loteRepo.produtoId(l.getId(), ID_INICIAL)).thenReturn(Optional.of(produto.getId()));
        }
        estoque.entrada(admin, new Entrada(produto.getId(), "A", null, a.getValidade(), a.getCustoUnitario(), 10));
        estoque.entrada(admin, new Entrada(produto.getId(), "B", null, b.getValidade(), b.getCustoUnitario(), 90));
        var pagamentoRepo = mock(PagamentoRepository.class);
        var recebidos = new ArrayList<Pagamento>();
        when(pagamentoRepo.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(eq(ID_INICIAL), any())).thenAnswer(i -> recebidos);
        when(pagamentoRepo.totaisRecebidos(eq(ID_INICIAL), anyCollection()))
                .thenAnswer(i -> List.of(new TotalRecebidoProjection(i.<Collection<UUID>>getArgument(1).iterator()
                .next(), recebidos.stream().filter(p -> p.getStatus() == StatusPagamento.RECEBIDO)
                .map(p -> p.getValor()).reduce(Valores.ZERO, BigDecimal::add))));
        when(pagamentoRepo.saveAndFlush(any())).thenAnswer(i -> {
            Pagamento p = i.getArgument(0);
            recebidos.add(p);
            return p;
        });
        var financeiro = new RecebimentosService(pagamentoRepo, clock);
        var vendaRepo = mock(VendaRepository.class);
        var salvas = new ArrayList<Venda>();
        when(vendaRepo.saveAndFlush(any())).thenAnswer(i -> {
            Venda v = i.getArgument(0);
            salvas.add(v);
            return v;
        });
        var tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        var vendas = new VendaService(vendaRepo, usuarios, clientes, estoque, financeiro, clock, tm);
        var d = new VendaDto.Criar(cliente.getId(), Canal.VENDA_DIRETA, List.of(new VendaDto.Item(produto.getId(), 20,
                produto.getPrecoVenda())), new PagamentoDto.Criar(Forma.PIX, new BigDecimal("50.00")));
        var view = vendas.criar(vendedor, "venda-sintetica", d).valor();
        assertThat(view.valorTotal()).isEqualByComparingTo("120.00");
        assertThat(view.financeiro().saldoAReceber()).isEqualByComparingTo("70.00");
        assertThat(view.itens()).hasSize(2);
        assertThat(view.itens().stream().map(i -> i.custoUnitarioSnapshot()
                .multiply(BigDecimal.valueOf(i.quantidade()))).reduce(Valores.ZERO, BigDecimal::add))
                .isEqualByComparingTo("50.00");
        assertThat(a.getSaldoAtual() + b.getSaldoAtual()).isEqualTo(80);
        estoque.ajustar(admin, new Ajuste(b.getId(), -2, "Perda sintética", Movimento.PERDA));
        assertThat(a.getSaldoAtual() + b.getSaldoAtual()).isEqualTo(78);
        produtos.editar(admin, produto.getId(), new ProdutoDto.Editar(null, null, null, null, new BigDecimal("9.00"),
                null, null));
        var v = salvas.getFirst();
        when(vendaRepo.findByIdAndEmpresaId(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        when(vendaRepo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        assertThat(vendas.consultar(vendedor, v.getId()).valorTotal()).isEqualByComparingTo("120.00");
        assertThat(vendas.consultar(vendedor, v.getId()).itens()).allSatisfy(i -> assertThat(i.valorUnitario())
                .isEqualByComparingTo("6.00"));
        var p = recebidos.getFirst();
        when(pagamentoRepo.findByIdAndEmpresaId(p.getId(), ID_INICIAL)).thenReturn(Optional.of(p));
        vendas.estornar(admin, v.getId(), p.getId(), "Correção sintética");
        assertThat(vendas.cancelar(admin, v.getId(), "Cancelamento sintético").financeiro().saldoAReceber())
                .isEqualByComparingTo("0.00");
        vendas.cancelar(admin, v.getId(), "Repetição sintética");
        assertThat(a.getSaldoAtual() + b.getSaldoAtual()).isEqualTo(98);
        assertThat(recebidos).hasSize(1);
        assertThat(p.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        verify(movimentoRepo, times(7)).save(any());
    }
}
