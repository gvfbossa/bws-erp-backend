package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;
    private final UsuarioService usuarios;
    private final LoginLimiter limiter;
    private final AuthCookieFilter cookies;

    public AuthController(AuthService auth, UsuarioService usuarios, LoginLimiter limiter, AuthCookieFilter cookies) {
        this.auth = auth;
        this.usuarios = usuarios;
        this.limiter = limiter;
        this.cookies = cookies;
    }

    @GetMapping("/csrf")
    @Operation(summary = "Obter antiforgery antes do login ou da renovação",
            description = "Origem exata obrigatória por Origin ou, neste GET, Referer. Enviar cookies. "
                    + "Devolve csrfToken para X-CSRF-TOKEN e cookie HttpOnly vinculado ao refresh atual.")
    public UsuariosDto.Csrf csrf(HttpServletRequest request, HttpServletResponse response) {
        return new UsuariosDto.Csrf(cookies.emitirCsrf(response, cookies.refresh(request)));
    }

    @PostMapping(value = "/login", consumes = "application/json")
    public UsuariosDto.Token login(@Valid @RequestBody UsuariosDto.Login d, HttpServletRequest request,
            HttpServletResponse response) {
        limiter.verificar(request.getRemoteAddr());
        var sessao = auth.login(d);
        fecharContratacao(request, response);
        return cookies.entregarSessao(sessao, response);
    }

    @PostMapping("/refresh")
    public UsuariosDto.Token refresh(HttpServletRequest request, HttpServletResponse response) {
        try {
            return cookies.entregarSessao(auth.refresh(cookies.refresh(request)), response);
        } catch (AutenticacaoException e) {
            cookies.limpar(response);
            throw e;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        fecharContratacao(request, response);
        auth.logout(cookies.refresh(request));
        cookies.limpar(response);
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(HttpServletRequest request, HttpServletResponse response) {
        fecharContratacao(request, response);
        try {
            auth.logoutAll(cookies.refresh(request));
        } finally {
            cookies.limpar(response);
        }
    }

    @GetMapping("/me")
    public UsuariosDto.UsuarioView me(@AuthenticationPrincipal Operador op) {
        return usuarios.me(op);
    }

    private void fecharContratacao(HttpServletRequest request, HttpServletResponse response) {
        String token = cookies.contratacao(request);
        if (token != null) {
            auth.revogarContratacao(token);
            cookies.limparContratacao(response);
        }
    }
}
