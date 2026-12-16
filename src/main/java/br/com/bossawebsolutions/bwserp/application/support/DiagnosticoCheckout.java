package br.com.bossawebsolutions.bwserp.application.support;

import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import com.stripe.exception.ApiConnectionException;
import com.stripe.exception.StripeException;
import com.stripe.net.ApiResource.RequestMethod;
import com.stripe.net.HttpURLConnectionClient;
import com.stripe.net.StripeRequest;
import com.stripe.net.StripeResponse;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Diagnóstico temporário do 08D. Somente rótulos fixos e valores estruturais. */
public final class DiagnosticoCheckout {

    private static final Logger LOG = LoggerFactory.getLogger("bwserp.homologacao.checkout202");
    private static final AtomicLong SEQUENCIA = new AtomicLong();
    private static final ThreadLocal<Long> RODADA = new ThreadLocal<>();
    private static final String SESSOES = "/v1/checkout/sessions";

    private DiagnosticoCheckout() {
    }

    public static boolean habilitado() {
        return Boolean.getBoolean("bwserp.homologacao.checkout202") && LOG.isDebugEnabled();
    }

    static boolean ativo() {
        return RODADA.get() != null;
    }

    public static void iniciar() {
        RODADA.set(SEQUENCIA.incrementAndGet());
        evento("checkout", "inicio");
    }

    public static void encerrar() {
        RODADA.remove();
    }

    public static void evento(String etapa, String motivo) {
        Long rodada = RODADA.get();
        if (rodada != null) {
            LOG.debug("rodada={} etapa={} motivo={}", rodada, etapa, motivo);
        }
    }

    public static boolean verificar(String criterio, boolean resultado) {
        Long rodada = RODADA.get();
        if (rodada != null) {
            LOG.debug("rodada={} criterio={} resultado={}", rodada, criterio, resultado);
        }
        return resultado;
    }

    public static void falhaStripe(String etapa, Throwable erro) {
        if (!ativo()) {
            return;
        }
        String categoria = switch (erro) {
            case ApiConnectionException ignorada -> "stripe_transporte";
            case StripeException stripe -> {
                Integer codigo = stripe.getStatusCode();
                yield codigo == null ? "stripe_sdk" : switch (codigo / 100) {
                    case 2 -> "stripe_desserializacao_2xx";
                    case 4 -> "stripe_http_4xx";
                    case 5 -> "stripe_http_5xx";
                    default -> "stripe_http_erro";
                };
            }
            case JacksonException ignorada -> "json_leitura";
            case StripeIndisponivelException ignorada -> "stripe_validacao_adapter";
            default -> "stripe_execucao";
        };
        evento(etapa, categoria);
    }

    static void linhas(String etapa, JsonNode linhas) {
        Long rodada = RODADA.get();
        if (rodada == null) {
            return;
        }
        var dados = linhas.path("data");
        var mais = linhas.path("has_more");
        int itens = dados.isArray() ? dados.size() : -1;
        var primeiro = dados.path(0);
        var quantidade = primeiro.path("quantity");
        var preco = primeiro.path("price");
        Object valorQuantidade = quantidade.isIntegralNumber() && quantidade.canConvertToLong()
                ? quantidade.asLong() : formato(quantidade);
        Object hasMore = mais.isBoolean() ? mais.asBoolean() : formato(mais);
        LOG.debug("rodada={} etapa={} line_items={} has_more={} quantity_primeiro={} price_primeiro={}",
                rodada, etapa, itens, hasMore, valorQuantidade, formato(preco));
    }

    private static String formato(JsonNode valor) {
        return switch (valor.getNodeType()) {
            case OBJECT -> "objeto";
            case STRING -> "texto";
            case MISSING -> "ausente";
            case NULL -> "nulo";
            default -> "outro";
        };
    }

    public static HttpURLConnectionClient transporte(JsonMapper json) {
        return new HttpURLConnectionClient() {
            @Override
            public StripeResponse request(StripeRequest requisicao) throws ApiConnectionException {
                StripeResponse resposta = super.request(requisicao);
                if (ativo() && resposta.code() >= 200 && resposta.code() < 300) {
                    String caminho = requisicao.url().getPath();
                    if ((requisicao.method() == RequestMethod.POST && caminho.equals(SESSOES))
                            || (requisicao.method() == RequestMethod.GET && caminho.startsWith(SESSOES + "/"))) {
                        observarRespostaSessao(json, resposta.body());
                    }
                }
                return resposta;
            }
        };
    }

    static void observarRespostaSessao(JsonMapper json, String corpo) {
        try {
            JsonNode resposta = json.readTree(corpo);
            if (resposta != null) {
                linhas("stripe_resposta_antes_sdk", resposta.path("line_items"));
            }
        } catch (JacksonException e) {
            falhaStripe("stripe_resposta_antes_sdk", e);
        }
    }
}
