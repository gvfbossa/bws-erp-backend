package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Alocacao;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * Serviços reais, sem persistência: verifica regras e chamadas ao TM, não rollback em banco.
 */
class RecebimentosAnonimosTest {

    private final VendaRepository vendasRepo = mock(VendaRepository.class);

    private final PagamentoRepository pagamentosRepo = mock(PagamentoRepository.class);

    private final UsuarioService usuarios = mock(UsuarioService.class);

    private final EstoqueService estoque = mock(EstoqueService.class);

    private final PlatformTransactionManager tm = mock(PlatformTransactionManager.class);

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);

    private final RecebimentosService recebimentos = new RecebimentosService(pagamentosRepo, clock);

    private final VendaService vendas = new VendaService(vendasRepo, usuarios, mock(ClienteService.class), estoque,
            recebimentos, clock, tm);

    private final Operador vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    private final Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    private final UUID produto = UUID.randomUUID();

    private final List<Pagamento> pagamentos = new ArrayList<>();

    private Venda venda;

    @BeforeEach
    void configurarRepositorios() {
        when(tm.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        when(estoque.alocar(any(), any())).thenReturn(List.of(new Alocacao(UUID.randomUUID(), produto,
                UUID.randomUUID(), 20, new BigDecimal("6.00"), new BigDecimal("2.00"))));
        when(vendasRepo.saveAndFlush(any())).thenAnswer(i -> venda = i.getArgument(0));
        when(vendasRepo.bloquear(any(), eq(ID_INICIAL))).thenAnswer(i -> Optional.of(venda));
        when(vendasRepo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(eq(ID_INICIAL), any(), any())).thenAnswer(i -> Optional.ofNullable(venda));
        when(pagamentosRepo.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(eq(ID_INICIAL), any())).thenReturn(pagamentos);
        when(pagamentosRepo.totaisRecebidos(eq(ID_INICIAL), anyCollection()))
                .thenAnswer(i -> List.of(new TotalRecebidoProjection(venda.getId(), pagamentos.stream()
                .filter(p -> p.getStatus() == StatusPagamento.RECEBIDO).map(p -> p.getValor())
                .reduce(new BigDecimal("0.00"), BigDecimal::add))));
        when(pagamentosRepo.findByIdAndEmpresaId(any(), eq(ID_INICIAL))).thenAnswer(i -> pagamentos.stream().filter(p -> p.getId()
                .equals(i.getArgument(0))).findFirst());
        when(pagamentosRepo.findByEmpresaIdAndVendaIdAndUsuarioIdAndChaveIdempotencia(eq(ID_INICIAL), any(), any(), any()))
                .thenAnswer(i -> pagamentos.stream().filter(p -> p.getVendaId().equals(i.getArgument(1))
                && p.getUsuarioId().equals(i.getArgument(2)) && p.getChaveIdempotencia().equals(i.getArgument(3)))
                .findFirst());
        when(pagamentosRepo.saveAndFlush(any())).thenAnswer(i -> {
            Pagamento pagamento = i.getArgument(0);
            pagamentos.add(pagamento);
            return pagamento;
        });
    }

    private VendaDto.Criar pedido() {
        return new VendaDto.Criar(null, Canal.VENDA_DIRETA, List.of(new VendaDto.Item(produto, 20, new BigDecimal("6.00"))),
                pagamento("120.00"));
    }

    private PagamentoDto.Criar pagamento(String valor) {
        return new PagamentoDto.Criar(Forma.PIX, new BigDecimal(valor));
    }

    private void criarEEstornar() {
        vendas.criar(vendedor, "venda-anonima", pedido());
        vendas.estornar(admin, venda.getId(), pagamentos.getFirst().getId(), "Correção sintética");
        assertThat(venda.getClienteId()).isNull();
        assertThat(recebimentos.resumo(ID_INICIAL, venda.getId(), venda.getValorTotal()).totalPago()).isZero();
        clearInvocations(tm, usuarios, vendasRepo, pagamentosRepo);
    }

    @Test
    void parcialAposEstornoRejeitaSobLockSemNovoLancamento() {
        criarEEstornar();
        assertThatThrownBy(() -> vendas.receber(vendedor, venda.getId(), "parcial", pagamento("50.00")))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("CLIENTE_OBRIGATORIO"));
        var ordem = inOrder(tm, usuarios, vendasRepo, pagamentosRepo);
        ordem.verify(tm).getTransaction(any());
        ordem.verify(usuarios).bloquearOperador(vendedor);
        ordem.verify(vendasRepo).bloquear(venda.getId(), ID_INICIAL);
        ordem.verify(pagamentosRepo).findByEmpresaIdAndVendaIdAndUsuarioIdAndChaveIdempotencia(ID_INICIAL, venda.getId(), vendedor.id(),
                "parcial");
        ordem.verify(pagamentosRepo).totaisRecebidos(ID_INICIAL, List.of(venda.getId()));
        ordem.verify(tm).rollback(any());
        verify(tm, never()).commit(any());
        verify(pagamentosRepo, never()).saveAndFlush(any());
        assertThat(pagamentos).hasSize(1);
        assertThat(pagamentos.getFirst().getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
    }

    @Test
    void quitacaoIntegralAposEstornoAceitaERepeteSemDuplicar() {
        criarEEstornar();
        var criado = vendas.receber(vendedor, venda.getId(), "quitacao", pagamento("120.00"));
        var repetido = vendas.receber(vendedor, venda.getId(), "quitacao", pagamento("120.00"));
        assertThat(criado.repetido()).isFalse();
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor()).isEqualTo(criado.valor());
        assertThat(recebimentos.resumo(ID_INICIAL, venda.getId(), venda.getValorTotal()).status()).isEqualTo(StatusFinanceiro.PAGO);
        assertThat(pagamentos).hasSize(2);
        verify(pagamentosRepo, times(1)).saveAndFlush(any());
    }

    @Test
    void repeticaoDoEstornadoRetornaHistoricoSemReaplicarPagamento() {
        criarEEstornar();
        var original = pagamentos.getFirst();
        var repetido = vendas.receber(vendedor, venda.getId(), original.getChaveIdempotencia(), pagamento("120.00"));
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor().id()).isEqualTo(original.getId());
        assertThat(repetido.valor().status()).isEqualTo(StatusPagamento.ESTORNADO);
        verify(pagamentosRepo, never()).saveAndFlush(any());
    }

    @Test
    void chaveReutilizadaComOutroValorConflitaSemLancamento() {
        criarEEstornar();
        assertThatThrownBy(() -> vendas.receber(vendedor, venda.getId(), pagamentos.getFirst().getChaveIdempotencia(),
                pagamento("50.00"))).isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("CHAVE_REUTILIZADA"));
        verify(pagamentosRepo, never()).saveAndFlush(any());
    }

    @Test
    void rejeicaoDoParcialPreservaEstornoECancelamentoRepetido() {
        criarEEstornar();
        assertThatThrownBy(() -> vendas.receber(vendedor, venda.getId(), "parcial", pagamento("50.00")))
                .isInstanceOf(RegraException.class);
        var cancelada = vendas.cancelar(admin, venda.getId(), "Cancelamento sintético");
        var repetida = vendas.cancelar(admin, venda.getId(), "Outro motivo");
        assertThat(cancelada.status()).isEqualTo(StatusVenda.CANCELADA);
        assertThat(cancelada.financeiro().saldoAReceber()).isZero();
        assertThat(repetida.motivoCancelamento()).isEqualTo("Cancelamento sintético");
        verify(estoque, times(1)).devolver(eq(admin), any(), eq("Cancelamento sintético"), any());
        verify(pagamentosRepo, never()).saveAndFlush(any());
    }

    @Test
    void criacaoAnonimaIntegralContinuaIdempotente() {
        var criada = vendas.criar(vendedor, "venda-anonima", pedido());
        var repetida = vendas.criar(vendedor, "venda-anonima", pedido());
        assertThat(criada.valor().financeiro().status()).isEqualTo(StatusFinanceiro.PAGO);
        assertThat(repetida.repetido()).isTrue();
        assertThat(repetida.valor().id()).isEqualTo(criada.valor().id());
        assertThat(pagamentos).hasSize(1);
        verify(pagamentosRepo, times(1)).saveAndFlush(any());
    }

    @Test
    void excessoAposEstornoContinuaRejeitadoSemLancamento() {
        criarEEstornar();
        assertThatThrownBy(() -> vendas.receber(vendedor, venda.getId(), "excesso", pagamento("120.01")))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("PAGAMENTO_EXCEDENTE"));
        verify(pagamentosRepo, never()).saveAndFlush(any());
    }

    @Test
    void canceladaRejeitaNovoRecebimentoMasPreservaRepeticaoDoOriginal() {
        criarEEstornar();
        vendas.cancelar(admin, venda.getId(), "Cancelamento sintético");
        assertThatThrownBy(() -> vendas.receber(vendedor, venda.getId(), "novo", pagamento("120.00")))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("VENDA_CANCELADA"));
        var repetido = vendas.receber(vendedor, venda.getId(), pagamentos.getFirst().getChaveIdempotencia(),
                pagamento("120.00"));
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor().status()).isEqualTo(StatusPagamento.ESTORNADO);
        verify(pagamentosRepo, never()).saveAndFlush(any());
        verify(estoque, times(1)).devolver(any(), any(), any(), any());
    }
}
