package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.CicloStripeService;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import br.com.bossawebsolutions.bwserp.config.CobrancaStripeJob;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import com.stripe.StripeClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"bwserp.juridico.documentos-sinteticos=true", "bwserp.stripe.habilitado=false", "spring.main.log-startup-info=false"})
@ContextConfiguration(initializers = StripeF056Runner.Contexto.class)
@MockitoBean(types = ClienteStripe.class)
@Sql("/documentos-juridicos-sinteticos.sql")
class PostgresCicloStripeF056IT {

    private static final String PRECO = "price_f056";
    private static final String CLIENTE = "cus_f056";
    private static final String SUBSCRICAO = "sub_f056";

    private final Clock seguranca;
    private final StripeF056Runner runner;
    private final CheckoutService checkout;
    private final PlataformaService plataforma;
    private final WebhookStripeService webhook;
    private final ClienteStripe stripe;
    private final JdbcTemplate jdbc;
    private final Operador admin;

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        StripeF056Runner.validarConfiguracao();
        PostgresIntegrationTestSupport.configurePostgres(propriedades);
    }

    @Autowired
    PostgresCicloStripeF056IT(Clock seguranca, @Qualifier("relogioVigencia") Clock vigencia, CheckoutService checkout,
            PlataformaService plataforma, WebhookStripeService webhook, CicloStripeService ciclo, ClienteStripe stripe,
            Optional<StripeClient> sdk, JdbcTemplate jdbc, EmpresaRepository empresas, AssinaturaRepository assinaturas,
            UsuarioRepository usuarios, TransactionTemplate tx) {
        assertThat(sdk).isEmpty();
        this.seguranca = seguranca;
        this.runner = new StripeF056Runner(seguranca, (RelogioVigenciaTeste) vigencia,
                new CobrancaStripeJob(stripe, webhook, checkout, ciclo));
        this.checkout = checkout;
        this.plataforma = plataforma;
        this.webhook = webhook;
        this.stripe = stripe;
        this.jdbc = jdbc;
        this.admin = tx.execute(status -> {
            var empresa = empresas.save(Empresa.aguardandoAtivacao("Empresa de teste 05.6", null, null,
                    new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP")));
            assinaturas.save(Assinatura.pendente(empresa));
            var usuario = usuarios.save(new Usuario(empresa.getId(), "Admin sintético",
                    UUID.randomUUID() + "@example.invalid", "hash-sintetico", Perfil.ADMIN, null));
            return new Operador(usuario.getId(), empresa.getId(), usuario.getPerfil());
        });
    }

    @Test
    void avancaVigenciaEPersisteCheckoutEWebhooksEmUtcReal() {
        Instant antes = seguranca.instant().truncatedTo(ChronoUnit.MICROS);
        Instant inicio = antes.plus(Duration.ofDays(30)).truncatedTo(ChronoUnit.SECONDS);
        Instant renovacao = inicio.plus(Duration.ofDays(31));
        Instant fim = renovacao.plus(Duration.ofDays(30));
        runner.reconciliarEm(inicio);

        var tentativa = new AtomicReference<UUID>();
        var expira = new AtomicReference<Instant>();
        when(stripe.habilitado()).thenReturn(true);
        when(stripe.preco()).thenReturn(PRECO);
        when(stripe.criarCliente(eq(admin.empresaId()), any())).thenReturn(CLIENTE);
        when(stripe.criarSessao(any(), eq(admin.empresaId()), eq(CLIENTE), eq(PRECO), any(), any()))
                .thenAnswer(chamada -> {
                    tentativa.set(chamada.getArgument(0));
                    expira.set(chamada.getArgument(5));
                    return new StripeDados.Sessao("cs_test_f056", tentativa.get(), admin.empresaId(), CLIENTE,
                            SUBSCRICAO, PRECO, "complete", null, expira.get());
                });
        assertThat(checkout.contratar(admin, DocumentosJuridicosFixture.contratacao())).isNull();
        assertThat(tentativa.get()).isNotNull();
        var inicioCheckout = jdbc.queryForObject("select iniciada_em from tentativa_checkout where id = ?",
                OffsetDateTime.class, tentativa.get()).toInstant();
        assertThat(inicioCheckout).isBetween(antes, seguranca.instant());
        Instant expiraPersistido = inicioCheckout.plus(Duration.ofHours(23));
        assertThat(expira.get()).isBetween(expiraPersistido.minusNanos(1000), expiraPersistido.plusNanos(1000))
                .isBefore(inicio);

        pagar("in_f056_primeira", tentativa.get(), inicio, renovacao, null);
        pagar("in_f056_renovacao", tentativa.get(), renovacao, fim, renovacao);
        var assinatura = plataforma.consultarPropria(admin);
        assertThat(assinatura.pagoAte()).isEqualTo(fim);
        assertThat(assinatura.elegivel()).isTrue();
    }

    private void pagar(String fatura, UUID tentativa, Instant inicio, Instant fim, Instant pagoAteAnterior) {
        String evento = "evt_" + fatura;
        var assinatura = new StripeDados.Assinatura(SUBSCRICAO, tentativa, admin.empresaId(), CLIENTE, PRECO,
                "active", fatura, null, null, false);
        when(stripe.verificarEvento(any(), eq("assinatura-simulada")))
                .thenReturn(new StripeDados.Evento(evento, "invoice.paid", fatura));
        when(stripe.assinaturaDaFatura(fatura)).thenReturn(SUBSCRICAO);
        when(stripe.consultarAssinatura(SUBSCRICAO)).thenReturn(assinatura);
        when(stripe.consultarCiclo(assinatura, inicio, pagoAteAnterior))
                .thenReturn(new StripeDados.Ciclo(new StripeDados.Cobertura(fatura, inicio, fim), false));

        Instant antes = seguranca.instant().truncatedTo(ChronoUnit.MICROS);
        webhook.receber(new byte[0], "assinatura-simulada");
        runner.reconciliarEm(inicio);
        var recebido = jdbc.queryForObject("select recebido_em from evento_stripe where evento_id = ?",
                OffsetDateTime.class, evento);
        var concluido = jdbc.queryForObject("select concluido_em from evento_stripe where evento_id = ?",
                OffsetDateTime.class, evento);
        assertThat(recebido).isNotNull();
        assertThat(concluido).isNotNull();
        assertThat(recebido.toInstant()).isBetween(antes, concluido.toInstant());
        assertThat(concluido.toInstant()).isBetween(recebido.toInstant(), seguranca.instant()).isBefore(inicio);
    }
}
