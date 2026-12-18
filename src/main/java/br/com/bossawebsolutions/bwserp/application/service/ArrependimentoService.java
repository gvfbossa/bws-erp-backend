package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ArrependimentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.Resultado;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.SolicitacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SolicitacaoArrependimentoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ArrependimentoService {

    private final AuthService auth;
    private final AssinaturaRepository assinaturas;
    private final TentativaCheckoutRepository tentativas;
    private final SolicitacaoArrependimentoRepository solicitacoes;
    private final Clock clock;

    public ArrependimentoService(AuthService auth, AssinaturaRepository assinaturas,
            TentativaCheckoutRepository tentativas, SolicitacaoArrependimentoRepository solicitacoes, Clock clock) {
        this.auth = auth;
        this.assinaturas = assinaturas;
        this.tentativas = tentativas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    @Transactional
    public Resultado<ArrependimentoDto.Protocolo> solicitar(Operador operador, UUID tentativaId) {
        operador.exigirAdmin();
        Instant recebidaEm = agora();
        auth.bloquearAdminCobranca(operador);
        var empresa = operador.empresaId();
        var assinatura = assinaturas.bloquear(empresa).orElseThrow(RegraException::ausente);

        var anterior = solicitacoes.findByTentativaIdAndEmpresaId(tentativaId, empresa);
        if (anterior.isPresent()) {
            return new Resultado<>(ArrependimentoDto.Protocolo.de(anterior.get()), true);
        }

        var tentativa = tentativas.findByIdAndAssinaturaEmpresaId(tentativaId, empresa)
                .orElseThrow(RegraException::ausente);
        if (tentativa.getStripeSubscriptionId() == null
                && (tentativa.getEstado() != EstadoCheckout.ABERTA || tentativa.getStripeSessionId() == null)) {
            throw RegraException.conflito("CONTRATACAO_NAO_IDENTIFICADA",
                    "A tentativa ainda não tem uma contratação ou sessão de pagamento identificável.");
        }

        var pedido = solicitacoes.save(new SolicitacaoArrependimento(empresa, operador.id(),
                assinatura.getId(), tentativaId, recebidaEm));
        return new Resultado<>(ArrependimentoDto.Protocolo.de(pedido), false);
    }

    public Pagina<ArrependimentoDto.Contratacao> listarContratacoes(Operador operador, int page, int size) {
        operador.exigirAdmin();
        var pagina = Pagina.pedido(page, size);
        return Pagina.de(tentativas.listarParaArrependimento(operador.empresaId(),
                PageRequest.of(pagina.getPageNumber(), pagina.getPageSize()))
                .map(t -> new ArrependimentoDto.Contratacao(t.getId(), t.getIniciadaEm(),
                        t.getStripeSubscriptionId() != null)));
    }

    public Pagina<ArrependimentoDto.Protocolo> listarProprias(Operador operador, int page, int size) {
        operador.exigirAdmin();
        return Pagina.de(solicitacoes.findByEmpresaId(operador.empresaId(), Pagina.pedido(page, size))
                .map(ArrependimentoDto.Protocolo::de));
    }

    public ArrependimentoDto.Protocolo consultarPropria(Operador operador, UUID protocolo) {
        operador.exigirAdmin();
        return solicitacoes.findByIdAndEmpresaId(protocolo, operador.empresaId())
                .map(ArrependimentoDto.Protocolo::de).orElseThrow(RegraException::ausente);
    }

    public Pagina<ArrependimentoDto.Resumo> listarAdministrativas(Operador operador, SituacaoArrependimento situacao,
            int page, int size) {
        exigirPlataforma(operador);
        var pagina = Pagina.pedido(page, size);
        var pedidos = situacao == null ? solicitacoes.findAll(pagina) : solicitacoes.findBySituacao(situacao, pagina);
        return Pagina.de(pedidos.map(ArrependimentoDto.Resumo::de));
    }

    public ArrependimentoDto.Detalhe consultarAdministrativa(Operador operador, UUID protocolo) {
        exigirPlataforma(operador);
        return detalhar(solicitacoes.findById(protocolo).orElseThrow(RegraException::ausente));
    }

    @Transactional
    public ArrependimentoDto.Detalhe iniciarAnalise(Operador operador, UUID protocolo) {
        exigirPlataforma(operador);
        var pedido = solicitacoes.bloquear(protocolo).orElseThrow(RegraException::ausente);
        pedido.iniciarAnalise(operador.id(), agora());
        return detalhar(pedido);
    }

    @Transactional
    public ArrependimentoDto.Detalhe concluir(Operador operador, UUID protocolo, ArrependimentoDto.Conclusao dados) {
        exigirPlataforma(operador);
        var pedido = solicitacoes.bloquear(protocolo).orElseThrow(RegraException::ausente);
        pedido.concluir(operador.id(), agora(), dados.resultado(), dados.fundamentacao(), dados.referenciaReembolso());
        return detalhar(pedido);
    }

    private ArrependimentoDto.Detalhe detalhar(SolicitacaoArrependimento pedido) {
        var tentativa = tentativas.findByIdAndAssinaturaEmpresaId(pedido.getTentativaId(), pedido.getEmpresaId())
                .orElseThrow(RegraException::ausente);
        return new ArrependimentoDto.Detalhe(ArrependimentoDto.Resumo.de(pedido), pedido.getAnalistaId(),
                pedido.getConcluinteId(), tentativa.getStripeSessionId(), tentativa.getStripeSubscriptionId(),
                tentativa.getStripeModoLive(), pedido.getReferenciaReembolso());
    }

    private Instant agora() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void exigirPlataforma(Operador operador) {
        if (operador.perfil() != Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
    }
}
