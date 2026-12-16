package br.com.bossawebsolutions.bwserp.application.security;

import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.web.controller.AssinaturaController;
import br.com.bossawebsolutions.bwserp.web.controller.StripeWebhookController;
import br.com.bossawebsolutions.bwserp.web.exception.ErrosSeguranca;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Antiforgery stateless assinado e vinculado ao refresh; nenhum token em logs. */
@Component
public class AuthCookieFilter extends OncePerRequestFilter {

    private static final List<RequestMatcher> COOKIE_ROUTES = List.of(
            "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout", "/api/v1/auth/logout-all")
            .stream().<RequestMatcher>map(path -> PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path))
            .toList();
    private static final RequestMatcher AUTH_ROUTES = PathPatternRequestMatcher.withDefaults()
            .matcher("/api/v1/auth/**");
    private static final List<RequestMatcher> ROTAS_RESTRITAS = List.of(
            AssinaturaController.ROTA + "/**", "/api/v1/plataforma/**", StripeWebhookController.ROTA)
            .stream().<RequestMatcher>map(path -> PathPatternRequestMatcher.withDefaults().matcher(path)).toList();
    private static final RequestMatcher BOOTSTRAP = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.GET, "/api/v1/auth/csrf");
    private final SecretKeySpec key;
    private final Clock clock;
    private final ErrosSeguranca erros;
    private final List<String> origins;
    private final boolean secure;
    private final SecureRandom random = new SecureRandom();

    public AuthCookieFilter(SecretKeySpec key, Clock clock, ErrosSeguranca erros,
            @Value("${bwserp.cors-origins:}") String origins,
            @Value("${bwserp.auth-cookie-secure:true}") boolean secure) {
        this.key = key;
        this.clock = clock;
        this.erros = erros;
        this.origins = Arrays.stream(origins.split(",")).map(String::strip)
                .filter(s -> !s.isEmpty() && !s.contains("*")).toList();
        this.secure = secure;
        if (!secure && (this.origins.isEmpty() || !this.origins.stream().allMatch(this::loopback))) {
            throw new IllegalStateException("Cookie sem Secure exige origens HTTP exclusivamente de loopback.");
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Usar a mesma interpretação de caminho do Security/MVC, inclusive segmentos codificados.
        if (AUTH_ROUTES.matches(request) || ROTAS_RESTRITAS.stream().anyMatch(m -> m.matches(request))) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        }
        boolean bootstrap = BOOTSTRAP.matches(request);
        boolean mutation = COOKIE_ROUTES.stream().anyMatch(matcher -> matcher.matches(request));
        if ((bootstrap || mutation) && (!origemPermitida(request, bootstrap)
                || (mutation && !csrfValido(request)))) {
            erros.handle(request, response, new AccessDeniedException("Operação não permitida."));
            return;
        }
        chain.doFilter(request, response);
    }

    public String refresh(HttpServletRequest request) {
        return cookie(request, refreshName());
    }

    public void definirRefresh(HttpServletResponse response, String refresh) {
        response.addHeader(HttpHeaders.SET_COOKIE, criarCookie(refreshName(), refresh).build().toString());
    }

    public String emitirCsrf(HttpServletResponse response, String refresh) {
        byte[] nonce = new byte[32];
        random.nextBytes(nonce);
        String payload = (clock.instant().getEpochSecond() + 86400) + "." + base64(nonce);
        String token = payload + "." + assinar(payload, refresh);
        response.addHeader(HttpHeaders.SET_COOKIE, criarCookie(csrfName(), token).build().toString());
        return token;
    }

    public void limpar(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, criarCookie(refreshName(), "").maxAge(0).build().toString());
        response.addHeader(HttpHeaders.SET_COOKIE, criarCookie(csrfName(), "").maxAge(0).build().toString());
    }

    private ResponseCookie.ResponseCookieBuilder criarCookie(String nome, String valor) {
        return ResponseCookie.from(nome, valor).httpOnly(true).secure(secure).sameSite("Strict").path("/");
    }

    private String refreshName() {
        return secure ? "__Host-bwserp-refresh" : "bwserp-refresh";
    }

    private String csrfName() {
        return secure ? "__Host-bwserp-csrf" : "bwserp-csrf";
    }

    private String cookie(HttpServletRequest request, String nome) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        var encontrados = Arrays.stream(cookies).filter(c -> c.getName().equals(nome)).toList();
        // Cookies duplicados são ambíguos: falhar fechado, inclusive em desenvolvimento.
        return encontrados.size() == 1 ? encontrados.getFirst().getValue() : null;
    }

    private boolean csrfValido(HttpServletRequest request) {
        String token = request.getHeader("X-CSRF-TOKEN");
        String cookie = cookie(request, csrfName());
        if (token == null || cookie == null || token.length() > 160 || !igual(token, cookie)) {
            return false;
        }
        var partes = token.split("\\.");
        if (partes.length != 3 || !partes[1].matches("[A-Za-z0-9_-]{43}")) {
            return false;
        }
        try {
            long exp = Long.parseLong(partes[0]);
            long agora = clock.instant().getEpochSecond();
            return exp > agora && exp <= agora + 86400
                    && igual(partes[2], assinar(partes[0] + "." + partes[1], refresh(request)));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String assinar(String payload, String refresh) {
        String contexto = refresh == null ? "pre-login" : AuthService.digest(refresh);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return base64(mac.doFinal(("bwserp-csrf-v1\n" + payload + "\n" + contexto)
                    .getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Proteção de requisição indisponível.");
        }
    }

    private boolean origemPermitida(HttpServletRequest request, boolean bootstrap) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null && bootstrap) {
            try {
                URI referer = URI.create(request.getHeader(HttpHeaders.REFERER));
                origin = new URI(referer.getScheme(), null, referer.getHost(), referer.getPort(), null, null, null)
                        .toString();
            } catch (Exception e) {
                return false;
            }
        }
        return origin != null && origins.contains(origin);
    }

    private boolean loopback(String origin) {
        try {
            URI uri = URI.create(origin);
            return "http".equals(uri.getScheme())
                    && Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
    }

    private static boolean igual(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
