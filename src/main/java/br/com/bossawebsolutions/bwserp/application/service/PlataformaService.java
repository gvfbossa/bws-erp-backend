package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.application.support.Idempotencia;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.AuditoriaAdministrativa;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.OperacaoPlataforma;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.AuditoriaAdministrativaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PlataformaService {

    private final AssinaturaRepository assinaturas;
    private final AuditoriaAdministrativaRepository auditoria;
    private final Clock clock;
    private final ClienteStripe stripe;

    public PlataformaService(AssinaturaRepository assinaturas, AuditoriaAdministrativaRepository auditoria,
            @Qualifier("relogioVigencia") Clock clock, ClienteStripe stripe) {
        this.assinaturas = assinaturas;
        this.auditoria = auditoria;
        this.clock = clock;
        this.stripe = stripe;
    }

    public Pagina<AssinaturaDto.EmpresaResumo> listar(Operador op, ModalidadeAssinatura modalidade,
            SituacaoAssinatura situacao, int page, int size) {
        exigirPlataforma(op);
        var pedido = Pagina.pedido(page, size);
        var pagina = PageRequest.of(pedido.getPageNumber(), pedido.getPageSize(),
                Sort.by(Sort.Order.desc("empresa.createdAt"), Sort.Order.asc("empresa.id")));
        Instant agora = clock.instant();
        return Pagina.de(assinaturas.listar(modalidade, situacao == null ? null : situacao.name(), agora, pagina)
                .map(a -> {
                    var e = a.getEmpresa();
                    return new AssinaturaDto.EmpresaResumo(e.getId(), e.getNome(), e.isAtivo(), e.isAtivacaoPendente(),
                            a.getModalidade(), a.situacaoEm(agora), a.elegivel(agora));
                }));
    }

    public AssinaturaDto.Situacao consultar(Operador op, UUID empresaId) {
        exigirPlataforma(op);
        return detalhes(empresaId, false);
    }

    public AssinaturaDto.Situacao consultarPropria(Operador op) {
        op.exigirAdmin();
        return detalhes(op.empresaId(), true);
    }

    private AssinaturaDto.Situacao detalhes(UUID empresaId, boolean proprioTenant) {
        var assinatura = assinaturas.findByEmpresaId(empresaId).orElseThrow(RegraException::ausente);
        var empresa = assinatura.getEmpresa();
        Instant agora = clock.instant();
        Instant encerradaEm = assinatura.vipExpirado(agora) ? assinatura.getGratuidadeFim() : assinatura.getEncerradaEm();
        return new AssinaturaDto.Situacao(empresaId, assinatura.getModalidade(), assinatura.situacaoEm(agora),
                empresa.isAtivo(), empresa.isAtivacaoPendente(), assinatura.elegivel(agora), assinatura.getPagoAte(),
                assinatura.getCarenciaAte(), assinatura.getGratuidadeInicio(), assinatura.getGratuidadeFim(),
                assinatura.getCancelamentoAgendadoEm(), encerradaEm,
                proprioTenant ? acoesDeCobranca(assinatura, agora) : List.of());
    }

    private List<String> acoesDeCobranca(Assinatura assinatura, Instant agora) {
        if (!stripe.habilitado() || (assinatura.getStripeModoLive() != null
                && !Objects.equals(assinatura.getStripeModoLive(), stripe.live()))) {
            return List.of();
        }
        var acoes = new ArrayList<String>(2);
        if (assinatura.permiteCheckout(agora)) {
            acoes.add("CHECKOUT");
        }
        if (assinatura.permitePortal()) {
            acoes.add("PORTAL");
        }
        return List.copyOf(acoes);
    }

    public List<AssinaturaDto.Contagem> indicadores(Operador op) {
        exigirPlataforma(op);
        return assinaturas.indicadores(clock.instant()).stream()
                .map(i -> new AssinaturaDto.Contagem(ModalidadeAssinatura.valueOf(i.getModalidade()),
                        SituacaoAssinatura.valueOf(i.getSituacao()), i.getTotal()))
                .toList();
    }

    public AssinaturaDto.ReceitaRecorrente receitaRecorrente(Operador op) {
        exigirPlataforma(op);
        long quantidade = assinaturas.contarComerciaisComCoberturaPaga(clock.instant());
        return new AssinaturaDto.ReceitaRecorrente("BRL", quantidade, quantidade * StripeDados.PRECO_CENTAVOS);
    }

    @Transactional
    public void concederVip(Operador op, UUID empresaId, String chave, AssinaturaDto.ConcessaoVip dados) {
        alterarVip(op, empresaId, chave, OperacaoPlataforma.CONCEDER_VIP, dados.motivo(), dados.terminaEm());
    }

    @Transactional
    public void revogarVip(Operador op, UUID empresaId, String chave, AssinaturaDto.RevogacaoVip dados) {
        alterarVip(op, empresaId, chave, OperacaoPlataforma.REVOGAR_VIP, dados.motivo(), null);
    }

    private void alterarVip(Operador op, UUID empresaId, String chave, OperacaoPlataforma operacao,
            String motivo, Instant fim) {
        exigirPlataforma(op);
        String chaveValidada = Idempotencia.chave(chave);
        String motivoNormalizado = motivo.strip();
        Instant fimNormalizado = fim == null ? null : fim.truncatedTo(ChronoUnit.MICROS);
        var assinatura = assinaturas.bloquear(empresaId).orElseThrow(RegraException::ausente);
        var repeticao = auditoria.findByEmpresaIdAndChaveIdempotencia(empresaId, chaveValidada);
        if (repeticao.isPresent()) {
            repeticao.get().verificarRepeticao(op.id(), operacao, motivoNormalizado, fimNormalizado);
            return;
        }
        if (operacao == OperacaoPlataforma.CONCEDER_VIP && assinaturas.temCheckoutIncompativel(assinatura.getId())) {
            throw RegraException.conflito("VIP_INCOMPATIVEL", "A assinatura possui Checkout em andamento ou com cobrança vinculada.");
        }
        Instant agora = clock.instant().truncatedTo(ChronoUnit.MICROS);
        registrarExpiracao(assinatura, agora);
        var anterior = assinatura.estado();
        if (operacao == OperacaoPlataforma.CONCEDER_VIP) {
            assinatura.concederVip(agora, fimNormalizado);
        } else {
            assinatura.revogarVip(agora);
        }
        auditoria.save(new AuditoriaAdministrativa(empresaId, op.id(), operacao, motivoNormalizado, agora,
                chaveValidada, anterior, assinatura.estado()));
    }

    @Transactional
    public void registrarExpiracoesVip() {
        Instant agora = clock.instant();
        assinaturas.bloquearVipsExpirados(agora).forEach(a -> registrarExpiracao(a, agora));
    }

    void registrarExpiracao(Assinatura assinatura, Instant agora) {
        if (assinatura.vipExpirado(agora)) {
            var anterior = assinatura.estado();
            assinatura.registrarExpiracao(agora);
            auditoria.save(new AuditoriaAdministrativa(assinatura.getEmpresa().getId(), null,
                    OperacaoPlataforma.EXPIRAR_VIP, "Fim da vigência", agora, null, anterior, assinatura.estado()));
        }
    }

    private static void exigirPlataforma(Operador op) {
        if (op.perfil() != Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
    }
}
