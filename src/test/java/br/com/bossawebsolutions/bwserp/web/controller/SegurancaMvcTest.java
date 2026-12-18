package br.com.bossawebsolutions.bwserp.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.com.bossawebsolutions.bwserp.application.dto.AcaoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.ArrependimentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.ContaAReceberDto;
import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstadoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.AuthCookieFilter;
import br.com.bossawebsolutions.bwserp.application.security.ContaPublicaLimiter;
import br.com.bossawebsolutions.bwserp.application.security.LoginLimiter;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ArrependimentoService;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.CadastroEmpresaService;
import br.com.bossawebsolutions.bwserp.application.service.DocumentosJuridicosService;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import br.com.bossawebsolutions.bwserp.application.service.DashboardService;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.MinhaContaService;
import br.com.bossawebsolutions.bwserp.application.service.OperacaoService;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import br.com.bossawebsolutions.bwserp.application.service.RecuperacaoSenhaService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.config.JsonConfig;
import br.com.bossawebsolutions.bwserp.config.OpenApiConfig;
import br.com.bossawebsolutions.bwserp.config.SegurancaConfig;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import br.com.bossawebsolutions.bwserp.web.exception.Erros;
import br.com.bossawebsolutions.bwserp.web.exception.ErrosSeguranca;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.configuration.SpringDocSecurityConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@WebMvcTest(controllers = { AuthController.class, UsuariosController.class, ProdutoController.class,
        ClienteController.class, EstoqueController.class, VendaController.class, DashboardController.class,
        FinanceiroController.class,
        OperacaoController.class, ContaPublicaController.class, AssinaturaController.class, PlataformaController.class,
        CobrancaController.class, ContratacaoController.class, DocumentosJuridicosController.class,
        StripeWebhookController.class, MinhaContaController.class, ArrependimentoController.class })
@Import({ AuthCookieFilter.class, SegurancaConfig.class, LoginLimiter.class, ContaPublicaLimiter.class, Erros.class,
        ErrosSeguranca.class, OpenApiConfig.class, JsonConfig.class })
@ImportAutoConfiguration({ SpringDocConfiguration.class, SpringDocWebMvcConfiguration.class,
        SpringDocSecurityConfiguration.class })
@EnableConfigurationProperties(SpringDocConfigProperties.class)
@TestPropertySource(properties = { "bwserp.jwt-secret=QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg=",
        "bwserp.cors-origins=http://localhost:4200" })
@MockitoBean(types = { UsuarioService.class, AuthService.class, ProdutoService.class, ClienteService.class,
        EstoqueService.class, VendaService.class, DashboardService.class, OperacaoService.class,
        CadastroEmpresaService.class, RecuperacaoSenhaService.class, PlataformaService.class, DocumentosJuridicosService.class,
        CheckoutService.class, WebhookStripeService.class, MinhaContaService.class, ArrependimentoService.class })
class SegurancaMvcTest {

    private final AuthCookieFilter cookies;
    private final MinhaContaService conta;

    private final JsonMapper json;

    private final MockMvc mvc;

    private final JwtEncoder encoder;

    private final UsuarioService usuarios;

    private final AuthService auth;

    private final ProdutoService produtos;

    private final ClienteService clientes;

    private final EstoqueService estoque;

    private final VendaService vendas;

    private final DashboardService dashboard;

    private final OperacaoService operacoes;

    private final CadastroEmpresaService cadastroPublico;

    private final RecuperacaoSenhaService recuperacaoSenha;
    private final CheckoutService cobrancaStripe;
    private final WebhookStripeService webhookStripe;
    private final ArrependimentoService arrependimento;

    @Autowired
    SegurancaMvcTest(JsonMapper json, MockMvc mvc, JwtEncoder encoder, UsuarioService usuarios, AuthService auth,
            ProdutoService produtos, ClienteService clientes, EstoqueService estoque, VendaService vendas,
            DashboardService dashboard, AuthCookieFilter cookies, MinhaContaService conta, OperacaoService operacoes,
            CadastroEmpresaService cadastroPublico, RecuperacaoSenhaService recuperacaoSenha,
            CheckoutService cobrancaStripe, WebhookStripeService webhookStripe, ArrependimentoService arrependimento) {
        this.cookies = cookies;
        this.conta = conta;
        this.json = json;
        this.mvc = mvc;
        this.encoder = encoder;
        this.usuarios = usuarios;
        this.auth = auth;
        this.produtos = produtos;
        this.clientes = clientes;
        this.estoque = estoque;
        this.vendas = vendas;
        this.dashboard = dashboard;
        this.operacoes = operacoes;
        this.cadastroPublico = cadastroPublico;
        this.recuperacaoSenha = recuperacaoSenha;
        this.cobrancaStripe = cobrancaStripe;
        this.webhookStripe = webhookStripe;
        this.arrependimento = arrependimento;
    }

    UUID id = UUID.randomUUID();

    String token(Perfil perfil, Instant expires) {
        var u = EntidadesFixture.usuario(Perfil.VENDEDOR);
        EntidadesFixture.identificar(u, id);
        u.atualizar(null, perfil, null, null);
        doReturn(u).when(auth).autenticar(eq(id), any());
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api")).subject(id.toString()).claim("sid", id.toString())
                .issuedAt(Instant.now().minusSeconds(20)).expiresAt(expires).build())).getTokenValue();
    }

    String token(Perfil perfil) {
        return token(perfil, Instant.now().plusSeconds(900));
    }

    @Test
    void minhaContaExigeBearerCompletoERejeitaCamposForaDoContrato() throws Exception {
        String rota = MinhaContaController.ROTA;
        mvc.perform(get(rota)).andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", "no-store"));
        String bearer = "Bearer " + token(Perfil.VENDEDOR);
        mvc.perform(get(rota).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        for (String campo : List.of("cpf", "email", "perfil", "titularContratacao", "empresaId")) {
            mvc.perform(patch(rota).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nome\":\"Sintético\",\"" + campo + "\":\"alterado\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
        }
        mvc.perform(get("/v3/api-docs").header("Authorization", "Bearer " + token(Perfil.ADMIN)))
                .andExpect(jsonPath("$.paths['" + rota + "'].get.responses['200'].headers['Cache-Control']").exists())
                .andExpect(jsonPath("$.components.schemas.EditarDadosPessoais.additionalProperties").value(false));
    }

    @Test
    void trocaSenhaExigeCsrfEBearerEEntregaNovosCookiesSomenteNoSucesso() throws Exception {
        var origem = "http://localhost:4200";
        var bearer = "Bearer " + token(Perfil.VENDEDOR);
        var refresh = new Cookie("__Host-bwserp-refresh", "a".repeat(43));
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf").header("Origin", origem).cookie(refresh))
                .andExpect(status().isOk()).andReturn().getResponse();
        var csrf = json.readTree(bootstrap.getContentAsString()).path("csrfToken").asString();
        var csrfCookie = bootstrap.getCookie("__Host-bwserp-csrf");
        var corpo = "{\"senhaAtual\":\"Senha1!sintetica\",\"novaSenha\":\"Senha2!sintetica\"}";

        mvc.perform(post(MinhaContaController.SENHA).header("Origin", origem).header("Authorization", bearer)
                .cookie(refresh, csrfCookie).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(post(MinhaContaController.SENHA).header("Origin", origem).header("X-CSRF-TOKEN", csrf)
                .cookie(refresh, csrfCookie).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(post(MinhaContaController.SENHA).header("Origin", origem).header("X-CSRF-TOKEN", csrf)
                .header("Authorization", bearer).cookie(refresh, csrfCookie).contentType(MediaType.APPLICATION_JSON)
                .content("{\"novaSenha\":\"Senha2!sintetica\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.senhaAtual").exists());

        when(conta.trocarSenha(any(), any(), any(), any())).thenReturn(loginSintetico());
        mvc.perform(post(MinhaContaController.SENHA).header("Origin", origem).header("X-CSRF-TOKEN", csrf)
                .header("Authorization", bearer).cookie(refresh, csrfCookie)
                .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk()).andExpect(header().exists("X-CSRF-TOKEN"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(cookie().httpOnly("__Host-bwserp-refresh", true))
                .andExpect(cookie().sameSite("__Host-bwserp-refresh", "Strict"))
                .andExpect(cookie().httpOnly("__Host-bwserp-csrf", true))
                .andExpect(jsonPath("$.accessToken").exists()).andExpect(jsonPath("$.refreshToken").doesNotExist());
        verify(conta).trocarSenha(any(), eq(id), eq(refresh.getValue()), any());
    }

    @Test
    void arrependimentoConfirmaProtocoloESeparaCobrancaDaPlataforma() throws Exception {
        String rota = ArrependimentoController.ROTA;
        UUID tentativa = UUID.randomUUID();
        UUID protocolo = UUID.randomUUID();
        Instant momento = Instant.parse("2026-01-02T03:04:05Z");
        var recibo = new ArrependimentoDto.Protocolo(protocolo, tentativa, momento, SituacaoArrependimento.RECEBIDA,
                null, null, null, null);
        String corpo = """
                {"tentativaId":"%s"}
                """.formatted(tentativa);
        when(arrependimento.solicitar(any(), eq(tentativa)))
                .thenReturn(new Resultado<>(recibo, false), new Resultado<>(recibo, true));
        when(arrependimento.consultarPropria(any(), eq(protocolo))).thenReturn(recibo);

        mvc.perform(post(rota).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(rota).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isForbidden());

        var admin = EntidadesFixture.identificar(EntidadesFixture.usuario(Perfil.ADMIN), id);
        doReturn(admin).when(auth).autenticarCobranca(id, id);
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api")).subject(id.toString())
                .claim("sid", id.toString()).claim("cobranca", true).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300)).build();
        String cobranca = "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(post(rota).header("Authorization", cobranca).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andExpect(header().string("Location", rota + "/" + protocolo))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(jsonPath("$.protocolo").value(protocolo.toString()))
                .andExpect(jsonPath("$.situacao").value("RECEBIDA")).andExpect(jsonPath("$.recebidaEm").value(momento.toString()))
                .andExpect(jsonPath("$.resultado").doesNotExist()).andExpect(jsonPath("$.referenciaReembolso").doesNotExist());
        mvc.perform(post(rota).header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.protocolo").value(protocolo.toString()));
        mvc.perform(post(rota).header("Authorization", cobranca).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ArrependimentoController.PROTOCOLO, protocolo).header("Authorization", cobranca))
                .andExpect(status().isOk());
        mvc.perform(post(ArrependimentoController.DETALHE_ADMINISTRATIVO + "/analise", protocolo)
                .header("Authorization", cobranca)).andExpect(status().isForbidden());

        var superAdmin = Usuario.permanente(id, "Plataforma sintética", "plataforma@example.invalid", "hash-sintetico");
        doReturn(superAdmin).when(auth).autenticar(eq(id), eq(id));
        var plataformaClaims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api"))
                .subject(id.toString()).claim("sid", id.toString()).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300)).build();
        String plataforma = "Bearer " + encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), plataformaClaims)).getTokenValue();
        mvc.perform(get(ArrependimentoController.PLATAFORMA).header("Authorization", plataforma))
                .andExpect(status().isOk());
        mvc.perform(get(ArrependimentoController.PROTOCOLO, protocolo).header("Authorization", plataforma))
                .andExpect(status().isForbidden());
    }

    @Test
    void plataformaECobrancaNaoRecebemAutoridadeComercial() throws Exception {
        var permanente = Usuario.permanente(id, "Plataforma sintética", "plataforma@example.invalid", "hash-sintetico");
        doReturn(permanente).when(auth).autenticar(eq(id), eq(id));
        var claims = JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api")).subject(id.toString())
                .claim("sid", id.toString()).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300));
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String plataforma = "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();

        mvc.perform(get("/api/v1/plataforma/indicadores").header("Authorization", plataforma))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(MinhaContaController.ROTA).header("Authorization", plataforma))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/produtos").header("Authorization", plataforma)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/financeiro/contas-a-receber").header("Authorization", plataforma))
                .andExpect(status().isForbidden());

        var admin = EntidadesFixture.identificar(EntidadesFixture.usuario(Perfil.ADMIN), id);
        doReturn(admin).when(auth).autenticarCobranca(id, id);
        String cobranca = "Bearer " + encoder.encode(
                JwtEncoderParameters.from(header, claims.claim("cobranca", true).build())).getTokenValue();
        mvc.perform(get(MinhaContaController.ROTA).header("Authorization", cobranca))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/assinatura").header("Authorization", cobranca))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(DocumentosJuridicosController.ACEITES).header("Authorization", cobranca))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(DocumentosJuridicosController.COPIA, UUID.randomUUID()).header("Authorization", plataforma))
                .andExpect(status().isForbidden());
        mvc.perform(get(DocumentosJuridicosController.COPIA, UUID.randomUUID())
                .header("Authorization", "Bearer " + token(Perfil.VENDEDOR))).andExpect(status().isForbidden());
        mvc.perform(get(DocumentosJuridicosController.ACEITES)).andExpect(status().isUnauthorized());
        mvc.perform(get(DocumentosJuridicosController.DOCUMENTOS)).andExpect(status().isOk());
        mvc.perform(get(DocumentosJuridicosController.DOCUMENTO, UUID.randomUUID())).andExpect(status().isOk());
        mvc.perform(post(CobrancaController.CHECKOUT).header("Authorization", cobranca))
                .andExpect(status().isAccepted()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(post(CobrancaController.PORTAL).header("Authorization", cobranca))
                .andExpect(status().isOk());
        var operador = new Operador(admin.getId(), admin.getEmpresaId(), Perfil.ADMIN);
        verify(cobrancaStripe).contratar(operador, null);
        verify(cobrancaStripe).portal(operador);
        mvc.perform(post(CobrancaController.CHECKOUT).header("Authorization", plataforma))
                .andExpect(status().isForbidden());
        mvc.perform(post(CobrancaController.CHECKOUT).header("Authorization", "Bearer " + token(Perfil.VENDEDOR)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuarios").header("Authorization", cobranca)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", cobranca)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/plataforma/indicadores").header("Authorization", cobranca))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/plataforma/indicadores").header("Authorization", "Bearer " + token(Perfil.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void webhookUsaHeaderStripeSemBearerENaoLiberaCheckoutAnonimo() throws Exception {
        byte[] corpo = "{ \"sintetico\":true }".getBytes(StandardCharsets.UTF_8);
        mvc.perform(post(StripeWebhookController.ROTA).contentType("application/json")
                .content(corpo).header("Stripe-Signature", "assinatura-sintetica"))
                .andExpect(status().isNoContent()).andExpect(header().string("Cache-Control", "no-store"));
        verify(webhookStripe).receber(corpo, "assinatura-sintetica");
        mvc.perform(post(StripeWebhookController.ROTA).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(StripeWebhookController.ROTA).contentType("application/json")
                .content("x".repeat(256 * 1024 + 1)).header("Stripe-Signature", "assinatura-sintetica"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(CobrancaController.CHECKOUT)).andExpect(status().isUnauthorized());
    }

    private RequestPostProcessor antiforgery() {
        return request -> {
            if (List.of("/api/v1/auth/login", ContratacaoController.ACESSO).contains(request.getRequestURI())) {
                var response = new MockHttpServletResponse();
                String csrf = cookies.emitirCsrf(response, null);
                request.addHeader("Origin", "http://localhost:4200");
                request.addHeader("X-CSRF-TOKEN", csrf);
                request.setCookies(new jakarta.servlet.http.Cookie("__Host-bwserp-csrf", csrf));
            }
            return request;
        };
    }

    @Test
    void contasAReceberExigePerfilComercialEPreservaPrecisaoNoJson() throws Exception {
        String rota = "/api/v1/financeiro/contas-a-receber";
        UUID venda = UUID.randomUUID();
        UUID cliente = UUID.randomUUID();
        var linha = new ContaAReceberDto(venda, cliente, "Cliente sintético", Instant.parse("2026-05-10T03:00:00Z"),
                new BigDecimal("99999999999999999.99"), new BigDecimal("0.01"),
                new BigDecimal("99999999999999999.98"), StatusFinanceiro.PARCIAL);
        when(vendas.contasAReceber(any(), eq(cliente), eq(StatusFinanceiro.PARCIAL), eq(1), eq(5)))
                .thenReturn(new Pagina<>(List.of(linha), 6, 2, 1, 5));

        mvc.perform(get(rota)).andExpect(status().isUnauthorized());
        var resposta = mvc.perform(get(rota).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .param("cliente", cliente.toString()).param("statusFinanceiro", "PARCIAL")
                .param("page", "1").param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].vendaId").value(venda.toString()))
                .andExpect(jsonPath("$.content[0].statusFinanceiro").value("PARCIAL"))
                .andExpect(jsonPath("$.totalElements").value(6)).andReturn();
        assertThat(resposta.getResponse().getContentAsString()).contains(
                "\"valorTotal\":99999999999999999.99", "\"saldoAReceber\":99999999999999999.98");
        verify(vendas).contasAReceber(argThat(op -> !op.admin() && op.id().equals(id)),
                eq(cliente), eq(StatusFinanceiro.PARCIAL), eq(1), eq(5));
    }

    @Test
    void openApiGeradoDocumentaRotasDTOsEIdempotenciaSemEntidades() throws Exception {
        var result = mvc.perform(get("/v3/api-docs").header("Authorization", "Bearer " + token(Perfil.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.info.title").value("BWS ERP"))
                .andExpect(jsonPath("$.paths['/api/v1/produtos'].post.requestBody.content['application/json'].schema['$ref']")
                .value("#/components/schemas/ProdutoCriar"))
                .andExpect(jsonPath("$.paths['/api/v1/vendas'].post.requestBody.content['application/json'].schema['$ref']")
                .value("#/components/schemas/VendaCriar"))
                .andExpect(jsonPath("$.paths['/api/v1/vendas/{id}/pagamentos'].post.requestBody.content['application/json'].schema['$ref']")
                .value("#/components/schemas/PagamentoCriar"))
                .andExpect(jsonPath("$.components.schemas.DashboardView.properties.indicadores").exists())
                .andExpect(jsonPath("$.paths['/api/v1/financeiro/contas-a-receber'].get.responses['200']").exists())
                .andExpect(jsonPath("$.components.schemas.ContaAReceberDto.properties.saldoAReceber").exists())
                .andExpect(jsonPath("$.components.schemas.VendaView.properties.financeiro").exists())
                .andExpect(jsonPath("$.paths['/api/v1/vendas'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/vendas/{id}/pagamentos'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security[0].csrfHeader").isArray()).andReturn();
        String json = result.getResponse().getContentAsString();
        var api = this.json.readTree(json);
        Map<String, List<String>> obrigatorios = Map.ofEntries(Map.entry("VendaItem", List.of("produtoId",
                "quantidade", "precoEsperado")), Map.entry("VendaCriar", List.of("canal", "itens")), Map.entry("EstoqueEntrada",
                List.of("produtoId", "codigoLote", "custoUnitario", "quantidade")), Map.entry("EstoqueAjuste",
                List.of("loteId", "deltaQuantidade", "motivo", "tipo")), Map.entry("ProdutoCriar", List.of("sku",
                "nome", "precoVenda", "perecivel")), Map.entry("PagamentoCriar", List.of("forma", "valor")),
                Map.entry("ClienteCriar", List.of("nome", "tipo")), Map.entry("ClienteEditar", List.of("version")),
                Map.entry("UsuarioCriar", List.of("nome", "email", "senha", "perfil")), Map.entry("UsuarioLogin",
                List.of("email", "senha")), Map.entry("VendaMotivo", List.of("motivo")),
                Map.entry("CadastroEmpresaPublico",
                        List.of("nomeResponsavel", "cpf", "email", "telefone", "senha", "endereco", "manifestacoes")),
                Map.entry("EnderecoCadastroPublico", List.of("cep", "logradouro", "numero", "bairro", "cidade", "uf")));
        obrigatorios.forEach((schema, campos) -> {
            List<String> reais = new ArrayList<>();
            api.path("components").path("schemas").path(schema).path("required").forEach(n -> reais.add(n.asString()));
            assertThat(reais).as(schema).containsExactlyInAnyOrderElementsOf(campos);
        });
        api.path("paths").properties().forEach(path -> path.getValue().properties().forEach(operacao -> {
            var respostas = operacao.getValue().path("responses");
            assertThat(respostas.path("500").path("content").path("application/problem+json").path("schema")
                    .path("properties").path("eventId").path("format").asString()).isEqualTo("uuid");
            assertThat(respostas.path("400").path("content").path("application/problem+json").path("schema")
                    .path("properties").has("eventId")).isFalse();
            assertThat(respostas.has("405")).isTrue();
            assertThat(respostas.has("406")).isTrue();
            if (StripeWebhookController.ROTA.equals(path.getKey())) {
                assertThat(operacao.getValue().path("security").get(0).has("stripeSignature")).isTrue();
                assertThat(respostas.has("204")).isTrue();
                assertThat(respostas.has("503")).isTrue();
            } else {
                assertThat(respostas.path("401").path("headers").has("WWW-Authenticate")).isTrue();
            }
            assertThat(respostas.path("405").path("headers").has("Allow")).isTrue();
            assertThat(respostas.has("415")).isEqualTo(operacao.getValue().has("requestBody"));
            assertThat(respostas.has("429")).isEqualTo(List.of("/api/v1/auth/login", ContaPublicaController.CADASTRO,
                    ContaPublicaController.SOLICITACAO, ContaPublicaController.REDEFINICAO, AssinaturaController.ACESSO,
                    ContratacaoController.ACESSO)
                    .contains(path.getKey()));
        }));
        assertThat(api.path("paths").size()).isEqualTo(60);
        var pedidoArrependimento = api.path("paths").path(ArrependimentoController.ROTA).path("post");
        assertThat(pedidoArrependimento.path("responses").has("201")).isTrue();
        assertThat(pedidoArrependimento.path("responses").has("200")).isTrue();
        assertThat(pedidoArrependimento.path("responses").path("201").path("headers").has("Cache-Control")).isTrue();
        var trocaSenha = api.path("paths").path(MinhaContaController.SENHA).path("post");
        var requisitosTroca = trocaSenha.path("security").get(0);
        assertThat(requisitosTroca.has("bearerAuth")).isTrue();
        assertThat(requisitosTroca.has("refreshCookie")).isTrue();
        assertThat(requisitosTroca.has("csrfHeader")).isTrue();
        assertThat(trocaSenha.path("responses").path("200").path("headers").has("Set-Cookie")).isTrue();
        var contratacao = api.path("paths").path(ContratacaoController.CHECKOUT).path("post");
        assertThat(contratacao.path("security").get(0).has("contratacaoCookie")).isTrue();
        assertThat(contratacao.path("security").get(0).has("csrfHeader")).isTrue();
        assertThat(contratacao.path("parameters").toString()).contains(ContratacaoController.FLUXO);
        assertThat(contratacao.path("responses").path("202").has("content")).isFalse();
        assertThat(api.path("paths").path(ContratacaoController.SESSAO).path("post").path("responses").path("202")
                .path("headers").has("Set-Cookie")).isFalse();
        assertThat(api.path("components").path("schemas").path("ContratacaoCheckout").path("properties")
                .has("clientSecret")).isTrue();
        var acesso = api.path("paths").path(AssinaturaController.ACESSO).path("post");
        assertThat(acesso.path("security").isArray()).isTrue();
        assertThat(acesso.path("security").size()).isZero();
        assertThat(acesso.path("responses").path("200").path("headers").has("Set-Cookie")).isFalse();
        var concessao = api.path("paths").path("/api/v1/plataforma/empresas/{id}/vip/concessao").path("post");
        assertThat(concessao.path("parameters").toString()).contains("Idempotency-Key");
        assertThat(concessao.path("responses").path("200").has("content")).isFalse();
        var cadastro = api.path("components").path("schemas").path("CadastroEmpresaPublico");
        assertThat(cadastro.path("additionalProperties").asBoolean()).isFalse();
        assertThat(cadastro.path("if").path("properties").path("cadastrarComoEmpresa").path("const").asBoolean()).isTrue();
        assertThat(cadastro.path("then").path("required").toString()).contains("razaoSocial", "cnpj");
        assertThat(cadastro.path("else").path("properties").path("cnpj").path("type").asString()).isEqualTo("null");
        assertThat(cadastro.path("properties").has("nomeEmpresa")).isFalse();
        Map.of(ContaPublicaController.CADASTRO, "201", ContaPublicaController.SOLICITACAO, "202",
                ContaPublicaController.REDEFINICAO, "204").forEach((rota, sucesso) -> {
                    var operacao = api.path("paths").path(rota).path("post");
                    assertThat(operacao.path("security").isArray()).isTrue();
                    assertThat(operacao.path("security").size()).isZero();
                    assertThat(operacao.path("parameters").isMissingNode()).isTrue();
                    var resposta = operacao.path("responses").path(sucesso);
                    assertThat(resposta.path("headers").has("Cache-Control")).isTrue();
                    assertThat(resposta.path("headers").has("Set-Cookie")).isFalse();
                    assertThat(resposta.has("content")).isFalse();
                });
        for (String route : List.of("refresh", "logout", "logout-all")) {
            var operation = api.path("paths").path("/api/v1/auth/" + route).path("post");
            assertThat(operation.path("security").get(0).has("refreshCookie")).isTrue();
            assertThat(operation.path("security").get(0).has("csrfHeader")).isTrue();
            assertThat(operation.path("responses").path("401").path("headers").has("Cache-Control")).isTrue();
        }
        assertThat(api.path("paths").path("/api/v1/auth/logout").path("post").path("responses").has("204")).isTrue();
        assertThat(api.path("components").path("schemas").path("UsuarioToken").path("properties").has("refreshToken"))
                .isFalse();
        var versaoEditar = api.path("components").path("schemas").path("ClienteEditar").path("properties")
                .path("version");
        assertThat(versaoEditar.path("type").asString()).isEqualTo("integer");
        assertThat(versaoEditar.path("format").asString()).isEqualTo("int64");
        assertThat(versaoEditar.has("minimum")).isTrue();
        assertThat(versaoEditar.path("minimum").asLong()).isZero();
        var clienteView = api.path("components").path("schemas").path("ClienteView");
        assertThat(clienteView.path("properties").path("version").path("readOnly").asBoolean()).isTrue();
        assertThat(clienteView.path("required").toString()).contains("version");
        assertThat(api.path("components").path("schemas").path("ClienteCriar").path("properties").has("version"))
                .isFalse();
        var esquemas = api.path("components").path("schemas");
        for (String nome : List.of("CadastroEmpresaPublico", "RedefinicaoSenha", "UsuarioCriar")) {
            var senha = esquemas.path(nome).path("properties").path("senha");
            assertThat(senha.path("minLength").asInt()).isEqualTo(SenhaBcrypt.MINIMO);
            assertThat(senha.path("maxLength").asInt()).isEqualTo(SenhaBcrypt.MAXIMO);
            assertThat(senha.path("description").asString()).isEqualTo(SenhaBcrypt.ORIENTACAO);
        }
        assertThat(esquemas.path("UsuarioLogin").path("properties").path("senha").path("minLength").asInt()).isZero();
        Assertions.assertThat(json).doesNotContain("senhaHash", "senha_hash", "payloadHash");
        Files.writeString(Path.of("target/openapi.json"), json);
    }

    @Test
    void contaPublicaAceitaJsonSemAutenticacaoEComCacheDesabilitado() throws Exception {
        mvc.perform(post(ContaPublicaController.CADASTRO).contentType(MediaType.APPLICATION_JSON)
                .content(cadastroPublicoJson("")))
                .andExpect(status().isCreated()).andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(cadastroPublico).cadastrar(any());
        mvc.perform(post(ContaPublicaController.SOLICITACAO).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"sintetico@example.invalid\"}"))
                .andExpect(status().isAccepted()).andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(recuperacaoSenha).solicitar("sintetico@example.invalid");
        mvc.perform(post(ContaPublicaController.REDEFINICAO).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", "A".repeat(43), "senha", "Senha1!nova"))))
                .andExpect(status().isNoContent()).andExpect(header().doesNotExist("Set-Cookie"));
        verify(recuperacaoSenha).redefinir(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Aa1!abc", "aa1!abcd", "AA1!ABCD", "Aa!!abcd", "Aa11abcd", "Aa1 abcd"})
    void novasSenhasAplicamAMesmaRegraNosTresEndpoints(String senha) throws Exception {
        var cadastro = (ObjectNode) json.readTree(cadastroPublicoJson(""));
        cadastro.put("senha", senha);
        mvc.perform(post(ContaPublicaController.CADASTRO).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(cadastro)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.senha").value(SenhaBcrypt.ORIENTACAO));
        mvc.perform(post(ContaPublicaController.REDEFINICAO).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", "A".repeat(43), "senha", senha))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.senha").value(SenhaBcrypt.ORIENTACAO));
        mvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        new UsuariosDto.Criar("Operador sintético", "teste@example.invalid", senha, Perfil.VENDEDOR))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.senha").value(SenhaBcrypt.ORIENTACAO));
        verifyNoInteractions(cadastroPublico, recuperacaoSenha, usuarios);
    }

    @ParameterizedTest
    @ValueSource(strings = { "empresaId", "perfil", "situacaoAssinatura", "privilegios", "ativo", "ativacaoPendente",
            "nomeEmpresa" })
    void cadastroPublicoRejeitaCamposControladosPeloServidor(String campo) throws Exception {
        mvc.perform(post(ContaPublicaController.CADASTRO).contentType(MediaType.APPLICATION_JSON)
                .content(cadastroPublicoJson(",\"" + campo + "\":\"sintetico\"")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
        verifyNoInteractions(cadastroPublico);
    }

    @ParameterizedTest
    @ValueSource(strings = {"nomeResponsavel", "cpf", "email", "telefone", "senha", "endereco", "endereco.cep",
            "endereco.logradouro", "endereco.numero", "endereco.bairro", "endereco.cidade", "endereco.uf"})
    void cadastroPublicoExigeResponsavelCompletoEEndereco(String campo) throws Exception {
        var corpo = (ObjectNode) json.readTree(cadastroPublicoJson(""));
        if (campo.startsWith("endereco.")) {
            ((ObjectNode) corpo.get("endereco")).remove(campo.substring("endereco.".length()));
        } else {
            corpo.remove(campo);
        }
        mvc.perform(post(ContaPublicaController.CADASTRO).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(corpo)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDACAO"));
        verifyNoInteractions(cadastroPublico);
    }

    @Test
    void cadastroPublicoLimitaPorIpSemConfiarEmHeaderEnviadoPeloCliente() throws Exception {
        for (int tentativa = 0; tentativa < 6; tentativa++) {
            mvc.perform(post(ContaPublicaController.CADASTRO).contentType(MediaType.APPLICATION_JSON)
                    .with(request -> {
                        request.setRemoteAddr("192.0.2.40");
                        return request;
                    })
                    .header("X-Forwarded-For", "192.0.2." + (tentativa + 50)).content(cadastroPublicoJson("")))
                    .andExpect(status().is(tentativa < 5 ? 201 : 429));
        }
        verify(cadastroPublico, times(5)).cadastrar(any());
    }

    private static String cadastroPublicoJson(String extra) {
        return """
                {"nomeResponsavel":"Pessoa Responsável Sintética","cpf":"012.345.678-90",
                 "email":"sintetico@example.invalid","telefone":"(11) 90000-0000","senha":"Senha1!inicial",
                 "endereco":{"cep":"01000-000","logradouro":"Rua Sintética","numero":"S/N","bairro":"Centro",
                             "cidade":"Cidade Sintética","uf":"SP"}%s}
                """.formatted(extra);
    }

    @Test
    void anonimoRecebeProblemDetail401() throws Exception {
        mvc.perform(get("/api/v1/produtos")).andExpect(status().isUnauthorized()).andExpect(content()
                .contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.code")
                .value("NAO_AUTENTICADO")).andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @Test
    void vendedorNaoAlteraEstoqueUsuariosOuCatalogo() throws Exception {
        var t = token(Perfil.VENDEDOR);
        String[] rotas = { "/api/v1/estoque/entradas", "/api/v1/estoque/ajustes", "/api/v1/usuarios",
                "/api/v1/produtos", "/api/v1/vendas/" + UUID.randomUUID() + "/cancelamento",
                "/api/v1/vendas/" + UUID.randomUUID() + "/pagamentos/" + UUID.randomUUID() + "/estorno" };
        for (var rota : rotas) {
            mvc.perform(post(rota).header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON)
                    .content("{}")).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + t)).andExpect(status().isForbidden());
        verifyNoInteractions(estoque, produtos, vendas);
    }

    @Test
    void vendedorConsultaCatalogoEEstoque() throws Exception {
        var t = token(Perfil.VENDEDOR);
        UUID produto = UUID.randomUUID();
        when(produtos.listar(any(), isNull(), isNull(), eq(0), eq(20))).thenReturn(new Pagina<>(List.of(new ProdutoDto.View(produto, "AUD-01",
                "Sintético", null, 250, new BigDecimal("6.25"), false, true)), 1, 1, 0, 20));
        when(estoque.saldos(any(), isNull(), eq(0), eq(20))).thenReturn(new Pagina<>(List.of(new EstoqueDto.Saldo(produto, "Sintético", 10,
                5)), 1, 1, 0, 20));
        mvc.perform(get("/api/v1/produtos").header("Authorization", "Bearer " + t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id")
                .value(produto.toString())).andExpect(jsonPath("$.content[0].precoVenda").value(6.25));
        mvc.perform(get("/api/v1/estoque/saldos").header("Authorization", "Bearer " + t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].fisico").value(10))
                .andExpect(jsonPath("$.content[0].vendavel").value(5));
    }

    @Test
    void inativoETokenExpiradoRejeitados() throws Exception {
        var t = token(Perfil.VENDEDOR);
        when(auth.autenticar(eq(id), any())).thenThrow(new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária."));
        mvc.perform(get("/api/v1/produtos").header("Authorization", "Bearer " + t)).andExpect(status()
                .isUnauthorized());
        var expirado = token(Perfil.ADMIN, Instant.now().minusSeconds(1));
        mvc.perform(get("/api/v1/produtos").header("Authorization", "Bearer " + expirado)).andExpect(status()
                .isUnauthorized());
    }

    @Test
    void produtoInvalidoTemFieldErrorsSemExporPayload() throws Exception {
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"\",\"nome\":\"Teste\",\"precoVenda\":-1,\"perecivel\":true}")).andExpect(status()
                .isBadRequest()).andExpect(jsonPath("$.fieldErrors.sku").exists())
                .andExpect(jsonPath("$.fieldErrors.precoVenda").exists()).andExpect(jsonPath("$.stackTrace")
                .doesNotExist());
    }

    @Test
    void vendaExigeChaveETotalDoClienteERejeitado() throws Exception {
        var t = token(Perfil.VENDEDOR);
        String body = "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + UUID.randomUUID() + "\",\"quantidade\":1,\"precoEsperado\":6.25}]}";
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t).header("Idempotency-Key", "v1")
                .contentType(MediaType.APPLICATION_JSON).content(body.substring(0,
                body.length() - 1) + ",\"valorTotal\":1}")).andExpect(status().isBadRequest());
        verifyNoInteractions(vendas);
    }

    @Test
    void vendaExigePrecoEsperadoERejeitaCampoDeSobrescrita() throws Exception {
        String t = token(Perfil.VENDEDOR);
        String inicio = "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id
                + "\",\"quantidade\":1";
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "preco").contentType(MediaType.APPLICATION_JSON).content(inicio + "}]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors['itens[0].precoEsperado']").exists());
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "preco").contentType(MediaType.APPLICATION_JSON)
                .content(inicio + ",\"precoEsperado\":6.25,\"valorUnitario\":0.01}]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(operacoes);
    }

    @Test
    void preparacaoRecebeIntencaoTipadaComDinheiroExato() throws Exception {
        var t = token(Perfil.VENDEDOR);
        String corpo = """
                {"tipo":"VENDA","dados":{"canal":"VENDA_DIRETA","itens":[
                {"produtoId":"%s","quantidade":1,"precoEsperado":99999999999999999.99}]}}
                """.formatted(id);
        mvc.perform(post("/api/v1/operacoes").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "intencao").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk());
        var intencao = ArgumentCaptor.forClass(OperacaoDto.Intencao.class);
        verify(operacoes).preparar(any(), eq("intencao"), intencao.capture());
        var confirmacao = (OperacaoDto.Confirmar) intencao.getValue();
        String persistido = json.writerFor(OperacaoDto.Intencao.class).writeValueAsString(confirmacao);
        assertThat(persistido).contains("\"tipo\":\"VENDA\"", "\"precoEsperado\":99999999999999999.99");
        assertThat(json.readValue(persistido, OperacaoDto.Intencao.class)).isEqualTo(confirmacao);
        mvc.perform(post("/api/v1/operacoes").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "intencao").contentType(MediaType.APPLICATION_JSON)
                .content(corpo.replace("99999999999999999.99", "1.001")))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @EnumSource(Canal.class)
    void criacaoERepeticaoTemStatusDistintos(Canal canal) throws Exception {
        var t = token(Perfil.VENDEDOR);
        var view = vendaSintetica();
        when(operacoes.executar(any(), eq("v1"), any(), eq(VendaDto.View.class))).thenReturn(new Resultado<>(view, false))
                .thenReturn(new Resultado<>(view, true));
        String body = """
                {"clienteId":"%s","canal":"%s","itens":[{"produtoId":"%s","quantidade":1,"precoEsperado":6.25}]}
                """.formatted(view.clienteId(), canal.name(), view.itens().getFirst().produtoId());
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t).header("Idempotency-Key", "v1")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(view.id().toString())).andExpect(jsonPath("$.valorTotal").value(6.25))
                .andExpect(jsonPath("$.itens[0].quantidade").value(1));
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + t).header("Idempotency-Key", "v1")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(view.id().toString()))
                .andExpect(jsonPath("$.financeiro.saldoAReceber").value(6.25));
        var intencao = ArgumentCaptor.forClass(OperacaoDto.Intencao.class);
        verify(operacoes, times(2)).executar(any(), eq("v1"), intencao.capture(), eq(VendaDto.View.class));
        assertThat(intencao.getAllValues()).allSatisfy(d ->
                assertThat(((OperacaoDto.Confirmar) d).dados().canal()).isEqualTo(canal));

        when(vendas.listar(any(), isNull(), isNull(), eq(canal), isNull(), isNull(), eq(0), eq(20)))
                .thenReturn(new Pagina<>(List.of(), 0, 0, 0, 20));
        mvc.perform(get("/api/v1/vendas").header("Authorization", "Bearer " + t).param("canal", canal.name()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        verify(vendas).listar(any(), isNull(), isNull(), eq(canal), isNull(), isNull(), eq(0), eq(20));
    }

    @Test
    void corsRejeitaOrigemForaDaAllowlist() throws Exception {
        mvc.perform(options("/api/v1/produtos").header("Origin", "https://example.invalid")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
        mvc.perform(options("/api/v1/produtos").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isOk()).andExpect(header()
                .string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }

    @Test
    void limiteLoginRetorna429SemDadosSensitivos() throws Exception {
        when(auth.login(any())).thenReturn(loginSintetico());
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/auth/login").with(antiforgery()).with(req -> {
                req.setRemoteAddr("192.0.2.42");
                return req;
            }).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"limite@example.invalid\",\"senha\":\"senha-sintetica\"}")).andExpect(status()
                    .isOk()).andExpect(jsonPath("$.expiresIn").value(900)).andExpect(jsonPath("$.usuario.id")
                    .value(id.toString()));
        }
        mvc.perform(post("/api/v1/auth/login").with(antiforgery()).with(req -> {
            req.setRemoteAddr("192.0.2.42");
            return req;
        }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"limite@example.invalid\",\"senha\":\"senha-sintetica\"}")).andExpect(status()
                .isTooManyRequests()).andExpect(jsonPath("$.code").value("LIMITE_LOGIN")).andExpect(jsonPath("$.senha")
                .doesNotExist());
        mvc.perform(post(ContratacaoController.ACESSO).with(antiforgery()).with(req -> {
            req.setRemoteAddr("192.0.2.42");
            return req;
        }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"limite@example.invalid\",\"senha\":\"senha-sintetica\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("LIMITE_LOGIN"));
        verify(auth, never()).iniciarContratacao(any());
    }

    @Test
    void loginPublicoMasSemRegistroPublico() throws Exception {
        when(auth.login(any())).thenReturn(loginSintetico());
        mvc.perform(post("/api/v1/auth/login").with(antiforgery()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"teste@example.invalid\",\"senha\":\"senha-sintetica\"}")).andExpect(status()
                .isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty()).andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.usuario.perfil").value("VENDEDOR"));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @Test
    void erroDeDominioPreservaContrato() throws Exception {
        when(vendas.consultar(any(), any())).thenThrow(RegraException.ausente());
        mvc.perform(get("/api/v1/vendas/" + UUID.randomUUID()).header("Authorization", "Bearer " + token(Perfil.ADMIN)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NAO_ENCONTRADO"));
    }

    static Stream<Arguments> camposInteirosFracionarios() {
        String produto = "00000000-0000-0000-0000-000000000001";
        return Stream.of("1.9", "-1.9", "1.0").flatMap(valor -> Stream.of(Arguments.of("POST", "/api/v1/vendas",
                "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + produto + "\",\"quantidade\":" + valor + "}]}"),
                Arguments.of("POST", "/api/v1/estoque/entradas",
                "{\"produtoId\":\"" + produto + "\",\"codigoLote\":\"AUD-01\",\"custoUnitario\":1.25,\"quantidade\":" + valor + "}"),
                Arguments.of("POST", "/api/v1/estoque/ajustes",
                "{\"loteId\":\"" + produto + "\",\"tipo\":\"AJUSTE\",\"motivo\":\"Sintético\",\"deltaQuantidade\":" + valor + "}"),
                Arguments.of("POST", "/api/v1/produtos",
                "{\"sku\":\"AUD-01\",\"nome\":\"Sintético\",\"precoVenda\":1.25,\"perecivel\":false,\"pesoGramas\":" + valor + "}"),
                Arguments.of("PATCH", "/api/v1/produtos/" + produto, "{\"pesoGramas\":" + valor + "}")));
    }

    @ParameterizedTest
    @MethodSource("camposInteirosFracionarios")
    void rejeitaNumerosFracionariosAntesDoServico(String metodo, String rota, String corpo) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), rota).with(antiforgery()).header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .header("Idempotency-Key", "audit-inteiro").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
        verifyNoInteractions(vendas, estoque, produtos, operacoes);
    }

    @Test
    void preservaQuantidadeInteiraEPrecoDecimal() throws Exception {
        UUID produtoId = UUID.randomUUID();
        var resposta = new ProdutoDto.View(produtoId, "AUD-01", "Sintético", null, 250, new BigDecimal("1.25"), false,
                true);
        when(produtos.criar(any(), eq(null), any())).thenReturn(new Resultado<>(resposta, false));
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"AUD-01\",\"nome\":\"Sintético\",\"pesoGramas\":250,\"precoVenda\":1.25,\"perecivel\":false}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(produtoId.toString()))
                .andExpect(jsonPath("$.precoVenda").value(1.25)).andExpect(jsonPath("$.pesoGramas").value(250));
        var captor = ArgumentCaptor.forClass(ProdutoDto.Criar.class);
        verify(produtos).criar(any(), eq(null), captor.capture());
        assertThat(captor.getValue().precoVenda()).isEqualByComparingTo("1.25");
        assertThat(captor.getValue().pesoGramas()).isEqualTo(250);
    }

    @Test
    void contratoCadastroComEstoqueInicialValidaCamposEEncaminhaChave() throws Exception {
        String base = """
                {"sku":"SINTETICO","nome":"Sintético","precoVenda":2,"perecivel":false,"estoqueInicial":%s}
                """;
        String auth = "Bearer " + token(Perfil.ADMIN);
        for (String estoqueInicial : List.of("{}", "{\"quantidade\":1.5,\"custoUnitario\":0}",
                "{\"quantidade\":2147483648,\"custoUnitario\":0}", "{\"quantidade\":1,\"custoUnitario\":1.001}")) {
            mvc.perform(post("/api/v1/produtos").header("Authorization", auth)
                    .header("Idempotency-Key", "cadastro-mvc").contentType(MediaType.APPLICATION_JSON)
                    .content(base.formatted(estoqueInicial))).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(produtos);

        var produto = new ProdutoDto.View(UUID.randomUUID(), "SINTETICO", "Sintético", null, null,
                new BigDecimal("2.00"), false, true);
        when(produtos.criar(any(), eq("cadastro-mvc"), any())).thenReturn(new Resultado<>(produto, true));
        mvc.perform(post("/api/v1/produtos").header("Authorization", auth)
                .header("Idempotency-Key", "cadastro-mvc").contentType(MediaType.APPLICATION_JSON)
                .content(base.formatted("{\"quantidade\":2147483647,\"custoUnitario\":99999999999999999.99}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(produto.id().toString()));
        var captor = ArgumentCaptor.forClass(ProdutoDto.Criar.class);
        verify(produtos).criar(any(), eq("cadastro-mvc"), captor.capture());
        assertThat(captor.getValue().estoqueInicial().quantidade()).isEqualTo(Integer.MAX_VALUE);
        assertThat(captor.getValue().estoqueInicial().custoUnitario()).isEqualByComparingTo("99999999999999999.99");

        mvc.perform(patch("/api/v1/produtos/{id}", produto.id()).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estoqueInicial\":{\"quantidade\":1,\"custoUnitario\":0}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void openApiDocumentaCanaisECadastroComEstoqueInicial() throws Exception {
        mvc.perform(get("/v3/api-docs").header("Authorization", "Bearer " + token(Perfil.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.VendaCriar.properties.canal.enum",
                        containsInAnyOrder("VENDA_DIRETA", "PORTA_A_PORTA", "LOJA_FISICA",
                                "WHATSAPP", "REDES_SOCIAIS", "LOJA_VIRTUAL", "MARKETPLACE", "TELEFONE", "OUTROS")))
                .andExpect(jsonPath("$.components.schemas.ProdutoCriar.properties.estoqueInicial").exists())
                .andExpect(jsonPath("$.components.schemas.ProdutoEstoqueInicial.required",
                        containsInAnyOrder("quantidade", "custoUnitario")))
                .andExpect(jsonPath("$.paths['/api/v1/produtos'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/produtos'].post.parameters[?(@.name == 'Idempotency-Key')]").exists());
    }

    private UsuariosDto.UsuarioView usuarioSintetico() {
        return new UsuariosDto.UsuarioView(id, "Operador sintético", "teste@example.invalid", Perfil.VENDEDOR, true);
    }

    private SessaoEmitida loginSintetico() {
        return new SessaoEmitida(new UsuariosDto.Token("token-exclusivamente-sintetico", 900, usuarioSintetico()),
                "r".repeat(43));
    }

    private VendaDto.View vendaSintetica() {
        UUID venda = UUID.fromString("00000000-0000-0000-0000-000000000002");
        return new VendaDto.View(venda, id, id, Instant.parse("2026-12-07T12:00:00Z"), Canal.VENDA_DIRETA,
                StatusVenda.CONFIRMADA, new BigDecimal("6.25"), List.of(new VendaDto.ItemView(id, id, id, 1,
                new BigDecimal("6.25"), new BigDecimal("2.00"))), new PagamentoDto.Resumo(new BigDecimal("0.00"),
                new BigDecimal("6.25"), StatusFinanceiro.PENDENTE, List.of()), null, null, null, null, null);
    }

    @Test
    void conteudoNaoSuportadoRetorna415ComProblemDetailEAccept() throws Exception {
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_XML).accept(MediaType.APPLICATION_PROBLEM_JSON)
                .content("<produto/>")).andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Accept",
                containsString("application/json"))).andExpect(content()
                .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).andExpect(jsonPath("$.code")
                .value("TIPO_MIDIA_NAO_SUPORTADO"));
        verifyNoInteractions(produtos);
    }

    @ParameterizedTest
    @ValueSource(strings = { "application/xml", "application/json", "application/problem+json;q=0, */*;q=1" })
    void conteudoNaoSuportadoNaoForcaCorpoIncompativel(String accept) throws Exception {
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_XML).header("Accept", accept).content("<produto/>"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Accept",
                containsString("application/json"))).andExpect(content().string(""));
        verifyNoInteractions(produtos);
    }

    @Test
    void respostaNaoAceitavelRetorna406SemErroRecursivo() throws Exception {
        when(usuarios.me(any())).thenReturn(usuarioSintetico());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable()).andExpect(content()
                .string("")).andExpect(header().string("Accept", containsString("application/json")));
        verify(usuarios).me(any());
    }

    @Test
    void metodoInvalidoPreservaAllow() throws Exception {
        mvc.perform(put("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))).andExpect(status()
                .isMethodNotAllowed()).andExpect(header().string("Allow", allOf(containsString("GET"),
                containsString("POST")))).andExpect(jsonPath("$.code").value("METODO_INVALIDO"));
    }

    @Test
    void falhaDeLoginIncluiDesafioBearer() throws Exception {
        when(auth.login(any())).thenThrow(new AutenticacaoException("CREDENCIAIS_INVALIDAS", "Credenciais inválidas."));
        mvc.perform(post("/api/v1/auth/login").with(antiforgery()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"teste@example.invalid\",\"senha\":\"senha-sintetica\"}")).andExpect(status()
                .isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer")).andExpect(jsonPath("$.code")
                .value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    void tokenSemExpiracaoEAssinaturaInvalidaRetornam401NoFiltro() throws Exception {
        String semExpiracao = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api")).subject(id.toString()).claim("sid", id.toString()).build()))
                .getTokenValue();
        for (String invalido : List.of(semExpiracao, "token.invalido.sintetico")) {
            mvc.perform(get("/api/v1/produtos").header("Authorization", "Bearer " + invalido)).andExpect(status()
                    .isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(jsonPath("$.code").value("NAO_AUTENTICADO"));
        }
        verifyNoInteractions(produtos, usuarios);
    }

    @ParameterizedTest
    @ValueSource(strings = { "page", "size", "saldoMin" })
    void parametrosInteirosDeConsultaRejeitamFracao(String parametro) throws Exception {
        mvc.perform(get("/api/v1/estoque/lotes").header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .param(parametro, "1.9")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code")
                .value("REQUISICAO_INVALIDA"));
        verifyNoInteractions(estoque);
    }

    @Test
    void entradaEAjusteInteirosRetornamCorpoComSaldoECustoDecimal() throws Exception {
        String t = token(Perfil.ADMIN);
        UUID produto = UUID.randomUUID();
        UUID lote = UUID.randomUUID();
        var loteEntrada = new EstoqueDto.LoteView(lote, produto, "AUD-01", null, null, new BigDecimal("2.25"), 10, 0);
        var loteAjuste = new EstoqueDto.LoteView(lote, produto, "AUD-01", null, null, new BigDecimal("2.25"), 8, 1);
        when(operacoes.executar(any(), eq("entrada"), any(),
                eq(EstoqueDto.MovimentoRegistrado.class)))
                .thenReturn(new Resultado<>(new EstoqueDto.MovimentoRegistrado(null, loteEntrada), false));
        when(operacoes.executar(any(), eq("ajuste"), any(),
                eq(EstoqueDto.MovimentoRegistrado.class)))
                .thenReturn(new Resultado<>(new EstoqueDto.MovimentoRegistrado(null, loteAjuste), false));
        mvc.perform(post("/api/v1/estoque/entradas").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "entrada").contentType(MediaType.APPLICATION_JSON)
                .content("{\"produtoId\":\"" + produto
                        + "\",\"codigoLote\":\"AUD-01\",\"custoUnitario\":2.25,\"quantidade\":10}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.loteAposOperacao.id").value(lote.toString()))
                .andExpect(jsonPath("$.loteAposOperacao.saldoAtual").value(10))
                .andExpect(jsonPath("$.loteAposOperacao.custoUnitario").value(2.25));
        mvc.perform(post("/api/v1/estoque/ajustes").header("Authorization", "Bearer " + t)
                .header("Idempotency-Key", "ajuste").contentType(MediaType.APPLICATION_JSON)
                .content("{\"loteId\":\"" + lote + "\",\"tipo\":\"PERDA\",\"motivo\":\"Sintético\",\"deltaQuantidade\":-2}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.loteAposOperacao.saldoAtual").value(8));
        verify(operacoes).executar(any(), eq("entrada"), argThat(d -> d instanceof OperacaoDto.Entrada e
                && e.dados().quantidade() == 10 && e.dados().custoUnitario().compareTo(new BigDecimal("2.25")) == 0),
                eq(EstoqueDto.MovimentoRegistrado.class));
        verify(operacoes).executar(any(), eq("ajuste"), argThat(d -> d instanceof OperacaoDto.Ajuste a
                && a.dados().deltaQuantidade() == -2), eq(EstoqueDto.MovimentoRegistrado.class));
    }

    @Test
    void recebimentoCriadoERepetidoRetornamMesmoCorpoFinanceiro() throws Exception {
        UUID venda = UUID.randomUUID();
        UUID pagamento = UUID.randomUUID();
        var view = new PagamentoDto.View(pagamento, venda, id, new BigDecimal("50.25"), Forma.PIX,
                Instant.parse("2026-12-07T12:00:00Z"), StatusPagamento.RECEBIDO, null, null, null, null, null);
        when(operacoes.executar(any(), eq("p1"), any(), eq(PagamentoDto.View.class))).thenReturn(new Resultado<>(view, false))
                .thenReturn(new Resultado<>(view, true));
        String t = token(Perfil.VENDEDOR);
        for (int statusEsperado : new int[] { 201, 200 }) {
            mvc.perform(post("/api/v1/vendas/" + venda + "/pagamentos").header("Authorization", "Bearer " + t)
                    .header("Idempotency-Key", "p1").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"forma\":\"PIX\",\"valor\":50.25}")).andExpect(status().is(statusEsperado))
                    .andExpect(jsonPath("$.id").value(pagamento.toString())).andExpect(jsonPath("$.valor").value(50.25))
                    .andExpect(jsonPath("$.status").value("RECEBIDO"));
        }
        verify(operacoes, times(2)).executar(any(), eq("p1"), argThat(d -> d instanceof OperacaoDto.Receber r
                && r.vendaId().equals(venda) && r.dados().valor().compareTo(new BigDecimal("50.25")) == 0),
                eq(PagamentoDto.View.class));
    }

    @Test
    void negociacaoConsideraTodasAsLinhasDoCabecalhoAccept() throws Exception {
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_XML).header("Accept", "application/xml", "application/problem+json")
                .content("<produto/>")).andExpect(status().isUnsupportedMediaType()).andExpect(content()
                .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).andExpect(jsonPath("$.status")
                .value(415));
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"version\":null}", "{\"version\":-1}", "{\"version\":1.9}", "{\"version\":1.0}",
            "{\"version\":\"invalida\"}", "{\"version\":9223372036854775808}", "{\"ativo\":false}" })
    void versaoClienteAusenteOuInvalidaRetorna400AntesDoServico(String body) throws Exception {
        mvc.perform(patch("/api/v1/clientes/" + id).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(clientes);
    }

    @ParameterizedTest
    @EnumSource(value = Perfil.class, names = {"ADMIN", "VENDEDOR"})
    void clienteExpoeVersaoNaCriacaoConsultaListaEEdicao(Perfil perfil) throws Exception {
        var inicial = new ClienteDto.View(id, "Cliente sintético", null, null, TipoCliente.OUTRO, true, 0);
        var atualizado = new ClienteDto.View(id, "Cliente sintético", null, null, TipoCliente.OUTRO, false, 1);
        when(clientes.criar(any(), any())).thenReturn(inicial);
        when(clientes.consultar(any(), eq(id))).thenReturn(inicial);
        when(clientes.listar(any(), isNull(), isNull(), eq(0), eq(20))).thenReturn(new Pagina<>(List.of(inicial), 1, 1, 0, 20));
        when(clientes.editar(any(), eq(id), any())).thenReturn(atualizado);
        String t = token(perfil);
        mvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + t)
                .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Cliente sintético\",\"tipo\":\"OUTRO\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(get("/api/v1/clientes/" + id).header("Authorization", "Bearer " + t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));
        mvc.perform(get("/api/v1/clientes").header("Authorization", "Bearer " + t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].version").value(0));
        mvc.perform(patch("/api/v1/clientes/" + id).header("Authorization", "Bearer " + t)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":false,\"version\":0}")).andExpect(status()
                .isOk()).andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.ativo").value(false));
        verify(clientes).editar(argThat(op -> op.perfil() == perfil), eq(id), argThat(d -> d.version() == 0
                && Boolean.FALSE.equals(d.ativo())));
    }

    @Test
    void versaoClienteDesatualizadaRetorna409SemDetalhesDePersistencia() throws Exception {
        when(clientes.editar(any(), eq(id), any())).thenThrow(RegraException.conflito("VERSAO_DESATUALIZADA",
                "Cadastro alterado. Consulte novamente antes de editar."));
        mvc.perform(patch("/api/v1/clientes/" + id).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":false,\"version\":0}")).andExpect(status()
                .isConflict()).andExpect(jsonPath("$.code").value("VERSAO_DESATUALIZADA"))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    void conflitoOtimistaDoClienteRetorna409ComMensagemSegura() throws Exception {
        when(clientes.editar(any(), eq(id), any()))
                .thenThrow(new ObjectOptimisticLockingFailureException("Detalhe interno sintético", null));
        mvc.perform(patch("/api/v1/clientes/" + id).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":false,\"version\":0}")).andExpect(status()
                .isConflict()).andExpect(jsonPath("$.code").value("CONFLITO")).andExpect(content()
                .string(not(containsString("Detalhe interno")))).andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    void consumidorNaoDefineVersaoNaCriacaoDoCliente() throws Exception {
        mvc.perform(post("/api/v1/clientes").header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Cliente sintético\",\"tipo\":\"OUTRO\",\"version\":0}")).andExpect(status()
                .isBadRequest());
        verifyNoInteractions(clientes);
    }

    @ParameterizedTest
    @ValueSource(strings = { "null", "ausente" })
    void quantidadeNulaOuOmitidaPreservaErroDeValidacao(String quantidade) throws Exception {
        String campo = quantidade.equals("ausente") ? "" : ",\"quantidade\":null";
        String corpo = "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id + "\"" + campo + "}]}";
        mvc.perform(post("/api/v1/vendas").header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .header("Idempotency-Key", "quantidade-nula").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDACAO"))
                .andExpect(jsonPath("$.fieldErrors['itens[0].quantidade']").exists());
        verifyNoInteractions(vendas);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "conteudo-invalido" })
    void rejeitaConteudoDepoisDoObjetoJsonAntesDoServico(String sufixo) throws Exception {
        String corpo = "{\"sku\":\"SINTETICO\",\"nome\":\"Sintético\",\"precoVenda\":1.25,\"perecivel\":false}";
        mvc.perform(post("/api/v1/produtos").header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(corpo + sufixo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
        verifyNoInteractions(produtos);
    }

    @Test
    void autenticacaoBearerNaoCriaSessaoNemAutenticaRequisicaoSeguinte() throws Exception {
        when(usuarios.me(any())).thenReturn(usuarioSintetico());
        var autenticada = mvc.perform(get("/api/v1/auth/me")
                .header("Authorization", "Bearer " + token(Perfil.VENDEDOR)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(header().doesNotExist("Set-Cookie")).andReturn();
        assertThat(autenticada.getRequest().getSession(false)).isNull();
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("NAO_AUTENTICADO"))
                .andExpect(jsonPath("$.properties").doesNotExist());
        verify(usuarios, times(1)).me(any());
    }

    static Stream<Arguments> tiposJsonIncompativeis() {
        String id = "00000000-0000-0000-0000-000000000001";
        var casos = new ArrayList<Arguments>();
        for (String valor : List.of("0", "1", "1.0", "\"0\"", "\"1\"", "\"\"", "true")) {
            casos.add(Arguments.of("POST", "/api/v1/usuarios",
                    "{\"nome\":\"Sintético\",\"email\":\"teste@example.invalid\",\"senha\":\"senha-sintetica-longa\",\"perfil\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/usuarios/" + id, "{\"perfil\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/clientes", "{\"nome\":\"Sintético\",\"tipo\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/clientes/" + id, "{\"version\":0,\"tipo\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"canal\":" + valor
                    + ",\"itens\":[{\"produtoId\":\"" + id + "\",\"quantidade\":1}]}"));
            casos.add(Arguments.of("POST", "/api/v1/estoque/ajustes", "{\"loteId\":\"" + id
                    + "\",\"deltaQuantidade\":-1,\"motivo\":\"Sintético\",\"tipo\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas/" + id + "/pagamentos", "{\"valor\":1.25,\"forma\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id
                    + "\",\"quantidade\":1}],\"pagamentoInicial\":{\"valor\":1.25,\"forma\":" + valor + "}}"));
        }
        for (String valor : List.of("0", "1", "1.5", "\"true\"", "\"false\"", "\"1\"", "\"\"", "\" \"")) {
            casos.add(Arguments.of("POST", "/api/v1/produtos", "{\"sku\":\"SINTETICO\",\"nome\":\"Sintético\",\"precoVenda\":1.25,\"perecivel\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/produtos/" + id, "{\"perecivel\":" + valor + "}"));
            for (String rota : List.of("/api/v1/produtos/", "/api/v1/clientes/", "/api/v1/usuarios/")) {
                String versao = rota.contains("clientes") ? "\"version\":0," : "";
                casos.add(Arguments.of("PATCH", rota + id, "{" + versao + "\"ativo\":" + valor + "}"));
            }
        }
        for (String valor : List.of("\"1\"", "\"\"", "true")) {
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id
                    + "\",\"quantidade\":" + valor + "}]}"));
            casos.add(Arguments.of("POST", "/api/v1/estoque/entradas", "{\"produtoId\":\"" + id
                    + "\",\"codigoLote\":\"SINTETICO\",\"custoUnitario\":1.25,\"quantidade\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/estoque/ajustes", "{\"loteId\":\"" + id
                    + "\",\"tipo\":\"AJUSTE\",\"motivo\":\"Sintético\",\"deltaQuantidade\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/produtos", "{\"sku\":\"SINTETICO\",\"nome\":\"Sintético\",\"precoVenda\":1.25,\"perecivel\":false,\"pesoGramas\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/produtos/" + id, "{\"pesoGramas\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/clientes/" + id, "{\"version\":" + valor + "}"));
        }
        for (String valor : List.of("\"1.25\"", "\"\"", "true")) {
            casos.add(Arguments.of("POST", "/api/v1/produtos", "{\"sku\":\"SINTETICO\",\"nome\":\"Sintético\",\"perecivel\":false,\"precoVenda\":" + valor + "}"));
            casos.add(Arguments.of("PATCH", "/api/v1/produtos/" + id, "{\"precoVenda\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/estoque/entradas", "{\"produtoId\":\"" + id
                    + "\",\"codigoLote\":\"SINTETICO\",\"quantidade\":1,\"custoUnitario\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id
                    + "\",\"quantidade\":1,\"precoEsperado\":" + valor + "}]}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas/" + id + "/pagamentos", "{\"forma\":\"PIX\",\"valor\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id
                    + "\",\"quantidade\":1}],\"pagamentoInicial\":{\"forma\":\"PIX\",\"valor\":" + valor + "}}"));
        }
        for (String valor : List.of("1", "1.25", "true")) {
            casos.add(Arguments.of("POST", "/api/v1/produtos", "{\"sku\":" + valor
                    + ",\"nome\":\"Sintético\",\"precoVenda\":1.25,\"perecivel\":false}"));
            casos.add(Arguments.of("PATCH", "/api/v1/clientes/" + id, "{\"version\":0,\"documento\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/auth/login", "{\"email\":\"teste@example.invalid\",\"senha\":" + valor + "}"));
            casos.add(Arguments.of("POST", "/api/v1/vendas/" + id + "/cancelamento", "{\"motivo\":" + valor + "}"));
        }
        for (String valor : List.of("1", "true", "\"\"")) {
            casos.add(Arguments.of("POST", "/api/v1/vendas", "{\"clienteId\":" + valor
                    + ",\"canal\":\"VENDA_DIRETA\",\"itens\":[{\"produtoId\":\"" + id + "\",\"quantidade\":1}]}"));
            casos.add(Arguments.of("POST", "/api/v1/estoque/entradas", "{\"produtoId\":\"" + id
                    + "\",\"codigoLote\":\"SINTETICO\",\"quantidade\":1,\"custoUnitario\":1.25,\"validade\":" + valor + "}"));
        }
        return casos.stream();
    }

    @ParameterizedTest
    @MethodSource("tiposJsonIncompativeis")
    void rejeitaTiposIncompativeisAntesDoServico(String metodo, String rota, String corpo) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), rota).with(antiforgery()).header("Authorization", "Bearer " + token(Perfil.ADMIN))
                .header("Idempotency-Key", "tipos-json").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUISICAO_INVALIDA"));
        verify(auth, never()).login(any());
        verifyNoInteractions(produtos, clientes, estoque, vendas, dashboard);
        verify(usuarios, never()).criar(any(), any());
        verify(usuarios, never()).editar(any(), any(), any());
    }

    @Test
    void patchPreservaNulosOmissoesBooleanosETextoVazioValidos() throws Exception {
        var resposta = new ClienteDto.View(id, "Cliente sintético", "", null, TipoCliente.OUTRO, false, 1);
        when(clientes.editar(any(), eq(id), any())).thenReturn(resposta);
        mvc.perform(patch("/api/v1/clientes/" + id).header("Authorization", "Bearer " + token(Perfil.VENDEDOR))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0,\"ativo\":false,\"documento\":\"\",\"telefone\":null,\"tipo\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.documento").value("")).andExpect(jsonPath("$.version").value(1));
        verify(clientes).editar(any(), eq(id), argThat(d -> d.version() == 0 && Boolean.FALSE.equals(d.ativo())
                && "".equals(d.documento()) && d.nome() == null && d.telefone() == null && d.tipo() == null));
    }
    @Test
    void bootstrapECookiesProtegemLoginSemExporRefreshNoJson() throws Exception {
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isForbidden());
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf").header("Origin", "http://localhost:4200"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(cookie().httpOnly("__Host-bwserp-csrf", true))
                .andExpect(cookie().secure("__Host-bwserp-csrf", true)).andReturn();
        var csrf = json.readTree(bootstrap.getResponse().getContentAsString()).path("csrfToken").asString();
        when(auth.login(any())).thenReturn(loginSintetico());
        var result = mvc.perform(post("/api/v1/auth/login").header("Origin", "http://localhost:4200")
                .cookie(bootstrap.getResponse().getCookies()).header("X-CSRF-TOKEN", csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"teste@example.invalid\",\"senha\":\"senha-sintetica\"}"))
                .andExpect(status().isOk()).andExpect(cookie().httpOnly("__Host-bwserp-refresh", true))
                .andExpect(cookie().secure("__Host-bwserp-refresh", true))
                .andExpect(cookie().path("__Host-bwserp-refresh", "/"))
                .andExpect(cookie().sameSite("__Host-bwserp-refresh", "Strict"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().exists("X-CSRF-TOKEN")).andReturn();
        var cookie = result.getResponse().getCookie("__Host-bwserp-refresh");
        assertThat(cookie.getDomain()).isNull();
        assertThat(cookie.getMaxAge()).isEqualTo(-1);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("r".repeat(43));
    }

    @Test
    void contratacaoTemAntiforgeryProprioESoTrocaCookiesAposConfirmacao() throws Exception {
        String origem = "http://localhost:4200";
        String token = "c".repeat(43);
        UUID fluxo = UUID.randomUUID();
        Instant expiraEm = Instant.parse("2030-01-01T12:30:00Z");
        String dados = "{\"email\":\"teste@example.invalid\",\"senha\":\"senha-sintetica\"}";
        when(auth.iniciarContratacao(any())).thenReturn(new ContratacaoDto.Credencial(fluxo, id, expiraEm, token));
        mvc.perform(post(ContratacaoController.ACESSO).header("Origin", origem)
                .contentType(MediaType.APPLICATION_JSON).content(dados)).andExpect(status().isForbidden());
        var acesso = mvc.perform(post(ContratacaoController.ACESSO).with(antiforgery())
                .contentType(MediaType.APPLICATION_JSON).content(dados))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(cookie().httpOnly("__Host-bwserp-contratacao", true))
                .andExpect(cookie().secure("__Host-bwserp-contratacao", true))
                .andExpect(cookie().sameSite("__Host-bwserp-contratacao", "Strict"))
                .andExpect(cookie().doesNotExist("__Host-bwserp-refresh"))
                .andExpect(jsonPath("$.fluxo").value(fluxo.toString()))
                .andExpect(jsonPath("$.usuarioId").value(id.toString()))
                .andExpect(jsonPath("$.token").doesNotExist()).andReturn().getResponse();
        String csrf = json.readTree(acesso.getContentAsString()).path("csrfToken").asString();
        var restritos = acesso.getCookies();
        mvc.perform(post(ContratacaoController.CHECKOUT).header("Origin", origem)
                .header("Sec-Fetch-Site", "same-site").header("X-CSRF-TOKEN", csrf)
                .header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isForbidden());
        mvc.perform(post(ContratacaoController.CHECKOUT).header("Origin", origem)
                .header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isForbidden());
        mvc.perform(post(ContratacaoController.CHECKOUT).header("Origin", origem)
                .header("X-CSRF-TOKEN", csrf).header(ContratacaoController.FLUXO, fluxo)
                .cookie(new Cookie("__Host-bwserp-contratacao", "x".repeat(43)),
                        acesso.getCookie("__Host-bwserp-csrf-contratacao")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cobrancaStripe);
        when(cobrancaStripe.contratarElements(token, fluxo, null))
                .thenReturn(new ContratacaoDto.Checkout("segredo_sintetico", expiraEm));
        mvc.perform(post(ContratacaoController.CHECKOUT).header("Origin", origem)
                .header("X-CSRF-TOKEN", csrf).header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.clientSecret").value("segredo_sintetico"))
                .andExpect(jsonPath("$.url").doesNotExist());

        when(cobrancaStripe.consultarContratacao(token, fluxo)).thenReturn(new ContratacaoDto.Andamento(
                EstadoContratacao.PROCESSANDO, List.of(AcaoContratacao.RECUPERAR_CHECKOUT)));
        mvc.perform(get(ContratacaoController.ROTA).header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PROCESSANDO"))
                .andExpect(jsonPath("$.clientSecret").doesNotExist());
        mvc.perform(get("/api/v1/auth/me").cookie(restritos)).andExpect(status().isUnauthorized());

        when(auth.trocarContratacao(token, fluxo)).thenReturn(null, loginSintetico());
        mvc.perform(post(ContratacaoController.SESSAO).header("Origin", origem)
                .header("X-CSRF-TOKEN", csrf).header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isAccepted()).andExpect(header().string("Retry-After", "2"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(post(ContratacaoController.SESSAO).header("Origin", origem)
                .header("X-CSRF-TOKEN", csrf).header(ContratacaoController.FLUXO, fluxo).cookie(restritos))
                .andExpect(status().isOk()).andExpect(cookie().maxAge("__Host-bwserp-contratacao", 0))
                .andExpect(cookie().maxAge("__Host-bwserp-csrf-contratacao", 0))
                .andExpect(cookie().httpOnly("__Host-bwserp-refresh", true))
                .andExpect(header().exists("X-CSRF-TOKEN")).andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void csrfAssinadoOrigemEContextoDoCookieSaoObrigatorios() throws Exception {
        for (String rota : List.of("login", "refresh", "logout", "logout-all")) {
            mvc.perform(post("/api/v1/auth/" + rota).header("Origin", "http://localhost:4200"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", "forjado")
                .cookie(new jakarta.servlet.http.Cookie("__Host-bwserp-csrf", "forjado")))
                .andExpect(status().isForbidden());
        var response = new MockHttpServletResponse();
        String csrf = cookies.emitirCsrf(response, "a".repeat(43));
        var antiforgery = new jakarta.servlet.http.Cookie("__Host-bwserp-csrf", csrf);
        var refresh = new jakarta.servlet.http.Cookie("__Host-bwserp-refresh", "b".repeat(43));
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", csrf).cookie(antiforgery, refresh))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh").header("X-CSRF-TOKEN", csrf).cookie(antiforgery))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "https://hostil.invalid")
                .header("X-CSRF-TOKEN", csrf).cookie(antiforgery))
                .andExpect(status().isForbidden());
        verifyNoInteractions(auth);
    }

    @Test
    void refreshEntregaSucessorEErroLimpaCookiesSemExporCredencial() throws Exception {
        String antigo = "a".repeat(43);
        var response = new MockHttpServletResponse();
        String csrf = cookies.emitirCsrf(response, antigo);
        var antiforgery = new jakarta.servlet.http.Cookie("__Host-bwserp-csrf", csrf);
        var refresh = new jakarta.servlet.http.Cookie("__Host-bwserp-refresh", antigo);
        when(auth.refresh(antigo)).thenReturn(loginSintetico());
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", csrf).cookie(antiforgery, refresh))
                .andExpect(status().isOk()).andExpect(cookie().httpOnly("__Host-bwserp-refresh", true))
                .andExpect(header().exists("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist());
        when(auth.refresh(antigo)).thenThrow(new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária."));
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", csrf).cookie(antiforgery, refresh))
                .andExpect(status().isUnauthorized()).andExpect(cookie().maxAge("__Host-bwserp-refresh", 0))
                .andExpect(cookie().maxAge("__Host-bwserp-csrf", 0))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(not(containsString(antigo))));
    }

    @Test
    void logoutIndividualEGlobalUsamCookieECsrfSemBearer() throws Exception {
        String bruto = "a".repeat(43);
        var response = new MockHttpServletResponse();
        String csrf = cookies.emitirCsrf(response, bruto);
        for (String rota : List.of("logout", "logout-all")) {
            mvc.perform(post("/api/v1/auth/" + rota).header("Origin", "http://localhost:4200")
                    .header("X-CSRF-TOKEN", csrf)
                    .cookie(new jakarta.servlet.http.Cookie("__Host-bwserp-csrf", csrf),
                            new jakarta.servlet.http.Cookie("__Host-bwserp-refresh", bruto)))
                    .andExpect(status().isNoContent()).andExpect(cookie().maxAge("__Host-bwserp-refresh", 0))
                    .andExpect(content().string(""));
        }
        verify(auth).logout(bruto);
        verify(auth).logoutAll(bruto);
    }

    @Test
    void corsPermiteCredentialsSomenteNasRotasAuthEBootstrapAceitaReferer() throws Exception {
        mvc.perform(options("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "X-CSRF-TOKEN"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/v1/produtos").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk()).andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(options("/api/v1/auth/me").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk()).andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(get("/api/v1/auth/csrf").header("Referer", "http://localhost:4200/app"))
                .andExpect(status().isOk());
    }

    @Test
    void rotasAuthComCaracterCodificadoContinuamExigindoOrigemECsrf() throws Exception {
        for (String rota : List.of("%6cogin", "%72efresh", "%6cogout", "%6cogout-all")) {
            mvc.perform(post(java.net.URI.create("/api/v1/auth/" + rota)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(java.net.URI.create("/api/v1/auth/%63srf"))).andExpect(status().isForbidden());
        verifyNoInteractions(auth);
    }

}
