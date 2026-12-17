package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.config.StripeConfig;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoManifestacaoJuridica;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.DocumentosJuridicosRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.DocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.ManifestacaoJuridica;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DocumentosJuridicosServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-17T16:00:00Z");
    private static final Clock RELOGIO = Clock.fixed(AGORA, ZoneOffset.UTC);
    private static final JuridicoDto.Oferta OFERTA = new JuridicoDto.Oferta(990, "BRL", "MENSAL");

    private final DocumentosJuridicosRepository repo = mock(DocumentosJuridicosRepository.class);
    private final DocumentosJuridicosService juridico = new DocumentosJuridicosService(repo, RELOGIO, ambiente("teste"), true);
    private final Operador admin = new Operador(UUID.randomUUID(), UUID.randomUUID(), Perfil.ADMIN);
    private final UUID assinatura = UUID.randomUUID();
    private final UUID tentativa = UUID.randomUUID();
    private final DocumentoJuridico termos = documento(TipoDocumentoJuridico.TERMOS_DE_USO);
    private final DocumentoJuridico condicoes = documento(TipoDocumentoJuridico.CONDICOES_DE_ASSINATURA);
    private final DocumentoJuridico politica = documento(TipoDocumentoJuridico.POLITICA_DE_PRIVACIDADE);

    @Test
    void registraCadaManifestacaoComAutorDaSessaoTempoUtcEOfertaSomenteNosAceites() {
        prepararCatalogo();
        juridico.registrarCheckout(admin, assinatura, tentativa, true, false,
                new JuridicoDto.Contratacao(manifestacoes(), OFERTA));
        var captor = ArgumentCaptor.forClass(ManifestacaoJuridica.class);
        verify(repo, times(3)).registrar(eq(assinatura), captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(prova -> {
            assertThat(prova.empresaId()).isEqualTo(admin.empresaId());
            assertThat(prova.usuarioId()).isEqualTo(admin.id());
            assertThat(prova.tentativaId()).isEqualTo(tentativa);
            assertThat(prova.momento()).isEqualTo(AGORA);
        });
        assertThat(captor.getAllValues()).filteredOn(p -> p.tipo() == TipoManifestacaoJuridica.ACEITE_CONTRATUAL)
                .extracting(ManifestacaoJuridica::valorCentavos).containsExactly(990L, 990L);
        assertThat(captor.getAllValues()).filteredOn(p -> p.tipo() == TipoManifestacaoJuridica.CIENCIA_PRIVACIDADE)
                .extracting(ManifestacaoJuridica::valorCentavos).containsExactly((Long) null);
    }

    @Test
    void rejeitaAusenciaDivergenciaDeVersaoHashEOfertaAntesDeGravar() {
        prepararCatalogo();
        assertThatThrownBy(() -> juridico.registrarCadastro(admin, assinatura, null))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        var versaoAntiga = new JuridicoDto.Referencia(termos.id(), "anterior", termos.hashSha256(), true);
        var hashDiferente = new JuridicoDto.Referencia(termos.id(), termos.versao(), "f".repeat(64), true);
        for (var divergente : List.of(versaoAntiga, hashDiferente)) {
            var manifesto = new JuridicoDto.Manifestacoes(divergente, referencia(condicoes), referencia(politica));
            assertThatThrownBy(() -> juridico.registrarCadastro(admin, assinatura, manifesto))
                    .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "DOCUMENTO_DIVERGENTE");
        }
        var ofertaDiferente = new JuridicoDto.Contratacao(manifestacoes(), new JuridicoDto.Oferta(1990, "BRL", "MENSAL"));
        assertThatThrownBy(() -> juridico.registrarCheckout(admin, assinatura, tentativa, true, false, ofertaDiferente))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "OFERTA_DIVERGENTE");
        verify(repo, never()).registrar(any(), any());
    }

    @Test
    void retomadaUsaProvaOriginalSemConsultarVigenciaOuRegravarEOutraTentativaExigeNovoAceite() {
        when(repo.aceitosNaTentativa(admin.empresaId(), tentativa))
                .thenReturn(List.of(prova(termos), prova(condicoes), prova(politica)));
        juridico.registrarCheckout(admin, assinatura, tentativa, false, false, null);
        juridico.registrarCheckout(admin, assinatura, tentativa, false, false,
                new JuridicoDto.Contratacao(manifestacoes(), OFERTA));
        assertThatThrownBy(() -> juridico.registrarCheckout(admin, assinatura, UUID.randomUUID(), true, false, null))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "MANIFESTACOES_OBRIGATORIAS");
        verify(repo, never()).vigentes(any(), any());
        verify(repo, never()).registrar(any(), any());
    }

    @Test
    void bloqueiaSinteticosEmProducaoEExigeCatalogoCompletoAprovadoPorPadrao() {
        assertThatThrownBy(() -> new DocumentosJuridicosService(repo, RELOGIO, ambiente("producao"), true))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> juridico.registrarCheckout(admin, assinatura, tentativa, true, true, null))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "DOCUMENTOS_INDISPONIVEIS");
        verifyNoInteractions(repo);
        var producao = new DocumentosJuridicosService(repo, RELOGIO, ambiente("producao"), false);
        assertThatThrownBy(() -> producao.registrarCadastro(admin, assinatura, manifestacoes()))
                .isInstanceOf(RegraException.class).hasFieldOrPropertyWithValue("code", "DOCUMENTOS_INDISPONIVEIS");
        verify(repo).vigentes(EstadoDocumentoJuridico.APROVADO, AGORA);
    }

    private void prepararCatalogo() {
        when(repo.vigentes(EstadoDocumentoJuridico.SINTETICO, AGORA)).thenReturn(List.of(termos, condicoes, politica));
    }

    private JuridicoDto.Manifestacoes manifestacoes() {
        return new JuridicoDto.Manifestacoes(referencia(termos), referencia(condicoes), referencia(politica));
    }

    private ManifestacaoJuridica prova(DocumentoJuridico documento) {
        boolean ciencia = documento.tipo() == TipoDocumentoJuridico.POLITICA_DE_PRIVACIDADE;
        return new ManifestacaoJuridica(UUID.randomUUID(), admin.empresaId(), admin.id(), tentativa,
                ciencia ? TipoManifestacaoJuridica.CIENCIA_PRIVACIDADE : TipoManifestacaoJuridica.ACEITE_CONTRATUAL,
                AGORA.minusSeconds(10), documento, ciencia ? null : 990L, ciencia ? null : "BRL", ciencia ? null : "MENSAL");
    }

    private static DocumentoJuridico documento(TipoDocumentoJuridico tipo) {
        return new DocumentoJuridico(UUID.randomUUID(), tipo, "teste-1", EstadoDocumentoJuridico.SINTETICO,
                "Conteúdo sintético", "a".repeat(64), AGORA.minusSeconds(60));
    }

    private static JuridicoDto.Referencia referencia(DocumentoJuridico doc) {
        return new JuridicoDto.Referencia(doc.id(), doc.versao(), doc.hashSha256(), true);
    }

    private static StripeConfig.Propriedades ambiente(String ambiente) {
        return new StripeConfig.Propriedades(false, ambiente, null, null, null, null, null, null, null, null, 0, 0);
    }
}
