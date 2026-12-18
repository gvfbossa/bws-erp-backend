package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Alocacao;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Criar;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Item;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.ItemVenda;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.ContaAReceberProjection;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class VendaServiceTest {

    VendaRepository repo = mock(VendaRepository.class);

    UsuarioService usuarios = mock(UsuarioService.class);

    ClienteService clientes = mock(ClienteService.class);

    EstoqueService estoque = mock(EstoqueService.class);

    RecebimentosService pagamentos = mock(RecebimentosService.class);

    PlatformTransactionManager tm = mock(PlatformTransactionManager.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    VendaService service = new VendaService(repo, usuarios, clientes, estoque, pagamentos, clock, tm);

    Operador vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    UUID produto = UUID.randomUUID();

    UUID cliente = UUID.randomUUID();

    @BeforeEach
    void setup() {
        when(tm.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        var c = EntidadesFixture.cliente();
        when(clientes.obter(vendedor, cliente)).thenReturn(c);
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(estoque.alocar(any(), any())).thenReturn(List.of(new Alocacao(UUID.randomUUID(), produto,
                UUID.randomUUID(), 20, new BigDecimal("6.00"), new BigDecimal("2.00"))));
        when(pagamentos.hash(any())).thenReturn("resumo-sintetico");
        when(pagamentos.totalRecebido(eq(ID_INICIAL), any())).thenReturn(Valores.ZERO);
        when(pagamentos.resumo(eq(ID_INICIAL), any(), any())).thenReturn(new PagamentoDto.Resumo(Valores.ZERO, new BigDecimal("120.00"),
                StatusFinanceiro.PENDENTE, List.of()));
    }

    Criar pedido(UUID cliente) {
        return new Criar(cliente, Canal.VENDA_DIRETA, List.of(new Item(produto, 20, new BigDecimal("6.00"))), null);
    }

    Venda persistida() {
        return persistida(vendedor.id());
    }

    Venda persistida(UUID dono) {
        var v = new Venda(ID_INICIAL, dono, null, Canal.VENDA_DIRETA, clock.instant(), "fixture", "resumo-sintetico");
        v.adicionarItem(new ItemVenda(UUID.randomUUID(), v, produto, UUID.randomUUID(), 20, new BigDecimal("6.00"),
                new BigDecimal("2.00"), dono));
        return v;
    }

    @Test
    void calculaNoServidorAgrupaEGravaAntesDaSaida() {
        var d = new Criar(cliente, Canal.VENDA_DIRETA, List.of(new Item(produto, 8, new BigDecimal("6.00")), new Item(produto, 12, new BigDecimal("6.00"))),
                null);
        var r = service.criar(vendedor, "v1", d);
        assertThat(r.valor().valorTotal()).isEqualByComparingTo("120.00");
        assertThat(r.valor().usuarioId()).isEqualTo(vendedor.id());
        assertThat(r.valor().itens().getFirst().custoUnitarioSnapshot()).isEqualByComparingTo("2.00");
        verify(estoque).alocar(eq(vendedor), argThat(m -> m.get(produto).quantidade() == 20));
        var ordem = inOrder(repo, estoque);
        ordem.verify(repo).saveAndFlush(any());
        ordem.verify(estoque).baixar(eq(vendedor), any(), any());
        verify(tm).commit(any());
    }

    @Test
    void anonimaAPrazoRejeitaERequerRollback() {
        assertThatThrownBy(() -> service.criar(vendedor, "v1", pedido(null))).isInstanceOf(RegraException.class);
        verify(tm).rollback(any());
        verify(repo, never()).saveAndFlush(any());
        verify(estoque, never()).baixar(any(), any(), any());
    }

    @Test
    void anonimaIntegralAceita() {
        var d = new Criar(null, Canal.VENDA_DIRETA, pedido(null).itens(), new PagamentoDto.Criar(Forma.PIX,
                new BigDecimal("120.00")));
        service.criar(vendedor, "v1", d);
        verify(pagamentos).receber(any(), eq(new BigDecimal("120.00")), eq(true), eq(false), eq(vendedor),
                startsWith("inicial:"), eq(d.pagamentoInicial()), any());
        verify(tm).commit(any());
    }

    @Test
    void falhaInicialPropagaRollbackSemCommit() {
        var d = new Criar(cliente, Canal.VENDA_DIRETA, pedido(cliente).itens(), new PagamentoDto.Criar(Forma.PIX,
                new BigDecimal("50.00")));
        when(pagamentos.receber(any(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), any()))
                .thenThrow(RegraException.conflito("FALHA", "Falha sintética"));
        assertThatThrownBy(() -> service.criar(vendedor, "v1", d)).isInstanceOf(RegraException.class);
        verify(tm).rollback(any());
        verify(tm, never()).commit(any());
    }

    @Test
    void falhaEstoquePropagaRollbackSemPersistir() {
        when(estoque.alocar(any(), any())).thenThrow(RegraException.conflito("SEM_ESTOQUE", "Saldo insuficiente"));
        assertThatThrownBy(() -> service.criar(vendedor, "v1", pedido(cliente))).isInstanceOf(RegraException.class);
        verify(tm).rollback(any());
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void repeticaoMesmoPayloadNaoRealocaEPayloadDiferenteConflita() {
        var primeiro = service.criar(vendedor, "v1", pedido(cliente));
        var captor = ArgumentCaptor.forClass(Venda.class);
        verify(repo).saveAndFlush(captor.capture());
        var v = captor.getValue();
        when(repo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(ID_INICIAL, vendedor.id(), "v1")).thenReturn(Optional.of(v));
        clearInvocations(estoque, repo);
        var repetido = service.criar(vendedor, "v1", pedido(cliente));
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor().id()).isEqualTo(primeiro.valor().id());
        verifyNoInteractions(estoque);
        assertThatThrownBy(() -> service.criar(vendedor, "v1", new Criar(cliente, Canal.PORTA_A_PORTA, pedido(cliente)
                .itens(), null))).isInstanceOf(RegraException.class);
    }

    @Test
    void corridaUnicaRecuperaEmNovaTransacao() {
        var original = new AtomicReference<Venda>();
        when(repo.saveAndFlush(any())).thenAnswer(i -> {
            original.set(i.getArgument(0));
            throw new DataIntegrityViolationException("sintetico");
        });
        when(repo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(ID_INICIAL, vendedor.id(), "v1")).thenReturn(Optional.empty())
                .thenAnswer(i -> Optional.of(original.get()));
        assertThat(service.criar(vendedor, "v1", pedido(cliente)).repetido()).isTrue();
        verify(tm).rollback(any());
        verify(tm).commit(any());
        verify(tm, times(2)).getTransaction(any());
    }

    @Test
    void propriedadeTambemProtegeConsultaEPagamento() {
        var v = persistida(UUID.randomUUID());
        when(repo.findByIdAndEmpresaId(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.consultar(vendedor, v.getId())).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> service.receber(vendedor, v.getId(), "p1", new PagamentoDto.Criar(Forma.PIX,
                BigDecimal.ONE))).isInstanceOf(RegraException.class);
        verify(pagamentos, never()).receber(any(), any(), anyBoolean(), anyBoolean(), any(), any(), any());
    }

    @Test
    void cancelaUmaVezEPreservaHistorico() {
        var v = persistida();
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        var r = service.cancelar(admin, v.getId(), "Motivo sintético");
        assertThat(r.status()).isEqualTo(StatusVenda.CANCELADA);
        assertThat(r.canceladaPor()).isEqualTo(admin.id());
        service.cancelar(admin, v.getId(), "Outro motivo");
        verify(estoque, times(1)).devolver(any(), any(), any(), any());
        assertThat(v.getItens()).hasSize(1);
        assertThat(v.getMotivoCancelamento()).isEqualTo("Motivo sintético");
    }

    @Test
    void cancelamentoExigeAdminESemPagamentos() {
        assertThatThrownBy(() -> service.cancelar(vendedor, UUID.randomUUID(), "Motivo"))
                .isInstanceOf(RegraException.class);
        var v = persistida();
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        when(pagamentos.totalRecebido(ID_INICIAL, v.getId())).thenReturn(BigDecimal.ONE);
        assertThatThrownBy(() -> service.cancelar(admin, v.getId(), "Motivo")).isInstanceOf(RegraException.class);
        verify(estoque, never()).devolver(any(), any(), any(), any());
    }

    @Test
    void indicadoresUsamDonoECustosHistoricos() {
        when(repo.faturamento(eq(ID_INICIAL), any(), any(), eq(vendedor.id()))).thenReturn(new BigDecimal("120.00"));
        when(repo.custo(eq(ID_INICIAL), any(), any(), eq(vendedor.id()))).thenReturn(new BigDecimal("40.00"));
        when(repo.recebimentos(eq(ID_INICIAL), any(), any(), eq(vendedor.id()))).thenReturn(new BigDecimal("50.00"));
        when(repo.totalConfirmado(ID_INICIAL, vendedor.id())).thenReturn(new BigDecimal("120.00"));
        when(repo.totalRecebido(ID_INICIAL, vendedor.id())).thenReturn(new BigDecimal("50.00"));
        var i = service.indicadores(vendedor, clock.instant(), clock.instant().plusSeconds(1));
        assertThat(i.lucroBruto()).isEqualByComparingTo("80.00");
        assertThat(i.saldoAReceber()).isEqualByComparingTo("70.00");
        assertThat(i.recebimentos()).isEqualByComparingTo("50.00");
    }

    @Test
    void contasAReceberMantemCentavosEAplicaEscopoAntesDaPaginacao() {
        var pedido = Pagina.pedido(0, 1);
        var empresa = UUID.randomUUID();
        var op = new Operador(vendedor.id(), empresa, Perfil.VENDEDOR);
        var linha = new ContaAReceberProjection(UUID.randomUUID(), cliente, "Cliente sintético", clock.instant(),
                new BigDecimal("99999999999999999.99"), new BigDecimal("0.01"));
        when(repo.contasAReceber(empresa, op.id(), cliente, true, pedido))
                .thenReturn(new PageImpl<>(List.of(linha), pedido, 2));

        var resultado = service.contasAReceber(op, cliente, StatusFinanceiro.PARCIAL, 0, 1);
        assertThat(resultado.totalElements()).isEqualTo(2);
        assertThat(resultado.content()).singleElement().satisfies(conta -> {
            assertThat(conta.vendaId()).isEqualTo(linha.vendaId());
            assertThat(conta.totalPago()).isEqualTo(new BigDecimal("0.01"));
            assertThat(conta.saldoAReceber()).isEqualTo(new BigDecimal("99999999999999999.98"));
            assertThat(conta.statusFinanceiro()).isEqualTo(StatusFinanceiro.PARCIAL);
        });
        assertThatThrownBy(() -> service.contasAReceber(admin, null, StatusFinanceiro.PAGO, 0, 1))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> service.contasAReceber(admin, null, null, 0, 101))
                .isInstanceOf(RegraException.class);
        verify(repo).contasAReceber(empresa, op.id(), cliente, true, pedido);
        verifyNoMoreInteractions(repo);
    }

    @Test
    void conflitoDePagamentoRecuperaOriginalDepoisDeRollbackEmNovaTransacao() {
        var v = persistida();
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        var d = new PagamentoDto.Criar(Forma.PIX, new BigDecimal("120.00"));
        var original = new PagamentoDto.View(UUID.randomUUID(), v.getId(), vendedor.id(), d.valor(), d.forma(),
                clock.instant(), StatusPagamento.RECEBIDO, null, null, null, null, null);
        when(pagamentos.receber(eq(v.getId()), eq(v.getValorTotal()), eq(true), eq(false), eq(vendedor), eq("p1"),
                eq(d), any())).thenThrow(new DataIntegrityViolationException("Conflito sintético"));
        when(pagamentos.repeticao(v.getId(), vendedor, "p1", d)).thenReturn(Optional.of(original));
        var resultado = service.receber(vendedor, v.getId(), "p1", d);
        assertThat(resultado.repetido()).isTrue();
        assertThat(resultado.valor()).isEqualTo(original);
        var ordem = inOrder(tm, repo, pagamentos);
        ordem.verify(tm).getTransaction(any());
        ordem.verify(repo).bloquear(v.getId(), ID_INICIAL);
        ordem.verify(pagamentos).receber(v.getId(), v.getValorTotal(), true, false, vendedor, "p1", d, null);
        ordem.verify(tm).rollback(any());
        ordem.verify(tm).getTransaction(any());
        ordem.verify(repo).bloquear(v.getId(), ID_INICIAL);
        ordem.verify(pagamentos).repeticao(v.getId(), vendedor, "p1", d);
        ordem.verify(tm).commit(any());
    }

    @Test
    void conflitoDePagamentoSemOriginalNaoDeclaraSucesso() {
        var v = persistida();
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        var d = new PagamentoDto.Criar(Forma.PIX, new BigDecimal("120.00"));
        when(pagamentos.receber(any(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), any()))
                .thenThrow(new DataIntegrityViolationException("Conflito sintético"));
        when(pagamentos.repeticao(v.getId(), vendedor, "p1", d)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.receber(vendedor, v.getId(), "p1", d))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("CONFLITO"));
        verify(tm, times(2)).rollback(any());
        verify(tm, never()).commit(any());
    }

    @Test
    void conflitoDePagamentoComPayloadDivergenteNaoRetornaOriginal() {
        var v = persistida();
        when(repo.bloquear(v.getId(), ID_INICIAL)).thenReturn(Optional.of(v));
        var d = new PagamentoDto.Criar(Forma.PIX, new BigDecimal("120.00"));
        when(pagamentos.receber(any(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), any()))
                .thenThrow(new DataIntegrityViolationException("Conflito sintético"));
        when(pagamentos.repeticao(v.getId(), vendedor, "p1", d)).thenThrow(RegraException.conflito("CHAVE_REUTILIZADA",
                "Conteúdo divergente."));
        assertThatThrownBy(() -> service.receber(vendedor, v.getId(), "p1", d))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("CHAVE_REUTILIZADA"));
        verify(tm, times(2)).rollback(any());
        verify(tm, never()).commit(any());
    }
}
