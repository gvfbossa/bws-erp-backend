package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto;
import br.com.bossawebsolutions.bwserp.application.security.ContaPublicaLimiter;
import br.com.bossawebsolutions.bwserp.application.service.CadastroEmpresaService;
import br.com.bossawebsolutions.bwserp.application.service.RecuperacaoSenhaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ContaPublicaController {

    public static final String CADASTRO = "/api/v1/auth/cadastro";
    public static final String SOLICITACAO = "/api/v1/auth/recuperacao-senha/solicitacoes";
    public static final String REDEFINICAO = "/api/v1/auth/recuperacao-senha/redefinicao";

    private final CadastroEmpresaService cadastro;
    private final RecuperacaoSenhaService recuperacao;
    private final ContaPublicaLimiter limiter;

    public ContaPublicaController(CadastroEmpresaService cadastro, RecuperacaoSenhaService recuperacao,
            ContaPublicaLimiter limiter) {
        this.cadastro = cadastro;
        this.recuperacao = recuperacao;
        this.limiter = limiter;
    }

    @PostMapping(value = CADASTRO, consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastrar contratante PF ou PJ e primeiro administrador",
            description = "Responsável e endereço são obrigatórios para PF e PJ. Informe razão social e CNPJ para PJ. "
                    + "Confirme os Termos, as Condições e a ciência da Política em manifestacoes. "
                    + "O tenant fica inativo aguardando ativação. A resposta não cria sessão.")
    @ApiResponse(responseCode = "201", description = "Empresa e administrador criados, sem corpo.")
    public void cadastrar(@Valid @RequestBody ContaPublicaDto.Cadastro dados, HttpServletRequest request) {
        limiter.verificarCadastro(request.getRemoteAddr());
        cadastro.cadastrar(dados);
    }

    @PostMapping(value = SOLICITACAO, consumes = "application/json")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Solicitar recuperação de senha",
            description = "Resposta genérica para qualquer email válido dentro do limite de origem. "
                    + "O token enviado por email tem uso único e expira em 30 minutos. Uma nova emissão substitui a anterior.")
    @ApiResponse(responseCode = "202", description = "Resposta genérica sem corpo ou confirmação de envio.")
    public void solicitar(@Valid @RequestBody ContaPublicaDto.Solicitacao dados, HttpServletRequest request) {
        limiter.verificarSolicitacao(request.getRemoteAddr());
        recuperacao.solicitar(dados.email());
    }

    @PostMapping(value = REDEFINICAO, consumes = "application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Redefinir a senha com token de recuperação",
            description = "Consome o token, redefine a senha e revoga todas as sessões do titular.")
    @ApiResponse(responseCode = "204", description = "Senha redefinida e sessões revogadas, sem corpo.")
    public void redefinir(@Valid @RequestBody ContaPublicaDto.Redefinicao dados, HttpServletRequest request) {
        limiter.verificarRedefinicao(request.getRemoteAddr());
        recuperacao.redefinir(dados);
    }
}
