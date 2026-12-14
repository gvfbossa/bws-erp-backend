package br.com.bossawebsolutions.bwserp.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "BWS ERP", version = "v1",
        description = "Backend monoempresa. Recebimentos manuais, valores em BRL, instantes UTC e validade local America/Sao_Paulo."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    @Bean
    OpenApiCustomizer contratos() {
        return api -> api.getPaths().forEach((path, item) -> item.readOperations()
                .forEach(op -> documentarOperacao(path, op)));
    }

    private void documentarOperacao(String path, Operation op) {
        if (path.equals("/api/v1/auth/login")) {
            op.setSecurity(List.of());
        }
        for (String status : List.of("400", "401", "403", "404", "409", "500")) {
            if (!op.getResponses().containsKey(status)) {
                var schema = status.equals("500") ? erroInesperadoSchema() : erroSchema();
                var conteudo = new Content().addMediaType("application/problem+json", new MediaType().schema(schema));
                var resposta = new ApiResponse()
                        .description("ProblemDetail: status, title, detail, code; fieldErrors em validação.")
                        .content(conteudo);
                op.getResponses().addApiResponse(status, resposta);
            }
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
