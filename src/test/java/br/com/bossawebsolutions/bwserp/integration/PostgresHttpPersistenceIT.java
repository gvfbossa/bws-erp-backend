package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Exercita tradução HTTP com persistência e container servlet reais. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PostgresHttpPersistenceIT extends PostgresIntegrationTestSupport {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final JdbcTemplate jdbc;
    private final AuthService auth;
    private final ClienteService clientes;
    private final ProdutoService produtos;
    private final EstoqueService estoque;
    private final UsuarioRepository usuarios;
    private final JsonMapper json;
    private final Environment environment;
    private final int port;
    private final List<UUID> clientesCriados = new ArrayList<>();
    private final List<UUID> produtosCriados = new ArrayList<>();
    private final List<UUID> lotesCriados = new ArrayList<>();
    private final List<UUID> vendasCriadas = new ArrayList<>();

    @Autowired
    PostgresHttpPersistenceIT(JdbcTemplate jdbc, AuthService auth, ClienteService clientes, ProdutoService produtos,
            EstoqueService estoque, UsuarioRepository usuarios, JsonMapper json, Environment environment,
            @LocalServerPort int port) {
        this.jdbc = jdbc;
        this.auth = auth;
        this.clientes = clientes;
        this.produtos = produtos;
        this.estoque = estoque;
        this.usuarios = usuarios;
        this.json = json;
        this.environment = environment;
        this.port = port;
    }

    private final java.util.List<String> chavesCriadas = new java.util.ArrayList<>();

    @AfterEach
    void removerDadosSinteticos() {
        chavesCriadas.forEach(chave -> jdbc.update("delete from operacao_comercial where empresa_id = ? and chave = ?",
                ID_INICIAL, chave));
        chavesCriadas.clear();
        vendasCriadas.forEach(id -> {
            jdbc.update("delete from operacao_comercial where empresa_id = ? and venda_id = ?", ID_INICIAL, id);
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
        vendasCriadas.clear();
        lotesCriados.clear();
        produtosCriados.clear();
        clientesCriados.clear();
    }

    @Test
    void duasEdicoesHttpConcorrentesDoMesmoClienteRetornam409ComPostgresReal() throws Exception {
        var usuario = usuarios.findByEmail(adminEmail()).orElseThrow();
        Operador admin = new Operador(usuario.getId(), ID_INICIAL, Perfil.ADMIN);
        UUID clienteId = clientes.criar(admin,
                new ClienteDto.Criar("Cliente HTTP concorrente " + UUID.randomUUID(), null, null, TipoCliente.OUTRO))
                .id();
        clientesCriados.add(clienteId);
        String token = auth.login(new UsuariosDto.Login(adminEmail(), adminPassword())).token().accessToken();
        URI uri = URI.create("http://localhost:" + port + "/api/v1/clientes/" + clienteId);
        try (var captured = new PostgresLogCapture();
                Connection control = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword())) {
            control.setAutoCommit(false);
            int blocker = bloquearCliente(control, clienteId);
            CountDownLatch prontos = new CountDownLatch(2);
            CountDownLatch iniciar = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<HttpResponse<String>> primeira = executor.submit(() -> patch(uri, token,
                        "Cliente vencedor A", prontos, iniciar));
                Future<HttpResponse<String>> segunda = executor.submit(() -> patch(uri, token,
                        "Cliente vencedor B", prontos, iniciar));
                assertThat(prontos.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
                iniciar.countDown();
                aguardarBloqueadores(blocker, 2);
                control.commit();
                List<Integer> statuses = List.of(primeira.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).statusCode(),
                        segunda.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).statusCode());
                assertThat(statuses).containsExactlyInAnyOrder(200, 409);
                captured.assertNoSensitive(List.of(token, adminPassword(), usuario.getSenhaHash(),
                        environment.getProperty("bwserp.jwt-secret"), "Cliente vencedor A", "Cliente vencedor B"));
                assertThat(captured.events().stream().filter(event -> event.getLoggerName().endsWith(".Erros")))
                        .isEmpty();
                captured.writeChannelInventory("optimistic-http");
            } finally {
                iniciar.countDown();
                try {
                    control.rollback();
                } catch (Exception ignored) {
                    // A transação pode ter sido confirmada para liberar as requisições.
                }
                executor.shutdownNow();
                assertThat(executor.awaitTermination(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            }
        }
        assertThat(jdbc.queryForObject("select version from cliente where id = ?", Long.class, clienteId)).isEqualTo(1L);
        var nome = jdbc.queryForObject("select nome from cliente where id = ?", String.class, clienteId);
        assertThat(nome).isIn("Cliente vencedor A", "Cliente vencedor B");
    }

    @Test
    void falhaSqlDuranteVendaRetorna500SeguroComEventIdEProximaTransacaoFunciona() throws Exception {
        var usuario = usuarios.findByEmail(adminEmail()).orElseThrow();
        Operador admin = new Operador(usuario.getId(), ID_INICIAL, Perfil.ADMIN);
        UUID cliente = clientes.criar(admin,
                new ClienteDto.Criar("Cliente HTTP falha " + UUID.randomUUID(), null, null, TipoCliente.OUTRO)).id();
        clientesCriados.add(cliente);
        var produto = produtos.criar(admin, new ProdutoDto.Criar("HTTP-" + UUID.randomUUID(), "Produto HTTP falha",
                null, null, new BigDecimal("15.00"), false));
        produtosCriados.add(produto.id());
        UUID lote = estoque.entrada(admin, new EstoqueDto.Entrada(produto.id(), "HTTP-LOTE-" + UUID.randomUUID(),
                null, null, new BigDecimal("5.00"), 3)).id();
        lotesCriados.add(lote);
        String token = auth.login(new UsuariosDto.Login(adminEmail(), adminPassword())).token().accessToken();
        String chave = "http-failure-" + UUID.randomUUID();
        chavesCriadas.add(chave);
        String marker = "synthetic-sensitive-trigger-message";
        String function = "http_fail_fn_" + UUID.randomUUID().toString().replace("-", "");
        String trigger = "http_fail_tr_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("create function " + function + "() returns trigger language plpgsql as $$ begin "
                + "if NEW.tipo = 'SAIDA' then raise exception '" + marker + "'; end if; return NEW; end $$");
        jdbc.execute("create trigger " + trigger + " before insert on mov_estoque for each row execute function "
                + function + "()");
        String body = "{\"clienteId\":\"" + cliente + "\",\"canal\":\"VENDA_DIRETA\",\"itens\":[{"
                + "\"produtoId\":\"" + produto.id() + "\",\"quantidade\":1,\"precoEsperado\":15.00}],"
                + "\"pagamentoInicial\":null}";
        String passwordHash = usuario.getSenhaHash();
        String jwtSecret = environment.getProperty("bwserp.jwt-secret");
        try (var captured = new PostgresLogCapture()) {
            var resposta = enviarVenda(token, chave, body);
            assertThat(resposta.statusCode()).isEqualTo(500);
            var problema = json.readTree(resposta.body());
            assertThat(problema.path("code").asString()).isEqualTo("ERRO_INTERNO");
            assertThat(problema.path("eventId").asString()).isNotBlank();
            assertThat(resposta.body()).contains("Não foi possível concluir a operação.")
                    .doesNotContain(marker, "SQLState", "mov_estoque");
            var falhas = captured.events().stream().filter(event -> event.getFormattedMessage()
                    .contains("Falha inesperada eventId=")).toList();
            assertThat(falhas).hasSize(1);
            assertThat(falhas.getFirst().getFormattedMessage()).contains(problema.path("eventId").asString())
                    .doesNotContain(marker, token);
            assertThat(falhas.getFirst().getThrowableProxy()).isNull();
            captured.assertNoSensitive(List.of(token, marker, adminPassword(), passwordHash, jwtSecret));
            captured.writeChannelInventory("venda-persistencia");
            assertThat(environment.getProperty("spring.jpa.properties.hibernate.jdbc.log.errors")).isEqualTo("false");
            String postgresServerLog = POSTGRES.getLogs();
            assertThat(postgresServerLog).doesNotContain(adminPassword(), passwordHash, token, jwtSecret);
        } finally {
            jdbc.execute("drop trigger if exists " + trigger + " on mov_estoque");
            jdbc.execute("drop function if exists " + function + "()");
        }
        assertThat(jdbc.queryForObject("select count(*) from venda where usuario_id = ? and chave_idempotencia = ?",
                Long.class, usuario.getId(), chave)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from item_venda where produto_id = ?", Long.class, produto.id()))
                .isZero();
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(3);
        assertThat(enviarVenda(token, chave, body).statusCode()).isEqualTo(201);
        UUID vendaId = jdbc.queryForObject("select id from venda where usuario_id = ? and chave_idempotencia = ?",
                UUID.class, usuario.getId(), chave);
        vendasCriadas.add(vendaId);
        assertThat(jdbc.queryForObject("select saldo_atual from lote where id = ?", Integer.class, lote)).isEqualTo(2);
    }

    private HttpResponse<String> patch(URI uri, String token, String name, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        assertThat(start.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        String body = "{\"nome\":\"" + name + "\",\"version\":0}";
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json").method("PATCH",
                        HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> enviarVenda(String token, String key, String body) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port
                + "/api/v1/vendas")).header("Authorization", "Bearer " + token).header("Idempotency-Key", key)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private int bloquearCliente(Connection connection, UUID clienteId) throws Exception {
        try (Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("select pg_backend_pid()")) {
                result.next();
                var pid = result.getInt(1);
                try (PreparedStatement lock = connection.prepareStatement(
                        "select id from cliente where id = ? for update")) {
                    lock.setObject(1, clienteId);
                    lock.executeQuery().close();
                }
                return pid;
            }
        }
    }

    private void aguardarBloqueadores(int blockerPid, int expected) {
        long limite = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < limite) {
            Integer bloqueioDireto = jdbc.queryForObject("select count(*) from pg_stat_activity "
                    + "where wait_event_type = 'Lock' and ? = any(pg_blocking_pids(pid))", Integer.class, blockerPid);
            Integer atualizacoesEmEspera = jdbc.queryForObject("select count(distinct pid) from pg_stat_activity "
                    + "where wait_event_type = 'Lock' and lower(query) like 'update cliente set%'", Integer.class);
            if (bloqueioDireto != null && bloqueioDireto >= 1 && atualizacoesEmEspera != null
                    && atualizacoesEmEspera >= expected) {
                return;
            }
            LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
        }
        throw new AssertionError("PostgreSQL não confirmou " + expected + " transações bloqueadas no timeout.");
    }
}
