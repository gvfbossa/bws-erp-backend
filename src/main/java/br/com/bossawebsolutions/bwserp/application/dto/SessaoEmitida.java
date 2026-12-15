package br.com.bossawebsolutions.bwserp.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

/** Resultado interno; o adaptador HTTP entrega somente token() no corpo. */
public record SessaoEmitida(UsuariosDto.Token token, @JsonIgnore String refreshToken) {

    @Override
    public String toString() {
        return "SessaoEmitida[credenciais omitidas]";
    }
}
