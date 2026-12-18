package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.ArrependimentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ArrependimentoService;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.BootstrapSuperAdminService;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.web.controller.ArrependimentoController;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"bwserp.stripe.habilitado=false",
        "spring.datasource.hikari.connection-init-sql=SET statement_timeout = '8s'"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class PostgresArrependimentoIT extends PostgresIntegrationTestSupport {

    private static final String SENHA = "Senha1!synthetic";
    private static final String PRECO = "price_sintetico";
    private static final String EMAIL_PLATAFORMA = "administracao.arrependimento@example.invalid";

    private final ArrependimentoService service;
    private final AuthService auth;
    private final BootstrapSuperAdminService bootstrap;
    private final EmpresaRepository empresas;
    private final AssinaturaRepository assinaturas;
    private final UsuarioRepository usuarios;
    private final TentativaCheckoutRepository tentativas;
    private final PasswordEncoder senhas;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final MockMvc mvc;

    @Autowired
    PostgresArrependimentoIT(ArrependimentoService service, AuthService auth, BootstrapSuperAdminService bootstrap,
            EmpresaRepository empresas, AssinaturaRepository assinaturas, UsuarioRepository usuarios,
            TentativaCheckoutRepository tentativas, PasswordEncoder senhas, TransactionTemplate tx,
            JdbcTemplate jdbc, MockMvc mvc) {
        this.service = service;
        this.auth = auth;
        this.bootstrap = bootstrap;
        this.empresas = empresas;
        this.assinaturas = assinaturas;
        this.usuarios = usuarios;
        this.tentativas = tentativas;
        this.senhas = senhas;
        this.tx = tx;
        this.jdbc = jdbc;
        this.mvc = mvc;
    }

    @Test
    void confirmaComAcessoRestritoEIsolaContratacaoEProtocolo() throws Exception {
        var titular = criarContratante();
        var outro = criarContratante();
        String bearer = bearer(titular.admin());
        String outroBearer = bearer(outro.admin());

        mvc.perform(get(ArrependimentoController.CONTRATACOES).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].tentativaId").value(titular.tentativaId().toString()));
        mvc.perform(post(ArrependimentoController.ROTA).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(pedido(titular)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.situacao").value("RECEBIDA"));

        var protocolo = service.listarProprias(operador(titular.admin()), 0, 20).content().getFirst().protocolo();
        mvc.perform(post(ArrependimentoController.ROTA).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(pedido(titular)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.protocolo").value(protocolo.toString()));
        mvc.perform(post(ArrependimentoController.ROTA).header("Authorization", outroBearer)
                .contentType(MediaType.APPLICATION_JSON).content(pedido(titular))).andExpect(status().isNotFound());
        mvc.perform(get(ArrependimentoController.PROTOCOLO, protocolo).header("Authorization", outroBearer))
                .andExpect(status().isNotFound());
        assertThat(service.listarProprias(operador(outro.admin()), 0, 20).content()).isEmpty();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO solicitacao_arrependimento
                    (id, empresa_id, solicitante_id, assinatura_id, tentativa_id, created_at, situacao)
                VALUES (?, ?, ?, ?, ?, now(), 'RECEBIDA')
                """, UUID.randomUUID(), titular.admin().getEmpresaId(), titular.admin().getId(),
                titular.assinaturaId(), outro.tentativaId())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void concorrenciaReutilizaProtocoloDeContratacaoAntigaERegistraUmaConclusao() throws Exception {
        var titular = criarContratante();
        Operador primeiro = operador(titular.admin());
        Operador segundo = operador(criarAdmin(primeiro.empresaId()));
        var entradas = concorrer(() -> service.solicitar(primeiro, titular.tentativaId()),
                () -> service.solicitar(segundo, titular.tentativaId()));
        assertThat(entradas).extracting(Resultado::repetido).containsExactlyInAnyOrder(false, true);
        assertThat(entradas).extracting(r -> r.valor().protocolo()).containsOnly(entradas.getFirst().valor().protocolo());
        UUID protocolo = entradas.getFirst().valor().protocolo();

        Operador plataforma = plataforma();
        assertThat(service.listarAdministrativas(plataforma, SituacaoArrependimento.RECEBIDA, 0, 100).content())
                .anySatisfy(linha -> assertThat(linha.solicitacao().protocolo()).isEqualTo(protocolo));
        assertThatThrownBy(() -> service.iniciarAnalise(primeiro, protocolo)).isInstanceOf(RegraException.class);
        var analise = service.iniciarAnalise(plataforma, protocolo);
        assertThat(analise.analistaId()).isEqualTo(plataforma.id());
        assertThat(analise.resumo().solicitacao().situacao()).isEqualTo(SituacaoArrependimento.EM_ANALISE);
        assertThat(analise.stripeSubscriptionId()).isEqualTo(titular.stripeSubscriptionId());

        var decisoes = concorrer(
                () -> concluir(plataforma, protocolo, ResultadoArrependimento.ACOLHIDA_COM_REEMBOLSO, "re_SinteticoIT"),
                () -> concluir(plataforma, protocolo, ResultadoArrependimento.NAO_ACOLHIDA, null));
        assertThat(decisoes).containsExactlyInAnyOrder("CONCLUIDA", "SITUACAO_ARREPENDIMENTO_INCOMPATIVEL");
        var detalhe = service.consultarAdministrativa(plataforma, protocolo);
        assertThat(detalhe.concluinteId()).isEqualTo(plataforma.id());
        assertThat(detalhe.resumo().solicitacao().concluidaEm()).isNotNull();
        assertThat(service.consultarPropria(segundo, protocolo)).isEqualTo(detalhe.resumo().solicitacao());
        assertThat(assinaturas.findById(titular.assinaturaId()).orElseThrow().getRevisaoStripe()).isEqualTo(1L);
    }

    private String concluir(Operador plataforma, UUID protocolo, ResultadoArrependimento resultado, String referencia) {
        try {
            return service.concluir(plataforma, protocolo, new ArrependimentoDto.Conclusao(
                    resultado, "Decisão sintética após análise.", referencia)).resumo().solicitacao().situacao().name();
        } catch (RegraException e) {
            return e.code;
        }
    }

    private static <T> List<T> concorrer(Callable<T> primeiro, Callable<T> segundo) throws Exception {
        var inicio = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return primeiro.call();
            });
            var b = pool.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return segundo.call();
            });
            try {
                return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            } finally {
                a.cancel(true);
                b.cancel(true);
                pool.shutdownNow();
            }
        }
    }

    private Contratante criarContratante() {
        return tx.execute(status -> {
            var endereco = new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP");
            var empresa = empresas.save(Empresa.aguardandoAtivacao("Empresa sintética", null, null, endereco));
            var assinatura = assinaturas.save(Assinatura.pendente(empresa));
            var agora = Instant.parse("2020-01-01T12:00:00Z");
            String sufixo = UUID.randomUUID().toString();
            String subscription = "sub_" + sufixo;
            assinatura.vincularClienteStripe("cus_" + sufixo, false);
            assinatura.vincularAssinaturaStripe(subscription, PRECO, agora);
            var tentativa = new TentativaCheckout(assinatura, agora, false, PRECO, ModoCheckout.HOSPEDADO);
            tentativa.encerrar("cs_test_" + sufixo, subscription, agora.plusSeconds(1800));
            tentativas.save(tentativa);
            return new Contratante(criarAdmin(empresa.getId()), assinatura.getId(), tentativa.getId(), subscription);
        });
    }

    private Usuario criarAdmin(UUID empresa) {
        return usuarios.save(new Usuario(empresa, "Admin sintético", UUID.randomUUID() + "@example.invalid",
                senhas.encode(SENHA), Perfil.ADMIN, null));
    }

    private Operador plataforma() {
        bootstrap.provisionar(new UsuariosDto.Criar("Primeira identidade sintética", EMAIL_PLATAFORMA, SENHA, Perfil.SUPER_ADMIN),
                new UsuariosDto.Criar("Segunda identidade sintética", "segunda.arrependimento@example.invalid",
                        SENHA, Perfil.SUPER_ADMIN));
        return operador(usuarios.findByEmail(EMAIL_PLATAFORMA).orElseThrow());
    }

    private String bearer(Usuario admin) {
        return "Bearer " + auth.loginCobranca(new UsuariosDto.Login(admin.getEmail(), SENHA)).accessToken();
    }

    private static String pedido(Contratante contratante) {
        return "{\"tentativaId\":\"" + contratante.tentativaId() + "\"}";
    }

    private static Operador operador(Usuario usuario) {
        return new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
    }

    private record Contratante(Usuario admin, UUID assinaturaId, UUID tentativaId, String stripeSubscriptionId) {
    }
}
