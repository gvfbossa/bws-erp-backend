package br.com.bossawebsolutions.bwserp.web.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.exception.LimiteLoginException;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.OptimisticLockException;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ErrosTest {

    static Stream<Arguments> falhas() {
        return Stream.of(Arguments.of(RegraException.validacao("QUANTIDADE_INVALIDA", "Quantidade deve ser positiva."),
                400, "QUANTIDADE_INVALIDA"), Arguments.of(RegraException.conflito("ESTOQUE_INSUFICIENTE",
                "Saldo insuficiente."), 409, "ESTOQUE_INSUFICIENTE"), Arguments.of(RegraException.ausente(), 404,
                "NAO_ENCONTRADO"), Arguments.of(RegraException.proibido(), 403, "ACESSO_NEGADO"),
                Arguments.of(new AutenticacaoException("CREDENCIAIS_INVALIDAS", "Credenciais inválidas."), 401,
                "CREDENCIAIS_INVALIDAS"), Arguments.of(new AutenticacaoException("NAO_AUTENTICADO",
                "Autenticação necessária."), 401, "NAO_AUTENTICADO"), Arguments.of(new LimiteLoginException(), 429,
                "LIMITE_LOGIN"), Arguments.of(new OptimisticLockingFailureException("Detalhe interno sintético"), 409,
                "CONFLITO"), Arguments.of(new OptimisticLockException("Detalhe interno sintético"), 409, "CONFLITO"));
    }

    @Test
    void erro406UsaProblemDetailQuandoConsumidorAceitaEssaRepresentacao() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new NegociacaoController()).setControllerAdvice(new Erros()).build();
        mvc.perform(get("/negociacao").accept(MediaType.APPLICATION_PROBLEM_JSON)).andExpect(status().isNotAcceptable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON)).andExpect(jsonPath("$.status")
                .value(406)).andExpect(jsonPath("$.code").value("MIDIA_NAO_ACEITAVEL"));
    }

    @RestController
    static class NegociacaoController {

        @GetMapping("/negociacao")
        public void consultar() throws HttpMediaTypeNotAcceptableException {
            throw new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON));
        }
    }

    @ParameterizedTest
    @MethodSource("falhas")
    void traduzFalhaSemAlterarContrato(RuntimeException falha, int status, String code) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new FalhaController(falha)).setControllerAdvice(new Erros()).build();
        mvc.perform(get("/falha")).andExpect(status().is(status)).andExpect(content()
                .contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.detail")
                .value(code.equals("CONFLITO") ? "Operação em conflito. Consulte o estado atual e tente novamente." : falha.getMessage()))
                .andExpect(jsonPath("$.tipo").doesNotExist()).andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @RestController
    static class FalhaController {

        private final RuntimeException falha;

        FalhaController(RuntimeException falha) {
            this.falha = falha;
        }

        @GetMapping("/falha")
        public void executar() {
            throw falha;
        }
    }
}
