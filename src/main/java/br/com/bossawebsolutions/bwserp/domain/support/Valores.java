package br.com.bossawebsolutions.bwserp.domain.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Valores {

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    private Valores() {
    }

    public static BigDecimal dinheiro(BigDecimal valor, boolean permiteZero) {
        if (valor == null || valor.compareTo(new BigDecimal("99999999999999999.99")) > 0 || valor.scale() > 2
                || (permiteZero ? valor.signum() < 0 : valor.signum() <= 0)) {
            throw RegraException.validacao("VALOR_INVALIDO", "Valor monetário inválido.");
        }
        return valor.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal total(BigDecimal valor) {
        if (valor.compareTo(new BigDecimal("99999999999999999.99")) > 0) {
            throw RegraException.conflito("LIMITE_MONETARIO", "Valor excede o limite permitido.");
        }
        return valor.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static int somar(int a, int b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException e) {
            throw RegraException.conflito("LIMITE_QUANTIDADE", "Quantidade excede o limite permitido.");
        }
    }
}
