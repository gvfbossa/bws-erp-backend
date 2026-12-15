package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ClienteService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/clientes")
public class ClienteController {

    private final ClienteService service;

    public ClienteController(ClienteService service) {
        this.service = service;
    }

    @GetMapping
    public Pagina<ClienteDto.View> listar(@AuthenticationPrincipal Operador op,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) Boolean ativo, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, nome, ativo, page, size);
    }

    @GetMapping("/{id}")
    public ClienteDto.View consultar(@AuthenticationPrincipal Operador op, @PathVariable UUID id) {
        return service.consultar(op, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClienteDto.View criar(@AuthenticationPrincipal Operador op, @Valid @RequestBody ClienteDto.Criar d) {
        return service.criar(op, d);
    }

    @PatchMapping("/{id}")
    public ClienteDto.View editar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @Valid @RequestBody ClienteDto.Editar d) {
        return service.editar(op, id, d);
    }
}
