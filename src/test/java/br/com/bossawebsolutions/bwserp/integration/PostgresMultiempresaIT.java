package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class PostgresMultiempresaIT extends PostgresIntegrationTestSupport {

    private static final String API = "/api/v1";
    private static final String CONTAS_A_RECEBER = API + "/financeiro/contas-a-receber";
    private static final String SENHA = "Senha1!multiempresa";
    private static final String MOTIVO = "{\"motivo\":\"Correção sintética\"}";
    private static final String PAGAMENTO = "{\"forma\":\"PIX\",\"valor\":2}";

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AuthService auth;
    private final VendaService vendas;
    private final JwtDecoder decoder;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final MockMvc mvc;
    private final JsonMapper json;
    private final List<UUID> empresasCriadas = new ArrayList<>();

    @Autowired
    PostgresMultiempresaIT(EmpresaRepository empresas, UsuarioRepository usuarios, PasswordEncoder encoder,
            AuthService auth, JwtDecoder decoder, JdbcTemplate jdbc, TransactionTemplate tx, MockMvc mvc,
            JsonMapper json, VendaService vendas) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.auth = auth;
        this.vendas = vendas;
        this.decoder = decoder;
        this.jdbc = jdbc;
        this.tx = tx;
        this.mvc = mvc;
        this.json = json;
    }

    @AfterEach
    void limparSomenteEmpresasDoTeste() {
        for (UUID empresa : empresasCriadas) {
            tx.executeWithoutResult(status -> {
                for (String tabela : List.of("refresh_token", "sessao", "operacao_comercial", "mov_estoque", "pagamento",
                        "item_venda", "venda", "lote", "produto", "cliente", "usuario", "assinatura")) {
                    jdbc.update("delete from " + tabela + " where empresa_id = ?", empresa);
                }
                jdbc.update("delete from empresa where id = ?", empresa);
            });
        }
    }

    @Test
    void catalogoClientesEEstoqueIsolamConsultaPaginadaAlteracaoEMovimentos() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var da = criarDados(a, 7, 12);
        var db = criarDados(b, 3, 25);

        for (String recurso : List.of("/clientes", "/produtos", "/estoque/lotes",
                "/estoque/saldos", "/estoque/movimentacoes")) {
            enviar(a, get(API + recurso).header("X-Empresa-Id", b.empresa()).param("empresaId", b.empresa().toString()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        }
        enviar(a, get(API + "/clientes")).andExpect(jsonPath("$.content[0].id").value(da.cliente().toString()));
        enviar(a, get(API + "/produtos")).andExpect(jsonPath("$.content[0].id").value(da.produto().toString()));
        enviar(a, get(API + "/estoque/lotes")).andExpect(jsonPath("$.content[0].id").value(da.lote().toString()));
        enviar(a, get(API + "/estoque/saldos")).andExpect(jsonPath("$.content[0].fisico").value(7));
        enviar(a, get(API + "/estoque/movimentacoes"))
                .andExpect(jsonPath("$.content[0].loteId").value(da.lote().toString()));

        for (String caminho : List.of("/clientes/" + db.cliente(), "/produtos/" + db.produto())) {
            enviar(a, get(API + caminho)).andExpect(status().isNotFound());
        }
        enviar(a, patch(API + "/clientes/{id}", db.cliente()), "{\"ativo\":false,\"version\":0}")
                .andExpect(status().isNotFound());
        enviar(a, patch(API + "/produtos/{id}", db.produto()), "{\"ativo\":false}")
                .andExpect(status().isNotFound());
        enviar(a, post(API + "/estoque/entradas").header("Idempotency-Key", UUID.randomUUID().toString()), entrada(db.produto(), 10, null, "LOTE"))
                .andExpect(status().isNotFound());
        enviar(a, post(API + "/estoque/ajustes").header("Idempotency-Key", UUID.randomUUID().toString()), """
                {"loteId":"%s","deltaQuantidade":-1,"motivo":"Ajuste sintético","tipo":"AJUSTE"}
                """.formatted(db.lote())).andExpect(status().isNotFound());
        enviar(a, get(API + "/estoque/movimentacoes").param("lote", db.lote().toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
        enviar(a, get(API + "/estoque/saldos").param("produto", db.produto().toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
        enviar(b, get(API + "/estoque/saldos")).andExpect(jsonPath("$.content[0].fisico").value(3));
        enviar(b, get(API + "/estoque/movimentacoes")).andExpect(jsonPath("$.totalElements").value(1));
        enviar(a, post(API + "/clientes"), """
                {"nome":"Cliente sintético","tipo":"OUTRO","empresaId":"%s"}
                """.formatted(b.empresa())).andExpect(status().isBadRequest());
    }

    @Test
    void vendasRecebimentosEIndicadoresPermanecemNoEscopoDaEmpresa() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var da = criarDados(a, 7, 12);
        var db = criarDados(b, 3, 25);
        var chave = "venda-compartilhada";
        var va = id(enviar(a, post(API + "/vendas").header("Idempotency-Key", chave), venda(da.cliente(), da.produto(), 12))
                .andExpect(status().isCreated()));
        var vb = id(enviar(b, post(API + "/vendas").header("Idempotency-Key", chave), venda(db.cliente(), db.produto(), 25))
                .andExpect(status().isCreated()));
        assertThat(va).isNotEqualTo(vb);
        enviar(a, post(API + "/vendas").header("Idempotency-Key", chave), venda(da.cliente(), da.produto(), 12))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(va.toString()));
        enviar(a, post(API + "/vendas").header("Idempotency-Key", "cliente-externo"),
                venda(db.cliente(), da.produto(), 12)).andExpect(status().isNotFound());
        enviar(a, post(API + "/vendas").header("Idempotency-Key", "produto-externo"),
                venda(da.cliente(), db.produto(), 25)).andExpect(status().isNotFound());

        var ontem = LocalDate.now(ZoneId.of("America/Sao_Paulo")).minusDays(1);
        var outroLote = entrada(db.produto(), 1, ontem, "LOTE-VENCIDO");
        enviar(b, post(API + "/estoque/entradas").header("Idempotency-Key", UUID.randomUUID().toString()), outroLote).andExpect(status().isCreated());

        String rotaA = API + "/vendas/" + va;
        String rotaB = API + "/vendas/" + vb;
        enviar(a, post(rotaA + "/pagamentos").header("Idempotency-Key", "pagamento-compartilhado"), PAGAMENTO)
                .andExpect(status().isCreated());
        var pb = id(enviar(b, post(rotaB + "/pagamentos").header("Idempotency-Key", "pagamento-compartilhado"), PAGAMENTO)
                .andExpect(status().isCreated()));
        enviar(a, get(rotaB)).andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/pagamentos").header("Idempotency-Key", "pagamento-externo"), PAGAMENTO)
                .andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/cancelamento").header("Idempotency-Key", UUID.randomUUID().toString()), MOTIVO).andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/pagamentos/" + pb + "/estorno").header("Idempotency-Key", UUID.randomUUID().toString()), MOTIVO).andExpect(status().isNotFound());
        enviar(a, post(rotaA + "/pagamentos/" + pb + "/estorno").header("Idempotency-Key", UUID.randomUUID().toString()), MOTIVO).andExpect(status().isNotFound());
        enviar(a, get(API + "/vendas")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(va.toString()))
                .andExpect(jsonPath("$.content[0].totalPago").value(2));
        enviar(b, get(rotaB)).andExpect(jsonPath("$.financeiro.pagamentos[0].status").value("RECEBIDO"))
                .andExpect(jsonPath("$.financeiro.totalPago").value(2));

        enviar(a, get(API + "/dashboard"))
                .andExpect(jsonPath("$.indicadores.faturamento").value(12))
                .andExpect(jsonPath("$.indicadores.recebimentos").value(2))
                .andExpect(jsonPath("$.indicadores.saldoAReceber").value(10))
                .andExpect(jsonPath("$.indicadores.custoHistorico").value(1))
                .andExpect(jsonPath("$.estoqueBaixo.totalElements").value(1))
                .andExpect(jsonPath("$.estoqueBaixo.content[0].produtoId").value(da.produto().toString()))
                .andExpect(jsonPath("$.lotesAVencer.content[0].id").value(da.lote().toString()))
                .andExpect(jsonPath("$.lotesAVencer.totalElements").value(1))
                .andExpect(jsonPath("$.lotesVencidos.totalElements").value(0));
        enviar(b, get(API + "/dashboard"))
                .andExpect(jsonPath("$.indicadores.faturamento").value(25))
                .andExpect(jsonPath("$.indicadores.saldoAReceber").value(23))
                .andExpect(jsonPath("$.estoqueBaixo.content[0].fisico").value(3))
                .andExpect(jsonPath("$.lotesVencidos.totalElements").value(1));
    }

    @Test
    void autenticacaoPermissoesRevogacaoEUltimoAdminSaoLocais() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var vendedorEmail = UUID.randomUUID() + "@example.invalid";
        var vendedor = id(enviar(a, post(API + "/usuarios"), """
                {"nome":"Vendedor sintético","email":"%s","senha":"%s","perfil":"VENDEDOR"}
                """.formatted(vendedorEmail, SENHA)).andExpect(status().isCreated()));
        var sessaoVendedor = auth.login(new UsuariosDto.Login(vendedorEmail, SENHA));
        var v = new Conta(a.empresa(), vendedor, vendedorEmail, sessaoVendedor);

        enviar(a, get(API + "/usuarios")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        enviar(b, get(API + "/usuarios")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(b.usuario().toString()));
        enviar(v, get(API + "/usuarios")).andExpect(status().isForbidden());
        var db = criarDados(b, 3, 25);
        enviar(v, get(API + "/produtos/{id}", db.produto())).andExpect(status().isNotFound());
        enviar(v, post(API + "/estoque/entradas").header("Idempotency-Key", UUID.randomUUID().toString()), entrada(db.produto(), 1, null, "LOTE")).andExpect(status().isForbidden());

        var da = criarDados(a, 6, 12);
        var vendaAdmin = id(enviar(a, post(API + "/vendas").header("Idempotency-Key", "v-admin"),
                venda(da.cliente(), da.produto(), 12)).andExpect(status().isCreated()));
        var vendaVendedor = id(enviar(v, post(API + "/vendas").header("Idempotency-Key", "v-vendedor"),
                venda(da.cliente(), da.produto(), 12)).andExpect(status().isCreated()));
        enviar(v, get(API + "/vendas")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(vendaVendedor.toString()));
        enviar(v, get(API + "/vendas/{id}", vendaAdmin)).andExpect(status().isForbidden());
        enviar(v, get(API + "/dashboard")).andExpect(jsonPath("$.indicadores.faturamento").value(12));
        enviar(a, get(API + "/dashboard")).andExpect(jsonPath("$.indicadores.faturamento").value(24));
        enviar(a, patch(API + "/usuarios/{id}", b.usuario()), "{\"ativo\":false}")
                .andExpect(status().isNotFound());
        enviar(a, patch(API + "/usuarios/{id}", a.usuario()), "{\"perfil\":\"VENDEDOR\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ULTIMO_ADMIN"));
        enviar(a, post(API + "/usuarios"), """
                {"nome":"Operador sintético","email":"%s","senha":"%s","perfil":"VENDEDOR"}
                """.formatted(b.email().toUpperCase(Locale.ROOT), SENHA))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_DUPLICADO"));

        var sidB = UUID.fromString(decoder.decode(b.sessao().token().accessToken()).getClaimAsString("sid"));
        assertThatThrownBy(() -> auth.autenticar(a.usuario(), sidB)).isInstanceOf(AutenticacaoException.class);
        var renovadaB = auth.refresh(b.sessao().refreshToken());
        auth.logoutAll(a.sessao().refreshToken());
        enviar(a, get(API + "/auth/me")).andExpect(status().isUnauthorized());
        enviar(v, get(API + "/auth/me")).andExpect(status().isOk());
        var bRenovada = new Conta(b.empresa(), b.usuario(), b.email(), renovadaB);
        enviar(bRenovada, get(API + "/auth/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(b.usuario().toString()));
        jdbc.update("update empresa set ativo = false where id = ?", b.empresa());
        enviar(bRenovada, get(API + "/auth/me")).andExpect(status().isUnauthorized());
        assertThatThrownBy(() -> auth.refresh(renovadaB.refreshToken())).isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> auth.login(new UsuariosDto.Login(b.email(), SENHA)))
                .isInstanceOf(AutenticacaoException.class);
        enviar(v, get(API + "/auth/me")).andExpect(status().isOk());
    }

    @Test
    void postgresRecusaVinculosEAuditoriaEntreEmpresas() {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var fa = new PostgresFixtures(jdbc, a.empresa(), a.usuario());
        var fb = new PostgresFixtures(jdbc, b.empresa(), b.usuario());
        var ca = fa.cliente();
        var cb = fb.cliente();
        var pa = fa.produto("MESMO-SKU");
        var pb = fb.produto("MESMO-SKU");
        var la = fa.lote(pa, "LOTE", BigDecimal.ONE, 2);
        var lb = fb.lote(pb, "LOTE", BigDecimal.ONE, 2);
        var va = fa.venda(ca, "chave");
        var vb = fb.venda(cb, "chave");
        var ib = fb.item(vb, lb, pb, 1, BigDecimal.TEN, BigDecimal.ONE);
        fb.pagamento(vb, "chave");

        fk(() -> fa.lote(pb, "OUTRO", BigDecimal.ONE, 2));
        fk(() -> fa.venda(cb, "outro"));
        fk(() -> fa.item(va, lb, pb, 1, BigDecimal.TEN, BigDecimal.ONE));
        fk(() -> fa.item(vb, la, pa, 1, BigDecimal.TEN, BigDecimal.ONE));
        fk(() -> fa.pagamento(vb, "chave"));
        fk(() -> fa.movimento(lb, null, 1, "ENTRADA", null));
        fk(() -> fa.movimento(la, ib, -1, "SAIDA", null));
        fk(() -> jdbc.update("update cliente set updated_by = ? where id = ?", b.usuario(), ca));
        fk(() -> jdbc.update("update sessao set usuario_id = ? where empresa_id = ?", b.usuario(), a.empresa()));

        // A sessão de B só tem a geração 0, já ocupada pela chave uk_refresh_geracao.
        auth.refresh(a.sessao().refreshToken());
        fk(() -> jdbc.update("update refresh_token set sessao_id = (select id from sessao where empresa_id = ?) "
                + "where empresa_id = ? and geracao = 1", b.empresa(), a.empresa()));
        assertThatThrownBy(() -> fa.produto("MESMO-SKU")).isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().extracting(error -> ((SQLException) error).getSQLState()).isEqualTo("23505");
        assertThatThrownBy(() -> jdbc.update("update usuario set email = ? where id = ?", b.email(), a.usuario()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().extracting(error -> ((SQLException) error).getSQLState()).isEqualTo("23505");
    }

    @Test
    void recuperaOperacoesComSnapshotsEProtegeResultadoPorEmpresaEOperador() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var outroAdmin = criarConta(a.empresa(), Perfil.ADMIN);
        var da = criarDados(a, 7, 12);
        var venda = venda(da.cliente(), da.produto(), 12);
        var refVenda = id(preparar(a, "venda", "{\"tipo\":\"VENDA\",\"dados\":" + venda + "}"));
        enviar(a, get(API + "/operacoes").param("chave", "venda"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(refVenda.toString()));
        enviar(a, get(API + "/operacoes/{id}", refVenda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").isEmpty())
                .andExpect(jsonPath("$.intencao.dados.itens[0].precoEsperado").value(12));
        for (var conta : List.of(b, outroAdmin)) {
            enviar(conta, get(API + "/operacoes/{id}", refVenda)).andExpect(status().isNotFound());
            enviar(conta, get(API + "/operacoes").param("chave", "venda"))
                    .andExpect(jsonPath("$.totalElements").value(0));
        }

        var vendaOriginal = negocio(a, "/vendas", "venda", venda).andExpect(status().isCreated());
        var vendaId = id(vendaOriginal);
        var original = corpo(vendaOriginal);
        String rota = "/vendas/" + vendaId;
        var recebimento = negocio(a, rota + "/pagamentos", "recebimento", PAGAMENTO).andExpect(status().isCreated());
        UUID pagamento = id(recebimento);
        var originalPagamento = corpo(recebimento);
        enviar(a, patch(API + "/usuarios/{id}", a.usuario()), "{\"nome\":\"Nome sintético atualizado\"}")
                .andExpect(status().isOk());
        String estorno = rota + "/pagamentos/" + pagamento + "/estorno";
        negocio(a, estorno, "estorno", MOTIVO).andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioNomeNoEvento").value("ADMIN sintético"))
                .andExpect(jsonPath("$.estornadoPorNomeNoEvento").value("Nome sintético atualizado"));
        var cancelamento = negocio(a, rota + "/cancelamento", "cancelamento", MOTIVO).andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioNomeNoEvento").value("ADMIN sintético"))
                .andExpect(jsonPath("$.canceladaPorNomeNoEvento").value("Nome sintético atualizado"));
        assertThat(corpo(negocio(a, rota + "/cancelamento", "cancelamento", MOTIVO).andExpect(status().isOk())))
                .isEqualTo(corpo(cancelamento));
        negocio(a, estorno, "estorno", "{\"motivo\":\"Outro motivo\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHAVE_REUTILIZADA"));
        assertThat(corpo(negocio(a, rota + "/pagamentos", "recebimento", PAGAMENTO).andExpect(status().isOk())))
                .isEqualTo(originalPagamento);

        enviar(a, patch(API + "/produtos/{id}", da.produto()), "{\"precoVenda\":13}")
                .andExpect(status().isOk());
        assertThat(corpo(negocio(a, "/vendas", "venda", venda).andExpect(status().isOk()))).isEqualTo(original);
        enviar(a, get(API + "/operacoes/{id}", refVenda)).andExpect(status().isOk())
                .andExpect(jsonPath("$.operacao.concluidaEm").isNotEmpty())
                .andExpect(jsonPath("$.resultado.status").value("CONFIRMADA"));
        for (String chave : List.of("recebimento", "estorno", "cancelamento")) {
            var lista = corpo(enviar(a, get(API + "/operacoes").param("chave", chave)).andExpect(status().isOk()));
            var id = lista.path("content").get(0).path("id").asString();
            enviar(a, get(API + "/operacoes/{id}", id)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.resultado.id").isNotEmpty());
        }
        assertThat(saldo(a, da)).isEqualTo(7);
        assertThat(total(a, "mov_estoque")).isEqualTo(3);
    }

    @Test
    void chaveLegadaMantemPrecoHistoricoEDivergenciaNaoSeApropriaDaChave() throws Exception {
        var a = criarEmpresa();
        var dados = criarDados(a, 4, 12);
        var op = new Operador(a.usuario(), a.empresa(), Perfil.ADMIN);
        var pedido = new VendaDto.Criar(dados.cliente(), Canal.VENDA_DIRETA,
                List.of(new VendaDto.Item(dados.produto(), 1, new BigDecimal("12.00"))), null);
        var original = vendas.criar(op, "legado", pedido).valor();
        String hashLegado = Idempotencia.resumo(dados.cliente() + "|VENDA_DIRETA|" + dados.produto() + ":1:catalogo");
        jdbc.update("update venda set payload_hash = ?, usuario_nome_no_evento = null where empresa_id = ? and id = ?",
                hashLegado, a.empresa(), original.id());
        enviar(a, patch(API + "/produtos/{id}", dados.produto()), "{\"precoVenda\":13}").andExpect(status().isOk());
        negocio(a, "/vendas", "legado", venda(dados.cliente(), dados.produto(), 13))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHAVE_REUTILIZADA"));
        negocio(a, "/vendas", "legado", venda(dados.cliente(), dados.produto(), 12)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(original.id().toString()))
                .andExpect(jsonPath("$.usuarioNomeNoEvento").isEmpty())
                .andExpect(jsonPath("$.itens[0].valorUnitario").value(12));
        assertThat(saldo(a, dados)).isEqualTo(3);
        assertThat(total(a, "venda")).isEqualTo(1);
    }

    @Test
    void divergenciaECommitRejeitadoPreservamIntencaoSemEfeitosComerciais() throws Exception {
        var a = criarEmpresa();
        var dados = criarDados(a, 6, 12);
        String antiga = venda(dados.cliente(), dados.produto(), 12);
        var antigaId = id(preparar(a, "antiga", "{\"tipo\":\"VENDA\",\"dados\":" + antiga + "}"));
        enviar(a, patch(API + "/produtos/{id}", dados.produto()), "{\"precoVenda\":13}").andExpect(status().isOk());
        negocio(a, "/vendas", "antiga", antiga).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRECO_DIVERGENTE"));
        enviar(a, get(API + "/operacoes/{id}", antigaId)).andExpect(jsonPath("$.resultado").isEmpty());

        String nova = venda(dados.cliente(), dados.produto(), 13).replace("}]}", """
                }],"pagamentoInicial":{"forma":"PIX","valor":13}}
                """);
        var novaId = id(preparar(a, "nova", "{\"tipo\":\"VENDA\",\"dados\":" + nova + "}"));
        jdbc.execute("alter table operacao_comercial add constraint ck_it_falha_conclusao "
                + "check (empresa_id <> '" + a.empresa() + "' or concluida_em is null) not valid");
        try {
            negocio(a, "/vendas", "nova", nova).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFLITO"));
        } finally {
            jdbc.execute("alter table operacao_comercial drop constraint ck_it_falha_conclusao");
        }
        assertThat(total(a, "venda")).isZero();
        assertThat(total(a, "pagamento")).isZero();
        assertThat(total(a, "mov_estoque")).isEqualTo(1);
        assertThat(saldo(a, dados)).isEqualTo(6);
        enviar(a, get(API + "/operacoes/{id}", novaId)).andExpect(jsonPath("$.resultado").isEmpty());
        negocio(a, "/vendas", "nova", nova).andExpect(status().isCreated());
        assertThat(total(a, "venda")).isEqualTo(1);
        assertThat(total(a, "pagamento")).isEqualTo(1);
        assertThat(saldo(a, dados)).isEqualTo(5);
    }

    @Test
    void repeticaoConcorrenteDePerdaConcluiUmMovimentoEEstoqueCompartilhaEscopo() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var da = criarDados(a, 7, 12);
        var db = criarDados(b, 7, 12);
        var lote = da.lote();
        String perda = """
                {"loteId":"%s","deltaQuantidade":-2,"motivo":"Perda sintética","tipo":"PERDA"}
                """.formatted(lote);
        var workers = Executors.newFixedThreadPool(2);
        try (var controle = DriverManager.getConnection(postgresUrl(), postgresUsername(), postgresPassword())) {
            controle.setAutoCommit(false);
            try (var stmt = controle.prepareStatement("select id from usuario where empresa_id = ? and id = ? for update")) {
                stmt.setObject(1, a.empresa());
                stmt.setObject(2, a.usuario());
                stmt.executeQuery().close();
            }
            int bloqueador;
            try (var stmt = controle.createStatement(); var pid = stmt.executeQuery("select pg_backend_pid()")) {
                pid.next();
                bloqueador = pid.getInt(1);
            }
            var primeira = workers.submit(() -> negocio(a, "/estoque/ajustes", "perda", perda).andReturn().getResponse());
            var segunda = workers.submit(() -> negocio(a, "/estoque/ajustes", "perda", perda).andReturn().getResponse());
            String bloqueados = """
                    with recursive espera(pid) as (
                        select cast(? as integer)
                        union
                        select a.pid from pg_stat_activity a
                        join espera e on e.pid = any(pg_blocking_pids(a.pid))
                        where a.datname = current_database()
                    )
                    select count(*) - 1 from espera
                    """;
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (jdbc.queryForObject(bloqueados, Integer.class, bloqueador) < 2 && System.nanoTime() < limite) {
                Thread.sleep(25);
            }
            assertThat(jdbc.queryForObject(bloqueados, Integer.class, bloqueador)).isGreaterThanOrEqualTo(2);
            controle.commit();
            var r1 = primeira.get(10, TimeUnit.SECONDS);
            var r2 = segunda.get(10, TimeUnit.SECONDS);
            assertThat(List.of(r1.getStatus(), r2.getStatus())).containsExactlyInAnyOrder(201, 200);
            assertThat(json.readTree(r1.getContentAsString())).isEqualTo(json.readTree(r2.getContentAsString()));
        } finally {
            workers.shutdownNow();
            assertThat(workers.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
        negocio(a, "/estoque/entradas", "perda", entrada(da.produto(), 1, null, "OUTRO"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHAVE_REUTILIZADA"));
        negocio(b, "/estoque/ajustes", "perda", perda.replace(lote.toString(), db.lote().toString()))
                .andExpect(status().isCreated());
        negocio(a, "/estoque/ajustes", "outro", perda).andExpect(status().isCreated());
        var replay = negocio(a, "/estoque/ajustes", "perda", perda).andExpect(status().isOk())
                .andExpect(jsonPath("$.loteAposOperacao.saldoAtual").value(5));
        assertThat(corpo(replay).path("movimento").path("id").asString()).isNotBlank();
        assertThat(saldo(a, da)).isEqualTo(3);
        assertThat(saldo(b, db)).isEqualTo(5);
        assertThat(total(a, "mov_estoque")).isEqualTo(3);
    }

    @Test
    void bloco05b2aCanaisAceitosNoCadastroEFiltradosNaConsulta() throws Exception {
        var conta = criarEmpresa();
        var dados = criarDados(conta, 20, 12);
        var canais = List.of("VENDA_DIRETA", "PORTA_A_PORTA", "LOJA_FISICA", "WHATSAPP", "REDES_SOCIAIS",
                "LOJA_VIRTUAL", "MARKETPLACE", "TELEFONE", "OUTROS");
        for (String canal : canais) {
            String pedido = venda(dados.cliente(), dados.produto(), 12).replace("VENDA_DIRETA", canal);
            var criada = negocio(conta, "/vendas", "venda-" + canal, pedido)
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.canal").value(canal));
            UUID id = id(criada);
            enviar(conta, get(API + "/vendas").param("canal", canal))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                    .andExpect(jsonPath("$.content[0].canal").value(canal));
        }
        String invalida = venda(dados.cliente(), dados.produto(), 12).replace("VENDA_DIRETA", "INVALIDO");
        negocio(conta, "/vendas", "venda-invalida", invalida).andExpect(status().isBadRequest());
        enviar(conta, get(API + "/vendas").param("canal", "INVALIDO")).andExpect(status().isBadRequest());
        assertThat(total(conta, "venda")).isEqualTo(9);
    }

    @Test
    void bloco05b2aCadastroSemEstoquePreservaContratoEPermissao() throws Exception {
        var a = criarEmpresa();
        String produto = """
                {"sku":"SEM-ESTOQUE","nome":"Produto sintético","precoVenda":12,"perecivel":true}
                """;
        var vendedor = criarConta(a.empresa(), Perfil.VENDEDOR);
        enviar(vendedor, post(API + "/produtos"), produto).andExpect(status().isForbidden());
        enviar(a, post(API + "/produtos"), produto).andExpect(status().isCreated());
        assertThat(total(a, "produto")).isEqualTo(1);
        assertThat(total(a, "lote")).isZero();
        assertThat(total(a, "mov_estoque")).isZero();
    }

    @Test
    void bloco05b2aCadastroComEstoqueReverteFalhasERecuperaMesmaChave() throws Exception {
        var conta = criarEmpresa();
        String cadastro = """
                {"sku":"INICIAL","nome":"Produto sintético","precoVenda":12,"perecivel":true,
                 "estoqueInicial":%s}
                """;
        String valido = cadastro.formatted("""
                {"quantidade":2147483647,"custoUnitario":99999999999999999.99,
                 "fabricacao":"2026-12-01","validade":"2027-01-01"}
                """);
        String chave = "cadastro-inicial";
        enviar(conta, post(API + "/produtos"), valido).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHAVE_INVALIDA"));
        negocio(conta, "/produtos", chave, cadastro.formatted("{\"quantidade\":1,\"custoUnitario\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDADE_OBRIGATORIA"));
        negocio(conta, "/produtos", chave, valido.replace("2026-12-01", "2027-12-01"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DATAS_INVALIDAS"));
        assertThat(total(conta, "produto")).isZero();
        assertThat(total(conta, "lote")).isZero();
        assertThat(total(conta, "mov_estoque")).isZero();

        UUID produto = id(negocio(conta, "/produtos", chave, valido).andExpect(status().isCreated()));
        assertThat(id(negocio(conta, "/produtos", chave, valido).andExpect(status().isOk()))).isEqualTo(produto);
        negocio(conta, "/produtos", chave, valido.replace("2147483647", "2"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHAVE_REUTILIZADA"));
        enviar(conta, patch(API + "/produtos/{id}", produto), "{\"sku\":\"EDITADO\"}").andExpect(status().isOk());
        negocio(conta, "/produtos", chave, valido).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(produto.toString())).andExpect(jsonPath("$.sku").value("EDITADO"));
        assertThat(total(conta, "produto")).isEqualTo(1);
        assertThat(total(conta, "lote")).isEqualTo(1);
        assertThat(total(conta, "mov_estoque")).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select count(*) from produto p join lote l on l.produto_id = p.id
                join mov_estoque m on m.lote_id = l.id
                where p.id = ? and p.empresa_id = ? and l.empresa_id = p.empresa_id and m.empresa_id = p.empresa_id
                    and p.created_by = ? and l.created_by = p.created_by and m.created_by = p.created_by
                    and m.usuario_id = p.created_by and m.usuario_nome_no_evento = 'ADMIN sintético'
                    and l.codigo = ? and l.custo_unitario = 99999999999999999.99 and l.saldo_atual = 2147483647
                    and l.fabricacao = date '2026-12-01' and l.validade = date '2027-01-01'
                    and m.tipo = 'ENTRADA' and m.delta_quantidade = l.saldo_atual
                """, Integer.class, produto, conta.empresa(), conta.usuario(), "INICIAL-" + produto)).isEqualTo(1);
    }

    @Test
    void bloco05b2aCadastroConcorrenteEChavesIsoladasPorEmpresaEOperador() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var segundoAdmin = criarConta(a.empresa(), Perfil.ADMIN);
        String chave = "chave-compartilhada";
        String cadastro = """
                {"sku":"MESMO-SKU","nome":"Produto sintético","precoVenda":12,"perecivel":false,
                 "estoqueInicial":{"quantidade":2,"custoUnitario":0,"codigoLote":" LOTE-INICIAL "}}
                """;
        var largada = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeira = executor.submit(() -> {
                assertThat(largada.await(10, TimeUnit.SECONDS)).isTrue();
                return negocio(a, "/produtos", chave, cadastro);
            });
            var segunda = executor.submit(() -> {
                assertThat(largada.await(10, TimeUnit.SECONDS)).isTrue();
                return negocio(a, "/produtos", chave, cadastro);
            });
            largada.countDown();
            var r1 = primeira.get(20, TimeUnit.SECONDS);
            var r2 = segunda.get(20, TimeUnit.SECONDS);
            assertThat(List.of(r1.andReturn().getResponse().getStatus(), r2.andReturn().getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 201);
            assertThat(id(r1)).isEqualTo(id(r2));
            UUID produtoA = id(r1);
            UUID produtoB = id(negocio(b, "/produtos", chave, cadastro).andExpect(status().isCreated()));
            assertThat(produtoB).isNotEqualTo(produtoA);
            enviar(b, get(API + "/produtos/{id}", produtoA)).andExpect(status().isNotFound());
            enviar(b, get(API + "/estoque/lotes").param("produto", produtoA.toString()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
            enviar(b, get(API + "/estoque/lotes").param("produto", produtoB.toString()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].codigo").value("LOTE-INICIAL"));
        }
        negocio(segundoAdmin, "/produtos", chave, cadastro.replace("MESMO-SKU", "SEGUNDO-SKU"))
                .andExpect(status().isCreated());
        for (String tabela : List.of("produto", "lote", "mov_estoque")) {
            assertThat(total(a, tabela)).isEqualTo(2);
            assertThat(total(b, tabela)).isEqualTo(1);
        }
    }

    @Test
    void bloco05b4aReconciliaIndicadoresContasEPagamentosComEstornos() throws Exception {
        var admin = criarEmpresa();
        var dados = criarDados(admin, 5, 12);
        String pedido = venda(dados.cliente(), dados.produto(), 12);
        String parcial = "/vendas/" + id(negocio(admin, "/vendas", "parcial", pedido).andExpect(status().isCreated()));
        String paga = "/vendas/" + id(negocio(admin, "/vendas", "paga", pedido).andExpect(status().isCreated()));
        String cancelada = "/vendas/" + id(negocio(admin, "/vendas", "cancelada", pedido)
                .andExpect(status().isCreated()));
        var anonima = negocio(admin, "/vendas", "anonima", """
                {"canal":"VENDA_DIRETA","itens":[{"produtoId":"%s","quantidade":1,"precoEsperado":12}],
                 "pagamentoInicial":{"forma":"PIX","valor":12}}
                """.formatted(dados.produto()))
                .andExpect(status().isCreated());
        UUID anonimaId = id(anonima);
        String pagamentoInicial = corpo(anonima).at("/financeiro/pagamentos/0/id").asText();
        negocio(admin, "/vendas/" + anonimaId + "/pagamentos/" + pagamentoInicial + "/estorno",
                "estornar-anonima", MOTIVO).andExpect(status().isOk());
        negocio(admin, cancelada + "/cancelamento", "cancelar", MOTIVO).andExpect(status().isOk());

        var inicio = Instant.parse("2026-05-10T03:00:00Z");
        var fim = Instant.parse("2026-05-11T03:00:00Z");
        recebimentoEm(admin, parcial, "2.01", inicio);
        recebimentoEm(admin, parcial, "1.01", inicio.minusSeconds(1));
        var estornado = recebimentoEm(admin, parcial, "3.33", fim.minusSeconds(1));
        negocio(admin, parcial + "/pagamentos/" + estornado + "/estorno", "estornar-parcial", MOTIVO)
                .andExpect(status().isOk());
        recebimentoEm(admin, paga, "12.00", fim);

        enviar(admin, get(API + "/dashboard").param("inicio", "2026-05-10").param("fim", "2026-05-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.recebimentos").value(2.01))
                .andExpect(jsonPath("$.indicadores.saldoAReceber").value(20.98));

        var pagina = enviar(admin, get(CONTAS_A_RECEBER).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].vendaId").value(anonimaId.toString()));
        assertThat(corpo(pagina).at("/content/0/clienteId").asText(null)).isNull();
        assertThat(corpo(pagina).at("/content/0/clienteNome").asText(null)).isNull();
        enviar(admin, get(CONTAS_A_RECEBER).param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].statusFinanceiro").value("PARCIAL"));
        var filtrada = enviar(admin, get(CONTAS_A_RECEBER).param("cliente", dados.cliente().toString())
                .param("statusFinanceiro", "PARCIAL").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].clienteId").value(dados.cliente().toString()))
                .andExpect(jsonPath("$.content[0].clienteNome").value("Cliente sintético"))
                .andExpect(jsonPath("$.content[0].valorTotal").value(12))
                .andExpect(jsonPath("$.content[0].totalPago").value(3.02))
                .andExpect(jsonPath("$.content[0].saldoAReceber").value(8.98));
        var conta = corpo(filtrada).path("content").get(0);
        assertThat(conta.path("vendaId").asText()).isEqualTo(parcial.substring("/vendas/".length()));
        var detalhe = enviar(admin, get(API + parcial)).andExpect(status().isOk())
                .andExpect(jsonPath("$.financeiro.saldoAReceber").value(8.98));
        assertThat(conta.path("dataVenda")).isEqualTo(corpo(detalhe).path("dataVenda"));
        enviar(admin, get(CONTAS_A_RECEBER).param("statusFinanceiro", "PENDENTE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vendaId").value(anonimaId.toString()))
                .andExpect(jsonPath("$.content[0].totalPago").value(0))
                .andExpect(jsonPath("$.content[0].saldoAReceber").value(12));
        negocio(admin, parcial + "/pagamentos", "quitar-parcial", "{\"forma\":\"PIX\",\"valor\":8.98}")
                .andExpect(status().isCreated());
        enviar(admin, get(CONTAS_A_RECEBER).param("cliente", dados.cliente().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void bloco05b4aAplicaPermissoesEFiltrosDentroDaEmpresa() throws Exception {
        var a = criarEmpresa();
        var b = criarEmpresa();
        var vendedor = criarConta(a.empresa(), Perfil.VENDEDOR);
        var da = criarDados(a, 3, 12);
        var db = criarDados(b, 2, 25);
        String pedidoA = venda(da.cliente(), da.produto(), 12);
        negocio(a, "/vendas", "administrador", pedidoA).andExpect(status().isCreated());
        var propria = id(negocio(vendedor, "/vendas", "vendedor", pedidoA).andExpect(status().isCreated()));
        var externa = id(negocio(b, "/vendas", "externa", venda(db.cliente(), db.produto(), 25))
                .andExpect(status().isCreated()));
        mvc.perform(get(CONTAS_A_RECEBER)).andExpect(status().isUnauthorized());
        enviar(a, get(CONTAS_A_RECEBER).param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        enviar(vendedor, get(CONTAS_A_RECEBER).header("X-Empresa-Id", b.empresa()).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vendaId").value(propria.toString()));
        enviar(b, get(CONTAS_A_RECEBER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vendaId").value(externa.toString()));
        enviar(a, get(CONTAS_A_RECEBER).param("cliente", db.cliente().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        enviar(vendedor, get(API + "/dashboard")).andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.saldoAReceber").value(12));
        enviar(a, get(CONTAS_A_RECEBER).param("size", "101")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAGINACAO_INVALIDA"));
        enviar(a, get(CONTAS_A_RECEBER).param("statusFinanceiro", "PAGO")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("STATUS_FINANCEIRO_INVALIDO"));
    }

    private UUID recebimentoEm(Conta conta, String venda, String valor, Instant instante) throws Exception {
        String corpo = "{\"forma\":\"PIX\",\"valor\":" + valor + "}";
        var pagamento = id(negocio(conta, venda + "/pagamentos", "pagamento-" + valor, corpo)
                .andExpect(status().isCreated()));
        jdbc.update("update pagamento set recebido_em = ? where empresa_id = ? and id = ?",
                Timestamp.from(instante), conta.empresa(), pagamento);
        return pagamento;
    }

    private ResultActions preparar(Conta a, String chave, String corpo) throws Exception {
        return negocio(a, "/operacoes", chave, corpo).andExpect(status().isOk());
    }

    private ResultActions negocio(Conta a, String rota, String chave, String corpo) throws Exception {
        return enviar(a, post(API + rota).header("Idempotency-Key", chave), corpo);
    }

    private JsonNode corpo(ResultActions resposta) throws Exception {
        return json.readTree(resposta.andReturn().getResponse().getContentAsString());
    }

    private int saldo(Conta a, Dados dados) {
        return jdbc.queryForObject("select saldo_atual from lote where empresa_id = ? and id = ?", Integer.class,
                a.empresa(), dados.lote());
    }

    private int total(Conta a, String tabela) {
        return jdbc.queryForObject("select count(*) from " + tabela + " where empresa_id = ?", Integer.class,
                a.empresa());
    }

    private static void fk(Runnable operacao) {
        assertThatThrownBy(operacao::run).isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().extracting(error -> ((SQLException) error).getSQLState()).isEqualTo("23503");
    }

    private Conta criarEmpresa() {
        var empresa = empresas.saveAndFlush(new Empresa("Empresa sintética"));
        empresasCriadas.add(empresa.getId());
        PostgresFixtures.cobrirEmpresa(jdbc, empresa.getId());
        return criarConta(empresa.getId(), Perfil.ADMIN);
    }

    private Conta criarConta(UUID empresa, Perfil perfil) {
        var usuario = usuarios.saveAndFlush(new Usuario(empresa, "ADMIN sintético",
                UUID.randomUUID() + "@example.invalid", encoder.encode(SENHA), perfil, null));
        return new Conta(empresa, usuario.getId(), usuario.getEmail(),
                auth.login(new UsuariosDto.Login(usuario.getEmail(), SENHA)));
    }

    private Dados criarDados(Conta conta, int quantidade, int preco) throws Exception {
        var cliente = id(enviar(conta, post(API + "/clientes"), "{\"nome\":\"Cliente sintético\",\"tipo\":\"OUTRO\"}")
                .andExpect(status().isCreated()));
        var produto = id(enviar(conta, post(API + "/produtos"), """
                {"sku":"MESMO-SKU","nome":"Produto sintético","precoVenda":%d,"perecivel":false}
                """.formatted(preco)).andExpect(status().isCreated()));
        var validade = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(2);
        var entrada = enviar(conta, post(API + "/estoque/entradas").header("Idempotency-Key", UUID.randomUUID().toString()),
                entrada(produto, quantidade, validade, "LOTE")).andExpect(status().isCreated());
        var lote = UUID.fromString(json.readTree(entrada.andReturn().getResponse().getContentAsString())
                .path("loteAposOperacao").path("id").asString());
        return new Dados(cliente, produto, lote);
    }

    private static String entrada(UUID produto, int quantidade, LocalDate validade, String codigo) {
        return """
                {"produtoId":"%s","quantidade":%d,"codigoLote":"%s","custoUnitario":1,"validade":%s}
                """.formatted(produto, quantidade, codigo, validade == null ? "null" : "\"" + validade + "\"");
    }

    private static String venda(UUID cliente, UUID produto, int preco) {
        return """
                {"clienteId":"%s","canal":"VENDA_DIRETA","itens":[{"produtoId":"%s","quantidade":1,"precoEsperado":%d}]}
                """.formatted(cliente, produto, preco);
    }

    private ResultActions enviar(Conta conta, MockHttpServletRequestBuilder requisicao) throws Exception {
        return mvc.perform(requisicao.header("Authorization", "Bearer " + conta.sessao().token().accessToken()));
    }

    private ResultActions enviar(Conta conta, MockHttpServletRequestBuilder requisicao, String corpo)
            throws Exception {
        return enviar(conta, requisicao.contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private UUID id(ResultActions resposta) throws Exception {
        return UUID.fromString(json.readTree(resposta.andReturn().getResponse().getContentAsString())
                .path("id").asText());
    }

    private record Conta(UUID empresa, UUID usuario, String email, SessaoEmitida sessao) {
    }

    private record Dados(UUID cliente, UUID produto, UUID lote) {
    }
}
