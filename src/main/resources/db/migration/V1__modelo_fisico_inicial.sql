-- Schema inicial do BWS ERP. IDs e instantes são atribuídos pela aplicação.
-- Nenhum dado comercial ou usuário padrão é inserido nesta migration.

CREATE TABLE usuario (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    nome varchar(120) NOT NULL,
    email varchar(254) NOT NULL,
    senha_hash varchar(100) NOT NULL,
    perfil varchar(20) NOT NULL,
    ativo boolean NOT NULL,
    CONSTRAINT pk_usuario PRIMARY KEY (id),
    CONSTRAINT uk_usuario_email UNIQUE (email),
    CONSTRAINT ck_usuario_nome CHECK (btrim(nome) <> ''),
    CONSTRAINT ck_usuario_email_normalizado CHECK (email = btrim(email) AND email = lower(email)),
    CONSTRAINT ck_usuario_perfil CHECK (perfil IN ('ADMIN', 'VENDEDOR')),
    CONSTRAINT fk_usuario_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_usuario_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE cliente (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    nome varchar(160) NOT NULL,
    documento varchar(30),
    telefone varchar(30),
    tipo varchar(30) NOT NULL,
    ativo boolean NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT pk_cliente PRIMARY KEY (id),
    CONSTRAINT ck_cliente_nome CHECK (btrim(nome) <> ''),
    CONSTRAINT ck_cliente_tipo CHECK (tipo IN ('PF', 'RESTAURANTE', 'MERCADO', 'DISTRIBUIDOR', 'OUTRO')),
    CONSTRAINT ck_cliente_version CHECK (version >= 0),
    CONSTRAINT fk_cliente_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_cliente_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE produto (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    sku varchar(64) NOT NULL,
    nome varchar(160) NOT NULL,
    descricao varchar(2000),
    peso_gramas integer,
    preco_venda numeric(19,2) NOT NULL,
    perecivel boolean NOT NULL,
    ativo boolean NOT NULL,
    CONSTRAINT pk_produto PRIMARY KEY (id),
    CONSTRAINT uk_produto_sku UNIQUE (sku),
    CONSTRAINT ck_produto_sku_normalizado CHECK (sku = btrim(sku) AND sku = upper(sku)),
    CONSTRAINT ck_produto_nome CHECK (btrim(nome) <> ''),
    CONSTRAINT ck_produto_peso CHECK (peso_gramas IS NULL OR peso_gramas > 0),
    CONSTRAINT ck_produto_preco CHECK (preco_venda > 0 AND preco_venda <> 'NaN'::numeric),
    CONSTRAINT fk_produto_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_produto_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE lote (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    produto_id uuid NOT NULL,
    codigo varchar(80) NOT NULL,
    fabricacao date,
    validade date,
    custo_unitario numeric(19,2) NOT NULL,
    saldo_atual integer DEFAULT 0 NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT pk_lote PRIMARY KEY (id),
    CONSTRAINT uk_lote_produto_codigo UNIQUE (produto_id, codigo),
    CONSTRAINT uq_lote_id_produto UNIQUE (id, produto_id),
    CONSTRAINT ck_lote_codigo CHECK (btrim(codigo) <> ''),
    CONSTRAINT ck_lote_custo CHECK (custo_unitario >= 0 AND custo_unitario <> 'NaN'::numeric),
    CONSTRAINT ck_lote_saldo CHECK (saldo_atual >= 0),
    CONSTRAINT ck_lote_datas CHECK (fabricacao IS NULL OR validade IS NULL OR fabricacao <= validade),
    CONSTRAINT ck_lote_version CHECK (version >= 0),
    CONSTRAINT fk_lote_produto FOREIGN KEY (produto_id) REFERENCES produto (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lote_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lote_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE venda (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    usuario_id uuid NOT NULL,
    cliente_id uuid,
    data_venda timestamp(6) with time zone NOT NULL,
    canal varchar(25) NOT NULL,
    status varchar(20) NOT NULL,
    valor_total numeric(19,2) NOT NULL,
    chave_idempotencia varchar(100) NOT NULL,
    payload_hash varchar(64) NOT NULL,
    motivo_cancelamento varchar(500),
    cancelada_em timestamp(6) with time zone,
    cancelada_por uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT pk_venda PRIMARY KEY (id),
    CONSTRAINT uk_venda_usuario_chave UNIQUE (usuario_id, chave_idempotencia),
    CONSTRAINT ck_venda_canal CHECK (canal IN ('PORTA_A_PORTA', 'VENDA_DIRETA')),
    CONSTRAINT ck_venda_status CHECK (status IN ('CONFIRMADA', 'CANCELADA')),
    CONSTRAINT ck_venda_total CHECK (valor_total > 0 AND valor_total <> 'NaN'::numeric),
    CONSTRAINT ck_venda_chave CHECK (chave_idempotencia ~ '^[A-Za-z0-9._:-]{1,100}$'),
    CONSTRAINT ck_venda_hash CHECK (payload_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_venda_cancelamento CHECK (
        (status = 'CONFIRMADA' AND motivo_cancelamento IS NULL AND cancelada_em IS NULL AND cancelada_por IS NULL)
        OR
        (status = 'CANCELADA' AND motivo_cancelamento IS NOT NULL AND btrim(motivo_cancelamento) <> ''
            AND cancelada_em IS NOT NULL AND cancelada_por IS NOT NULL)
    ),
    CONSTRAINT ck_venda_version CHECK (version >= 0),
    CONSTRAINT fk_venda_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_venda_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id) ON DELETE RESTRICT,
    CONSTRAINT fk_venda_cancelada_por FOREIGN KEY (cancelada_por) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_venda_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_venda_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE item_venda (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    venda_id uuid NOT NULL,
    lote_id uuid NOT NULL,
    produto_id uuid NOT NULL,
    quantidade integer NOT NULL,
    valor_unitario numeric(19,2) NOT NULL,
    custo_unitario_snapshot numeric(19,2) NOT NULL,
    CONSTRAINT pk_item_venda PRIMARY KEY (id),
    CONSTRAINT uq_item_venda_id_lote UNIQUE (id, lote_id),
    CONSTRAINT ck_item_quantidade CHECK (quantidade > 0),
    CONSTRAINT ck_item_valor CHECK (valor_unitario > 0 AND valor_unitario <> 'NaN'::numeric),
    CONSTRAINT ck_item_custo CHECK (
        custo_unitario_snapshot >= 0 AND custo_unitario_snapshot <> 'NaN'::numeric
    ),
    CONSTRAINT fk_item_venda FOREIGN KEY (venda_id) REFERENCES venda (id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_lote_produto FOREIGN KEY (lote_id, produto_id)
        REFERENCES lote (id, produto_id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE pagamento (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    venda_id uuid NOT NULL,
    usuario_id uuid NOT NULL,
    valor numeric(19,2) NOT NULL,
    forma varchar(20) NOT NULL,
    recebido_em timestamp(6) with time zone NOT NULL,
    status varchar(20) NOT NULL,
    motivo_estorno varchar(500),
    estornado_em timestamp(6) with time zone,
    estornado_por uuid,
    chave_idempotencia varchar(100) NOT NULL,
    payload_hash varchar(64) NOT NULL,
    CONSTRAINT pk_pagamento PRIMARY KEY (id),
    CONSTRAINT uk_pagamento_idempotencia UNIQUE (venda_id, usuario_id, chave_idempotencia),
    CONSTRAINT ck_pagamento_valor CHECK (valor > 0 AND valor <> 'NaN'::numeric),
    CONSTRAINT ck_pagamento_forma CHECK (forma IN ('PIX', 'DINHEIRO', 'CARTAO', 'BOLETO', 'TRANSFERENCIA')),
    CONSTRAINT ck_pagamento_status CHECK (status IN ('RECEBIDO', 'ESTORNADO')),
    CONSTRAINT ck_pagamento_chave CHECK (chave_idempotencia ~ '^[A-Za-z0-9._:-]{1,100}$'),
    CONSTRAINT ck_pagamento_hash CHECK (payload_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_pagamento_estorno CHECK (
        (status = 'RECEBIDO' AND motivo_estorno IS NULL AND estornado_em IS NULL AND estornado_por IS NULL)
        OR
        (status = 'ESTORNADO' AND motivo_estorno IS NOT NULL AND btrim(motivo_estorno) <> ''
            AND estornado_em IS NOT NULL AND estornado_por IS NOT NULL)
    ),
    CONSTRAINT fk_pagamento_venda FOREIGN KEY (venda_id) REFERENCES venda (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pagamento_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pagamento_estornado_por FOREIGN KEY (estornado_por) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pagamento_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pagamento_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

CREATE TABLE mov_estoque (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    lote_id uuid NOT NULL,
    item_venda_id uuid,
    usuario_id uuid NOT NULL,
    tipo varchar(20) NOT NULL,
    delta_quantidade integer NOT NULL,
    motivo varchar(500),
    CONSTRAINT pk_mov_estoque PRIMARY KEY (id),
    CONSTRAINT ck_mov_tipo CHECK (tipo IN ('ENTRADA', 'SAIDA', 'PERDA', 'DEVOLUCAO', 'AJUSTE')),
    CONSTRAINT ck_mov_sinal CHECK (
        (tipo IN ('ENTRADA', 'DEVOLUCAO') AND delta_quantidade > 0)
        OR (tipo IN ('SAIDA', 'PERDA') AND delta_quantidade < 0)
        OR (tipo = 'AJUSTE' AND delta_quantidade <> 0)
    ),
    CONSTRAINT ck_mov_motivo CHECK (
        tipo NOT IN ('PERDA', 'AJUSTE', 'DEVOLUCAO') OR (motivo IS NOT NULL AND btrim(motivo) <> '')
    ),
    CONSTRAINT ck_mov_item CHECK (
        (tipo IN ('SAIDA', 'DEVOLUCAO') AND item_venda_id IS NOT NULL)
        OR (tipo IN ('ENTRADA', 'PERDA', 'AJUSTE') AND item_venda_id IS NULL)
    ),
    CONSTRAINT fk_mov_lote FOREIGN KEY (lote_id) REFERENCES lote (id) ON DELETE RESTRICT,
    CONSTRAINT fk_mov_item_lote FOREIGN KEY (item_venda_id, lote_id)
        REFERENCES item_venda (id, lote_id) ON DELETE RESTRICT,
    CONSTRAINT fk_mov_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_mov_created_by FOREIGN KEY (created_by) REFERENCES usuario (id) ON DELETE RESTRICT,
    CONSTRAINT fk_mov_updated_by FOREIGN KEY (updated_by) REFERENCES usuario (id) ON DELETE RESTRICT
);

-- Índices de FKs sem índice útil por prefixo e dos acessos observados nos
-- repositories. Índices que já atendem outra FK não são repetidos.
CREATE INDEX ix_usuario_created_by ON usuario (created_by);
CREATE INDEX ix_usuario_updated_by ON usuario (updated_by);
CREATE INDEX ix_cliente_created_by ON cliente (created_by);
CREATE INDEX ix_cliente_updated_by ON cliente (updated_by);
CREATE INDEX ix_produto_created_by ON produto (created_by);
CREATE INDEX ix_produto_updated_by ON produto (updated_by);
CREATE INDEX ix_lote_produto_id ON lote (produto_id, id);
CREATE INDEX ix_lote_created_by ON lote (created_by);
CREATE INDEX ix_lote_updated_by ON lote (updated_by);
CREATE INDEX ix_venda_usuario_data ON venda (usuario_id, data_venda);
CREATE INDEX ix_venda_cliente ON venda (cliente_id);
CREATE INDEX ix_venda_data ON venda (data_venda);
CREATE INDEX ix_venda_cancelada_por ON venda (cancelada_por);
CREATE INDEX ix_venda_created_by ON venda (created_by);
CREATE INDEX ix_venda_updated_by ON venda (updated_by);
CREATE INDEX ix_item_venda ON item_venda (venda_id);
CREATE INDEX ix_item_lote ON item_venda (lote_id);
CREATE INDEX ix_item_created_by ON item_venda (created_by);
CREATE INDEX ix_item_updated_by ON item_venda (updated_by);
CREATE INDEX ix_pagamento_venda_status ON pagamento (venda_id, status);
CREATE INDEX ix_pagamento_venda_data ON pagamento (venda_id, recebido_em, id);
CREATE INDEX ix_pagamento_usuario ON pagamento (usuario_id);
CREATE INDEX ix_pagamento_estornado_por ON pagamento (estornado_por);
CREATE INDEX ix_pagamento_created_by ON pagamento (created_by);
CREATE INDEX ix_pagamento_updated_by ON pagamento (updated_by);
CREATE INDEX ix_mov_lote_data ON mov_estoque (lote_id, created_at, id);
CREATE INDEX ix_mov_data ON mov_estoque (created_at, id);
CREATE INDEX ix_mov_item_lote ON mov_estoque (item_venda_id, lote_id);
CREATE INDEX ix_mov_usuario ON mov_estoque (usuario_id);
CREATE INDEX ix_mov_created_by ON mov_estoque (created_by);
CREATE INDEX ix_mov_updated_by ON mov_estoque (updated_by);
