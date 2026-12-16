package br.com.bossawebsolutions.bwserp.application.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.config.StripeConfig.Propriedades;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import com.stripe.StripeClient;
import com.stripe.model.Customer;
import com.stripe.model.StripeSearchResult;
import com.stripe.model.checkout.Session;
import com.stripe.net.ApiResource.RequestMethod;
import com.stripe.net.HttpClient;
import com.stripe.net.HttpHeaders;
import com.stripe.net.RequestOptions;
import com.stripe.net.StripeRequest;
import com.stripe.net.StripeResponse;
import com.stripe.net.StripeResponseGetter;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.InvoiceRetrieveParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionRetrieveParams;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class ClienteStripeTest {

    private static final String SEGREDO = "whsec_sintetico";
    private static final String EVENTO = """
            {"id":"evt_teste","object":"event","type":"invoice.paid","livemode":false,
             "data":{"object":{"id":"in_teste"}}}
            """;

    private final StripeClient sdk = mock(StripeClient.class, RETURNS_DEEP_STUBS);
    private final ClienteStripe stripe = new ClienteStripe(
            propriedades("sk_test_sintetico"), JsonMapper.builder().build(), Optional.of(sdk), Clock.systemUTC());

    @Test
    void verificaBytesOriginaisERejeitaAssinaturaAmbienteEscopoEPrazoInvalidos() throws Exception {
        Clock relogio = Clock.fixed(Instant.now(), ZoneOffset.UTC);
        var verificador = new ClienteStripe(
                propriedades("sk_test_sintetico"), JsonMapper.builder().build(), Optional.of(sdk), relogio);
        long agora = relogio.instant().getEpochSecond();
        String assinatura = assinar(EVENTO, agora);
        assertThat(verificador.verificarEvento(bytes(EVENTO), assinatura))
                .isEqualTo(new StripeDados.Evento("evt_teste", "invoice.paid", "in_teste"));
        assertThatThrownBy(() -> verificador.verificarEvento(bytes(EVENTO.strip()), assinatura))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> verificador.verificarEvento(bytes(EVENTO), "t=" + agora + ",v1"))
                .isInstanceOf(RegraException.class);

        String producao = EVENTO.replace("false", "true");
        String assinaturaProducao = assinar(producao, agora);
        assertThatThrownBy(() -> verificador.verificarEvento(bytes(producao), assinaturaProducao))
                .isInstanceOf(RegraException.class);

        String conectada = EVENTO.replace("\"data\"", "\"account\":\"acct_sintetica\",\"data\"");
        String assinaturaConectada = assinar(conectada, agora);
        assertThatThrownBy(() -> verificador.verificarEvento(bytes(conectada), assinaturaConectada))
                .isInstanceOf(RegraException.class);

        for (long instante : new long[]{agora - 301, agora + 301}) {
            String foraDoPrazo = assinar(EVENTO, instante);
            assertThatThrownBy(() -> verificador.verificarEvento(bytes(EVENTO), foraDoPrazo))
                    .isInstanceOf(RegraException.class);
        }
    }

    @Test
    void separaCredenciaisDeProducaoEDescartaEventosValidosIrrelevantes() throws Exception {
        assertThatThrownBy(() -> propriedades("sk_live_sintetico"))
                .isInstanceOf(IllegalStateException.class);
        String irrelevante = EVENTO.replace("invoice.paid", "customer.updated");
        assertThat(stripe.verificarEvento(bytes(irrelevante), assinar(irrelevante, Instant.now().getEpochSecond())))
                .isNull();
    }

    @Test
    void simuladorVinculaRelogioNaCriacaoERejeitaRecuperacaoDeOutroRelogio() throws Exception {
        UUID empresa = UUID.randomUUID();
        String relogio = "clock_sintetico";
        String corpo = """
                {"id":"cus_teste","livemode":false,"metadata":{"bwserp_tenant":"%s"},"test_clock":"%s"}
                """.formatted(empresa, relogio);
        var cliente = new Customer();
        cliente.setLivemode(false);
        cliente.setTestClock(relogio);
        cliente.setLastResponse(resposta(corpo));
        var busca = new StripeSearchResult<Customer>();
        busca.setData(List.of(cliente));
        busca.setLastResponse(resposta("{\"data\":[" + corpo + "]}"));
        var provedor = mock(StripeResponseGetter.class);
        when(provedor.request(any(), eq(RequestMethod.POST), eq("/v1/customers"), any(), eq(Customer.class),
                any(), any())).thenReturn(cliente);
        when(provedor.request(any(), eq(RequestMethod.GET), eq("/v1/customers/search"), any(),
                any(Type.class), any(), any())).thenReturn(busca);

        var stripeSimulado = new ClienteStripe(propriedades("sk_test_sintetico"), JsonMapper.builder().build(),
                Optional.of(new StripeClient(new StripeCustomerTestClock(provedor, relogio))), Clock.systemUTC());
        assertThat(stripeSimulado.criarCliente(empresa, "chave-sintetica")).isEqualTo("cus_teste");
        verify(provedor).request(any(), eq(RequestMethod.POST), eq("/v1/customers"),
                argThat(p -> p.get("test_clock").equals(relogio)
                        && p.get("metadata").equals(Map.of("bwserp_tenant", empresa.toString()))),
                eq(Customer.class), argThat(o -> "chave-sintetica".equals(o.getIdempotencyKey())), any());
        assertThat(stripeSimulado.recuperarCliente(empresa)).isEqualTo("cus_teste");
        verify(provedor).request(any(), eq(RequestMethod.GET), eq("/v1/customers/search"),
                argThat(p -> !p.containsKey("test_clock")), any(Type.class), any(), any());

        cliente.setTestClock("clock_outro");
        assertThatThrownBy(() -> stripeSimulado.recuperarCliente(empresa)).isInstanceOf(StripeIndisponivelException.class);
        cliente.setTestClock(relogio);
        cliente.setLivemode(true);
        assertThatThrownBy(() -> stripeSimulado.criarCliente(empresa, "chave-sintetica"))
                .isInstanceOf(StripeIndisponivelException.class);
    }

    @Test
    void criaCheckoutHospedadoComAssinaturaEApenasCartao() throws Exception {
        UUID tentativa = UUID.randomUUID();
        UUID empresa = UUID.randomUUID();
        Instant expira = Instant.parse("2026-12-17T10:00:00Z");
        var sessoes = sdk.v1().checkout().sessions();
        var sessao = new Session();
        sessao.setLastResponse(resposta("""
                {"id":"cs_test_sintetica","livemode":false,"mode":"subscription","status":"open",
                 "currency":"brl","customer":"cus_teste","client_reference_id":"%s","expires_at":%d,
                 "url":"https://checkout.stripe.com/sintetico","metadata":{"bwserp_attempt":"%s","bwserp_tenant":"%s"},
                 "line_items":{"has_more":false,"data":[{"quantity":1,"price":{"id":"price_teste",
                   "currency":"brl","unit_amount":990,"billing_scheme":"per_unit",
                   "recurring":{"interval":"month","interval_count":1,"usage_type":"licensed"}}}]}}
                """.formatted(tentativa, expira.getEpochSecond(), tentativa, empresa)));
        when(sessoes.create(any(SessionCreateParams.class), any(RequestOptions.class))).thenReturn(sessao);

        assertThat(stripe.criarSessao(tentativa, empresa, "cus_teste", "price_teste", "chave-sintetica", expira).url())
                .isEqualTo("https://checkout.stripe.com/sintetico");

        var parametros = ArgumentCaptor.forClass(SessionCreateParams.class);
        var opcoes = ArgumentCaptor.forClass(RequestOptions.class);
        verify(sessoes).create(parametros.capture(), opcoes.capture());
        assertThat(parametros.getValue().toMap())
                .containsEntry("ui_mode", "hosted_page")
                .containsEntry("mode", "subscription")
                .containsEntry("allowed_payment_method_types", List.of("card"));
        assertThat(opcoes.getValue().getIdempotencyKey()).isEqualTo("chave-sintetica");
    }

    @Test
    void criaCheckoutElementsEEntregaSegredoSomenteEmSessaoAbertaValida() throws Exception {
        UUID tentativa = UUID.randomUUID();
        UUID empresa = UUID.randomUUID();
        Instant expira = Instant.parse("2026-12-17T10:00:00Z");
        String corpo = """
                {"id":"cs_test_sintetica","livemode":false,"mode":"subscription","ui_mode":"elements","status":"open",
                 "currency":"brl","customer":"cus_teste","client_reference_id":"%s","expires_at":%d,
                 "client_secret":"cs_test_sintetica_secret_sintetico",
                 "metadata":{"bwserp_attempt":"%s","bwserp_tenant":"%s"},
                 "line_items":{"has_more":false,"data":[{"quantity":1,"price":{"id":"price_teste",
                   "currency":"brl","unit_amount":990,"billing_scheme":"per_unit",
                   "recurring":{"interval":"month","interval_count":1,"usage_type":"licensed"}}}]}}
                """.formatted(tentativa, expira.getEpochSecond(), tentativa, empresa);
        var sessoes = sdk.v1().checkout().sessions();
        var sessao = new Session();
        sessao.setLastResponse(resposta(corpo));
        when(sessoes.create(any(SessionCreateParams.class), any(RequestOptions.class))).thenReturn(sessao);

        var criada = stripe.criarSessao(tentativa, empresa, "cus_teste", "price_teste", "chave-sintetica", expira,
                ModoCheckout.ELEMENTS);
        assertThat(criada.clientSecret()).isEqualTo("cs_test_sintetica_secret_sintetico");
        assertThat(criada.toString()).doesNotContain(criada.clientSecret());
        assertThat(criada.url()).isNull();
        assertThat(criada.modo()).isEqualTo(ModoCheckout.ELEMENTS);
        var parametros = ArgumentCaptor.forClass(SessionCreateParams.class);
        verify(sessoes).create(parametros.capture(), any(RequestOptions.class));
        assertThat(parametros.getValue().toMap())
                .containsEntry("ui_mode", "elements")
                .containsEntry("mode", "subscription")
                .containsEntry("allowed_payment_method_types", List.of("card"))
                .containsEntry("return_url", "https://erp.example.invalid/contratacao")
                .doesNotContainKeys("success_url", "cancel_url");

        when(sessoes.retrieve(eq(criada.id()), any(SessionRetrieveParams.class)))
                .thenReturn(sessao);
        sessao.setLastResponse(resposta(corpo.replace("\"open\"", "\"complete\"")));
        assertThat(stripe.consultarSessao(criada.id(), null).clientSecret()).isNull();
        sessao.setLastResponse(resposta(corpo.replace("client_secret", "ausente")));
        assertThatThrownBy(() -> stripe.consultarSessao(criada.id(), null)).isInstanceOf(StripeIndisponivelException.class);
        String valorOriginal = "\"cs_test_sintetica_secret_sintetico\"";
        for (String invalido : List.of("null", "123", "\"\"", "\"   \"",
                "\"sintetico\\r\\ncontrole\"", "\"sintetico\\u0085controle\"")) {
            sessao.setLastResponse(resposta(corpo.replace(valorOriginal, invalido)));
            assertThatThrownBy(() -> stripe.consultarSessao(criada.id(), "price_teste"))
                    .isInstanceOf(StripeIndisponivelException.class);
        }
        sessao.setLastResponse(resposta(corpo.replace("cs_test_sintetica", "cs_test_outra")));
        assertThatThrownBy(() -> stripe.consultarSessao(criada.id(), null)).isInstanceOf(StripeIndisponivelException.class);
    }

    @Test
    void desserializaCheckoutElementsEndiveAbertoAntesDeInformarCartao() throws Exception {
        UUID tentativa = UUID.randomUUID();
        UUID empresa = UUID.randomUUID();
        Instant expira = Instant.parse("2026-12-17T10:00:00Z");
        String segredo = "opaco:sintético.+/=#";
        String corpo = """
                {"id":"cs_test_sintetica","object":"checkout.session","mode":"subscription","ui_mode":"elements",
                 "status":"open","client_secret":"%s","url":null,"payment_status":"unpaid",
                 "subscription":null,"invoice":null,"customer":"cus_teste","customer_details":null,"customer_email":null,
                 "amount_total":990,"currency":"brl","livemode":false,"allowed_payment_method_types":["card"],
                 "payment_method_types":["card"],"metadata":{"bwserp_attempt":"%s","bwserp_tenant":"%s"},
                 "client_reference_id":"%s","expires_at":%d,"return_url":"https://erp.example.invalid/contratacao",
                 "line_items":{"object":"list","has_more":false,"url":"/v1/checkout/sessions/cs_test_sintetica/line_items",
                  "data":[{"id":"li_sintetico","object":"item","quantity":1,"amount_total":990,"currency":"brl",
                   "price":{"id":"price_teste","object":"price","currency":"brl","unit_amount":990,
                    "billing_scheme":"per_unit","recurring":{"interval":"month","interval_count":1,
                     "usage_type":"licensed"}}}]}}
                """.formatted(segredo, tentativa, empresa, tentativa, expira.getEpochSecond());
        var corpoResposta = new AtomicReference<>(corpo);
        var transporte = new HttpClient() {
            @Override
            public StripeResponse request(StripeRequest requisicao) {
                assertThat(requisicao.url().getHost()).isEqualTo("stripe.example.invalid");
                assertThat(requisicao.url().getPath()).startsWith("/v1/checkout/sessions");
                assertThat(requisicao.headers().firstValue("Stripe-Version")).contains("2026-11-18.endive");
                return resposta(corpoResposta.get());
            }
        };
        String chave = "sk_test_sintetico";
        var sdkReal = StripeClient.builder().setApiKey(chave).setApiBase("https://stripe.example.invalid")
                .setHttpClient(transporte).build();
        var sessaoSdk = sdkReal.v1().checkout().sessions().retrieve("cs_test_sintetica");
        assertThat(sessaoSdk.getClientSecret()).isEqualTo(segredo);
        assertThat(sessaoSdk.getUiMode()).isEqualTo("elements");
        assertThat(sessaoSdk.getCustomer()).isEqualTo("cus_teste");
        assertThat(sessaoSdk.getPaymentStatus()).isEqualTo("unpaid");
        assertThat(sessaoSdk.getSubscription()).isNull();
        assertThat(sessaoSdk.getInvoice()).isNull();
        assertThat(sessaoSdk.getLineItems().getData()).singleElement()
                .satisfies(item -> assertThat(item.getPrice().getId()).isEqualTo("price_teste"));

        var mapper = JsonMapper.builder().build();
        var adapter = new ClienteStripe(propriedades(chave), mapper, Optional.of(sdkReal), Clock.systemUTC());
        var sessao = adapter.criarSessao(tentativa, empresa, "cus_teste", "price_teste", "chave-sintetica", expira,
                ModoCheckout.ELEMENTS);
        assertThat(sessao.clientSecret()).isEqualTo(segredo);
        assertThat(sessao.assinatura()).isNull();
        assertThat(sessao.estado()).isEqualTo("open");
        assertThat(sessao.expiraEm()).isEqualTo(expira);
        assertThat(adapter.consultarSessao(sessao.id(), "price_teste")).isEqualTo(sessao);

        String segredoLongo = "x".repeat(1100);
        corpoResposta.set(corpo.replace(segredo, segredoLongo));
        assertThat(adapter.consultarSessao(sessao.id(), "price_teste").clientSecret()).isEqualTo(segredoLongo);

        var respostaAlterada = (ObjectNode) mapper.readTree(corpo);
        var item = (ObjectNode) respostaAlterada.at("/line_items/data/0");
        item.putNull("quantity");
        corpoResposta.set(respostaAlterada.toString());
        assertThatThrownBy(() -> adapter.consultarSessao(sessao.id(), "price_teste"))
                .isInstanceOf(StripeIndisponivelException.class);

        item.put("quantity", 1);
        item.put("price", "price_teste");
        corpoResposta.set(respostaAlterada.toString());
        assertThatThrownBy(() -> adapter.consultarSessao(sessao.id(), "price_teste"))
                .isInstanceOf(StripeIndisponivelException.class);

        corpoResposta.set(corpo.replace("\"price_teste\"", "\"price_alheio\""));
        assertThatThrownBy(() -> adapter.consultarSessao(sessao.id(), "price_teste"))
                .isInstanceOf(StripeIndisponivelException.class);
    }

    @Test
    void exigeCobrancaEmCreditoVinculadaAFaturaEUsaPeriodoDaLinha() throws Exception {
        String fatura = """
                {"id":"in_teste","status":"paid","livemode":false,"customer":"cus_teste",
                 "currency":"brl","billing_reason":"subscription_cycle","amount_paid":990,
                 "parent":{"subscription_details":{"subscription":"sub_teste"}},
                 "lines":{"has_more":false,"data":[{"currency":"brl","quantity":1,"amount":990,
                   "parent":{"subscription_item_details":{"subscription":"sub_teste","proration":false}},
                   "pricing":{"price_details":{"price":"price_teste"}},
                   "period":{"start":1797422400,"end":1800100800}}]},
                 "payments":{"has_more":false,"data":[{"invoice":"in_teste","livemode":false,"currency":"brl",
                   "status":"paid","amount_paid":990,"payment":{"type":"payment_intent","payment_intent":{
                      "id":"pi_teste","livemode":false,"currency":"brl","customer":"cus_teste","status":"succeeded",
                      "amount_received":990,"latest_charge":"ch_teste"}}}]}}
                """;
        String charge = """
                {"id":"ch_teste","livemode":false,"payment_intent":"pi_teste","currency":"brl",
                 "status":"succeeded","paid":true,"captured":true,"amount_captured":990,
                 "payment_method_details":{"type":"card","card":{"funding":"credit"}}}
                """;
        var assinatura = new StripeDados.Assinatura("sub_teste", UUID.randomUUID(), UUID.randomUUID(), "cus_teste",
                "price_teste", "active", "in_teste", null, null, false);
        var lista = sdk.v1().invoices().list(any(InvoiceListParams.class));
        when(lista.getLastResponse()).thenReturn(resposta("{\"data\":[" + fatura + "]}"));
        var detalhe = sdk.v1().invoices().retrieve(eq("in_teste"), any(InvoiceRetrieveParams.class));
        when(detalhe.getLastResponse()).thenReturn(resposta(fatura));
        when(sdk.v1().charges().retrieve("ch_teste").getLastResponse()).thenReturn(resposta(charge));
        Instant agora = Instant.ofEpochSecond(1797422500);

        assertThat(stripe.consultarCiclo(assinatura, agora, null).cobertura())
                .isEqualTo(new StripeDados.Cobertura("in_teste", Instant.ofEpochSecond(1797422400),
                        Instant.ofEpochSecond(1800100800)));

        when(sdk.v1().charges().retrieve("ch_teste").getLastResponse())
                .thenReturn(resposta(charge.replace("credit", "debit")));
        assertThat(stripe.consultarCiclo(assinatura, agora, null).cobertura()).isNull();

        when(detalhe.getLastResponse()).thenReturn(resposta(fatura.replace("\"amount_paid\":990", "\"amount_paid\":0")));
        assertThat(stripe.consultarCiclo(assinatura, agora, null).cobertura()).isNull();

        when(lista.getLastResponse()).thenReturn(resposta("{\"data\":[" + fatura.replace("price_teste", "price_alheio") + "]}"));
        assertThat(stripe.consultarCiclo(assinatura, agora, null).cobertura()).isNull();
    }

    private static StripeResponse resposta(String corpo) {
        return new StripeResponse(200, HttpHeaders.of(Map.of()), corpo);
    }

    private static Propriedades propriedades(String chave) {
        return new Propriedades(true, "teste", chave, SEGREDO, "price_teste", "bpc_teste",
                "https://erp.example.invalid/sucesso", "https://erp.example.invalid/cancelamento",
                "https://erp.example.invalid/portal", "https://erp.example.invalid/contratacao", 3000, 5000);
    }

    private static String assinar(String corpo, long instante) throws Exception {
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(bytes(SEGREDO), "HmacSHA256"));
        String assinatura = HexFormat.of().formatHex(hmac.doFinal(bytes(instante + "." + corpo)));
        return "t=" + instante + ",v1=" + assinatura;
    }

    private static byte[] bytes(String texto) {
        return texto.getBytes(StandardCharsets.UTF_8);
    }
}
