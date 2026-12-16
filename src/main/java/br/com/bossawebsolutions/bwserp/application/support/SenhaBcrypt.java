package br.com.bossawebsolutions.bwserp.application.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class SenhaBcrypt {

    public static final int MINIMO = 8;
    public static final int MAXIMO = 72;
    public static final String ORIENTACAO = "Mínimo de 8 caracteres, com letras maiúsculas e minúsculas, "
            + "pelo menos um número e um caractere especial.";
    public static final String MUITO_LONGA = "Senha muito longa. Use uma senha mais curta.";
    public static final String PADRAO = "^(?=[\\s\\S]*\\p{Lu})(?=[\\s\\S]*\\p{Ll})(?=[\\s\\S]*\\p{Nd})"
            + "(?=[\\s\\S]*[\\p{P}\\p{S}])[^\\p{Cs}]{" + MINIMO + ",}$";

    private static final Pattern SENHA_NOVA = Pattern.compile(PADRAO);

    private SenhaBcrypt() {
    }

    public static boolean excedeLimite(String senha) {
        return senha.getBytes(StandardCharsets.UTF_8).length > MAXIMO;
    }

    public static void validarNova(String senha) {
        if (senha != null && excedeLimite(senha)) {
            throw RegraException.validacao("SENHA_INVALIDA", MUITO_LONGA);
        }
        if (senha == null || !SENHA_NOVA.matcher(senha).matches()) {
            throw RegraException.validacao("SENHA_INVALIDA", ORIENTACAO);
        }
    }
}
