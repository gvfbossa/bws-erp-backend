package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.domain.entity.RefreshToken;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RefreshTokenRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UsuarioRepository repo;
    private final EmpresaRepository empresas;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final UsuarioMapper mapper;
    private final Clock clock;
    private final SessaoRepository sessoes;
    private final RefreshTokenRepository tokens;
    private final SecureRandom random = new SecureRandom();
    private final String dummy;

    public AuthService(UsuarioRepository repo, PasswordEncoder encoder, JwtEncoder jwt, UsuarioMapper mapper,
            Clock clock, SessaoRepository sessoes, RefreshTokenRepository tokens, EmpresaRepository empresas) {
        this.repo = repo;
        this.encoder = encoder;
        this.jwt = jwt;
        this.mapper = mapper;
        this.clock = clock;
        this.sessoes = sessoes;
        this.tokens = tokens;
        this.empresas = empresas;
        dummy = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public SessaoEmitida login(UsuariosDto.Login d) {
        if (d.senha().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw credenciaisInvalidas();
        }
        // A leitura já bloqueada evita snapshots obsoletos após uma edição administrativa.
        var usuario = repo.bloquearPorEmail(UsuarioService.normalizar(d.email()));
        boolean senha = encoder.matches(d.senha(), usuario.map(Usuario::getSenhaHash).orElse(dummy));
        if (!senha || usuario.isEmpty() || !usuario.get().isAtivo()
                || !empresas.existsByIdAndAtivoTrue(usuario.get().getEmpresaId())) {
            throw credenciaisInvalidas();
        }
        var agora = clock.instant();
        var sessao = sessoes.save(new Sessao(usuario.get().getEmpresaId(), usuario.get().getId(), agora));
        return emitir(usuario.get(), sessao, agora);
    }

    /** O commit da revogação precede o 401, mesmo com transação chamadora. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = AutenticacaoException.class)
    public SessaoEmitida refresh(String token) {
        String digest = digestValido(token);
        var sessao = bloquearPorToken(digest);
        var registro = tokens.findByDigestAndEmpresaId(digest, sessao.getEmpresaId()).orElseThrow(AuthService::naoAutenticado);
        var agora = clock.instant();
        if (registro.getConsumidoEm() != null) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        if (!sessao.valida(agora)) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        var usuario = repo.findByIdAndEmpresaId(sessao.getUsuarioId(), sessao.getEmpresaId()).orElseThrow(AuthService::naoAutenticado);
        if (!usuario.isAtivo() || !empresas.existsByIdAndAtivoTrue(usuario.getEmpresaId())) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        registro.consumir(agora);
        sessao.rotacionar(agora);
        return emitir(usuario, sessao, agora);
    }

    @Transactional
    public void logout(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            return;
        }
        String digest = digest(token);
        if (tokens.sessaoDoToken(digest).isEmpty()) {
            return;
        }
        bloquearPorToken(digest).revogar(clock.instant());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = AutenticacaoException.class)
    public void logoutAll(String token) {
        var sessao = bloquearPorToken(digestValido(token));
        var registro = tokens.findByDigestAndEmpresaId(digest(token), sessao.getEmpresaId()).orElseThrow(AuthService::naoAutenticado);
        var agora = clock.instant();
        if (registro.getConsumidoEm() != null || !sessao.valida(agora)) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        sessoes.revogarTodas(sessao.getEmpresaId(), sessao.getUsuarioId(), agora);
    }

    @Transactional
    public Usuario autenticar(UUID usuarioId, UUID sessaoId) {
        // Todas as mutações seguem usuário -> sessão, inclusive atividade e logout.
        var usuario = repo.bloquearIdentidade(usuarioId).orElseThrow(AuthService::naoAutenticado);
        var sessao = sessoes.bloquear(sessaoId, usuario.getEmpresaId(), usuarioId).orElseThrow(AuthService::naoAutenticado);
        var agora = clock.instant();
        if (!usuario.isAtivo() || !sessao.valida(agora)
                || !empresas.existsByIdAndAtivoTrue(usuario.getEmpresaId())) {
            throw naoAutenticado();
        }
        sessao.registrarAtividade(agora);
        return usuario;
    }

    private Sessao bloquearPorToken(String digest) {
        // Consultas escalares: não carregam entidade obsoleta antes de obter os locks.
        UUID sid = tokens.sessaoDoToken(digest).orElseThrow(AuthService::naoAutenticado);
        UUID usuarioId = sessoes.usuarioDaSessao(sid).orElseThrow(AuthService::naoAutenticado);
        var usuario = repo.bloquearIdentidade(usuarioId).orElseThrow(AuthService::naoAutenticado);
        return sessoes.bloquear(sid, usuario.getEmpresaId(), usuarioId).orElseThrow(AuthService::naoAutenticado);
    }

    private SessaoEmitida emitir(Usuario usuario, Sessao sessao, Instant agora) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(sessao, digest(refresh), agora));
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api"))
                .subject(usuario.getId().toString()).claim("sid", sessao.getId().toString())
                .issuedAt(agora).expiresAt(agora.plusSeconds(900)).build();
        String access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new SessaoEmitida(new UsuariosDto.Token(access, 900, mapper.view(usuario)), refresh);
    }

    public static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo de segurança indisponível.");
        }
    }

    private static String digestValido(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw naoAutenticado();
        }
        return digest(token);
    }

    private static AutenticacaoException naoAutenticado() {
        return new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária.");
    }

    private static AutenticacaoException credenciaisInvalidas() {
        return new AutenticacaoException("CREDENCIAIS_INVALIDAS", "Credenciais inválidas.");
    }
}
