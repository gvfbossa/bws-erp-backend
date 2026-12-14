package br.com.bossawebsolutions.bwserp.domain.support;

import static org.assertj.core.api.Assertions.*;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ValoresTest {

    @Test
    void valoresRespeitamPrecisaoENaoArredondamSilenciosamente() {
        assertThatThrownBy(() -> Valores.dinheiro(new BigDecimal("1.001"), false)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> Valores.dinheiro(new BigDecimal("100000000000000000.00"), false))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> Valores.dinheiro(BigDecimal.ZERO, false)).isInstanceOf(RegraException.class);
        assertThat(Valores.dinheiro(BigDecimal.ZERO, true)).isEqualTo(new BigDecimal("0.00"));
        assertThatThrownBy(() -> Valores.somar(Integer.MAX_VALUE, 1)).isInstanceOf(RegraException.class);
    }
}
