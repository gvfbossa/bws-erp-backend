package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
public class ContratacaoController {

    public static final String ROTA = AssinaturaController.ROTA + "/contratacao";
    public static final String ACESSO = ROTA + "/acesso";
    public static final String CHECKOUT = ROTA + "/checkout";
    public static final String SESSAO = ROTA + "/sessao";
    public static final String FLUXO = "X-Contratacao-Fluxo";

    private final AuthService auth;
    private final CheckoutService checkout;
    private final AuthCookieFilter cookies;
    private final LoginLimiter limiter;

    public ContratacaoController(AuthService auth, CheckoutService checkout, AuthCookieFilter cookies,
            LoginLimiter limiter) {
        this.auth = auth;
        this.checkout = checkout;
        this.cookies = cookies;
        this.limiter = limiter;
    }

    @PostMapping(value = ACESSO, consumes = "application/json")
    @Operation(summary = "Abrir acesso temporário para contratar", description = "Usar o antiforgery de /auth/csrf.")
    public ContratacaoDto.Acesso acesso(@Valid @RequestBody UsuariosDto.Login dados, HttpServletRequest request,
            HttpServletResponse response) {
        limiter.verificar(request.getRemoteAddr());
        var acesso = auth.iniciarContratacao(dados);
        auth.revogarContratacao(cookies.contratacao(request));
        String csrf = cookies.definirContratacao(response, acesso.token());
        return new ContratacaoDto.Acesso(acesso.fluxo(), acesso.usuarioId(), acesso.expiraEm(), csrf);
    }

    @PostMapping(CHECKOUT)
    @Operation(summary = "Preparar ou recuperar Checkout Elements",
            description = "Nova tentativa exige manifestações vigentes e oferta. Uma tentativa com prova permite retomada sem corpo.")
    @ApiResponse(responseCode = "200", description = "Client secret e expiração da sessão utilizável.", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Tentativa ou confirmação em processamento. Consulte o andamento.")
    public ResponseEntity<ContratacaoDto.Checkout> checkout(@RequestHeader(FLUXO) UUID fluxo, HttpServletRequest request,
            @Valid @RequestBody(required = false) JuridicoDto.Contratacao aceite) {
        var resultado = checkout.contratarElements(cookies.contratacao(request), fluxo, aceite);
        return resultado == null ? aguardando() : ResponseEntity.ok(resultado);
    }

    @GetMapping(ROTA)
    @Operation(summary = "Consultar o andamento da contratação", description = "Consulta local, sem mutações.")
    public ContratacaoDto.Andamento consultar(@RequestHeader(FLUXO) UUID fluxo, HttpServletRequest request) {
        return checkout.consultarContratacao(cookies.contratacao(request), fluxo);
    }

    @PostMapping(SESSAO)
    @Operation(summary = "Trocar a credencial de contratação pela sessão do ERP")
    @ApiResponse(responseCode = "200", description = "Sessão ERP emitida após confirmação.", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Elegibilidade ainda pendente.")
    public ResponseEntity<UsuariosDto.Token> sessao(@RequestHeader(FLUXO) UUID fluxo, HttpServletRequest request,
            HttpServletResponse response) {
        var sessao = auth.trocarContratacao(cookies.contratacao(request), fluxo);
        if (sessao == null) {
            return aguardando();
        }
        cookies.limparContratacao(response);
        return ResponseEntity.ok(cookies.entregarSessao(sessao, response));
    }

    private static <T> ResponseEntity<T> aguardando() {
        return ResponseEntity.accepted().header(HttpHeaders.RETRY_AFTER, "2").build();
    }
}
