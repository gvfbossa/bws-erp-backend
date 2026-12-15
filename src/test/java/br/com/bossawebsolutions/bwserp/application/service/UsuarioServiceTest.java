package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.crypto.password.PasswordEncoder;

class UsuarioServiceTest {

    UsuarioRepository repo = mock(UsuarioRepository.class);

    PasswordEncoder encoder = mock(PasswordEncoder.class);

    SessaoRepository sessoes = mock(SessaoRepository.class);

    UsuarioService service = new UsuarioService(repo, encoder, Mappers.getMapper(UsuarioMapper.class),
            sessoes, Clock.systemUTC());

    Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    @Test
    void protegeUltimoAdminAtivo() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        EntidadesFixture.identificar(u, admin.id());
        u.atualizar(null, Perfil.ADMIN, null, null);
        when(repo.bloquearEmpresa(ID_INICIAL)).thenReturn(List.of(u));
        assertThatThrownBy(() -> service.editar(admin, u.getId(), new UsuariosDto.Editar(null, null, false)))
                .isInstanceOf(RegraException.class).hasMessageContaining("administrador");
        assertThat(u.isAtivo()).isTrue();
    }

    private void autorizaAdmin() {
        var usuario = EntidadesFixture.identificar(EntidadesFixture.usuario(Perfil.ADMIN), admin.id());
        when(repo.bloquear(admin.id(), ID_INICIAL)).thenReturn(java.util.Optional.of(usuario));
    }

    @Test
    void vendedorNaoCriaUsuario() {
        assertThatThrownBy(() -> service.criar(new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR), null))
                .isInstanceOf(RegraException.class);
        verifyNoInteractions(repo, encoder);
    }

    @Test
    void normalizaEmailEHashNaoSaiNoDto() {
        autorizaAdmin();
        when(encoder.encode("senha-sintetica-longa")).thenReturn("valor-sintetico");
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view = service.criar(admin, new UsuariosDto.Criar(" Operador ", "TESTE@example.invalid",
                "senha-sintetica-longa", Perfil.VENDEDOR));
        assertThat(view.email()).isEqualTo("teste@example.invalid");
        assertThat(view.nome()).isEqualTo("Operador");
        verify(repo).saveAndFlush(argThat(u -> u.getSenhaHash().equals("valor-sintetico")
                && u.getCreatedBy().equals(admin.id()) && u.getCpf() == null && u.getTelefone() == null));
    }

    @Test
    void rejeitaSenhaUtf8AcimaDoLimiteBCrypt() {
        assertThatThrownBy(() -> service.criar(admin, new UsuariosDto.Criar("Teste", "teste@example.invalid",
                "á".repeat(40), Perfil.ADMIN))).isInstanceOf(RegraException.class);
        verifyNoInteractions(repo, encoder);
    }

    @Test
    void cadastroAceitaLimiteExatoDe72BytesUtf8() {
        String senha = "á".repeat(36);
        autorizaAdmin();
        when(encoder.encode(senha)).thenReturn("sintetico");
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var criado = service.criar(admin, new UsuariosDto.Criar("Sintético", "teste@example.invalid", senha,
                Perfil.VENDEDOR));
        assertThat(criado.perfil()).isEqualTo(Perfil.VENDEDOR);
        verify(encoder).encode(senha);
    }
    @Test
    void desativacaoEPerfilRevogamSessoesMasNomeEReativacaoNaoRevogam() {
        var operador = EntidadesFixture.identificar(EntidadesFixture.usuario(Perfil.ADMIN), admin.id());
        var alvo = EntidadesFixture.usuario(Perfil.VENDEDOR);
        when(repo.bloquearEmpresa(ID_INICIAL)).thenReturn(List.of(operador, alvo));
        service.editar(admin, alvo.getId(), new UsuariosDto.Editar("Novo nome", null, null));
        verifyNoInteractions(sessoes);
        service.editar(admin, alvo.getId(), new UsuariosDto.Editar(null, Perfil.ADMIN, null));
        verify(sessoes).revogarTodas(eq(ID_INICIAL), eq(alvo.getId()), any());
        clearInvocations(sessoes);
        service.editar(admin, alvo.getId(), new UsuariosDto.Editar(null, null, false));
        verify(sessoes).revogarTodas(eq(ID_INICIAL), eq(alvo.getId()), any());
        clearInvocations(sessoes);
        service.editar(admin, alvo.getId(), new UsuariosDto.Editar(null, null, true));
        verifyNoInteractions(sessoes);
    }

}
