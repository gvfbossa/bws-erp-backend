package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.service.BootstrapAdminService;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"bwserp.cors-origins=http://localhost:4200", "server.address=127.0.0.1"})
class PostgresBootstrapIT extends PostgresIntegrationTestSupport {

    private static final String BUSINESS_CONSTRAINTS = "connamespace = current_schema()::regnamespace "
            + "and conrelid in ('usuario'::regclass, 'cliente'::regclass, 'produto'::regclass, 'lote'::regclass, "
            + "'venda'::regclass, 'item_venda'::regclass, 'pagamento'::regclass, 'mov_estoque'::regclass)";

    private final JdbcTemplate jdbcTemplate;

    private final UsuarioRepository usuarios;

    private final BootstrapAdminService bootstrapAdminService;

    private final PasswordEncoder passwordEncoder;

    private final JsonMapper jsonMapper;

    private final int port;

    private final String adminEmail;

    private final String adminPassword;

    @Autowired
    PostgresBootstrapIT(JdbcTemplate jdbcTemplate, UsuarioRepository usuarios,
            BootstrapAdminService bootstrapAdminService, PasswordEncoder passwordEncoder, JsonMapper jsonMapper,
            @LocalServerPort int port, @Value("${bwserp.bootstrap.email}") String adminEmail,
            @Value("${bwserp.bootstrap.senha}") String adminPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.usuarios = usuarios;
        this.bootstrapAdminService = bootstrapAdminService;
        this.passwordEncoder = passwordEncoder;
        this.jsonMapper = jsonMapper;
        this.port = port;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Test
    void flywayHibernateEModeloFisicoEstaoAplicadosNoPostgresql() {
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from flyway_schema_history where version = '6' and success", Integer.class))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select count(*) from information_schema.tables "
                + "where table_schema = current_schema() and table_type = 'BASE TABLE' and table_name in "
                + "('usuario', 'cliente', 'produto', 'lote', 'venda', 'item_venda', 'pagamento', 'mov_estoque')",
                Integer.class)).isEqualTo(8);
        assertThat(jdbcTemplate.queryForObject("select data_type from information_schema.columns "
                + "where table_schema = current_schema() and table_name = 'cliente' and column_name = 'version'",
                String.class)).isEqualTo("bigint");
        assertThat(jdbcTemplate.queryForObject("select numeric_precision from information_schema.columns "
                + "where table_schema = current_schema() and table_name = 'pagamento' and column_name = 'valor'",
                Integer.class)).isEqualTo(19);
        assertThat(jdbcTemplate.queryForObject("select numeric_scale from information_schema.columns "
                + "where table_schema = current_schema() and table_name = 'pagamento' and column_name = 'valor'",
                Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select data_type from information_schema.columns "
                + "where table_schema = current_schema() and table_name = 'venda' and column_name = 'data_venda'",
                String.class)).isEqualTo("timestamp with time zone");
        assertThat(jdbcTemplate.queryForObject("select datetime_precision from information_schema.columns "
                + "where table_schema = current_schema() and table_name = 'venda' and column_name = 'data_venda'",
                Integer.class)).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'f' "
                + "and conname in ('fk_item_lote_produto', 'fk_mov_item_lote')", Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'f'", Integer.class)).isEqualTo(36);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'p'", Integer.class)).isEqualTo(8);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'u'", Integer.class)).isEqualTo(15);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'c'",
                Integer.class)).isEqualTo(38);
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_constraint where "
                + BUSINESS_CONSTRAINTS + " and contype = 'f' and confdeltype <> 'r'",
                Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from pg_indexes "
                + "where schemaname = current_schema() and indexname like 'ix_%'", Integer.class))
                .isGreaterThanOrEqualTo(31);
    }

    @Test
    void bootstrapPersistiuUmAdminComBcryptSemAutorInicial() {
        Usuario admin = usuarios.findByEmail(adminEmail.strip().toLowerCase()).orElseThrow();

        assertThat(admin.getEmpresaId()).isEqualTo(ID_INICIAL);
        assertThat(admin.getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(admin.isAtivo()).isTrue();
        assertThat(admin.getCreatedBy()).isNull();
        assertThat(admin.getUpdatedBy()).isNull();
        assertThat(passwordEncoder.matches(adminPassword, admin.getSenhaHash())).isTrue();
        assertThat(usuarios.findAll().stream().filter(usuario -> usuario.getEmpresaId().equals(ID_INICIAL)
                && usuario.getPerfil() == Perfil.ADMIN && usuario.isAtivo())).hasSize(1);
    }

    @Test
    void bootstrapRepetidoNaoDuplicaNemSubstituiCredenciais() {
        Usuario adminAntes = usuarios.findByEmail(adminEmail.strip().toLowerCase()).orElseThrow();
        String hashAntes = adminAntes.getSenhaHash();
        var idAntes = adminAntes.getId();

        bootstrapAdminService.criarAdministradorSeNecessario("Empresa sintética", "", "", "");
        usuarios.flush();
        Usuario adminDepois = usuarios.findByEmail(adminEmail.strip().toLowerCase()).orElseThrow();

        assertThat(usuarios.findAll().stream().filter(usuario -> usuario.getEmpresaId().equals(ID_INICIAL)
                && usuario.getPerfil() == Perfil.ADMIN && usuario.isAtivo())).hasSize(1);
        assertThat(adminDepois.getId()).isEqualTo(idAntes);
        assertThat(adminDepois.getSenhaHash()).isEqualTo(hashAntes);
    }

    @Test
    void inicializacoesConcorrentesSemAdminCriamSomenteUmAdministrador() throws Exception {
        Usuario administradorAtual = usuarios.findByEmail(adminEmail.strip().toLowerCase()).orElseThrow();
        var idAtual = administradorAtual.getId();
        String emailUm = "bootstrap.concorrente.um@bwserp.invalid";
        String emailDois = "bootstrap.concorrente.dois@bwserp.invalid";
        var barreira = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);

        try {
            jdbcTemplate.update("update usuario set ativo = false where id = ?", idAtual);
            var primeira = executor.submit(() -> {
                barreira.await();
                bootstrapAdminService.criarAdministradorSeNecessario("Empresa sintética", "Administrador concorrente um", emailUm,
                        "Senha1!sintetica-um");
                return null;
            });
            var segunda = executor.submit(() -> {
                barreira.await();
                bootstrapAdminService.criarAdministradorSeNecessario("Empresa sintética", "Administrador concorrente dois", emailDois,
                        "Senha2!sintetica-dois");
                return null;
            });
            primeira.get(20, TimeUnit.SECONDS);
            segunda.get(20, TimeUnit.SECONDS);

            boolean primeiroCriado = usuarios.findByEmail(emailUm).isPresent();
            boolean segundoCriado = usuarios.findByEmail(emailDois).isPresent();
            assertThat(primeiroCriado ^ segundoCriado).isTrue();
            assertThat(usuarios.findAll().stream().filter(usuario -> usuario.isAtivo()
                    && usuario.getPerfil() == Perfil.ADMIN)).hasSize(1);
        } finally {
            executor.shutdownNow();
            jdbcTemplate.update("delete from usuario where email in (?, ?)", emailUm, emailDois);
            jdbcTemplate.update("update usuario set ativo = true where id = ?", idAtual);
        }
    }

    @Test
    void healthLoginMeOpenApiEProtecaoAnonimaFuncionamNoServidorReal() throws Exception {
        var clienteHttp = HttpClient.newHttpClient();
        var health = enviar(clienteHttp, "/actuator/health", "GET", null, null);
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(health.body()).contains("\"status\":\"UP\"").doesNotContain(adminEmail, adminPassword);

        var conteudoLogin = jsonMapper.writeValueAsString(Map.of("email", adminEmail, "senha", adminPassword));
        var login = enviar(clienteHttp, "/api/v1/auth/login", "POST", conteudoLogin, null);
        assertThat(login.statusCode()).isEqualTo(200);
        var respostaLogin = jsonMapper.readTree(login.body());
        String token = respostaLogin.path("accessToken").asText();
        assertThat(token).isNotBlank();
        assertThat(respostaLogin.path("expiresIn").asLong()).isEqualTo(900);
        assertThat(respostaLogin.path("usuario").path("perfil").asText()).isEqualTo("ADMIN");

        var me = enviar(clienteHttp, "/api/v1/auth/me", "GET", null, token);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"email\":\"" + adminEmail.strip().toLowerCase() + "\"",
                "\"perfil\":\"ADMIN\"").doesNotContain("senhaHash", "senha_hash", adminPassword);

        var docs = enviar(clienteHttp, "/v3/api-docs", "GET", null, token);
        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat(docs.body()).contains("/api/v1/auth/login");

        var anonimo = enviar(clienteHttp, "/api/v1/auth/me", "GET", null, null);
        assertThat(anonimo.statusCode()).isEqualTo(401);
        assertThat(anonimo.headers().firstValue("WWW-Authenticate").orElse("")).startsWith("Bearer");

        var docsAnonimo = enviar(clienteHttp, "/v3/api-docs", "GET", null, null);
        assertThat(docsAnonimo.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> enviar(HttpClient clienteHttp, String caminho, String metodo, String corpo,
            String credencial) throws Exception {
        if (metodo.equals("POST") && caminho.equals("/api/v1/auth/login")) {
            return PostgresAuthHttp.login(clienteHttp, URI.create("http://127.0.0.1:" + port + caminho), corpo,
                    "http://localhost:4200", jsonMapper);
        }
        var requisicao = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + caminho));
        if (credencial != null) {
            requisicao.header("Authorization", credencial.startsWith("Bearer ") ? credencial : "Bearer " + credencial);
        }
        if (corpo == null) {
            requisicao.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            requisicao.header("Content-Type", "application/json")
                    .method(metodo, HttpRequest.BodyPublishers.ofString(corpo));
        }
        return clienteHttp.send(requisicao.build(), HttpResponse.BodyHandlers.ofString());
    }
}
