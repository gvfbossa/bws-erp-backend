package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UsuarioService {

    private final UsuarioRepository repo;

    private final PasswordEncoder encoder;

    private final UsuarioMapper mapper;

    private final SessaoRepository sessoes;

    private final Clock clock;

    public UsuarioService(UsuarioRepository repo, PasswordEncoder encoder, UsuarioMapper mapper,
            SessaoRepository sessoes, Clock clock) {
        this.repo = repo;
        this.encoder = encoder;
        this.mapper = mapper;
        this.sessoes = sessoes;
        this.clock = clock;
    }

    public static String normalizar(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private Usuario ativo(Operador op) {
        var u = repo.findByIdAndEmpresaId(op.id(), op.empresaId()).orElseThrow(() -> new AutenticacaoException("NAO_AUTENTICADO",
                "Autenticação necessária."));
        if (!u.isAtivo()) {
            throw new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária.");
        }
        return u;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String bloquearOperador(Operador op) {
        var u = repo.bloquear(op.id(), op.empresaId()).orElseThrow(RegraException::ausente);
        if (!u.isAtivo() || u.getPerfil() != op.perfil()) {
            throw RegraException.proibido();
        }
        return u.getNome();
    }

    public UsuariosDto.UsuarioView me(Operador op) {
        return mapper.view(ativo(op));
    }

    public Pagina<UsuariosDto.UsuarioView> listar(Operador op, int page, int size) {
        op.exigirAdmin();
        return Pagina.de(repo.findAll((r, q, cb) -> cb.equal(r.get("empresaId"), op.empresaId()),
                Pagina.pedido(page, size)).map(mapper::view));
    }

    @Transactional
    public UsuariosDto.UsuarioView criar(Operador op, UsuariosDto.Criar d) {
        op.exigirAdmin();
        if (d.perfil() == Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
        String email = normalizar(d.email());
        if (d.senha().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw RegraException.validacao("SENHA_INVALIDA", "Senha excede 72 bytes UTF-8.");
        }
        bloquearOperador(op);
        if (repo.emailReservado(email) || repo.existsByEmail(email)) {
            throw RegraException.conflito("EMAIL_DUPLICADO", "Email já cadastrado.");
        }
        var u = new Usuario(op.empresaId(), d.nome(), email, encoder.encode(d.senha()), d.perfil(), op.id());
        return mapper.view(repo.saveAndFlush(u));
    }

    @Transactional
    public UsuariosDto.UsuarioView editar(Operador op, UUID id, UsuariosDto.Editar d) {
        op.exigirAdmin();
        var todos = repo.bloquearEmpresa(op.empresaId());
        var operadorAtual = todos.stream().filter(x -> x.getId().equals(op.id())).findFirst()
                .orElseThrow(RegraException::proibido);
        if (!operadorAtual.isAtivo() || operadorAtual.getPerfil() != Perfil.ADMIN) {
            throw RegraException.proibido();
        }
        var u = todos.stream().filter(x -> x.getId().equals(id)).findFirst().orElseThrow(RegraException::ausente);
        if (u.getPerfil() == Perfil.SUPER_ADMIN || d.perfil() == Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
        boolean removendo = u.isAtivo() && u.getPerfil() == Perfil.ADMIN && (Boolean.FALSE.equals(d.ativo())
                || (d.perfil() != null && d.perfil() != Perfil.ADMIN));
        if (removendo && todos.stream().filter(x -> x.isAtivo() && x.getPerfil() == Perfil.ADMIN).count() == 1) {
            throw RegraException.conflito("ULTIMO_ADMIN", "Preserve ao menos um administrador ativo.");
        }
        boolean revogar = (d.ativo() != null && !d.ativo())
                || (d.perfil() != null && d.perfil() != u.getPerfil());
        u.atualizar(d.nome(), d.perfil(), d.ativo(), op.id());
        if (revogar) {
            sessoes.revogarTodas(op.empresaId(), u.getId(), clock.instant());
        }
        return mapper.view(u);
    }
}
