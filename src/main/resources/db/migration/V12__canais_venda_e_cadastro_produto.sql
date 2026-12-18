ALTER TABLE venda
    DROP CONSTRAINT ck_venda_canal,
    ADD CONSTRAINT ck_venda_canal CHECK (canal IN (
        'VENDA_DIRETA', 'PORTA_A_PORTA', 'LOJA_FISICA', 'WHATSAPP', 'REDES_SOCIAIS',
        'LOJA_VIRTUAL', 'MARKETPLACE', 'TELEFONE', 'OUTROS'
    ));

ALTER TABLE produto
    ADD COLUMN chave_cadastro varchar(100),
    ADD COLUMN cadastro_hash varchar(64),
    ADD CONSTRAINT ck_produto_cadastro_chave CHECK (
        (chave_cadastro IS NULL AND cadastro_hash IS NULL)
        OR (chave_cadastro IS NOT NULL AND cadastro_hash IS NOT NULL AND created_by IS NOT NULL)
    ),
    ADD CONSTRAINT uk_produto_cadastro_chave UNIQUE (empresa_id, created_by, chave_cadastro);
