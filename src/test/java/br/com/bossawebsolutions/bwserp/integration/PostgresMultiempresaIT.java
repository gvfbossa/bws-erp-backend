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
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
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
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class PostgresMultiempresaIT extends PostgresIntegrationTestSupport {

    private static final String API = "/api/v1";
    private static final String SENHA = "senha-multiempresa-sintetica";
    private static final String MOTIVO = "{\"motivo\":\"Correção sintética\"}";
    private static final String PAGAMENTO = "{\"forma\":\"PIX\",\"valor\":2}";

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AuthService auth;
    private final JwtDecoder decoder;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final MockMvc mvc;
    private final JsonMapper json;
    private final List<UUID> empresasCriadas = new ArrayList<>();

    @Autowired
    PostgresMultiempresaIT(EmpresaRepository empresas, UsuarioRepository usuarios, PasswordEncoder encoder,
            AuthService auth, JwtDecoder decoder, JdbcTemplate jdbc, TransactionTemplate tx, MockMvc mvc,
            JsonMapper json) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.auth = auth;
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
                for (String tabela : List.of("refresh_token", "sessao", "mov_estoque", "pagamento",
                        "item_venda", "venda", "lote", "produto", "cliente", "usuario")) {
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
        enviar(a, post(API + "/estoque/entradas"), entrada(db.produto(), 10, null, "LOTE"))
                .andExpect(status().isNotFound());
        enviar(a, post(API + "/estoque/ajustes"), """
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
        var va = id(enviar(a, post(API + "/vendas").header("Idempotency-Key", chave), venda(da.cliente(), da.produto()))
                .andExpect(status().isCreated()));
        var vb = id(enviar(b, post(API + "/vendas").header("Idempotency-Key", chave), venda(db.cliente(), db.produto()))
                .andExpect(status().isCreated()));
        assertThat(va).isNotEqualTo(vb);
        enviar(a, post(API + "/vendas").header("Idempotency-Key", chave), venda(da.cliente(), da.produto()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(va.toString()));
        enviar(a, post(API + "/vendas").header("Idempotency-Key", "cliente-externo"),
                venda(db.cliente(), da.produto())).andExpect(status().isNotFound());
        enviar(a, post(API + "/vendas").header("Idempotency-Key", "produto-externo"),
                venda(da.cliente(), db.produto())).andExpect(status().isNotFound());

        var ontem = LocalDate.now(ZoneId.of("America/Sao_Paulo")).minusDays(1);
        var outroLote = entrada(db.produto(), 1, ontem, "LOTE-VENCIDO");
        enviar(b, post(API + "/estoque/entradas"), outroLote).andExpect(status().isCreated());

        String rotaA = API + "/vendas/" + va;
        String rotaB = API + "/vendas/" + vb;
        enviar(a, post(rotaA + "/pagamentos").header("Idempotency-Key", "pagamento-compartilhado"), PAGAMENTO)
                .andExpect(status().isCreated());
        var pb = id(enviar(b, post(rotaB + "/pagamentos").header("Idempotency-Key", "pagamento-compartilhado"), PAGAMENTO)
                .andExpect(status().isCreated()));
        enviar(a, get(rotaB)).andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/pagamentos").header("Idempotency-Key", "pagamento-externo"), PAGAMENTO)
                .andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/cancelamento"), MOTIVO).andExpect(status().isNotFound());
        enviar(a, post(rotaB + "/pagamentos/" + pb + "/estorno"), MOTIVO).andExpect(status().isNotFound());
        enviar(a, post(rotaA + "/pagamentos/" + pb + "/estorno"), MOTIVO).andExpect(status().isNotFound());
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
        enviar(v, post(API + "/estoque/entradas"), entrada(db.produto(), 1, null, "LOTE")).andExpect(status().isForbidden());

        var da = criarDados(a, 6, 12);
        var vendaAdmin = id(enviar(a, post(API + "/vendas").header("Idempotency-Key", "v-admin"),
                venda(da.cliente(), da.produto())).andExpect(status().isCreated()));
        var vendaVendedor = id(enviar(v, post(API + "/vendas").header("Idempotency-Key", "v-vendedor"),
                venda(da.cliente(), da.produto())).andExpect(status().isCreated()));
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

    private static void fk(Runnable operacao) {
        assertThatThrownBy(operacao::run).isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().extracting(error -> ((SQLException) error).getSQLState()).isEqualTo("23503");
    }

    private Conta criarEmpresa() {
        var empresa = empresas.saveAndFlush(new Empresa("Empresa sintética"));
        empresasCriadas.add(empresa.getId());
        var usuario = usuarios.saveAndFlush(new Usuario(empresa.getId(), "ADMIN sintético",
                UUID.randomUUID() + "@example.invalid", encoder.encode(SENHA), Perfil.ADMIN, null));
        return new Conta(empresa.getId(), usuario.getId(), usuario.getEmail(),
                auth.login(new UsuariosDto.Login(usuario.getEmail(), SENHA)));
    }

    private Dados criarDados(Conta conta, int quantidade, int preco) throws Exception {
        var cliente = id(enviar(conta, post(API + "/clientes"), "{\"nome\":\"Cliente sintético\",\"tipo\":\"OUTRO\"}")
                .andExpect(status().isCreated()));
        var produto = id(enviar(conta, post(API + "/produtos"), """
                {"sku":"MESMO-SKU","nome":"Produto sintético","precoVenda":%d,"perecivel":false}
                """.formatted(preco)).andExpect(status().isCreated()));
        var validade = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(2);
        var lote = id(enviar(conta, post(API + "/estoque/entradas"), entrada(produto, quantidade, validade, "LOTE"))
                .andExpect(status().isCreated()));
        return new Dados(cliente, produto, lote);
    }

    private static String entrada(UUID produto, int quantidade, LocalDate validade, String codigo) {
        return """
                {"produtoId":"%s","quantidade":%d,"codigoLote":"%s","custoUnitario":1,"validade":%s}
                """.formatted(produto, quantidade, codigo, validade == null ? "null" : "\"" + validade + "\"");
    }

    private static String venda(UUID cliente, UUID produto) {
        return """
                {"clienteId":"%s","canal":"VENDA_DIRETA","itens":[{"produtoId":"%s","quantidade":1}]}
                """.formatted(cliente, produto);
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
