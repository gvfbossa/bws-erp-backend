package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public record Pagina<T>(List<T> content, long totalElements, int totalPages, int number, int size) {

    public static <T> Pagina<T> de(Page<T> p) {
        return new Pagina<>(p.getContent(), p.getTotalElements(), p.getTotalPages(), p.getNumber(), p.getSize());
    }

    public static Pageable pedido(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw RegraException.validacao("PAGINACAO_INVALIDA", "page deve ser >= 0 e size entre 1 e 100.");
        }
        return PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")));
    }
}
