package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.BwserpApplication;
import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.DashboardService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.json.JsonMapper;

/** Backup e restore PostgreSQL em bancos sintéticos separados do banco de desenvolvimento. */
class PostgresBackupRecoveryIT extends PostgresIntegrationTestSupport {

    private static final Logger LOG = LoggerFactory.getLogger(PostgresBackupRecoveryIT.class);
    private static final String DUMP_IN_CONTAINER = "/tmp/bwserp-f2-29.dump";

    @Test
    void backupRestorePreservaHistoricoEPermiteRetomarAplicacao() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String sourceDb = "bwserp_src_" + suffix;
        String restoredDb = "bwserp_restore_" + suffix;
        String jwtSecret = secret();
        Path dumpFile = Files.createTempFile("bwserp-f2-29-", ".dump");
        ConfigurableApplicationContext source = null;
        ConfigurableApplicationContext restored = null;
        createDatabase(sourceDb);
        try {
            source = startApplication(sourceDb, jwtSecret);
            Snapshot snapshot = populateSource(source);
            source.close();
            source = null;

            String dumpVersion = execute("pg_dump", "--version").getStdout().strip();
            String restoreVersion = execute("pg_restore", "--version").getStdout().strip();
            assertThat(dumpVersion).contains("17.");
            assertThat(restoreVersion).contains("17.");
            InstantMeasure backup = dump(sourceDb);
            POSTGRES.copyFileFromContainer(DUMP_IN_CONTAINER, dumpFile.toString());
            long bytes = Files.size(dumpFile);
            assertThat(bytes).isPositive();
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(dumpFile));
            String checksum = java.util.HexFormat.of().formatHex(digest);
            assertThat(execute("sha256sum", DUMP_IN_CONTAINER).getStdout().startsWith(checksum)).isTrue();
            var listing = execute("pg_restore", "--list", DUMP_IN_CONTAINER);
            assertThat(listing.getStdout()).contains("TABLE DATA", "venda", "pagamento");

            createDatabase(restoredDb);
            try (var empty = driverConnection(restoredDb); var statement = empty.createStatement();
                    var tables = statement.executeQuery("select count(*) from pg_tables where schemaname='public'")) {
                tables.next();
                assertThat(tables.getInt(1)).isZero();
            }
            POSTGRES.copyFileToContainer(MountableFile.forHostPath(dumpFile), DUMP_IN_CONTAINER);
            assertThat(execute("sha256sum", DUMP_IN_CONTAINER).getStdout().startsWith(checksum)).isTrue();
            InstantMeasure restoreMeasure = restore(restoredDb);
            restored = startApplication(restoredDb, jwtSecret);
            validateRestored(restored, snapshot);
            String accessToken = login(restored, snapshot.adminEmail(), adminPassword());
            int port = ((WebServerApplicationContext) restored).getWebServer().getPort();
            var me = request(port, "GET", "/api/v1/auth/me", accessToken, null);
            assertThat(me.statusCode()).isEqualTo(200);
            assertThat(me.body()).contains(snapshot.adminId().toString(), "ADMIN")
                    .doesNotContain(snapshot.adminHash(), adminPassword(), accessToken);
            var health = request(port, "GET", "/actuator/health", null, null);
            assertThat(health.statusCode()).isEqualTo(200);
            assertThat(health.body()).doesNotContain(snapshot.adminHash(), adminPassword(), jwtSecret);

            var clienteNovo = request(port, "POST", "/api/v1/clientes", accessToken,
                    "{\"nome\":\"Cliente criado após restore\",\"tipo\":\"OUTRO\"}");
            assertThat(clienteNovo.statusCode()).isEqualTo(201);
            String newClientId = restored.getBean(JsonMapper.class).readTree(clienteNovo.body()).path("id").asString();
            String newSaleBody = "{\"clienteId\":\"" + newClientId + "\",\"canal\":\"VENDA_DIRETA\","
                    + "\"itens\":[{\"produtoId\":\"" + snapshot.productId() + "\",\"quantidade\":1,\"precoEsperado\":99.00}],"
                    + "\"pagamentoInicial\":{\"forma\":\"PIX\",\"valor\":99.00}}";
            var newSale = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port
                    + "/api/v1/vendas")).header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json").header("Idempotency-Key", "after-restore")
                    .POST(HttpRequest.BodyPublishers.ofString(newSaleBody)).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(newSale.statusCode()).isEqualTo(201);
            var recoveredJdbc = restored.getBean(JdbcTemplate.class);
            assertThat(recoveredJdbc.queryForObject("select sum(saldo_atual) from lote", Long.class)).isEqualTo(12L);
            assertThat(recoveredJdbc.queryForObject("select sum(delta_quantidade) from mov_estoque", Long.class))
                    .isEqualTo(7L);
            assertThat(recoveredJdbc.queryForObject("select sum(valor) from pagamento where status='RECEBIDO'", BigDecimal.class))
                    .isEqualByComparingTo("119.00");
            assertThat(indexDefinitions(restored.getBean(JdbcTemplate.class)))
                    .containsExactlyElementsOf(snapshot.indexDefinitions());
            LOG.info("F2-29 backup: client={}, restore={}, bytes={}, duração backup={}ms, restore={}ms; "
                    + "tempos são apenas desta execução local", dumpVersion, restoreVersion, bytes,
                    backup.millis(), restoreMeasure.millis());
        } finally {
            if (restored != null) {
                restored.close();
            }
            if (source != null) {
                source.close();
            }
            dropDatabase(restoredDb);
            dropDatabase(sourceDb);
            Files.deleteIfExists(dumpFile);
            POSTGRES.execInContainer("rm", "-f", DUMP_IN_CONTAINER);
        }
    }

    private Snapshot populateSource(ConfigurableApplicationContext context) {
        var users = context.getBean(UsuarioRepository.class);
        var adminUser = users.findByEmail(adminEmail()).orElseThrow();
        var admin = new Operador(adminUser.getId(), ID_INICIAL, Perfil.ADMIN);
        String adminHash = adminUser.getSenhaHash();
        var clients = context.getBean(ClienteService.class);
        var products = context.getBean(ProdutoService.class);
        var inventory = context.getBean(EstoqueService.class);
        var sales = context.getBean(VendaService.class);
        var seller = context.getBean(UsuarioService.class).criar(admin, new UsuariosDto.Criar("Vendedor restore sintético",
                "restore-seller@example.invalid", "Synthetic-restore-password-123", Perfil.VENDEDOR));
        var customer = clients.criar(admin, new ClienteDto.Criar("Cliente restore sintético", null, null,
                TipoCliente.OUTRO));
        var product = products.criar(admin, new ProdutoDto.Criar("RESTORE-" + UUID.randomUUID(),
                "Produto snapshot restore", null, null, new BigDecimal("50.00"), false));
        inventory.entrada(admin, new EstoqueDto.Entrada(product.id(), "RESTORE-LOTE-" + UUID.randomUUID(), null,
                null, new BigDecimal("20.00"), 10));

        var partial = sales.criar(new Operador(seller.id(), ID_INICIAL, Perfil.VENDEDOR), "restore-partial-" + UUID.randomUUID(), new VendaDto.Criar(customer.id(),
                Canal.VENDA_DIRETA, List.of(new VendaDto.Item(product.id(), 2, new BigDecimal("50.00"))),
                new PagamentoDto.Criar(Forma.PIX, new BigDecimal("20.00")))).valor();
        var laterPayment = sales.receber(admin, partial.id(), "restore-later-" + UUID.randomUUID(),
                new PagamentoDto.Criar(Forma.PIX, new BigDecimal("30.00"))).valor();
        sales.estornar(admin, partial.id(), laterPayment.id(), "Estorno sintético parcial");

        var canceled = sales.criar(admin, "restore-canceled-" + UUID.randomUUID(), new VendaDto.Criar(customer.id(),
                Canal.VENDA_DIRETA, List.of(new VendaDto.Item(product.id(), 1, new BigDecimal("50.00"))), null)).valor();
        sales.cancelar(admin, canceled.id(), "Cancelamento sintético");

        var paidThenCanceled = sales.criar(admin, "restore-reversed-" + UUID.randomUUID(),
                new VendaDto.Criar(customer.id(), Canal.VENDA_DIRETA,
                        List.of(new VendaDto.Item(product.id(), 1, new BigDecimal("50.00"))),
                        new PagamentoDto.Criar(Forma.DINHEIRO, new BigDecimal("50.00")))).valor();
        UUID initialPaymentId = paidThenCanceled.financeiro().pagamentos().getFirst().id();
        sales.estornar(admin, paidThenCanceled.id(), initialPaymentId, "Estorno sintético integral");
        sales.cancelar(admin, paidThenCanceled.id(), "Cancelamento após estorno sintético");
        products.editar(admin, product.id(), new ProdutoDto.Editar(null, null, null, null, new BigDecimal("99.00"),
                null, null));

        var jdbc = context.getBean(JdbcTemplate.class);
        Map<String, Long> counts = counts(jdbc);
        var dashboard = context.getBean(DashboardService.class).consultar(admin, LocalDate.now(ZoneId.of(
                "America/Sao_Paulo")), LocalDate.now(ZoneId.of("America/Sao_Paulo")));
        return new Snapshot(admin.id(), adminEmail(), adminHash, customer.id(), product.id(), partial.id(),
                canceled.id(), paidThenCanceled.id(), counts, dashboard.indicadores().faturamento(),
                dashboard.indicadores().recebimentos(), dashboard.indicadores().saldoAReceber(),
                dashboard.indicadores().custoHistorico(), dashboard.indicadores().lucroBruto(),
                indexDefinitions(jdbc), dataDigests(jdbc), constraintDefinitions(jdbc));
    }

    private void validateRestored(ConfigurableApplicationContext context, Snapshot expected) {
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        assertThat(counts(jdbc)).isEqualTo(expected.counts());
        // Compara todas as colunas/linhas (UUID, versões, auditoria, snapshots, estados, Flyway).
        // Só o resultado booleano pode aparecer numa falha; não imprimir hashes de usuários.
        assertThat(dataDigests(jdbc).equals(expected.dataDigests())).withFailMessage(
                "Restore divergiu do conteúdo completo das tabelas (dados omitidos)").isTrue();
        assertThat(constraintDefinitions(jdbc)).containsExactlyElementsOf(expected.constraintDefinitions());
        assertThat(jdbc.queryForObject("select senha_hash from usuario where id=?", String.class, expected.adminId())
                .equals(expected.adminHash())).withFailMessage("Credencial divergiu (valores omitidos)").isTrue();
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where version='1' and success",
                Long.class)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from venda where status='CANCELADA'", Long.class)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("select count(*) from pagamento where status='ESTORNADO'", Long.class))
                .isEqualTo(2L);
        assertThat(jdbc.queryForObject("select valor_unitario from item_venda where venda_id=? order by created_at limit 1",
                BigDecimal.class, expected.partialSaleId())).isEqualByComparingTo("50.00");
        assertThat(jdbc.queryForObject("select custo_unitario_snapshot from item_venda where venda_id=? "
                + "order by created_at limit 1", BigDecimal.class, expected.partialSaleId()))
                .isEqualByComparingTo("20.00");
        assertThat(jdbc.queryForObject("select preco_venda from produto where id=?", BigDecimal.class,
                expected.productId())).isEqualByComparingTo("99.00");
        assertThat(jdbc.queryForObject("select sum(saldo_atual) from lote where produto_id=?", Long.class,
                expected.productId())).isEqualTo(8L);
        assertThat(jdbc.queryForObject("select sum(delta_quantidade) from mov_estoque where lote_id in "
                + "(select id from lote where produto_id=?)", Long.class, expected.productId())).isEqualTo(8L);
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where connamespace='public'::regnamespace "
                + "and contype='f'", Long.class)).isEqualTo(55L);
        assertThat(jdbc.queryForObject("select count(*) from pg_indexes where schemaname='public' "
                + "and indexname like 'ix_%'", Long.class)).isEqualTo(39L);
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where connamespace='public'::regnamespace "
                + "and contype='p' and conrelid <> 'flyway_schema_history'::regclass", Long.class)).isEqualTo(13L);
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where connamespace='public'::regnamespace "
                + "and contype='u' and conrelid in (select oid from pg_class where relname in "
                + "('usuario','cliente','produto','lote','venda','item_venda','pagamento','mov_estoque'))",
                Long.class)).isEqualTo(15L);
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where connamespace='public'::regnamespace "
                + "and contype='c' and conrelid in (select oid from pg_class where relname in "
                + "('usuario','cliente','produto','lote','venda','item_venda','pagamento','mov_estoque'))",
                Long.class)).isEqualTo(38L);
        var admin = context.getBean(UsuarioRepository.class).findByEmail(expected.adminEmail()).orElseThrow();
        assertThat(admin.getId()).isEqualTo(expected.adminId());
        assertThat(admin.getSenhaHash().equals(expected.adminHash())).withFailMessage(
                "Credencial restaurada divergiu (valores omitidos)").isTrue();
        var indicators = context.getBean(DashboardService.class).consultar(new Operador(expected.adminId(), ID_INICIAL, Perfil.ADMIN),
                LocalDate.now(ZoneId.of("America/Sao_Paulo")), LocalDate.now(ZoneId.of("America/Sao_Paulo")))
                .indicadores();
        assertThat(indicators.faturamento()).isEqualByComparingTo(expected.revenue());
        assertThat(indicators.recebimentos()).isEqualByComparingTo(expected.receipts());
        assertThat(indicators.saldoAReceber()).isEqualByComparingTo(expected.receivable());
        assertThat(indicators.custoHistorico()).isEqualByComparingTo(expected.cost());
        assertThat(indicators.lucroBruto()).isEqualByComparingTo(expected.profit());
        assertThat(context.getBean(UsuarioRepository.class).findByEmail(expected.adminEmail())).isPresent();
    }

    private ConfigurableApplicationContext startApplication(String database, String jwtSecret) {
        return new SpringApplicationBuilder(BwserpApplication.class).web(WebApplicationType.SERVLET).run(
                "--spring.datasource.url=" + jdbcUrl(database), "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(), "--spring.jpa.hibernate.ddl-auto=validate",
                "--spring.jpa.open-in-view=false", "--spring.flyway.enabled=true", "--spring.flyway.clean-disabled=true",
                "--bwserp.jwt-secret=" + jwtSecret, "--bwserp.bootstrap.empresa=Empresa sintética", "--bwserp.bootstrap.nome=Administrador sintético de recovery",
                "--bwserp.bootstrap.email=" + (database.startsWith("bwserp_restore_")
                        ? "must-not-replace@example.invalid" : adminEmail()),
                "--bwserp.bootstrap.senha=" + (database.startsWith("bwserp_restore_") ? "invalid" : adminPassword()),
                "--server.port=0", "--server.address=127.0.0.1",
                "--bwserp.cors-origins=http://localhost:4200");
    }

    private InstantMeasure dump(String database) throws Exception {
        long start = System.nanoTime();
        var result = POSTGRES.execInContainer("pg_dump", "--username=" + POSTGRES.getUsername(),
                "--dbname=" + database, "--format=custom", "--no-owner", "--no-acl", "--file=" + DUMP_IN_CONTAINER);
        assertThat(result.getExitCode()).as("pg_dump").withFailMessage("pg_dump falhou: " + result.getStderr())
                .isZero();
        return new InstantMeasure(Duration.ofNanos(System.nanoTime() - start).toMillis());
    }

    private InstantMeasure restore(String database) throws Exception {
        long start = System.nanoTime();
        var result = POSTGRES.execInContainer("pg_restore", "--username=" + POSTGRES.getUsername(),
                "--dbname=" + database, "--exit-on-error", "--single-transaction", "--no-owner", "--no-acl", DUMP_IN_CONTAINER);
        assertThat(result.getExitCode()).as("pg_restore").withFailMessage("pg_restore falhou: " + result.getStderr())
                .isZero();
        return new InstantMeasure(Duration.ofNanos(System.nanoTime() - start).toMillis());
    }

    private org.testcontainers.containers.Container.ExecResult execute(String... command) throws Exception {
        return POSTGRES.execInContainer(command);
    }

    private void createDatabase(String name) throws Exception {
        try (var connection = driverConnection("postgres"); var statement = connection.createStatement()) {
            statement.execute("create database " + name);
        }
    }

    private void dropDatabase(String name) throws Exception {
        if (name == null || name.isBlank()) {
            return;
        }
        try (var connection = driverConnection("postgres"); var statement = connection.createStatement()) {
            statement.execute("drop database if exists " + name + " with (force)");
        }
    }

    private java.sql.Connection driverConnection(String database) throws Exception {
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + database;
        return java.sql.DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private String jdbcUrl(String database) {
        return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + database;
    }

    private Map<String, Long> counts(JdbcTemplate jdbc) {
        var counts = new LinkedHashMap<String, Long>();
        for (String table : List.of("usuario", "cliente", "produto", "lote", "venda", "item_venda", "pagamento",
                "mov_estoque")) {
            counts.put(table, jdbc.queryForObject("select count(*) from " + table, Long.class));
        }
        return counts;
    }

    private List<String> indexDefinitions(JdbcTemplate jdbc) {
        return jdbc.query("select indexdef from pg_indexes where schemaname='public' order by indexname",
                (result, row) -> result.getString(1));
    }

    private Map<String, String> dataDigests(JdbcTemplate jdbc) {
        var digests = new LinkedHashMap<String, String>();
        for (String table : List.of("empresa", "usuario", "cliente", "produto", "lote", "venda", "item_venda", "pagamento",
                "mov_estoque", "sessao", "refresh_token", "operacao_comercial", "recuperacao_senha",
                "flyway_schema_history")) {
            String order = table.equals("flyway_schema_history") ? "installed_rank" : "id";
            digests.put(table, jdbc.queryForObject("select md5(coalesce(jsonb_agg(to_jsonb(t) order by "
                    + order + ")::text,'')) from " + table + " t", String.class));
        }
        return digests;
    }

    private List<String> constraintDefinitions(JdbcTemplate jdbc) {
        return jdbc.query("select conname||':'||pg_get_constraintdef(oid)||':'||convalidated from pg_constraint "
                + "where connamespace='public'::regnamespace order by conname", (rs, row) -> rs.getString(1)
                        // pg_dump reescreve varchar[]::text[] como casts em cada literal.
                        .replaceAll("\\('([^']*)'::character varying\\)::text", "'$1'::character varying")
                        .replaceAll("\\(ARRAY\\[([^]]*)\\]\\)::text\\[\\]", "ARRAY[$1]"));
    }

    private String login(ConfigurableApplicationContext context, String email, String password) throws Exception {
        int port = ((WebServerApplicationContext) context).getWebServer().getPort();
        var response = PostgresAuthHttp.login(HttpClient.newHttpClient(),
                URI.create("http://localhost:" + port + "/api/v1/auth/login"),
                "{\"email\":\"" + email + "\",\"senha\":\"" + password + "\"}",
                "http://localhost:4200", context.getBean(JsonMapper.class));
        assertThat(response.statusCode()).isEqualTo(200);
        return context.getBean(JsonMapper.class).readTree(response.body()).path("accessToken").asString();
    }

    private HttpResponse<String> request(int port, String method, String path, String token, String body)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return HttpClient.newHttpClient().send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String secret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private record Snapshot(UUID adminId, String adminEmail, String adminHash, UUID clientId, UUID productId,
            UUID partialSaleId, UUID canceledSaleId, UUID reversedSaleId, Map<String, Long> counts,
            BigDecimal revenue, BigDecimal receipts, BigDecimal receivable, BigDecimal cost, BigDecimal profit,
            List<String> indexDefinitions, Map<String, String> dataDigests, List<String> constraintDefinitions) {
    }

    private record InstantMeasure(long millis) {
    }
}
