package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.EstadoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoManifestacaoJuridica;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class JuridicoDto {

    private JuridicoDto() {
    }

    public record Referencia(@NotNull UUID documentoId, @NotNull @Size(max = 40) String versao,
            @NotNull @Pattern(regexp = "[0-9a-f]{64}") String hashSha256, @NotNull Boolean confirmado) {
    }

    public record Manifestacoes(@Valid Referencia aceiteTermos, @Valid Referencia aceiteCondicoes,
            @Valid Referencia cienciaPrivacidade) {
    }

    public record Oferta(long valorCentavos, @Size(max = 3) String moeda, @Size(max = 16) String periodicidade) {
    }

    public record Contratacao(@Valid Manifestacoes manifestacoes, @Valid Oferta oferta) {
    }

    public record Versao(UUID id, TipoDocumentoJuridico tipo, String versao, EstadoDocumentoJuridico estado,
            String hashSha256, Instant vigenciaEm) {
    }

    public record Documento(Versao versao, String conteudo) {
    }

    public record Catalogo(List<Documento> documentos, Oferta oferta) {
    }

    public record Manifestacao(UUID id, UUID empresaId, UUID usuarioId, UUID tentativaId, TipoManifestacaoJuridica tipo,
            Instant momento, Versao documento, Oferta oferta) {
    }

    public record Copia(Manifestacao manifestacao, String conteudo) {
    }
}
