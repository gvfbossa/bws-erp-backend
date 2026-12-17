INSERT INTO documento_juridico (id, tipo, versao, estado, conteudo, hash_sha256, vigencia_em)
SELECT id::uuid, tipo, 'teste-1', 'SINTETICO', conteudo, encode(sha256(convert_to(conteudo, 'UTF8')), 'hex'),
    '2000-01-01T00:00:00Z'::timestamptz
FROM (VALUES
    ('00000000-0000-4000-8000-000000064001', 'TERMOS_DE_USO', 'Termos sintéticos para homologação.'),
    ('00000000-0000-4000-8000-000000064002', 'CONDICOES_DE_ASSINATURA', 'Condições sintéticas para homologação.'),
    ('00000000-0000-4000-8000-000000064003', 'POLITICA_DE_PRIVACIDADE', 'Política sintética para homologação.')
) AS fixture(id, tipo, conteudo)
ON CONFLICT (id) DO NOTHING;
