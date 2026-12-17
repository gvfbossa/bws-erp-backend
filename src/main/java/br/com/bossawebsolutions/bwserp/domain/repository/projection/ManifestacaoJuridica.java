package br.com.bossawebsolutions.bwserp.domain.repository.projection;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoManifestacaoJuridica;
import java.time.Instant;
import java.util.UUID;

public record ManifestacaoJuridica(UUID id, UUID empresaId, UUID usuarioId, UUID tentativaId,
        TipoManifestacaoJuridica tipo, Instant momento, DocumentoJuridico documento,
        Long valorCentavos, String moeda, String periodicidade) {
}
