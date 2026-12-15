package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.BwserpApplication;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class PostgresFlywayIT extends PostgresIntegrationTestSupport {

    private final Flyway flyway;

    private final JdbcTemplate jdbc;

    private final Environment environment;

    private final String databaseUrl;

    @Autowired
    PostgresFlywayIT(Flyway flyway, JdbcTemplate jdbc, Environment environment) {
        this.flyway = flyway;
        this.jdbc = jdbc;
        this.environment = environment;
        this.databaseUrl = environment.getProperty("spring.datasource.url");
    }

    @Test
    void migrationsAplicamNoBancoVazioReiniciamSemReaplicarEProibemClean() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                .isEqualTo(2);
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(environment.getProperty("spring.flyway.clean-disabled", Boolean.class)).isTrue();
        assertThat(environment.getProperty("spring.jpa.open-in-view", Boolean.class)).isFalse();
        assertThatThrownBy(flyway::clean).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where table_schema = 'public' "
                + "and table_name = 'produto'", Integer.class)).isEqualTo(1);

        try (var context = reiniciarAplicacao(databaseUrl)) {
            assertThat(context.isActive()).isTrue();
        }

        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where version = '1' and success",
                Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from usuario where email = ?", Integer.class,
                adminEmail())).isEqualTo(1);
    }

    @Test
    void checksumDivergenteImpedeInicializacaoEmBancoDescartavel() throws Exception {
        String database = criarBancoIndependente();
        try {
            String url = urlDoBanco(database);
            migrar(url);
            try (Connection connection = conectar(url);
                    var statement = connection.prepareStatement("update flyway_schema_history "
                            + "set checksum = checksum + 1 where version = '1'")) {
                assertThat(statement.executeUpdate()).isEqualTo(1);
            }

            Throwable failure = falhaAoInicializar(url);
            assertThat(failure).isNotNull();
            assertThat(contemExcecao(failure, FlywayValidateException.class)).isTrue();
            assertThat(jdbc(url).queryForObject("select count(*) from flyway_schema_history "
                    + "where version = '1' and success", Integer.class)).isEqualTo(1);
        } finally {
            removerBanco(database);
        }
    }

    @Test
    void colunaMapeadaAusenteFalhaNoValidateSemCriacaoOuReparoAutomatico() throws Exception {
        String database = criarBancoIndependente();
        try {
            String url = urlDoBanco(database);
            migrar(url);
            try (Connection connection = conectar(url);
                    var statement = connection.createStatement()) {
                statement.execute("alter table cliente drop column nome");
            }

            Throwable failure = falhaAoInicializar(url);
            assertThat(failure).isNotNull();
            assertThat(contemExcecao(failure, SchemaManagementException.class)).isTrue();
            assertThat(jdbc(url).queryForObject("select count(*) from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'cliente' and column_name = 'nome'",
                    Integer.class)).isZero();
            assertThat(jdbc(url).queryForObject("select count(*) from flyway_schema_history "
                    + "where version = '1' and success", Integer.class)).isEqualTo(1);
        } finally {
            removerBanco(database);
        }
    }

    private org.springframework.context.ConfigurableApplicationContext reiniciarAplicacao(String url) {
        return new SpringApplicationBuilder(BwserpApplication.class)
                .web(org.springframework.boot.WebApplicationType.SERVLET)
                .properties("spring.main.banner-mode=off")
                .run("--server.port=0", "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + POSTGRES.getUsername(),
                        "--spring.datasource.password=" + POSTGRES.getPassword(),
                        "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.open-in-view=false",
                        "--spring.flyway.enabled=true", "--spring.flyway.clean-disabled=true",
                        "--bwserp.jwt-secret=" + jwtSecret(),
                        "--bwserp.bootstrap.nome=Administrador de teste sintético",
                        "--bwserp.bootstrap.email=" + adminEmail(),
                        "--bwserp.bootstrap.senha=" + adminPassword());
    }

    private Throwable falhaAoInicializar(String url) {
        try (var context = reiniciarAplicacao(url)) {
            assertThat(context.isActive()).isTrue();
            return null;
        } catch (RuntimeException failure) {
            return failure;
        }
    }

    private void migrar(String url) {
        Flyway.configure()
                .dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load()
                .migrate();
    }

    private String criarBancoIndependente() throws SQLException {
        String database = "bwserp_it_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = conectar(POSTGRES.getJdbcUrl());
                var statement = connection.createStatement()) {
            statement.execute("create database " + identificador(database));
        }
        return database;
    }

    private void removerBanco(String database) throws SQLException {
        try (Connection connection = conectar(POSTGRES.getJdbcUrl());
                var statement = connection.createStatement()) {
            statement.execute("drop database if exists " + identificador(database) + " with (force)");
        }
    }

    private Connection conectar(String url) throws SQLException {
        return DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private String urlDoBanco(String database) {
        return databaseUrl.replaceFirst("/bwserp_it(?=\\?|$)", "/" + database);
    }

    private JdbcTemplate jdbc(String url) {
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                url, POSTGRES.getUsername(), POSTGRES.getPassword());
        source.setDriverClassName("org.postgresql.Driver");
        return new JdbcTemplate(source);
    }

    private static String identificador(String value) {
        if (!value.matches("bwserp_it_[a-f0-9]{32}")) {
            throw new IllegalArgumentException("Nome de database de teste inválido.");
        }
        return '"' + value + '"';
    }

    private static boolean contemExcecao(Throwable failure, Class<? extends Throwable> expected) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (expected.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static String jwtSecret() {
        byte[] secret = new byte[48];
        java.util.Arrays.fill(secret, (byte) 0x5A);
        return java.util.Base64.getEncoder().encodeToString(secret);
    }
}
