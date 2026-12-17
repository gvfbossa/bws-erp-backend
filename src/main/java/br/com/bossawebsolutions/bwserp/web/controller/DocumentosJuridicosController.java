package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.DocumentosJuridicosService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DocumentosJuridicosController {

    public static final String DOCUMENTOS = "/api/v1/documentos-juridicos";
    public static final String DOCUMENTO = DOCUMENTOS + "/{id}";
    public static final String ACEITES = AssinaturaController.ROTA + "/aceites";
    public static final String COPIA = ACEITES + "/{id}";

    private final DocumentosJuridicosService juridico;

    public DocumentosJuridicosController(DocumentosJuridicosService juridico) {
        this.juridico = juridico;
    }

    @GetMapping(value = DOCUMENTOS, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Consultar documentos jurídicos vigentes e oferta mensal")
    public JuridicoDto.Catalogo vigentes() {
        return juridico.vigentes();
    }

    @GetMapping(value = DOCUMENTO, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Consultar uma versão jurídica que já entrou em vigor")
    public JuridicoDto.Documento publicado(@PathVariable UUID id) {
        return juridico.publicado(id);
    }

    @GetMapping(value = ACEITES, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Listar aceites e ciências da própria empresa")
    public Pagina<JuridicoDto.Manifestacao> aceites(@AuthenticationPrincipal Operador operador,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return juridico.listar(operador, page, size);
    }

    @GetMapping(value = COPIA, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Recuperar a versão exata registrada em uma manifestação da própria empresa")
    public JuridicoDto.Copia copia(@AuthenticationPrincipal Operador operador, @PathVariable UUID id) {
        return juridico.copia(operador, id);
    }
}
