package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.PlataformaService;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/plataforma")
public class PlataformaController {

    private final PlataformaService plataforma;

    public PlataformaController(PlataformaService plataforma) {
        this.plataforma = plataforma;
    }

    @GetMapping("/empresas")
    public Pagina<AssinaturaDto.EmpresaResumo> listar(@AuthenticationPrincipal Operador op,
            @RequestParam(required = false) ModalidadeAssinatura modalidade,
            @RequestParam(required = false) SituacaoAssinatura situacao,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return plataforma.listar(op, modalidade, situacao, page, size);
    }

    @GetMapping("/empresas/{id}/assinatura")
    public AssinaturaDto.Situacao consultar(@AuthenticationPrincipal Operador op, @PathVariable UUID id) {
        return plataforma.consultar(op, id);
    }

    @PostMapping(value = "/empresas/{id}/vip/concessao", consumes = "application/json")
    public void conceder(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody AssinaturaDto.ConcessaoVip dados) {
        plataforma.concederVip(op, id, chave, dados);
    }

    @PostMapping(value = "/empresas/{id}/vip/revogacao", consumes = "application/json")
    public void revogar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody AssinaturaDto.RevogacaoVip dados) {
        plataforma.revogarVip(op, id, chave, dados);
    }

    @GetMapping("/indicadores/receita-recorrente")
    public AssinaturaDto.ReceitaRecorrente receitaRecorrente(@AuthenticationPrincipal Operador op) {
        return plataforma.receitaRecorrente(op);
    }

    @GetMapping("/indicadores")
    public List<AssinaturaDto.Contagem> indicadores(@AuthenticationPrincipal Operador op) {
        return plataforma.indicadores(op);
    }
}
