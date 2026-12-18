package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.RefreshToken;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RefreshTokenRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class AuthServiceTest {

    UsuarioRepository repo = mock(UsuarioRepository.class);

    PasswordEncoder encoder = mock(PasswordEncoder.class);

    JwtEncoder jwt = mock(JwtEncoder.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    SessaoRepository sessoes = mock(SessaoRepository.class);

    RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);

    AssinaturaRepository empresas = mock(AssinaturaRepository.class);

    AuthService service = new AuthService(repo, encoder, jwt, Mappers.getMapper(UsuarioMapper.class), clock, clock,
            sessoes, tokens, empresas);

    @org.junit.jupiter.api.BeforeEach
    void ativaEmpresa() {
        when(empresas.findByEmpresaId(ID_INICIAL)).thenReturn(Optional.of(Assinatura.interna(Empresa.inicial("Sintética"))));
    }

    @Test
    void senhaErradaEInativoNaoGeramToken() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        u.atualizar(null, null, false, null);
        when(repo.bloquearPorEmail(any())).thenReturn(Optional.of(u));
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches(any(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("sintetico@example.invalid", "senha")))
                .isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(jwt);
    }

    @Test
    void senhaIncorretaEUsuarioDesconhecidoRejeitados() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        when(repo.bloquearPorEmail(any())).thenReturn(Optional.of(u));
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches(any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("sintetico@example.invalid", "incorreta")))
                .isInstanceOf(AutenticacaoException.class);
        when(repo.bloquearPorEmail(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(new UsuariosDto.Login("ausente@example.invalid", "incorreta")))
                .isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(jwt);
    }

    @Test
    void tokenExpiraEmQuinzeMinutos() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        u.atualizar("Sintético", null, null, null);
        u.atualizar(null, Perfil.ADMIN, null, null);
        when(repo.bloquearPorEmail(any())).thenReturn(Optional.of(u));
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches(any(), any())).thenReturn(true);
        when(jwt.encode(any())).thenAnswer(i -> {
            JwtEncoderParameters p = i.getArgument(0);
            assertThat(p.getClaims().getClaimAsString("sid")).isNotBlank();
            assertThat(p.getClaims().getExpiresAt()).isEqualTo(clock.instant().plusSeconds(900));
            return Jwt.withTokenValue("token-sintetico").header("alg", "HS256").subject(u.getId().toString()).build();
        });
        assertThat(service.login(new UsuariosDto.Login("sintetico@example.invalid", "senha")).token().expiresIn())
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
        when(repo.bloquearPorEmail("teste@example.invalid")).thenReturn(Optional.of(u));
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches(senha, u.getSenhaHash())).thenReturn(true);
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("token-sintetico").header("alg", "HS256")
                .subject(u.getId().toString()).build());
        var token = service.login(new UsuariosDto.Login("teste@example.invalid", senha));
        assertThat(token.token().usuario().id()).isEqualTo(u.getId());
        assertThat(token.token().expiresIn()).isEqualTo(900);
        verify(encoder).matches(senha, u.getSenhaHash());
    }
    @Test
    void loginPersisteSomenteDigestEEmiteRefreshAleatorio() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        when(repo.bloquearPorEmail(any())).thenReturn(Optional.of(u));
        when(encoder.matches(any(), any())).thenReturn(true);
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("access-sintetico").header("alg", "HS256").subject("sintetico").build());
        var primeiro = service.login(new UsuariosDto.Login("teste@example.invalid", "senha"));
        var segundo = service.login(new UsuariosDto.Login("teste@example.invalid", "senha"));
        assertThat(primeiro.refreshToken()).matches("[A-Za-z0-9_-]{43}")
                .isNotEqualTo(segundo.refreshToken());
        assertThat(primeiro.toString()).doesNotContain(primeiro.refreshToken(), "access-sintetico");
        var registro = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens, times(2)).save(registro.capture());
        assertThat(new tools.jackson.databind.json.JsonMapper().writeValueAsString(registro.getValue()))
                .doesNotContain(primeiro.refreshToken(), segundo.refreshToken(), "digest");
    }

    @Test
    void trocaSenhaExigeRefreshVigenteDaMesmaSessaoECriaSucessoraComMesmoPrazo() {
        var usuario = EntidadesFixture.usuario(Perfil.VENDEDOR);
        var sessao = new Sessao(ID_INICIAL, usuario.getId(), clock.instant().minus(Duration.ofHours(1)));
        String refresh = "a".repeat(43);
        String digest = AuthService.digest(refresh);
        var registro = new RefreshToken(sessao, digest, clock.instant());
        when(sessoes.bloquear(sessao.getId(), ID_INICIAL, usuario.getId())).thenReturn(Optional.of(sessao));
        when(tokens.sessaoDoToken(digest)).thenReturn(Optional.of(UUID.randomUUID()));
        assertThatThrownBy(() -> service.sessaoParaTrocaDeSenha(usuario, sessao.getId(), refresh))
                .isInstanceOf(AutenticacaoException.class);
        when(tokens.sessaoDoToken(digest)).thenReturn(Optional.of(sessao.getId()));
        var consumido = new RefreshToken(sessao, digest, clock.instant());
        consumido.consumir(clock.instant());
        when(tokens.findByDigestAndEmpresaId(digest, ID_INICIAL)).thenReturn(Optional.of(consumido));
        assertThatThrownBy(() -> service.sessaoParaTrocaDeSenha(usuario, sessao.getId(), refresh))
                .isInstanceOf(AutenticacaoException.class);
        verify(sessoes, never()).revogarTodas(any(), any(), any());

        when(tokens.findByDigestAndEmpresaId(digest, ID_INICIAL)).thenReturn(Optional.of(registro));
        assertThat(service.sessaoParaTrocaDeSenha(usuario, sessao.getId(), refresh)).isSameAs(sessao);
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("sucessor").header("alg", "HS256")
                .subject(usuario.getId().toString()).build());
        var nova = ArgumentCaptor.forClass(Sessao.class);
        var ordem = inOrder(sessoes, tokens, jwt);

        assertThat(service.substituirSessaoAposTrocaDeSenha(usuario, sessao).refreshToken())
                .isNotEqualTo(refresh);
        ordem.verify(sessoes).revogarTodas(ID_INICIAL, usuario.getId(), clock.instant());
        ordem.verify(sessoes).save(nova.capture());
        ordem.verify(tokens).save(any(RefreshToken.class));
        ordem.verify(jwt).encode(any());
        assertThat(nova.getValue().getId()).isNotEqualTo(sessao.getId());
        assertThat(nova.getValue().getExpiraEm()).isEqualTo(sessao.getExpiraEm());
    }

    @Test
    void rotacaoConsomeAnteriorEReplayRevogaFamiliaSemEmitirOutroToken() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        var sessao = new Sessao(ID_INICIAL, u.getId(), clock.instant());
        String bruto = "a".repeat(43);
        String digest = AuthService.digest(bruto);
        var registro = new RefreshToken(sessao, digest, clock.instant());
        when(tokens.sessaoDoToken(digest)).thenReturn(Optional.of(sessao.getId()));
        when(sessoes.usuarioDaSessao(sessao.getId())).thenReturn(Optional.of(u.getId()));
        when(repo.bloquearIdentidade(u.getId())).thenReturn(Optional.of(u));
        when(repo.findByIdAndEmpresaId(u.getId(), ID_INICIAL)).thenReturn(Optional.of(u));
        when(sessoes.bloquear(sessao.getId(), ID_INICIAL, u.getId())).thenReturn(Optional.of(sessao));
        when(tokens.findByDigestAndEmpresaId(digest, ID_INICIAL)).thenReturn(Optional.of(registro));
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("access-sintetico").header("alg", "HS256").subject("sintetico").build());
        var resultado = service.refresh(bruto);
        assertThat(resultado.refreshToken()).isNotEqualTo(bruto);
        assertThat(registro.getConsumidoEm()).isEqualTo(clock.instant());
        assertThat(sessao.getGeracao()).isEqualTo(1);
        var ordem = inOrder(repo, sessoes, tokens);
        ordem.verify(tokens).sessaoDoToken(digest);
        ordem.verify(sessoes).usuarioDaSessao(sessao.getId());
        ordem.verify(repo).bloquearIdentidade(u.getId());
        ordem.verify(sessoes).bloquear(sessao.getId(), ID_INICIAL, u.getId());
        ordem.verify(tokens).findByDigestAndEmpresaId(digest, ID_INICIAL);
        assertThatThrownBy(() -> service.refresh(bruto)).isInstanceOf(AutenticacaoException.class);
        assertThat(sessao.getRevogadaEm()).isEqualTo(clock.instant());
        verify(jwt, times(1)).encode(any());
    }

    @Test
    void sessaoExpiradaOuDeOutroUsuarioNaoAutorizaAccess() {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        var sessao = new Sessao(ID_INICIAL, u.getId(), clock.instant().minusSeconds(8 * 3600));
        when(repo.bloquearIdentidade(u.getId())).thenReturn(Optional.of(u));
        when(sessoes.bloquear(sessao.getId(), ID_INICIAL, u.getId())).thenReturn(Optional.of(sessao));
        assertThatThrownBy(() -> service.autenticar(u.getId(), sessao.getId()))
                .isInstanceOf(AutenticacaoException.class);
        var outra = new Sessao(ID_INICIAL, UUID.randomUUID(), clock.instant());
        when(sessoes.bloquear(outra.getId(), ID_INICIAL, u.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.autenticar(u.getId(), outra.getId()))
                .isInstanceOf(AutenticacaoException.class);
        var revogada = new Sessao(ID_INICIAL, u.getId(), clock.instant());
        revogada.revogar(clock.instant());
        when(sessoes.bloquear(revogada.getId(), ID_INICIAL, u.getId())).thenReturn(Optional.of(revogada));
        assertThatThrownBy(() -> service.autenticar(u.getId(), revogada.getId()))
                .isInstanceOf(AutenticacaoException.class);
    }

    @Test
    void cobrancaEmiteBearerRestritoSemRefreshEPerdeValidadeComAtivacao() {
        var empresa = Empresa.aguardandoAtivacao("Cliente sintético", null, null,
                new EnderecoCadastral("01000000", "Rua Sintética", "1", null, "Bairro", "Cidade", "SP"));
        var assinatura = Assinatura.pendente(empresa);
        var admin = new Usuario(empresa.getId(), "Admin sintético", "admin@example.invalid", "hash-sintetico",
                Perfil.ADMIN, null);
        var dados = new UsuariosDto.Login(admin.getEmail(), "senha-sintetica");
        when(empresas.findByEmpresaId(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(repo.bloquearPorEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(repo.bloquearIdentidade(admin.getId())).thenReturn(Optional.of(admin));
        when(encoder.matches(dados.senha(), admin.getSenhaHash())).thenReturn(true);
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(jwt.encode(any())).thenAnswer(i -> {
            JwtEncoderParameters params = i.getArgument(0);
            assertThat(params.getClaims().getClaims()).containsEntry("cobranca", true);
            assertThat(params.getClaims().getExpiresAt()).isEqualTo(clock.instant().plusSeconds(300));
            return Jwt.withTokenValue("cobranca-sintetica").header("alg", "HS256").subject(admin.getId().toString()).build();
        });

        assertThatThrownBy(() -> service.login(dados)).isInstanceOf(AutenticacaoException.class);
        assertThat(service.loginCobranca(dados).expiresIn()).isEqualTo(300);
        var captor = ArgumentCaptor.forClass(Sessao.class);
        verify(sessoes).save(captor.capture());
        verifyNoInteractions(tokens);
        var sessao = captor.getValue();
        when(sessoes.bloquear(sessao.getId(), empresa.getId(), admin.getId())).thenReturn(Optional.of(sessao));
        assertThat(service.autenticarCobranca(admin.getId(), sessao.getId())).isSameAs(admin);
        assinatura.concederVip(clock.instant(), null);
        assertThatThrownBy(() -> service.autenticarCobranca(admin.getId(), sessao.getId()))
                .isInstanceOf(AutenticacaoException.class);
    }

    @Test
    void limiteDaCarenciaBloqueiaCoberturaComBearerERefreshAindaValidosNoRelogioDeSeguranca() {
        Instant agora = clock.instant();
        Instant fimPago = agora.plus(Duration.ofDays(31));
        Instant fimCarencia = fimPago.plus(Duration.ofHours(72));
        var vigencia = new RelogioVigenciaTeste(agora);
        var autenticacao = new AuthService(repo, encoder, jwt, Mappers.getMapper(UsuarioMapper.class), clock,
                vigencia, sessoes, tokens, empresas);
        var empresa = Empresa.aguardandoAtivacao("Cliente sintético", null, null,
                new EnderecoCadastral("01000000", "Rua Sintética", "1", null, "Bairro", "Cidade", "SP"));
        var assinatura = Assinatura.pendente(empresa);
        assinatura.vincularClienteStripe("cus_teste", false);
        assinatura.vincularAssinaturaStripe("sub_teste", "price_teste", agora);
        assinatura.aplicarCicloStripe("in_teste", fimPago, false, null, null, false, agora);
        assinatura.aplicarCicloStripe(null, null, true, null, fimPago.plusSeconds(1), true, fimPago.plusSeconds(1));
        assertThat(assinatura.getCarenciaAte()).isEqualTo(fimCarencia);

        var admin = new Usuario(empresa.getId(), "Admin sintético", "admin@example.invalid", "hash-sintetico",
                Perfil.ADMIN, null);
        var dados = new UsuariosDto.Login(admin.getEmail(), "senha-sintetica");
        var bearer = Sessao.comercial(empresa.getId(), admin.getId(), agora, assinatura.getGeracaoAcesso());
        var sessaoRefresh = Sessao.comercial(empresa.getId(), admin.getId(), agora, assinatura.getGeracaoAcesso());
        String bruto = "a".repeat(43);
        String digest = AuthService.digest(bruto);
        var registro = new RefreshToken(sessaoRefresh, digest, agora);
        when(repo.bloquearPorEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(repo.bloquearIdentidade(admin.getId())).thenReturn(Optional.of(admin));
        when(repo.findByIdAndEmpresaId(admin.getId(), empresa.getId())).thenReturn(Optional.of(admin));
        when(empresas.findByEmpresaId(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(encoder.matches(dados.senha(), admin.getSenhaHash())).thenReturn(true);
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(sessoes.bloquear(bearer.getId(), empresa.getId(), admin.getId())).thenReturn(Optional.of(bearer));
        when(sessoes.bloquear(sessaoRefresh.getId(), empresa.getId(), admin.getId()))
                .thenReturn(Optional.of(sessaoRefresh));
        when(sessoes.usuarioDaSessao(sessaoRefresh.getId())).thenReturn(Optional.of(admin.getId()));
        when(tokens.sessaoDoToken(digest)).thenReturn(Optional.of(sessaoRefresh.getId()));
        when(tokens.findByDigestAndEmpresaId(digest, empresa.getId())).thenReturn(Optional.of(registro));
        when(jwt.encode(any())).thenAnswer(i -> {
            JwtEncoderParameters parametros = i.getArgument(0);
            var claims = parametros.getClaims();
            long duracao = Boolean.TRUE.equals(claims.getClaims().get("cobranca")) ? 300 : 900;
            assertThat(claims.getIssuedAt()).isEqualTo(agora);
            assertThat(claims.getExpiresAt()).isEqualTo(agora.plusSeconds(duracao));
            return Jwt.withTokenValue("token-sintetico").header("alg", "HS256").subject(admin.getId().toString()).build();
        });

        vigencia.avancarPara(fimCarencia.minusSeconds(1));
        assertThat(autenticacao.login(dados).token().expiresIn()).isEqualTo(900);
        assertThat(autenticacao.autenticar(admin.getId(), bearer.getId())).isSameAs(admin);
        assertThatThrownBy(() -> autenticacao.loginCobranca(dados)).isInstanceOf(AutenticacaoException.class);

        vigencia.avancarPara(fimCarencia);
        assertThat(bearer.valida(agora)).isTrue();
        assertThat(sessaoRefresh.valida(agora)).isTrue();
        assertThatThrownBy(() -> autenticacao.login(dados)).isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> autenticacao.autenticar(admin.getId(), bearer.getId()))
                .isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> autenticacao.refresh(bruto)).isInstanceOf(AutenticacaoException.class);
        assertThat(bearer.getRevogadaEm()).isEqualTo(agora);
        assertThat(sessaoRefresh.getRevogadaEm()).isEqualTo(agora);
        assertThat(autenticacao.loginCobranca(dados).expiresIn()).isEqualTo(300);
    }

    @Test
    void tokenAusenteOuMalformadoNaoConsultaBanco() {
        for (String token : new String[] {null, "", "x", "x".repeat(44), "+".repeat(43)}) {
            assertThatThrownBy(() -> service.refresh(token)).isInstanceOf(AutenticacaoException.class);
        }
        verifyNoInteractions(repo, sessoes, tokens, jwt);
    }

    @Test
    void contratacaoTrocaSomenteAposCoberturaEConsomeUmaVez() {
        var empresa = Empresa.aguardandoAtivacao("Cliente sintético", null, null,
                new EnderecoCadastral("01000000", "Rua Sintética", "1", null, "Bairro", "Cidade", "SP"));
        var assinatura = Assinatura.pendente(empresa);
        var admin = prepararAdminContratacao(empresa, assinatura);
        var dados = new UsuariosDto.Login(admin.getEmail(), "senha-sintetica");
        var acesso = service.iniciarContratacao(dados);
        var credencial = registrarFluxo(acesso, admin);
        assertThat(acesso.expiraEm()).isEqualTo(clock.instant().plus(Duration.ofMinutes(30)));
        assertThat(acesso.token()).hasSize(43);
        assertThat(acesso.toString()).doesNotContain(acesso.token());
        assertThat(credencial.correspondeAoAcesso(false, 0)).isFalse();
        assertThat(credencial.correspondeAoAcesso(true, 0)).isFalse();
        assertThatThrownBy(() -> service.trocarContratacao(acesso.token(), UUID.randomUUID()))
                .isInstanceOf(AutenticacaoException.class);

        assinatura.vincularClienteStripe("cus_teste", false);
        assinatura.vincularAssinaturaStripe("sub_teste", "price_teste", clock.instant());
        assertThat(service.trocarContratacao(acesso.token(), acesso.fluxo())).isNull();
        assertThat(credencial.getRevogadaEm()).isNull();
        verifyNoInteractions(tokens, jwt);

        assinatura.aplicarCicloStripe("in_teste", clock.instant().plus(Duration.ofDays(30)),
                false, null, null, false, clock.instant());
        when(jwt.encode(any())).thenReturn(Jwt.withTokenValue("access-sintetico").header("alg", "HS256")
                .subject("sintetico").build());
        var sessao = service.trocarContratacao(acesso.token(), acesso.fluxo());
        assertThat(sessao.token().usuario().id()).isEqualTo(admin.getId());
        assertThat(sessao.refreshToken()).isNotEqualTo(acesso.token());
        assertThat(credencial.getRevogadaEm()).isEqualTo(clock.instant());
        assertThatThrownBy(() -> service.trocarContratacao(acesso.token(), acesso.fluxo()))
                .isInstanceOf(AutenticacaoException.class);
        verify(tokens, times(1)).save(any());
        verify(jwt, times(1)).encode(any());
    }

    @Test
    void contratacaoExpiraNoLimiteERejeitaRevogacaoEPerdaDePerfil() {
        var agora = clock.instant();
        var tempo = new RelogioVigenciaTeste(agora);
        var autenticacao = new AuthService(repo, encoder, jwt, Mappers.getMapper(UsuarioMapper.class),
                tempo, tempo, sessoes, tokens, empresas);
        var empresa = new Empresa("Cliente sintético");
        var assinatura = Assinatura.pendente(empresa);
        var admin = prepararAdminContratacao(empresa, assinatura);
        var dados = new UsuariosDto.Login(admin.getEmail(), "senha-sintetica");
        var expira = autenticacao.iniciarContratacao(dados);
        registrarFluxo(expira, admin);
        tempo.avancarPara(expira.expiraEm());
        assertThatThrownBy(() -> autenticacao.trocarContratacao(expira.token(), expira.fluxo()))
                .isInstanceOf(AutenticacaoException.class);

        var revogado = autenticacao.iniciarContratacao(dados);
        registrarFluxo(revogado, admin);
        autenticacao.revogarContratacao(revogado.token());
        assertThatThrownBy(() -> autenticacao.trocarContratacao(revogado.token(), revogado.fluxo()))
                .isInstanceOf(AutenticacaoException.class);

        var rebaixado = autenticacao.iniciarContratacao(dados);
        registrarFluxo(rebaixado, admin);
        admin.atualizar(null, Perfil.VENDEDOR, null, null);
        assertThatThrownBy(() -> autenticacao.trocarContratacao(rebaixado.token(), rebaixado.fluxo()))
                .isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> autenticacao.iniciarContratacao(dados)).isInstanceOf(AutenticacaoException.class);
        verifyNoInteractions(tokens, jwt);
    }

    @Test
    void contratacaoBloqueiaInternaEVipVigenteERetomaVipExpirado() {
        var agora = clock.instant();
        var tempo = new RelogioVigenciaTeste(agora);
        var autenticacao = new AuthService(repo, encoder, jwt, Mappers.getMapper(UsuarioMapper.class),
                tempo, tempo, sessoes, tokens, empresas);
        var interna = Empresa.inicial("Empresa interna sintética");
        var adminInterno = prepararAdminContratacao(interna, Assinatura.interna(interna));
        assertThatThrownBy(() -> autenticacao.iniciarContratacao(new UsuariosDto.Login(adminInterno.getEmail(), "senha")))
                .isInstanceOf(AutenticacaoException.class);

        var empresa = new Empresa("Cliente VIP sintético");
        var vip = Assinatura.pendente(empresa);
        vip.concederVip(agora, agora.plusSeconds(10));
        var adminVip = prepararAdminContratacao(empresa, vip);
        var dados = new UsuariosDto.Login(adminVip.getEmail(), "senha");
        assertThatThrownBy(() -> autenticacao.iniciarContratacao(dados)).isInstanceOf(AutenticacaoException.class);
        tempo.avancarPara(agora.plusSeconds(10));
        var acesso = autenticacao.iniciarContratacao(dados);
        registrarFluxo(acesso, adminVip);
        vip.registrarExpiracao(tempo.instant());
        vip.iniciarContratacao(tempo.instant());
        assertThat(autenticacao.trocarContratacao(acesso.token(), acesso.fluxo())).isNull();
        verifyNoInteractions(tokens, jwt);
    }

    private Usuario prepararAdminContratacao(Empresa empresa, Assinatura assinatura) {
        var admin = new Usuario(empresa.getId(), "Admin sintético", empresa.getId() + "@example.invalid",
                "hash-sintetico", Perfil.ADMIN, null);
        when(empresas.bloquear(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(repo.bloquearPorEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(repo.bloquearIdentidade(admin.getId())).thenReturn(Optional.of(admin));
        when(encoder.matches(any(), eq(admin.getSenhaHash()))).thenReturn(true);
        when(sessoes.save(any())).thenAnswer(i -> i.getArgument(0));
        return admin;
    }

    private Sessao registrarFluxo(ContratacaoDto.Credencial acesso, Usuario usuario) {
        var captor = ArgumentCaptor.forClass(Sessao.class);
        verify(sessoes, atLeastOnce()).save(captor.capture());
        var credencial = captor.getValue();
        when(sessoes.fluxoDaContratacao(AuthService.digest(acesso.token()))).thenReturn(Optional.of(acesso.fluxo()));
        when(sessoes.usuarioDaSessao(acesso.fluxo())).thenReturn(Optional.of(usuario.getId()));
        when(sessoes.bloquear(acesso.fluxo(), usuario.getEmpresaId(), usuario.getId()))
                .thenReturn(Optional.of(credencial));
        return credencial;
    }

}
