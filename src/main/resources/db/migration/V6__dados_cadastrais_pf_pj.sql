ALTER TABLE usuario
    ADD COLUMN cpf varchar(11),
    ADD COLUMN telefone varchar(11),
    ADD CONSTRAINT uk_usuario_cpf UNIQUE (cpf),
    ADD CONSTRAINT ck_usuario_contato_cadastral CHECK (
        (cpf IS NULL AND telefone IS NULL)
        OR (cpf IS NOT NULL AND telefone IS NOT NULL
            AND cpf ~ '^[0-9]{11}$' AND telefone ~ '^[1-9][0-9]{9,10}$')
    );

ALTER TABLE empresa
    ADD COLUMN razao_social varchar(160),
    ADD COLUMN cnpj varchar(14),
    ADD COLUMN cep varchar(8),
    ADD COLUMN logradouro varchar(160),
    ADD COLUMN numero varchar(20),
    ADD COLUMN complemento varchar(120),
    ADD COLUMN bairro varchar(120),
    ADD COLUMN cidade varchar(120),
    ADD COLUMN uf varchar(2),
    ADD CONSTRAINT uk_empresa_cnpj UNIQUE (cnpj),
    ADD CONSTRAINT ck_empresa_dados_pj CHECK (
        (razao_social IS NULL AND cnpj IS NULL)
        OR (razao_social IS NOT NULL AND cnpj IS NOT NULL AND cep IS NOT NULL
            AND btrim(razao_social) <> '' AND cnpj ~ '^[A-Z0-9]{12}[0-9]{2}$')
    ),
    ADD CONSTRAINT ck_empresa_endereco_cadastral CHECK (
        num_nonnulls(cep, logradouro, numero, complemento, bairro, cidade, uf) = 0
        OR (num_nonnulls(cep, logradouro, numero, bairro, cidade, uf) = 6
            AND cep ~ '^[0-9]{8}$' AND uf ~ '^[A-Z]{2}$'
            AND btrim(logradouro) <> '' AND btrim(numero) <> ''
            AND btrim(bairro) <> '' AND btrim(cidade) <> '')
    );
