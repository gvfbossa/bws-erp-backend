package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.application.dto.MinhaContaDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.MinhaContaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(MinhaContaController.ROTA)
public class MinhaContaController {

    public static final String ROTA = "/api/v1/minha-conta";

    public static final String SENHA = ROTA + "/senha";

    private final MinhaContaService conta;
    private final AuthCookieFilter cookies;

    public MinhaContaController(MinhaContaService conta, AuthCookieFilter cookies) {
        this.conta = conta;
        this.cookies = cookies;
    }

    @GetMapping
    public MinhaContaDto.DadosPessoais consultar(@AuthenticationPrincipal Operador op) {
        return conta.consultar(op);
    }

    @PatchMapping(consumes = "application/json")
    public MinhaContaDto.DadosPessoais atualizar(@AuthenticationPrincipal Operador op,
            @Valid @RequestBody MinhaContaDto.EditarDadosPessoais dados) {
        return conta.atualizar(op, dados);
    }

    @PostMapping(path = "/senha", consumes = "application/json")
    public UsuariosDto.Token trocarSenha(@AuthenticationPrincipal Operador op,
            Authentication autenticacao,
            @Valid @RequestBody MinhaContaDto.TrocarSenha dados, HttpServletRequest request,
            HttpServletResponse response) {
        if (!(autenticacao.getDetails() instanceof UUID sessaoId)) {
            throw new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária.");
        }
        return cookies.entregarSessao(conta.trocarSenha(op, sessaoId, cookies.refresh(request), dados), response);
    }

    @GetMapping("/empresa")
    public MinhaContaDto.DadosEmpresa consultarEmpresa(@AuthenticationPrincipal Operador op) {
        return conta.consultarEmpresa(op);
    }

    @PatchMapping(path = "/empresa/endereco", consumes = "application/json")
    public MinhaContaDto.DadosEmpresa atualizarEndereco(@AuthenticationPrincipal Operador op,
            @Valid @RequestBody Endereco endereco) {
        return conta.atualizarEndereco(op, endereco);
    }

    @PostMapping(path = "/empresa/conversao-pj", consumes = "application/json")
    public MinhaContaDto.DadosEmpresa converterParaPj(@AuthenticationPrincipal Operador op,
            @Valid @RequestBody MinhaContaDto.ConverterParaPj dados) {
        return conta.converterParaPj(op, dados);
    }
}
