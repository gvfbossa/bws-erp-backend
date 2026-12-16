package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.OperacaoPlataforma;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "auditoria_administrativa")
public class AuditoriaAdministrativa {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID empresaId;

    private UUID atorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OperacaoPlataforma operacao;

    @Column(nullable = false, length = 240)
    private String motivo;

    @Column(nullable = false)
    private Instant momento;

    @Column(nullable = false, length = 16)
    private String resultado = "APLICADA";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ModalidadeAssinatura modalidadeAnterior;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SituacaoAssinatura situacaoAnterior;

    private Instant inicioAnterior;
    private Instant fimAnterior;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ModalidadeAssinatura modalidadeAtual;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SituacaoAssinatura situacaoAtual;

    private Instant inicioAtual;
    private Instant fimAtual;

    @Column(length = 100)
    private String chaveIdempotencia;

    protected AuditoriaAdministrativa() {
    }

    public AuditoriaAdministrativa(UUID empresaId, UUID atorId, OperacaoPlataforma operacao,
            String motivo, Instant momento, String chaveIdempotencia, Assinatura.Estado anterior,
            Assinatura.Estado atual) {
        this.empresaId = empresaId;
        this.atorId = atorId;
        this.operacao = operacao;
        this.motivo = motivo;
        this.momento = momento;
        this.chaveIdempotencia = chaveIdempotencia;
        modalidadeAnterior = anterior.modalidade();
        situacaoAnterior = anterior.situacao();
        inicioAnterior = anterior.inicio();
        fimAnterior = anterior.fim();
        modalidadeAtual = atual.modalidade();
        situacaoAtual = atual.situacao();
        inicioAtual = atual.inicio();
        fimAtual = atual.fim();
    }

    public void verificarRepeticao(UUID ator, OperacaoPlataforma tipo, String motivo, Instant fim) {
        if (!Objects.equals(atorId, ator) || operacao != tipo || !this.motivo.equals(motivo)
                || (tipo == OperacaoPlataforma.CONCEDER_VIP && !Objects.equals(fimAtual, fim))) {
            throw RegraException.conflito("CHAVE_REUTILIZADA",
                    "Chave de idempotência já utilizada com conteúdo diferente.");
        }
    }
}
