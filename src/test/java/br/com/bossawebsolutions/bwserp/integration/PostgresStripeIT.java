package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.CicloStripeService;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(PostgresSessionIT.Tempo.class)
@MockitoBean(types = ClienteStripe.class)
class PostgresStripeIT extends PostgresIntegrationTestSupport {

    private static final String PRECO = "price_sintetico";
    private static final String URL = "https://checkout.stripe.com/sintetico";

    private final CheckoutService checkout;
    private final CicloStripeService ciclo;
    private final PlataformaService plataforma;
    private final WebhookStripeService webhook;
    private final ClienteStripe stripe;
    private final EmpresaRepository empresas;
    private final AssinaturaRepository assinaturas;
    private final JdbcTemplate jdbc;
    private final PostgresSessionIT.Relogio clock;
    private final TransactionTemplate tx;

    @Autowired
    PostgresStripeIT(CheckoutService checkout, CicloStripeService ciclo, PlataformaService plataforma,
            WebhookStripeService webhook, ClienteStripe stripe, EmpresaRepository empresas,
            AssinaturaRepository assinaturas, JdbcTemplate jdbc, PostgresSessionIT.Relogio clock,
            TransactionTemplate tx) {
        this.checkout = checkout;
        this.ciclo = ciclo;
        this.plataforma = plataforma;
        this.webhook = webhook;
        this.stripe = stripe;
        this.empresas = empresas;
        this.assinaturas = assinaturas;
        this.jdbc = jdbc;
        this.clock = clock;
        this.tx = tx;
    }

    @BeforeEach
    void configurarStripeSimulado() {
        when(stripe.habilitado()).thenReturn(true);
        when(stripe.preco()).thenReturn(PRECO);
    }

    @Test
    void chamadaConcorrenteReservaUmaTentativaERecuperaRespostaPerdidaComMesmaChave() throws Exception {
        Operador admin = cadastrar();
        String cliente = "cus_concorrente";
        UUID empresa = admin.empresaId();
        var bloqueando = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var tentativa = new AtomicReference<UUID>();
        var chave = new AtomicReference<String>();

        when(stripe.criarCliente(eq(empresa), any())).thenReturn(cliente);
        when(stripe.criarSessao(any(), eq(empresa), eq(cliente), eq(PRECO), any(), any())).thenAnswer(invocacao -> {
            UUID id = invocacao.getArgument(0);
            String idempotencia = invocacao.getArgument(4);
            Instant fim = invocacao.getArgument(5);
            if (tentativa.compareAndSet(null, id)) {
                chave.set(idempotencia);
                assertThat(jdbc.queryForObject("select estado from tentativa_checkout where id = ?", String.class, id))
                        .isEqualTo("INCERTA");
                bloqueando.countDown();
                assertThat(liberar.await(10, TimeUnit.SECONDS)).isTrue();
                throw new StripeIndisponivelException();
            }
            assertThat(id).isEqualTo(tentativa.get());
            assertThat(idempotencia).isEqualTo(chave.get());
            return sessao("cs_test_concorrente", id, empresa, cliente, "open", null, fim);
        });

        try (var workers = Executors.newFixedThreadPool(2)) {
            var primeira = workers.submit(() -> checkout.contratar(admin));
            try {
                assertThat(bloqueando.await(10, TimeUnit.SECONDS)).isTrue();
                assertThat(workers.submit(() -> checkout.contratar(admin)).get(10, TimeUnit.SECONDS)).isNull();

                var operadorPlataforma = new Operador(UUID.randomUUID(), Empresa.ID_INICIAL, Perfil.SUPER_ADMIN);
                assertThatThrownBy(() -> plataforma.concederVip(operadorPlataforma, empresa, "vip-concorrente",
                        new AssinaturaDto.ConcessaoVip("Concessão sintética", null)))
                        .isInstanceOf(RegraException.class);
            } finally {
                liberar.countDown();
            }
            assertThat(primeira.get(10, TimeUnit.SECONDS)).isNull();
        }

        assertThat(checkout.contratar(admin).url()).isEqualTo(URL);
        when(stripe.consultarSessao("cs_test_concorrente", PRECO)).thenReturn(
                sessao("cs_test_concorrente", tentativa.get(), empresa, cliente, "open", null,
                        clock.instant().plus(Duration.ofHours(23))));
        assertThat(checkout.contratar(admin).url()).isEqualTo(URL);
        assertThat(jdbc.queryForObject("select count(*) from tentativa_checkout where id = ?", Long.class,
                tentativa.get())).isEqualTo(1L);
        verify(stripe, times(1)).criarCliente(eq(empresa), any());
        verify(stripe, times(2)).criarSessao(eq(tentativa.get()), eq(empresa), eq(cliente), eq(PRECO), eq(chave.get()), any());

        when(stripe.consultarSessao("cs_test_concorrente", PRECO)).thenReturn(
                sessao("cs_test_concorrente", tentativa.get(), empresa, cliente, "expired", null,
                        clock.instant().minusSeconds(1)));
        assertThat(checkout.contratar(admin)).isNull();
        when(stripe.criarSessao(any(), eq(empresa), eq(cliente), eq(PRECO), any(), any())).thenAnswer(invocacao ->
                sessao("cs_test_nova", invocacao.getArgument(0), empresa, cliente, "open", null, invocacao.getArgument(5)));
        assertThat(checkout.contratar(admin).url()).isEqualTo(URL);
        verify(stripe, times(1)).criarCliente(eq(empresa), any());
    }

    @Test
    void eventosDuraveisAtivamApenasAposCorrelacaoEHistoricoNaoAlteraNovaAssinatura() {
        Operador admin = cadastrar();
        Operador outro = cadastrar();
        UUID empresa = admin.empresaId();
        String cliente = "cus_ciclo";
        var tentativa = new AtomicReference<UUID>();
        var plataformaOp = new Operador(UUID.randomUUID(), Empresa.ID_INICIAL, Perfil.SUPER_ADMIN);
        long mrrInicial = plataforma.receitaRecorrente(plataformaOp).receitaMensalRecorrenteContratadaCentavos();
        when(stripe.criarCliente(eq(empresa), any())).thenReturn(cliente);
        when(stripe.criarSessao(any(), eq(empresa), eq(cliente), eq(PRECO), any(), any())).thenAnswer(invocacao -> {
            tentativa.set(invocacao.getArgument(0));
            return sessao("cs_test_ciclo", tentativa.get(), empresa, cliente, "open", null, invocacao.getArgument(5));
        });
        assertThat(checkout.contratar(admin)).isNotNull();
        assertThat(local(empresa).getEmpresa().isAtivacaoPendente()).isTrue();

        String externa = "sub_ciclo";
        Instant inicio = clock.instant();
        Instant fim = inicio.plus(Duration.ofDays(31));
        var remota = remota(externa, tentativa.get(), empresa, cliente, null, null);
        when(stripe.assinaturaDaFatura("in_primeira")).thenReturn(externa);
        when(stripe.consultarAssinatura(externa)).thenReturn(remota);
        when(stripe.verificarEvento(any(), eq("fatura"))).thenReturn(new StripeDados.Evento("evt_fatura", "invoice.paid", "in_primeira"));
        webhook.receber(new byte[0], "fatura");
        webhook.receber(new byte[0], "fatura");
        assertThat(webhook.processarProximo()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from evento_stripe where evento_id = 'evt_fatura'", Long.class))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select concluido_em is null from evento_stripe where evento_id = 'evt_fatura'",
                Boolean.class)).isTrue();

        when(stripe.consultarSessao("cs_test_ciclo", null)).thenReturn(
                sessao("cs_test_ciclo", tentativa.get(), empresa, cliente, "complete", externa, inicio.plusSeconds(900)));
        when(stripe.verificarEvento(any(), eq("checkout"))).thenReturn(
                new StripeDados.Evento("evt_checkout", "checkout.session.completed", "cs_test_ciclo"));
        webhook.receber(new byte[0], "checkout");
        assertThat(webhook.processarProximo()).isTrue();
        assertThat(local(empresa).getEmpresa().isAtivacaoPendente()).isTrue();

        clock.avancar(Duration.ofMinutes(2));
        when(stripe.consultarCiclo(eq(remota), any(), any())).thenReturn(
                new StripeDados.Ciclo(new StripeDados.Cobertura("in_primeira", inicio, fim), false));
        assertThat(webhook.processarProximo()).isTrue();
        assertThat(local(empresa).elegivel(clock.instant())).isTrue();
        assertThat(local(outro.empresaId()).getEmpresa().isAtivacaoPendente()).isTrue();
        assertThat(plataforma.receitaRecorrente(plataformaOp).receitaMensalRecorrenteContratadaCentavos())
                .isEqualTo(mrrInicial + 990);
        assertThatThrownBy(() -> checkout.contratar(admin)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> checkout.portal(outro)).isInstanceOf(RegraException.class);
        when(stripe.criarPortal(empresa, cliente)).thenReturn("https://billing.stripe.com/sintetico");
        assertThat(checkout.portal(admin).url()).startsWith("https://billing.stripe.com/");

        var terminal = remota(externa, tentativa.get(), empresa, cliente, fim, fim);
        when(stripe.consultarAssinatura(externa)).thenReturn(terminal);
        when(stripe.consultarCiclo(eq(terminal), any(), any())).thenReturn(new StripeDados.Ciclo(null, false));
        clock.avancar(Duration.between(clock.instant(), fim));
        ciclo.reconciliar(empresa);
        assertThat(local(empresa).situacaoEm(clock.instant())).isEqualTo(SituacaoAssinatura.CANCELADA);
        assertThat(plataforma.receitaRecorrente(plataformaOp).receitaMensalRecorrenteContratadaCentavos())
                .isEqualTo(mrrInicial);

        when(stripe.criarSessao(any(), eq(empresa), eq(cliente), eq(PRECO), any(), any())).thenAnswer(invocacao ->
                sessao("cs_test_recontratada", invocacao.getArgument(0), empresa, cliente, "complete", "sub_nova",
                        invocacao.getArgument(5)));
        assertThat(checkout.contratar(admin)).isNull();
        assertThat(ciclo.reconciliarEvento("invoice.paid", "in_primeira")).isTrue();
        assertThat(local(empresa).getStripeSubscriptionId()).isEqualTo("sub_nova");
        assertThat(local(empresa).getPagoAte()).isNull();
        assertThat(local(empresa).getEmpresa().isAtivo()).isTrue();
    }

    private Operador cadastrar() {
        return tx.execute(status -> {
            Empresa empresa = empresas.save(Empresa.aguardandoAtivacao("Empresa sintética", null, null,
                    new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP")));
            assinaturas.save(Assinatura.pendente(empresa));
            return new Operador(UUID.randomUUID(), empresa.getId(), Perfil.ADMIN);
        });
    }

    private Assinatura local(UUID empresa) {
        return assinaturas.findByEmpresaId(empresa).orElseThrow();
    }

    private StripeDados.Sessao sessao(String id, UUID tentativa, UUID empresa, String cliente, String estado,
            String assinatura, Instant fim) {
        return new StripeDados.Sessao(id, tentativa, empresa, cliente, assinatura, PRECO, estado, URL, fim);
    }

    private StripeDados.Assinatura remota(String id, UUID tentativa, UUID empresa, String cliente,
            Instant cancelamento, Instant encerramento) {
        return new StripeDados.Assinatura(id, tentativa, empresa, cliente, PRECO, encerramento == null ? "active" : "canceled",
                "in_primeira", cancelamento, encerramento, false);
    }
}
