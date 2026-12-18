package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class MinhaContaDto {

    private MinhaContaDto() {
    }

    public record DadosPessoais(UUID id, String nome, String telefone, String cpf, String email,
            boolean titularContratacao) {

        @Override
        public String toString() {
            return "DadosPessoais[dados omitidos]";
        }
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record EditarDadosPessoais(@Size(max = 120) String nome, @Size(max = 24) String telefone) {

        @Override
        public String toString() {
            return "EditarDadosPessoais[dados omitidos]";
        }
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record TrocarSenha(
            @Schema(format = "password") @NotBlank @Size(max = SenhaBcrypt.MAXIMO) String senhaAtual,
            @Schema(format = "password", description = SenhaBcrypt.ORIENTACAO)
            @NotBlank @Size(min = SenhaBcrypt.MINIMO, max = SenhaBcrypt.MAXIMO)
            @Pattern(regexp = SenhaBcrypt.PADRAO, message = SenhaBcrypt.ORIENTACAO) String novaSenha) {

        @Override
        public String toString() {
            return "TrocarSenha[dados omitidos]";
        }
    }

    public record DadosEmpresa(UUID id, boolean pessoaJuridica, String razaoSocial, String cnpj,
            ContaPublicaDto.Endereco endereco) {

        @Override
        public String toString() {
            return "DadosEmpresa[dados omitidos]";
        }
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record ConverterParaPj(@NotBlank @Size(max = 160) String razaoSocial,
            @NotBlank @Size(max = 18) String cnpj) {

        @Override
        public String toString() {
            return "ConverterParaPj[dados omitidos]";
        }
    }
}
