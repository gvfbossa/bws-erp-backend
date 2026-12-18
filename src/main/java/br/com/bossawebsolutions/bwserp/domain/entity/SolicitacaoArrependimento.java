package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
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
@Table(name = "solicitacao_arrependimento")
public class SolicitacaoArrependimento {

    public static final String FORMATO_REFERENCIA_REEMBOLSO = "re_[A-Za-z0-9]+";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID empresaId;

    @Column(nullable = false, updatable = false)
    private UUID solicitanteId;

    @Column(nullable = false, updatable = false)
    private UUID assinaturaId;

    @Column(nullable = false, updatable = false, unique = true)
    private UUID tentativaId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SituacaoArrependimento situacao;

    private UUID analistaId;
    private Instant analisadaEm;
    private UUID concluinteId;
    private Instant concluidaEm;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ResultadoArrependimento resultado;

    @Column(length = 1000)
    private String fundamentacao;

    @Column(unique = true)
    private String referenciaReembolso;

    protected SolicitacaoArrependimento() {
    }

    public SolicitacaoArrependimento(UUID empresaId, UUID solicitanteId, UUID assinaturaId, UUID tentativaId,
            Instant recebidaEm) {
        this.empresaId = Objects.requireNonNull(empresaId);
        this.solicitanteId = Objects.requireNonNull(solicitanteId);
        this.assinaturaId = Objects.requireNonNull(assinaturaId);
        this.tentativaId = Objects.requireNonNull(tentativaId);
        this.createdAt = Objects.requireNonNull(recebidaEm);
        this.situacao = SituacaoArrependimento.RECEBIDA;
    }

    public void iniciarAnalise(UUID operador, Instant momento) {
        if (situacao == SituacaoArrependimento.CONCLUIDA) {
            throw transicaoInvalida();
        }
        if (situacao == SituacaoArrependimento.RECEBIDA) {
            analistaId = Objects.requireNonNull(operador);
            analisadaEm = instanteDaTransicao(momento, createdAt);
            situacao = SituacaoArrependimento.EM_ANALISE;
        }
    }

    public void concluir(UUID operador, Instant momento, ResultadoArrependimento decisao,
            String motivo, String referencia) {
        String texto = motivo == null ? "" : motivo.strip();
        if (decisao == null || texto.isEmpty() || texto.length() > 1000
                || (decisao == ResultadoArrependimento.ACOLHIDA_COM_REEMBOLSO
                    ? referencia == null || referencia.length() > 255 || !referencia.matches(FORMATO_REFERENCIA_REEMBOLSO)
                    : referencia != null)) {
            throw RegraException.validacao("CONCLUSAO_ARREPENDIMENTO_INVALIDA",
                    "Informe o resultado e a fundamentação. A referência Stripe é exigida somente com reembolso.");
        }

        if (situacao == SituacaoArrependimento.CONCLUIDA && concluinteId.equals(operador) && resultado == decisao
                && fundamentacao.equals(texto) && Objects.equals(referenciaReembolso, referencia)) {
            return;
        }
        if (situacao != SituacaoArrependimento.EM_ANALISE) {
            throw transicaoInvalida();
        }

        concluinteId = Objects.requireNonNull(operador);
        concluidaEm = instanteDaTransicao(momento, analisadaEm);
        resultado = decisao;
        fundamentacao = texto;
        referenciaReembolso = referencia;
        situacao = SituacaoArrependimento.CONCLUIDA;
    }

    private static Instant instanteDaTransicao(Instant momento, Instant anterior) {
        return momento.isBefore(anterior) ? anterior : momento;
    }

    private static RegraException transicaoInvalida() {
        return RegraException.conflito("SITUACAO_ARREPENDIMENTO_INCOMPATIVEL",
                "A situação atual não permite esta operação.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getEmpresaId() {
        return empresaId;
    }

    public UUID getSolicitanteId() {
        return solicitanteId;
    }

    public UUID getTentativaId() {
        return tentativaId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public SituacaoArrependimento getSituacao() {
        return situacao;
    }

    public UUID getAnalistaId() {
        return analistaId;
    }

    public Instant getAnalisadaEm() {
        return analisadaEm;
    }

    public UUID getConcluinteId() {
        return concluinteId;
    }

    public Instant getConcluidaEm() {
        return concluidaEm;
    }

    public ResultadoArrependimento getResultado() {
        return resultado;
    }

    public String getFundamentacao() {
        return fundamentacao;
    }

    public String getReferenciaReembolso() {
        return referenciaReembolso;
    }
}
