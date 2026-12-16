package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.ItemVenda;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;

class VendaListagemTest {

    private final VendaRepository vendas = mock(VendaRepository.class);

    private final PagamentoRepository pagamentos = mock(PagamentoRepository.class);

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);

    private final RecebimentosService recebimentos = new RecebimentosService(pagamentos, clock);

    private final VendaService service = new VendaService(vendas, mock(UsuarioService.class),
            mock(ClienteService.class), mock(EstoqueService.class), recebimentos, clock,
            mock(PlatformTransactionManager.class));

    private final Operador vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    private Venda venda(StatusVenda status) {
        var venda = new Venda(ID_INICIAL, vendedor.id(), UUID.randomUUID(), Canal.VENDA_DIRETA, clock.instant(), "fixture",
                "resumo-sintetico");
        venda.adicionarItem(new ItemVenda(UUID.randomUUID(), venda, UUID.randomUUID(), UUID.randomUUID(), 20,
                new BigDecimal("6.00"), new BigDecimal("2.00"), vendedor.id()));
        if (status == StatusVenda.CANCELADA) {
            venda.cancelar("Motivo sintético", clock.instant(), vendedor.id());
        }
        return venda;
    }

    @Test
    void agregaPaginaUmaVezPreservandoOrdemSaldosStatusEMetadados() {
        var pendente = venda(StatusVenda.CONFIRMADA);
        var parcial = venda(StatusVenda.CONFIRMADA);
        var paga = venda(StatusVenda.CONFIRMADA);
        var apenasEstornos = venda(StatusVenda.CONFIRMADA);
        var cancelada = venda(StatusVenda.CANCELADA);
        var pagina = List.of(pendente, parcial, paga, apenasEstornos, cancelada);
        var ids = pagina.stream().map(v -> v.getId()).toList();
        when(vendas.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(pagina,
                PageRequest.of(1, 5), 13));
        // A query retorna somente somas de RECEBIDO; sem pagamentos válidos não há linha.
        when(pagamentos.totaisRecebidos(ID_INICIAL, ids)).thenReturn(List.of(new TotalRecebidoProjection(parcial.getId(),
                new BigDecimal("50.00")), new TotalRecebidoProjection(paga.getId(), new BigDecimal("120.00"))));
        var resultado = service.listar(vendedor, null, null, null, null, null, 1, 5);
        assertThat(resultado.number()).isEqualTo(1);
        assertThat(resultado.size()).isEqualTo(5);
        assertThat(resultado.totalElements()).isEqualTo(13);
        assertThat(resultado.totalPages()).isEqualTo(3);
        assertThat(resultado.content()).extracting(v -> v.id()).containsExactlyElementsOf(ids);
        assertThat(resultado.content()).extracting(v -> v.totalPago()).containsExactly(new BigDecimal("0.00"),
                new BigDecimal("50.00"), new BigDecimal("120.00"), new BigDecimal("0.00"), new BigDecimal("0.00"));
        assertThat(resultado.content()).extracting(v -> v.saldoAReceber()).containsExactly(new BigDecimal("120.00"),
                new BigDecimal("70.00"), new BigDecimal("0.00"), new BigDecimal("120.00"), new BigDecimal("0.00"));
        assertThat(resultado.content()).extracting(v -> v.statusFinanceiro()).containsExactly(StatusFinanceiro.PENDENTE,
                StatusFinanceiro.PARCIAL, StatusFinanceiro.PAGO, StatusFinanceiro.PENDENTE, StatusFinanceiro.PENDENTE);
        verify(pagamentos).totaisRecebidos(ID_INICIAL, ids);
        verifyNoMoreInteractions(pagamentos);
        verify(vendas).findAll(any(Specification.class), eq(PageRequest.of(1, 5, Sort.by("createdAt").descending()
                .and(Sort.by("id")))));
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 20, 100 })
    void numeroDeChamadasAgregadasIndependeDoNumeroDeVendas(int tamanho) {
        var pagina = IntStream.range(0, tamanho).mapToObj(i -> venda(StatusVenda.CONFIRMADA)).toList();
        var ids = pagina.stream().map(v -> v.getId()).toList();
        when(vendas.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(pagina,
                PageRequest.of(0, tamanho), tamanho));
        when(pagamentos.totaisRecebidos(ID_INICIAL, ids)).thenReturn(List.of());
        var resultado = service.listar(vendedor, null, null, null, null, null, 0, tamanho);
        assertThat(resultado.content()).hasSize(tamanho).allSatisfy(v -> {
            assertThat(v.totalPago()).isEqualByComparingTo("0.00");
            assertThat(v.saldoAReceber()).isEqualByComparingTo("120.00");
        });
        verify(pagamentos, times(1)).totaisRecebidos(ID_INICIAL, ids);
        verifyNoMoreInteractions(pagamentos);
    }

    @Test
    void paginaVaziaNaoConsultaPagamentosEPreservaTotal() {
        when(vendas.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(),
                PageRequest.of(4, 20), 41));
        var resultado = service.listar(vendedor, null, null, null, null, null, 4, 20);
        assertThat(resultado.content()).isEmpty();
        assertThat(resultado.totalElements()).isEqualTo(41);
        assertThat(resultado.number()).isEqualTo(4);
        verifyNoInteractions(pagamentos);
    }

    @Test
    void detalheContinuaCarregandoHistoricoInclusiveEstornos() {
        var venda = venda(StatusVenda.CONFIRMADA);
        var recebido = new Pagamento(ID_INICIAL, venda.getId(), vendedor.id(), new BigDecimal("50.00"), Forma.PIX, clock.instant(),
                "recebido", "resumo-sintetico");
        var estornado = new Pagamento(ID_INICIAL, venda.getId(), vendedor.id(), new BigDecimal("20.00"), Forma.PIX, clock.instant(),
                "estornado", "resumo-sintetico");
        estornado.estornar("Motivo sintético", clock.instant(), vendedor.id());
        when(vendas.findByIdAndEmpresaId(venda.getId(), ID_INICIAL)).thenReturn(Optional.of(venda));
        when(pagamentos.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(ID_INICIAL, venda.getId())).thenReturn(List.of(recebido, estornado));
        var detalhe = service.consultar(vendedor, venda.getId());
        assertThat(detalhe.financeiro().pagamentos()).hasSize(2);
        assertThat(detalhe.financeiro().totalPago()).isEqualByComparingTo("50.00");
        assertThat(detalhe.financeiro().saldoAReceber()).isEqualByComparingTo("70.00");
        verify(pagamentos).findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(ID_INICIAL, venda.getId());
        verifyNoMoreInteractions(pagamentos);
    }

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"ADMIN", "VENDEDOR"})
    @SuppressWarnings("unchecked")
    void preservaFiltrosLocaisEPropriedadeDoVendedor(Perfil perfil) {
        var op = new Operador(vendedor.id(), ID_INICIAL, perfil);
        var inicio = LocalDate.of(2026, 12, 1);
        var fim = LocalDate.of(2026, 12, 7);
        UUID cliente = UUID.randomUUID();
        when(vendas.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty(PageRequest.of(0,
                20)));
        service.listar(op, inicio, fim, Canal.VENDA_DIRETA, StatusVenda.CONFIRMADA, cliente, 0, 20);
        ArgumentCaptor<Specification<Venda>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(vendas).findAll(captor.capture(), any(Pageable.class));
        Root<Venda> root = mock(Root.class);
        var cb = mock(CriteriaBuilder.class);
        // Paths distintos permitem verificar cada filtro sem executar SQL.
        var empresa = mock(Path.class);
        var dono = mock(Path.class);
        var data = mock(Path.class);
        var canal = mock(Path.class);
        var status = mock(Path.class);
        var clientePath = mock(Path.class);
        when(root.get("empresaId")).thenReturn(empresa);
        when(root.get("usuarioId")).thenReturn(dono);
        when(root.get("dataVenda")).thenReturn(data);
        when(root.get("canal")).thenReturn(canal);
        when(root.get("status")).thenReturn(status);
        when(root.get("clienteId")).thenReturn(clientePath);
        captor.getValue().toPredicate(root, mock(CriteriaQuery.class), cb);
        verify(cb).equal(empresa, op.empresaId());
        verify(cb, times(perfil == Perfil.VENDEDOR ? 1 : 0)).equal(dono, op.id());
        verify(cb).greaterThanOrEqualTo(data, Instant.parse("2026-12-01T03:00:00Z"));
        verify(cb).lessThan(data, Instant.parse("2026-12-08T03:00:00Z"));
        verify(cb).equal(canal, Canal.VENDA_DIRETA);
        verify(cb).equal(status, StatusVenda.CONFIRMADA);
        verify(cb).equal(clientePath, cliente);
        verifyNoInteractions(pagamentos);
    }
}
