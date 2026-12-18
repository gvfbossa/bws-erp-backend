package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.mapper.ProdutoMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(readOnly = true)
public class ProdutoService {

    private final ProdutoRepository repo;

    private final ProdutoMapper mapper;

    private final EstoqueService estoque;

    private final UsuarioService usuarios;

    private final JsonMapper json;

    public ProdutoService(ProdutoRepository repo, ProdutoMapper mapper, EstoqueService estoque, UsuarioService usuarios,
            JsonMapper json) {
        this.repo = repo;
        this.mapper = mapper;
        this.estoque = estoque;
        this.usuarios = usuarios;
        this.json = json;
    }

    public Produto obter(Operador op, UUID id) {
        return repo.findByIdAndEmpresaId(id, op.empresaId()).orElseThrow(RegraException::ausente);
    }

    public ProdutoDto.View consultar(Operador op, UUID id) {
        return mapper.view(obter(op, id));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Produto bloquear(Operador op, UUID id) {
        return repo.bloquear(id, op.empresaId()).orElseThrow(RegraException::ausente);
    }

    public Pagina<ProdutoDto.View> listar(Operador op, String nome, Boolean ativo, int page, int size) {
        Specification<Produto> spec = (root, q, cb) -> cb.equal(root.get("empresaId"), op.empresaId());
        if (nome != null && !nome.isBlank()) {
            String termo = nome.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
            spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("nome")), "%" + termo + "%", '!'));
        }
        if (ativo != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("ativo"), ativo));
        }
        return Pagina.de(repo.findAll(spec, Pagina.pedido(page, size)).map(mapper::view));
    }

    @Transactional
    public ProdutoDto.View criar(Operador op, ProdutoDto.Criar d) {
        return criar(op, null, d).valor();
    }

    @Transactional
    public Resultado<ProdutoDto.View> criar(Operador op, String chave, ProdutoDto.Criar d) {
        op.exigirAdmin();
        if (chave == null && d.estoqueInicial() == null) {
            var produto = new Produto(op.empresaId(), d.sku(), d.nome(), d.descricao(), d.pesoGramas(),
                    d.precoVenda(), d.perecivel(), op.id());
            return new Resultado<>(mapper.view(repo.saveAndFlush(produto)), false);
        }

        String chaveValidada = Idempotencia.chave(chave);
        var estoqueInicial = normalizar(d.estoqueInicial());
        var dados = new ProdutoDto.Criar(d.sku().strip().toUpperCase(Locale.ROOT), d.nome().strip(), d.descricao(),
                d.pesoGramas(), Valores.dinheiro(d.precoVenda(), false), d.perecivel(), estoqueInicial);
        String hash = Idempotencia.resumo("v1:" + json.writeValueAsString(dados));
        // O lock do operador serializa a consulta e o registro da mesma chave até o commit.
        String nomeOperador = usuarios.bloquearOperador(op);
        var anterior = repo.findByEmpresaIdAndCreatedByAndChaveCadastro(op.empresaId(), op.id(), chaveValidada);
        if (anterior.isPresent()) {
            var produto = anterior.get();
            Idempotencia.comparar(produto.getCadastroHash(), hash);
            return new Resultado<>(mapper.view(produto), true);
        }

        var produto = repo.saveAndFlush(new Produto(op.empresaId(), dados.sku(), dados.nome(), dados.descricao(),
                dados.pesoGramas(), dados.precoVenda(), dados.perecivel(), op.id(), chaveValidada, hash));
        if (estoqueInicial != null) {
            String codigo = estoqueInicial.codigoLote();
            if (codigo == null) {
                codigo = "INICIAL-" + produto.getId();
            }
            estoque.entradaManual(op, new Entrada(produto.getId(), codigo, estoqueInicial.fabricacao(),
                    estoqueInicial.validade(), estoqueInicial.custoUnitario(), estoqueInicial.quantidade()), nomeOperador);
        }
        return new Resultado<>(mapper.view(produto), false);
    }

    private ProdutoDto.EstoqueInicial normalizar(ProdutoDto.EstoqueInicial inicial) {
        if (inicial == null) {
            return null;
        }
        String codigo = inicial.codigoLote();
        if (codigo != null && codigo.isBlank()) {
            throw RegraException.validacao("CODIGO_LOTE_INVALIDO", "Informe o código do lote ou omita o campo.");
        }
        if (inicial.quantidade() == null) {
            throw RegraException.validacao("QUANTIDADE_INVALIDA", "Informe a quantidade inicial.");
        }
        return new ProdutoDto.EstoqueInicial(inicial.quantidade(), Valores.dinheiro(inicial.custoUnitario(), true),
                codigo == null ? null : codigo.strip(), inicial.fabricacao(), inicial.validade());
    }

    @Transactional
    public ProdutoDto.View editar(Operador op, UUID id, ProdutoDto.Editar d) {
        op.exigirAdmin();
        var e = bloquear(op, id);
        e.atualizar(d.nome(), d.sku(), d.precoVenda(), d.descricao(), d.pesoGramas(), d.perecivel(), d.ativo(),
                op.id());
        return mapper.view(e);
    }
}
