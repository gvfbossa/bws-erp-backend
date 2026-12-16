package br.com.bossawebsolutions.bwserp.web.controller;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.config.JsonConfig;
import br.com.bossawebsolutions.bwserp.config.SegurancaConfig;
import br.com.bossawebsolutions.bwserp.config.StripeConfig;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RefreshTokenRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import br.com.bossawebsolutions.bwserp.web.exception.Erros;
import br.com.bossawebsolutions.bwserp.web.exception.ErrosSeguranca;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = { AuthController.class, UsuariosController.class })
@Import({ AuthService.class, AuthCookieFilter.class, SegurancaConfig.class, StripeConfig.class, JsonConfig.class,
        LoginLimiter.class, UsuarioService.class, Erros.class, ErrosSeguranca.class, JwtSubjectMvcTest.Mapeamento.class })
@TestPropertySource(properties = "bwserp.jwt-secret=QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg=")
@MockitoBean(types = { UsuarioRepository.class, SessaoRepository.class, RefreshTokenRepository.class, AssinaturaRepository.class })
class JwtSubjectMvcTest {

    private final MockMvc mvc;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final UsuarioRepository usuarios;
    private final SessaoRepository sessoes;
    private final AssinaturaRepository empresas;
    private final UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    JwtSubjectMvcTest(MockMvc mvc, JwtEncoder encoder, JwtDecoder decoder, UsuarioRepository usuarios,
            SessaoRepository sessoes, AssinaturaRepository empresas) {
        this.sessoes = sessoes;
        this.empresas = empresas;
        this.mvc = mvc;
        this.encoder = encoder;
        this.decoder = decoder;
        this.usuarios = usuarios;
    }

    private String token(String subject) {
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900)).claim("perfil", "ADMIN").claim("sid", id.toString());
        if (subject != null) {
            claims.claim("sub", subject);
        }
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    private void exigir401(String token) throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("NAO_AUTENTICADO"))
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.eventId").doesNotExist());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { " ", "invalido", "1-1-1-1-1", "00000000-0000-0000-0000-00000000000x" })
    void decoderEFiltrosRejeitamSubjectInvalidoAntesDaConsulta(String subject) throws Exception {
        String token = token(subject);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        exigir401(token);
        verifyNoInteractions(usuarios);
    }

    @Test
    void usuarioInexistenteRetorna401ComServicoReal() throws Exception {
        when(usuarios.bloquearIdentidade(id)).thenReturn(Optional.empty());
        String token = token(id.toString());
        assertThat(decoder.decode(token).getSubject()).isEqualTo(id.toString());
        exigir401(token);
        verify(usuarios).bloquearIdentidade(id);
    }

    @Test
    void usuarioInativoRetorna401ComServicoReal() throws Exception {
        var usuario = EntidadesFixture.identificar(EntidadesFixture.usuario(Perfil.ADMIN), id);
        usuario.atualizar(null, null, false, id);
        when(usuarios.bloquearIdentidade(id)).thenReturn(Optional.of(usuario));
        when(usuarios.findByIdAndEmpresaId(id, ID_INICIAL)).thenReturn(Optional.of(usuario));
        when(sessoes.bloquear(id, ID_INICIAL, id)).thenReturn(Optional.of(EntidadesFixture.identificar(new Sessao(ID_INICIAL, id, Instant.now()), id)));
        exigir401(token(id.toString()));
        verify(usuarios).bloquearIdentidade(id);
    }

    @ParameterizedTest
    @EnumSource(Perfil.class)
    void subjectValidoUsaAtividadeEPerfilDoServidor(Perfil perfil) throws Exception {
        var usuario = perfil == Perfil.SUPER_ADMIN
                ? Usuario.permanente(id, "Plataforma sintética", "plataforma@example.invalid", "hash-sintetico")
                : EntidadesFixture.identificar(EntidadesFixture.usuario(perfil), id);
        when(usuarios.bloquearIdentidade(id)).thenReturn(Optional.of(usuario));
        when(usuarios.findByIdAndEmpresaId(id, ID_INICIAL)).thenReturn(Optional.of(usuario));
        when(sessoes.bloquear(id, ID_INICIAL, id)).thenReturn(Optional.of(EntidadesFixture.identificar(new Sessao(ID_INICIAL, id, Instant.now()), id)));
        when(empresas.findByEmpresaId(ID_INICIAL)).thenReturn(Optional.of(Assinatura.interna(Empresa.inicial("Sintética"))));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token(id.toString())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.ativo").value(true)).andExpect(jsonPath("$.perfil").value(perfil.name()))
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
        // Uma leitura na autenticação e outra no caso de uso /me.
        verify(usuarios).bloquearIdentidade(id);
        verify(usuarios).findByIdAndEmpresaId(id, ID_INICIAL);
        if (perfil == Perfil.ADMIN) {
            when(usuarios.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(usuario)));
            mvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + token(id.toString())))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id.toString()));
            verify(usuarios).findAll(any(Specification.class), any(Pageable.class));
        } else {
            mvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + token(id.toString())))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACESSO_NEGADO"));
            verify(usuarios, never()).findAll(any(Specification.class), any(Pageable.class));
        }
    }

    @Test
    void falhaInesperadaDoRepositorioNaoViraFalhaDeCredenciais() {
        when(usuarios.bloquearIdentidade(id)).thenThrow(new IllegalArgumentException("MARCADOR_INTERNO_SINTETICO"));
        assertThatThrownBy(() -> mvc.perform(get("/api/v1/auth/me")
                .header("Authorization", "Bearer " + token(id.toString()))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Mapeamento {

        @Bean
        UsuarioMapper usuarioMapper() {
            return Mappers.getMapper(UsuarioMapper.class);
        }
    }
}
