package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.mapper.ProdutoMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProdutoService {

    private final ProdutoRepository repo;

    private final ProdutoMapper mapper;

    public ProdutoService(ProdutoRepository repo, ProdutoMapper mapper) {
        this.repo = repo;
        this.mapper = mapper;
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
        op.exigirAdmin();
        var e = new Produto(op.empresaId(), d.sku(), d.nome(), d.descricao(), d.pesoGramas(), d.precoVenda(), d.perecivel(), op.id());
        return mapper.view(repo.saveAndFlush(e));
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
