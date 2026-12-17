package br.com.bossawebsolutions.bwserp.integration;

import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

final class DocumentosJuridicosFixture {

    private DocumentosJuridicosFixture() {
    }

    static JuridicoDto.Manifestacoes manifestacoes() {
        return new JuridicoDto.Manifestacoes(
                referencia("00000000-0000-4000-8000-000000064001", "Termos sintéticos para homologação."),
                referencia("00000000-0000-4000-8000-000000064002", "Condições sintéticas para homologação."),
                referencia("00000000-0000-4000-8000-000000064003", "Política sintética para homologação."));
    }

    static JuridicoDto.Contratacao contratacao() {
        return new JuridicoDto.Contratacao(manifestacoes(), new JuridicoDto.Oferta(990, "BRL", "MENSAL"));
    }

    private static JuridicoDto.Referencia referencia(String id, String conteudo) {
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(conteudo.getBytes(StandardCharsets.UTF_8));
            return new JuridicoDto.Referencia(UUID.fromString(id), "teste-1", HexFormat.of().formatHex(hash), true);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
