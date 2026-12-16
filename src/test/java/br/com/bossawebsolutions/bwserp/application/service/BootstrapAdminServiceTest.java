package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class BootstrapAdminServiceTest {

    private static final ValidatorFactory VALIDATOR_FACTORY = Validation.buildDefaultValidatorFactory();

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

    private final EmpresaRepository empresas = mock(EmpresaRepository.class);

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);

    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    private final Connection connection = mock(Connection.class);

    private final PreparedStatement statement = mock(PreparedStatement.class);

    private final BootstrapAdminService service = new BootstrapAdminService(jdbcTemplate, usuarios, passwordEncoder,
            VALIDATOR_FACTORY.getValidator(), empresas, mock(AssinaturaRepository.class));

    @BeforeEach
    void configuraLockTransacional() throws Exception {
        when(connection.prepareStatement("select pg_advisory_xact_lock(?)")).thenReturn(statement);
        doAnswer(invocation -> {
            ConnectionCallback<?> callback = invocation.getArgument(0);
            return callback.doInConnection(connection);
        }).when(jdbcTemplate).execute(any(ConnectionCallback.class));
    }

    @AfterAll
    static void fechaValidador() {
        VALIDATOR_FACTORY.close();
    }

    @Test
    void criaPrimeiroAdministradorNormalizadoEComSenhaBCrypt() throws Exception {
        when(usuarios.existsByEmpresaIdAndPerfilAndAtivoTrue(Empresa.ID_INICIAL, Perfil.ADMIN)).thenReturn(false);
        when(usuarios.existsByEmail("admin@example.invalid")).thenReturn(false);
        when(empresas.saveAndFlush(any(Empresa.class))).thenAnswer(i -> i.getArgument(0));
        when(passwordEncoder.encode("Senha-sintetica-123")).thenReturn("hash-bcrypt-sintetico");
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.criarAdministradorSeNecessario("Empresa sintética", "  Administrador local  ", "Admin@Example.Invalid",
                "Senha-sintetica-123");

        verify(empresas).saveAndFlush(org.mockito.ArgumentMatchers.argThat(empresa ->
                empresa.getId().equals(Empresa.ID_INICIAL) && empresa.getNome().equals("Empresa sintética")));
        var administrador = org.mockito.ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).saveAndFlush(administrador.capture());
        assertThat(administrador.getValue().getNome()).isEqualTo("Administrador local");
        assertThat(administrador.getValue().getEmail()).isEqualTo("admin@example.invalid");
        assertThat(administrador.getValue().getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(administrador.getValue().getSenhaHash()).isEqualTo("hash-bcrypt-sintetico");
        assertThat(administrador.getValue().getCreatedBy()).isNull();
        assertThat(administrador.getValue().getUpdatedBy()).isNull();
        verify(passwordEncoder).encode("Senha-sintetica-123");
        verify(statement).setLong(1, 0x425753455250L);
    }

    @Test
    void naoValidaNemAlteraCredenciaisQuandoJaExisteAdministradorAtivo() {
        when(usuarios.existsByEmpresaIdAndPerfilAndAtivoTrue(Empresa.ID_INICIAL, Perfil.ADMIN)).thenReturn(true);

        service.criarAdministradorSeNecessario("Empresa sintética", "", "email inválido", "");

        verify(usuarios, never()).existsByEmail(any());
        verify(usuarios, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void falhaSemExporValoresQuandoConfiguracaoObrigatoriaEstaAusenteOuInvalida() {
        when(usuarios.existsByEmpresaIdAndPerfilAndAtivoTrue(Empresa.ID_INICIAL, Perfil.ADMIN)).thenReturn(false);

        assertThatThrownBy(() -> service.criarAdministradorSeNecessario("Empresa sintética", "", "", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Configuração obrigatória da empresa ou do administrador inicial inválida.")
                .hasMessageNotContaining("senha")
                .hasMessageNotContaining("email")
                .hasMessageNotContaining("hash");

        verify(usuarios, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejeitaSenhaAcimaDeSetentaEDoisBytesUtf8() {
        when(usuarios.existsByEmpresaIdAndPerfilAndAtivoTrue(Empresa.ID_INICIAL, Perfil.ADMIN)).thenReturn(false);

        assertThatThrownBy(() -> service.criarAdministradorSeNecessario("Empresa sintética", "Administrador", "admin@example.invalid",
                "Aa1!" + "á".repeat(35))).isInstanceOf(IllegalStateException.class)
                .hasMessage("Configuração obrigatória da empresa ou do administrador inicial inválida.");

        verify(usuarios, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void naoSobrescreveUsuarioExistenteComEmailConfigurado() {
        when(usuarios.existsByEmpresaIdAndPerfilAndAtivoTrue(Empresa.ID_INICIAL, Perfil.ADMIN)).thenReturn(false);
        when(usuarios.existsByEmail("admin@example.invalid")).thenReturn(true);

        assertThatThrownBy(() -> service.criarAdministradorSeNecessario("Empresa sintética", "Administrador", "admin@example.invalid",
                "Senha-sintetica-123")).isInstanceOf(IllegalStateException.class)
                .hasMessage("Configuração obrigatória da empresa ou do administrador inicial inválida.");

        verify(usuarios, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder);
    }
}
