package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ContaAReceberDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Devolucao;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Pedido;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Criar;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Indicadores;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Item;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.ItemView;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Lista;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.View;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.ItemVenda;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class VendaService {

    private final VendaRepository repo;

    private final UsuarioService usuarios;

    private final ClienteService clientes;

    private final EstoqueService estoque;

    private final RecebimentosService recebimentos;

    private final Clock clock;

    private final TransactionTemplate tx;

    public VendaService(VendaRepository repo, UsuarioService usuarios, ClienteService clientes, EstoqueService estoque,
            RecebimentosService recebimentos, Clock clock, PlatformTransactionManager tm) {
        this.repo = repo;
        this.usuarios = usuarios;
        this.clientes = clientes;
        this.estoque = estoque;
        this.recebimentos = recebimentos;
        this.clock = clock;
        tx = new TransactionTemplate(tm);
    }

    private Map<UUID, Pedido> agrupar(Criar d) {
        var pedidos = new TreeMap<UUID, Pedido>();
        for (var i : d.itens()) {
            if (i.quantidade() <= 0) {
                throw RegraException.validacao("QUANTIDADE_INVALIDA", "Quantidade deve ser positiva.");
            }
            var preco = Valores.dinheiro(i.precoEsperado(), false);
            var anterior = pedidos.get(i.produtoId());
            if (anterior != null && !Objects.equals(anterior.precoEsperado(), preco)) {
                throw RegraException.validacao("PRECOS_DIVERGENTES",
                        "Itens do mesmo produto devem usar o mesmo preço.");
            }
            pedidos.put(i.produtoId(), new Pedido(Valores.somar(anterior == null ? 0 : anterior.quantidade(),
                    i.quantidade()), preco));
        }
        return pedidos;
    }

    private String hash(Criar d, Map<UUID, Pedido> itens, boolean legadoCatalogo) {
        StringBuilder s = new StringBuilder().append(d.clienteId()).append('|').append(d.canal());
        itens.forEach((id, p) -> s.append('|').append(id).append(':').append(p.quantidade()).append(':')
                .append(legadoCatalogo ? "catalogo" : p.precoEsperado().toPlainString()));
        if (d.pagamentoInicial() != null) {
            s.append("|pagamento:").append(recebimentos.hash(d.pagamentoInicial()));
        }
        return Idempotencia.resumo(s.toString());
    }

    Criar normalizar(Criar d) {
        var itens = agrupar(d).entrySet().stream()
                .map(e -> new Item(e.getKey(), e.getValue().quantidade(), e.getValue().precoEsperado())).toList();
        var inicial = d.pagamentoInicial();
        return new Criar(d.clienteId(), d.canal(), itens, inicial == null ? null
                : new PagamentoDto.Criar(inicial.forma(), Valores.dinheiro(inicial.valor(), false)));
    }

    private void compararVenda(Venda original, Criar d, Map<UUID, Pedido> pedidos, String resumo) {
        if (original.getPayloadHash().equals(hash(d, pedidos, true)) && original.getItens().stream().allMatch(i -> {
            var pedido = pedidos.get(i.getProdutoId());
            return pedido != null && i.getValorUnitario().compareTo(pedido.precoEsperado()) == 0;
        })) {
            return;
        }
        Idempotencia.comparar(original.getPayloadHash(), resumo);
    }

    void validarChaveExistente(Operador op, String chave, Criar d) {
        repo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(op.empresaId(), op.id(), chave).ifPresent(original -> {
            var pedidos = agrupar(d);
            compararVenda(original, d, pedidos, hash(d, pedidos, false));
        });
    }

    void validarChaveExistente(Operador op, UUID venda, String chave, PagamentoDto.Criar d) {
        recebimentos.repeticao(venda, op, chave, d);
    }

    public Resultado<View> criar(Operador op, String key, Criar d) {
        String chave = Idempotencia.chave(key);
        var pedidos = agrupar(d);
        String resumo = hash(d, pedidos, false);
        boolean transacaoExterna = TransactionSynchronizationManager.isActualTransactionActive();
        try {
            return tx.execute(status -> {
                // Serializa as chaves por usuário antes de consultar; a constraint é a última defesa.
                String nomeOperador = usuarios.bloquearOperador(op);
                var anterior = repo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(
                        op.empresaId(), op.id(), chave);
                if (anterior.isPresent()) {
                    compararVenda(anterior.get(), d, pedidos, resumo);
                    return new Resultado<>(view(anterior.get()), true);
                }
                if (d.clienteId() != null && !clientes.obter(op, d.clienteId()).isAtivo()) {
                    throw RegraException.conflito("CLIENTE_INATIVO", "Cliente inativo.");
                }
                var alocacoes = estoque.alocar(op, pedidos);
                var v = new Venda(op.empresaId(), op.id(), d.clienteId(), d.canal(), clock.instant(), chave, resumo,
                        nomeOperador);
                for (var a : alocacoes) {
                    var i = new ItemVenda(a.itemId(), v, a.produtoId(), a.loteId(), a.quantidade(), a.valorUnitario(),
                            a.custoUnitario(), op.id());
                    v.adicionarItem(i);
                }
                if (v.getItens().isEmpty()) {
                    throw RegraException.validacao("ITENS_OBRIGATORIOS", "Informe itens da venda.");
                }
                BigDecimal inicial = d.pagamentoInicial() == null ? Valores.ZERO : Valores.dinheiro(d.pagamentoInicial()
                        .valor(), false);
                if (inicial.compareTo(v.getValorTotal()) > 0) {
                    throw RegraException.conflito("PAGAMENTO_EXCEDENTE", "Recebimento excede o total.");
                }
                if (v.getClienteId() == null && inicial.compareTo(v.getValorTotal()) != 0) {
                    throw RegraException.conflito("CLIENTE_OBRIGATORIO",
                            "Venda sem pagamento integral exige cliente identificado.");
                }
                repo.saveAndFlush(v);
                estoque.baixar(op, alocacoes, nomeOperador);
                if (d.pagamentoInicial() != null) {
                    recebimentos.receber(v.getId(), v.getValorTotal(), true, v.getClienteId() != null, op,
                            "inicial:" + v.getId(), d.pagamentoInicial(), nomeOperador);
                }
                return new Resultado<>(view(v), false);
            });
        } catch (DataIntegrityViolationException e) {
            if (transacaoExterna) {
                throw e;
            }
            // Nova transação: a tentativa que violou a constraint já foi revertida.
            return tx.execute(status -> {
                var original = repo.findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(
                        op.empresaId(), op.id(), chave)
                        .orElseThrow(() -> RegraException.conflito("CONFLITO", "Conflito ao registrar venda."));
                compararVenda(original, d, pedidos, resumo);
                return new Resultado<>(view(original), true);
            });
        }
    }

    private Venda obter(Operador op, UUID id, boolean lock) {
        var v = (lock ? repo.bloquear(id, op.empresaId()) : repo.findByIdAndEmpresaId(id, op.empresaId()))
                .orElseThrow(RegraException::ausente);
        op.exigirDono(v.getUsuarioId());
        return v;
    }

    private PagamentoDto.Resumo financeiro(Venda v) {
        var f = recebimentos.resumo(v.getEmpresaId(), v.getId(), v.getValorTotal());
        return v.getStatus() == StatusVenda.CANCELADA ? new PagamentoDto.Resumo(f.totalPago(), Valores.ZERO, f.status(),
                f.pagamentos()) : f;
    }

    private View view(Venda v) {
        return new View(v.getId(), v.getUsuarioId(), v.getClienteId(), v.getDataVenda(), v.getCanal(), v.getStatus(),
                v.getValorTotal(), v.getItens().stream().map(i -> new ItemView(i.getId(), i.getProdutoId(),
                i.getLoteId(), i.getQuantidade(), i.getValorUnitario(), i.getCustoUnitarioSnapshot())).toList(),
                financeiro(v), v.getMotivoCancelamento(), v.getCanceladaEm(), v.getCanceladaPor(),
                v.getUsuarioNomeNoEvento(), v.getCanceladaPorNomeNoEvento());
    }

    @Transactional(readOnly = true)
    public View consultar(Operador op, UUID id) {
        return view(obter(op, id, false));
    }

    @Transactional(readOnly = true)
    public Pagina<Lista> listar(Operador op, LocalDate inicio, LocalDate fim, Canal canal, StatusVenda status,
            UUID cliente, int page, int size) {
        if (inicio != null && fim != null && inicio.isAfter(fim)) {
            throw RegraException.validacao("PERIODO_INVALIDO", "Período inválido.");
        }
        Specification<Venda> s = (r, q, cb) -> cb.equal(r.get("empresaId"), op.empresaId());
        if (!op.admin()) {
            s = s.and((r, q, cb) -> cb.equal(r.get("usuarioId"), op.id()));
        }
        if (inicio != null) {
            var instante = inicio.atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
            s = s.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("dataVenda"), instante));
        }
        if (fim != null) {
            var instante = fim.plusDays(1).atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
            s = s.and((r, q, cb) -> cb.lessThan(r.get("dataVenda"), instante));
        }
        if (canal != null) {
            s = s.and((r, q, cb) -> cb.equal(r.get("canal"), canal));
        }
        if (status != null) {
            s = s.and((r, q, cb) -> cb.equal(r.get("status"), status));
        }
        if (cliente != null) {
            s = s.and((r, q, cb) -> cb.equal(r.get("clienteId"), cliente));
        }
        var pagina = repo.findAll(s, Pagina.pedido(page, size));
        var totais = recebimentos.totaisRecebidos(op.empresaId(), pagina.getContent().stream().map(Venda::getId).toList());
        return Pagina.de(pagina.map(v -> {
            var pago = totais.getOrDefault(v.getId(), Valores.ZERO);
            var saldo = v.getStatus() == StatusVenda.CANCELADA ? Valores.ZERO : v.getValorTotal().subtract(pago);
            return new Lista(v.getId(), v.getUsuarioId(), v.getClienteId(), v.getDataVenda(), v.getCanal(),
                    v.getStatus(), v.getValorTotal(), pago, saldo, RecebimentosService.statusFinanceiro(pago,
                    v.getValorTotal()), v.getUsuarioNomeNoEvento());
        }));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Pagina<ContaAReceberDto> contasAReceber(Operador op, UUID cliente, StatusFinanceiro status,
            int page, int size) {
        if (status == StatusFinanceiro.PAGO) {
            throw RegraException.validacao("STATUS_FINANCEIRO_INVALIDO", "Informe PENDENTE ou PARCIAL.");
        }
        var pagina = Pagina.pedido(page, size);
        UUID dono = op.admin() ? null : op.id();
        Boolean parcial = status == null ? null : status == StatusFinanceiro.PARCIAL;
        return Pagina.de(repo.contasAReceber(op.empresaId(), dono, cliente, parcial, pagina).map(conta -> {
            var pago = conta.totalPago().setScale(2);
            var total = conta.valorTotal();
            return new ContaAReceberDto(conta.vendaId(), conta.clienteId(), conta.clienteNome(), conta.dataVenda(),
                    total, pago, total.subtract(pago), RecebimentosService.statusFinanceiro(pago, total));
        }));
    }

    public Resultado<PagamentoDto.View> receber(Operador op, UUID id, String key, PagamentoDto.Criar d) {
        String chave = Idempotencia.chave(key);
        boolean transacaoExterna = TransactionSynchronizationManager.isActualTransactionActive();
        try {
            return tx.execute(status -> {
                String nomeOperador = usuarios.bloquearOperador(op);
                var venda = obter(op, id, true);
                return recebimentos.receber(venda.getId(), venda.getValorTotal(),
                        venda.getStatus() == StatusVenda.CONFIRMADA, venda.getClienteId() != null, op, chave, d,
                        nomeOperador);
            });
        } catch (DataIntegrityViolationException e) {
            if (transacaoExterna) {
                throw e;
            }
            return tx.execute(status -> {
                var venda = obter(op, id, true);
                var original = recebimentos.repeticao(venda.getId(), op, chave, d)
                        .orElseThrow(() -> RegraException.conflito("CONFLITO", "Conflito ao registrar pagamento."));
                return new Resultado<>(original, true);
            });
        }
    }

    public PagamentoDto.View estornar(Operador op, UUID id, UUID pagamento, String motivo) {
        op.exigirAdmin();
        return tx.execute(status -> {
            String nomeOperador = usuarios.bloquearOperador(op);
            var v = obter(op, id, true);
            return recebimentos.estornar(v.getId(), pagamento, op, motivo, nomeOperador);
        });
    }

    public View cancelar(Operador op, UUID id, String motivo) {
        op.exigirAdmin();
        if (motivo == null || motivo.isBlank()) {
            throw RegraException.validacao("MOTIVO_OBRIGATORIO", "Informe o motivo.");
        }
        return tx.execute(status -> {
            String nomeOperador = usuarios.bloquearOperador(op);
            var v = obter(op, id, true);
            if (v.getStatus() == StatusVenda.CANCELADA) {
                return view(v);
            }
            if (recebimentos.totalRecebido(op.empresaId(), v.getId()).signum() != 0) {
                throw RegraException.conflito("VENDA_COM_PAGAMENTOS", "Estorne os pagamentos antes do cancelamento.");
            }
            estoque.devolver(op, v.getItens().stream().map(i -> new Devolucao(i.getId(), i.getLoteId(),
                    i.getQuantidade())).toList(), motivo.strip(), nomeOperador);
            v.cancelar(motivo.strip(), clock.instant(), op.id(), nomeOperador);
            return view(v);
        });
    }

    @Transactional(readOnly = true)
    public Indicadores indicadores(Operador op, Instant inicio, Instant fim) {
        UUID dono = op.admin() ? null : op.id();
        var receita = repo.faturamento(op.empresaId(), inicio, fim, dono).setScale(2);
        var custo = repo.custo(op.empresaId(), inicio, fim, dono).setScale(2);
        var recebidoNoPeriodo = repo.recebimentos(op.empresaId(), inicio, fim, dono).setScale(2);
        var saldoAReceber = repo.totalConfirmado(op.empresaId(), dono)
                .subtract(repo.totalRecebido(op.empresaId(), dono)).setScale(2);
        return new Indicadores(receita, recebidoNoPeriodo, saldoAReceber, custo, receita.subtract(custo));
    }
}
