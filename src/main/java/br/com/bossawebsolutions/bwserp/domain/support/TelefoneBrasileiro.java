package br.com.bossawebsolutions.bwserp.domain.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;

public final class TelefoneBrasileiro {

    private TelefoneBrasileiro() {
    }

    public static String normalizar(String entrada) {
        String valor = entrada.strip();
        if (valor.matches("(?:\\+55 *)?[0-9() -]+")) {
            String digitos = valor.replaceAll("[^0-9]", "");
            if ((valor.startsWith("+") || digitos.length() >= 12) && digitos.startsWith("55")) {
                digitos = digitos.substring(2);
            }
            if (digitos.matches("[1-9][0-9]{9,10}")) {
                return digitos;
            }
        }
        throw RegraException.validacao("TELEFONE_INVALIDO", "Informe um telefone brasileiro com DDD.");
    }
}
