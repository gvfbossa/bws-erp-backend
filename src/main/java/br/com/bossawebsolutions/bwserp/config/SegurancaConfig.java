package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.web.controller.MinhaContaController;
import br.com.bossawebsolutions.bwserp.web.controller.ArrependimentoController;
import br.com.bossawebsolutions.bwserp.web.controller.AssinaturaController;
import br.com.bossawebsolutions.bwserp.web.controller.CobrancaController;
import br.com.bossawebsolutions.bwserp.web.controller.ContratacaoController;
import br.com.bossawebsolutions.bwserp.web.controller.DocumentosJuridicosController;
import br.com.bossawebsolutions.bwserp.web.controller.StripeWebhookController;
import br.com.bossawebsolutions.bwserp.web.controller.ContaPublicaController;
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
import org.springframework.boot.web.servlet.FilterRegistrationBean;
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
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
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
        OAuth2TokenValidator<Jwt> audiencia = jwt -> jwt.getAudience() != null
                && jwt.getAudience().contains("bwserp-api") ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        var subject = new JwtClaimValidator<String>(JwtClaimNames.SUB, SegurancaConfig::subjectValido);
        OAuth2TokenValidator<Jwt> sid = jwt -> jwt.getClaims().get("sid") instanceof String valor
                && subjectValido(valor) ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp, expiracao,
                new JwtIssuerValidator("bwserp"), audiencia, subject, sid));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AuthService auth, AuthCookieFilter cookieFilter,
            ErrosSeguranca errosSeguranca,
            @Value("${bwserp.cors-origins:}") String origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip).filter(s -> !s.isEmpty()
                && !s.contains("*")).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        cors.setAllowCredentials(false);
        var authCors = new CorsConfiguration(cors);
        authCors.setAllowCredentials(true);
        authCors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-CSRF-TOKEN"));
        authCors.setExposedHeaders(List.of("X-CSRF-TOKEN"));
        var source = new UrlBasedCorsConfigurationSource();
        for (String route : List.of("csrf", "login", "refresh", "logout", "logout-all")) {
            source.registerCorsConfiguration("/api/v1/auth/" + route, authCors);
        }
        source.registerCorsConfiguration(MinhaContaController.SENHA, authCors);
        var contratacaoCors = new CorsConfiguration(authCors);
        contratacaoCors.addAllowedHeader(ContratacaoController.FLUXO);
        contratacaoCors.addExposedHeader("Retry-After");
        source.registerCorsConfiguration(ContratacaoController.ROTA, contratacaoCors);
        source.registerCorsConfiguration(ContratacaoController.ROTA + "/*", contratacaoCors);
        source.registerCorsConfiguration("/**", cors);
        // Antiforgery assinado no filtro específico; demais módulos continuam Bearer.
        http.csrf(c -> c.disable())
                .addFilterBefore(cookieFilter, BearerTokenAuthenticationFilter.class)
                .cors(c -> c.configurationSource(source))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .formLogin(c -> c.disable())
                .httpBasic(c -> c.disable())
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/refresh",
                                "/api/v1/auth/logout", "/api/v1/auth/logout-all", ContaPublicaController.CADASTRO,
                                ContaPublicaController.SOLICITACAO, ContaPublicaController.REDEFINICAO,
                                ContratacaoController.ACESSO, ContratacaoController.CHECKOUT, ContratacaoController.SESSAO,
                                AssinaturaController.ACESSO, StripeWebhookController.ROTA).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/actuator/health",
                                ContratacaoController.ROTA, DocumentosJuridicosController.DOCUMENTOS,
                                DocumentosJuridicosController.DOCUMENTO).permitAll()
                        .requestMatchers("/api/v1/plataforma/**").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, CobrancaController.CHECKOUT, CobrancaController.PORTAL,
                                ArrependimentoController.ROTA)
                                .hasAnyRole("ADMIN", "COBRANCA")
                        .requestMatchers(HttpMethod.GET, AssinaturaController.ROTA, DocumentosJuridicosController.ACEITES,
                                DocumentosJuridicosController.COPIA, ArrependimentoController.ROTA,
                                ArrependimentoController.PROTOCOLO, ArrependimentoController.CONTRATACOES)
                                .hasAnyRole("ADMIN", "COBRANCA")
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").hasAnyRole("ADMIN", "VENDEDOR", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/produtos", "/api/v1/estoque/entradas",
                                "/api/v1/estoque/ajustes", "/api/v1/vendas/*/cancelamento",
                                "/api/v1/vendas/*/pagamentos/*/estorno").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/produtos/*").hasRole("ADMIN")
                        .requestMatchers("/api/v1/usuarios/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html").hasRole("ADMIN")
                        .anyRequest().hasAnyRole("ADMIN", "VENDEDOR"))
                .exceptionHandling(e -> e.authenticationEntryPoint(errosSeguranca).accessDeniedHandler(errosSeguranca))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(errosSeguranca)
                        .jwt(j -> j.jwtAuthenticationConverter(jwt -> autenticar(jwt, auth))));
        return http.build();
    }

    @Bean
    FilterRegistrationBean<AuthCookieFilter> cookieFilterRegistration(AuthCookieFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    private UsernamePasswordAuthenticationToken autenticar(Jwt jwt, AuthService auth) {
        if (!subjectValido(jwt.getSubject()) || !subjectValido(jwt.getClaimAsString("sid"))) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
        }
        var usuarioId = UUID.fromString(jwt.getSubject());
        try {
            UUID sessaoId = UUID.fromString(jwt.getClaimAsString("sid"));
            boolean cobranca = Boolean.TRUE.equals(jwt.getClaims().get("cobranca"));
            var usuario = cobranca ? auth.autenticarCobranca(usuarioId, sessaoId) : auth.autenticar(usuarioId, sessaoId);
            var operador = new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
            var autoridade = new SimpleGrantedAuthority(cobranca ? "ROLE_COBRANCA" : "ROLE_" + usuario.getPerfil().name());
            var autenticacao = new UsernamePasswordAuthenticationToken(operador, jwt, List.of(autoridade));
            autenticacao.setDetails(sessaoId);
            return autenticacao;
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
