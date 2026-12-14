package br.com.bossawebsolutions.bwserp.integration;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL compartilhado somente dentro da JVM da suíte IT. O storage é
 * temporário e Testcontainers remove o container ao encerrar a JVM.
 */
abstract class PostgresIntegrationTestSupport {

    private static final String TEST_PASSWORD = "it-" + UUID.randomUUID();

    private static final String ADMIN_EMAIL = "admin.it@bwserp.invalid";

    private static final String ADMIN_PASSWORD = "senha-it-" + UUID.randomUUID();

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:17"))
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

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.jpa.open-in-view", () -> "false");
        properties.add("spring.flyway.enabled", () -> "true");
        properties.add("spring.flyway.clean-disabled", () -> "true");
        properties.add("bwserp.jwt-secret", PostgresIntegrationTestSupport::jwtSecret);
        properties.add("bwserp.bootstrap.nome", () -> "Administrador de integração sintético");
        properties.add("bwserp.bootstrap.email", () -> ADMIN_EMAIL);
        properties.add("bwserp.bootstrap.senha", () -> ADMIN_PASSWORD);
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
