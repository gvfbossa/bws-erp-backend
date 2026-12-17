package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import br.com.bossawebsolutions.bwserp.config.CobrancaStripeJob;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.AuditoriaAdministrativaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EventoStripeRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class CicloStripeSimuladoTest {

    private static final Instant INICIO = Instant.parse("2027-01-01T12:00:00Z");
    private static final Instant FIM_PRIMEIRO_PERIODO = Instant.parse("2027-02-01T12:00:00Z");
    private static final Instant FIM_SEGUNDO_PERIODO = Instant.parse("2027-03-01T12:00:00Z");
    private static final String PRECO = "price_sintetico";
    private static final String CLIENTE = "cus_sintetico";
    private static final String SUBSCRICAO = "sub_inicial";
    private static final String FATURA_INICIAL = "in_primeira";

    private final Clock relogioReal = Clock.fixed(INICIO, ZoneOffset.UTC);
    private final RelogioVigenciaTeste vigencia = new RelogioVigenciaTeste(INICIO);
    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);
    private final TentativaCheckoutRepository tentativas = mock(TentativaCheckoutRepository.class);
    private final EventoStripeRepository eventos = mock(EventoStripeRepository.class);
    private final ClienteStripe stripe = mock(ClienteStripe.class);
    private final PlatformTransactionManager transacoes = mock(PlatformTransactionManager.class);
    private final PlataformaService plataforma = new PlataformaService(assinaturas,
            mock(AuditoriaAdministrativaRepository.class), vigencia, stripe);
    private final CheckoutService checkout = new CheckoutService(assinaturas, tentativas, plataforma, stripe,
            mock(AuthService.class), mock(DocumentosJuridicosService.class), relogioReal, vigencia, transacoes);
    private final CicloStripeService ciclo = new CicloStripeService(assinaturas, tentativas, stripe, vigencia, transacoes);
    private final WebhookStripeService webhook = new WebhookStripeService(stripe, eventos, checkout, ciclo, relogioReal);
    private final CobrancaStripeJob job = new CobrancaStripeJob(stripe, webhook, checkout, ciclo);
    private final Empresa empresa = Empresa.aguardandoAtivacao("Empresa sintética", null, null,
            new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP"));
    private final Assinatura assinatura = Assinatura.pendente(empresa);
    private final Operador admin = new Operador(UUID.randomUUID(), empresa.getId(), Perfil.ADMIN);
    private final Map<UUID, TentativaCheckout> historico = new HashMap<>();

    @BeforeEach
    void preparar() {
        when(transacoes.getTransaction(any())).thenAnswer(chamada -> new SimpleTransactionStatus());
        when(stripe.habilitado()).thenReturn(true);
        when(stripe.preco()).thenReturn(PRECO);
        when(stripe.criarCliente(eq(empresa.getId()), any())).thenReturn(CLIENTE);
        when(assinaturas.bloquear(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(assinaturas.findByEmpresaId(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(assinaturas.localizarEmpresaStripe(any())).thenAnswer(chamada -> Optional.of(empresa.getId())
                .filter(id -> chamada.getArgument(0).equals(assinatura.getStripeSubscriptionId())));
        when(tentativas.findByAssinaturaIdAndEstadoIn(eq(assinatura.getId()), anyCollection())).thenAnswer(chamada ->
                historico.values().stream().filter(t -> t.getEstado() != EstadoCheckout.ENCERRADA).findFirst());
        when(tentativas.saveAndFlush(any())).thenAnswer(chamada -> {
            TentativaCheckout tentativa = chamada.getArgument(0);
            ReflectionTestUtils.setField(tentativa, "id", UUID.randomUUID());
            historico.put(tentativa.getId(), tentativa);
            return tentativa;
        });
        when(tentativas.findById(any())).thenAnswer(chamada ->
                Optional.ofNullable(historico.get(chamada.getArgument(0))));
        when(tentativas.findByIdAndAssinaturaEmpresaId(any(), eq(empresa.getId()))).thenAnswer(chamada ->
                Optional.ofNullable(historico.get(chamada.getArgument(0))));
        when(tentativas.existsByStripeSubscriptionIdAndAssinaturaEmpresaId(any(), eq(empresa.getId())))
                .thenAnswer(chamada -> historico.values().stream()
                        .anyMatch(t -> chamada.getArgument(0).equals(t.getStripeSubscriptionId())));
    }

    @Test
    void renovaDepoisRespeitaAs72HorasDeCarenciaERegulariza() {
        var tentativa = contratar(SUBSCRICAO);
        pagar(tentativa, FATURA_INICIAL, INICIO, FIM_PRIMEIRO_PERIODO);
        assertThat(plataforma.consultarPropria(admin).elegivel()).isTrue();

        pagar(tentativa, "in_renovacao", FIM_PRIMEIRO_PERIODO, FIM_SEGUNDO_PERIODO);
        assertThat(assinatura.getStripeSubscriptionId()).isEqualTo(SUBSCRICAO);
        assertThat(assinatura.getStripeCustomerId()).isEqualTo(CLIENTE);
        var renovada = plataforma.consultarPropria(admin);
        assertThat(renovada.pagoAte()).isEqualTo(FIM_SEGUNDO_PERIODO);
        assertThat(renovada.elegivel()).isTrue();
        var operadorPlataforma = new Operador(UUID.randomUUID(), Empresa.ID_INICIAL, Perfil.SUPER_ADMIN);
        when(assinaturas.contarComerciaisComCoberturaPaga(FIM_PRIMEIRO_PERIODO)).thenReturn(1L);
        assertThat(plataforma.receitaRecorrente(operadorPlataforma).receitaMensalRecorrenteContratadaCentavos())
                .isEqualTo(990);

        String faturaAberta = "in_falha";
        when(stripe.assinaturaDaFatura(faturaAberta)).thenReturn(SUBSCRICAO);
        projetar(FIM_SEGUNDO_PERIODO, "invoice.payment_failed", faturaAberta,
                remota(tentativa, faturaAberta, "past_due", null, null), new StripeDados.Ciclo(null, true));
        var inadimplente = plataforma.consultarPropria(admin);
        assertThat(inadimplente.situacao()).isEqualTo(SituacaoAssinatura.INADIMPLENTE);
        assertThat(inadimplente.pagoAte()).isEqualTo(FIM_SEGUNDO_PERIODO);
        Instant fimCarencia = FIM_SEGUNDO_PERIODO.plus(Duration.ofHours(72));
        assertThat(inadimplente.carenciaAte()).isEqualTo(fimCarencia);
        vigencia.avancarPara(fimCarencia.minusSeconds(1));
        assertThat(plataforma.consultarPropria(admin).elegivel()).isTrue();
        assertThat(plataforma.receitaRecorrente(operadorPlataforma).receitaMensalRecorrenteContratadaCentavos())
                .isZero();
        verify(assinaturas).contarComerciaisComCoberturaPaga(fimCarencia.minusSeconds(1));
        vigencia.avancarPara(fimCarencia);
        assertThat(plataforma.consultarPropria(admin).elegivel()).isFalse();
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class);
        when(stripe.criarPortal(empresa.getId(), CLIENTE)).thenReturn("https://billing.stripe.com/sintetico");
        assertThat(checkout.portal(admin).url()).startsWith("https://billing.stripe.com/");

        Instant fimRegularizado = Instant.parse("2027-04-01T12:00:00Z");
        projetar(fimCarencia, "invoice.paid", faturaAberta, remota(tentativa, faturaAberta, "active", null, null),
                new StripeDados.Ciclo(new StripeDados.Cobertura(faturaAberta, FIM_SEGUNDO_PERIODO, fimRegularizado),
                        false));
        var regularizada = plataforma.consultarPropria(admin);
        assertThat(regularizada.elegivel()).isTrue();
        assertThat(regularizada.pagoAte()).isEqualTo(fimRegularizado);
        assertThat(regularizada.carenciaAte()).isNull();
        assertThat(regularizada.empresaId()).isEqualTo(empresa.getId());
    }

    @Test
    void reverteAgendamentoERecontrataNoMesmoCustomerAposCancelamentoSemCarencia() {
        var anterior = contratar(SUBSCRICAO);
        pagar(anterior, FATURA_INICIAL, INICIO, FIM_PRIMEIRO_PERIODO);
        var semCobrancaNova = new StripeDados.Ciclo(null, false);
        var agendada = remota(anterior, FATURA_INICIAL, "active", FIM_PRIMEIRO_PERIODO, null);
        String atualizada = "customer.subscription.updated";
        projetar(INICIO.plusSeconds(1), atualizada, SUBSCRICAO, agendada, semCobrancaNova);
        assertThat(plataforma.consultarPropria(admin).cancelamentoAgendadoEm()).isEqualTo(FIM_PRIMEIRO_PERIODO);
        projetar(INICIO.plusSeconds(2), atualizada, SUBSCRICAO,
                remota(anterior, FATURA_INICIAL, "active", null, null), semCobrancaNova);
        assertThat(plataforma.consultarPropria(admin).cancelamentoAgendadoEm()).isNull();
        projetar(FIM_PRIMEIRO_PERIODO.minusSeconds(1), atualizada, SUBSCRICAO, agendada, semCobrancaNova);
        assertThat(plataforma.consultarPropria(admin).elegivel()).isTrue();

        vigencia.avancarPara(FIM_PRIMEIRO_PERIODO);
        assertThat(plataforma.consultarPropria(admin).elegivel()).isFalse();
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class);
        projetar(FIM_PRIMEIRO_PERIODO, "customer.subscription.deleted", SUBSCRICAO,
                remota(anterior, FATURA_INICIAL, "canceled", FIM_PRIMEIRO_PERIODO, FIM_PRIMEIRO_PERIODO),
                semCobrancaNova);
        var cancelada = plataforma.consultarPropria(admin);
        assertThat(cancelada.situacao()).isEqualTo(SituacaoAssinatura.CANCELADA);
        assertThat(cancelada.carenciaAte()).isNull();

        var nova = contratar("sub_nova");
        assertThat(nova.getId()).isNotEqualTo(anterior.getId());
        assertThat(nova.getIniciadaEm()).isEqualTo(INICIO);
        assertThat(ciclo.reconciliarEvento("invoice.paid", FATURA_INICIAL)).isTrue();
        assertThat(assinatura.getStripeSubscriptionId()).isEqualTo("sub_nova");
        assertThat(assinatura.getPagoAte()).isNull();
        pagar(nova, "in_recontratacao", FIM_PRIMEIRO_PERIODO, FIM_SEGUNDO_PERIODO);
        assertThat(plataforma.consultarPropria(admin).elegivel()).isTrue();
        assertThat(assinatura.getStripeCustomerId()).isEqualTo(CLIENTE);
        assertThat(historico).hasSize(2);
        verify(stripe, times(1)).criarCliente(eq(empresa.getId()), any());
    }

    private TentativaCheckout contratar(String idAssinatura) {
        Instant expira = INICIO.plus(Duration.ofHours(23));
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), eq(expira)))
                .thenAnswer(chamada -> new StripeDados.Sessao("cs_test_" + idAssinatura, chamada.getArgument(0),
                        empresa.getId(), CLIENTE, idAssinatura, PRECO, "complete", null, expira));
        assertThat(checkout.contratar(admin, null)).isNull();
        assertThat(assinatura.getStripeSubscriptionId()).isEqualTo(idAssinatura);
        return historico.values().stream().filter(t -> idAssinatura.equals(t.getStripeSubscriptionId()))
                .findFirst().orElseThrow();
    }

    private void pagar(TentativaCheckout tentativa, String fatura, Instant inicio, Instant fim) {
        when(stripe.assinaturaDaFatura(fatura)).thenReturn(tentativa.getStripeSubscriptionId());
        projetar(inicio, "invoice.paid", fatura, remota(tentativa, fatura, "active", null, null),
                new StripeDados.Ciclo(new StripeDados.Cobertura(fatura, inicio, fim), false));
    }

    private StripeDados.Assinatura remota(TentativaCheckout tentativa, String fatura, String estado,
            Instant cancelamento, Instant encerramento) {
        return new StripeDados.Assinatura(tentativa.getStripeSubscriptionId(), tentativa.getId(), empresa.getId(),
                CLIENTE, PRECO, estado, fatura, cancelamento, encerramento, false);
    }

    private void projetar(Instant instante, String tipo, String objeto, StripeDados.Assinatura remota,
            StripeDados.Ciclo dados) {
        var trabalho = new EventoStripeRepository.Trabalho("evt_" + UUID.randomUUID(), tipo, objeto, 1,
                UUID.randomUUID());
        when(stripe.verificarEvento(any(), eq("assinatura-simulada")))
                .thenReturn(new StripeDados.Evento(trabalho.id(), tipo, objeto));
        webhook.receber(new byte[0], "assinatura-simulada");
        verify(eventos).registrar(false, trabalho.id(), tipo, objeto, INICIO);
        when(eventos.reservar(false, INICIO, INICIO.plusSeconds(120)))
                .thenReturn(Optional.of(trabalho)).thenReturn(Optional.empty());
        when(stripe.consultarAssinatura(remota.id())).thenReturn(remota);
        when(stripe.consultarCiclo(remota, instante, assinatura.getPagoAte())).thenReturn(dados);

        vigencia.avancarPara(instante);
        job.reconciliar();
        verify(eventos).concluir(false, trabalho, INICIO);
    }
}
