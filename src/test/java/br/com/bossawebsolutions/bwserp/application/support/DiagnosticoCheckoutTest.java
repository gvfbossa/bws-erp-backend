package br.com.bossawebsolutions.bwserp.application.support;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.stripe.exception.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

class DiagnosticoCheckoutTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger("bwserp.homologacao.checkout202");

    @Test
    void registraSomenteFormaEFlagsSemCorpoMensagemCausaOuIdentidades() {
        var captura = new ListAppender<ILoggingEvent>();
        captura.start();
        Level nivel = logger.getLevel();
        boolean aditivo = logger.isAdditive();
        logger.setLevel(Level.DEBUG);
        logger.setAdditive(false);
        logger.addAppender(captura);
        var json = JsonMapper.builder().build();
        String corpo = """
                {"customer":"cus_SinteticoSigiloso","client_secret":"segredo_Sintetico",
                 "line_items":{"data":[{"quantity":1,"price":"price_SinteticoSigiloso"}],"has_more":false}}
                """;
        try {
            DiagnosticoCheckout.observarRespostaSessao(json, corpo);
            assertThat(captura.list).isEmpty();

            DiagnosticoCheckout.iniciar();
            DiagnosticoCheckout.observarRespostaSessao(json, corpo);
            DiagnosticoCheckout.observarRespostaSessao(json,
                    """
                    {"line_items":{"data":[{"quantity":"valorSigiloso","price":{"id":"price_Sigiloso"}}]}}
                    """);
            DiagnosticoCheckout.falhaStripe("stripe_leitura",
                    new ApiException("corpoSigiloso", "req_Sigiloso", "codigoSigiloso", 200,
                            new IllegalArgumentException("causaSigilosa")));
            assertThat(DiagnosticoCheckout.verificar("sessao.client_secret_formato", false)).isFalse();
            DiagnosticoCheckout.encerrar();

            DiagnosticoCheckout.evento("checkout_202", "fora_da_rodada");
            List<String> linhas = captura.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertThat(linhas).hasSize(5);
            assertThat(linhas.get(1)).endsWith(
                    "etapa=stripe_resposta_antes_sdk line_items=1 has_more=false quantity_primeiro=1 price_primeiro=texto");
            assertThat(linhas.get(2)).endsWith(
                    "etapa=stripe_resposta_antes_sdk line_items=1 has_more=ausente quantity_primeiro=texto price_primeiro=objeto");
            assertThat(linhas.get(3)).endsWith("etapa=stripe_leitura motivo=stripe_desserializacao_2xx");
            assertThat(linhas.get(4)).endsWith("criterio=sessao.client_secret_formato resultado=false");
            assertThat(String.join("\n", linhas)).doesNotContain("Sigiloso", "Sigilosa", "segredo_Sintetico");
            assertThat(captura.list).allSatisfy(evento -> assertThat(evento.getThrowableProxy()).isNull());
        } finally {
            DiagnosticoCheckout.encerrar();
            logger.detachAppender(captura);
            logger.setAdditive(aditivo);
            logger.setLevel(nivel);
            captura.stop();
        }
    }
}
