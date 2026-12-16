package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.service.BootstrapAdminService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class BootstrapAdminRunner implements ApplicationRunner {

    private final BootstrapAdminService bootstrapAdminService;

    private final String nomeEmpresa;

    private final String nome;

    private final String email;

    private final String senha;

    public BootstrapAdminRunner(BootstrapAdminService bootstrapAdminService,
            @Value("${bwserp.bootstrap.empresa:}") String nomeEmpresa,
            @Value("${bwserp.bootstrap.nome:}") String nome,
            @Value("${bwserp.bootstrap.email:}") String email,
            @Value("${bwserp.bootstrap.senha:}") String senha) {
        this.bootstrapAdminService = bootstrapAdminService;
        this.nomeEmpresa = nomeEmpresa;
        this.nome = nome;
        this.email = email;
        this.senha = senha;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!nome.isEmpty() || !email.isEmpty() || !senha.isEmpty()) {
            bootstrapAdminService.criarAdministradorSeNecessario(nomeEmpresa, nome, email, senha);
        }
    }
}
