package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.web.controller.AssinaturaController;
import br.com.bossawebsolutions.bwserp.web.controller.ContratacaoController;
import br.com.bossawebsolutions.bwserp.web.controller.ContaPublicaController;
import br.com.bossawebsolutions.bwserp.web.controller.DocumentosJuridicosController;
import br.com.bossawebsolutions.bwserp.web.controller.MinhaContaController;
import br.com.bossawebsolutions.bwserp.web.controller.StripeWebhookController;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "BWS ERP", version = "v1",
        description = "Backend multiempresa. A sessão autenticada define a empresa. ADMIN e VENDEDOR atuam no próprio contexto. "
                + "UUIDs de outra empresa são tratados como ausentes. Valores em BRL, instantes UTC e validade local America/Sao_Paulo."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@SecurityScheme(name = "refreshCookie", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.COOKIE,
        paramName = "__Host-bwserp-refresh", description = "HttpOnly, Secure, SameSite=Strict, Path=/, sem Domain/Max-Age. Somente endpoints de sessão.")
@SecurityScheme(name = "csrfHeader", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.HEADER,
        paramName = "X-CSRF-TOKEN", description = "Vinculado ao contexto de sessão ou de contratação. Obter no bootstrap ou na resposta de acesso.")
@SecurityScheme(name = "contratacaoCookie", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.COOKIE,
        paramName = "__Host-bwserp-contratacao", description = "Credencial HttpOnly, Secure, SameSite=Strict, com prazo de 30 minutos.")
@SecurityScheme(name = "stripeSignature", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.HEADER,
        paramName = "Stripe-Signature", description = "Assinatura Stripe do corpo original do evento.")
public class OpenApiConfig {

    private static final Set<String> CONTA_PUBLICA = Set.of(ContaPublicaController.CADASTRO,
            ContaPublicaController.SOLICITACAO, ContaPublicaController.REDEFINICAO);

    @Bean
    OpenApiCustomizer contratos() {
        return api -> {
            api.getPaths().forEach((path, item) -> item.readOperations().forEach(op -> documentarOperacao(path, op)));
            if (api.getSpecVersion() == SpecVersion.V31 && api.getComponents() != null
                    && api.getComponents().getSchemas() != null) {
                var cadastro = api.getComponents().getSchemas().get("CadastroEmpresaPublico");
                if (cadastro != null) {
                    documentarCamposEmpresariais(cadastro);
                }
            }
        };
    }

    private void documentarCamposEmpresariais(Schema<?> cadastro) {
        var indicador = new BooleanSchema();
        indicador.setConst(true);
        cadastro.setIf(new ObjectSchema().addRequiredItem("cadastrarComoEmpresa")
                .addProperty("cadastrarComoEmpresa", indicador));
        cadastro.setThen(new ObjectSchema().addRequiredItem("razaoSocial").addRequiredItem("cnpj")
                .addProperty("razaoSocial", new StringSchema().minLength(1))
                .addProperty("cnpj", new StringSchema().minLength(14)));
        var nulo = new Schema<>().types(Set.of("null"));
        cadastro.setElse(new ObjectSchema().addProperty("razaoSocial", nulo).addProperty("cnpj", nulo));
    }

    private void documentarOperacao(String path, Operation op) {
        if (StripeWebhookController.ROTA.equals(path)) {
            op.getResponses().addApiResponse("400", respostaErro("Corpo, assinatura ou ambiente do evento inválido."));
            op.getResponses().addApiResponse("405", respostaErro("Método não permitido.").addHeaderObject("Allow",
                    new Header().description("Métodos suportados pela rota.").schema(new StringSchema())));
            op.getResponses().addApiResponse("406", respostaErro("Representação não aceitável."));
            op.getResponses().addApiResponse("415", respostaErro("Enviar o evento como application/json."));
            op.getResponses().addApiResponse("500", respostaErroInterno());
            op.getResponses().get("503").setContent(respostaErro("Evento não confirmado. Reenviar.").getContent());
            op.getResponses().values().forEach(response -> response.addHeaderObject("Cache-Control",
                    new Header().description("no-store").schema(new StringSchema())));
            return;
        }
        boolean publica = CONTA_PUBLICA.contains(path);
        boolean contratacao = path.equals(ContratacaoController.ROTA) || path.startsWith(ContratacaoController.ROTA + "/");
        boolean fluxoCookie = path.startsWith("/api/v1/auth/") && !path.endsWith("/me") && !publica;
        if (publica) {
            op.setSecurity(List.of());
            op.setDescription(op.getDescription() + " Omitir Authorization e cookies.");
            op.getResponses().addApiResponse("429", respostaErro("Limite de solicitações por origem excedido."));
        }
        if (path.equals(DocumentosJuridicosController.DOCUMENTOS) || path.equals(DocumentosJuridicosController.DOCUMENTO)) {
            op.setSecurity(List.of());
        }
        if (AssinaturaController.ACESSO.equals(path)) {
            op.setSecurity(List.of());
            op.getResponses().addApiResponse("429", respostaErro("Limite de tentativas de login excedido."));
        }
        if (fluxoCookie) {
            boolean bootstrap = path.endsWith("/csrf");
            boolean login = path.endsWith("/login");
            var requirement = new io.swagger.v3.oas.models.security.SecurityRequirement().addList("csrfHeader");
            if (!login) {
                requirement.addList("refreshCookie");
            }
            op.setSecurity(bootstrap ? List.of() : List.of(requirement));
            op.addParametersItem(new Parameter().in("header").name("Origin").required(!bootstrap)
                    .description("Origem exata da allowlist; ausência/null rejeitados. GET csrf também aceita Referer da origem permitida.")
                    .schema(new StringSchema()));
            op.setDescription((op.getDescription() == null ? "" : op.getDescription() + " ")
                    + "Enviar credentials e omitir Authorization nestes endpoints. POST exige X-CSRF-TOKEN e cookie antiforgery. "
                    + "Refresh opaco nunca é devolvido no JSON. Sem tolerância de reutilização; repetir token consumido revoga a família. "
                    + "Inatividade 8h, teto 24h; logout-all abrange somente o próprio usuário.");
        }
        boolean trocaSenha = MinhaContaController.SENHA.equals(path);
        if (trocaSenha) {
            op.setSecurity(List.of(new io.swagger.v3.oas.models.security.SecurityRequirement()
                    .addList("bearerAuth").addList("refreshCookie").addList("csrfHeader")));
            op.addParametersItem(new Parameter().in("header").name("Origin").required(true)
                    .description("Origem exata da allowlist.").schema(new StringSchema()));
            op.setDescription("Enviar Bearer da sessão completa, cookies da mesma sessão e o antiforgery. "
                    + "A resposta substitui as credenciais e revoga as demais sessões do usuário.");
            op.getResponses().get("200").addHeaderObject("Set-Cookie",
                    new Header().description("Novos cookies HttpOnly de sessão e antiforgery.")
                            .schema(new StringSchema()));
        }
        if (contratacao) {
            documentarContratacao(path, op);
        }
        for (String status : List.of("400", "401", "403", "404", "409", "500")) {
            if (!op.getResponses().containsKey(status)) {
                var resposta = "500".equals(status) ? respostaErroInterno()
                        : respostaErro("ProblemDetail: status, title, detail, code; fieldErrors em validação.");
                op.getResponses().addApiResponse(status, resposta);
            }
        }
        if (path.equals(ContaPublicaController.CADASTRO)) {
            op.getResponses().addApiResponse("409", respostaErro(
                    "Cadastro duplicado ou manifestações jurídicas ausentes, divergentes ou indisponíveis."));
        }
        if (path.equals(ContaPublicaController.REDEFINICAO)) {
            op.getResponses().addApiResponse("400",
                    respostaErro("Dados inválidos ou token inválido/expirado (TOKEN_RECUPERACAO_INVALIDO)."));
        }
        op.getResponses().get("401").addHeaderObject("WWW-Authenticate", new Header()
                .description("Desafio de autenticação Bearer.").schema(new StringSchema()));
        op.getResponses().addApiResponse("405", respostaErro("Método não permitido.").addHeaderObject("Allow",
                new Header().description("Métodos suportados pela rota.").schema(new StringSchema())));
        op.getResponses().addApiResponse("406",
                respostaErro("Representação não aceitável. Sem corpo quando Accept não admite application/problem+json.")
                .addHeaderObject("Accept", new Header().description("Representações suportadas, quando disponíveis.")
                .schema(new StringSchema())));
        if (op.getRequestBody() != null) {
            op.getResponses().addApiResponse("415",
                    respostaErro("Tipo de conteúdo não suportado. Sem corpo quando Accept não admite application/problem+json.")
                    .addHeaderObject("Accept", new Header().description("Tipos de conteúdo suportados.")
                    .schema(new StringSchema())));
        }
        if (path.equals("/api/v1/auth/login")) {
            op.getResponses().addApiResponse("429", respostaErro("Limite de tentativas de login excedido."));
        }
        if (path.startsWith("/api/v1/auth/") || path.startsWith("/api/v1/plataforma/")
                || path.startsWith(AssinaturaController.ROTA) || path.startsWith(MinhaContaController.ROTA)) {
            op.getResponses().values().forEach(response -> response.addHeaderObject("Cache-Control",
                    new Header().description("no-store").schema(new StringSchema())));
            if (fluxoCookie) {
                op.getResponses().values().forEach(response -> response.addHeaderObject("Set-Cookie",
                        new Header().description("Cookies HttpOnly de sessão/antiforgery quando emitidos ou removidos.")
                                .schema(new StringSchema())));
            }
            if (trocaSenha || path.endsWith("/login") || path.endsWith("/refresh")
                    || path.equals(ContratacaoController.SESSAO)) {
                op.getResponses().entrySet().stream().filter(entry -> entry.getKey().startsWith("2"))
                        .filter(entry -> !path.equals(ContratacaoController.SESSAO) || "200".equals(entry.getKey()))
                        .forEach(entry -> entry.getValue().addHeaderObject("X-CSRF-TOKEN",
                                new Header().description("Novo antiforgery; substituir o anterior.")
                                        .schema(new StringSchema())));
            }
        }
    }

    private void documentarContratacao(String path, Operation op) {
        boolean acesso = path.equals(ContratacaoController.ACESSO);
        boolean consulta = path.equals(ContratacaoController.ROTA);
        var seguranca = new io.swagger.v3.oas.models.security.SecurityRequirement();
        if (!acesso) {
            seguranca.addList("contratacaoCookie");
        }
        if (!consulta) {
            seguranca.addList("csrfHeader");
            op.addParametersItem(new Parameter().in("header").name("Origin").required(true)
                    .description("Origem exata da allowlist. Usar a mesma origem no navegador.")
                    .schema(new StringSchema()));
        }
        op.setSecurity(List.of(seguranca));
        op.setDescription((op.getDescription() == null ? "" : op.getDescription() + " ")
                + "Enviar cookies e omitir Authorization. Usar X-Contratacao-Fluxo nas rotas após o acesso.");
        if (acesso) {
            op.getResponses().addApiResponse("429", respostaErro("Limite de tentativas de login excedido."));
        }
        if (path.equals(ContratacaoController.CHECKOUT)) {
            op.getResponses().addApiResponse("503", respostaErro("Cobrança Elements temporariamente indisponível."));
        }
        if (acesso || path.equals(ContratacaoController.SESSAO)) {
            op.getResponses().get("200").addHeaderObject("Set-Cookie",
                    new Header().description("Cookies HttpOnly de contratação ou da sessão emitida.")
                            .schema(new StringSchema()));
        }
        var pendente = op.getResponses().get("202");
        if (pendente != null) {
            pendente.setContent(null);
            pendente.addHeaderObject("Retry-After", new Header().description("Espera em segundos antes de nova consulta.")
                    .schema(new IntegerSchema()));
        }
    }

    private ApiResponse respostaErroInterno() {
        return new ApiResponse().description("Falha inesperada com identificador de correlação.")
                .content(new Content().addMediaType("application/problem+json",
                        new MediaType().schema(erroInesperadoSchema())));
    }

    private ApiResponse respostaErro(String descricao) {
        return new ApiResponse().description(descricao).content(new Content().addMediaType("application/problem+json",
                new MediaType().schema(erroSchema())));
    }

    private ObjectSchema erroSchema() {
        var schema = new ObjectSchema();
        schema.addProperty("status", new IntegerSchema());
        schema.addProperty("title", new StringSchema());
        schema.addProperty("detail", new StringSchema());
        schema.addProperty("code", new StringSchema());
        schema.addProperty("fieldErrors", new ObjectSchema());
        return schema;
    }

    private ObjectSchema erroInesperadoSchema() {
        var schema = erroSchema();
        schema.addProperty("eventId", new StringSchema().format("uuid"));
        return schema;
    }
}
