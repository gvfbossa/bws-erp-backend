-- A V1/V2 era monoempresa. Todos os registros legados pertencem à mesma empresa.
-- Executar em janela sem escritores da versão anterior. Flyway aplica a V3 em uma transação.

CREATE TABLE empresa (
    id uuid PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    nome varchar(160) NOT NULL,
    ativo boolean NOT NULL,
    CONSTRAINT ck_empresa_nome CHECK (btrim(nome) <> '')
);

-- Em banco vazio, o bootstrap cria a empresa com o nome configurado.
INSERT INTO empresa (id, created_at, updated_at, nome, ativo)
SELECT '00000000-0000-4000-8000-000000000001', current_timestamp, current_timestamp, 'Empresa inicial', true
WHERE EXISTS (SELECT 1 FROM usuario)
   OR EXISTS (SELECT 1 FROM cliente)
   OR EXISTS (SELECT 1 FROM produto)
   OR EXISTS (SELECT 1 FROM lote)
   OR EXISTS (SELECT 1 FROM venda)
   OR EXISTS (SELECT 1 FROM item_venda)
   OR EXISTS (SELECT 1 FROM pagamento)
   OR EXISTS (SELECT 1 FROM mov_estoque)
   OR EXISTS (SELECT 1 FROM sessao)
   OR EXISTS (SELECT 1 FROM refresh_token);

ALTER TABLE usuario ADD COLUMN empresa_id uuid;
UPDATE usuario SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE usuario
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_usuario_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE cliente ADD COLUMN empresa_id uuid;
UPDATE cliente SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE cliente
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_cliente_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE produto ADD COLUMN empresa_id uuid;
UPDATE produto SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE produto
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_produto_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE lote ADD COLUMN empresa_id uuid;
UPDATE lote SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE lote
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_lote_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE venda ADD COLUMN empresa_id uuid;
UPDATE venda SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE venda
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_venda_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE item_venda ADD COLUMN empresa_id uuid;
UPDATE item_venda SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE item_venda
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_item_venda_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE pagamento ADD COLUMN empresa_id uuid;
UPDATE pagamento SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE pagamento
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_pagamento_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE mov_estoque ADD COLUMN empresa_id uuid;
UPDATE mov_estoque SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE mov_estoque
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_mov_estoque_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE sessao ADD COLUMN empresa_id uuid;
UPDATE sessao SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE sessao
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_sessao_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

ALTER TABLE refresh_token ADD COLUMN empresa_id uuid;
UPDATE refresh_token SET empresa_id = '00000000-0000-4000-8000-000000000001';
ALTER TABLE refresh_token
    ALTER COLUMN empresa_id SET NOT NULL,
    ADD CONSTRAINT fk_refresh_token_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE RESTRICT;

-- Substituir FKs para exigir a mesma empresa, incluindo os vínculos de auditoria.

ALTER TABLE usuario
    DROP CONSTRAINT fk_usuario_created_by,
    DROP CONSTRAINT fk_usuario_updated_by;

ALTER TABLE cliente
    DROP CONSTRAINT fk_cliente_created_by,
    DROP CONSTRAINT fk_cliente_updated_by;

ALTER TABLE produto
    DROP CONSTRAINT fk_produto_created_by,
    DROP CONSTRAINT fk_produto_updated_by;

ALTER TABLE lote
    DROP CONSTRAINT fk_lote_produto,
    DROP CONSTRAINT fk_lote_created_by,
    DROP CONSTRAINT fk_lote_updated_by;

ALTER TABLE venda
    DROP CONSTRAINT fk_venda_usuario,
    DROP CONSTRAINT fk_venda_cliente,
    DROP CONSTRAINT fk_venda_cancelada_por,
    DROP CONSTRAINT fk_venda_created_by,
    DROP CONSTRAINT fk_venda_updated_by;

ALTER TABLE item_venda
    DROP CONSTRAINT fk_item_venda,
    DROP CONSTRAINT fk_item_lote_produto,
    DROP CONSTRAINT fk_item_created_by,
    DROP CONSTRAINT fk_item_updated_by;

ALTER TABLE pagamento
    DROP CONSTRAINT fk_pagamento_venda,
    DROP CONSTRAINT fk_pagamento_usuario,
    DROP CONSTRAINT fk_pagamento_estornado_por,
    DROP CONSTRAINT fk_pagamento_created_by,
    DROP CONSTRAINT fk_pagamento_updated_by;

ALTER TABLE mov_estoque
    DROP CONSTRAINT fk_mov_lote,
    DROP CONSTRAINT fk_mov_item_lote,
    DROP CONSTRAINT fk_mov_usuario,
    DROP CONSTRAINT fk_mov_created_by,
    DROP CONSTRAINT fk_mov_updated_by;

ALTER TABLE sessao
    DROP CONSTRAINT sessao_created_by_fkey,
    DROP CONSTRAINT sessao_updated_by_fkey,
    DROP CONSTRAINT sessao_usuario_id_fkey;

ALTER TABLE refresh_token
    DROP CONSTRAINT refresh_token_created_by_fkey,
    DROP CONSTRAINT refresh_token_updated_by_fkey,
    DROP CONSTRAINT refresh_token_sessao_id_fkey;

ALTER TABLE usuario
    ADD CONSTRAINT uq_usuario_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE cliente
    ADD CONSTRAINT uq_cliente_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE produto
    DROP CONSTRAINT uk_produto_sku,
    ADD CONSTRAINT uk_produto_sku UNIQUE (empresa_id, sku),
    ADD CONSTRAINT uq_produto_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE lote
    DROP CONSTRAINT uk_lote_produto_codigo,
    DROP CONSTRAINT uq_lote_id_produto,
    ADD CONSTRAINT uk_lote_produto_codigo UNIQUE (empresa_id, produto_id, codigo),
    ADD CONSTRAINT uq_lote_id_produto UNIQUE (empresa_id, id, produto_id),
    ADD CONSTRAINT uq_lote_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE venda
    DROP CONSTRAINT uk_venda_usuario_chave,
    ADD CONSTRAINT uk_venda_usuario_chave UNIQUE (empresa_id, usuario_id, chave_idempotencia),
    ADD CONSTRAINT uq_venda_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE item_venda
    DROP CONSTRAINT uq_item_venda_id_lote,
    ADD CONSTRAINT uq_item_venda_id_lote UNIQUE (empresa_id, id, lote_id);

ALTER TABLE pagamento
    DROP CONSTRAINT uk_pagamento_idempotencia,
    ADD CONSTRAINT uk_pagamento_idempotencia UNIQUE (empresa_id, venda_id, usuario_id, chave_idempotencia);

ALTER TABLE sessao
    ADD CONSTRAINT uq_sessao_empresa_id UNIQUE (empresa_id, id);

ALTER TABLE usuario
    ADD CONSTRAINT fk_usuario_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_usuario_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE cliente
    ADD CONSTRAINT fk_cliente_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_cliente_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE produto
    ADD CONSTRAINT fk_produto_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_produto_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE lote
    ADD CONSTRAINT fk_lote_produto FOREIGN KEY (empresa_id, produto_id)
        REFERENCES produto (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_lote_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_lote_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE venda
    ADD CONSTRAINT fk_venda_usuario FOREIGN KEY (empresa_id, usuario_id)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_venda_cliente FOREIGN KEY (empresa_id, cliente_id)
        REFERENCES cliente (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_venda_cancelada_por FOREIGN KEY (empresa_id, cancelada_por)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_venda_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_venda_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE item_venda
    ADD CONSTRAINT fk_item_venda FOREIGN KEY (empresa_id, venda_id)
        REFERENCES venda (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_item_lote_produto FOREIGN KEY (empresa_id, lote_id, produto_id)
        REFERENCES lote (empresa_id, id, produto_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_item_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_item_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE pagamento
    ADD CONSTRAINT fk_pagamento_venda FOREIGN KEY (empresa_id, venda_id)
        REFERENCES venda (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_pagamento_usuario FOREIGN KEY (empresa_id, usuario_id)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_pagamento_estornado_por FOREIGN KEY (empresa_id, estornado_por)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_pagamento_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_pagamento_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE mov_estoque
    ADD CONSTRAINT fk_mov_lote FOREIGN KEY (empresa_id, lote_id)
        REFERENCES lote (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_mov_item_lote FOREIGN KEY (empresa_id, item_venda_id, lote_id)
        REFERENCES item_venda (empresa_id, id, lote_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_mov_usuario FOREIGN KEY (empresa_id, usuario_id)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_mov_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_mov_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE sessao
    ADD CONSTRAINT sessao_created_by_fkey FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT sessao_updated_by_fkey FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT sessao_usuario_id_fkey FOREIGN KEY (empresa_id, usuario_id)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE refresh_token
    ADD CONSTRAINT refresh_token_created_by_fkey FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT refresh_token_updated_by_fkey FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT refresh_token_sessao_id_fkey FOREIGN KEY (empresa_id, sessao_id)
        REFERENCES sessao (empresa_id, id) ON DELETE RESTRICT;

ALTER TABLE empresa
    ADD CONSTRAINT fk_empresa_created_by FOREIGN KEY (id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_empresa_updated_by FOREIGN KEY (id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT;

-- Índices das listagens e agregações cuja primeira condição é empresa_id.
CREATE INDEX ix_venda_empresa_data ON venda (empresa_id, data_venda);
CREATE INDEX ix_mov_empresa_data ON mov_estoque (empresa_id, created_at, id);
CREATE INDEX ix_pagamento_empresa_data ON pagamento (empresa_id, recebido_em, id);
CREATE INDEX ix_usuario_empresa_admin ON usuario (empresa_id, perfil) WHERE ativo;
CREATE INDEX ix_refresh_empresa ON refresh_token (empresa_id);
