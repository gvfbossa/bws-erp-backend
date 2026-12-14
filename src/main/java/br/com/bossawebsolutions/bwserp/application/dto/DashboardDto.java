package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.LoteView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Saldo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public final class DashboardDto {

    private DashboardDto() {
    }

    @Schema(name = "DashboardView")
    public record View(LocalDate inicio, LocalDate fim, VendaDto.Indicadores indicadores, Pagina<Saldo> estoqueBaixo,
            Pagina<LoteView> lotesVencidos, Pagina<LoteView> lotesAVencer) {
    }
}
