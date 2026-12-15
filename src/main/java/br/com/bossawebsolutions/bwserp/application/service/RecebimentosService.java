package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto.Criar;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto.Resumo;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto.View;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RecebimentosService {

    private final PagamentoRepository repo;

    private final Clock clock;

    public RecebimentosService(PagamentoRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public Map<UUID, BigDecimal> totaisRecebidos(UUID empresaId, Collection<UUID> vendas) {
        if (vendas.isEmpty()) {
            return Map.of();
        }
        var totais = new HashMap<UUID, BigDecimal>();
        for (var recebido : repo.totaisRecebidos(empresaId, vendas)) {
            totais.put(recebido.vendaId(), recebido.totalRecebido().setScale(2));
        }
        return Map.copyOf(totais);
    }

    public static StatusFinanceiro statusFinanceiro(BigDecimal pago, BigDecimal total) {
        if (pago.signum() == 0) {
            return StatusFinanceiro.PENDENTE;
        }
        if (pago.compareTo(total) == 0) {
            return StatusFinanceiro.PAGO;
        }
        return StatusFinanceiro.PARCIAL;
    }

    public BigDecimal totalRecebido(UUID empresaId, UUID venda) {
        return totaisRecebidos(empresaId, List.of(venda)).getOrDefault(venda, Valores.ZERO);
    }

    public static View view(Pagamento p) {
        return new View(p.getId(), p.getVendaId(), p.getUsuarioId(), p.getValor(), p.getForma(), p.getRecebidoEm(),
                p.getStatus(), p.getMotivoEstorno(), p.getEstornadoEm(), p.getEstornadoPor(),
                p.getUsuarioNomeNoEvento(), p.getEstornadoPorNomeNoEvento());
    }

    public Resumo resumo(UUID empresaId, UUID venda, BigDecimal total) {
        var pagamentos = repo.findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(empresaId, venda);
        var pago = pagamentos.stream().filter(p -> p.getStatus() == StatusPagamento.RECEBIDO).map(p -> p.getValor())
                .reduce(Valores.ZERO, BigDecimal::add);
        return new Resumo(pago, total.subtract(pago), statusFinanceiro(pago, total), pagamentos.stream()
                .map(RecebimentosService::view).toList());
    }

    public String hash(Criar d) {
        return Idempotencia.resumo(d.forma() + "|" + Valores.dinheiro(d.valor(), false).toPlainString());
    }

    public Optional<View> repeticao(UUID venda, Operador op, String chave, Criar d) {
        return repo.findByEmpresaIdAndVendaIdAndUsuarioIdAndChaveIdempotencia(op.empresaId(), venda, op.id(), chave)
                .map(p -> {
                    Idempotencia.comparar(p.getPayloadHash(), hash(d));
                    return view(p);
                });
    }

    /**
     * O chamador deve manter lock pessimista na venda durante toda a operação.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Resultado<View> receber(UUID venda, BigDecimal total, boolean confirmada, boolean clienteIdentificado,
            Operador op, String chave, Criar d) {
        return receber(venda, total, confirmada, clienteIdentificado, op, chave, d, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Resultado<View> receber(UUID venda, BigDecimal total, boolean confirmada, boolean clienteIdentificado,
            Operador op, String chave, Criar d, String nomeOperador) {
        Idempotencia.chave(chave);
        var repetido = repeticao(venda, op, chave, d);
        if (repetido.isPresent()) {
            return new Resultado<>(repetido.get(), true);
        }
        if (!confirmada) {
            throw RegraException.conflito("VENDA_CANCELADA", "Venda cancelada não aceita recebimentos.");
        }
        var valor = Valores.dinheiro(d.valor(), false);
        var totalAposRecebimento = totalRecebido(op.empresaId(), venda).add(valor);
        if (totalAposRecebimento.compareTo(total) > 0) {
            throw RegraException.conflito("PAGAMENTO_EXCEDENTE", "Recebimento excede o saldo da venda.");
        }
        if (!clienteIdentificado && totalAposRecebimento.compareTo(total) != 0) {
            throw RegraException.conflito("CLIENTE_OBRIGATORIO",
                    "Venda sem pagamento integral exige cliente identificado.");
        }
        var pagamento = new Pagamento(op.empresaId(), venda, op.id(), valor, d.forma(), clock.instant(), chave,
                hash(d), nomeOperador);
        return new Resultado<>(view(repo.saveAndFlush(pagamento)), false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public View estornar(UUID venda, UUID id, Operador op, String motivo) {
        return estornar(venda, id, op, motivo, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public View estornar(UUID venda, UUID id, Operador op, String motivo, String nomeOperador) {
        op.exigirAdmin();
        if (motivo == null || motivo.isBlank()) {
            throw RegraException.validacao("MOTIVO_OBRIGATORIO", "Informe o motivo.");
        }
        var p = repo.findByIdAndEmpresaId(id, op.empresaId()).filter(x -> x.getVendaId().equals(venda))
                .orElseThrow(RegraException::ausente);
        if (p.getStatus() == StatusPagamento.ESTORNADO) {
            return view(p);
        }
        p.estornar(motivo.strip(), clock.instant(), op.id(), nomeOperador);
        return view(p);
    }
}
