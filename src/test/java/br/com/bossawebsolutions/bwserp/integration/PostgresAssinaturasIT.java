package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto.ConcessaoVip;
import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto.RevogacaoVip;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.BootstrapSuperAdminService;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(PostgresSessionIT.Tempo.class)
@TestMethodOrder(OrderAnnotation.class)
class PostgresAssinaturasIT extends PostgresIntegrationTestSupport {

    private static final String API = "/api/v1";
    private static final String EMAIL_1 = "plataforma-um@example.invalid";
    private static final String EMAIL_2 = "plataforma-dois@example.invalid";
    private static final String SENHA = "senha-assinaturas-sintetica";
    private static final String MOTIVO = "Validação sintética de gratuidade";

    private final AuthService auth;
    private final BootstrapSuperAdminService bootstrap;
    private final PlataformaService plataforma;
    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final AssinaturaRepository assinaturas;
    private final PasswordEncoder encoder;
    private final JwtDecoder decoder;
    private final PostgresSessionIT.Relogio clock;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final MockMvc mvc;

    @Autowired
    PostgresAssinaturasIT(AuthService auth, BootstrapSuperAdminService bootstrap, PlataformaService plataforma,
            UsuarioService usuarioService, UsuarioRepository usuarios, EmpresaRepository empresas,
            AssinaturaRepository assinaturas, PasswordEncoder encoder, JwtDecoder decoder,
            PostgresSessionIT.Relogio clock, JdbcTemplate jdbc, TransactionTemplate tx, MockMvc mvc) {
        this.auth = auth;
        this.bootstrap = bootstrap;
        this.plataforma = plataforma;
        this.usuarioService = usuarioService;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.assinaturas = assinaturas;
        this.encoder = encoder;
        this.decoder = decoder;
        this.clock = clock;
        this.jdbc = jdbc;
        this.tx = tx;
        this.mvc = mvc;
    }

    @Test
    @Order(1)
    void bootstrapConcorrenteRejeitaColisaoPreservaSenhaEProtegeIdentidades() throws Exception {
        var colisao = usuarios.saveAndFlush(new Usuario(ID_INICIAL, "Colisão sintética", EMAIL_2,
                encoder.encode(SENHA), Perfil.ADMIN, null));
        assertThatThrownBy(() -> provisionar(SENHA)).isInstanceOf(IllegalStateException.class);
        assertThat(usuarios.findByEmail(EMAIL_1)).isEmpty();
        assertThat(usuarios.findById(colisao.getId()).orElseThrow().getPerfil()).isEqualTo(Perfil.ADMIN);
        usuarios.deleteById(colisao.getId());

        concorrentes(() -> provisionar(SENHA), () -> provisionar(SENHA));
        provisionar("senha-diferente-sintetica");
        assertThat(jdbc.queryForObject("select count(*) from usuario where perfil = 'SUPER_ADMIN'",
                Integer.class)).isEqualTo(2);

        var permanente = usuarios.findByEmail(EMAIL_1).orElseThrow();
        assertThat(permanente.getEmpresaId()).isEqualTo(ID_INICIAL);
        assertThat(encoder.matches(SENHA, permanente.getSenhaHash())).isTrue();
        assertThat(auth.login(new UsuariosDto.Login(EMAIL_2, SENHA)).token().usuario().perfil())
                .isEqualTo(Perfil.SUPER_ADMIN);

        var admin = usuarios.findByEmail(adminEmail()).orElseThrow();
        var op = new Operador(admin.getId(), ID_INICIAL, Perfil.ADMIN);
        assertThatThrownBy(() -> usuarioService.editar(op, permanente.getId(),
                new UsuariosDto.Editar(null, Perfil.ADMIN, false))).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> usuarioService.criar(op,
                new UsuariosDto.Criar("Reserva sintética", EMAIL_1.toUpperCase(java.util.Locale.ROOT), SENHA,
                        Perfil.VENDEDOR))).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> jdbc.update("delete from usuario where id = ?", permanente.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update usuario set ativo = false where id = ?", permanente.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Order(2)
    void plataformaCobrancaEOperacaoComercialTemAutorizacoesDistintas() throws Exception {
        var pendente = criarConta(Perfil.ADMIN, true);
        var outro = criarConta(Perfil.ADMIN, false);
        var vendedor = usuarios.saveAndFlush(new Usuario(pendente.getEmpresaId(), "Vendedor sintético", email(),
                encoder.encode(SENHA), Perfil.VENDEDOR, null));
        assertThatThrownBy(() -> login(pendente)).isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> auth.loginCobranca(new UsuariosDto.Login(vendedor.getEmail(), SENHA)))
                .isInstanceOf(AutenticacaoException.class);

        var tokenCobranca = mvc.perform(post(API + "/assinatura/acesso").contentType("application/json")
                .content("{\"email\":\"" + pendente.getEmail() + "\",\"senha\":\"" + SENHA + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresIn").value(300))
                .andExpect(result -> assertThat(result.getResponse().getHeaders("Set-Cookie")).isEmpty())
                .andReturn().getResponse().getContentAsString();
        var cobranca = new tools.jackson.databind.json.JsonMapper().readTree(tokenCobranca).get("accessToken").asText();
        var tenant = pendente.getEmpresaId().toString();
        mvc.perform(get(API + "/assinatura").header("Authorization", bearer(cobranca))
                .param("empresaId", outro.getEmpresaId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.empresaId").value(tenant))
                .andExpect(jsonPath("$.situacao").value("PENDENTE_PAGAMENTO"))
                .andExpect(jsonPath("$.stripeCustomerId").doesNotExist());
        mvc.perform(get(API + "/produtos").header("Authorization", bearer(cobranca)))
                .andExpect(status().isForbidden());
        mvc.perform(get(API + "/plataforma/empresas").header("Authorization", bearer(cobranca)))
                .andExpect(status().isForbidden());

        var tokenComercial = login(outro).token().accessToken();
        mvc.perform(get(API + "/plataforma/empresas").header("Authorization", bearer(tokenComercial)))
                .andExpect(status().isForbidden());
        mvc.perform(get(API + "/assinatura").header("Authorization", bearer(tokenComercial))
                .param("empresaId", tenant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.empresaId").value(outro.getEmpresaId().toString()));

        var tokenPlataforma = auth.login(new UsuariosDto.Login(EMAIL_1, SENHA)).token().accessToken();
        mvc.perform(get(API + "/plataforma/empresas").header("Authorization", bearer(tokenPlataforma))
                .param("modalidade", "COMERCIAL").param("situacao", "PENDENTE_PAGAMENTO").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.content[0].situacao").value("PENDENTE_PAGAMENTO"));
        mvc.perform(get(API + "/plataforma/indicadores").header("Authorization", bearer(tokenPlataforma)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.modalidade == 'INTERNA')].total").value(contains(1)));
        mvc.perform(get(API + "/produtos").header("Authorization", bearer(tokenPlataforma))
                .param("empresaId", tenant)).andExpect(status().isForbidden());

        jdbc.update("update sessao set revogada_em = ? where id = ?", Timestamp.from(clock.instant()), sid(cobranca));
        mvc.perform(get(API + "/assinatura").header("Authorization", bearer(cobranca)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(3)
    void vipAtivaAtomicamenteExpiraSemSchedulerEReativacaoExigeLoginNovo() throws Exception {
        var titular = criarConta(Perfil.ADMIN, true);
        UUID empresa = titular.getEmpresaId();
        var op = plataforma();
        var fim = clock.instant().plusSeconds(60);
        var temporaria = new ConcessaoVip(MOTIVO, fim);
        concorrentes(() -> plataforma.concederVip(op, empresa, "temporaria", temporaria),
                () -> plataforma.concederVip(op, empresa, "temporaria", temporaria));
        assertThat(auditorias(empresa, "CONCEDER_VIP")).isOne();
        assertThat(empresas.findById(empresa).orElseThrow().isAtivo()).isTrue();
        assertThat(empresas.findById(empresa).orElseThrow().isAtivacaoPendente()).isFalse();
        var anterior = login(titular);
        var sid = sid(anterior.token().accessToken());
        clock.avancar(Duration.ofSeconds(60));
        assertThat(plataforma.consultar(op, empresa).situacao().name()).isEqualTo("SEM_COBERTURA");
        assertThatThrownBy(() -> login(titular)).isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> auth.autenticar(titular.getId(), sid)).isInstanceOf(AutenticacaoException.class);
        plataforma.registrarExpiracoesVip();
        plataforma.registrarExpiracoesVip();
        assertThat(auditorias(empresa, "EXPIRAR_VIP")).isOne();

        plataforma.concederVip(op, empresa, "permanente", new ConcessaoVip(MOTIVO, null));
        assertThatThrownBy(() -> auth.refresh(anterior.refreshToken())).isInstanceOf(AutenticacaoException.class);
        var nova = login(titular);
        assertThatThrownBy(() -> plataforma.revogarVip(op, empresa, "permanente", new RevogacaoVip(MOTIVO)))
                .isInstanceOf(RegraException.class);
        plataforma.revogarVip(op, empresa, "revogacao", new RevogacaoVip(MOTIVO));
        assertThat(auditorias(empresa, "REVOGAR_VIP")).isOne();
        assertThatThrownBy(() -> auth.refresh(nova.refreshToken())).isInstanceOf(AutenticacaoException.class);
        assertThat(usuarios.findById(titular.getId())).isPresent();
    }

    @Test
    @Order(4)
    void carenciaTerminaEm72HorasECancelamentoVoluntarioTerminaComCobertura() {
        var titular = criarConta(Perfil.ADMIN, false);
        var fim = clock.instant().plusSeconds(1);
        jdbc.update("""
                update assinatura set situacao = 'INADIMPLENTE', pago_ate = ?, carencia_ate = ?
                where empresa_id = ?
                """, Timestamp.from(fim), Timestamp.from(fim.plus(Duration.ofHours(72))), titular.getEmpresaId());
        clock.avancar(Duration.ofHours(72));
        var carencia = login(titular);
        clock.avancar(Duration.ofSeconds(1));
        assertThatThrownBy(() -> auth.refresh(carencia.refreshToken())).isInstanceOf(AutenticacaoException.class);

        fim = clock.instant().plusSeconds(30);
        jdbc.update("""
                update assinatura set situacao = 'ATIVA', carencia_ate = null, pago_ate = ?, cancelamento_agendado_em = ?
                where empresa_id = ?
                """, Timestamp.from(fim), Timestamp.from(fim), titular.getEmpresaId());
        var voluntaria = login(titular);
        clock.avancar(Duration.ofSeconds(30));
        assertThatThrownBy(() -> auth.autenticar(titular.getId(), sid(voluntaria.token().accessToken())))
                .isInstanceOf(AutenticacaoException.class);
    }

    @Test
    @Order(5)
    void vipRejeitaCobrancaOuCheckoutIncertoSemAuditoriaDeSucesso() {
        var titular = criarConta(Perfil.ADMIN, true);
        UUID empresa = titular.getEmpresaId();
        var op = plataforma();
        UUID id = assinaturas.findByEmpresaId(empresa).orElseThrow().getId();
        jdbc.update("insert into tentativa_checkout (id, assinatura_id, chave_idempotencia, estado) values (?, ?, ?, 'INCERTA')",
                UUID.randomUUID(), id, UUID.randomUUID().toString());
        assertThatThrownBy(() -> plataforma.concederVip(op, empresa, "checkout", new ConcessaoVip(MOTIVO, null)))
                .isInstanceOf(RegraException.class);
        jdbc.update("""
                update tentativa_checkout set estado = 'ENCERRADA', stripe_subscription_id = ? where assinatura_id = ?
                """, "sub_sintetica_" + id, id);
        assertThatThrownBy(() -> plataforma.concederVip(op, empresa, "checkout-vinculado",
                new ConcessaoVip(MOTIVO, null))).isInstanceOf(RegraException.class);
        jdbc.update("update tentativa_checkout set stripe_subscription_id = null where assinatura_id = ?", id);
        jdbc.update("update assinatura set stripe_customer_id = ? where id = ?", "cus_sintetico_" + id, id);
        assertThatThrownBy(() -> plataforma.concederVip(op, empresa, "stripe", new ConcessaoVip(MOTIVO, null)))
                .isInstanceOf(RegraException.class);
        assertThat(auditorias(empresa, "CONCEDER_VIP")).isZero();
        assertThat(empresas.findById(empresa).orElseThrow().isAtivacaoPendente()).isTrue();
    }

    private Usuario criarConta(Perfil perfil, boolean pendente) {
        return tx.execute(status -> {
            Empresa empresa = pendente ? Empresa.aguardandoAtivacao("Pendente sintética", null, null,
                    new EnderecoCadastral("01000000", "Rua Sintética", "1", null, "Bairro", "Cidade", "SP"))
                    : new Empresa("Ativa sintética");
            empresas.saveAndFlush(empresa);
            if (pendente) {
                assinaturas.save(Assinatura.pendente(empresa));
            } else {
                PostgresFixtures.cobrirEmpresa(jdbc, empresa.getId());
            }
            return usuarios.saveAndFlush(new Usuario(empresa.getId(), "Operador sintético", email(),
                    encoder.encode(SENHA), perfil, null));
        });
    }

    private void provisionar(String senha) {
        bootstrap.provisionar(
                new UsuariosDto.Criar("Plataforma Um Sintética", EMAIL_1, senha, Perfil.SUPER_ADMIN),
                new UsuariosDto.Criar("Plataforma Dois Sintética", EMAIL_2, senha, Perfil.SUPER_ADMIN));
    }

    private Operador plataforma() {
        var usuario = usuarios.findByEmail(EMAIL_1).orElseThrow();
        return new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
    }

    private SessaoEmitida login(Usuario titular) {
        return auth.login(new UsuariosDto.Login(titular.getEmail(), SENHA));
    }

    private UUID sid(String access) {
        return UUID.fromString(decoder.decode(access).getClaimAsString("sid"));
    }

    private int auditorias(UUID empresa, String operacao) {
        return jdbc.queryForObject("select count(*) from auditoria_administrativa where empresa_id = ? and operacao = ?",
                Integer.class, empresa, operacao);
    }

    private static String email() {
        return UUID.randomUUID() + "@example.invalid";
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static void concorrentes(Runnable primeiro, Runnable segundo) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var prontos = new CountDownLatch(2);
        var iniciar = new CountDownLatch(1);
        try {
            var um = executor.submit(() -> executar(prontos, iniciar, primeiro));
            var dois = executor.submit(() -> executar(prontos, iniciar, segundo));
            assertThat(prontos.await(10, TimeUnit.SECONDS)).isTrue();
            iniciar.countDown();
            um.get(15, TimeUnit.SECONDS);
            dois.get(15, TimeUnit.SECONDS);
        } finally {
            iniciar.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static void executar(CountDownLatch prontos, CountDownLatch iniciar, Runnable tarefa) {
        prontos.countDown();
        try {
            if (!iniciar.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Prazo de início da operação concorrente excedido.");
            }
            tarefa.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Operação concorrente interrompida.");
        }
    }
}
