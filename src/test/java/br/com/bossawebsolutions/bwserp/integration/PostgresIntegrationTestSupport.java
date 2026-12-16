package br.com.bossawebsolutions.bwserp.integration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL compartilhado somente dentro da JVM da suíte IT. O storage é
 * temporário e Testcontainers remove o container ao encerrar a JVM.
 * Os gates da Fase 04 aceitam banco externo descartável explicitamente identificado.
 */
abstract class PostgresIntegrationTestSupport {

    private static final String TEST_PASSWORD = "it-" + UUID.randomUUID();

    private static final String ADMIN_EMAIL = "admin.it@bwserp.invalid";

    private static final String ADMIN_PASSWORD = "Senha1!it-" + UUID.randomUUID();

    static final String GATE_MULTIEMPRESA = "PostgresMultiempresaIT,PostgresFlywayIT,PostgresBootstrapIT,"
            + "PostgresConstraintsIT,PostgresJpaPersistenceIT,PostgresRollbackAndFinancialIT,"
            + "PostgresConcurrencyIT,PostgresQueryMeasurementIT,PostgresSessionIT";

    private static final String GATE_CONTAS_PUBLICAS = "PostgresContasPublicasIT,PostgresFlywayIT,PostgresSessionIT,"
            + "PostgresMultiempresaIT,PostgresBootstrapIT";

    private static final String GATE_ASSINATURAS = "PostgresAssinaturasIT,PostgresFlywayIT,PostgresContasPublicasIT,"
            + "PostgresMultiempresaIT";

    private static final String GATE_STRIPE = "PostgresStripeIT,PostgresAssinaturasIT,PostgresFlywayIT,"
            + "PostgresContasPublicasIT,PostgresMultiempresaIT";

    private static final ExternalPostgres EXTERNAL = externalPostgres();

    static final PostgreSQLContainer POSTGRES = EXTERNAL == null ? startPostgres() : null;

    private static PostgreSQLContainer startPostgres() {
        var postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17"))
                .withDatabaseName("bwserp_it")
                .withUsername("bwserp_it")
                .withPassword(TEST_PASSWORD)
                .withTmpFs(Map.of("/var/lib/postgresql/data", "rw"))
                .withCommand("postgres", "-c", "timezone=UTC",
                        "-c", "log_error_verbosity=terse",
                        "-c", "log_min_error_statement=panic",
                        "-c", "log_parameter_max_length_on_error=0",
                        "-c", "log_line_prefix=%m [%p] %e ")
                .withStartupTimeout(Duration.ofSeconds(90));
        postgres.start();
        return postgres;
    }

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", PostgresIntegrationTestSupport::postgresUrl);
        properties.add("spring.datasource.username", PostgresIntegrationTestSupport::postgresUsername);
        properties.add("spring.datasource.password", PostgresIntegrationTestSupport::postgresPassword);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.jpa.open-in-view", () -> "false");
        properties.add("spring.flyway.enabled", () -> "true");
        properties.add("spring.flyway.clean-disabled", () -> "true");
        properties.add("bwserp.jwt-secret", PostgresIntegrationTestSupport::jwtSecret);
        properties.add("bwserp.bootstrap.empresa", () -> "Empresa de integração sintética");
        properties.add("bwserp.bootstrap.nome", () -> "Administrador de integração sintético");
        properties.add("bwserp.bootstrap.email", () -> ADMIN_EMAIL);
        properties.add("bwserp.bootstrap.senha", () -> ADMIN_PASSWORD);
    }

    private static ExternalPostgres externalPostgres() {
        String testes = System.getProperty("test");
        if (StripeF056Runner.SUITES.equals(testes) || System.getenv().containsKey(StripeF056Runner.MODO)) {
            StripeF056Runner.validarConfiguracao();
        }
        String file = System.getenv("BWSERP_IT_EXTERNAL_CONFIG");
        if (file == null) {
            return null;
        }
        if (!"PostgresSessionIT".equals(testes) && !GATE_MULTIEMPRESA.equals(testes)
                && !GATE_CONTAS_PUBLICAS.equals(testes) && !GATE_ASSINATURAS.equals(testes)
                && !GATE_STRIPE.equals(testes) && !StripeF056Runner.SUITES.equals(testes)) {
            throw new IllegalStateException("Banco externo permitido somente para os gates de homologação autorizados.");
        }
        var config = new Properties();
        try (var input = Files.newInputStream(Path.of(file))) {
            config.load(input);
            String runId = config.getProperty("run.id", "");
            String password = config.getProperty("password", "");
            int port = Integer.parseInt(config.getProperty("port", "0"));
            if (!runId.matches("[0-9a-f]{32}") || !password.matches("[A-Za-z0-9_-]{43}")
                    || port < 1024 || port > 65535 || port == 5432 || port == 5433) {
                throw new IllegalArgumentException();
            }
            var external = new ExternalPostgres(port, runId, password);
            validarBancoDescartavel(external);
            return external;
        } catch (IOException | IllegalArgumentException | SQLException e) {
            // Não propagar causas/mensagens JDBC que possam conter credenciais.
            throw new IllegalStateException("Banco externo de integração ausente, inválido ou não descartável.");
        }
    }

    private static void validarBancoDescartavel(ExternalPostgres external) throws SQLException {
        try (var connection = DriverManager.getConnection(external.url(), external.username(), external.password());
                var statement = connection.createStatement();
                var result = statement.executeQuery("select current_database(), current_user, "
                        + "current_setting('server_version_num')::integer, "
                        + "current_setting('bwserp.it_run_id', true), "
                        + "(select count(*) from pg_catalog.pg_class c "
                        + "join pg_catalog.pg_namespace n on n.oid = c.relnamespace where n.nspname = 'public')")) {
            if (!result.next() || !external.database().equals(result.getString(1))
                    || !external.username().equals(result.getString(2))
                    || result.getInt(3) < 170000 || result.getInt(3) >= 180000
                    || !external.runId().equals(result.getString(4)) || result.getLong(5) != 0) {
                throw new IllegalArgumentException();
            }
        }
    }

    private record ExternalPostgres(int port, String runId, String password) {
        String database() {
            return "bwserp_f041a_it_" + runId;
        }

        String username() {
            return "bwserp_f041a_it";
        }

        String url() {
            return "jdbc:postgresql://127.0.0.1:" + port + "/" + database()
                    + "?connectTimeout=5&socketTimeout=20";
        }

        @Override
        public String toString() {
            return "ExternalPostgres[configuração omitida]";
        }
    }

    static String postgresUrl() {
        return EXTERNAL == null ? POSTGRES.getJdbcUrl() : EXTERNAL.url();
    }

    static String postgresUsername() {
        return EXTERNAL == null ? POSTGRES.getUsername() : EXTERNAL.username();
    }

    static String postgresPassword() {
        return EXTERNAL == null ? POSTGRES.getPassword() : EXTERNAL.password();
    }

    static String adminEmail() {
        return ADMIN_EMAIL;
    }

    static String adminPassword() {
        return ADMIN_PASSWORD;
    }

    private static String jwtSecret() {
        byte[] secret = new byte[48];
        java.util.Arrays.fill(secret, (byte) 0x5A);
        return java.util.Base64.getEncoder().encodeToString(secret);
    }
}
