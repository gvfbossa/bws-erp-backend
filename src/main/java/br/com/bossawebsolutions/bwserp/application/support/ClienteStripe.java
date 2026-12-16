package br.com.bossawebsolutions.bwserp.application.support;

import static br.com.bossawebsolutions.bwserp.application.dto.StripeDados.MOEDA;
import static br.com.bossawebsolutions.bwserp.application.dto.StripeDados.PRECO_CENTAVOS;
import static br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout.evento;
import static br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout.falhaStripe;
import static br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout.verificar;

import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.config.StripeConfig.Propriedades;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.StripeObject;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.CustomerSearchParams;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.InvoiceRetrieveParams;
import com.stripe.param.billingportal.ConfigurationRetrieveParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionListParams;
import com.stripe.param.checkout.SessionRetrieveParams;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ClienteStripe {

    private static final String TENANT = "bwserp_tenant";
    private static final String TENTATIVA = "bwserp_attempt";
    private static final Set<String> EVENTOS = Set.of(
            "checkout.session.completed", "checkout.session.expired",
            "invoice.paid", "invoice.payment_failed", "invoice.payment_action_required",
            "customer.subscription.created", "customer.subscription.updated", "customer.subscription.deleted");

    private final Propriedades propriedades;
    private final JsonMapper json;
    private final StripeClient sdk;

    private final Clock clock;

    public ClienteStripe(Propriedades propriedades, JsonMapper json, Optional<StripeClient> sdk, Clock clock) {
        this.propriedades = propriedades;
        this.json = json;
        this.sdk = sdk.orElse(null);
        this.clock = clock;
    }

    public boolean habilitado() {
        return propriedades.habilitado();
    }

    public boolean elementsHabilitado() {
        return habilitado() && propriedades.urlElements() != null && !propriedades.urlElements().isBlank();
    }

    public boolean live() {
        return propriedades.live();
    }

    public String preco() {
        return propriedades.preco();
    }

    public StripeDados.Evento verificarEvento(byte[] corpo, String assinatura) {
        if (assinatura == null || assinatura.isBlank() || assinatura.length() > 4096) {
            throw eventoInvalido();
        }
        try {
            // UTF-8 inválido é rejeitado. O conteúdo assinado não é normalizado.
            String original = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(corpo)).toString();
            verificarPrazo(assinatura);
            Webhook.Signature.verifyHeader(original, assinatura, propriedades.segredoWebhook(), 300);
            JsonNode evento = json.readTree(original);
            if (!"event".equals(campo(evento, "object")) || !mesmoAmbiente(evento)
                    || evento.hasNonNull("account") || evento.hasNonNull("context")) {
                throw eventoInvalido();
            }
            String tipo = campo(evento, "type");
            String id = campo(evento, "id");
            if (tipo == null || !tipo.matches("[a-z0-9_.]{1,100}") || !idValido(id, "evt_")) {
                throw eventoInvalido();
            }
            if (!EVENTOS.contains(tipo)) {
                return null;
            }
            String prefixo = tipo.startsWith("checkout.") ? "cs_" : tipo.startsWith("invoice.") ? "in_" : "sub_";
            String objeto = campo(evento.path("data").path("object"), "id");
            if (!idValido(objeto, prefixo)) {
                throw eventoInvalido();
            }
            return new StripeDados.Evento(id, tipo, objeto);
        } catch (SignatureVerificationException | CharacterCodingException | JacksonException | IllegalArgumentException e) {
            throw eventoInvalido();
        }
    }

    private void verificarPrazo(String assinatura) {
        long agora = clock.instant().getEpochSecond();
        boolean encontrado = false;
        for (String item : assinatura.split(",", -1)) {
            int separador = item.indexOf('=');
            if (separador <= 0 || separador == item.length() - 1) {
                throw eventoInvalido();
            }
            if (item.startsWith("v1=") && !item.substring(3).matches("[a-f0-9]{64}")) {
                throw eventoInvalido();
            }
            if (item.startsWith("t=")) {
                long instante = Long.parseLong(item.substring(2));
                if (encontrado || instante < agora - 300 || instante > agora + 300) {
                    throw eventoInvalido();
                }
                encontrado = true;
            }
        }
        if (!encontrado) {
            throw eventoInvalido();
        }
    }

    public void verificarPreco(String preco) {
        evento("stripe_operacao", "consultar_price");
        JsonNode objeto = chamar(() -> sdk.v1().prices().retrieve(preco));
        exigir(verificar("price.ambiente", mesmoAmbiente(objeto))
                && verificar("price.corresponde", preco.equals(campo(objeto, "id")))
                && verificar("price.ativo", objeto.path("active").asBoolean(false)));
        validarPreco(objeto);
    }

    public String criarCliente(UUID empresa, String chave) {
        evento("stripe_operacao", "criar_customer");
        var params = CustomerCreateParams.builder().putMetadata(TENANT, empresa.toString()).build();
        JsonNode objeto = chamar(() -> sdk.v1().customers().create(params, idempotencia(chave)));
        return validarCliente(objeto, empresa);
    }

    public String recuperarCliente(UUID empresa) {
        evento("stripe_operacao", "recuperar_customer");
        var params = CustomerSearchParams.builder().setQuery("metadata['" + TENANT + "']:'" + empresa + "'")
                .setLimit(2L).build();
        JsonNode busca = chamar(() -> sdk.v1().customers().search(params));
        JsonNode clientes = busca.path("data");
        exigir(verificar("customer.busca_array", clientes.isArray())
                && verificar("customer.busca_sem_duplicatas", clientes.size() <= 1)
                && verificar("customer.busca_sem_mais_paginas", !busca.path("has_more").asBoolean(false)));
        return clientes.isEmpty() ? null : validarCliente(clientes.get(0), empresa);
    }

    public StripeDados.Sessao criarSessao(UUID tentativa, UUID empresa, String cliente, String preco, String chave,
            Instant expiraEm) {
        return criarSessao(tentativa, empresa, cliente, preco, chave, expiraEm, ModoCheckout.HOSPEDADO);
    }

    public StripeDados.Sessao criarSessao(UUID tentativa, UUID empresa, String cliente, String preco, String chave,
            Instant expiraEm, ModoCheckout modo) {
        var params = SessionCreateParams.builder().setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .setCustomer(cliente).setClientReferenceId(tentativa.toString()).setExpiresAt(expiraEm.getEpochSecond())
                .setAllowPromotionCodes(false)
                .setAdaptivePricing(SessionCreateParams.AdaptivePricing.builder().setEnabled(false).build())
                .putMetadata(TENANT, empresa.toString()).putMetadata(TENTATIVA, tentativa.toString())
                .setSubscriptionData(SessionCreateParams.SubscriptionData.builder()
                        .putMetadata(TENANT, empresa.toString()).putMetadata(TENTATIVA, tentativa.toString()).build())
                .addLineItem(SessionCreateParams.LineItem.builder().setPrice(preco).setQuantity(1L).build())
                .addExpand("line_items");
        if (modo == ModoCheckout.ELEMENTS) {
            exigir(verificar("sessao.elements_habilitado", elementsHabilitado()));
            params.setUiMode(SessionCreateParams.UiMode.ELEMENTS).setReturnUrl(propriedades.urlElements());
        } else {
            params.setUiMode(SessionCreateParams.UiMode.HOSTED_PAGE)
                    .setSuccessUrl(propriedades.urlSucesso()).setCancelUrl(propriedades.urlCancelamento());
        }
        evento("stripe_operacao", "criar_sessao");
        return sessao(chamar(() -> sdk.v1().checkout().sessions().create(params.build(), idempotencia(chave))), preco);
    }

    public StripeDados.Sessao consultarSessao(String id, String preco) {
        evento("stripe_operacao", "consultar_sessao");
        var params = SessionRetrieveParams.builder().addExpand("line_items").build();
        JsonNode objeto = chamar(() -> sdk.v1().checkout().sessions().retrieve(id, params));
        exigir(verificar("sessao.id_corresponde", id.equals(campo(objeto, "id"))));
        return sessao(objeto, preco);
    }

    public StripeDados.Sessao recuperarSessao(String cliente, UUID tentativa, String preco) {
        evento("stripe_operacao", "recuperar_sessao");
        var params = SessionListParams.builder().setCustomer(cliente).setLimit(100L).build();
        String encontrada = null;
        try {
            for (var objeto : sdk.v1().checkout().sessions().list(params).autoPagingIterable()) {
                if (verificar("sessao.recuperacao_tentativa_corresponde",
                        tentativa.toString().equals(objeto.getMetadata().get(TENTATIVA)))) {
                    exigir(verificar("sessao.recuperacao_sem_duplicatas", encontrada == null));
                    encontrada = objeto.getId();
                }
            }
        } catch (StripeException e) {
            falhaStripe("stripe_paginacao", e);
            throw new StripeIndisponivelException();
        } catch (RuntimeException e) {
            // A paginação também pode encapsular a falha do SDK.
            if (DiagnosticoCheckout.ativo()) {
                falhaStripe("stripe_paginacao", e.getCause() instanceof StripeException causa ? causa : e);
            }
            throw new StripeIndisponivelException();
        }
        return encontrada == null ? null : consultarSessao(encontrada, preco);
    }

    public String criarPortal(UUID empresa, String cliente) {
        JsonNode customer = chamar(() -> sdk.v1().customers().retrieve(cliente));
        exigir(cliente.equals(validarCliente(customer, empresa)));
        var configParams = ConfigurationRetrieveParams.builder().build();
        JsonNode configuracao = chamar(() -> sdk.v1().billingPortal().configurations()
                .retrieve(propriedades.configuracaoPortal(), configParams));
        JsonNode recursos = configuracao.path("features");
        JsonNode cancelamento = recursos.path("subscription_cancel");
        exigir(mesmoAmbiente(configuracao) && configuracao.path("active").asBoolean(false)
                && recursos.path("payment_method_update").path("enabled").asBoolean(false)
                && recursos.path("invoice_history").path("enabled").asBoolean(false)
                && cancelamento.path("enabled").asBoolean(false)
                && "at_period_end".equals(campo(cancelamento, "mode"))
                && !recursos.path("subscription_update").path("enabled").asBoolean(true));
        var params = com.stripe.param.billingportal.SessionCreateParams.builder()
                .setCustomer(cliente).setConfiguration(propriedades.configuracaoPortal())
                .setReturnUrl(propriedades.urlPortal()).build();
        JsonNode sessao = chamar(() -> sdk.v1().billingPortal().sessions().create(params));
        exigir(mesmoAmbiente(sessao) && cliente.equals(campo(sessao, "customer")));
        return urlHospedada(campo(sessao, "url"), "billing.stripe.com");
    }

    public String assinaturaDaFatura(String id) {
        JsonNode fatura = chamar(() -> sdk.v1().invoices().retrieve(id));
        exigir(mesmoAmbiente(fatura) && id.equals(campo(fatura, "id")));
        return assinaturaDaFatura(fatura);
    }

    public StripeDados.Assinatura consultarAssinatura(String id) {
        JsonNode objeto = chamar(() -> sdk.v1().subscriptions().retrieve(id));
        exigir(mesmoAmbiente(objeto) && id.equals(campo(objeto, "id")));
        UUID tentativa = uuid(objeto.path("metadata"), TENTATIVA);
        if (tentativa == null) {
            return null;
        }
        UUID empresa = uuid(objeto.path("metadata"), TENANT);
        JsonNode item = linhaUnica(objeto.path("items"));
        JsonNode preco = item.path("price");
        validarPreco(preco);
        String precoId = campo(preco, "id");
        String cliente = campo(objeto, "customer");
        String estado = campo(objeto, "status");
        exigir(empresa != null && idValido(precoId, "price_") && idValido(cliente, "cus_")
                && item.path("quantity").asLong(-1) == 1 && estado != null
                && "charge_automatically".equals(campo(objeto, "collection_method")));
        Instant cancelamento = instante(objeto, "cancel_at");
        if (cancelamento == null && objeto.path("cancel_at_period_end").asBoolean(false)) {
            cancelamento = instante(item, "current_period_end");
            exigir(cancelamento != null);
        }
        Instant encerramento = instante(objeto, "ended_at");
        if ("incomplete_expired".equals(estado) && encerramento == null) {
            encerramento = instante(objeto, "created");
        }
        exigir(!"canceled".equals(estado) || encerramento != null);
        boolean inadimplencia = "payment_failed".equals(campo(objeto.path("cancellation_details"), "reason"));
        return new StripeDados.Assinatura(id, tentativa, empresa, cliente, precoId, estado,
                campo(objeto, "latest_invoice"), cancelamento, encerramento, inadimplencia);
    }

    public StripeDados.Ciclo consultarCiclo(StripeDados.Assinatura assinatura, Instant agora, Instant jaPagoAte) {
        var params = InvoiceListParams.builder().setSubscription(assinatura.id())
                .setStatus(InvoiceListParams.Status.PAID).setLimit(12L).build();
        JsonNode faturas = chamar(() -> sdk.v1().invoices().list(params)).path("data");
        exigir(faturas.isArray());
        StripeDados.Cobertura cobertura = null;
        Instant maiorFim = jaPagoAte;
        for (JsonNode fatura : faturas) {
            var candidata = periodo(fatura, assinatura);
            if (candidata != null && !candidata.inicio().isAfter(agora)
                    && (maiorFim == null || candidata.fim().isAfter(maiorFim))
                    && pagamentoConfirmado(candidata.fatura(), assinatura, candidata)) {
                cobertura = candidata;
                maiorFim = candidata.fim();
            }
        }

        boolean inadimplente = "past_due".equals(assinatura.estado()) || "unpaid".equals(assinatura.estado());
        if (inadimplente && assinatura.ultimaFatura() != null) {
            JsonNode fatura = chamar(() -> sdk.v1().invoices().retrieve(assinatura.ultimaFatura()));
            var ciclo = periodo(fatura, assinatura);
            String estado = campo(fatura, "status");
            inadimplente = ciclo != null && (maiorFim == null || ciclo.fim().isAfter(maiorFim))
                    && ("uncollectible".equals(estado) || ("open".equals(estado)
                            && fatura.path("attempted").asBoolean(false)
                            && fatura.path("amount_remaining").asLong(0) > 0));
        } else {
            inadimplente = false;
        }
        return new StripeDados.Ciclo(cobertura, inadimplente);
    }

    private boolean pagamentoConfirmado(String id, StripeDados.Assinatura assinatura, StripeDados.Cobertura esperado) {
        var params = InvoiceRetrieveParams.builder().addExpand("payments.data.payment.payment_intent").build();
        JsonNode fatura = chamar(() -> sdk.v1().invoices().retrieve(id, params));
        if (!esperado.equals(periodo(fatura, assinatura)) || !"paid".equals(campo(fatura, "status"))
                || fatura.path("amount_paid").asLong(-1) != PRECO_CENTAVOS) {
            return false;
        }
        JsonNode pagamentos = fatura.path("payments");
        if (!pagamentos.path("data").isArray() || pagamentos.path("has_more").asBoolean(true)) {
            return false;
        }
        long total = 0;
        for (JsonNode pagamento : pagamentos.path("data")) {
            var fonte = pagamento.path("payment");
            var intent = fonte.path("payment_intent");
            if (mesmoAmbiente(pagamento) && mesmoAmbiente(intent) && id.equals(campo(pagamento, "invoice"))
                    && assinatura.cliente().equals(campo(intent, "customer"))
                    && MOEDA.equals(campo(pagamento, "currency")) && MOEDA.equals(campo(intent, "currency"))
                    && "paid".equals(campo(pagamento, "status")) && "payment_intent".equals(campo(fonte, "type"))
                    && "succeeded".equals(campo(intent, "status"))) {
                long valor = pagamento.path("amount_paid").asLong(0);
                if (valor > 0 && valor <= PRECO_CENTAVOS && intent.path("amount_received").asLong(0) >= valor
                        && confirmarCredito(intent, valor)) {
                    total += valor;
                }
            }
        }
        return total == PRECO_CENTAVOS;
    }

    private boolean confirmarCredito(JsonNode intent, long valor) {
        String id = campo(intent, "latest_charge");
        String pagamento = campo(intent, "id");
        if (!idValido(id, "ch_") || !idValido(pagamento, "pi_")) {
            return false;
        }
        JsonNode charge = chamar(() -> sdk.v1().charges().retrieve(id));
        JsonNode meio = charge.path("payment_method_details");
        return mesmoAmbiente(charge) && id.equals(campo(charge, "id"))
                && pagamento.equals(campo(charge, "payment_intent"))
                && MOEDA.equals(campo(charge, "currency")) && "succeeded".equals(campo(charge, "status"))
                && charge.path("paid").asBoolean(false) && charge.path("captured").asBoolean(false)
                && charge.path("amount_captured").asLong(0) >= valor
                && "card".equals(campo(meio, "type")) && "credit".equals(campo(meio.path("card"), "funding"));
    }

    private StripeDados.Cobertura periodo(JsonNode fatura, StripeDados.Assinatura assinatura) {
        String id = campo(fatura, "id");
        String motivo = campo(fatura, "billing_reason");
        JsonNode linhas = fatura.path("lines");
        if (!idValido(id, "in_") || !mesmoAmbiente(fatura) || !MOEDA.equals(campo(fatura, "currency"))
                || !assinatura.cliente().equals(campo(fatura, "customer"))
                || !assinatura.id().equals(assinaturaDaFatura(fatura))
                || !("subscription_create".equals(motivo) || "subscription_cycle".equals(motivo))
                || !linhas.path("data").isArray() || linhas.path("data").size() != 1
                || linhas.path("has_more").asBoolean(true)) {
            return null;
        }
        JsonNode linha = linhas.path("data").get(0);
        JsonNode detalhes = linha.path("parent").path("subscription_item_details");
        JsonNode periodo = linha.path("period");
        Instant inicio = instante(periodo, "start");
        Instant fim = instante(periodo, "end");
        if (!assinatura.id().equals(campo(detalhes, "subscription")) || detalhes.path("proration").asBoolean(true)
                || !assinatura.preco().equals(campo(linha.path("pricing").path("price_details"), "price"))
                || !MOEDA.equals(campo(linha, "currency")) || linha.path("quantity").asLong(-1) != 1
                || linha.path("amount").asLong(-1) != PRECO_CENTAVOS
                || inicio == null || fim == null || !fim.isAfter(inicio)) {
            return null;
        }
        return new StripeDados.Cobertura(id, inicio, fim);
    }

    private StripeDados.Sessao sessao(JsonNode objeto, String preco) {
        DiagnosticoCheckout.linhas("stripe_resposta_adapter", objeto.path("line_items"));
        exigir(verificar("sessao.ambiente", mesmoAmbiente(objeto)));
        UUID tentativa = uuid(objeto.path("metadata"), TENTATIVA);
        if (!verificar("sessao.tentativa_presente", tentativa != null)) {
            return null;
        }
        UUID empresa = uuid(objeto.path("metadata"), TENANT);
        String tipo = campo(objeto, "status");
        String cliente = campo(objeto, "customer");
        String id = campo(objeto, "id");
        String assinatura = campo(objeto, "subscription");
        Instant expira = instante(objeto, "expires_at");
        exigir(verificar("sessao.tenant_presente", empresa != null)
                && verificar("sessao.id_formato", idValido(id, live() ? "cs_live_" : "cs_test_"))
                && verificar("sessao.customer_formato", idValido(cliente, "cus_"))
                && verificar("sessao.modo_assinatura", "subscription".equals(campo(objeto, "mode")))
                && verificar("sessao.tentativa_referencia_corresponde",
                        tentativa.toString().equals(campo(objeto, "client_reference_id")))
                && verificar("sessao.moeda", MOEDA.equals(campo(objeto, "currency")))
                && verificar("sessao.expiracao_valida", expira != null)
                && verificar("sessao.status_presente", tipo != null)
                && verificar("sessao.assinatura_formato", assinatura == null || idValido(assinatura, "sub_")));
        JsonNode linha = linhaUnica(objeto.path("line_items"));
        JsonNode precoStripe = linha.path("price");
        exigir(verificar("sessao.price_corresponde", preco == null || preco.equals(campo(precoStripe, "id"))));
        validarPreco(precoStripe);
        exigir(verificar("sessao.quantidade_unitaria", linha.path("quantity").asLong(-1) == 1));
        String modoRemoto = objeto.hasNonNull("ui_mode") ? campo(objeto, "ui_mode") : "hosted_page";
        exigir(verificar("sessao.ui_mode_textual", modoRemoto != null));
        var modo = switch (modoRemoto) {
            case "hosted_page" -> ModoCheckout.HOSPEDADO;
            case "elements" -> ModoCheckout.ELEMENTS;
            default -> {
                verificar("sessao.ui_mode_suportado", false);
                throw new StripeIndisponivelException();
            }
        };
        verificar("sessao.ui_mode_suportado", true);
        String url = null;
        String clientSecret = null;
        if ("open".equals(tipo)) {
            if (modo == ModoCheckout.ELEMENTS) {
                clientSecret = campo(objeto, "client_secret");
                // Stripe.js recebe o segredo opaco sem transformação.
                exigir(verificar("sessao.client_secret_formato",
                        clientSecret != null && !clientSecret.isBlank()
                                && clientSecret.codePoints().noneMatch(Character::isISOControl)));
            } else {
                url = urlHospedada(campo(objeto, "url"), "checkout.stripe.com");
            }
        }
        return new StripeDados.Sessao(id, tentativa, empresa, cliente, assinatura, campo(precoStripe, "id"), tipo,
                url, expira, modo, clientSecret);
    }

    private String validarCliente(JsonNode cliente, UUID empresa) {
        String id = campo(cliente, "id");
        exigir(verificar("customer.ambiente", mesmoAmbiente(cliente))
                && verificar("customer.id_formato", idValido(id, "cus_"))
                && verificar("customer.tenant_corresponde", empresa.equals(uuid(cliente.path("metadata"), TENANT)))
                && verificar("customer.nao_excluido", !cliente.path("deleted").asBoolean(false)));
        return id;
    }

    private void validarPreco(JsonNode preco) {
        JsonNode recorrencia = preco.path("recurring");
        exigir(verificar("price.moeda", MOEDA.equals(campo(preco, "currency")))
                && verificar("price.valor_unitario", preco.path("unit_amount").asLong(-1) == PRECO_CENTAVOS)
                && verificar("price.intervalo_mensal", "month".equals(campo(recorrencia, "interval")))
                && verificar("price.intervalo_unitario", recorrencia.path("interval_count").asLong(-1) == 1)
                && verificar("price.uso_licenciado", "licensed".equals(campo(recorrencia, "usage_type")))
                && verificar("price.cobranca_unitaria", "per_unit".equals(campo(preco, "billing_scheme")))
                && verificar("price.sem_transformacao", !preco.hasNonNull("transform_quantity")));
    }

    private static JsonNode linhaUnica(JsonNode linhas) {
        var dados = linhas.path("data");
        exigir(verificar("linhas.array", dados.isArray())
                && verificar("linhas.item_unico", dados.size() == 1)
                && verificar("linhas.sem_mais_paginas", !linhas.path("has_more").asBoolean(true)));
        return dados.get(0);
    }

    private boolean mesmoAmbiente(JsonNode objeto) {
        JsonNode modo = objeto.path("livemode");
        return modo.isBoolean() && modo.asBoolean() == live();
    }

    private static String assinaturaDaFatura(JsonNode fatura) {
        return campo(fatura.path("parent").path("subscription_details"), "subscription");
    }

    private static String campo(JsonNode objeto, String nome) {
        JsonNode valor = objeto.path(nome);
        return valor.isString() ? valor.asText() : null;
    }

    private static UUID uuid(JsonNode objeto, String nome) {
        String texto = campo(objeto, nome);
        if (texto == null) {
            return null;
        }
        exigir(verificar(nome + ".uuid_tamanho", texto.length() == 36));
        try {
            UUID valor = UUID.fromString(texto);
            verificar(nome + ".uuid_sintaxe", true);
            return valor;
        } catch (IllegalArgumentException e) {
            verificar(nome + ".uuid_sintaxe", false);
            evento("stripe_metadados", "uuid_invalido");
            throw new StripeIndisponivelException();
        }
    }

    private static Instant instante(JsonNode objeto, String nome) {
        long segundos = objeto.path(nome).asLong(0);
        return segundos > 0 ? Instant.ofEpochSecond(segundos) : null;
    }

    private static boolean idValido(String id, String prefixo) {
        return id != null && id.length() <= 255 && id.matches(prefixo + "[A-Za-z0-9_]+");
    }

    private static String urlHospedada(String valor, String host) {
        try {
            var uri = URI.create(valor);
            exigir("https".equals(uri.getScheme()) && host.equals(uri.getHost()) && uri.getUserInfo() == null);
            return valor;
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new StripeIndisponivelException();
        }
    }

    private static RequestOptions idempotencia(String chave) {
        return RequestOptions.builder().setIdempotencyKey(chave).build();
    }

    private JsonNode chamar(ConsultaStripe chamada) {
        try {
            return json.readTree(chamada.executar().getLastResponse().body());
        } catch (StripeException | JacksonException e) {
            falhaStripe("stripe_leitura", e);
            throw new StripeIndisponivelException();
        }
    }

    private static void exigir(boolean condicao) {
        if (!condicao) {
            throw new StripeIndisponivelException();
        }
    }

    private static RegraException eventoInvalido() {
        return RegraException.validacao("STRIPE_WEBHOOK_INVALIDO", "Evento de cobrança inválido.");
    }

    @FunctionalInterface
    private interface ConsultaStripe {
        StripeObject executar() throws StripeException;
    }
}
