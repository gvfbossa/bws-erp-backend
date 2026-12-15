package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.BwserpApplication;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import ch.qos.logback.classic.Level;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Cadeia real HTTP/JPA/JDBC/batch/pool. Triggers existem só no PostgreSQL efêmero. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.jpa.properties.hibernate.jdbc.batch_size=5")
class PostgresLoggingChainIT extends PostgresIntegrationTestSupport {

    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final UsuarioRepository usuarios;
    private final Environment environment;
    private final EntityManagerFactory emf;
    private final DataSource dataSource;
    private final JsonMapper json;
    private final int port;
    private final List<UUID> products = new ArrayList<>();

    @Autowired
    PostgresLoggingChainIT(JdbcTemplate jdbc, AuthService auth, UsuarioRepository usuarios,
            Environment environment, EntityManagerFactory emf, DataSource dataSource, JsonMapper json,
            @LocalServerPort int port) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.usuarios = usuarios;
        this.environment = environment;
        this.emf = emf;
        this.dataSource = dataSource;
        this.json = json;
        this.port = port;
    }

    @AfterEach
    void cleanup() {
        products.forEach(id -> jdbc.update("delete from produto where id=?", id));
    }

    @Test
    void constraintsReaisFlushCommitEBatchNaoExponhemMarcadoresNaAplicacao() throws Exception {
        var admin = usuarios.findByEmail(adminEmail()).orElseThrow();
        String secret = environment.getProperty("bwserp.jwt-secret");
        String marker = "PERSONAL_SYNTHETIC_" + UUID.randomUUID().toString().replace("-", "");
        List<String> sensitive = new ArrayList<>(List.of(marker, adminEmail(), adminPassword(),
                admin.getSenhaHash(), secret, POSTGRES.getPassword()));
        try (var capture = new PostgresLogCapture()) {
            String token = auth.login(new UsuariosDto.Login(adminEmail(), adminPassword())).token().accessToken();
            sensitive.add(token);
            assertThat(emf.getProperties().get("hibernate.jdbc.log.errors").toString()).isEqualTo("false");
            assertThat(emf.getProperties().get("hibernate.jdbc.batch_size").toString()).isEqualTo("5");
            String existingSku = "LOG-EXISTING-" + UUID.randomUUID();
            UUID existing = new PostgresFixtures(jdbc, admin.getId()).produto(existingSku.toUpperCase());
            products.add(existing);
            // Alterar NEW após validação da aplicação provoca a constraint física sem enfraquecê-la.
            for (var scenario : List.of(
                    new Failure("unique", "NEW.sku='" + existingSku.toUpperCase() + "';", false, 409, "23505"),
                    new Failure("check", "NEW.preco_venda=0;", false, 409, "23514"),
                    new Failure("fk", "NEW.created_by='" + UUID.randomUUID() + "';", false, 409, "23503"),
                    new Failure("flush", "raise exception 'Synthetic storage failure' using detail=NEW.descricao, "
                            + "errcode='XX000';", false, 500, "XX000"),
                    new Failure("commit", "raise exception 'Synthetic storage failure' using detail=NEW.descricao, "
                            + "errcode='XX000';", true, 500, "XX000"))) {
                String fn = "f24_" + UUID.randomUUID().toString().replace("-", "");
                long before = jdbc.queryForObject("select count(*) from produto", Long.class);
                jdbc.execute("create function " + fn + "() returns trigger language plpgsql as $$ begin "
                        + scenario.action() + " return NEW; end $$");
                try {
                    jdbc.execute("create " + (scenario.deferred() ? "constraint " : "") + "trigger " + fn
                            + (scenario.deferred() ? " after" : " before") + " insert on produto "
                            + (scenario.deferred() ? "deferrable initially deferred " : "")
                            + "for each row execute function " + fn + "()");
                    int eventStart = capture.events().size();
                    var response = post(token, "LOG-" + UUID.randomUUID(), marker);
                    assertThat(response.statusCode()).as(scenario.name()).isEqualTo(scenario.status());
                    var problem = json.readTree(response.body());
                    assertThat(problem.path("code").asString()).isEqualTo(scenario.status() == 409
                            ? "CONFLITO" : "ERRO_INTERNO");
                    assertThat(response.body().contains(marker)).withFailMessage("Marcador no HTTP").isFalse();
                    assertThat(response.body()).doesNotContain("constraint", "SQLState", "23505", "23514", "23503", "XX000");
                    var errors = capture.events().subList(eventStart, capture.events().size()).stream()
                            .filter(event -> event.getLevel() == Level.ERROR
                                    && event.getLoggerName().endsWith(".Erros")).toList();
                    if (scenario.status() == 500) {
                        assertThat(errors).hasSize(1);
                        String eventId = problem.path("eventId").asString();
                        assertThat(UUID.fromString(eventId)).isNotNull();
                        assertThat(errors.getFirst().getFormattedMessage()).contains(eventId);
                        assertThat(errors.getFirst().getThrowableProxy()).isNull();
                    } else {
                        assertThat(errors).isEmpty();
                        assertThat(problem.has("eventId")).isFalse();
                    }
                    assertThat(jdbc.queryForObject("select count(*) from produto", Long.class)).isEqualTo(before);
                    capture.assertNoSensitive(sensitive);
                    capture.writeChannelInventory(scenario.name());
                    // Canal servidor é independente: verifica o SQLState real sem imprimir DETAIL/STATEMENT.
                    assertThat(POSTGRES.getLogs().contains(scenario.sqlState())).withFailMessage(
                            "SQLState %s não observado no servidor efêmero", scenario.sqlState()).isTrue();
                    for (String value : sensitive) {
                        assertThat(POSTGRES.getLogs().contains(value)).withFailMessage(
                                "Servidor efêmero expôs marcador (conteúdo omitido)").isFalse();
                    }
                } finally {
                    jdbc.execute("drop trigger if exists " + fn + " on produto");
                    jdbc.execute("drop function if exists " + fn + "()");
                }
                var success = post(token, "RECOVERY-" + UUID.randomUUID(), "Produto sintético recuperado");
                assertThat(success.statusCode()).isEqualTo(201);
                products.add(UUID.fromString(json.readTree(success.body()).path("id").asString()));
            }
            capture.assertNoSensitive(sensitive);
        }
    }

    @Test
    void servidorTemPoliticaPropriaEConfiguracaoPadraoPodeExporStatement() throws Exception {
        String canary = "CHANNEL_CANARY_" + UUID.randomUUID().toString().replace("-", "");
        // Marcador técnico, sem dado pessoal/credencial. Escopo somente desta conexão efêmera.
        try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); var statement = connection.createStatement()) {
            statement.execute("set log_error_verbosity=default");
            statement.execute("set log_min_error_statement=error");
            boolean failed = false;
            try {
                statement.execute("select 1/0 /*" + canary + "*/");
            } catch (java.sql.SQLException expected) {
                failed = true;
            }
            assertThat(failed).isTrue();
        }
        assertThat(POSTGRES.getLogs().contains(canary)).isTrue();
    }

    @Test
    void batchDeMultiplasEscritasFalhaComJdbcRealSemExporParametros() throws Exception {
        var admin = usuarios.findByEmail(adminEmail()).orElseThrow();
        String marker = "BATCH_PERSONAL_SYNTHETIC_" + UUID.randomUUID();
        String sku = "BATCH-" + UUID.randomUUID();
        UUID original = new PostgresFixtures(jdbc, admin.getId()).produto(sku.toUpperCase());
        products.add(original);
        long before = jdbc.queryForObject("select count(*) from produto", Long.class);
        try (var capture = new PostgresLogCapture(); var em = emf.createEntityManager()) {
            em.getTransaction().begin();
            boolean batchFailed = false;
            try {
                em.persist(new Produto(ID_INICIAL, "BATCH-" + UUID.randomUUID(), marker, marker, null,
                        BigDecimal.TEN, false, admin.getId()));
                em.persist(new Produto(ID_INICIAL, sku, marker, marker, null, BigDecimal.TEN, false, admin.getId()));
                em.persist(new Produto(ID_INICIAL, "BATCH-" + UUID.randomUUID(), marker, marker, null,
                        BigDecimal.TEN, false, admin.getId()));
                em.flush();
            } catch (jakarta.persistence.PersistenceException expected) {
                for (Throwable cause = expected; cause != null; cause = cause.getCause()) {
                    if (cause instanceof java.sql.BatchUpdateException) {
                        batchFailed = true;
                    }
                }
            } finally {
                em.getTransaction().rollback();
            }
            assertThat(batchFailed).withFailMessage("Não ocorreu BatchUpdateException real").isTrue();
            assertThat(jdbc.queryForObject("select count(*) from produto", Long.class)).isEqualTo(before);
            capture.assertNoSensitive(List.of(marker, adminPassword(), admin.getSenhaHash(), POSTGRES.getPassword()));
            capture.writeChannelInventory("batch-multiplo");
        }
    }

    @Test
    void bootstrapInvalidoFalhaSemExporValoresNoStartupIntegral() throws Exception {
        String database = "bwserp_bootfail_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); var statement = connection.createStatement()) {
            statement.execute("create database " + database);
        }
        String marker = "BOOTSTRAP_SYNTHETIC_" + UUID.randomUUID();
        String secret = environment.getProperty("bwserp.jwt-secret");
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + database;
        try (var capture = new PostgresLogCapture()) {
            boolean failed = false;
            try (var ignored = new org.springframework.boot.builder.SpringApplicationBuilder(BwserpApplication.class)
                    .listeners(event -> {
                        if (event instanceof org.springframework.boot.context.event.ApplicationPreparedEvent) {
                            capture.attach();
                        }
                    })
                    .web(org.springframework.boot.WebApplicationType.SERVLET).run("--server.port=0",
                            "--spring.datasource.url=" + url,
                            "--spring.datasource.username=" + POSTGRES.getUsername(),
                            "--spring.datasource.password=" + POSTGRES.getPassword(),
                            "--bwserp.jwt-secret=" + secret, "--bwserp.bootstrap.nome=" + marker,
                            "--bwserp.bootstrap.email=" + marker, "--bwserp.bootstrap.senha=" + marker)) {
                // Nome/email/senha inválidos sem administrador devem impedir o startup.
            } catch (RuntimeException expected) {
                for (Throwable cause = expected; cause != null; cause = cause.getCause()) {
                    if ("Configuração obrigatória da empresa ou do administrador inicial inválida.".equals(cause.getMessage())) {
                        failed = true;
                    }
                }
            }
            assertThat(failed).isTrue();
            assertThat(capture.events().stream().anyMatch(event -> event.getLoggerName().equals(
                    "org.springframework.boot.SpringApplication") && event.getLevel() == Level.ERROR)).isTrue();
            capture.assertNoSensitive(List.of(marker, secret, POSTGRES.getPassword()));
            capture.writeChannelInventory("bootstrap-invalido");
        } finally {
            try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                    POSTGRES.getPassword()); var statement = connection.createStatement()) {
                statement.execute("drop database " + database + " with (force)");
            }
        }
    }

    @Test
    void falhaDeConexaoRealPassaPeloPoolSemCredenciaisOuDadosDaRequisicao() throws Exception {
        var admin = usuarios.findByEmail(adminEmail()).orElseThrow();
        List<String> sensitive = List.of(adminEmail(), adminPassword(), admin.getSenhaHash(),
                environment.getProperty("bwserp.jwt-secret"), POSTGRES.getPassword());
        try (var capture = new PostgresLogCapture(); var victim = dataSource.getConnection()) {
            int pid;
            try (var statement = victim.createStatement(); var result = statement.executeQuery("select pg_backend_pid()")) {
                result.next();
                pid = result.getInt(1);
            }
            try (var control = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                    var statement = control.prepareStatement("select pg_terminate_backend(?)")) {
                statement.setInt(1, pid);
                statement.executeQuery().close();
            }
            boolean failed = false;
            try (var statement = victim.createStatement()) {
                statement.executeQuery("select 1");
            } catch (java.sql.SQLException expected) {
                failed = true;
            }
            assertThat(failed).isTrue();
            assertThat(jdbc.queryForObject("select 1", Integer.class)).isEqualTo(1);
            assertThat(capture.events().stream().anyMatch(e -> e.getLoggerName().startsWith("com.zaxxer.hikari")))
                    .as("conexão quebrada observada pelo pool real").isTrue();
            capture.assertNoSensitive(sensitive);
            capture.writeChannelInventory("pool-conexao");
        }
    }

    private HttpResponse<String> post(String token, String sku, String marker) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("sku", sku, "nome", marker,
                "descricao", marker, "precoVenda", new BigDecimal("10.00"), "perecivel", false));
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port
                + "/api/v1/produtos")).timeout(java.time.Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private record Failure(String name, String action, boolean deferred, int status, String sqlState) {
    }
}
