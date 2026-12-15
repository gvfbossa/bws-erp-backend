package br.com.bossawebsolutions.bwserp.domain.support;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;

import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.entity.Registro;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Dados sintéticos. Reflexão restrita ao estado que normalmente é hidratado pelo ORM.
 */
public final class EntidadesFixture {

    private EntidadesFixture() {
    }

    public static Usuario usuario(Perfil perfil) {
        return new Usuario(ID_INICIAL, "Operador sintético", "operador@example.invalid", "sintetico", perfil, null);
    }

    public static Produto produto(boolean perecivel) {
        return new Produto(ID_INICIAL, "SKU-SINTETICO", "Produto sintético", null, null, new BigDecimal("6.00"), perecivel, null);
    }

    public static Cliente cliente() {
        return new Cliente(ID_INICIAL, "Cliente sintético", null, null, TipoCliente.OUTRO, null);
    }

    public static <T extends Registro> T identificar(T registro, UUID id) {
        ReflectionTestUtils.setField(registro, "id", id);
        return registro;
    }

    public static void versaoPersistida(Registro registro, long version) {
        if (!(registro instanceof Cliente || registro instanceof Lote || registro instanceof Venda)) {
            throw new IllegalArgumentException("Registro sem versionamento.");
        }
        ReflectionTestUtils.setField(registro, "version", version);
    }
}
