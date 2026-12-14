package br.com.bossawebsolutions.bwserp.application.dto;

public record Resultado<T>(T valor, boolean repetido) {
}
