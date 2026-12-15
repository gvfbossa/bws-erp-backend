package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class UsuariosDto {

    private UsuariosDto() {
    }

    @Schema(name = "UsuarioCriar",
            example = "{\"nome\": \"Operador sintético\", \"email\": \"operador@example.invalid\", \"senha\": \"senha-exclusiva-sintetica\", \"perfil\": \"VENDEDOR\"}")
    public record Criar(@NotBlank @Size(max = 120) String nome, @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String senha, @NotNull Perfil perfil) {
    }

    @Schema(name = "UsuarioEditar")
    public record Editar(@Size(min = 1, max = 120) String nome, Perfil perfil, Boolean ativo) {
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

    @Schema(name = "UsuarioToken")
    public record Token(String accessToken, long expiresIn, UsuarioView usuario) {
        @Override
        public String toString() {
            return "Token[credenciais omitidas]";
        }
    }
}
