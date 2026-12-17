package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.config.StripeConfig;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoManifestacaoJuridica;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.DocumentosJuridicosRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.DocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.ManifestacaoJuridica;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentosJuridicosService {

    private static final JuridicoDto.Oferta OFERTA = new JuridicoDto.Oferta(
            StripeDados.PRECO_CENTAVOS, StripeDados.MOEDA.toUpperCase(Locale.ROOT), "MENSAL");

    private final DocumentosJuridicosRepository documentos;
    private final Clock clock;
    private final EstadoDocumentoJuridico estado;

    public DocumentosJuridicosService(DocumentosJuridicosRepository documentos, Clock clock,
            StripeConfig.Propriedades stripe,
            @Value("${bwserp.juridico.documentos-sinteticos:false}") boolean sinteticos) {
        if (sinteticos && stripe.live()) {
            throw new IllegalStateException("Documentos sintéticos são incompatíveis com cobrança em produção.");
        }
        this.documentos = documentos;
        this.clock = clock;
        this.estado = sinteticos ? EstadoDocumentoJuridico.SINTETICO : EstadoDocumentoJuridico.APROVADO;
    }

    public JuridicoDto.Catalogo vigentes() {
        var vigentes = documentos.vigentes(estado, agora()).stream().map(DocumentosJuridicosService::documento).toList();
        return new JuridicoDto.Catalogo(vigentes, OFERTA);
    }

    public JuridicoDto.Documento publicado(UUID id) {
        return documentos.publicado(id, estado, agora()).map(DocumentosJuridicosService::documento)
                .orElseThrow(RegraException::ausente);
    }

    public Pagina<JuridicoDto.Manifestacao> listar(Operador operador, int page, int size) {
        operador.exigirAdmin();
        var provas = documentos.listar(operador.empresaId(), Pagina.pedido(page, size));
        return Pagina.de(provas.map(DocumentosJuridicosService::manifestacao));
    }

    public JuridicoDto.Copia copia(Operador operador, UUID id) {
        operador.exigirAdmin();
        var prova = documentos.consultar(operador.empresaId(), id).orElseThrow(RegraException::ausente);
        return new JuridicoDto.Copia(manifestacao(prova), prova.documento().conteudo());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarCadastro(Operador operador, UUID assinatura, JuridicoDto.Manifestacoes entrada) {
        operador.exigirAdmin();
        Instant momento = agora();
        var vigentes = validarVigentes(entrada, momento);
        gravar(operador, assinatura, null, vigentes, momento, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarCheckout(Operador operador, UUID assinatura, UUID tentativa, boolean nova, boolean live,
            JuridicoDto.Contratacao entrada) {
        operador.exigirAdmin();
        if (live && estado == EstadoDocumentoJuridico.SINTETICO) {
            throw indisponivel();
        }
        var anteriores = nova ? List.<ManifestacaoJuridica>of() : documentos.aceitosNaTentativa(operador.empresaId(), tentativa);
        if (!anteriores.isEmpty()) {
            if (anteriores.size() != TipoDocumentoJuridico.values().length
                    || anteriores.stream().anyMatch(prova -> prova.documento().estado() != estado)) {
                throw indisponivel();
            }
            if (entrada != null) {
                validarOferta(entrada.oferta(), oferta(anteriores.stream()
                        .filter(prova -> prova.valorCentavos() != null).findFirst().orElseThrow()));
                conferir(entrada.manifestacoes(), anteriores.stream().map(ManifestacaoJuridica::documento).toList());
            }
            return;
        }
        if (entrada == null) {
            throw obrigatorio();
        }
        Instant momento = agora();
        var vigentes = validarVigentes(entrada.manifestacoes(), momento);
        validarOferta(entrada.oferta(), OFERTA);
        gravar(operador, assinatura, tentativa, vigentes, momento, OFERTA);
    }

    private List<DocumentoJuridico> validarVigentes(JuridicoDto.Manifestacoes entrada, Instant momento) {
        if (entrada == null) {
            throw obrigatorio();
        }
        var vigentes = documentos.vigentes(estado, momento);
        if (vigentes.size() != TipoDocumentoJuridico.values().length) {
            throw indisponivel();
        }
        conferir(entrada, vigentes);
        return vigentes;
    }

    private static void conferir(JuridicoDto.Manifestacoes entrada, List<DocumentoJuridico> versoes) {
        if (entrada == null) {
            throw obrigatorio();
        }
        for (var documento : versoes) {
            var referencia = switch (documento.tipo()) {
                case TERMOS_DE_USO -> entrada.aceiteTermos();
                case CONDICOES_DE_ASSINATURA -> entrada.aceiteCondicoes();
                case POLITICA_DE_PRIVACIDADE -> entrada.cienciaPrivacidade();
            };
            if (referencia == null || !Boolean.TRUE.equals(referencia.confirmado())) {
                throw obrigatorio();
            }
            if (!documento.id().equals(referencia.documentoId()) || !documento.versao().equals(referencia.versao())
                    || !documento.hashSha256().equals(referencia.hashSha256())) {
                throw RegraException.conflito("DOCUMENTO_DIVERGENTE", "A versão ou o conteúdo do documento não corresponde.");
            }
        }
    }

    private static void validarOferta(JuridicoDto.Oferta entrada, JuridicoDto.Oferta esperada) {
        if (!esperada.equals(entrada)) {
            throw RegraException.conflito("OFERTA_DIVERGENTE", "As condições comerciais da oferta não correspondem.");
        }
    }

    private void gravar(Operador operador, UUID assinatura, UUID tentativa, List<DocumentoJuridico> versoes,
            Instant momento, JuridicoDto.Oferta oferta) {
        for (var documento : versoes) {
            boolean ciencia = documento.tipo() == TipoDocumentoJuridico.POLITICA_DE_PRIVACIDADE;
            var tipo = ciencia ? TipoManifestacaoJuridica.CIENCIA_PRIVACIDADE : TipoManifestacaoJuridica.ACEITE_CONTRATUAL;
            var condicoes = ciencia ? null : oferta;
            documentos.registrar(assinatura, new ManifestacaoJuridica(UUID.randomUUID(), operador.empresaId(),
                    operador.id(), tentativa, tipo, momento, documento,
                    condicoes == null ? null : condicoes.valorCentavos(), condicoes == null ? null : condicoes.moeda(),
                    condicoes == null ? null : condicoes.periodicidade()));
        }
    }

    private Instant agora() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static JuridicoDto.Documento documento(DocumentoJuridico documento) {
        return new JuridicoDto.Documento(versao(documento), documento.conteudo());
    }

    private static JuridicoDto.Versao versao(DocumentoJuridico documento) {
        return new JuridicoDto.Versao(documento.id(), documento.tipo(), documento.versao(), documento.estado(),
                documento.hashSha256(), documento.vigenciaEm());
    }

    private static JuridicoDto.Manifestacao manifestacao(ManifestacaoJuridica prova) {
        return new JuridicoDto.Manifestacao(prova.id(), prova.empresaId(), prova.usuarioId(), prova.tentativaId(),
                prova.tipo(), prova.momento(), versao(prova.documento()), oferta(prova));
    }

    private static JuridicoDto.Oferta oferta(ManifestacaoJuridica prova) {
        return prova.valorCentavos() == null ? null
                : new JuridicoDto.Oferta(prova.valorCentavos(), prova.moeda(), prova.periodicidade());
    }

    private static RegraException obrigatorio() {
        return RegraException.conflito("MANIFESTACOES_OBRIGATORIAS", "Confirme os aceites contratuais e a ciência da política.");
    }

    private static RegraException indisponivel() {
        return RegraException.conflito("DOCUMENTOS_INDISPONIVEIS", "Os documentos jurídicos não estão disponíveis para esta operação.");
    }
}
