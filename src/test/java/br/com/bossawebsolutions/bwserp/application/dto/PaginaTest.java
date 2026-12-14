package br.com.bossawebsolutions.bwserp.application.dto;

import static org.assertj.core.api.Assertions.*;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import org.junit.jupiter.api.Test;

class PaginaTest {

    @Test
    void paginaNaoAceitaTamanhoAcimaDoContrato() {
        assertThatThrownBy(() -> Pagina.pedido(0, 101)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> Pagina.pedido(-1, 20)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> Pagina.pedido(0, 0)).isInstanceOf(RegraException.class);
    }
}
