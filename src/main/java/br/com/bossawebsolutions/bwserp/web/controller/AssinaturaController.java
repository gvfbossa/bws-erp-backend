package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AssinaturaController {

    public static final String ROTA = "/api/v1/assinatura";
    public static final String ACESSO = ROTA + "/acesso";

    private final AuthService auth;
    private final PlataformaService plataforma;
    private final LoginLimiter limiter;

    public AssinaturaController(AuthService auth, PlataformaService plataforma, LoginLimiter limiter) {
        this.auth = auth;
        this.plataforma = plataforma;
        this.limiter = limiter;
    }

    @PostMapping(value = ACESSO, consumes = "application/json")
    @Operation(summary = "Emitir autorização restrita de cobrança",
            description = "ADMIN ativo de empresa pendente ou sem cobertura. Bearer de cinco minutos sem refresh.")
    public UsuariosDto.TokenCobranca acesso(@Valid @RequestBody UsuariosDto.Login dados, HttpServletRequest request) {
        limiter.verificar(request.getRemoteAddr());
        return auth.loginCobranca(dados);
    }

    @GetMapping(ROTA)
    @Operation(summary = "Consultar a assinatura do próprio tenant",
            description = "ADMIN com sessão vigente ou autorização restrita de cobrança.")
    public AssinaturaDto.Situacao consultar(@AuthenticationPrincipal Operador op) {
        return plataforma.consultarPropria(op);
    }
}
