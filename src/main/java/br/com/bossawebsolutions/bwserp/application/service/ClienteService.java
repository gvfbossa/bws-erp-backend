package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.mapper.ClienteMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ClienteService {

    private final ClienteRepository repo;

    private final ClienteMapper mapper;

    public ClienteService(ClienteRepository repo, ClienteMapper mapper) {
        this.repo = repo;
        this.mapper = mapper;
    }

    public Cliente obter(Operador op, UUID id) {
        return repo.findByIdAndEmpresaId(id, op.empresaId()).orElseThrow(RegraException::ausente);
    }

    public ClienteDto.View consultar(Operador op, UUID id) {
        return mapper.view(obter(op, id));
    }

    public Pagina<ClienteDto.View> listar(Operador op, String nome, Boolean ativo, int page, int size) {
        Specification<Cliente> spec = (root, q, cb) -> cb.equal(root.get("empresaId"), op.empresaId());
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
    public ClienteDto.View criar(Operador op, ClienteDto.Criar d) {
        var e = new Cliente(op.empresaId(), d.nome(), d.documento(), d.telefone(), d.tipo(), op.id());
        return mapper.view(repo.saveAndFlush(e));
    }

    @Transactional
    public ClienteDto.View editar(Operador op, UUID id, ClienteDto.Editar d) {
        if (d.version() == null || d.version() < 0) {
            throw RegraException.validacao("VERSAO_INVALIDA", "Informe uma versão não negativa.");
        }
        var e = obter(op, id);
        e.atualizar(d.version(), d.nome(), d.documento(), d.telefone(), d.tipo(), d.ativo(), op.id());
        // O JPA verifica a versão no UPDATE e atualiza e.version antes de montar a resposta.
        repo.flush();
        return mapper.view(e);
    }
}
