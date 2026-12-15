package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoRegistrado;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Cancelar;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Confirmar;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Detalhe;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Estornar;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Intencao;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Receber;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Referencia;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Item;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Motivo;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.OperacaoComercial;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoOperacao;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.LoteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.OperacaoComercialRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.PagamentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.VendaRepository;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class OperacaoService {

    private final OperacaoComercialRepository repo;
    private final VendaRepository vendas;
    private final PagamentoRepository pagamentos;
    private final ClienteRepository clientes;
    private final ProdutoRepository produtos;
    private final LoteRepository lotes;
    private final VendaService comercial;
    private final EstoqueService estoque;
    private final UsuarioService usuarios;
    private final JsonMapper json;
    private final Clock clock;
    private final TransactionTemplate tx;

    public OperacaoService(OperacaoComercialRepository repo, VendaRepository vendas, PagamentoRepository pagamentos,
            ClienteRepository clientes, ProdutoRepository produtos, LoteRepository lotes, VendaService comercial,
            EstoqueService estoque, UsuarioService usuarios, JsonMapper json, Clock clock,
            PlatformTransactionManager tm) {
        this.repo = repo;
        this.vendas = vendas;
        this.pagamentos = pagamentos;
        this.clientes = clientes;
        this.produtos = produtos;
        this.lotes = lotes;
        this.comercial = comercial;
        this.estoque = estoque;
        this.usuarios = usuarios;
        this.json = json;
        this.clock = clock;
        tx = new TransactionTemplate(tm);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Referencia preparar(Operador op, String chave, Intencao d) {
        return referencia(registrar(op, Idempotencia.chave(chave), normalizar(d)));
    }

    public <T> Resultado<T> executar(Operador op, String chave, Intencao d, Class<T> resposta) {
        var preparada = registrar(op, Idempotencia.chave(chave), normalizar(d));
        return tx.execute(status -> {
            // O lock do usuário também serializa preparação e execução da sua chave.
            String nomeOperador = usuarios.bloquearOperador(op);
            var operacao = obter(op, preparada.getId());
            verificarAcesso(op, operacao.getTipo(), operacao.getVendaId(), operacao.getPagamentoId());
            if (operacao.getConcluidaEm() != null) {
                return new Resultado<>(json.readValue(operacao.getResultado(), resposta), true);
            }
            var resultado = aplicar(op, operacao.getChave(), lerIntencao(operacao), nomeOperador);
            UUID movimentoId = resultado.valor() instanceof MovimentoRegistrado registro
                    ? registro.movimento().id() : null;
            operacao.concluir(json.writeValueAsString(resultado.valor()), movimentoId, clock.instant());
            return new Resultado<>(resposta.cast(resultado.valor()), resultado.repetido());
        });
    }

    private OperacaoComercial registrar(Operador op, String chave, Intencao d) {
        String conteudo = json.writerFor(Intencao.class).writeValueAsString(d);
        if (conteudo.getBytes(StandardCharsets.UTF_8).length > 32768) {
            throw RegraException.validacao("INTENCAO_INVALIDA", "Conteúdo da intenção excede o limite.");
        }
        String hash = Idempotencia.resumo("v1:" + conteudo);
        return tx.execute(status -> {
            usuarios.bloquearOperador(op);
            verificarAcesso(op, d.escopo(), d.vendaId(), d.pagamentoId());
            return repo.findByEmpresaIdAndUsuarioIdAndTipoAndVendaIdAndPagamentoIdAndChave(
                    op.empresaId(), op.id(), d.escopo(), d.vendaId(), d.pagamentoId(), chave).map(anterior -> {
                        Idempotencia.comparar(anterior.getPayloadHash(), hash);
                        return anterior;
                    }).orElseGet(() -> {
                        // Uma chave legada já concluída pertence ao conteúdo original.
                        switch (d) {
                            case Confirmar v -> comercial.validarChaveExistente(op, chave, v.dados());
                            case Receber r -> comercial.validarChaveExistente(op, r.vendaId(), chave, r.dados());
                            default -> { }
                        }
                        verificarReferencias(op.empresaId(), d);
                        return repo.save(new OperacaoComercial(op.empresaId(), op.id(), d.escopo(), d.vendaId(),
                                d.pagamentoId(), chave, hash, conteudo, clock.instant()));
                    });
        });
    }

    private void verificarReferencias(UUID empresaId, Intencao d) {
        boolean validas = switch (d) {
            case Confirmar(var venda) -> {
                var ids = venda.itens().stream().map(Item::produtoId).toList();
                yield (venda.clienteId() == null || clientes.existsByEmpresaIdAndId(empresaId, venda.clienteId()))
                        && produtos.countByEmpresaIdAndIdIn(empresaId, ids) == ids.size();
            }
            case Entrada(var entrada) -> produtos.countByEmpresaIdAndIdIn(empresaId, List.of(entrada.produtoId()))
                    == 1;
            case Ajuste(var ajuste) -> lotes.existsByEmpresaIdAndId(empresaId, ajuste.loteId());
            case Cancelar ignorada -> true;
            case Estornar ignorada -> true;
            case Receber ignorada -> true;
        };
        if (!validas) {
            throw RegraException.ausente();
        }
    }

    private Intencao normalizar(Intencao d) {
        return switch (d) {
            case Confirmar v -> new Confirmar(comercial.normalizar(v.dados()));
            case Receber r -> new Receber(r.vendaId(), new PagamentoDto.Criar(r.dados().forma(),
                    Valores.dinheiro(r.dados().valor(), false)));
            case Cancelar c -> new Cancelar(c.vendaId(), new Motivo(c.dados().motivo().strip()));
            case Estornar e -> new Estornar(e.vendaId(), e.pagamentoId(), new Motivo(e.dados().motivo().strip()));
            case Entrada(var e) -> new Entrada(new EstoqueDto.Entrada(
                    e.produtoId(), e.codigoLote().strip(), e.fabricacao(), e.validade(),
                    Valores.dinheiro(e.custoUnitario(), true), e.quantidade()));
            case Ajuste(var a) -> new Ajuste(new EstoqueDto.Ajuste(
                    a.loteId(), a.deltaQuantidade(), a.motivo().strip(), a.tipo()));
        };
    }

    private Resultado<?> aplicar(Operador op, String chave, Intencao d, String nomeOperador) {
        return switch (d) {
            case Confirmar v -> comercial.criar(op, chave, v.dados());
            case Receber r -> comercial.receber(op, r.vendaId(), chave, r.dados());
            case Cancelar c -> new Resultado<>(comercial.cancelar(op, c.vendaId(), c.dados().motivo()), false);
            case Estornar e -> new Resultado<>(comercial.estornar(op, e.vendaId(), e.pagamentoId(),
                    e.dados().motivo()), false);
            case Entrada e -> new Resultado<>(estoque.entradaManual(op, e.dados(), nomeOperador), false);
            case Ajuste a -> new Resultado<>(estoque.ajusteManual(op, a.dados(), nomeOperador), false);
        };
    }

    private void verificarAcesso(Operador op, TipoOperacao tipo, UUID vendaId, UUID pagamentoId) {
        if (tipo != TipoOperacao.VENDA && tipo != TipoOperacao.RECEBIMENTO) {
            op.exigirAdmin();
        }
        if (vendaId != null) {
            var autor = vendas.autor(vendaId, op.empresaId()).orElseThrow(RegraException::ausente);
            op.exigirDono(autor);
        }
        if (pagamentoId != null && !pagamentos.existsByEmpresaIdAndVendaIdAndId(op.empresaId(), vendaId, pagamentoId)) {
            throw RegraException.ausente();
        }
    }

    private OperacaoComercial obter(Operador op, UUID id) {
        return repo.findByIdAndEmpresaIdAndUsuarioId(id, op.empresaId(), op.id()).orElseThrow(RegraException::ausente);
    }

    @Transactional(readOnly = true)
    public Detalhe consultar(Operador op, UUID id) {
        var encontrada = obter(op, id);
        verificarAcesso(op, encontrada.getTipo(), encontrada.getVendaId(), encontrada.getPagamentoId());
        return new Detalhe(referencia(encontrada), encontrada.getVersaoConteudo(), lerIntencao(encontrada),
                encontrada.getResultado());
    }

    @Transactional(readOnly = true)
    public Pagina<Referencia> listar(Operador op, String chave, int page, int size) {
        Specification<OperacaoComercial> filtro = (r, q, cb) -> cb.and(cb.equal(r.get("empresaId"), op.empresaId()),
                cb.equal(r.get("usuarioId"), op.id()));
        if (chave != null) {
            String validada = Idempotencia.chave(chave);
            filtro = filtro.and((r, q, cb) -> cb.equal(r.get("chave"), validada));
        }
        if (!op.admin()) {
            filtro = filtro.and((r, q, cb) -> {
                var vendaPropria = q.subquery(UUID.class);
                var venda = vendaPropria.from(Venda.class);
                vendaPropria.select(venda.get("id")).where(cb.equal(venda.get("id"), r.get("vendaId")),
                        cb.equal(venda.get("empresaId"), op.empresaId()), cb.equal(venda.get("usuarioId"), op.id()));
                return cb.or(cb.equal(r.get("tipo"), TipoOperacao.VENDA),
                        cb.and(cb.equal(r.get("tipo"), TipoOperacao.RECEBIMENTO), cb.exists(vendaPropria)));
            });
        }
        return Pagina.de(repo.findAll(filtro, Pagina.pedido(page, size)).map(OperacaoService::referencia));
    }

    private Intencao lerIntencao(OperacaoComercial operacao) {
        if (operacao.getVersaoConteudo() != 1) {
            throw new IllegalStateException("Versão do conteúdo comercial desconhecida.");
        }
        return json.readValue(operacao.getConteudo(), Intencao.class);
    }

    private static Referencia referencia(OperacaoComercial o) {
        return new Referencia(o.getId(), o.getChave(), o.getTipo(), o.getVendaId(), o.getPagamentoId(),
                o.getCreatedAt(), o.getConcluidaEm());
    }
}
