package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class AuthServiceTest {

    UsuarioRepository repo = mock(UsuarioRepository.class);

    PasswordEncoder encoder = mock(PasswordEncoder.class);

    JwtEncoder jwt = mock(JwtEncoder.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    AuthService service = new AuthService(repo, encoder, jwt, Mappers.getMapper(UsuarioMapper.class), clock);

    @Test
    void senhaErradaEInativoNaoGeramToken() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        u.atualizar(null, null, false, null);
        when(repo.findByEmail(any())).thenReturn(Optional.of(u));
        when(encoder.matches(any(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("sintetico@example.invalid", "senha")))
                .isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(jwt);
    }

    @Test
    void senhaIncorretaEUsuarioDesconhecidoRejeitados() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        when(repo.findByEmail(any())).thenReturn(Optional.of(u));
        when(encoder.matches(any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("sintetico@example.invalid", "incorreta")))
                .isInstanceOf(AutenticacaoException.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("ausente@example.invalid", "incorreta")))
                .isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(jwt);
    }

    @Test
    void tokenExpiraEmQuinzeMinutos() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        u.atualizar("Sintético", null, null, null);
        u.atualizar(null, Perfil.ADMIN, null, null);
        when(repo.findByEmail(any())).thenReturn(Optional.of(u));
        when(encoder.matches(any(), any())).thenReturn(true);
        when(jwt.encode(any())).thenAnswer(i -> {
            JwtEncoderParameters p = i.getArgument(0);
            assertThat(p.getClaims().getExpiresAt()).isEqualTo(clock.instant().plusSeconds(900));
            return Jwt.withTokenValue("token-sintetico").header("alg", "HS256").subject(u.getId().toString()).build();
        });
        assertThat(service.login(new UsuariosDto.Login("sintetico@example.invalid", "senha")).expiresIn())
                .isEqualTo(900);
    }

    @Test
    void loginRejeitaMaisDe72BytesUtf8AntesDeConsultarCredenciais() {
        clearInvocations(encoder);
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("teste@example.invalid", "á".repeat(37))))
                .isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(repo, encoder, jwt);
    }

    @Test
    void loginAceitaLimiteExatoDe72BytesUtf8() {
        String senha = "á".repeat(36);
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        when(repo.findByEmail("teste@example.invalid")).thenReturn(Optional.of(u));
        when(encoder.matches(senha, u.getSenhaHash())).thenReturn(true);
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("token-sintetico").header("alg", "HS256")
                .subject(u.getId().toString()).build());
        var token = service.login(new UsuariosDto.Login("teste@example.invalid", senha));
        assertThat(token.usuario().id()).isEqualTo(u.getId());
        assertThat(token.expiresIn()).isEqualTo(900);
        verify(encoder).matches(senha, u.getSenhaHash());
    }
}
