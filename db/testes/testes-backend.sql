-- Banco local de testes com as migrações 01–09. Os dados são revertidos no final.
BEGIN;
SET LOCAL search_path TO public, extensions, pg_temp;
DO $$
DECLARE
    cliente_teste integer;
    conta integer;
    responsavel integer;
    pedido_teste integer;
    estado text;
    sufixo text := txid_current()::text;
BEGIN
    INSERT INTO cliente(nome, telefone, rua, num_casa, bairro, cep)
    VALUES ('Cliente ' || sufixo, '(88) 98888-1234', 'Rua A', '1', 'Centro', '60000-000')
    RETURNING id INTO cliente_teste;

    INSERT INTO cliente_telefone VALUES (cliente_teste, 0, '(88) 3333-0000');
    BEGIN
        INSERT INTO cliente_telefone VALUES (cliente_teste, 1, '(88) 98888-1234');
        RAISE EXCEPTION 'Repetiu o principal';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    BEGIN
        UPDATE cliente SET telefone = '(88) 3333-0000' WHERE id = cliente_teste;
        RAISE EXCEPTION 'Principal igual ao adicional';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    BEGIN
        INSERT INTO cliente_telefone VALUES (cliente_teste, 1, '123');
        RAISE EXCEPTION 'Formato de telefone inválido aceito';
    EXCEPTION WHEN check_violation THEN NULL;
    END;

    INSERT INTO usuario(login, nome, senha_hash)
    SELECT 'teste.b1.' || sufixo, 'Gestora ' || sufixo, senha_hash FROM usuario ORDER BY id LIMIT 1
    RETURNING id INTO STRICT conta;
    INSERT INTO usuario_perfil SELECT conta, id FROM perfil WHERE nome = 'FUNCIONARIO';
    IF (SELECT gerente_id FROM usuario WHERE id = conta) IS NOT NULL THEN
        RAISE EXCEPTION 'Funcionário ganhou um vínculo indevido';
    END IF;
    INSERT INTO usuario_perfil SELECT conta, id FROM perfil WHERE nome = 'GERENTE';
    SELECT gerente_id INTO responsavel FROM usuario WHERE id = conta;
    IF responsavel IS NULL OR NOT EXISTS (SELECT 1 FROM gerente WHERE id = responsavel) THEN
        RAISE EXCEPTION 'Gerente sem vínculo';
    END IF;

    INSERT INTO pedido(cliente_id, gerente_id, data_prevista, forma_entrega)
    VALUES (cliente_teste, responsavel, LOCALTIMESTAMP + interval '1 day', 'RETIRADA')
    RETURNING id INTO pedido_teste;
    FOREACH estado IN ARRAY ARRAY['PENDENTE','CONFIRMADO','EM_PRODUCAO','PRONTO','ENTREGUE','ATENDIDO','CANCELADO']
    LOOP
        UPDATE pedido SET status_pedido = estado,
            data_entrega = CASE WHEN estado IN ('ENTREGUE', 'ATENDIDO') THEN CURRENT_DATE END
        WHERE id = pedido_teste;
    END LOOP;
    BEGIN
        UPDATE pedido SET status_pedido = 'INEXISTENTE' WHERE id = pedido_teste;
        RAISE EXCEPTION 'Status inválido aceito';
    EXCEPTION WHEN check_violation THEN NULL;
    END;

    INSERT INTO configuracao_loja(endereco_loja, raio_entrega_km, url_planilha_financeira)
    VALUES ('Loja teste', 10, 'https://example.org/teste')
    ON CONFLICT (id) DO UPDATE SET url_planilha_financeira = EXCLUDED.url_planilha_financeira;
    BEGIN
        UPDATE configuracao_loja SET url_planilha_financeira = 'sem protocolo';
        RAISE EXCEPTION 'Link de planilha inválido aceito';
    EXCEPTION WHEN check_violation THEN NULL;
    END;

    DELETE FROM pedido WHERE id = pedido_teste;
    DELETE FROM cliente WHERE id = cliente_teste;
    IF EXISTS (SELECT 1 FROM cliente_telefone WHERE cliente_id = cliente_teste) THEN
        RAISE EXCEPTION 'Telefone órfão';
    END IF;
END $$;
ROLLBACK;
