package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.web.exception.ErrosSeguranca;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SegurancaConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecretKeySpec jwtKey(@Value("${bwserp.jwt-secret}") String value) {
        try {
            byte[] bytes = Base64.getDecoder().decode(value);
            if (bytes.length < 32) {
                throw new IllegalArgumentException();
            }
            return new SecretKeySpec(bytes, "HmacSHA256");
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Configure BWSERP_JWT_SECRET em Base64 com ao menos 32 bytes aleatórios.");
        }
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKeySpec key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKeySpec key, Clock clock) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamp = new JwtTimestampValidator(Duration.ZERO);
        timestamp.setClock(clock);
        var expiracao = new JwtClaimValidator<Instant>(JwtClaimNames.EXP, exp -> exp != null && clock.instant()
                .isBefore(exp));
        OAuth2TokenValidator<Jwt> audiencia = jwt -> jwt.getAudience() != null && jwt.getAudience()
                .contains("bwserp-api") ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        var subject = new JwtClaimValidator<String>(JwtClaimNames.SUB, SegurancaConfig::subjectValido);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp, expiracao,
                new JwtIssuerValidator("bwserp"), audiencia, subject));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, UsuarioService usuarios, ErrosSeguranca errosSeguranca,
            @Value("${bwserp.cors-origins:}") String origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip).filter(s -> !s.isEmpty()
                && !s.contains("*")).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        cors.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        http.csrf(c -> c.disable())
                .cors(c -> c.configurationSource(source))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .formLogin(c -> c.disable())
                .httpBasic(c -> c.disable())
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/login", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/produtos", "/api/v1/estoque/entradas",
                                "/api/v1/estoque/ajustes", "/api/v1/vendas/*/cancelamento",
                                "/api/v1/vendas/*/pagamentos/*/estorno").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/produtos/*").hasRole("ADMIN")
                        .requestMatchers("/api/v1/usuarios/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(errosSeguranca).accessDeniedHandler(errosSeguranca))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(errosSeguranca)
                        .jwt(j -> j.jwtAuthenticationConverter(jwt -> autenticar(jwt, usuarios))));
        return http.build();
    }

    private UsernamePasswordAuthenticationToken autenticar(Jwt jwt, UsuarioService usuarios) {
        if (!subjectValido(jwt.getSubject())) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
        }
        var usuarioId = UUID.fromString(jwt.getSubject());
        try {
            var usuario = usuarios.ativo(usuarioId);
            var operador = new Operador(usuario.getId(), usuario.getPerfil());
            var autoridade = new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name());
            return new UsernamePasswordAuthenticationToken(operador, jwt, List.of(autoridade));
        } catch (AutenticacaoException e) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
        }
    }

    private static boolean subjectValido(String subject) {
        if (subject == null || subject.length() != 36) {
            return false;
        }
        try {
            return UUID.fromString(subject).toString().equalsIgnoreCase(subject);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
