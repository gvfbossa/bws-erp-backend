package br.com.bossawebsolutions.bwserp.application.security;

import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.util.UUID;

public record Operador(UUID id, Perfil perfil) {

    public boolean admin() {
        return perfil == Perfil.ADMIN;
    }

    public void exigirAdmin() {
        if (!admin()) {
            throw RegraException.proibido();
        }
    }

    public void exigirDono(UUID dono) {
        if (!admin() && !id.equals(dono)) {
            throw RegraException.proibido();
        }
    }
}
