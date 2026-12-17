package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ContaPublicaDto {

    private ContaPublicaDto() {
    }

    @Schema(name = "CadastroEmpresaPublico", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record Cadastro(
            @Schema(description = "Nome completo do responsável. É o nome cadastral do tenant para PF.")
            @NotBlank @Size(max = 120) String nomeResponsavel,
            @Schema(description = "CPF do responsável, com ou sem máscara e com dígitos verificadores válidos.")
            @NotBlank @Size(max = 14) String cpf,
            @NotBlank @Email @Size(max = 254) String email,
            @Schema(description = "Telefone brasileiro com DDD, com ou sem formatação e código de país 55.")
            @NotBlank @Size(max = 24) String telefone,
            @Schema(format = "password", minLength = SenhaBcrypt.MINIMO, maxLength = SenhaBcrypt.MAXIMO,
                    description = SenhaBcrypt.ORIENTACAO)
            @NotBlank(message = SenhaBcrypt.ORIENTACAO)
            @Pattern(regexp = SenhaBcrypt.PADRAO, message = SenhaBcrypt.ORIENTACAO)
            @Size.List({
                @Size(min = SenhaBcrypt.MINIMO, message = SenhaBcrypt.ORIENTACAO),
                @Size(max = SenhaBcrypt.MAXIMO, message = SenhaBcrypt.MUITO_LONGA)
            }) String senha,
            @Schema(types = {"boolean", "null"}, defaultValue = "false",
                    description = "Informe true para PJ. False, nulo ou omissão cadastra PF.")
            Boolean cadastrarComoEmpresa,
            @Schema(types = {"string", "null"}, description = "Obrigatória para PJ. Para PF, deixe o campo ausente ou nulo.")
            @Size(max = 160) String razaoSocial,
            @Schema(types = {"string", "null"},
                    description = "Obrigatório para PJ. Numérico ou alfanumérico, com ou sem máscara. "
                    + "Os dois dígitos verificadores são numéricos. Para PF, deixe o campo ausente ou nulo.")
            @Size(max = 18) String cnpj,
            @NotNull @Valid Endereco endereco,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Aceites explícitos dos Termos e das Condições e ciência da Política de Privacidade.")
            @Valid JuridicoDto.Manifestacoes manifestacoes) {

        @Override
        public String toString() {
            return "Cadastro[dados omitidos]";
        }
    }

    @Schema(name = "EnderecoCadastroPublico", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record Endereco(
            @Schema(description = "CEP com oito dígitos, com ou sem hífen.")
            @NotBlank @Size(max = 9) String cep,
            @NotBlank @Size(max = 160) String logradouro,
            @Schema(description = "Número do imóvel em texto. Use S/N quando aplicável.")
            @NotBlank @Size(max = 20) String numero,
            @Size(max = 120) String complemento,
            @NotBlank @Size(max = 120) String bairro,
            @NotBlank @Size(max = 120) String cidade,
            @Schema(description = "Sigla de uma unidade federativa brasileira.")
            @NotBlank @Size(max = 2) String uf) {

        @Override
        public String toString() {
            return "Endereco[dados omitidos]";
        }
    }

    @Schema(name = "SolicitacaoRecuperacaoSenha", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record Solicitacao(@NotBlank @Email @Size(max = 254) String email) {

        @Override
        public String toString() {
            return "Solicitacao[dados omitidos]";
        }
    }

    @Schema(name = "RedefinicaoSenha", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record Redefinicao(
            @Schema(pattern = "^[A-Za-z0-9_-]{43}$", description = "Token recebido por e-mail.")
            @NotBlank @Size(max = 43) String token,
            @Schema(format = "password", minLength = SenhaBcrypt.MINIMO, maxLength = SenhaBcrypt.MAXIMO,
                    description = SenhaBcrypt.ORIENTACAO)
            @NotBlank(message = SenhaBcrypt.ORIENTACAO)
            @Pattern(regexp = SenhaBcrypt.PADRAO, message = SenhaBcrypt.ORIENTACAO)
            @Size.List({
                @Size(min = SenhaBcrypt.MINIMO, message = SenhaBcrypt.ORIENTACAO),
                @Size(max = SenhaBcrypt.MAXIMO, message = SenhaBcrypt.MUITO_LONGA)
            }) String senha) {

        @Override
        public String toString() {
            return "Redefinicao[dados omitidos]";
        }
    }
}
