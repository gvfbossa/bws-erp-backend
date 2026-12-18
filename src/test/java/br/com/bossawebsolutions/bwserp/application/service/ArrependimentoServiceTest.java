package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.SolicitacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SolicitacaoArrependimentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArrependimentoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-18T12:00:00Z");

    private final AuthService auth = mock(AuthService.class);
    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);
    private final TentativaCheckoutRepository tentativas = mock(TentativaCheckoutRepository.class);
    private final SolicitacaoArrependimentoRepository solicitacoes = mock(SolicitacaoArrependimentoRepository.class);
    private final ArrependimentoService service = new ArrependimentoService(auth, assinaturas, tentativas,
            solicitacoes, Clock.fixed(AGORA, ZoneOffset.UTC));

    @Test
    void aceitaContratacaoAntigaEUsaDadosDoOperadorSobLock() {
        Operador admin = operador(Perfil.ADMIN);
        UUID tentativaId = UUID.randomUUID();
        UUID assinaturaId = prepararAssinatura(admin);
        var historico = mock(TentativaCheckout.class);
        when(historico.getIniciadaEm()).thenReturn(Instant.parse("2022-01-01T00:00:00Z"));
        when(historico.getStripeSubscriptionId()).thenReturn("sub_Sintetico");
        when(tentativas.findByIdAndAssinaturaEmpresaId(tentativaId, admin.empresaId())).thenReturn(Optional.of(historico));
        when(solicitacoes.save(any(SolicitacaoArrependimento.class))).thenAnswer(invocacao -> {
            SolicitacaoArrependimento pedido = invocacao.getArgument(0);
            assertThat(pedido.getEmpresaId()).isEqualTo(admin.empresaId());
            assertThat(pedido.getSolicitanteId()).isEqualTo(admin.id());
            assertThat(pedido).hasFieldOrPropertyWithValue("assinaturaId", assinaturaId);
            return pedido;
        });

        var resultado = service.solicitar(admin, tentativaId);
        assertThat(resultado.repetido()).isFalse();
        assertThat(resultado.valor().tentativaId()).isEqualTo(tentativaId);
        assertThat(resultado.valor().recebidaEm()).isEqualTo(AGORA);
        assertThat(resultado.valor().situacao()).isEqualTo(SituacaoArrependimento.RECEBIDA);

        var ordem = inOrder(auth, assinaturas, solicitacoes, tentativas);
        ordem.verify(auth).bloquearAdminCobranca(admin);
        ordem.verify(assinaturas).bloquear(admin.empresaId());
        ordem.verify(solicitacoes).findByTentativaIdAndEmpresaId(tentativaId, admin.empresaId());
        ordem.verify(tentativas).findByIdAndAssinaturaEmpresaId(tentativaId, admin.empresaId());
        ordem.verify(solicitacoes).save(any(SolicitacaoArrependimento.class));
    }

    @Test
    void repeticaoMantemProtocoloSemDependerDaSituacaoAtualDoCheckout() {
        Operador admin = operador(Perfil.ADMIN);
        UUID tentativa = UUID.randomUUID();
        UUID protocolo = UUID.randomUUID();
        prepararAssinatura(admin);
        var anterior = mock(SolicitacaoArrependimento.class);
        when(anterior.getId()).thenReturn(protocolo);
        when(anterior.getSituacao()).thenReturn(SituacaoArrependimento.EM_ANALISE);
        when(solicitacoes.findByTentativaIdAndEmpresaId(tentativa, admin.empresaId())).thenReturn(Optional.of(anterior));

        var resultado = service.solicitar(admin, tentativa);
        assertThat(resultado.repetido()).isTrue();
        assertThat(resultado.valor().protocolo()).isEqualTo(protocolo);
        assertThat(resultado.valor().situacao()).isEqualTo(SituacaoArrependimento.EM_ANALISE);
        verifyNoInteractions(tentativas);
    }

    @Test
    void resguardaConsultaERegistroDeOutraEmpresa() {
        Operador admin = operador(Perfil.ADMIN);
        UUID externo = UUID.randomUUID();
        prepararAssinatura(admin);
        assertThatThrownBy(() -> service.consultarPropria(admin, externo)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "NAO_ENCONTRADO");
        assertThatThrownBy(() -> service.solicitar(admin, externo)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "NAO_ENCONTRADO");
        assertThatThrownBy(() -> service.consultarAdministrativa(admin, externo)).isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "ACESSO_NEGADO");
        assertThatThrownBy(() -> service.solicitar(operador(Perfil.SUPER_ADMIN), externo))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "ACESSO_NEGADO");
    }

    private UUID prepararAssinatura(Operador admin) {
        UUID id = UUID.randomUUID();
        var assinatura = mock(Assinatura.class);
        when(assinatura.getId()).thenReturn(id);
        when(assinaturas.bloquear(admin.empresaId())).thenReturn(Optional.of(assinatura));
        return id;
    }

    private static Operador operador(Perfil perfil) {
        return new Operador(UUID.randomUUID(), UUID.randomUUID(), perfil);
    }
}
