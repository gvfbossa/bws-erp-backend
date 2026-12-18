package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Alocacao;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Devolucao;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.LoteView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoRegistrado;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Pedido;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Saldo;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.entity.MovEstoque;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.LoteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.MovEstoqueRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.SaldoProjection;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EstoqueService {

    private final LoteRepository lotes;

    private final MovEstoqueRepository movimentos;

    private final ProdutoRepository produtos;

    private final Clock clock;

    public EstoqueService(LoteRepository lotes, MovEstoqueRepository movimentos, ProdutoRepository produtos, Clock clock) {
        this.lotes = lotes;
        this.movimentos = movimentos;
        this.produtos = produtos;
        this.clock = clock;
    }

    private Produto bloquearProduto(Operador op, UUID id) {
        return produtos.bloquear(id, op.empresaId()).orElseThrow(RegraException::ausente);
    }

    public LocalDate hoje() {
        return LocalDate.now(clock.withZone(ZoneId.of("America/Sao_Paulo")));
    }

    public static LoteView view(Lote l) {
        return new LoteView(l.getId(), l.getProduto().getId(), l.getCodigo(), l.getFabricacao(), l.getValidade(),
                l.getCustoUnitario(), l.getSaldoAtual(), l.getVersion());
    }

    private MovEstoque mover(Lote lote, int delta, Movimento tipo, String motivo, UUID item, Operador op,
            String nomeOperador) {
        lote.movimentar(delta, op.id());
        var m = new MovEstoque(lote, item, op.id(), tipo, delta, motivo, clock.instant(), nomeOperador);
        movimentos.save(m);
        return m;
    }

    @Transactional
    public LoteView entrada(Operador op, Entrada d) {
        return view(registrarEntrada(op, d, null).getLote());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public MovimentoRegistrado entradaManual(Operador op, Entrada d, String nomeOperador) {
        return resultadoManual(registrarEntrada(op, d, nomeOperador));
    }

    private MovEstoque registrarEntrada(Operador op, Entrada d, String nomeOperador) {
        op.exigirAdmin();
        var p = bloquearProduto(op, d.produtoId());
        if (!p.isAtivo()) {
            throw RegraException.conflito("PRODUTO_INATIVO", "Produto inativo.");
        }
        if (d.quantidade() <= 0) {
            throw RegraException.validacao("QUANTIDADE_INVALIDA", "Quantidade deve ser positiva.");
        }
        var custo = Valores.dinheiro(d.custoUnitario(), true);
        if (p.isPerecivel() && d.validade() == null) {
            throw RegraException.validacao("VALIDADE_OBRIGATORIA", "Produto perecível exige validade.");
        }
        if (d.fabricacao() != null && d.validade() != null && d.fabricacao().isAfter(d.validade())) {
            throw RegraException.validacao("DATAS_INVALIDAS", "Fabricação deve ser anterior ou igual à validade.");
        }
        String codigo = d.codigoLote().strip();
        var existentes = lotes.bloquearProduto(p.getId(), op.empresaId());
        var lote = existentes.stream().filter(l -> l.getCodigo().equals(codigo)).findFirst().orElseGet(() -> {
            var novo = new Lote(p, codigo, d.fabricacao(), d.validade(), custo, op.id());
            return lotes.save(novo);
        });
        if (lote.getCustoUnitario().compareTo(custo) != 0 || !Objects.equals(lote.getValidade(), d.validade())
                || !Objects.equals(lote.getFabricacao(), d.fabricacao())) {
            throw RegraException.conflito("LOTE_DIVERGENTE", "Custo ou datas divergentes exigem novo código de lote.");
        }
        return mover(lote, d.quantidade(), Movimento.ENTRADA, null, null, op, nomeOperador);
    }

    @Transactional
    public LoteView ajustar(Operador op, Ajuste d) {
        return view(registrarAjuste(op, d, null).getLote());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public MovimentoRegistrado ajusteManual(Operador op, Ajuste d, String nomeOperador) {
        return resultadoManual(registrarAjuste(op, d, nomeOperador));
    }

    private MovEstoque registrarAjuste(Operador op, Ajuste d, String nomeOperador) {
        op.exigirAdmin();
        boolean tipoPermitido = d.tipo() == Movimento.AJUSTE || d.tipo() == Movimento.PERDA;
        boolean perdaInvalida = d.tipo() == Movimento.PERDA && d.deltaQuantidade() >= 0;
        if (d.motivo() == null || d.motivo().isBlank() || d.deltaQuantidade() == 0 || !tipoPermitido || perdaInvalida) {
            throw RegraException.validacao("AJUSTE_INVALIDO",
                    "Informe motivo, delta não zero e tipo AJUSTE ou PERDA negativa.");
        }
        var produtoId = lotes.produtoId(d.loteId(), op.empresaId()).orElseThrow(RegraException::ausente);
        bloquearProduto(op, produtoId);
        var l = lotes.bloquear(d.loteId(), op.empresaId()).orElseThrow(RegraException::ausente);
        return mover(l, d.deltaQuantidade(), d.tipo(), d.motivo().strip(), null, op, nomeOperador);
    }

    private MovimentoRegistrado resultadoManual(MovEstoque movimento) {
        movimentos.flush();
        return new MovimentoRegistrado(view(movimento), view(movimento.getLote()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Alocacao> alocar(Operador op, Map<UUID, Pedido> pedidos) {
        var ids = pedidos.keySet().stream().sorted().toList();
        var produtosBloqueados = new HashMap<UUID, Produto>();
        for (var id : ids) {
            var p = bloquearProduto(op, id);
            if (!p.isAtivo()) {
                throw RegraException.conflito("PRODUTO_INATIVO", "Produto inativo.");
            }
            var esperado = Valores.dinheiro(pedidos.get(id).precoEsperado(), false);
            if (esperado.compareTo(p.getPrecoVenda()) != 0) {
                throw RegraException.conflito("PRECO_DIVERGENTE",
                        "O preço vigente de um produto mudou. Revise os preços e confirme outra intenção.");
            }
            produtosBloqueados.put(id, p);
        }
        var plano = new ArrayList<Alocacao>();
        LocalDate hoje = hoje();
        for (var id : ids) {
            var pedido = pedidos.get(id);
            if (pedido.quantidade() <= 0) {
                throw RegraException.validacao("QUANTIDADE_INVALIDA", "Quantidade deve ser positiva.");
            }
            var preco = produtosBloqueados.get(id).getPrecoVenda();
            // O SQL bloqueia por ID; FEFO é aplicado somente após os locks.
            var disponiveis = new ArrayList<>(lotes.bloquearProduto(id, op.empresaId()));
            disponiveis.sort(Comparator.comparing((Lote l) -> l.getValidade(),
                    Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(l -> l.getId()));
            int restante = pedido.quantidade();
            for (var l : disponiveis) {
                if (!l.vendavel(hoje) || l.getSaldoAtual() <= 0) {
                    continue;
                }
                int qtd = Math.min(restante, l.getSaldoAtual());
                if (qtd <= 0) {
                    break;
                }
                plano.add(new Alocacao(UUID.randomUUID(), id, l.getId(), qtd, preco, l.getCustoUnitario()));
                restante -= qtd;
            }
            if (restante != 0) {
                throw RegraException.conflito("ESTOQUE_INSUFICIENTE", "Estoque vendável insuficiente.");
            }
        }
        return List.copyOf(plano);
    }

    /**
     * Executar depois de persistir os itens, na mesma transação que alocar.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void baixar(Operador op, List<Alocacao> plano) {
        baixar(op, plano, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void baixar(Operador op, List<Alocacao> plano, String nomeOperador) {
        var bloqueados = new HashMap<UUID, Lote>();
        plano.stream().map(Alocacao::loteId).distinct().sorted().forEach(id -> bloqueados.put(id,
                lotes.bloquear(id, op.empresaId()).orElseThrow(RegraException::ausente)));
        for (var a : plano) {
            var l = bloqueados.get(a.loteId());
            if (!l.vendavel(hoje())) {
                throw RegraException.conflito("LOTE_INDISPONIVEL", "Lote não vendável.");
            }
            mover(l, -a.quantidade(), Movimento.SAIDA, null, a.itemId(), op, nomeOperador);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void devolver(Operador op, List<Devolucao> itens, String motivo) {
        devolver(op, itens, motivo, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void devolver(Operador op, List<Devolucao> itens, String motivo, String nomeOperador) {
        op.exigirAdmin();
        var refs = new HashMap<UUID, UUID>();
        for (var i : itens) {
            refs.put(i.loteId(), lotes.produtoId(i.loteId(), op.empresaId()).orElseThrow(RegraException::ausente));
        }
        refs.values().stream().distinct().sorted().forEach(id -> bloquearProduto(op, id));
        var bloqueados = new HashMap<UUID, Lote>();
        refs.keySet().stream().sorted().forEach(id -> bloqueados.put(id,
                lotes.bloquear(id, op.empresaId()).orElseThrow(RegraException::ausente)));
        for (var i : itens) {
            mover(bloqueados.get(i.loteId()), i.quantidade(), Movimento.DEVOLUCAO, motivo, i.itemId(), op, nomeOperador);
        }
    }

    public Pagina<LoteView> listar(Operador op, UUID produto, LocalDate validadeInicio, LocalDate validadeFim, Integer saldoMin,
            int page, int size) {
        if (validadeInicio != null && validadeFim != null && validadeInicio.isAfter(validadeFim)) {
            throw RegraException.validacao("PERIODO_INVALIDO", "Período inválido.");
        }
        Specification<Lote> s = (r, q, cb) -> cb.equal(r.get("empresaId"), op.empresaId());
        if (produto != null) {
            s = s.and((r, q, cb) -> cb.equal(r.get("produto").get("id"), produto));
        }
        if (validadeInicio != null) {
            s = s.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("validade"), validadeInicio));
        }
        if (validadeFim != null) {
            s = s.and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("validade"), validadeFim));
        }
        if (saldoMin != null) {
            s = s.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("saldoAtual"), saldoMin));
        }
        return Pagina.de(lotes.findAll(s, Pagina.pedido(page, size)).map(EstoqueService::view));
    }

    public Pagina<MovimentoView> movimentacoes(Operador op, UUID lote, Instant inicio, Instant fim, int page, int size) {
        if (inicio != null && fim != null && inicio.isAfter(fim)) {
            throw RegraException.validacao("PERIODO_INVALIDO", "Período inválido.");
        }
        Specification<MovEstoque> s = (r, q, cb) -> cb.equal(r.get("empresaId"), op.empresaId());
        if (lote != null) {
            s = s.and((r, q, cb) -> cb.equal(r.get("lote").get("id"), lote));
        }
        if (inicio != null) {
            s = s.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("createdAt"), inicio));
        }
        if (fim != null) {
            s = s.and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("createdAt"), fim));
        }
        return Pagina.de(movimentos.findAll(s, Pagina.pedido(page, size)).map(EstoqueService::view));
    }

    private static MovimentoView view(MovEstoque m) {
        return new MovimentoView(m.getId(), m.getLote().getId(), m.getItemVendaId(), m.getUsuarioId(), m.getTipo(),
                m.getDeltaQuantidade(), m.getMotivo(), m.getCreatedAt(), m.getUsuarioNomeNoEvento());
    }

    private static Saldo saldo(SaldoProjection p) {
        return new Saldo(p.produtoId(), p.nome(), p.fisico(), p.vendavel());
    }

    public Pagina<Saldo> saldos(Operador op, UUID produto, int page, int size) {
        var p = Pagina.pedido(page, size);
        return Pagina.de(lotes.saldos(op.empresaId(), produto, hoje(), PageRequest.of(p.getPageNumber(), p.getPageSize(),
                Sort.by("id"))).map(EstoqueService::saldo));
    }

    public Pagina<Saldo> baixos(Operador op, int limite) {
        return Pagina.de(lotes.baixos(op.empresaId(), hoje(), limite, PageRequest.of(0, 20, Sort.by("id")))
                .map(EstoqueService::saldo));
    }

    public Pagina<LoteView> alertas(Operador op, boolean vencidos) {
        var hoje = hoje();
        Specification<Lote> s = (r, q, cb) -> cb.and(cb.equal(r.get("empresaId"), op.empresaId()),
                cb.greaterThan(r.get("saldoAtual"), 0),
                vencidos ? cb.lessThan(r.get("validade"), hoje) : cb.between(r.get("validade"), hoje,
                hoje.plusDays(7)));
        return Pagina.de(lotes.findAll(s, Pagina.pedido(0, 20)).map(EstoqueService::view));
    }
}
