package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.BwserpApplication;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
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
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("14");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                .isEqualTo(14);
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

    @Test
    void v3AtribuiEmpresaAosDadosDaV2PreservandoRegistrosESessao() throws Exception {
        String database = criarBancoIndependente();
        try {
            String url = urlDoBanco(database);
            configurarFlyway(url).target("2").load().migrate();
            JdbcTemplate legado = jdbc(url);
            UUID usuario = UUID.randomUUID();
            UUID produto = UUID.randomUUID();
            UUID lote = UUID.randomUUID();
            UUID cliente = UUID.randomUUID();
            UUID venda = UUID.randomUUID();
            UUID item = UUID.randomUUID();
            UUID sessao = UUID.randomUUID();
            String refresh = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(UUID.randomUUID().toString().substring(0, 32).getBytes(StandardCharsets.US_ASCII));

            legado.update("""
                insert into usuario (id, created_at, updated_at, nome, email, senha_hash, perfil, ativo)
                values (?, now(), now(), 'Admin legado', 'legado@example.invalid', 'hash-sintetico', 'ADMIN', true)
                """, usuario);
            legado.update("""
                insert into produto (id, created_at, updated_at, created_by, updated_by, sku, nome,
                    preco_venda, perecivel, ativo)
                values (?, now(), now(), ?, ?, 'SKU-LEGADO', 'Produto legado', 10, false, true)
                """, produto, usuario, usuario);
            legado.update("""
                insert into cliente (id, created_at, updated_at, nome, tipo, ativo, version)
                values (?, now(), now(), 'Cliente legado', 'OUTRO', true, 7)
                """, cliente);
            legado.update("""
                insert into lote (id, created_at, updated_at, produto_id, codigo, custo_unitario, saldo_atual, version)
                values (?, now(), now(), ?, 'LEGADO', 2, 4, 3)
                """, lote, produto);
            legado.update("""
                insert into venda (id, created_at, updated_at, usuario_id, cliente_id, data_venda, canal, status,
                    valor_total, chave_idempotencia, payload_hash)
                values (?, now(), now(), ?, ?, now(), 'VENDA_DIRETA', 'CONFIRMADA', 10, 'v-legada', repeat('a', 64))
                """, venda, usuario, cliente);
            legado.update("""
                insert into item_venda (id, created_at, updated_at, venda_id, lote_id, produto_id, quantidade,
                    valor_unitario, custo_unitario_snapshot)
                values (?, now(), now(), ?, ?, ?, 1, 10, 2)
                """, item, venda, lote, produto);
            legado.update("""
                insert into pagamento (id, created_at, updated_at, venda_id, usuario_id, valor, forma, recebido_em,
                    status, chave_idempotencia, payload_hash)
                values (?, now(), now(), ?, ?, 2, 'PIX', now(), 'RECEBIDO', 'p-legado', repeat('b', 64))
                """, UUID.randomUUID(), venda, usuario);
            legado.update("""
                insert into mov_estoque (id, created_at, updated_at, lote_id, usuario_id, tipo, delta_quantidade)
                values (?, now(), now(), ?, ?, 'ENTRADA', 5)
                """, UUID.randomUUID(), lote, usuario);
            legado.update("""
                insert into mov_estoque (id, created_at, updated_at, lote_id, item_venda_id, usuario_id, tipo,
                    delta_quantidade)
                values (?, now(), now(), ?, ?, ?, 'SAIDA', -1)
                """, UUID.randomUUID(), lote, item, usuario);
            legado.update("""
                insert into sessao (id, created_at, updated_at, usuario_id, expira_em, ultima_atividade, geracao)
                values (?, now(), now(), ?, now() + interval '24 hours', now(), 0)
                """, sessao, usuario);
            legado.update("""
                insert into refresh_token (id, created_at, updated_at, sessao_id, digest, geracao)
                values (?, now(), now(), ?, ?, 0)
                """, UUID.randomUUID(), sessao, AuthService.digest(refresh));

            var tabelas = List.of("usuario", "produto", "cliente", "lote", "venda", "item_venda", "pagamento",
                    "mov_estoque", "sessao", "refresh_token");
            var assinaturas = tabelas.stream().map(tabela -> assinatura(legado, tabela)).toList();
            assertThat(configurarFlyway(url).target("3").load().migrate().migrationsExecuted).isEqualTo(1);
            assertThat(tabelas.stream().map(tabela -> assinatura(legado, tabela)).toList()).isEqualTo(assinaturas);
            for (String tabela : tabelas) {
                assertThat(legado.queryForList("select distinct empresa_id from " + tabela, UUID.class))
                        .containsExactly(ID_INICIAL);
            }
            assertThat(legado.queryForList("select id from empresa where ativo", UUID.class)).containsExactly(ID_INICIAL);
            assertThat(configurarFlyway(url).target("4").load().migrate().migrationsExecuted).isEqualTo(1);
            assertThat(legado.queryForObject("select usuario_nome_no_evento from venda where id = ? and empresa_id = ?",
                    String.class, venda, ID_INICIAL)).isNull();
            assertThat(legado.queryForObject("select count(*) from operacao_comercial where empresa_id = ?",
                    Integer.class, ID_INICIAL)).isZero();
            assertThat(configurarFlyway(url).target("5").load().migrate().migrationsExecuted).isEqualTo(1);
            UUID pendenteV5 = UUID.randomUUID();
            legado.update("""
                    insert into empresa (id, created_at, updated_at, nome, ativo, ativacao_pendente)
                    values (?, now(), now(), 'Empresa sintética V5', false, true)
                    """, pendenteV5);
            assertThat(configurarFlyway(url).target("6").load().migrate().migrationsExecuted).isEqualTo(1);
            UUID ativaV6 = UUID.randomUUID();
            legado.update("""
                    insert into empresa (id, created_at, updated_at, nome, ativo)
                    values (?, now(), now(), 'Empresa ativa sintética V6', true)
                    """, ativaV6);
            UUID titularV6 = UUID.randomUUID();
            UUID sessaoV6 = UUID.randomUUID();
            String refreshV6 = "b".repeat(43);
            legado.update("""
                    insert into usuario (id, empresa_id, created_at, updated_at, nome, email, senha_hash, perfil, ativo)
                    values (?, ?, now(), now(), 'Operador sintético V6', 'operador-v6@example.invalid', ?, 'ADMIN', true)
                    """, titularV6, ativaV6, "hash-sintetico");
            legado.update("""
                    insert into sessao (id, empresa_id, created_at, updated_at, usuario_id, expira_em, ultima_atividade, geracao)
                    values (?, ?, now(), now(), ?, now() + interval '24 hours', now(), 0)
                    """, sessaoV6, ativaV6, titularV6);
            legado.update("""
                    insert into refresh_token (id, empresa_id, created_at, updated_at, sessao_id, digest, geracao)
                    values (?, ?, now(), now(), ?, ?, 0)
                    """, UUID.randomUUID(), ativaV6, sessaoV6, AuthService.digest(refreshV6));
            assertThat(configurarFlyway(url).target("9").load().migrate().migrations)
                    .extracting(migracao -> migracao.version)
                    .containsExactly("7", "8", "9");
            UUID tentativaV9 = UUID.randomUUID();
            legado.update("""
                    insert into tentativa_checkout (id, assinatura_id, chave_idempotencia, estado)
                    select ?, id, 'checkout-sintetico-v9', 'INCERTA' from assinatura where empresa_id = ?
                    """, tentativaV9, pendenteV5);
            assertThat(configurarFlyway(url).target("11").load().migrate().migrations)
                    .extracting(migracao -> migracao.version).containsExactly("10", "11");
            legado.update("""
                    insert into venda (id, empresa_id, created_at, updated_at, usuario_id, cliente_id, data_venda,
                        canal, status, valor_total, chave_idempotencia, payload_hash, version)
                    select ?, empresa_id, created_at, updated_at, usuario_id, cliente_id, data_venda,
                        'PORTA_A_PORTA', status, valor_total, 'v-legada-porta', payload_hash, version
                    from venda where id = ?
                    """, UUID.randomUUID(), venda);
            String vendasV11 = assinatura(legado, "venda");
            assertThat(configurarFlyway(url).load().migrate().migrations)
                    .extracting(migracao -> migracao.version).containsExactly("12", "13", "14");
            assertThat(assinatura(legado, "venda")).isEqualTo(vendasV11);
            assertThat(legado.queryForObject("select count(*) from manifestacao_juridica", Long.class)).isZero();
            assertThat(legado.queryForObject("select modo_checkout from tentativa_checkout where id = ?",
                    String.class, tentativaV9)).isEqualTo("HOSPEDADO");
            assertThat(legado.queryForObject("select digest_contratacao is null from sessao where id = ?",
                    Boolean.class, sessaoV6)).isTrue();
            assertThat(legado.queryForList("""
                    select modalidade || ':' || situacao from assinatura where empresa_id in (?, ?)
                        and num_nonnulls(pago_ate, carencia_ate, ultima_fatura_valida, stripe_customer_id,
                            stripe_subscription_id, stripe_price_id) = 0
                    """, String.class, pendenteV5, ativaV6)).containsExactly(
                            "COMERCIAL:PENDENTE_PAGAMENTO", "COMERCIAL:PENDENTE_PAGAMENTO");
            assertThat(legado.queryForObject("select modalidade from assinatura where empresa_id = ?",
                    String.class, ID_INICIAL)).isEqualTo("INTERNA");
            assertThat(legado.queryForObject("select ativo from empresa where id = ?", Boolean.class, ativaV6)).isTrue();
            assertThat(legado.queryForObject("""
                    select ativo and not ativacao_pendente and cnpj is null and cep is null
                    from empresa where id = ?
                    """,
                    Boolean.class, ID_INICIAL)).isTrue();
            assertThat(legado.queryForObject("""
                    select not ativo and ativacao_pendente and razao_social is null and cnpj is null
                         and num_nonnulls(cep, logradouro, numero, complemento, bairro, cidade, uf) = 0
                    from empresa where id = ?
                    """, Boolean.class, pendenteV5)).isTrue();
            assertThat(legado.queryForObject("select cpf is null and telefone is null from usuario where id = ?",
                    Boolean.class, usuario)).isTrue();
            try (var context = reiniciarAplicacao(url)) {
                var auth = context.getBean(AuthService.class);
                assertThat(auth.autenticar(usuario, sessao).getEmpresaId()).isEqualTo(ID_INICIAL);
                assertThat(auth.refresh(refresh).token().usuario().id()).isEqualTo(usuario);
                assertThatThrownBy(() -> auth.autenticar(titularV6, sessaoV6))
                        .isInstanceOf(AutenticacaoException.class);
                assertThatThrownBy(() -> auth.refresh(refreshV6))
                        .isInstanceOf(AutenticacaoException.class);
                assertThat(legado.queryForObject("select count(*) from usuario", Integer.class)).isEqualTo(2);
            }
        } finally {
            removerBanco(database);
        }
    }

    @Test
    void v13VinculaSomenteTitularesInequivocosSemDependerDoPerfilAdmin() throws Exception {
        String database = criarBancoIndependente();
        try {
            String url = urlDoBanco(database);
            configurarFlyway(url).target("12").load().migrate();
            var legado = jdbc(url);
            UUID pendenteV5 = UUID.randomUUID();
            UUID ativaV6 = UUID.randomUUID();
            legado.update("""
                    insert into empresa (id, created_at, updated_at, nome, ativo, ativacao_pendente)
                    values (?, now(), now(), 'Cadastro inequívoco', false, true),
                        (?, now(), now(), 'Cadastro ambíguo', true, false)
                    """, pendenteV5, ativaV6);
            legado.update("""
                    update empresa set cep = '01000000', logradouro = 'Rua Sintética', numero = '1',
                        bairro = 'Bairro', cidade = 'Cidade', uf = 'SP' where id in (?, ?)
                    """, pendenteV5, ativaV6);
            legado.update("""
                    insert into usuario (id, empresa_id, created_at, updated_at, nome, email, senha_hash,
                        perfil, ativo, cpf, telefone)
                    values (?, ?, now(), now(), 'Responsável inequívoco', 'responsavel-v6@example.invalid',
                        'hash-sintetico', 'VENDEDOR', true, '01234567890', '11900000000'),
                        (?, ?, now(), now(), 'Candidato A', 'candidato-a-v6@example.invalid',
                        'hash-sintetico', 'ADMIN', true, '10987654357', '11900000000'),
                        (?, ?, now(), now(), 'Candidato B', 'candidato-b-v6@example.invalid',
                        'hash-sintetico', 'ADMIN', false, '12345678909', '11900000000')
                    """, UUID.randomUUID(), pendenteV5, UUID.randomUUID(), ativaV6, UUID.randomUUID(), ativaV6);
            assertThat(configurarFlyway(url).target("13").load().migrate().migrations)
                    .extracting(migracao -> migracao.version).containsExactly("13");
            assertThat(legado.queryForList("select empresa_id from usuario where titular_contratacao", UUID.class))
                    .containsExactly(pendenteV5);
            assertThat(legado.queryForObject("select perfil from usuario where titular_contratacao", String.class))
                    .isEqualTo("VENDEDOR");
        } finally {
            removerBanco(database);
        }
    }

    private static String assinatura(JdbcTemplate banco, String tabela) {
        return banco.queryForObject("select md5(string_agg((to_jsonb(t) - 'empresa_id')::text, ',' order by id)) "
                + "from " + tabela + " t", String.class);
    }

    private org.springframework.context.ConfigurableApplicationContext reiniciarAplicacao(String url) {
        return new SpringApplicationBuilder(BwserpApplication.class)
                .web(org.springframework.boot.WebApplicationType.SERVLET)
                .properties("spring.main.banner-mode=off")
                .run("--server.port=0", "--server.address=127.0.0.1", "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + postgresUsername(),
                        "--spring.datasource.password=" + postgresPassword(),
                        "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.open-in-view=false",
                        "--spring.flyway.enabled=true", "--spring.flyway.clean-disabled=true",
                        "--bwserp.jwt-secret=" + jwtSecret(),
                        "--bwserp.bootstrap.empresa=Empresa sintética", "--bwserp.bootstrap.nome=Administrador de teste sintético",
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
        configurarFlyway(url).load().migrate();
    }

    private org.flywaydb.core.api.configuration.FluentConfiguration configurarFlyway(String url) {
        return Flyway.configure()
                .dataSource(url, postgresUsername(), postgresPassword())
                .locations("classpath:db/migration")
                .cleanDisabled(true);
    }

    private String criarBancoIndependente() throws SQLException {
        String database = "bwserp_it_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = conectar(postgresUrl());
                var statement = connection.createStatement()) {
            statement.execute("create database " + identificador(database));
        }
        return database;
    }

    private void removerBanco(String database) throws SQLException {
        try (Connection connection = conectar(postgresUrl());
                var statement = connection.createStatement()) {
            statement.execute("drop database if exists " + identificador(database) + " with (force)");
        }
    }

    private Connection conectar(String url) throws SQLException {
        return DriverManager.getConnection(url, postgresUsername(), postgresPassword());
    }

    private String urlDoBanco(String database) {
        return databaseUrl.replaceFirst("/[^/?]+(?=\\?|$)", "/" + database);
    }

    private JdbcTemplate jdbc(String url) {
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                url, postgresUsername(), postgresPassword());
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
