package br.com.bossawebsolutions.bwserp.web.exception;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

class DiagnosticoErrosTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(Erros.class);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FalhasController()).setControllerAdvice(new Erros())
            .build();

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void capturarLogs() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void liberarCaptura() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void correlaciona500ComUmUnicoEventoSemDadosSensiveis() throws Exception {
        var resultado = mvc.perform(get("/falha/dado-pessoal-sintetico").queryParam("token", "token-secreto-sintetico")
                .header("X-Request-Id", "identidade-sintetica")).andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.code")
                .value("ERRO_INTERNO")).andExpect(jsonPath("$.stackTrace").doesNotExist()).andReturn();
        String body = resultado.getResponse().getContentAsString();
        String evento = json.readTree(body).path("eventId").asString();
        assertThatCode(() -> UUID.fromString(evento)).doesNotThrowAnyException();
        assertThat(appender.list).hasSize(1);
        var log = appender.list.getFirst();
        assertThat(log.getLevel()).isEqualTo(Level.ERROR);
        assertThat(log.getFormattedMessage()).contains(evento, "IllegalStateException", "FalhasController#falhar");
        assertThat(log.getThrowableProxy()).isNull();
        assertThat(log.getArgumentArray()).allSatisfy(valor -> assertThat(valor).isInstanceOf(String.class));
        assertThat(log.getFormattedMessage()).doesNotContain("senha-sintetica", "token-secreto-sintetico",
                "hash-sintetico", "pessoa@example.invalid", "causa-sensivel", "frame-sensivel",
                "dado-pessoal-sintetico", "identidade-sintetica");
        assertThat(body).doesNotContain("senha-sintetica", "IllegalStateException", "causa-sensivel", "frame-sensivel");
    }

    @Test
    void requisicoesDistintasRecebemEventosDistintosSemDuplicacao() throws Exception {
        var primeiro = mvc.perform(get("/falha/primeiro")).andExpect(status().isInternalServerError()).andReturn();
        var segundo = mvc.perform(get("/falha/segundo")).andExpect(status().isInternalServerError()).andReturn();
        String id1 = json.readTree(primeiro.getResponse().getContentAsString()).path("eventId").asString();
        String id2 = json.readTree(segundo.getResponse().getContentAsString()).path("eventId").asString();
        assertThat(id1).isNotEqualTo(id2);
        assertThat(appender.list).hasSize(2);
    }

    @Test
    void ausenciaDeHandlerNaoImpedeDiagnosticoSeguro() {
        var request = new MockHttpServletRequest();
        request.setRequestURI("/dado-pessoal-sintetico");
        var resposta = new Erros().interno(new IllegalStateException("segredo-sintetico"), request);
        assertThat(resposta.getStatusCode().value()).isEqualTo(500);
        assertThat(resposta.getBody().getProperties()).containsKey("eventId");
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getFormattedMessage()).contains(resposta.getBody().getProperties()
                .get("eventId").toString(), "operacao=indisponivel").doesNotContain("segredo-sintetico",
                "dado-pessoal-sintetico");
        assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
    }

    @Test
    void falhasEsperadasNaoGeramEventoDeErroInterno() throws Exception {
        mvc.perform(get("/regra")).andExpect(status().isConflict()).andExpect(jsonPath("$.eventId").doesNotExist());
        mvc.perform(get("/numero").param("valor", "invalido")).andExpect(status().isBadRequest());
        assertThat(appender.list).isEmpty();
    }

    @Test
    void naoIntroduzEstadoMdcEntreRequisicoes() throws Exception {
        Map<String, String> anterior = MDC.getCopyOfContextMap();
        try {
            MDC.clear();
            mvc.perform(get("/falha/um")).andExpect(status().isInternalServerError());
            assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
            MDC.put("contextoAnterior", "sintetico");
            mvc.perform(get("/falha/dois")).andExpect(status().isInternalServerError());
            assertThat(MDC.getCopyOfContextMap()).containsExactly(Map.entry("contextoAnterior", "sintetico"));
        } finally {
            MDC.clear();
            if (anterior != null) {
                MDC.setContextMap(anterior);
            }
        }
    }

    @RestController
    static class FalhasController {

        @GetMapping("/falha/{segmento}")
        void falhar() {
            var excecao = new IllegalStateException("senha-sintetica token-secreto-sintetico hash-sintetico pessoa@example.invalid",
                    new RuntimeException("causa-sensivel"));
            excecao.setStackTrace(new StackTraceElement[] { new StackTraceElement("frame-sensivel", "senha-sintetica",
                    "pessoa@example.invalid", 1) });
            throw excecao;
        }

        @GetMapping("/regra")
        void regra() {
            throw RegraException.conflito("REGRA", "Conflito sintético.");
        }

        @GetMapping("/numero")
        int numero(@RequestParam int valor) {
            return valor;
        }
    }
}
