package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.EstadoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class CheckoutServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-16T12:00:00Z");
    private static final String PRECO = "price_sintetico";
    private static final String CLIENTE = "cus_sintetico";
    private static final String URL = "https://checkout.stripe.com/sintetico";

    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);
    private final TentativaCheckoutRepository tentativas = mock(TentativaCheckoutRepository.class);
    private final ClienteStripe stripe = mock(ClienteStripe.class);
    private final AuthService auth = mock(AuthService.class);
    private final DocumentosJuridicosService juridico = mock(DocumentosJuridicosService.class);
    private final Clock clock = mock(Clock.class);
    private final PlatformTransactionManager transacoes = mock(PlatformTransactionManager.class);
    private final CheckoutService checkout = new CheckoutService(assinaturas, tentativas, mock(PlataformaService.class),
            stripe, auth, juridico, clock, clock, transacoes);
    private final Empresa empresa = new Empresa("Empresa sintética");
    private final Operador admin = new Operador(UUID.randomUUID(), empresa.getId(), Perfil.ADMIN);
    private final Assinatura assinatura = Assinatura.pendente(empresa);
    private final AtomicReference<TentativaCheckout> salva = new AtomicReference<>();

    @BeforeEach
    void preparar() {
        when(transacoes.getTransaction(any())).thenAnswer(invocacao -> new SimpleTransactionStatus());
        when(clock.instant()).thenReturn(AGORA);
        when(stripe.habilitado()).thenReturn(true);
        when(stripe.preco()).thenReturn(PRECO);
        when(stripe.criarCliente(eq(empresa.getId()), any())).thenReturn(CLIENTE);
        when(assinaturas.bloquear(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(assinaturas.findByEmpresaId(empresa.getId())).thenReturn(Optional.of(assinatura));
        when(tentativas.findByAssinaturaIdAndEstadoIn(eq(assinatura.getId()), anyCollection())).thenAnswer(invocacao ->
                Optional.ofNullable(salva.get()).filter(t -> t.getEstado() != EstadoCheckout.ENCERRADA));
        when(tentativas.saveAndFlush(any())).thenAnswer(invocacao -> {
            TentativaCheckout tentativa = invocacao.getArgument(0);
            ReflectionTestUtils.setField(tentativa, "id", UUID.randomUUID());
            salva.set(tentativa);
            return tentativa;
        });
        when(tentativas.findById(any())).thenAnswer(invocacao -> Optional.ofNullable(salva.get()));
    }

    @Test
    void recusaCheckoutHospedadoEElementsAntesDeChamarProvedorQuandoFaltaAceite() {
        doThrow(RegraException.conflito("MANIFESTACOES_OBRIGATORIAS", "Confirme as manifestações."))
                .when(juridico).registrarCheckout(any(), any(), any(), eq(true), eq(false), eq(null));
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");

        // O repositório simulado não aplica o rollback da primeira reserva.
        salva.set(null);
        String token = "s".repeat(43);
        UUID fluxo = UUID.randomUUID();
        prepararElements(token, fluxo);
        assertThatThrownBy(() -> checkout.contratarElements(token, fluxo, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        verify(stripe, never()).verificarPreco(any());
        verify(stripe, never()).criarCliente(any(), any());
    }

    @Test
    void reaproveitaTentativaEChaveAposTimeoutERecuperaCheckoutAbandonado() {
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any()))
                .thenThrow(new StripeIndisponivelException())
                .thenAnswer(invocacao -> sessao("open", null, invocacao.getArgument(5)));

        assertThat(checkout.contratar(admin, null)).isNull();
        assertThat(salva.get().getEstado()).isEqualTo(EstadoCheckout.INCERTA);
        UUID id = salva.get().getId();
        String chave = salva.get().getChaveIdempotencia() + "-session";
        assertThat(checkout.contratar(admin, null).url()).isEqualTo(URL);
        verify(stripe, times(2)).criarSessao(eq(id), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), eq(chave), any());

        when(stripe.consultarSessao("cs_test_sintetica", PRECO)).thenReturn(sessao("open", null, AGORA.plusSeconds(600)));
        assertThat(checkout.contratar(admin, null).url()).isEqualTo(URL);
        assertThat(assinatura.getStripeSubscriptionId()).isNull();
        assertThat(assinatura.elegivel(AGORA)).isFalse();
        verify(stripe, times(1)).criarCliente(eq(empresa.getId()), any());
    }

    @Test
    void reconciliacaoAposJanelaNaoCriaNovaSessaoEPagamentoPendenteImpedeOutraContratacao() {
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any()))
                .thenThrow(new StripeIndisponivelException());
        assertThat(checkout.contratar(admin, null)).isNull();
        Instant maisTarde = AGORA.plus(Duration.ofHours(25));
        when(clock.instant()).thenReturn(maisTarde);
        when(stripe.recuperarSessao(CLIENTE, salva.get().getId(), PRECO))
                .thenReturn(null, sessao("complete", "sub_sintetica", AGORA.plus(Duration.ofHours(23))));

        assertThat(checkout.contratar(admin, null)).isNull();
        assertThat(salva.get().getEstado()).isEqualTo(EstadoCheckout.INCERTA);
        assertThat(checkout.contratar(admin, null)).isNull();
        assertThat(salva.get().getEstado()).isEqualTo(EstadoCheckout.ENCERRADA);
        assertThat(assinatura.elegivel(maisTarde)).isFalse();
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class);
        verify(stripe, times(1)).criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any());
    }

    @Test
    void falhaDePrecoEncerraIntencaoNovaAntesDeQualquerMutacaoExterna() {
        doThrow(new StripeIndisponivelException()).when(stripe).verificarPreco(PRECO);
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(StripeIndisponivelException.class);
        assertThat(salva.get().getEstado()).isEqualTo(EstadoCheckout.ENCERRADA);
        verify(stripe, never()).criarCliente(any(), any());
        verify(stripe, never()).criarSessao(any(), any(), any(), any(), any(), any());
    }

    @Test
    void portalUsaClientePersistidoEGratuidadeVigenteNaoCriaCobranca() {
        assinatura.concederVip(AGORA, null);
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> checkout.portal(admin)).isInstanceOf(RegraException.class);
        verify(stripe, never()).criarCliente(any(), any());

        var empresaComercial = new Empresa("Outro tenant sintético");
        var comercial = Assinatura.pendente(empresaComercial);
        comercial.vincularClienteStripe("cus_outro", false);
        comercial.vincularAssinaturaStripe("sub_outro", PRECO, AGORA);
        when(assinaturas.findByEmpresaId(empresaComercial.getId())).thenReturn(Optional.of(comercial));
        when(stripe.criarPortal(empresaComercial.getId(), "cus_outro")).thenReturn("https://billing.stripe.com/sintetico");

        var outro = new Operador(UUID.randomUUID(), empresaComercial.getId(), Perfil.ADMIN);
        assertThat(checkout.portal(outro).url()).startsWith("https://billing.stripe.com/");
        verify(stripe).criarPortal(empresaComercial.getId(), "cus_outro");
    }

    @Test
    void elementsRecuperaCriacaoIncertaECartaoPodeSerCorrigidoNaMesmaSessao() {
        String token = "s".repeat(43);
        UUID fluxo = UUID.randomUUID();
        prepararElements(token, fluxo);
        Instant fim = AGORA.plusSeconds(600);
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any(),
                eq(ModoCheckout.ELEMENTS))).thenThrow(new StripeIndisponivelException())
                .thenAnswer(invocacao -> elements("open", null, fim));
        assertThat(checkout.consultarContratacao(token, fluxo).estado()).isEqualTo(EstadoContratacao.DISPONIVEL);
        assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
        assertThat(checkout.consultarContratacao(token, fluxo).estado()).isEqualTo(EstadoContratacao.PROCESSANDO);
        assertThatThrownBy(() -> checkout.contratar(admin, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "CHECKOUT_ELEMENTS_EM_ANDAMENTO");

        var resultado = checkout.contratarElements(token, fluxo, null);
        assertThat(resultado.clientSecret()).isEqualTo("segredo_sintetico");
        assertThat(resultado.toString()).doesNotContain("segredo_sintetico");
        var tentativa = salva.get();
        verify(stripe, times(2)).criarSessao(eq(tentativa.getId()), eq(empresa.getId()), eq(CLIENTE), eq(PRECO),
                eq(tentativa.getChaveIdempotencia() + "-session"), any(), eq(ModoCheckout.ELEMENTS));
        assertThat(checkout.consultarContratacao(token, fluxo).estado()).isEqualTo(EstadoContratacao.CHECKOUT_ABERTO);

        when(stripe.consultarSessao("cs_test_sintetica", PRECO))
                .thenReturn(elements("open", null, fim), elements("complete", "sub_sintetica", fim));
        assertThat(checkout.contratarElements(token, fluxo, null)).isEqualTo(resultado);
        assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
        assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
        assertThat(checkout.consultarContratacao(token, fluxo).estado()).isEqualTo(EstadoContratacao.PROCESSANDO);
        assertThat(assinatura.elegivel(AGORA)).isFalse();
        verify(stripe, times(1)).criarCliente(eq(empresa.getId()), any());
    }

    @Test
    void diagnosticoDistingueExpiracaoEPriceDivergentePreservandoRespostaVazia() {
        String propriedade = "bwserp.homologacao.checkout202";
        String anterior = System.getProperty(propriedade);
        var logger = (Logger) LoggerFactory.getLogger("bwserp.homologacao.checkout202");
        Level nivel = logger.getLevel();
        boolean aditivo = logger.isAdditive();
        var captura = new ListAppender<ILoggingEvent>();
        captura.start();
        logger.setLevel(Level.DEBUG);
        logger.setAdditive(false);
        logger.addAppender(captura);
        String token = "s".repeat(43);
        UUID fluxo = UUID.randomUUID();
        prepararElements(token, fluxo);
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any(),
                eq(ModoCheckout.ELEMENTS))).thenAnswer(invocacao -> elements("open", null, AGORA));
        try {
            System.clearProperty(propriedade);
            assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
            assertThat(captura.list).isEmpty();

            System.setProperty(propriedade, "true");
            when(stripe.consultarSessao("cs_test_sintetica", PRECO)).thenReturn(
                    elements("open", null, AGORA),
                    new StripeDados.Sessao("cs_test_sintetica", salva.get().getId(), empresa.getId(), CLIENTE,
                            null, "price_divergente_sigiloso", "open", null, AGORA.plusSeconds(60),
                            ModoCheckout.ELEMENTS, "segredo_sigiloso"));
            assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
            assertThat(checkout.contratarElements(token, fluxo, null)).isNull();
            var mensagens = captura.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
            assertThat(mensagens)
                    .anyMatch(msg -> msg.endsWith("criterio=aplicacao.expiracao_futura resultado=false"))
                    .anyMatch(msg -> msg.endsWith("criterio=aplicacao.customer_corresponde resultado=true"))
                    .anyMatch(msg -> msg.endsWith("criterio=aplicacao.price_corresponde resultado=false"))
                    .anyMatch(msg -> msg.endsWith("etapa=checkout_202 motivo=sem_sessao_utilizavel"));
            assertThat(String.join("\n", mensagens)).doesNotContain(token, fluxo.toString(),
                    "price_divergente_sigiloso", "segredo_sigiloso");

            captura.list.clear();
            when(stripe.live()).thenReturn(true);
            assertThatThrownBy(() -> checkout.contratarElements(token, fluxo, null)).isInstanceOf(RegraException.class);
            assertThat(captura.list).isEmpty();
        } finally {
            if (anterior == null) {
                System.clearProperty(propriedade);
            } else {
                System.setProperty(propriedade, anterior);
            }
            logger.detachAppender(captura);
            logger.setAdditive(aditivo);
            logger.setLevel(nivel);
            captura.stop();
        }
    }

    @Test
    void elementsPreservaCheckoutHospedadoERecusaLeituraCanonicaEmModoIncompativel() {
        String token = "s".repeat(43);
        UUID fluxo = UUID.randomUUID();
        prepararElements(token, fluxo);
        Instant fim = AGORA.plusSeconds(600);
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any()))
                .thenAnswer(invocacao -> sessao("open", null, fim));
        assertThat(checkout.contratar(admin, null).url()).isEqualTo(URL);
        assertThat(checkout.consultarContratacao(token, fluxo).estado()).isEqualTo(EstadoContratacao.CHECKOUT_HOSPEDADO);
        assertThatThrownBy(() -> checkout.contratarElements(token, fluxo, null)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "CHECKOUT_HOSPEDADO_EM_ANDAMENTO");
        when(stripe.consultarSessao("cs_test_sintetica", null)).thenReturn(elements("complete", "sub_sintetica", fim));
        assertThat(checkout.reconciliarEvento("cs_test_sintetica")).isFalse();
        assertThat(assinatura.getStripeSubscriptionId()).isNull();
        assertThat(salva.get().getModoCheckout()).isEqualTo(ModoCheckout.HOSPEDADO);
    }

    @Test
    void elementsRevalidaAcessoAposChamadaAoProvedor() {
        String token = "s".repeat(43);
        UUID fluxo = UUID.randomUUID();
        prepararElements(token, fluxo);
        when(auth.contextoDaContratacao(token, fluxo)).thenReturn(contextoContratacao())
                .thenThrow(new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária."));
        when(stripe.criarSessao(any(), eq(empresa.getId()), eq(CLIENTE), eq(PRECO), any(), any(),
                eq(ModoCheckout.ELEMENTS))).thenAnswer(invocacao -> elements("open", null, AGORA.plusSeconds(600)));
        assertThatThrownBy(() -> checkout.contratarElements(token, fluxo, null))
                .isInstanceOf(AutenticacaoException.class);
        assertThat(salva.get().getEstado()).isEqualTo(EstadoCheckout.ABERTA);
    }

    private void prepararElements(String token, UUID fluxo) {
        when(auth.contextoDaContratacao(token, fluxo)).thenReturn(contextoContratacao());
        when(stripe.elementsHabilitado()).thenReturn(true);
        when(tentativas.findByIdAndAssinaturaEmpresaId(any(), eq(empresa.getId())))
                .thenAnswer(invocacao -> Optional.ofNullable(salva.get()));
    }

    private AuthService.ContextoContratacao contextoContratacao() {
        var usuario = new Usuario(empresa.getId(), "Admin sintético",
                "admin@example.invalid", "hash-sintetico", Perfil.ADMIN, null);
        return new AuthService.ContextoContratacao(usuario, null, assinatura);
    }

    private StripeDados.Sessao elements(String estado, String stripeAssinatura, Instant expiraEm) {
        return new StripeDados.Sessao("cs_test_sintetica", salva.get().getId(), empresa.getId(), CLIENTE,
                stripeAssinatura, PRECO, estado, null, expiraEm, ModoCheckout.ELEMENTS, "segredo_sintetico");
    }

    private StripeDados.Sessao sessao(String estado, String stripeAssinatura, Instant expiraEm) {
        return new StripeDados.Sessao("cs_test_sintetica", salva.get().getId(), empresa.getId(), CLIENTE,
                stripeAssinatura, PRECO, estado, URL, expiraEm);
    }
}
