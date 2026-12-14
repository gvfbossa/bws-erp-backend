package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.mapper.UsuarioMapper;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UsuarioRepository repo;

    private final PasswordEncoder encoder;

    private final JwtEncoder jwt;

    private final UsuarioMapper mapper;

    private final Clock clock;

    private final String dummy;

    public AuthService(UsuarioRepository repo, PasswordEncoder encoder, JwtEncoder jwt, UsuarioMapper mapper,
            Clock clock) {
        this.repo = repo;
        this.encoder = encoder;
        this.jwt = jwt;
        this.mapper = mapper;
        this.clock = clock;
        dummy = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public UsuariosDto.Token login(UsuariosDto.Login d) {
        if (d.senha().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AutenticacaoException("CREDENCIAIS_INVALIDAS", "Credenciais inválidas.");
        }
        var u = repo.findByEmail(UsuarioService.normalizar(d.email()));
        boolean senha = encoder.matches(d.senha(), u.map(x -> x.getSenhaHash()).orElse(dummy));
        if (!senha || u.isEmpty() || !u.get().isAtivo()) {
            throw new AutenticacaoException("CREDENCIAIS_INVALIDAS", "Credenciais inválidas.");
        }
        var now = clock.instant();
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api")).subject(u.get().getId()
                .toString()).issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        String token = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new UsuariosDto.Token(token, 900, mapper.view(u.get()));
    }
}
