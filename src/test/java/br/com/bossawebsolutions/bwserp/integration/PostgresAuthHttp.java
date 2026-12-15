package br.com.bossawebsolutions.bwserp.integration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import tools.jackson.databind.json.JsonMapper;

/** Fluxo antiforgery real, compartilhado pelos testes HTTP de autenticação. */
final class PostgresAuthHttp {

    private PostgresAuthHttp() {
    }

    static HttpResponse<String> login(HttpClient client, URI loginUri, String body, String origin, JsonMapper json)
            throws Exception {
        URI bootstrapUri = loginUri.resolve("/api/v1/auth/csrf");
        var bootstrap = client.send(HttpRequest.newBuilder(bootstrapUri).header("Origin", origin).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (bootstrap.statusCode() != 200) {
            throw new IllegalStateException("Bootstrap antiforgery sintético falhou.");
        }
        String csrf = json.readTree(bootstrap.body()).path("csrfToken").asString();
        String cookie = bootstrap.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        var request = HttpRequest.newBuilder(loginUri).header("Origin", origin).header("X-CSRF-TOKEN", csrf)
                .header("Cookie", cookie).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
