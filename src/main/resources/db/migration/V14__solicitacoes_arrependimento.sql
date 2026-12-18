CREATE TABLE solicitacao_arrependimento (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL,
    solicitante_id uuid NOT NULL,
    assinatura_id uuid NOT NULL,
    tentativa_id uuid NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    situacao varchar(16) NOT NULL,
    analista_id uuid REFERENCES usuario (id) ON DELETE RESTRICT,
    analisada_em timestamptz,
    concluinte_id uuid REFERENCES usuario (id) ON DELETE RESTRICT,
    concluida_em timestamptz,
    resultado varchar(32),
    fundamentacao varchar(1000),
    referencia_reembolso varchar(255) UNIQUE,
    FOREIGN KEY (empresa_id, solicitante_id) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (empresa_id, assinatura_id) REFERENCES assinatura (empresa_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (assinatura_id, tentativa_id) REFERENCES tentativa_checkout (assinatura_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_arrependimento_analise CHECK (
        (situacao = 'RECEBIDA' AND num_nonnulls(analista_id, analisada_em) = 0)
        OR (situacao IN ('EM_ANALISE', 'CONCLUIDA') AND num_nonnulls(analista_id, analisada_em) = 2
            AND analisada_em >= created_at)
    ),
    CONSTRAINT ck_arrependimento_conclusao CHECK (
        (situacao IN ('RECEBIDA', 'EM_ANALISE')
            AND num_nonnulls(concluinte_id, concluida_em, resultado, fundamentacao, referencia_reembolso) = 0)
        OR (situacao = 'CONCLUIDA' AND num_nonnulls(concluinte_id, concluida_em, resultado, fundamentacao) = 4
            AND concluida_em >= analisada_em AND btrim(fundamentacao) <> ''
            AND ((resultado = 'ACOLHIDA_COM_REEMBOLSO' AND referencia_reembolso IS NOT NULL
                    AND referencia_reembolso ~ '^re_[A-Za-z0-9]+$')
                OR (resultado IN ('ACOLHIDA_SEM_REEMBOLSO', 'NAO_ACOLHIDA') AND referencia_reembolso IS NULL)))
    )
);

CREATE INDEX ix_arrependimento_empresa_data ON solicitacao_arrependimento (empresa_id, created_at DESC, id);
CREATE INDEX ix_arrependimento_situacao_data ON solicitacao_arrependimento (situacao, created_at DESC, id);
CREATE INDEX ix_arrependimento_data ON solicitacao_arrependimento (created_at DESC, id);
