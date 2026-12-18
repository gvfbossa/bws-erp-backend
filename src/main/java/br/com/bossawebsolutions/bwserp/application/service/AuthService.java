package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.RefreshToken;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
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
import org.springframework.beans.factory.annotation.Qualifier;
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
    private final AssinaturaRepository assinaturas;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final UsuarioMapper mapper;
    private final Clock clock;
    private final Clock relogioVigencia;
    private final SessaoRepository sessoes;
    private final RefreshTokenRepository tokens;
    private final SecureRandom random = new SecureRandom();
    private final String dummy;

    public AuthService(UsuarioRepository repo, PasswordEncoder encoder, JwtEncoder jwt, UsuarioMapper mapper,
            Clock clock, @Qualifier("relogioVigencia") Clock relogioVigencia,
            SessaoRepository sessoes, RefreshTokenRepository tokens,
            AssinaturaRepository assinaturas) {
        this.repo = repo;
        this.encoder = encoder;
        this.jwt = jwt;
        this.mapper = mapper;
        this.clock = clock;
        this.relogioVigencia = relogioVigencia;
        this.sessoes = sessoes;
        this.tokens = tokens;
        this.assinaturas = assinaturas;
        dummy = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public SessaoEmitida login(UsuariosDto.Login d) {
        var usuario = validarCredenciais(d);
        var agora = clock.instant();
        var vigencia = relogioVigencia.instant();
        var assinatura = assinaturas.findByEmpresaId(usuario.getEmpresaId())
                .filter(a -> a.elegivel(vigencia)).orElseThrow(AuthService::credenciaisInvalidas);
        return abrirSessao(usuario, assinatura, agora);
    }

    @Transactional
    public UsuariosDto.TokenCobranca loginCobranca(UsuariosDto.Login d) {
        var usuario = validarCredenciais(d);
        var agora = clock.instant();
        if (usuario.getPerfil() != Perfil.ADMIN) {
            throw credenciaisInvalidas();
        }
        var vigencia = relogioVigencia.instant();
        var assinatura = assinaturas.findByEmpresaId(usuario.getEmpresaId())
                .filter(a -> a.permiteCobranca(vigencia)).orElseThrow(AuthService::credenciaisInvalidas);
        var sessao = sessoes.save(Sessao.cobranca(usuario.getEmpresaId(), usuario.getId(), agora,
                assinatura.getGeracaoAcesso()));
        return new UsuariosDto.TokenCobranca(emitirBearer(usuario, sessao, agora, true, 300), 300);
    }

    @Transactional
    public ContratacaoDto.Credencial iniciarContratacao(UsuariosDto.Login dados) {
        var usuario = validarCredenciais(dados);
        if (usuario.getPerfil() != Perfil.ADMIN) {
            throw credenciaisInvalidas();
        }
        var assinatura = assinaturas.bloquear(usuario.getEmpresaId()).orElseThrow(AuthService::credenciaisInvalidas);
        var vigencia = relogioVigencia.instant();
        if (!assinatura.permiteCobranca(vigencia)) {
            throw credenciaisInvalidas();
        }
        String token = novoToken();
        var fluxo = sessoes.save(Sessao.contratacao(usuario.getEmpresaId(), usuario.getId(), clock.instant(),
                geracaoContratacao(assinatura, vigencia), digest(token)));
        return new ContratacaoDto.Credencial(fluxo.getId(), usuario.getId(), fluxo.getExpiraEm(), token);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    ContextoContratacao contextoDaContratacao(String token, UUID fluxo) {
        return bloquearContratacao(token, fluxo);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void bloquearAdminCobranca(Operador operador) {
        repo.bloquearIdentidade(operador.id())
                .filter(u -> u.isAtivo() && u.getPerfil() == Perfil.ADMIN && u.getEmpresaId().equals(operador.empresaId()))
                .orElseThrow(AuthService::naoAutenticado);
    }

    @Transactional
    public SessaoEmitida trocarContratacao(String token, UUID fluxo) {
        var contexto = bloquearContratacao(token, fluxo);
        if (!contexto.assinatura().elegivel(relogioVigencia.instant())) {
            return null;
        }
        var agora = clock.instant();
        if (!contexto.credencial().valida(agora)) {
            throw naoAutenticado();
        }
        contexto.credencial().revogar(agora);
        return abrirSessao(contexto.usuario(), contexto.assinatura(), agora);
    }

    @Transactional
    public void revogarContratacao(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            return;
        }
        sessoes.fluxoDaContratacao(digest(token)).flatMap(id -> sessoes.usuarioDaSessao(id)
                .flatMap(repo::bloquearIdentidade)
                .flatMap(u -> sessoes.bloquear(id, u.getEmpresaId(), u.getId())))
                .ifPresent(s -> s.revogar(clock.instant()));
    }

    private ContextoContratacao bloquearContratacao(String token, UUID fluxo) {
        if (fluxo == null || sessoes.fluxoDaContratacao(digestValido(token)).filter(fluxo::equals).isEmpty()) {
            throw naoAutenticado();
        }
        var uid = sessoes.usuarioDaSessao(fluxo).orElseThrow(AuthService::naoAutenticado);
        var usuario = repo.bloquearIdentidade(uid).filter(u -> u.isAtivo() && u.getPerfil() == Perfil.ADMIN)
                .orElseThrow(AuthService::naoAutenticado);
        var credencial = sessoes.bloquear(fluxo, usuario.getEmpresaId(), uid).orElseThrow(AuthService::naoAutenticado);
        var assinatura = assinaturas.bloquear(usuario.getEmpresaId()).orElseThrow(AuthService::naoAutenticado);
        var vigencia = relogioVigencia.instant();
        boolean comercialElegivel = assinatura.getModalidade() == ModalidadeAssinatura.COMERCIAL
                && assinatura.elegivel(vigencia);
        long geracao = geracaoContratacao(assinatura, vigencia);
        long geracaoDaCredencial = credencial.geracaoDaContratacao();
        boolean mesmaGeracao = geracao == geracaoDaCredencial;
        // A primeira cobertura confirmada avança uma geração. O Bearer antigo de cobrança continua invalidado.
        boolean primeiraCobertura = comercialElegivel && geracao - geracaoDaCredencial == 1;
        if (!credencial.valida(clock.instant())
                || !(assinatura.permiteCobranca(vigencia) || comercialElegivel)
                || !(mesmaGeracao || primeiraCobertura)) {
            throw naoAutenticado();
        }
        return new ContextoContratacao(usuario, credencial, assinatura);
    }

    private static long geracaoContratacao(Assinatura assinatura, Instant vigencia) {
        // A expiração VIP pode ser registrada pelo job ou pela próxima contratação explícita.
        return assinatura.getGeracaoAcesso() + (assinatura.vipExpirado(vigencia) ? 1 : 0);
    }

    private Usuario validarCredenciais(UsuariosDto.Login d) {
        if (d.senha().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw credenciaisInvalidas();
        }
        // A leitura já bloqueada evita snapshots obsoletos após uma edição administrativa.
        var usuario = repo.bloquearPorEmail(UsuarioService.normalizar(d.email()));
        boolean senha = encoder.matches(d.senha(), usuario.map(Usuario::getSenhaHash).orElse(dummy));
        if (!senha || usuario.isEmpty() || !usuario.get().isAtivo()) {
            throw credenciaisInvalidas();
        }
        return usuario.get();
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
        if (!acessoValido(usuario, sessao, false)) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        registro.consumir(agora);
        sessao.rotacionar(agora);
        return emitir(usuario, sessao, agora);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Sessao sessaoParaTrocaDeSenha(Usuario usuario, UUID sessaoId, String refresh) {
        // O chamador mantém o lock do usuário desde a validação da senha atual.
        String digest = digestValido(refresh);
        var sessao = sessoes.bloquear(sessaoId, usuario.getEmpresaId(), usuario.getId())
                .orElseThrow(AuthService::naoAutenticado);
        var agora = clock.instant();
        if (!sessao.valida(agora) || !acessoValido(usuario, sessao, false)
                || tokens.sessaoDoToken(digest).filter(sessaoId::equals).isEmpty()
                || tokens.findByDigestAndEmpresaId(digest, usuario.getEmpresaId())
                        .filter(token -> token.getConsumidoEm() == null).isEmpty()) {
            throw naoAutenticado();
        }
        return sessao;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    SessaoEmitida substituirSessaoAposTrocaDeSenha(Usuario usuario, Sessao sessao) {
        var agora = clock.instant();
        if (!sessao.valida(agora)) {
            throw naoAutenticado();
        }
        // Uma família nova impede que o replay de um refresh anterior alcance a sessão sucessora.
        var sucessora = sessao.substituir(agora);
        sessoes.revogarTodas(usuario.getEmpresaId(), usuario.getId(), agora);
        return emitir(usuario, sessoes.save(sucessora), agora);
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

    @Transactional(noRollbackFor = AutenticacaoException.class)
    public Usuario autenticar(UUID usuarioId, UUID sessaoId) {
        return autenticar(usuarioId, sessaoId, false);
    }

    @Transactional(noRollbackFor = AutenticacaoException.class)
    public Usuario autenticarCobranca(UUID usuarioId, UUID sessaoId) {
        return autenticar(usuarioId, sessaoId, true);
    }

    private Usuario autenticar(UUID usuarioId, UUID sessaoId, boolean cobranca) {
        // Todas as mutações seguem usuário -> sessão, inclusive atividade e logout.
        var usuario = repo.bloquearIdentidade(usuarioId).orElseThrow(AuthService::naoAutenticado);
        var sessao = sessoes.bloquear(sessaoId, usuario.getEmpresaId(), usuarioId).orElseThrow(AuthService::naoAutenticado);
        var agora = clock.instant();
        if (!sessao.valida(agora) || !acessoValido(usuario, sessao, cobranca)) {
            sessao.revogar(agora);
            throw naoAutenticado();
        }
        sessao.registrarAtividade(agora);
        return usuario;
    }

    private boolean acessoValido(Usuario usuario, Sessao sessao, boolean cobranca) {
        if (!usuario.isAtivo() || (cobranca && usuario.getPerfil() != Perfil.ADMIN)) {
            return false;
        }
        Instant vigencia = relogioVigencia.instant();
        return assinaturas.findByEmpresaId(usuario.getEmpresaId())
                .filter(a -> sessao.correspondeAoAcesso(cobranca, a.getGeracaoAcesso()))
                .map(a -> cobranca ? a.permiteCobranca(vigencia) : a.elegivel(vigencia))
                .orElse(false);
    }

    private Sessao bloquearPorToken(String digest) {
        // Consultas escalares: não carregam entidade obsoleta antes de obter os locks.
        UUID sid = tokens.sessaoDoToken(digest).orElseThrow(AuthService::naoAutenticado);
        UUID usuarioId = sessoes.usuarioDaSessao(sid).orElseThrow(AuthService::naoAutenticado);
        var usuario = repo.bloquearIdentidade(usuarioId).orElseThrow(AuthService::naoAutenticado);
        return sessoes.bloquear(sid, usuario.getEmpresaId(), usuarioId).orElseThrow(AuthService::naoAutenticado);
    }

    private SessaoEmitida emitir(Usuario usuario, Sessao sessao, Instant agora) {
        String refresh = novoToken();
        tokens.save(new RefreshToken(sessao, digest(refresh), agora));
        String access = emitirBearer(usuario, sessao, agora, false, 900);
        return new SessaoEmitida(new UsuariosDto.Token(access, 900, mapper.view(usuario)), refresh);
    }

    private SessaoEmitida abrirSessao(Usuario usuario, Assinatura assinatura, Instant agora) {
        var sessao = sessoes.save(Sessao.comercial(usuario.getEmpresaId(), usuario.getId(), agora,
                assinatura.getGeracaoAcesso()));
        return emitir(usuario, sessao, agora);
    }

    private String novoToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String emitirBearer(Usuario usuario, Sessao sessao, Instant agora, boolean cobranca, long segundos) {
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api"))
                .subject(usuario.getId().toString()).claim("sid", sessao.getId().toString())
                .issuedAt(agora).expiresAt(agora.plusSeconds(segundos));
        if (cobranca) {
            claims.claim("cobranca", true);
        }
        return jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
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

    record ContextoContratacao(Usuario usuario, Sessao credencial, Assinatura assinatura) {
        Operador operador() {
            return new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
        }
    }
}
