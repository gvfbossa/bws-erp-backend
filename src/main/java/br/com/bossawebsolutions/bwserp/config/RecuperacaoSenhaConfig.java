package br.com.bossawebsolutions.bwserp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
public class RecuperacaoSenhaConfig {

    @Bean(defaultCandidate = false)
    ThreadPoolTaskExecutor executorRecuperacaoSenha() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("bwserp-recuperacao-");
        return executor;
    }
}
