package br.com.bossawebsolutions.bwserp.application.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.nio.charset.StandardCharsets;

public final class SenhaBcrypt {

    private SenhaBcrypt() {
    }

    public static void validarLimite(String senha) {
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw RegraException.validacao("SENHA_INVALIDA", "Senha excede 72 bytes UTF-8.");
        }
    }
}
