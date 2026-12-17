package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.CadastroEmpresaService;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.DocumentosJuridicosService;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.web.controller.DocumentosJuridicosController;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"bwserp.juridico.documentos-sinteticos=true", "bwserp.stripe.habilitado=false"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@MockitoBean(types = ClienteStripe.class)
@Sql("/documentos-juridicos-sinteticos.sql")
class PostgresDocumentosJuridicosIT extends PostgresIntegrationTestSupport {

    private static final String SENHA = "Senha1!sintetica";
    private static final String PRECO = "price_juridico";
    private static final String URL = "https://checkout.stripe.com/juridico-sintetico";

    private final CadastroEmpresaService cadastro;
    private final CheckoutService checkout;
    private final DocumentosJuridicosService juridico;
    private final AuthService auth;
    private final ClienteStripe stripe;
    private final EmpresaRepository empresas;
    private final AssinaturaRepository assinaturas;
    private final UsuarioRepository usuarios;
    private final TentativaCheckoutRepository tentativas;
    private final PasswordEncoder senhas;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final MockMvc mvc;
    private final Clock clock;

    @Autowired
    PostgresDocumentosJuridicosIT(CadastroEmpresaService cadastro, CheckoutService checkout,
            DocumentosJuridicosService juridico, AuthService auth, ClienteStripe stripe, EmpresaRepository empresas,
            AssinaturaRepository assinaturas, UsuarioRepository usuarios, TentativaCheckoutRepository tentativas,
            PasswordEncoder senhas, JdbcTemplate jdbc, TransactionTemplate tx, MockMvc mvc, Clock clock) {
        this.cadastro = cadastro;
        this.checkout = checkout;
        this.juridico = juridico;
        this.auth = auth;
        this.stripe = stripe;
        this.empresas = empresas;
        this.assinaturas = assinaturas;
        this.usuarios = usuarios;
        this.tentativas = tentativas;
        this.senhas = senhas;
        this.jdbc = jdbc;
        this.tx = tx;
        this.mvc = mvc;
        this.clock = clock;
    }

    @Test
    void cadastroGravaProvaImutavelECopiaIsoladaDisponivelComBearerDeCobranca() throws Exception {
        mvc.perform(get(DocumentosJuridicosController.DOCUMENTOS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.documentos.length()").value(3))
                .andExpect(jsonPath("$.oferta.valorCentavos").value(990));
        UUID rascunho = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO documento_juridico (id, tipo, versao, estado, conteudo, hash_sha256, vigencia_em)
                VALUES (?, 'TERMOS_DE_USO', ?, 'EM_PREPARACAO', 'rascunho',
                        encode(sha256(convert_to('rascunho', 'UTF8')), 'hex'), now())
                """, rascunho, rascunho.toString());
        mvc.perform(get(DocumentosJuridicosController.DOCUMENTO, rascunho)).andExpect(status().isNotFound());

        String email = UUID.randomUUID() + "@example.invalid";
        var endereco = new ContaPublicaDto.Endereco("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP");
        assertThatThrownBy(() -> cadastro.cadastrar(new ContaPublicaDto.Cadastro("Responsável sintético", "10006040713",
                email, "11900000000", SENHA, false, null, null, endereco, null)))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        assertThat(usuarios.findByEmail(email)).isEmpty();
        cadastro.cadastrar(new ContaPublicaDto.Cadastro("Responsável sintético", "10006040713", email, "11900000000",
                SENHA, false, null, null, endereco, DocumentosJuridicosFixture.manifestacoes()));
        var admin = operador(usuarios.findByEmail(email).orElseThrow());
        var provas = juridico.listar(admin, 0, 20).content();
        assertThat(provas).hasSize(3).allSatisfy(prova -> {
            assertThat(prova.usuarioId()).isEqualTo(admin.id());
            assertThat(prova.tentativaId()).isNull();
            assertThat(prova.oferta()).isNull();
        });
        var prova = provas.getFirst();
        mvc.perform(get(DocumentosJuridicosController.COPIA, prova.id()).header("Authorization", bearer(email)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.manifestacao.documento.hashSha256").value(prova.documento().hashSha256()))
                .andExpect(jsonPath("$.conteudo").isString());
        mvc.perform(get(DocumentosJuridicosController.COPIA, prova.id())
                .header("Authorization", bearer(criarAdminLegado().getEmail()))).andExpect(status().isNotFound());
        assertThatThrownBy(() -> jdbc.update("DELETE FROM manifestacao_juridica WHERE id = ?", prova.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE documento_juridico SET conteudo = 'outro' WHERE id = ?",
                prova.documento().id())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void doisPedidosConcorrentesCriamUmaTentativaETresManifestacoes() throws Exception {
        var admin = operador(criarAdminLegado());
        simularStripe(admin);
        var entrouNoProvedor = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        when(stripe.criarSessao(any(), eq(admin.empresaId()), eq(cliente(admin)), eq(PRECO), any(), any()))
                .thenAnswer(chamada -> {
                    entrouNoProvedor.countDown();
                    assertThat(liberar.await(10, TimeUnit.SECONDS)).isTrue();
                    return sessao(admin, chamada.getArgument(0), "open", null, chamada.getArgument(5));
                });
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var primeiro = workers.submit(() -> checkout.contratar(admin, DocumentosJuridicosFixture.contratacao()));
            try {
                assertThat(entrouNoProvedor.await(10, TimeUnit.SECONDS)).isTrue();
                assertThat(workers.submit(() -> checkout.contratar(admin, DocumentosJuridicosFixture.contratacao()))
                        .get(10, TimeUnit.SECONDS)).isNull();
                assertThat(juridico.listar(admin, 0, 20).content()).hasSize(3)
                        .allSatisfy(prova -> assertThat(prova.tentativaId()).isNotNull());
            } finally {
                liberar.countDown();
            }
            assertThat(primeiro.get(10, TimeUnit.SECONDS).url()).isEqualTo(URL);
        }
        verify(stripe, times(1)).criarSessao(any(), eq(admin.empresaId()), eq(cliente(admin)), eq(PRECO), any(), any());
    }

    @Test
    void legadoAbreComAceiteAtualRetomaSemDuplicarERecontratacaoExigeNovaProva() {
        var admin = operador(criarAdminLegado());
        simularStripe(admin);
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        verify(stripe, never()).criarCliente(any(), any());
        UUID legada = tx.execute(status -> {
            Assinatura assinatura = assinaturas.bloquear(admin.empresaId()).orElseThrow();
            return tentativas.save(new TentativaCheckout(assinatura, clock.instant(), false, PRECO, ModoCheckout.HOSPEDADO))
                    .getId();
        });
        assertThat(juridico.listar(admin, 0, 20).content()).isEmpty();
        when(stripe.criarSessao(eq(legada), eq(admin.empresaId()), eq(cliente(admin)), eq(PRECO), any(), any()))
                .thenAnswer(chamada -> sessao(admin, legada, "open", null, chamada.getArgument(5)));
        assertThat(checkout.contratar(admin, DocumentosJuridicosFixture.contratacao()).url()).isEqualTo(URL);
        Instant fim = clock.instant().plusSeconds(600);
        when(stripe.consultarSessao(idSessao(legada), PRECO)).thenReturn(sessao(admin, legada, "open", null, fim));
        assertThat(checkout.contratar(admin, null).url()).isEqualTo(URL);
        assertThat(juridico.listar(admin, 0, 20).content()).hasSize(3);
        when(stripe.consultarSessao(idSessao(legada), PRECO))
                .thenReturn(sessao(admin, legada, "complete", "sub_juridico_" + legada, fim));
        assertThat(checkout.contratar(admin, null)).isNull();
        tx.executeWithoutResult(status -> assinaturas.bloquear(admin.empresaId()).orElseThrow()
                .aplicarCicloStripe(null, null, false, null, clock.instant(), false, clock.instant()));

        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        when(stripe.criarSessao(any(), eq(admin.empresaId()), eq(cliente(admin)), eq(PRECO), any(), any()))
                .thenAnswer(chamada -> sessao(admin, chamada.getArgument(0), "open", null, chamada.getArgument(5)));
        assertThat(checkout.contratar(admin, DocumentosJuridicosFixture.contratacao()).url()).isEqualTo(URL);
        var provas = juridico.listar(admin, 0, 20).content();
        assertThat(provas).hasSize(6);
        assertThat(provas.stream().map(prova -> prova.tentativaId()).distinct()).hasSize(2).contains(legada);
    }

    private Usuario criarAdminLegado() {
        return tx.execute(status -> {
            var endereco = new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP");
            var empresa = empresas.save(Empresa.aguardandoAtivacao("Empresa sintética", null, null, endereco));
            assinaturas.save(Assinatura.pendente(empresa));
            return usuarios.save(new Usuario(empresa.getId(), "Admin sintético", UUID.randomUUID() + "@example.invalid",
                    senhas.encode(SENHA), Perfil.ADMIN, null));
        });
    }

    private String bearer(String email) {
        return "Bearer " + auth.loginCobranca(new UsuariosDto.Login(email, SENHA)).accessToken();
    }

    private void simularStripe(Operador admin) {
        when(stripe.habilitado()).thenReturn(true);
        when(stripe.preco()).thenReturn(PRECO);
        when(stripe.criarCliente(eq(admin.empresaId()), any())).thenReturn(cliente(admin));
    }

    private static String cliente(Operador admin) {
        return "cus_" + admin.empresaId();
    }

    private static Operador operador(Usuario usuario) {
        return new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
    }

    private static String idSessao(UUID tentativa) {
        return "cs_test_" + tentativa;
    }

    private static StripeDados.Sessao sessao(Operador admin, UUID tentativa, String estado, String assinatura, Instant fim) {
        return new StripeDados.Sessao(idSessao(tentativa), tentativa, admin.empresaId(), cliente(admin), assinatura,
                PRECO, estado, URL, fim);
    }
}
