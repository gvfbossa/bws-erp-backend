package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.service.BootstrapSuperAdminService;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class BootstrapSuperAdminRunner implements ApplicationRunner {

    private final BootstrapSuperAdminService bootstrap;
    private final UsuariosDto.Criar primeira;
    private final UsuariosDto.Criar segunda;
    private final boolean configurado;

    public BootstrapSuperAdminRunner(BootstrapSuperAdminService bootstrap,
            @Value("${BWSERP_SUPER_ADMIN_1_NOME:}") String nome1,
            @Value("${BWSERP_SUPER_ADMIN_1_EMAIL:}") String email1,
            @Value("${BWSERP_SUPER_ADMIN_1_SENHA:}") String senha1,
            @Value("${BWSERP_SUPER_ADMIN_2_NOME:}") String nome2,
            @Value("${BWSERP_SUPER_ADMIN_2_EMAIL:}") String email2,
            @Value("${BWSERP_SUPER_ADMIN_2_SENHA:}") String senha2) {
        this.bootstrap = bootstrap;
        this.primeira = new UsuariosDto.Criar(nome1, email1, senha1, Perfil.SUPER_ADMIN);
        this.segunda = new UsuariosDto.Criar(nome2, email2, senha2, Perfil.SUPER_ADMIN);
        this.configurado = List.of(nome1, email1, senha1, nome2, email2, senha2).stream().anyMatch(v -> !v.isEmpty());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (configurado) {
            bootstrap.provisionar(primeira, segunda);
        }
    }
}
