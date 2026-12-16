package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExpiracaoVipJob {

    private static final Logger LOG = LoggerFactory.getLogger(ExpiracaoVipJob.class);

    private final PlataformaService plataforma;

    public ExpiracaoVipJob(PlataformaService plataforma) {
        this.plataforma = plataforma;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void executar() {
        try {
            plataforma.registrarExpiracoesVip();
        } catch (RuntimeException e) {
            LOG.error("Falha ao registrar expiração VIP tipo={}", e.getClass().getName());
        }
    }
}
