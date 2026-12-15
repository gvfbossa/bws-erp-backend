ALTER TABLE venda
    ADD COLUMN usuario_nome_no_evento varchar(120),
    ADD COLUMN cancelada_por_nome_no_evento varchar(120),
    ADD CONSTRAINT ck_venda_cancelamento_nome CHECK (cancelada_por_nome_no_evento IS NULL OR cancelada_por IS NOT NULL);

ALTER TABLE pagamento
    ADD COLUMN usuario_nome_no_evento varchar(120),
    ADD COLUMN estornado_por_nome_no_evento varchar(120),
    ADD CONSTRAINT ck_pagamento_estorno_nome CHECK (estornado_por_nome_no_evento IS NULL OR estornado_por IS NOT NULL),
    ADD CONSTRAINT uq_pagamento_empresa_venda_id UNIQUE (empresa_id, venda_id, id);

ALTER TABLE mov_estoque
    ADD COLUMN usuario_nome_no_evento varchar(120),
    ADD CONSTRAINT uq_mov_empresa_usuario_id UNIQUE (empresa_id, usuario_id, id);

CREATE TABLE operacao_comercial (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL,
    usuario_id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    tipo varchar(16) NOT NULL,
    venda_id uuid,
    pagamento_id uuid,
    chave varchar(100) NOT NULL,
    versao_conteudo smallint NOT NULL,
    payload_hash varchar(64) NOT NULL,
    conteudo text NOT NULL,
    concluida_em timestamp(6) with time zone,
    resultado text,
    movimento_id uuid,
    CONSTRAINT uk_operacao_escopo UNIQUE NULLS NOT DISTINCT
        (empresa_id, usuario_id, tipo, venda_id, pagamento_id, chave),
    CONSTRAINT fk_operacao_usuario FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_operacao_created_by FOREIGN KEY (empresa_id, created_by) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_operacao_updated_by FOREIGN KEY (empresa_id, updated_by) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_operacao_venda FOREIGN KEY (empresa_id, venda_id) REFERENCES venda (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_operacao_pagamento FOREIGN KEY (empresa_id, venda_id, pagamento_id)
        REFERENCES pagamento (empresa_id, venda_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_operacao_movimento FOREIGN KEY (empresa_id, usuario_id, movimento_id)
        REFERENCES mov_estoque (empresa_id, usuario_id, id) ON DELETE RESTRICT,
    CONSTRAINT uk_operacao_movimento UNIQUE (empresa_id, movimento_id),
    CONSTRAINT ck_operacao_alvo CHECK (
        (tipo IN ('VENDA', 'ESTOQUE') AND venda_id IS NULL AND pagamento_id IS NULL)
        OR (tipo IN ('RECEBIMENTO', 'CANCELAMENTO') AND venda_id IS NOT NULL AND pagamento_id IS NULL)
        OR (tipo = 'ESTORNO' AND venda_id IS NOT NULL AND pagamento_id IS NOT NULL)
    ),
    CONSTRAINT ck_operacao_resultado CHECK (
        (concluida_em IS NULL AND resultado IS NULL AND movimento_id IS NULL)
        OR (concluida_em IS NOT NULL AND resultado IS NOT NULL AND (tipo = 'ESTOQUE') = (movimento_id IS NOT NULL))
    ),
    CONSTRAINT ck_operacao_versao CHECK (versao_conteudo > 0),
    CONSTRAINT ck_operacao_conteudo CHECK (octet_length(conteudo) BETWEEN 1 AND 32768)
);

CREATE INDEX ix_operacao_usuario_data ON operacao_comercial (empresa_id, usuario_id, created_at DESC, id);
