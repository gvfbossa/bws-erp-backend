package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class BootstrapSuperAdminServiceTest {

    private static final ValidatorFactory VALIDATOR = Validation.buildDefaultValidatorFactory();

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final BootstrapSuperAdminService service = new BootstrapSuperAdminService(jdbc, empresas, assinaturas,
            usuarios, encoder, VALIDATOR.getValidator());

    private final UsuariosDto.Criar primeira = new UsuariosDto.Criar("Plataforma sintética um", "um@example.invalid",
            "Senha1!sintetica-um", Perfil.SUPER_ADMIN);
    private final UsuariosDto.Criar segunda = new UsuariosDto.Criar("Plataforma sintética dois", "dois@example.invalid",
            "Senha2!sintetica-dois", Perfil.SUPER_ADMIN);

    @BeforeEach
    void prepararTenantInterno() {
        var empresa = Empresa.inicial("Interna sintética");
        when(empresas.findById(Empresa.ID_INICIAL)).thenReturn(Optional.of(empresa));
        when(assinaturas.findByEmpresaId(Empresa.ID_INICIAL)).thenReturn(Optional.of(Assinatura.interna(empresa)));
    }

    @AfterAll
    static void fecharValidador() {
        VALIDATOR.close();
    }

    @Test
    void contasPermanentesExistentesMantemAsSenhas() {
        var id1 = BootstrapSuperAdminService.CONTA_1;
        var id2 = BootstrapSuperAdminService.CONTA_2;
        when(usuarios.findById(id1)).thenReturn(Optional.of(Usuario.permanente(id1, primeira.nome(), primeira.email(),
                "hash-anterior-sintetico")));
        when(usuarios.findById(id2)).thenReturn(Optional.of(Usuario.permanente(id2, segunda.nome(), segunda.email(),
                "hash-anterior-sintetico")));
        service.provisionar(primeira, segunda);
        verifyNoInteractions(encoder);
    }

    @Test
    void emailEmUsoNaoResultaEmHashOuPromocao() {
        when(usuarios.existsByEmail(primeira.email())).thenReturn(true);
        assertThatThrownBy(() -> service.provisionar(primeira, segunda)).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(primeira.email()).hasMessageNotContaining(primeira.senha());
        verifyNoInteractions(encoder);
    }
}
