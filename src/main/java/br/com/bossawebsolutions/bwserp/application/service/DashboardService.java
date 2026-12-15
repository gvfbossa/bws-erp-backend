package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.DashboardDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final VendaService vendas;

    private final EstoqueService estoque;

    private final Clock clock;

    private final int limite;

    public DashboardService(VendaService vendas, EstoqueService estoque, Clock clock,
            @Value("${bwserp.estoque-baixo:10}") int limite) {
        if (limite < 0) {
            throw new IllegalArgumentException("Limite de estoque deve ser não negativo.");
        }
        this.vendas = vendas;
        this.estoque = estoque;
        this.clock = clock;
        this.limite = limite;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardDto.View consultar(Operador op, LocalDate inicio, LocalDate fim) {
        var zona = ZoneId.of("America/Sao_Paulo");
        var hoje = LocalDate.now(clock.withZone(zona));
        if (inicio == null) {
            inicio = hoje.withDayOfMonth(1);
        }
        if (fim == null) {
            fim = hoje;
        }
        if (inicio.isAfter(fim)) {
            throw RegraException.validacao("PERIODO_INVALIDO", "Início deve ser anterior ou igual ao fim.");
        }
        var indicadores = vendas.indicadores(op, inicio.atStartOfDay(zona).toInstant(), fim.plusDays(1)
                .atStartOfDay(zona).toInstant());
        return new DashboardDto.View(inicio, fim, indicadores, estoque.baixos(op, limite), estoque.alertas(op, true),
                estoque.alertas(op, false));
    }
}
