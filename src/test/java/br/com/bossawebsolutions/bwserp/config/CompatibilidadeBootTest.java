package br.com.bossawebsolutions.bwserp.config;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.web.exception.Erros;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.web.ErrorProperties;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Carrega a configuração JSON real do projeto sem iniciar servidor ou persistência. */
class CompatibilidadeBootTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(PropriedadesDeErro.class, JsonConfig.class);

    @Test
    void preservaPoliticasJsonConfiguradasSemPonteJackson2() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(JsonMapper.class);
            var json = context.getBean(JsonMapper.class);
            assertThat(json.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isTrue();
            assertThat(json.isEnabled(DeserializationFeature.ACCEPT_FLOAT_AS_INT)).isFalse();
            assertThat(json.isEnabled(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)).isFalse();
            assertThat(json.isEnabled(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)).isTrue();
        });
    }

    @Test
    void preservaDecimaisSemPerdaDePrecisaoNomesENulosOpcionais() {
        runner.run(context -> {
            var json = context.getBean(JsonMapper.class);
            var preco = new BigDecimal("99999999999999999.99");
            var view = new ProdutoDto.View(UUID.randomUUID(), "SINTETICO", "Produto sintético", null,
                    null, preco, false, true);
            String corpo = json.writeValueAsString(view);
            var arvore = json.readTree(corpo);
            assertThat(corpo).contains("\"precoVenda\":99999999999999999.99");
            assertThat(arvore.path("id").asString()).isEqualTo(view.id().toString());
            assertThat(arvore.has("descricao")).isTrue();
            assertThat(arvore.path("descricao").isNull()).isTrue();
            assertThat(arvore.path("pesoGramas").isNull()).isTrue();
            assertThat(arvore.has("preco_venda")).isFalse();
            assertThat(json.readValue(corpo, ProdutoDto.View.class)).isEqualTo(view);
        });
    }

    @Test
    void preservaLocalDateInstantEEnumsComoStrings() {
        runner.run(context -> {
            var json = context.getBean(JsonMapper.class);
            var entrada = new EstoqueDto.Entrada(UUID.randomUUID(), "SINTETICO",
                    LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1), new BigDecimal("1.20"), 10);
            var recebidoEm = Instant.parse("2026-12-07T12:00:00.123456Z");
            var pagamento = new PagamentoDto.View(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    new BigDecimal("12.30"), Forma.PIX, recebidoEm, StatusPagamento.RECEBIDO, null, null, null, null, null);
            String corpoEntrada = json.writeValueAsString(entrada);
            String corpoPagamento = json.writeValueAsString(pagamento);
            assertThat(json.readTree(corpoEntrada).path("fabricacao").asString()).isEqualTo("2026-12-01");
            assertThat(json.readTree(corpoPagamento).path("recebidoEm").asString())
                    .isEqualTo("2026-12-07T12:00:00.123456Z");
            assertThat(json.readTree(corpoPagamento).path("forma").asString()).isEqualTo("PIX");
            assertThat(json.readValue(corpoEntrada, EstoqueDto.Entrada.class)).isEqualTo(entrada);
            assertThat(json.readValue(corpoPagamento, PagamentoDto.View.class)).isEqualTo(pagamento);
        });
    }

    @Test
    void preservaExtensoesProblemDetailNoNivelSuperior() {
        runner.run(context -> {
            var erro = Erros.problema(500, "ERRO_INTERNO", "Não foi possível concluir a operação.");
            String evento = UUID.randomUUID().toString();
            erro.setProperty("eventId", evento);
            var json = context.getBean(JsonMapper.class).valueToTree(erro);
            assertThat(json.path("status").asInt()).isEqualTo(500);
            assertThat(json.path("code").asString()).isEqualTo("ERRO_INTERNO");
            assertThat(json.path("eventId").asString()).isEqualTo(evento);
            assertThat(json.has("properties")).isFalse();
            assertThat(json.has("stackTrace")).isFalse();
        });
    }

    @Test
    void propriedadesDeErroMigradasMantemSigiloEProbesContinuamDesabilitadas() {
        runner.run(context -> {
            var erros = context.getBean(WebProperties.class).getError();
            assertThat(erros.getIncludeMessage()).isEqualTo(ErrorProperties.IncludeAttribute.NEVER);
            assertThat(erros.getIncludeStacktrace()).isEqualTo(ErrorProperties.IncludeAttribute.NEVER);
            assertThat(context.getEnvironment().getProperty("spring.web.error.include-message")).isEqualTo("never");
            assertThat(context.getEnvironment().getProperty("server.error.include-message")).isNull();
            assertThat(context.getEnvironment().getProperty("management.endpoint.health.probes.enabled",
                    Boolean.class)).isFalse();
        });
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(WebProperties.class)
    static class PropriedadesDeErro {
    }
}
