package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto.Criar;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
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

class RecebimentosServiceTest {

    PagamentoRepository repo = mock(PagamentoRepository.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    RecebimentosService service = new RecebimentosService(repo, clock);

    Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    UUID venda = UUID.randomUUID();

    List<Pagamento> pagamentos = new ArrayList<>();

    BigDecimal total = new BigDecimal("120.00");

    @BeforeEach
    void setup() {
        when(repo.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(ID_INICIAL, venda)).thenAnswer(i -> pagamentos);
        when(repo.saveAndFlush(any())).thenAnswer(i -> {
            Pagamento p = i.getArgument(0);
            pagamentos.add(p);
            return p;
        });
    }

    @BeforeEach
    void configurarConsultaAgregadaDoRepositorioSimulado() {
        when(repo.totaisRecebidos(eq(ID_INICIAL), anyCollection())).thenAnswer(i -> List.of(new TotalRecebidoProjection(venda,
                pagamentos.stream().filter(p -> p.getStatus() == StatusPagamento.RECEBIDO).map(p -> p.getValor())
                .reduce(new BigDecimal("0.00"), BigDecimal::add))));
    }

    @Test
    void parcialSaldoEExcesso() {
        assertThat(service.resumo(ID_INICIAL, venda, total).status()).isEqualTo(StatusFinanceiro.PENDENTE);
        service.receber(venda, total, true, true, admin, "pag1", new Criar(Forma.PIX, new BigDecimal("50.00")));
        var resumo = service.resumo(ID_INICIAL, venda, total);
        assertThat(resumo.status()).isEqualTo(StatusFinanceiro.PARCIAL);
        assertThat(resumo.saldoAReceber()).isEqualByComparingTo("70.00");
        assertThatThrownBy(() -> service.receber(venda, total, true, true, admin, "pag2", new Criar(Forma.PIX,
                new BigDecimal("71.00")))).isInstanceOf(RegraException.class);
        service.receber(venda, total, true, true, admin, "pag3", new Criar(Forma.DINHEIRO, new BigDecimal("70.00")));
        assertThat(service.resumo(ID_INICIAL, venda, total).status()).isEqualTo(StatusFinanceiro.PAGO);
    }

    @Test
    void repeticaoNaoDuplicaEPayloadDiferenteConflita() {
        var d = new Criar(Forma.PIX, new BigDecimal("50.00"));
        var primeiro = service.receber(venda, total, true, true, admin, "pag1", d);
        when(repo.findByEmpresaIdAndVendaIdAndUsuarioIdAndChaveIdempotencia(ID_INICIAL, venda, admin.id(), "pag1"))
                .thenReturn(Optional.of(pagamentos.getFirst()));
        var repetido = service.receber(venda, total, true, true, admin, "pag1", d);
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor().id()).isEqualTo(primeiro.valor().id());
        verify(repo, times(1)).saveAndFlush(any());
        assertThatThrownBy(() -> service.receber(venda, total, true, true, admin, "pag1", new Criar(Forma.PIX,
                new BigDecimal("51.00")))).isInstanceOf(RegraException.class);
    }

    @Test
    void estornoPreservaHistoricoEAutor() {
        var d = new Criar(Forma.PIX, new BigDecimal("50.00"));
        service.receber(venda, total, true, true, admin, "pag1", d);
        var p = pagamentos.getFirst();
        when(repo.findByIdAndEmpresaId(p.getId(), ID_INICIAL)).thenReturn(Optional.of(p));
        service.estornar(venda, p.getId(), admin, "Correção sintética");
        assertThat(service.resumo(ID_INICIAL, venda, total).totalPago()).isEqualByComparingTo("0.00");
        assertThat(p.getEstornadoPor()).isEqualTo(admin.id());
        assertThat(p.getEstornadoEm()).isEqualTo(clock.instant());
        assertThat(p.getValor()).isEqualByComparingTo("50.00");
        service.estornar(venda, p.getId(), admin, "Novo motivo");
        assertThat(p.getMotivoEstorno()).isEqualTo("Correção sintética");
    }

    @Test
    void rejeitaEstornoDeOutraVendaEVendedor() {
        var p = new Pagamento(ID_INICIAL, UUID.randomUUID(), admin.id(), new BigDecimal("50.00"), Forma.PIX, clock.instant(),
                "fixture", "resumo-sintetico");
        when(repo.findByIdAndEmpresaId(p.getId(), ID_INICIAL)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> service.estornar(venda, p.getId(), admin, "Motivo"))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> service.estornar(venda, p.getId(), new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR),
                "Motivo")).isInstanceOf(RegraException.class);
    }

    @Test
    void vendaCanceladaRejeitaRecebimento() {
        assertThatThrownBy(() -> service.receber(venda, total, false, true, admin, "p1", new Criar(Forma.PIX,
                BigDecimal.ONE))).isInstanceOf(RegraException.class);
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void validaExcessoUsandoSomaAgregadaSemCarregarHistorico() {
        when(repo.totaisRecebidos(ID_INICIAL, List.of(venda))).thenReturn(List.of(new TotalRecebidoProjection(venda,
                new BigDecimal("50.00"))));
        assertThatThrownBy(() -> service.receber(venda, total, true, true, admin, "excesso", new Criar(Forma.PIX,
                new BigDecimal("71.00")))).isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("PAGAMENTO_EXCEDENTE"));
        verify(repo).totaisRecebidos(ID_INICIAL, List.of(venda));
        verify(repo, never()).findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(eq(ID_INICIAL), any());
        verify(repo, never()).saveAndFlush(any());
    }
}
