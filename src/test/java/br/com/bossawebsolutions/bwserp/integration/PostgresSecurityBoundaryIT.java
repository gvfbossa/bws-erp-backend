package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import tools.jackson.databind.json.JsonMapper;

/** Revalida autenticação e autorização no filtro HTTP real conectado ao PostgreSQL. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"bwserp.cors-origins=http://allowed.invalid", "server.address=127.0.0.1"})
class PostgresSecurityBoundaryIT extends PostgresIntegrationTestSupport {

    private PostgresLogCapture captured;
    private final List<String> sensitive = new ArrayList<>();
    private final int port;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final JwtEncoder encoder;
    private final UsuarioRepository usuarios;
    private final UsuarioService usuarioService;
    private final ClienteService clientes;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final VendaService vendas;
    private final List<UUID> usuariosCriados = new ArrayList<>();
    private final List<UUID> clientesCriados = new ArrayList<>();
    private final List<UUID> produtosCriados = new ArrayList<>();
    private final List<UUID> lotesCriados = new ArrayList<>();
    private final List<UUID> vendasCriadas = new ArrayList<>();

    @Autowired
    PostgresSecurityBoundaryIT(@LocalServerPort int port, JdbcTemplate jdbc, JsonMapper json, JwtEncoder encoder,
            UsuarioRepository usuarios, UsuarioService usuarioService, ClienteService clientes,
            ProdutoService produtos, EstoqueService estoque, VendaService vendas) {
        this.port = port;
        this.jdbc = jdbc;
        this.json = json;
        this.encoder = encoder;
        this.usuarios = usuarios;
        this.usuarioService = usuarioService;
        this.clientes = clientes;
        this.produtos = produtos;
        this.estoque = estoque;
        this.vendas = vendas;
    }

    @BeforeEach
    void captureLogs() {
        captured = new PostgresLogCapture();
        sensitive.add(adminPassword());
    }

    @AfterEach
    void removerDadosSinteticos() throws Exception {
        captured.close();
        vendasCriadas.forEach(id -> {
            jdbc.update("delete from mov_estoque where item_venda_id in (select id from item_venda where venda_id = ?)", id);
            jdbc.update("delete from pagamento where venda_id = ?", id);
            jdbc.update("delete from item_venda where venda_id = ?", id);
            jdbc.update("delete from venda where id = ?", id);
        });
        lotesCriados.forEach(id -> {
            jdbc.update("delete from mov_estoque where lote_id = ?", id);
            jdbc.update("delete from lote where id = ?", id);
        });
        produtosCriados.forEach(id -> jdbc.update("delete from produto where id = ?", id));
        clientesCriados.forEach(id -> jdbc.update("delete from cliente where id = ?", id));
        usuariosCriados.forEach(id -> {
            jdbc.update("delete from refresh_token where sessao_id in (select id from sessao where usuario_id = ?)", id);
            jdbc.update("delete from sessao where usuario_id = ?", id);
            jdbc.update("delete from usuario where id = ?", id);
        });
        vendasCriadas.clear();
        lotesCriados.clear();
        produtosCriados.clear();
        clientesCriados.clear();
        usuariosCriados.clear();
        captured.assertNoSensitive(sensitive);
        captured.writeChannelInventory("security-http");
    }

    @Test
    void httpRealValidaJwtPerfilPropriedadeHealthCorsEEndpointsAdministrativos() throws Exception {
        var adminEntity = usuarios.findByEmail(adminEmail()).orElseThrow();
        var admin = new Operador(adminEntity.getId(), ID_INICIAL, Perfil.ADMIN);
        sensitive.add(adminEntity.getSenhaHash());
        sensitive.add(adminEmail());
        String adminToken = login(adminEmail(), adminPassword());
        var health = get("/actuator/health", null);
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(json.readTree(health.body()).propertyNames()).containsExactly("status");
        assertThat(json.readTree(health.body()).path("status").asString()).isEqualTo("UP");
        assertThat(health.body()).doesNotContain(adminPassword(), adminEntity.getSenhaHash(), adminToken,
                "bwserp.jwt-secret");
        assertThat(get("/v3/api-docs", adminToken).statusCode()).isEqualTo(200);
        assertThat(get("/v3/api-docs", null).statusCode()).isEqualTo(401);
        assertThat(post("/api/v1/usuarios", null, "{}", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/auth/me", null).headers().firstValue("WWW-Authenticate")).contains("Bearer");
        var loginResponse = send("POST", "/api/v1/auth/login", null,
                "{\"email\":\"" + adminEmail() + "\",\"senha\":\"" + adminPassword() + "\"}", null);
        assertThat(loginResponse.statusCode()).isEqualTo(200);
        assertThat(loginResponse.headers().allValues("Set-Cookie")).hasSize(2);
        assertThat(get("/api/v1/auth/me", adminToken).headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(get("/api/v1/auth/me", null).statusCode()).isEqualTo(401);

        assertInvalidToken("assinatura", invalidSignature(adminToken));
        UUID identity = admin.id();
        assertInvalidToken("expirado", token(identity.toString(), Instant.now().minusSeconds(60), "bwserp",
                "bwserp-api", true));
        assertInvalidToken("sem-exp", token(identity.toString(), null, "bwserp", "bwserp-api", true));
        assertInvalidToken("sem-sub", token(null, Instant.now().plusSeconds(120), "bwserp", "bwserp-api", false));
        assertInvalidToken("sub-vazio", token("", Instant.now().plusSeconds(120), "bwserp", "bwserp-api", true));
        assertInvalidToken("sub-invalido", token("id-sintetico-invalido", Instant.now().plusSeconds(120), "bwserp",
                "bwserp-api", true));
        assertInvalidToken("issuer-invalido", token(identity.toString(), Instant.now().plusSeconds(120), "outro",
                "bwserp-api", true));
        assertInvalidToken("audience-invalida", token(identity.toString(), Instant.now().plusSeconds(120), "bwserp",
                "outro-api", true));
        assertInvalidToken("usuario-inexistente", token(UUID.randomUUID().toString(), Instant.now().plusSeconds(120),
                "bwserp", "bwserp-api", true));

        var vendedorView = usuarioService.criar(admin, new UsuariosDto.Criar("Vendedor inativo sintético",
                "inactive-" + UUID.randomUUID() + "@example.invalid", "Senha-sintetica-123", Perfil.VENDEDOR));
        usuariosCriados.add(vendedorView.id());
        String vendedorToken = login(vendedorView.email(), "Senha-sintetica-123");
        assertThat(get("/v3/api-docs", vendedorToken).statusCode()).isEqualTo(403);
        assertThat(post("/api/v1/usuarios", vendedorToken, "{}", null).statusCode()).isEqualTo(403);
        usuarioService.editar(admin, vendedorView.id(), new UsuariosDto.Editar(null, null, false));
        assertInvalidToken("usuario-inativo", vendedorToken);

        usuarioService.editar(admin, vendedorView.id(), new UsuariosDto.Editar(null, Perfil.ADMIN, true));
        assertInvalidToken("reativacao-nao-restaura-sessao", vendedorToken);
        vendedorToken = login(vendedorView.email(), "Senha-sintetica-123");
        assertThat(get("/v3/api-docs", vendedorToken).statusCode()).isEqualTo(200);
        usuarioService.editar(admin, vendedorView.id(), new UsuariosDto.Editar(null, Perfil.VENDEDOR, true));
        assertInvalidToken("perfil-revoga-sessao", vendedorToken);
        vendedorToken = login(vendedorView.email(), "Senha-sintetica-123");
        assertThat(get("/v3/api-docs", vendedorToken).statusCode()).isEqualTo(403);
        assertThat(post("/api/v1/estoque/ajustes", vendedorToken, "{}", null).statusCode()).isEqualTo(403);

        var seller = usuarioService.criar(admin, new UsuariosDto.Criar("Vendedor proprietário sintético",
                "owner-" + UUID.randomUUID() + "@example.invalid", "Senha-sintetica-456", Perfil.VENDEDOR));
        usuariosCriados.add(seller.id());
        UUID cliente = clientes.criar(new Operador(seller.id(), ID_INICIAL, Perfil.VENDEDOR),
                new ClienteDto.Criar("Cliente de propriedade", null, null, TipoCliente.OUTRO)).id();
        clientesCriados.add(cliente);
        var produto = produtos.criar(admin, new ProdutoDto.Criar("SEC-" + UUID.randomUUID(), "Produto segurança",
                null, null, new BigDecimal("10.00"), false));
        produtosCriados.add(produto.id());
        UUID lote = estoque.entrada(admin, new EstoqueDto.Entrada(produto.id(), "SEC-LOTE-" + UUID.randomUUID(),
                null, null, new BigDecimal("3.00"), 2)).id();
        lotesCriados.add(lote);
        UUID venda = vendas.criar(new Operador(seller.id(), ID_INICIAL, Perfil.VENDEDOR), "security-" + UUID.randomUUID(),
                new VendaDto.Criar(cliente, Canal.VENDA_DIRETA,
                        List.of(new VendaDto.Item(produto.id(), 1, new BigDecimal("10.00"))), null)).valor().id();
        vendasCriadas.add(venda);
        String otherSellerToken = login(seller.email(), "Senha-sintetica-456");
        var other = usuarioService.criar(admin, new UsuariosDto.Criar("Outro vendedor sintético",
                "other-" + UUID.randomUUID() + "@example.invalid", "Senha-sintetica-789", Perfil.VENDEDOR));
        usuariosCriados.add(other.id());
        String otherToken = login(other.email(), "Senha-sintetica-789");
        assertThat(get("/api/v1/vendas/" + venda, otherToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/vendas/" + venda, otherSellerToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/vendas", otherToken).body()).doesNotContain(venda.toString());
        assertThat(post("/api/v1/vendas/" + venda + "/pagamentos", otherToken,
                "{\"forma\":\"PIX\",\"valor\":1.00}", "forbidden-payment").statusCode()).isEqualTo(403);

        var cors = send("OPTIONS", "/api/v1/auth/me", null, "", "http://untrusted.invalid");
        assertThat(cors.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
        assertThat(cors.statusCode()).isEqualTo(403);
        var allowed = send("OPTIONS", "/api/v1/auth/me", null, "", "http://allowed.invalid");
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Origin")).contains("http://allowed.invalid");
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Credentials")).isEmpty();
    }

    private void assertInvalidToken(String scenario, String token) throws Exception {
        sensitive.add(token);
        var response = get("/api/v1/auth/me", token);
        assertThat(response.statusCode()).as(scenario).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate")).as(scenario).contains("Bearer");
        assertThat(json.readTree(response.body()).path("status").asInt()).isEqualTo(401);
    }

    private String login(String email, String password) throws Exception {
        var response = send("POST", "/api/v1/auth/login", null,
                "{\"email\":\"" + email + "\",\"senha\":\"" + password + "\"}", null);
        assertThat(response.statusCode()).isEqualTo(200);
        String token = json.readTree(response.body()).path("accessToken").asString();
        sensitive.add(token);
        sensitive.add(email);
        sensitive.add(password);
        return token;
    }

    private String token(String subject, Instant expiresAt, String issuer, String audience, boolean includeSubject) {
        Instant issuedAt = expiresAt != null && expiresAt.isBefore(Instant.now()) ? expiresAt.minusSeconds(60)
                : Instant.now();
        var builder = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).issuedAt(issuedAt)
                .claim("sid", UUID.randomUUID().toString());
        if (expiresAt != null) {
            builder.expiresAt(expiresAt);
        }
        if (includeSubject) {
            builder.subject(subject);
        }
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), builder.build()))
                .getTokenValue();
        sensitive.add(token);
        return token;
    }

    private String invalidSignature(String token) {
        int signatureStart = token.lastIndexOf('.') + 1;
        char current = token.charAt(signatureStart);
        return token.substring(0, signatureStart) + (current == 'A' ? 'B' : 'A') + token.substring(signatureStart + 1);
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return send("GET", path, token, null, null);
    }

    private HttpResponse<String> post(String path, String token, String body, String idempotencyKey) throws Exception {
        return send("POST", path, token, body, null, idempotencyKey);
    }

    private HttpResponse<String> send(String method, String path, String token, String body, String origin)
            throws Exception {
        return send(method, path, token, body, origin, null);
    }

    private HttpResponse<String> send(String method, String path, String token, String body, String origin,
            String idempotencyKey) throws Exception {
        if (method.equals("POST") && path.equals("/api/v1/auth/login")) {
            return PostgresAuthHttp.login(HttpClient.newHttpClient(), URI.create("http://localhost:" + port + path),
                    body, "http://allowed.invalid", json);
        }
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        if (origin != null) {
            builder.header("Origin", origin).header("Access-Control-Request-Method", "GET");
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        return HttpClient.newHttpClient().send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
