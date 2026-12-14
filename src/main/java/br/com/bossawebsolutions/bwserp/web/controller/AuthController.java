package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;

    private final UsuarioService usuarios;

    private final LoginLimiter limiter;

    public AuthController(AuthService auth, UsuarioService usuarios, LoginLimiter limiter) {
        this.auth = auth;
        this.usuarios = usuarios;
        this.limiter = limiter;
    }

    @PostMapping("/login")
    public UsuariosDto.Token login(@Valid @RequestBody UsuariosDto.Login d, HttpServletRequest request) {
        limiter.verificar(request.getRemoteAddr());
        return auth.login(d);
    }

    @GetMapping("/me")
    public UsuariosDto.UsuarioView me(@AuthenticationPrincipal Operador op) {
        return usuarios.me(op);
    }
}
