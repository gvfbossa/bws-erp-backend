package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class UsuariosDto {

    private UsuariosDto() {
    }

    @Schema(name = "UsuarioCriar",
            example = "{\"nome\": \"Operador sintético\", \"email\": \"operador@example.invalid\", \"senha\": \"Senha1!X\", \"perfil\": \"VENDEDOR\"}")
    public record Criar(@NotBlank @Size(max = 120) String nome, @NotBlank @Email @Size(max = 254) String email,
            @Schema(format = "password", minLength = SenhaBcrypt.MINIMO, maxLength = SenhaBcrypt.MAXIMO,
                    description = SenhaBcrypt.ORIENTACAO)
            @NotBlank(message = SenhaBcrypt.ORIENTACAO)
            @Pattern(regexp = SenhaBcrypt.PADRAO, message = SenhaBcrypt.ORIENTACAO)
            @Size.List({
                @Size(min = SenhaBcrypt.MINIMO, message = SenhaBcrypt.ORIENTACAO),
                @Size(max = SenhaBcrypt.MAXIMO, message = SenhaBcrypt.MUITO_LONGA)
            }) String senha,
            @NotNull @Schema(allowableValues = {"ADMIN", "VENDEDOR"}) Perfil perfil) {
        @Override
        public String toString() {
            return "Criar[dados omitidos]";
        }
    }

    @Schema(name = "UsuarioEditar")
    public record Editar(@Size(min = 1, max = 120) String nome, @Schema(allowableValues = {"ADMIN", "VENDEDOR"}) Perfil perfil, Boolean ativo) {
    }

    @Schema(name = "UsuarioUsuarioView")
    public record UsuarioView(UUID id, String nome, String email, Perfil perfil, boolean ativo) {
    }

    @Schema(name = "UsuarioLogin",
            example = "{\"email\": \"operador@example.invalid\", \"senha\": \"senha-exclusiva-sintetica\"}")
    public record Login(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 72) String senha) {
    }

    @Schema(name = "CsrfToken")
    public record Csrf(String csrfToken) {
        @Override
        public String toString() {
            return "Csrf[omitido]";
        }
    }

    @Schema(name = "TokenCobranca")
    public record TokenCobranca(String accessToken, long expiresIn) {
        @Override
        public String toString() {
            return "TokenCobranca[credenciais omitidas]";
        }
    }

    @Schema(name = "UsuarioToken")
    public record Token(String accessToken, long expiresIn, UsuarioView usuario) {
        @Override
        public String toString() {
            return "Token[credenciais omitidas]";
        }
    }
}
