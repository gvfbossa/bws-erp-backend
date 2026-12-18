package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Devolucao;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Pedido;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Saldo;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.LoteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.MovEstoqueRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.SaldoProjection;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class EstoqueServiceTest {

    LoteRepository lotes = mock(LoteRepository.class);

    MovEstoqueRepository movimentos = mock(MovEstoqueRepository.class);

    ProdutoRepository produtos = mock(ProdutoRepository.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneOffset.UTC);

    EstoqueService service = new EstoqueService(lotes, movimentos, produtos, clock);

    Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    Produto p;

    @BeforeEach
    void setup() {
        p = EntidadesFixture.produto(true);
        when(produtos.bloquear(p.getId(), admin.empresaId())).thenReturn(Optional.of(p));
        when(lotes.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    Lote lote(int saldo, LocalDate validade, String custo) {
        var l = new Lote(p, "LOTE-SINTETICO", null, validade, new BigDecimal(custo), admin.id());
        l.movimentar(saldo, admin.id());
        return l;
    }

    @Test
    void fefoDivideLotesPreservaSnapshotsEPulaVencido() {
        var vencido = lote(100, LocalDate.of(2026, 11, 25), "1.00");
        var primeiro = lote(8, LocalDate.of(2026, 11, 26), "2.00");
        var segundo = lote(10, LocalDate.of(2026, 11, 28), "3.00");
        var semValidade = lote(20, null, "4.00");
        when(lotes.bloquearProduto(p.getId(), ID_INICIAL)).thenReturn(List.of(semValidade, segundo, vencido, primeiro));
        when(lotes.bloquear(primeiro.getId(), ID_INICIAL)).thenReturn(Optional.of(primeiro));
        when(lotes.bloquear(segundo.getId(), ID_INICIAL)).thenReturn(Optional.of(segundo));
        var alocados = service.alocar(admin, Map.of(p.getId(), new Pedido(12, p.getPrecoVenda())));
        service.baixar(admin, alocados);
        assertThat(service.hoje()).isEqualTo(LocalDate.of(2026, 11, 26));
        assertThat(alocados).hasSize(2);
        assertThat(alocados.get(0).loteId()).isEqualTo(primeiro.getId());
        assertThat(alocados.get(0).quantidade()).isEqualTo(8);
        assertThat(alocados.get(0).custoUnitario()).isEqualByComparingTo("2.00");
        assertThat(alocados.get(1).quantidade()).isEqualTo(4);
        assertThat(primeiro.getSaldoAtual()).isZero();
        assertThat(segundo.getSaldoAtual()).isEqualTo(6);
        assertThat(vencido.getSaldoAtual()).isEqualTo(100);
        assertThat(semValidade.getSaldoAtual()).isEqualTo(20);
    }

    @Test
    void faltaEstoqueNaoAplicaPlano() {
        var l = lote(10, null, "1.00");
        when(lotes.bloquearProduto(p.getId(), ID_INICIAL)).thenReturn(List.of(l));
        assertThatThrownBy(() -> service.alocar(admin, Map.of(p.getId(), new Pedido(11, p.getPrecoVenda()))))
                .isInstanceOf(RegraException.class);
        assertThat(l.getSaldoAtual()).isEqualTo(10);
        verifyNoInteractions(movimentos);
    }

    @Test
    void desempataFefoPorId() {
        var a = lote(3, null, "1.00");
        var b = lote(3, null, "1.00");
        EntidadesFixture.identificar(a, new UUID(0, 1));
        EntidadesFixture.identificar(b, new UUID(0, 2));
        when(lotes.bloquearProduto(p.getId(), ID_INICIAL)).thenReturn(List.of(b, a));
        assertThat(service.alocar(admin, Map.of(p.getId(), new Pedido(1, p.getPrecoVenda()))).getFirst().loteId())
                .isEqualTo(a.getId());
    }

    @Test
    void entradaVendaPerdaECancelamentoPreservamSaldo() {
        var l = lote(0, LocalDate.of(2026, 12, 1), "2.00");
        when(lotes.bloquearProduto(p.getId(), ID_INICIAL)).thenReturn(List.of(l));
        when(lotes.produtoId(l.getId(), ID_INICIAL)).thenReturn(Optional.of(p.getId()));
        when(lotes.bloquear(l.getId(), ID_INICIAL)).thenReturn(Optional.of(l));
        service.entrada(admin, new Entrada(p.getId(), l.getCodigo(), null, l.getValidade(), l.getCustoUnitario(), 100));
        var venda = service.alocar(admin, Map.of(p.getId(), new Pedido(20, p.getPrecoVenda())));
        service.baixar(admin, venda);
        service.ajustar(admin, new Ajuste(l.getId(), -2, "Perda sintética", Movimento.PERDA));
        assertThat(l.getSaldoAtual()).isEqualTo(78);
        service.devolver(admin, List.of(new Devolucao(venda.getFirst().itemId(), l.getId(), 20)),
                "Cancelamento sintético");
        assertThat(l.getSaldoAtual()).isEqualTo(98);
        verify(movimentos, times(4)).save(any());
    }

    @Test
    void rejeitaPerecivelSemValidadeEEntradaDivergente() {
        assertThatThrownBy(() -> service.entrada(admin, new Entrada(p.getId(), "NOVO", null, null,
                new BigDecimal("1.00"), 1))).isInstanceOf(RegraException.class);
        var l = lote(2, LocalDate.of(2026, 12, 1), "2.00");
        when(lotes.bloquearProduto(p.getId(), ID_INICIAL)).thenReturn(List.of(l));
        assertThatThrownBy(() -> service.entrada(admin, new Entrada(p.getId(), l.getCodigo(), null, l.getValidade(),
                new BigDecimal("3.00"), 1))).isInstanceOf(RegraException.class);
        assertThat(l.getSaldoAtual()).isEqualTo(2);
    }

    @Test
    void rejeitaInativoSaldoNegativoEPerdaPositiva() {
        p.atualizar(null, null, null, null, null, null, false, admin.id());
        assertThatThrownBy(() -> service.alocar(admin, Map.of(p.getId(), new Pedido(1, p.getPrecoVenda()))))
                .isInstanceOf(RegraException.class);
        var l = lote(1, null, "1.00");
        assertThatThrownBy(() -> l.movimentar(-2, admin.id())).isInstanceOf(RegraException.class);
        assertThat(l.getSaldoAtual()).isEqualTo(1);
        assertThatThrownBy(() -> service.ajustar(admin, new Ajuste(l.getId(), 2, "Motivo", Movimento.PERDA)))
                .isInstanceOf(RegraException.class);
    }

    @Test
    void vendedorNaoAlteraEstoque() {
        assertThatThrownBy(() -> service.entrada(new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR), null))
                .isInstanceOf(RegraException.class);
        verifyNoInteractions(lotes, produtos, movimentos);
    }

    @Test
    void converteProjecaoSemPerderSaldoOuPaginacao() {
        var projection = new SaldoProjection(p.getId(), "Produto sintético", 12L, 5L);
        var page = PageRequest.of(1, 20);
        when(lotes.saldos(eq(ID_INICIAL), eq(p.getId()), eq(service.hoje()), any())).thenReturn(new PageImpl<>(List.of(projection),
                page, 41));
        var resultado = service.saldos(admin, p.getId(), 1, 20);
        assertThat(resultado.totalElements()).isEqualTo(41);
        assertThat(resultado.totalPages()).isEqualTo(3);
        assertThat(resultado.number()).isEqualTo(1);
        assertThat(resultado.size()).isEqualTo(20);
        assertThat(resultado.content().getFirst()).isEqualTo(new Saldo(p.getId(), "Produto sintético", 12L, 5L));
        when(lotes.baixos(eq(ID_INICIAL), eq(service.hoje()), eq(10), any())).thenReturn(new PageImpl<>(List.of(projection)));
        assertThat(service.baixos(admin, 10).content().getFirst()).isEqualTo(resultado.content().getFirst());
    }
}
