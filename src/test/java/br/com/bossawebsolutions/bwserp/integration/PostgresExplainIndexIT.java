package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Massa sintética progressiva e planos PostgreSQL, sem alegação de throughput. */
class PostgresExplainIndexIT extends PostgresIntegrationTestSupport {

    private static final Logger LOG = LoggerFactory.getLogger(PostgresExplainIndexIT.class);

    private String databaseJdbcUrl;
    private final StringBuilder evidence = new StringBuilder();

    @Test
    void preparaCrescimentoSinteticoERegistraPlanosEIndices() throws Exception {
        String database = "bwserp_explain_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        databaseJdbcUrl = urlForDatabase(database);
        createDatabase(database);
        UUID operator = UUID.randomUUID();
        try {
            Flyway.configure().dataSource(databaseJdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .cleanDisabled(true).load().migrate();
            try (Connection connection = connection(); Statement statement = connection.createStatement()) {
                statement.execute("set timezone='UTC'");
                insertOperator(statement, operator);
                insertCatalog(statement, operator);
                insertLots(statement, operator);
                insertInitialMovements(statement, operator);
                insertClients(statement, operator);
                environment(statement);
                int first = 1;
                for (int volume : List.of(1_000, 10_000, 50_000)) {
                    long loadStart = System.nanoTime();
                    insertSales(statement, operator, first, volume);
                    diversify(statement, operator, first, volume);
                    statement.executeUpdate("update lote l set saldo_atual=coalesce((select sum(delta_quantidade) "
                            + "from mov_estoque m where m.lote_id=l.id),0)");
                    evidence.append("load-ms=").append((System.nanoTime() - loadStart) / 1_000_000).append('\n');
                    statement.execute("ANALYZE");
                    logCounts(statement, "crescimento-" + volume);
                    evaluateQueries(statement, operator, volume);
                    logIndexInventory(statement);
                    first = volume + 1;
                }
                Path output = Path.of("target/validation/f24/explain.txt");
                Files.createDirectories(output.getParent());
                Files.writeString(output, evidence, StandardCharsets.UTF_8);
            }
        } finally {
            databaseJdbcUrl = null;
            dropDatabase(database);
        }
    }

    private void environment(Statement statement) throws Exception {
        for (String setting : List.of("server_version", "shared_buffers", "work_mem", "effective_cache_size",
                "random_page_cost", "max_connections", "jit", "timezone", "track_io_timing")) {
            try (ResultSet result = statement.executeQuery("show " + setting)) {
                result.next();
                evidence.append(setting).append('=').append(result.getString(1)).append('\n');
            }
        }
        evidence.append("JVM availableProcessors=").append(Runtime.getRuntime().availableProcessors())
                .append(" maxHeapBytes=").append(Runtime.getRuntime().maxMemory()).append('\n');
    }

    private void diversify(Statement statement, UUID operator, int first, int last) throws Exception {
        // Distribuição determinística de estados e autoria, sem aleatoriedade na massa.
        statement.executeUpdate("update produto set ativo=(substring(sku from 7)::int%10<>0), "
                + "perecivel=(substring(sku from 7)::int%5<3)");
        statement.executeUpdate("update cliente set ativo=(right(nome,1)<>'0')");
        statement.executeUpdate("update lote set validade=case when "
                + "split_part(codigo,'-',4)::int=9 then null else "
                + "date '2026-12-09'+(split_part(codigo,'-',3)::int%40)-6 end, "
                + "fabricacao=date '2026-01-01'");
        statement.executeUpdate("update lote l set validade=date '2027-01-01' where validade is null "
                + "and exists(select 1 from produto p where p.id=l.produto_id and p.perecivel)");
        statement.executeUpdate("update venda set status='CANCELADA', motivo_cancelamento='Correção benchmark', "
                + "cancelada_em=data_venda+interval '2 day', cancelada_por='" + operator + "', version=1 "
                + "where right(chave_idempotencia, length(chave_idempotencia)-6)::int%20=0 "
                + "and status='CONFIRMADA'");
        statement.executeUpdate("update pagamento set status='ESTORNADO', motivo_estorno='Correção benchmark', "
                + "estornado_em=recebido_em+interval '1 day', estornado_por='" + operator + "' "
                + "where substring(chave_idempotencia from 11)::int%10=0");
        statement.executeUpdate("insert into mov_estoque (empresa_id,id,created_at,updated_at,created_by,updated_by,lote_id,"
                + "item_venda_id,usuario_id,tipo,delta_quantidade,motivo) select '" + ID_INICIAL + "'::uuid, " + idExpr("devolucao", "n")
                + ",timestamp with time zone '2024-01-03 00:00Z'+(n%1000)*interval '1 day',now(),'" + operator
                + "','" + operator + "'," + idExpr("lote", "((n-1)%100)*10+1") + "," + idExpr("item", "n")
                + ",'" + operator + "','DEVOLUCAO',1,'Correção benchmark' from generate_series("
                + first + "," + last + ") n where n%20=0");
    }

    private void evaluateQueries(Statement statement, UUID operator, int volume) throws Exception {
        var queries = new java.util.LinkedHashMap<String, String>();
        String period = "data_venda >= '2025-01-01' and data_venda < '2026-01-01'";
        String filter = "usuario_id='" + operator + "' and " + period;
        queries.put("vendas-global", "select * from venda order by created_at desc,id limit 100");
        queries.put("vendas-operador-periodo", "select * from venda where " + filter
                + " order by created_at desc,id limit 100");
        queries.put("vendas-count", "select count(*) from venda where " + filter);
        // A aplicação envia uma lista de IDs bindados, não uma subquery.
        var ids = new ArrayList<String>();
        try (ResultSet result = statement.executeQuery("select id from venda where " + filter
                + " order by created_at desc,id limit 100")) {
            while (result.next()) {
                ids.add("'" + result.getString(1) + "'");
            }
        }
        assertThat(ids).isNotEmpty();
        queries.put("pagamentos-agregacao", "select venda_id,sum(valor) from pagamento where status='RECEBIDO' "
                + "and venda_id in (" + String.join(",", ids) + ") group by venda_id");
        queries.put("dashboard-faturamento", "select sum(valor_total) from venda where status='CONFIRMADA' and " + period);
        queries.put("dashboard-custo", "select sum(i.custo_unitario_snapshot*i.quantidade) from item_venda i "
                + "join venda v on v.id=i.venda_id where v.status='CONFIRMADA' and v." + period);
        queries.put("dashboard-recebimentos", "select sum(p.valor) from pagamento p where p.status='RECEBIDO' "
                + "and p.recebido_em>='2025-01-01' and p.recebido_em<'2026-01-01' "
                + "and exists(select 1 from venda v where v.id=p.venda_id and v.status='CONFIRMADA')");
        queries.put("dashboard-saldo-vendas", "select coalesce(sum(valor_total),0) from venda where status='CONFIRMADA'");
        queries.put("dashboard-saldo-pagamentos", "select coalesce(sum(p.valor),0) from pagamento p "
                + "where p.status='RECEBIDO' and exists(select 1 from venda v where v.id=p.venda_id "
                + "and v.status='CONFIRMADA')");
        queries.put("estoque-disponivel", "select p.id,p.nome,coalesce(sum(l.saldo_atual),0),coalesce(sum(case "
                + "when p.ativo and (l.validade is null or l.validade>=date '2026-12-09') then l.saldo_atual "
                + "else 0 end),0) from produto p left join lote l on l.produto_id=p.id group by p.id,p.nome "
                + "order by p.id limit 20");
        queries.put("estoque-baixo", "select p.id from produto p where p.ativo and (select "
                + "coalesce(sum(l.saldo_atual),0) from lote l where l.produto_id=p.id and "
                + "(l.validade is null or l.validade>=date '2026-12-09'))<=10 order by p.id limit 20");
        // FEFO comercial ordena no Java depois deste lock por ID; não inventar SQL FEFO de produção.
        queries.put("fefo-lock-produto", "select l.*,p.* from lote l join produto p on p.id=l.produto_id "
                + "where l.produto_id='" + productId(1) + "' order by l.id for update of l,p");
        queries.put("alerta-validade", "select l.*,p.* from lote l left join produto p on p.id=l.produto_id "
                + "where l.saldo_atual>0 and l.validade between date '2026-12-09' and date '2026-12-16' "
                + "order by l.created_at desc,l.id limit 20");
        queries.put("historico-lote", "select m.*,l.*,p.* from mov_estoque m join lote l on l.id=m.lote_id "
                + "join produto p on p.id=l.produto_id where m.lote_id='" + lotId(1)
                + "' order by m.created_at desc,m.id limit 100");
        queries.put("historico-global", "select * from mov_estoque order by created_at desc,id limit 100");
        queries.put("pesquisa-clientes", "select * from cliente where lower(nome) like '%benchmark 42%' "
                + "order by created_at desc,id limit 20");
        queries.put("pesquisa-produtos", "select * from produto where lower(nome) like '%benchmark 42%' "
                + "order by created_at desc,id limit 20");
        queries.put("pagamento-historico", "select * from pagamento where venda_id='" + saleId(42)
                + "' order by recebido_em,id");
        // Um plano para cada FK, inclusive as 16 de autoria, usando valores existentes.
        int foreignKeys = 0;
        try (ResultSet result = statement.executeQuery("select c.conname,t.relname,"
                + "string_agg(quote_ident(a.attname),',' order by k.ord) from pg_constraint c "
                + "join pg_class t on t.oid=c.conrelid "
                + "cross join lateral unnest(c.conkey) with ordinality k(attnum,ord) "
                + "join pg_attribute a on a.attrelid=t.oid and a.attnum=k.attnum "
                + "where c.contype='f' and c.connamespace='public'::regnamespace "
                + "group by c.conname,t.relname order by c.conname")) {
            while (result.next()) {
                String table = result.getString(2);
                String columns = result.getString(3);
                String nonNull = java.util.Arrays.stream(columns.split(",")).map(c -> c + " is not null")
                        .collect(java.util.stream.Collectors.joining(" and "));
                queries.put("fk-" + result.getString(1), "select 1 from " + table + " where (" + columns
                        + ")=(select " + columns + " from " + table + " where " + nonNull + " limit 1) limit 1");
                foreignKeys++;
            }
        }
        assertThat(foreignKeys).isEqualTo(46);
        evidence.append("volume=").append(volume).append(" matching operador/período=");
        try (ResultSet result = statement.executeQuery("select count(*) from venda where " + filter)) {
            result.next();
            evidence.append(result.getLong(1)).append('\n');
        }
        for (int repetition = 1; repetition <= 3; repetition++) {
            for (var query : queries.entrySet()) {
                String plan = explain(statement, volume + "/" + repetition + "/" + query.getKey(), query.getValue());
                assertThat(plan).contains("Execution Time:", "Buffers:");
                evidence.append(plan).append('\n');
            }
        }
        LOG.info("F2-27 volume={} consultas={} repetições=3; planos completos em target/validation/f24/explain.txt",
                volume, queries.size());
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(databaseJdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void createDatabase(String database) throws Exception {
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); Statement statement = connection.createStatement()) {
            statement.execute("create database " + database);
        }
    }

    private void dropDatabase(String database) throws Exception {
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); Statement statement = connection.createStatement()) {
            statement.execute("drop database if exists " + database + " with (force)");
        }
    }

    private String urlForDatabase(String database) {
        String url = POSTGRES.getJdbcUrl();
        int queryIndex = url.indexOf('?');
        int pathEnd = queryIndex < 0 ? url.length() : queryIndex;
        int databaseSeparator = url.lastIndexOf('/', pathEnd - 1);
        return url.substring(0, databaseSeparator + 1) + database + url.substring(pathEnd);
    }

    private void insertOperator(Statement statement, UUID id) throws Exception {
        statement.executeUpdate("insert into empresa (id, created_at, updated_at, nome, ativo) "
                + "values ('" + ID_INICIAL + "', now(), now(), 'Empresa benchmark', true)");
        statement.executeUpdate("insert into usuario (empresa_id,id,created_at,updated_at,nome,email,senha_hash,perfil,ativo) "
                + "values ('" + ID_INICIAL + "','" + id + "',now(),now(),'Operador sintético benchmark','" + id
                + "@benchmark.invalid','hash-sintetico','ADMIN',true)");
        statement.executeUpdate("insert into usuario (empresa_id,id,created_at,updated_at,created_by,updated_by,nome,email,"
                + "senha_hash,perfil,ativo) select '" + ID_INICIAL + "'::uuid, " + idExpr("benchmark-user", "n") + ",now(),now(),'" + id
                + "','" + id + "','Vendedor benchmark '||n,'vendedor-'||n||'@benchmark.invalid',"
                + "'hash-sintetico','VENDEDOR',true from generate_series(1,9) n");
    }

    private void insertCatalog(Statement statement, UUID operator) throws Exception {
        statement.executeUpdate("insert into produto (empresa_id,id,created_at,updated_at,created_by,updated_by,sku,nome,"
                + "preco_venda,perecivel,ativo) select '" + ID_INICIAL + "'::uuid, " + idExpr("produto", "n") + ",now(),now(),'" + operator
                + "','" + operator + "','BENCH-'||n,'Produto Benchmark '||n,100.00,false,true "
                + "from generate_series(1,100) n");
    }

    private void insertClients(Statement statement, UUID operator) throws Exception {
        statement.executeUpdate("insert into cliente (empresa_id,id,created_at,updated_at,created_by,updated_by,nome,tipo,ativo,version) "
                + "select " + idExpr("cliente", "n") + ",now(),now(),'" + operator + "','" + operator
                + "','Cliente Benchmark '||n,'OUTRO',true,0 from generate_series(1,5000) n");
    }

    private void insertLots(Statement statement, UUID operator) throws Exception {
        statement.executeUpdate("insert into lote (empresa_id,id,created_at,updated_at,created_by,updated_by,produto_id,codigo,"
                + "fabricacao,validade,custo_unitario,saldo_atual,version) select '" + ID_INICIAL + "'::uuid, " + idExpr("lote", "n")
                + ",now(),now(),'" + operator + "','" + operator + "'," + idExpr("produto", "((n-1)/10+1)")
                + ", 'BENCH-LOTE-'||(((n-1)/10)+1)||'-'||((n-1)%10+1), current_date-100, "
                + "current_date+(n%400), 40.00, case when n%10=0 then 0 else 1000 end,0 "
                + "from generate_series(1,1000) n");
    }

    private void insertInitialMovements(Statement statement, UUID operator) throws Exception {
        statement.executeUpdate("insert into mov_estoque (empresa_id,id,created_at,updated_at,created_by,updated_by,lote_id,"
                + "usuario_id,tipo,delta_quantidade) select '" + ID_INICIAL + "'::uuid, " + idExpr("entrada", "n")
                + ",now(),now(),'" + operator + "','" + operator + "'," + idExpr("lote", "n") + ", '"
                + operator + "','ENTRADA',1000 from generate_series(1,1000) n where n%10<>0");
    }

    private void insertSales(Statement statement, UUID operator, int first, int last) throws Exception {
        statement.executeUpdate("insert into venda (empresa_id,id,created_at,updated_at,created_by,updated_by,usuario_id,cliente_id,"
                + "data_venda,canal,status,valor_total,chave_idempotencia,payload_hash,version) select '" + ID_INICIAL + "'::uuid, "
                + idExpr("venda", "n") + ",timestamp with time zone '2024-01-01 00:00Z' + (n%1000)*interval '1 day',now(),'" + operator + "','" + operator + "',"
                + ownerExpr("n", operator) + "," + idExpr("cliente", "((n-1)%5000+1)")
                + ", timestamp with time zone '2024-01-01 00:00Z' + "
                + "((n%1000)*interval '1 day'), 'VENDA_DIRETA','CONFIRMADA',100.00,'bench-'||n,repeat('a',64),0 "
                + "from generate_series(" + first + "," + last + ") n");
        statement.executeUpdate("insert into item_venda (empresa_id,id,created_at,updated_at,created_by,updated_by,venda_id,lote_id,"
                + "produto_id,quantidade,valor_unitario,custo_unitario_snapshot) select '" + ID_INICIAL + "'::uuid, " + idExpr("item", "n")
                + ",now(),now(),'" + operator + "','" + operator + "'," + idExpr("venda", "n") + ","
                + idExpr("lote", "(((n-1)%100)+1-1)*10+1") + "," + idExpr("produto", "((n-1)%100+1)")
                + ",1,100.00,40.00 from generate_series(" + first + "," + last + ") n");
        statement.executeUpdate("insert into pagamento (empresa_id,id,created_at,updated_at,created_by,updated_by,venda_id,"
                + "usuario_id,valor,forma,recebido_em,status,chave_idempotencia,payload_hash) select '" + ID_INICIAL + "'::uuid, "
                + idExpr("pagamento", "n") + ",now(),now(),'" + operator + "','" + operator + "',"
                + idExpr("venda", "n") + ", '" + operator + "',25.00,'PIX',timestamp with time zone '2024-01-02 00:00Z' + "
                + "((n%1000)*interval '1 day'),'RECEBIDO','bench-pay-'||n,repeat('b',64) "
                + "from generate_series(" + first + "," + last + ") n where n%2=0");
        statement.executeUpdate("insert into mov_estoque (empresa_id,id,created_at,updated_at,created_by,updated_by,lote_id,"
                + "item_venda_id,usuario_id,tipo,delta_quantidade) select '" + ID_INICIAL + "'::uuid, " + idExpr("mov-venda", "n")
                + ",timestamp with time zone '2024-01-01 00:00Z' + ((n%1000)*interval '1 day'),now(),'" + operator + "','" + operator
                + "'," + idExpr("lote", "((n-1)%100+1-1)*10+1") + "," + idExpr("item", "n") + ", '"
                + operator + "','SAIDA',-1 from generate_series(" + first + "," + last + ") n");
    }

    private String explain(Statement statement, String label, String sql) throws Exception {
        StringBuilder plan = new StringBuilder(label).append('\n').append(sql).append('\n');
        try (ResultSet result = statement.executeQuery("EXPLAIN (ANALYZE, BUFFERS, FORMAT TEXT) " + sql)) {
            while (result.next()) {
                plan.append(result.getString(1)).append('\n');
            }
        }
        return plan.toString();
    }

    private void logCounts(Statement statement, String stage) throws Exception {
        StringBuilder counts = new StringBuilder(stage);
        for (String table : List.of("usuario", "cliente", "produto", "lote", "venda", "item_venda", "pagamento",
                "mov_estoque")) {
            try (ResultSet result = statement.executeQuery("select count(*) from " + table)) {
                result.next();
                counts.append(' ').append(table).append('=').append(result.getLong(1));
            }
        }
        LOG.info("F2-27 massa: {}", counts);
        evidence.append(counts).append('\n');
        try (ResultSet sizes = statement.executeQuery("select relname,pg_table_size(relid),"
                + "pg_indexes_size(relid) from pg_stat_user_tables order by relname")) {
            while (sizes.next()) {
                evidence.append("table ").append(sizes.getString(1)).append(" heap-bytes=")
                        .append(sizes.getLong(2)).append(" index-bytes=").append(sizes.getLong(3)).append('\n');
            }
        }
    }

    private void logIndexInventory(Statement statement) throws Exception {
        try (ResultSet result = statement.executeQuery("select indexrelname, idx_scan, "
                + "pg_relation_size(indexrelid) from pg_stat_user_indexes where schemaname='public' "
                + "order by indexrelname")) {
            while (result.next()) {
                evidence.append("index ").append(result.getString(1)).append(" scans=")
                        .append(result.getLong(2)).append(" bytes=").append(result.getLong(3)).append('\n');
            }
        }
    }

    private static String idExpr(String prefix, String value) {
        return "md5('f2-27-" + prefix + "-'||" + value + ")::uuid";
    }

    private static String ownerExpr(String value, UUID admin) {
        return "case when mod(" + value + ",10)=0 then '" + admin + "'::uuid else "
                + idExpr("benchmark-user", "mod(" + value + ",9)+1") + " end";
    }

    private static UUID productId(int number) {
        return dbId("produto", number);
    }

    private static UUID lotId(int number) {
        return dbId("lote", number);
    }

    private static UUID saleId(int number) {
        return dbId("venda", number);
    }

    private static UUID dbId(String prefix, int number) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("MD5")
                    .digest(("f2-27-" + prefix + "-" + number).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return UUID.fromString(java.util.HexFormat.of().formatHex(digest).replaceFirst(
                    "^(........)(....)(....)(....)(............)$", "$1-$2-$3-$4-$5"));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
