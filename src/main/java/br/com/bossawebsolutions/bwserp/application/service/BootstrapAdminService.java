package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.util.UUID;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BootstrapAdminService {

    private static final long LOCK_ID = 0x425753455250L;

    private static final String CONFIGURATION_ERROR = "Configuração obrigatória do administrador inicial inválida.";

    private final JdbcTemplate jdbcTemplate;

    private final UsuarioRepository usuarios;

    private final PasswordEncoder passwordEncoder;

    private final Validator validator;

    public BootstrapAdminService(JdbcTemplate jdbcTemplate, UsuarioRepository usuarios,
            PasswordEncoder passwordEncoder, Validator validator) {
        this.jdbcTemplate = jdbcTemplate;
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Transactional
    public void criarAdministradorSeNecessario(String nome, String email, String senha) {
        bloquearBootstrap();

        if (usuarios.existsByPerfilAndAtivoTrue(Perfil.ADMIN)) {
            return;
        }

        var dados = new UsuariosDto.Criar(nome, email, senha, Perfil.ADMIN);
        if (!validator.validate(dados).isEmpty() || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(CONFIGURATION_ERROR);
        }

        String emailNormalizado = UsuarioService.normalizar(email);
        if (usuarios.findByEmail(emailNormalizado).isPresent()) {
            throw new IllegalStateException(CONFIGURATION_ERROR);
        }

        var administrador = new Usuario(nome.strip(), emailNormalizado, passwordEncoder.encode(senha), Perfil.ADMIN,
                null);
        usuarios.saveAndFlush(administrador);
    }

    private void bloquearBootstrap() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement("select pg_advisory_xact_lock(?)")) {
                statement.setLong(1, LOCK_ID);
                statement.execute();
            }
            return null;
        });
    }
}
