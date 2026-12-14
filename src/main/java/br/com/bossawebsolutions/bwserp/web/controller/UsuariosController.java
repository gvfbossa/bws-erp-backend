package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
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
@RequestMapping("/api/v1/usuarios")
public class UsuariosController {

    private final UsuarioService service;

    public UsuariosController(UsuarioService service) {
        this.service = service;
    }

    @GetMapping
    public Pagina<UsuariosDto.UsuarioView> listar(@AuthenticationPrincipal Operador op,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuariosDto.UsuarioView criar(@AuthenticationPrincipal Operador op,
            @Valid @RequestBody UsuariosDto.Criar d) {
        return service.criar(op, d);
    }

    @PatchMapping("/{id}")
    public UsuariosDto.UsuarioView editar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @Valid @RequestBody UsuariosDto.Editar d) {
        return service.editar(op, id, d);
    }
}
