package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    VendaService vendas = mock(VendaService.class);

    EstoqueService estoque = mock(EstoqueService.class);

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneOffset.UTC);

    DashboardService service = new DashboardService(vendas, estoque, clock, 10);

    Operador op = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    @Test
    void periodoLocalInclusivoEAlertas() {
        var v = service.consultar(op, null, null);
        assertThat(v.inicio()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(v.fim()).isEqualTo(LocalDate.of(2026, 11, 26));
        verify(vendas).indicadores(op, Instant.parse("2026-11-01T03:00:00Z"), Instant.parse("2026-11-27T03:00:00Z"));
        verify(estoque).baixos(op, 10);
        verify(estoque).alertas(op, true);
        verify(estoque).alertas(op, false);
    }

    @Test
    void periodoInvalidoNaoConsultaRepositorios() {
        assertThatThrownBy(() -> service.consultar(op, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1)))
                .isInstanceOf(RegraException.class);
        verifyNoInteractions(vendas, estoque);
    }
}
