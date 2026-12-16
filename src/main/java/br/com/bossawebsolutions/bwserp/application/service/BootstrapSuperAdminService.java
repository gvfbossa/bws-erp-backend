package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.validation.Validator;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BootstrapSuperAdminService {

    static final UUID CONTA_1 = UUID.fromString("00000000-0000-4000-8000-000000000011");
    static final UUID CONTA_2 = UUID.fromString("00000000-0000-4000-8000-000000000012");

    private final JdbcTemplate jdbc;
    private final EmpresaRepository empresas;
    private final AssinaturaRepository assinaturas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final Validator validator;

    public BootstrapSuperAdminService(JdbcTemplate jdbc, EmpresaRepository empresas, AssinaturaRepository assinaturas,
            UsuarioRepository usuarios, PasswordEncoder encoder, Validator validator) {
        this.jdbc = jdbc;
        this.empresas = empresas;
        this.assinaturas = assinaturas;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.validator = validator;
    }

    @Transactional
    public void provisionar(UsuariosDto.Criar primeira, UsuariosDto.Criar segunda) {
        validarIdentidade(primeira);
        validarIdentidade(segunda);
        if (UsuarioService.normalizar(primeira.email()).equals(UsuarioService.normalizar(segunda.email()))) {
            throw configuracaoInvalida();
        }

        BootstrapAdminService.bloquearBootstrap(jdbc);
        // Serializa a reserva com escritores de usuários, inclusive antes do primeiro provisionamento.
        jdbc.execute("lock table usuario in share row exclusive mode");

        var interna = empresas.findById(Empresa.ID_INICIAL);
        if (interna.isEmpty()) {
            var empresa = empresas.save(Empresa.inicial("Bossa Web Solutions"));
            assinaturas.saveAndFlush(Assinatura.interna(empresa));
        } else if (assinaturas.findByEmpresaId(Empresa.ID_INICIAL)
                .filter(a -> a.getModalidade() == ModalidadeAssinatura.INTERNA).isEmpty()) {
            throw configuracaoInvalida();
        }

        provisionarConta(CONTA_1, primeira);
        provisionarConta(CONTA_2, segunda);
    }

    private void validarIdentidade(UsuariosDto.Criar conta) {
        // Senhas só são exigidas e avaliadas quando o usuário ainda precisa ser criado.
        if (conta.perfil() != Perfil.SUPER_ADMIN
                || !validator.validateValue(UsuariosDto.Criar.class, "nome", conta.nome()).isEmpty()
                || !validator.validateValue(UsuariosDto.Criar.class, "email", conta.email()).isEmpty()) {
            throw configuracaoInvalida();
        }
    }

    private void provisionarConta(UUID id, UsuariosDto.Criar conta) {
        String email = UsuarioService.normalizar(conta.email());
        var existente = usuarios.findById(id);
        if (existente.isPresent()) {
            var usuario = existente.get();
            if (!usuario.isAtivo() || usuario.getPerfil() != Perfil.SUPER_ADMIN
                    || !Empresa.ID_INICIAL.equals(usuario.getEmpresaId()) || !usuario.getEmail().equals(email)
                    || !usuario.getNome().equals(conta.nome().strip())) {
                throw configuracaoInvalida();
            }
            return;
        }
        if (usuarios.existsByEmail(email) || !validator.validate(conta).isEmpty()
                || SenhaBcrypt.excedeLimite(conta.senha())) {
            throw configuracaoInvalida();
        }

        jdbc.update("""
                insert into email_reservado_plataforma (email, usuario_id) values (?, ?)
                on conflict (email) do nothing
                """, email, id);
        var dono = jdbc.queryForObject("select usuario_id from email_reservado_plataforma where email = ?",
                UUID.class, email);
        if (!id.equals(dono)) {
            throw configuracaoInvalida();
        }
        usuarios.saveAndFlush(Usuario.permanente(id, conta.nome(), email, encoder.encode(conta.senha())));
    }

    private static IllegalStateException configuracaoInvalida() {
        return new IllegalStateException("Configuração ou identidade permanente de plataforma inválida ou em conflito.");
    }
}
