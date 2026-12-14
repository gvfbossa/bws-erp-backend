package br.com.bossawebsolutions.bwserp.application.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class Idempotencia {

    private Idempotencia() {
    }

    public static String chave(String chave) {
        if (chave == null || !chave.matches("[A-Za-z0-9._:-]{1,100}")) {
            throw RegraException.validacao("CHAVE_INVALIDA",
                    "Idempotency-Key deve conter 1 a 100 caracteres: letras, números, ponto, hífen, sublinhado ou dois pontos.");
        }
        return chave;
    }

    public static String resumo(String canonico) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonico.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void comparar(String original, String atual) {
        if (!original.equals(atual)) {
            throw RegraException.conflito("CHAVE_REUTILIZADA",
                    "Chave de idempotência já utilizada com conteúdo diferente.");
        }
    }
}
