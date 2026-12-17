package br.com.bossawebsolutions.bwserp.domain.repository.projection;

import br.com.bossawebsolutions.bwserp.domain.enums.EstadoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoDocumentoJuridico;
import java.time.Instant;
import java.util.UUID;

public record DocumentoJuridico(UUID id, TipoDocumentoJuridico tipo, String versao, EstadoDocumentoJuridico estado,
        String conteudo, String hashSha256, Instant vigenciaEm) {
}
