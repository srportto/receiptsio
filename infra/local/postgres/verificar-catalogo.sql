-- verificar-catalogo.sql
-- Verificação automatizada das regras do catálogo de modelos de comprovante.
--
-- Como funciona:
--   * tudo roda numa única transação que termina em ROLLBACK (nenhum dado fica);
--   * cada cenário roda numa subtransação isolada (um não afeta o outro);
--   * cenário de rejeição confere o SQLSTATE EXATO esperado; outro erro (ou nenhum erro) é FALHA;
--   * os dados de teste usam prefixo VER_/ver_ e não colidem com o seed;
--   * termina com código de saída diferente de zero (3) se algum cenário falhar.
--
-- Uso (a partir de infra/local/postgres, com DB_NAME e DB_USER_NAME do .env):
--   docker exec -i postgres18-receiptsio psql -v ON_ERROR_STOP=1 -U "$DB_USER_NAME" -d "$DB_NAME" < verificar-catalogo.sql
--   echo "saida=$?"

BEGIN;

SET search_path = catalogo, public;

CREATE TEMP TABLE resultado (
  numero    SERIAL,
  descricao TEXT,
  status    TEXT,
  detalhe   TEXT
);

-- ============================================================================
-- Funções auxiliares de execução de cenário
-- ============================================================================

-- Executa o corpo (bloco plpgsql completo) e exige o SQLSTATE exato esperado.
-- Se p_msg for informado, a mensagem do erro precisa casar com o padrão LIKE.
CREATE FUNCTION pg_temp.esperar_erro(p_desc TEXT, p_corpo TEXT, p_sqlstate TEXT, p_msg TEXT DEFAULT NULL)
RETURNS void LANGUAGE plpgsql AS $f$
BEGIN
  BEGIN
    EXECUTE 'DO $c$ ' || p_corpo || ' $c$';
    -- sentinela: se nada falhou, desfaz o cenário e reporta falha
    RAISE EXCEPTION 'sem erro' USING ERRCODE = 'ZZ001';
  EXCEPTION WHEN OTHERS THEN
    IF SQLSTATE = 'ZZ001' THEN
      INSERT INTO resultado (descricao, status, detalhe)
      VALUES (p_desc, 'FALHA', 'esperava SQLSTATE ' || p_sqlstate || ' mas nenhum erro ocorreu');
    ELSIF SQLSTATE <> p_sqlstate THEN
      INSERT INTO resultado (descricao, status, detalhe)
      VALUES (p_desc, 'FALHA', 'esperava SQLSTATE ' || p_sqlstate || ' e veio ' || SQLSTATE || ': ' || SQLERRM);
    ELSIF p_msg IS NOT NULL AND SQLERRM NOT LIKE p_msg THEN
      INSERT INTO resultado (descricao, status, detalhe)
      VALUES (p_desc, 'FALHA', 'SQLSTATE certo, mas a mensagem "' || SQLERRM || '" não casa com ' || p_msg);
    ELSE
      INSERT INTO resultado (descricao, status, detalhe) VALUES (p_desc, 'OK', NULL);
    END IF;
  END;
END $f$;

-- Executa o corpo e exige que termine sem erro; desfaz tudo ao final do cenário.
CREATE FUNCTION pg_temp.esperar_sucesso(p_desc TEXT, p_corpo TEXT)
RETURNS void LANGUAGE plpgsql AS $f$
BEGIN
  BEGIN
    EXECUTE 'DO $c$ ' || p_corpo || ' $c$';
    RAISE EXCEPTION 'ok' USING ERRCODE = 'ZZ002';
  EXCEPTION WHEN OTHERS THEN
    IF SQLSTATE = 'ZZ002' THEN
      INSERT INTO resultado (descricao, status, detalhe) VALUES (p_desc, 'OK', NULL);
    ELSE
      INSERT INTO resultado (descricao, status, detalhe)
      VALUES (p_desc, 'FALHA', 'erro inesperado ' || SQLSTATE || ': ' || SQLERRM);
    END IF;
  END;
END $f$;

-- ============================================================================
-- Funções auxiliares de montagem de dados
-- ============================================================================

CREATE FUNCTION pg_temp.campo(p_nome TEXT, p_tipo TEXT DEFAULT 'TEXTO') RETURNS BIGINT LANGUAGE sql AS $f$
  INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES (p_nome, p_tipo) RETURNING id_campo
$f$;

CREATE FUNCTION pg_temp.te(p_nome TEXT) RETURNS UUID LANGUAGE sql AS $f$
  INSERT INTO catalogo.template_estrutural (nome_template) VALUES (p_nome) RETURNING id_template_estrutural
$f$;

CREATE FUNCTION pg_temp.tv(p_nome TEXT) RETURNS UUID LANGUAGE sql AS $f$
  INSERT INTO catalogo.template_variavel (nome_template) VALUES (p_nome) RETURNING id_template_variavel
$f$;

CREATE FUNCTION pg_temp.ae(p_te UUID, p_campo BIGINT, p_ordem INT, p_idx INT DEFAULT NULL, p_nulo BOOLEAN DEFAULT false)
RETURNS void LANGUAGE sql AS $f$
  INSERT INTO catalogo.template_estrutural_campo
    (id_template_estrutural, id_campo, ordem, posicao_indexador, aceita_nulo_vazio)
  VALUES (p_te, p_campo, p_ordem, p_idx, p_nulo)
$f$;

CREATE FUNCTION pg_temp.av(p_tv UUID, p_campo BIGINT, p_ordem INT, p_nulo BOOLEAN DEFAULT false)
RETURNS void LANGUAGE sql AS $f$
  INSERT INTO catalogo.template_variavel_campo (id_template_variavel, id_campo, ordem, aceita_nulo_vazio)
  VALUES (p_tv, p_campo, p_ordem, p_nulo)
$f$;

CREATE FUNCTION pg_temp.md(p_id TEXT, p_versao INT, p_sit TEXT, p_te UUID, p_tv UUID) RETURNS void LANGUAGE sql AS $f$
  INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao, id_template_estrutural, id_template_variavel)
  VALUES (p_id, p_versao, 'verificacao', p_sit, p_te, p_tv)
$f$;

-- Template estrutural já com indexador na posição 1 (pronto para publicar).
CREATE FUNCTION pg_temp.te_com_idx(p_nome TEXT) RETURNS UUID LANGUAGE plpgsql AS $f$
DECLARE v_te UUID;
BEGIN
  v_te := pg_temp.te(p_nome);
  PERFORM pg_temp.ae(v_te, pg_temp.campo(p_nome || '_i1'), 1, 1);
  RETURN v_te;
END $f$;

-- ============================================================================
-- GRUPO 1: CAMPO
-- ============================================================================

SELECT pg_temp.esperar_erro('Campo: nome e tipo repetidos (sem distinguir maiúsculas)',
$s$ BEGIN PERFORM pg_temp.campo('ver_cpf'); PERFORM pg_temp.campo('VER_CPF'); END; $s$, '23505');

SELECT pg_temp.esperar_sucesso('Campo: mesmo nome com tipo diferente é aceito',
$s$ BEGIN PERFORM pg_temp.campo('ver_valor', 'DECIMAL'); PERFORM pg_temp.campo('ver_valor', 'TEXTO'); END; $s$);

SELECT pg_temp.esperar_erro('Campo: tipo fora do domínio',
$s$ BEGIN PERFORM pg_temp.campo('ver_x', 'tipo_invalido'); END; $s$, '23514');

SELECT pg_temp.esperar_erro('Campo: nome vazio',
$s$ BEGIN PERFORM pg_temp.campo('   '); END; $s$, '23514');

SELECT pg_temp.esperar_erro('Campo: excluir campo associado a template',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_del'); t := pg_temp.te('VER te del');
  PERFORM pg_temp.ae(t, c, 1);
  DELETE FROM catalogo.campo WHERE id_campo = c;
END; $s$, '23001');

SELECT pg_temp.esperar_erro('Template: campo repetido no mesmo template',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_rep'); t := pg_temp.te('VER te rep');
  PERFORM pg_temp.ae(t, c, 1); PERFORM pg_temp.ae(t, c, 2);
END; $s$, '23505');

-- A unicidade de ordem é deferida (v1.0.08): sem IMMEDIATE ela só seria checada no COMMIT,
-- que este script nunca faz (termina em ROLLBACK). Por isso o cenário força a checagem.
SELECT pg_temp.esperar_erro('Template: ordem repetida no mesmo template (SET CONSTRAINTS IMMEDIATE)',
$s$ DECLARE t UUID;
BEGIN
  SET CONSTRAINTS catalogo.uk_template_estrutural_campo_ordem IMMEDIATE;
  t := pg_temp.te('VER te ord');
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_o1'), 1); PERFORM pg_temp.ae(t, pg_temp.campo('ver_o2'), 1);
END; $s$, '23505');

SELECT pg_temp.esperar_erro('Template: ordem menor que 1',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te('VER te ord0'); PERFORM pg_temp.ae(t, pg_temp.campo('ver_o0'), 0);
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Template: mesmo campo nos templates estrutural e variável',
$s$ DECLARE c BIGINT;
BEGIN
  c := pg_temp.campo('ver_comp', 'DATA');
  PERFORM pg_temp.ae(pg_temp.te('VER te comp'), c, 1);
  PERFORM pg_temp.av(pg_temp.tv('VER tv comp'), c, 1);
END; $s$);

-- ============================================================================
-- GRUPO 2: INDEXADORES
-- ============================================================================

SELECT pg_temp.esperar_erro('Indexador: posição fora da faixa (6)',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te('VER te idx6'); PERFORM pg_temp.ae(t, pg_temp.campo('ver_i6'), 1, 6);
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Indexador: posição repetida no template (SET CONSTRAINTS IMMEDIATE)',
$s$ DECLARE t UUID;
BEGIN
  SET CONSTRAINTS catalogo.uk_template_estrutural_campo_posicao_indexador IMMEDIATE;
  t := pg_temp.te('VER te idxrep');
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ir1'), 1, 2); PERFORM pg_temp.ae(t, pg_temp.campo('ver_ir2'), 2, 2);
END; $s$, '23505');

SELECT pg_temp.esperar_erro('Indexador: campo indexador não aceita nulo/vazio',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te('VER te idxnulo'); PERFORM pg_temp.ae(t, pg_temp.campo('ver_in'), 1, 1, true);
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Indexador: posições 1 a 5 aceitas num mesmo template',
$s$ DECLARE t UUID; i INT;
BEGIN
  t := pg_temp.te('VER te idx15');
  FOR i IN 1..5 LOOP PERFORM pg_temp.ae(t, pg_temp.campo('ver_p' || i), i, i); END LOOP;
END; $s$);

-- ============================================================================
-- GRUPO 3: TEMPLATES (nome e descrição)
-- ============================================================================

SELECT pg_temp.esperar_erro('Template estrutural: nome vazio',
$s$ BEGIN PERFORM pg_temp.te('  '); END; $s$, '23514');

SELECT pg_temp.esperar_erro('Template variável: nome vazio',
$s$ BEGIN PERFORM pg_temp.tv(''); END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Template: descrição é opcional',
$s$ DECLARE t UUID; d TEXT;
BEGIN
  t := pg_temp.te('VER te semdesc');
  SELECT descricao INTO d FROM catalogo.template_estrutural WHERE id_template_estrutural = t;
  IF d IS NOT NULL THEN RAISE EXCEPTION 'descricao deveria ser nula'; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Template: descrição efetiva do campo (própria ou herdada do campo)',
$s$ DECLARE c1 BIGINT; c2 BIGINT; t UUID; v UUID; j JSONB;
BEGIN
  c1 := pg_temp.campo('ver_d1'); c2 := pg_temp.campo('ver_d2');
  UPDATE catalogo.campo SET descricao_base = 'Base do campo' WHERE id_campo IN (c1, c2);
  t := pg_temp.te('VER te desc'); v := pg_temp.tv('VER tv desc');
  INSERT INTO catalogo.template_estrutural_campo (id_template_estrutural, id_campo, ordem, descricao_campo_template)
    VALUES (t, c1, 1, 'Valor da parcela');
  PERFORM pg_temp.ae(t, c2, 2);
  PERFORM pg_temp.md('VER_DESC', 1, 'RASCUNHO', t, v);
  SELECT campos_estruturais INTO j FROM catalogo.vw_modelo_completo WHERE id_modelo = 'VER_DESC' AND versao = 1;
  IF j -> 0 ->> 'descricao_efetiva' <> 'Valor da parcela' THEN RAISE EXCEPTION 'efetiva 1 = %', j -> 0 ->> 'descricao_efetiva'; END IF;
  IF j -> 1 ->> 'descricao_efetiva' <> 'Base do campo' THEN RAISE EXCEPTION 'efetiva 2 = %', j -> 1 ->> 'descricao_efetiva'; END IF;
END; $s$);

-- ============================================================================
-- GRUPO 4: MODELO (identificação e composição)
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Modelo: duas versões do mesmo código',
$s$ DECLARE t UUID; v UUID;
BEGIN
  t := pg_temp.te('VER te m2'); v := pg_temp.tv('VER tv m2');
  PERFORM pg_temp.md('VER_A', 1, 'RASCUNHO', t, v); PERFORM pg_temp.md('VER_A', 2, 'RASCUNHO', t, v);
END; $s$);

SELECT pg_temp.esperar_erro('Modelo: código com caracteres inválidos',
$s$ BEGIN PERFORM pg_temp.md('VER-A', 1, 'RASCUNHO', pg_temp.te('VER te ci'), pg_temp.tv('VER tv ci')); END; $s$, '23514');

SELECT pg_temp.esperar_erro('Modelo: código com mais de 10 caracteres',
$s$ BEGIN PERFORM pg_temp.md('VER_ABCDEFGH', 1, 'RASCUNHO', pg_temp.te('VER te c11'), pg_temp.tv('VER tv c11')); END; $s$, '22001');

SELECT pg_temp.esperar_erro('Modelo: versão fora da faixa (1000)',
$s$ BEGIN PERFORM pg_temp.md('VER_A', 1000, 'RASCUNHO', pg_temp.te('VER te v1000'), pg_temp.tv('VER tv v1000')); END; $s$, '23514');

-- Até a v1.0.07 as FKs eram NOT NULL (23502). Desde a v1.0.08 o RASCUNHO pode não ter templates;
-- só o modelo publicado exige os dois (ck_modelo_publicado_com_templates, cenários do grupo 11).
SELECT pg_temp.esperar_sucesso('Modelo: RASCUNHO sem template variável é aceito',
$s$ BEGIN
  INSERT INTO catalogo.modelo (id_modelo, versao, descricao, id_template_estrutural, id_template_variavel)
  VALUES ('VER_NULO', 1, 'x', pg_temp.te('VER te nulo'), NULL);
END; $s$);

SELECT pg_temp.esperar_erro('Modelo: template inexistente',
$s$ BEGIN
  INSERT INTO catalogo.modelo (id_modelo, versao, descricao, id_template_estrutural, id_template_variavel)
  VALUES ('VER_INEX', 1, 'x', uuidv7(), pg_temp.tv('VER tv inex'));
END; $s$, '23503');

SELECT pg_temp.esperar_sucesso('Modelo: template reutilizado por dois modelos',
$s$ DECLARE t UUID; v UUID;
BEGIN
  t := pg_temp.te('VER te reuso'); v := pg_temp.tv('VER tv reuso');
  PERFORM pg_temp.md('VER_R1', 1, 'RASCUNHO', t, v); PERFORM pg_temp.md('VER_R2', 1, 'RASCUNHO', t, v);
END; $s$);

SELECT pg_temp.esperar_erro('Modelo: situação fora do domínio',
$s$ BEGIN PERFORM pg_temp.md('VER_S', 1, 'FOO', pg_temp.te('VER te sfoo'), pg_temp.tv('VER tv sfoo')); END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Modelo: situação padrão é RASCUNHO e data_version começa em 0',
$s$ DECLARE s TEXT; dv BIGINT;
BEGIN
  INSERT INTO catalogo.modelo (id_modelo, versao, descricao, id_template_estrutural, id_template_variavel)
  VALUES ('VER_PAD', 1, 'x', pg_temp.te('VER te pad'), pg_temp.tv('VER tv pad'));
  SELECT situacao, data_version INTO s, dv FROM catalogo.modelo WHERE id_modelo = 'VER_PAD';
  IF s <> 'RASCUNHO' OR dv <> 0 THEN RAISE EXCEPTION 'situacao=% data_version=%', s, dv; END IF;
END; $s$);

-- ============================================================================
-- GRUPO 5: SITUAÇÃO E VERSÕES ATIVAS (várias ATIVO por id_modelo, v1.0.09)
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Situação: duas versões ativas (INSERT)',
$s$ DECLARE v UUID; n INT;
BEGIN
  v := pg_temp.tv('VER tv a2');
  PERFORM pg_temp.md('VER_AT', 1, 'ATIVO', pg_temp.te_com_idx('VER te a2a'), v);
  PERFORM pg_temp.md('VER_AT', 2, 'ATIVO', pg_temp.te_com_idx('VER te a2b'), v);
  SELECT count(*) INTO n FROM catalogo.modelo WHERE id_modelo = 'VER_AT' AND situacao = 'ATIVO';
  IF n <> 2 THEN RAISE EXCEPTION 'ativas = %', n; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Situação: duas versões ativas (UPDATE de RASCUNHO para ATIVO)',
$s$ DECLARE v UUID; n INT;
BEGIN
  v := pg_temp.tv('VER tv a3');
  PERFORM pg_temp.md('VER_AU', 1, 'ATIVO', pg_temp.te_com_idx('VER te a3a'), v);
  PERFORM pg_temp.md('VER_AU', 2, 'RASCUNHO', pg_temp.te_com_idx('VER te a3b'), v);
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_AU' AND versao = 2;
  SELECT count(*) INTO n FROM catalogo.modelo WHERE id_modelo = 'VER_AU' AND situacao = 'ATIVO';
  IF n <> 2 THEN RAISE EXCEPTION 'ativas = %', n; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Situação: INATIVO volta a ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_IA', 1, 'ATIVO', pg_temp.te_com_idx('VER te ia'), pg_temp.tv('VER tv ia'));
  UPDATE catalogo.modelo SET situacao = 'INATIVO' WHERE id_modelo = 'VER_IA';
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_IA';
END; $s$);

SELECT pg_temp.esperar_erro('Situação: ATIVO não volta a RASCUNHO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_VR', 1, 'ATIVO', pg_temp.te_com_idx('VER te vr'), pg_temp.tv('VER tv vr'));
  UPDATE catalogo.modelo SET situacao = 'RASCUNHO' WHERE id_modelo = 'VER_VR';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Situação: INATIVO não volta a RASCUNHO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_IR', 1, 'ATIVO', pg_temp.te_com_idx('VER te ir'), pg_temp.tv('VER tv ir'));
  UPDATE catalogo.modelo SET situacao = 'INATIVO' WHERE id_modelo = 'VER_IR';
  UPDATE catalogo.modelo SET situacao = 'RASCUNHO' WHERE id_modelo = 'VER_IR';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Situação: RASCUNHO não vai direto a INATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_RI', 1, 'RASCUNHO', pg_temp.te_com_idx('VER te ri'), pg_temp.tv('VER tv ri'));
  UPDATE catalogo.modelo SET situacao = 'INATIVO' WHERE id_modelo = 'VER_RI';
END; $s$, '23514');

-- ============================================================================
-- GRUPO 6: PUBLICAÇÃO (indexador na posição 1)
-- ============================================================================

SELECT pg_temp.esperar_erro('Publicação: UPDATE para ATIVO sem indexador 1',
$s$ BEGIN
  PERFORM pg_temp.md('VER_PS', 1, 'RASCUNHO', pg_temp.te('VER te ps'), pg_temp.tv('VER tv ps'));
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_PS';
END; $s$, '23514', '%indexador%posição 1%');

SELECT pg_temp.esperar_sucesso('Publicação: UPDATE para ATIVO com indexador 1',
$s$ BEGIN
  PERFORM pg_temp.md('VER_PC', 1, 'RASCUNHO', pg_temp.te_com_idx('VER te pc'), pg_temp.tv('VER tv pc'));
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_PC';
END; $s$);

SELECT pg_temp.esperar_erro('Publicação: INSERT direto como ATIVO sem indexador 1',
$s$ BEGIN PERFORM pg_temp.md('VER_IS', 1, 'ATIVO', pg_temp.te('VER te is'), pg_temp.tv('VER tv is')); END; $s$,
'23514', '%indexador%posição 1%');

SELECT pg_temp.esperar_erro('Publicação: INSERT direto como INATIVO sem indexador 1',
$s$ BEGIN PERFORM pg_temp.md('VER_II', 1, 'INATIVO', pg_temp.te('VER te ii'), pg_temp.tv('VER tv ii')); END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Publicação: INSERT direto como ATIVO com indexador 1',
$s$ BEGIN PERFORM pg_temp.md('VER_IC', 1, 'ATIVO', pg_temp.te_com_idx('VER te ic'), pg_temp.tv('VER tv ic')); END; $s$);

-- ============================================================================
-- GRUPO 7: IMUTABILIDADE DA VERSÃO PUBLICADA
-- ============================================================================

SELECT pg_temp.esperar_erro('Imutável: trocar template estrutural de modelo ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M1', 1, 'ATIVO', pg_temp.te_com_idx('VER te m1'), pg_temp.tv('VER tv m1'));
  UPDATE catalogo.modelo SET id_template_estrutural = pg_temp.te_com_idx('VER te m1n') WHERE id_modelo = 'VER_M1';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: trocar template variável de modelo ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M2', 1, 'ATIVO', pg_temp.te_com_idx('VER te m2'), pg_temp.tv('VER tv m2'));
  UPDATE catalogo.modelo SET id_template_variavel = pg_temp.tv('VER tv m2n') WHERE id_modelo = 'VER_M2';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: alterar a versão (chave) de modelo ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M3', 1, 'ATIVO', pg_temp.te_com_idx('VER te m3'), pg_temp.tv('VER tv m3'));
  UPDATE catalogo.modelo SET versao = 50 WHERE id_modelo = 'VER_M3';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: alterar o código (chave) de modelo ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M4', 1, 'ATIVO', pg_temp.te_com_idx('VER te m4'), pg_temp.tv('VER tv m4'));
  UPDATE catalogo.modelo SET id_modelo = 'VER_M4X' WHERE id_modelo = 'VER_M4';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: alterar descrição de modelo ATIVO',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M5', 1, 'ATIVO', pg_temp.te_com_idx('VER te m5'), pg_temp.tv('VER tv m5'));
  UPDATE catalogo.modelo SET descricao = 'outra' WHERE id_modelo = 'VER_M5';
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: excluir modelo publicado',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M6', 1, 'ATIVO', pg_temp.te_com_idx('VER te m6'), pg_temp.tv('VER tv m6'));
  DELETE FROM catalogo.modelo WHERE id_modelo = 'VER_M6';
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Rascunho: modelo em rascunho pode ser excluído',
$s$ BEGIN
  PERFORM pg_temp.md('VER_M7', 1, 'RASCUNHO', pg_temp.te('VER te m7'), pg_temp.tv('VER tv m7'));
  DELETE FROM catalogo.modelo WHERE id_modelo = 'VER_M7';
END; $s$);

SELECT pg_temp.esperar_erro('Imutável: incluir campo em template estrutural publicado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t1');
  PERFORM pg_temp.md('VER_T1', 1, 'ATIVO', t, pg_temp.tv('VER tv t1'));
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_novo1'), 2);
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: incluir campo em template variável publicado',
$s$ DECLARE v UUID;
BEGIN
  v := pg_temp.tv('VER tv t2');
  PERFORM pg_temp.md('VER_T2', 1, 'ATIVO', pg_temp.te_com_idx('VER te t2'), v);
  PERFORM pg_temp.av(v, pg_temp.campo('ver_novo2'), 1);
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: alterar associação de template publicado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t3');
  PERFORM pg_temp.md('VER_T3', 1, 'ATIVO', t, pg_temp.tv('VER tv t3'));
  UPDATE catalogo.template_estrutural_campo SET ordem = 9 WHERE id_template_estrutural = t;
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: excluir associação de template publicado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t4');
  PERFORM pg_temp.md('VER_T4', 1, 'ATIVO', t, pg_temp.tv('VER tv t4'));
  DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = t;
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: mover associação de um rascunho para template publicado',
$s$ DECLARE t_pub UUID; t_rasc UUID;
BEGIN
  t_pub := pg_temp.te_com_idx('VER te t5p');
  PERFORM pg_temp.md('VER_T5', 1, 'ATIVO', t_pub, pg_temp.tv('VER tv t5'));
  t_rasc := pg_temp.te('VER te t5r');
  PERFORM pg_temp.ae(t_rasc, pg_temp.campo('ver_mover'), 1);
  UPDATE catalogo.template_estrutural_campo SET id_template_estrutural = t_pub, ordem = 99
   WHERE id_template_estrutural = t_rasc;
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: alterar nome de template publicado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t6');
  PERFORM pg_temp.md('VER_T6', 1, 'ATIVO', t, pg_temp.tv('VER tv t6'));
  UPDATE catalogo.template_estrutural SET nome_template = 'outro' WHERE id_template_estrutural = t;
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Imutável: excluir template publicado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t7');
  PERFORM pg_temp.md('VER_T7', 1, 'ATIVO', t, pg_temp.tv('VER tv t7'));
  DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = t;
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Rascunho: template só de rascunho pode ser editado',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te_com_idx('VER te t8');
  PERFORM pg_temp.md('VER_T8', 1, 'RASCUNHO', t, pg_temp.tv('VER tv t8'));
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_novo8'), 2);
  UPDATE catalogo.template_estrutural SET nome_template = 'editado' WHERE id_template_estrutural = t;
END; $s$);

SELECT pg_temp.esperar_erro('Campo em uso: alterar tipo_dado de campo de modelo ATIVO',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_cu1'); t := pg_temp.te('VER te cu1');
  PERFORM pg_temp.ae(t, c, 1, 1);
  PERFORM pg_temp.md('VER_CU1', 1, 'ATIVO', t, pg_temp.tv('VER tv cu1'));
  UPDATE catalogo.campo SET tipo_dado = 'INTEIRO' WHERE id_campo = c;
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Campo em uso: alterar nome_campo de campo de modelo ATIVO',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_cu2'); t := pg_temp.te('VER te cu2');
  PERFORM pg_temp.ae(t, c, 1, 1);
  PERFORM pg_temp.md('VER_CU2', 1, 'ATIVO', t, pg_temp.tv('VER tv cu2'));
  UPDATE catalogo.campo SET nome_campo = 'ver_cu2_novo' WHERE id_campo = c;
END; $s$, '23514', '%ver_cu2%');

SELECT pg_temp.esperar_erro('Campo em uso: campo só do template variável de modelo ATIVO',
$s$ DECLARE c BIGINT; v UUID;
BEGIN
  c := pg_temp.campo('ver_cu3'); v := pg_temp.tv('VER tv cu3');
  PERFORM pg_temp.av(v, c, 1);
  PERFORM pg_temp.md('VER_CU3', 1, 'ATIVO', pg_temp.te_com_idx('VER te cu3'), v);
  UPDATE catalogo.campo SET tipo_dado = 'INTEIRO' WHERE id_campo = c;
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Campo em uso: descricao_base de campo publicado pode mudar',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_cu4'); t := pg_temp.te('VER te cu4');
  PERFORM pg_temp.ae(t, c, 1, 1);
  PERFORM pg_temp.md('VER_CU4', 1, 'ATIVO', t, pg_temp.tv('VER tv cu4'));
  UPDATE catalogo.campo SET descricao_base = 'nova descricao' WHERE id_campo = c;
END; $s$);

SELECT pg_temp.esperar_sucesso('Campo em uso: campo usado só por rascunho pode mudar de tipo',
$s$ DECLARE c BIGINT; t UUID;
BEGIN
  c := pg_temp.campo('ver_cu5'); t := pg_temp.te('VER te cu5');
  PERFORM pg_temp.ae(t, c, 1, 1);
  PERFORM pg_temp.md('VER_CU5', 1, 'RASCUNHO', t, pg_temp.tv('VER tv cu5'));
  UPDATE catalogo.campo SET tipo_dado = 'INTEIRO' WHERE id_campo = c;
END; $s$);

-- ============================================================================
-- GRUPO 8: DATAS DE AUDITORIA E data_version
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Datas: inclusão sem informar datas preenche as duas',
$s$ DECLARE c BIGINT; a TIMESTAMPTZ; b TIMESTAMPTZ;
BEGIN
  c := pg_temp.campo('ver_dt');
  SELECT data_hora_criacao, data_hora_atualizacao INTO a, b FROM catalogo.campo WHERE id_campo = c;
  IF a IS NULL OR b IS NULL THEN RAISE EXCEPTION 'datas nulas'; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Datas: associações também têm as duas datas preenchidas',
$s$ DECLARE t UUID; a TIMESTAMPTZ; b TIMESTAMPTZ;
BEGIN
  t := pg_temp.te('VER te dta'); PERFORM pg_temp.ae(t, pg_temp.campo('ver_dta'), 1);
  SELECT data_hora_criacao, data_hora_atualizacao INTO a, b
    FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = t;
  IF a IS NULL OR b IS NULL THEN RAISE EXCEPTION 'datas nulas'; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Datas: o banco NÃO renova data_hora_atualizacao no UPDATE',
$s$ DECLARE c BIGINT; b TIMESTAMPTZ;
BEGIN
  c := pg_temp.campo('ver_sem_trg');
  UPDATE catalogo.campo SET data_hora_atualizacao = '2000-01-01 00:00:00+00' WHERE id_campo = c;
  UPDATE catalogo.campo SET descricao_base = 'mudou' WHERE id_campo = c;
  SELECT data_hora_atualizacao INTO b FROM catalogo.campo WHERE id_campo = c;
  IF b <> '2000-01-01 00:00:00+00'::timestamptz THEN RAISE EXCEPTION 'data foi renovada pelo banco: %', b; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Datas: a aplicação (role de escrita) renova data_hora_atualizacao e data_version',
$s$ DECLARE c BIGINT; n INT;
BEGIN
  c := pg_temp.campo('ver_app');
  SET LOCAL ROLE catalogo_escrita;
  UPDATE catalogo.campo
     SET descricao_base = 'pela app', data_hora_atualizacao = now(), data_version = data_version + 1
   WHERE id_campo = c AND data_version = 0;
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> 1 THEN RAISE EXCEPTION 'linhas atualizadas = %', n; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Datas: role de escrita não consegue alterar data_hora_criacao em nenhuma tabela',
$s$ DECLARE t TEXT;
BEGIN
  SET LOCAL ROLE catalogo_escrita;
  FOREACH t IN ARRAY ARRAY['campo','template_estrutural','template_estrutural_campo',
                           'template_variavel','template_variavel_campo','modelo'] LOOP
    BEGIN
      EXECUTE format('UPDATE catalogo.%I SET data_hora_criacao = data_hora_criacao', t);
      RAISE EXCEPTION 'UPDATE de data_hora_criacao foi aceito em %', t;
    EXCEPTION WHEN insufficient_privilege THEN
      NULL; -- esperado
    END;
  END LOOP;
END; $s$);

SELECT pg_temp.esperar_sucesso('Datas: privilégio de coluna (data_hora_atualizacao sim, data_hora_criacao não)',
$s$ DECLARE t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY['campo','template_estrutural','template_estrutural_campo',
                           'template_variavel','template_variavel_campo','modelo'] LOOP
    IF has_column_privilege('catalogo_escrita', 'catalogo.' || t, 'data_hora_criacao', 'UPDATE') THEN
      RAISE EXCEPTION 'catalogo_escrita pode alterar data_hora_criacao em %', t;
    END IF;
    IF NOT has_column_privilege('catalogo_escrita', 'catalogo.' || t, 'data_hora_atualizacao', 'UPDATE') THEN
      RAISE EXCEPTION 'catalogo_escrita não pode alterar data_hora_atualizacao em %', t;
    END IF;
  END LOOP;
END; $s$);

SELECT pg_temp.esperar_sucesso('Esquema: nenhum trigger de auditoria e função fn_atualiza_data_hora inexistente',
$s$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
              WHERE n.nspname = 'catalogo' AND p.proname = 'fn_atualiza_data_hora') THEN
    RAISE EXCEPTION 'fn_atualiza_data_hora ainda existe';
  END IF;
  IF EXISTS (SELECT 1 FROM pg_trigger tg JOIN pg_class c ON c.oid = tg.tgrelid
               JOIN pg_namespace n ON n.oid = c.relnamespace
              WHERE n.nspname = 'catalogo' AND NOT tg.tgisinternal AND tg.tgname LIKE '%atualiza_data_hora%') THEN
    RAISE EXCEPTION 'ainda existe trigger de auditoria';
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Esquema: nenhuma coluna "version"; data_version só nas 4 tabelas principais',
$s$ DECLARE t TEXT;
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'catalogo' AND column_name = 'version') THEN
    RAISE EXCEPTION 'ainda existe coluna version';
  END IF;
  FOREACH t IN ARRAY ARRAY['campo','template_estrutural','template_variavel','modelo'] LOOP
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                    WHERE table_schema = 'catalogo' AND table_name = t AND column_name = 'data_version') THEN
      RAISE EXCEPTION 'faltou data_version em %', t;
    END IF;
  END LOOP;
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'catalogo'
                AND table_name IN ('template_estrutural_campo','template_variavel_campo')
                AND column_name = 'data_version') THEN
    RAISE EXCEPTION 'associação não deveria ter data_version';
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Esquema: template variável não tem coluna de indexador',
$s$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'catalogo'
              AND table_name = 'template_variavel_campo' AND column_name = 'posicao_indexador') THEN
    RAISE EXCEPTION 'template_variavel_campo tem posicao_indexador';
  END IF;
END; $s$);

-- ============================================================================
-- GRUPO 9: ROLES
-- ============================================================================

SELECT pg_temp.esperar_erro('Roles: leitura tenta INSERT',
$s$ BEGIN
  SET LOCAL ROLE catalogo_leitura;
  INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES ('ver_role', 'TEXTO');
END; $s$, '42501');

SELECT pg_temp.esperar_erro('Roles: leitura tenta UPDATE',
$s$ BEGIN
  SET LOCAL ROLE catalogo_leitura;
  UPDATE catalogo.campo SET descricao_base = 'x';
END; $s$, '42501');

SELECT pg_temp.esperar_erro('Roles: escrita tenta DDL (DROP TABLE)',
$s$ BEGIN
  SET LOCAL ROLE catalogo_escrita;
  DROP TABLE catalogo.campo;
END; $s$, '42501');

SELECT pg_temp.esperar_sucesso('Roles: escrita insere e exclui',
$s$ BEGIN
  SET LOCAL ROLE catalogo_escrita;
  INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES ('ver_role_ok', 'TEXTO');
  DELETE FROM catalogo.campo WHERE nome_campo = 'ver_role_ok';
END; $s$);

SELECT pg_temp.esperar_sucesso('Roles: leitura consulta a view de modelo completo',
$s$ BEGIN
  SET LOCAL ROLE catalogo_leitura;
  PERFORM 1 FROM catalogo.vw_modelo_completo LIMIT 1;
END; $s$);

-- ============================================================================
-- GRUPO 10: CONSULTAS DE CARGA DO CACHE
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Cache: a view não duplica campos (3 estruturais e 2 variáveis)',
$s$ DECLARE t UUID; v UUID; ne INT; nv INT;
BEGIN
  t := pg_temp.te_com_idx('VER te cache'); v := pg_temp.tv('VER tv cache');
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ca2'), 2);
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ca3'), 3);
  PERFORM pg_temp.av(v, pg_temp.campo('ver_cb1'), 1);
  PERFORM pg_temp.av(v, pg_temp.campo('ver_cb2'), 2);
  PERFORM pg_temp.md('VER_CACHE', 1, 'RASCUNHO', t, v);
  SELECT jsonb_array_length(campos_estruturais), jsonb_array_length(campos_variaveis) INTO ne, nv
    FROM catalogo.vw_modelo_completo WHERE id_modelo = 'VER_CACHE' AND versao = 1;
  IF ne <> 3 OR nv <> 2 THEN RAISE EXCEPTION 'estruturais=% variaveis=%', ne, nv; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Cache: campos vêm ordenados e o indexador aparece por posição',
$s$ DECLARE t UUID; j JSONB;
BEGIN
  t := pg_temp.te('VER te ordv');
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ov3'), 3);
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ov1'), 1, 1);
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ov2'), 2);
  PERFORM pg_temp.md('VER_ORDV', 1, 'RASCUNHO', t, pg_temp.tv('VER tv ordv'));
  SELECT campos_estruturais INTO j FROM catalogo.vw_modelo_completo WHERE id_modelo = 'VER_ORDV';
  IF (j -> 0 ->> 'ordem')::int <> 1 OR (j -> 1 ->> 'ordem')::int <> 2 OR (j -> 2 ->> 'ordem')::int <> 3 THEN
    RAISE EXCEPTION 'fora de ordem: %', j;
  END IF;
  IF (j -> 0 ->> 'posicao_indexador')::int <> 1 THEN RAISE EXCEPTION 'indexador ausente: %', j; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Cache: listar ativas devolve as duas versões ATIVO, em ordem decrescente',
$s$ DECLARE v UUID; lista TEXT;
BEGIN
  v := pg_temp.tv('VER tv ativ');
  PERFORM pg_temp.md('VER_ATIV', 1, 'INATIVO', pg_temp.te_com_idx('VER te ativa'), v);
  PERFORM pg_temp.md('VER_ATIV', 2, 'ATIVO', pg_temp.te_com_idx('VER te ativb'), v);
  PERFORM pg_temp.md('VER_ATIV', 3, 'RASCUNHO', pg_temp.te_com_idx('VER te ativc'), v);
  PERFORM pg_temp.md('VER_ATIV', 4, 'ATIVO', pg_temp.te_com_idx('VER te ativd'), v);
  SELECT string_agg(versao::text, ',' ORDER BY versao DESC) INTO lista
    FROM catalogo.modelo WHERE id_modelo = 'VER_ATIV' AND situacao = 'ATIVO';
  IF lista IS DISTINCT FROM '4,2' THEN RAISE EXCEPTION 'ativas = %', lista; END IF;
END; $s$);

-- ============================================================================
-- GRUPO 11: v1.0.08 (situação do template, rascunho sem partes, unicidade deferida,
--           view com LEFT JOIN, idempotência)
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Situação do template: padrão RASCUNHO nos dois tipos',
$s$ DECLARE s1 TEXT; s2 TEXT; t UUID; v UUID;
BEGIN
  -- Insere antes de consultar: a função no WHERE rodaria no snapshot da própria consulta e não acharia a linha
  t := pg_temp.te('VER te sit'); v := pg_temp.tv('VER tv sit');
  SELECT situacao INTO s1 FROM catalogo.template_estrutural WHERE id_template_estrutural = t;
  SELECT situacao INTO s2 FROM catalogo.template_variavel WHERE id_template_variavel = v;
  IF s1 IS DISTINCT FROM 'RASCUNHO' OR s2 IS DISTINCT FROM 'RASCUNHO' THEN
    RAISE EXCEPTION 'estrutural=% variavel=%', s1, s2;
  END IF;
END; $s$);

SELECT pg_temp.esperar_erro('Situação do template estrutural: fora do domínio (ATIVO)',
$s$ BEGIN
  INSERT INTO catalogo.template_estrutural (nome_template, situacao) VALUES ('VER te sitx', 'ATIVO');
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Situação do template variável: fora do domínio (ATIVO)',
$s$ BEGIN
  INSERT INTO catalogo.template_variavel (nome_template, situacao) VALUES ('VER tv sitx', 'ATIVO');
END; $s$, '23514');

-- Backfill: templates de modelo publicado ficam PUBLICADO; os dos rascunhos do seed (templates próprios) ficam RASCUNHO
SELECT pg_temp.esperar_sucesso('Situação do template: backfill do seed (4 publicados e 2 rascunhos em cada tipo)',
$s$ DECLARE n_div INT; n_pub_te INT; n_pub_tv INT; n_rasc_te INT; n_rasc_tv INT;
BEGIN
  SELECT count(*) INTO n_div
    FROM catalogo.modelo m
    JOIN catalogo.template_estrutural te ON te.id_template_estrutural = m.id_template_estrutural
    JOIN catalogo.template_variavel tv ON tv.id_template_variavel = m.id_template_variavel
   WHERE m.id_modelo IN ('COMPPIX', 'COMPTED', 'COMPBOL')
     AND (te.situacao, tv.situacao) IS DISTINCT FROM
         (CASE WHEN m.situacao = 'RASCUNHO' THEN 'RASCUNHO' ELSE 'PUBLICADO' END,
          CASE WHEN m.situacao = 'RASCUNHO' THEN 'RASCUNHO' ELSE 'PUBLICADO' END);
  SELECT count(*) FILTER (WHERE te.situacao = 'PUBLICADO'), count(*) FILTER (WHERE te.situacao = 'RASCUNHO')
    INTO n_pub_te, n_rasc_te
    FROM catalogo.modelo m JOIN catalogo.template_estrutural te ON te.id_template_estrutural = m.id_template_estrutural
   WHERE m.id_modelo IN ('COMPPIX', 'COMPTED', 'COMPBOL');
  SELECT count(*) FILTER (WHERE tv.situacao = 'PUBLICADO'), count(*) FILTER (WHERE tv.situacao = 'RASCUNHO')
    INTO n_pub_tv, n_rasc_tv
    FROM catalogo.modelo m JOIN catalogo.template_variavel tv ON tv.id_template_variavel = m.id_template_variavel
   WHERE m.id_modelo IN ('COMPPIX', 'COMPTED', 'COMPBOL');
  IF n_div <> 0 OR n_pub_te <> 4 OR n_rasc_te <> 2 OR n_pub_tv <> 4 OR n_rasc_tv <> 2 THEN
    RAISE EXCEPTION 'divergentes=% te(pub=%, rasc=%) tv(pub=%, rasc=%)', n_div, n_pub_te, n_rasc_te, n_pub_tv, n_rasc_tv;
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Modelo: RASCUNHO sem nenhum template é aceito',
$s$ BEGIN PERFORM pg_temp.md('VER_SEMT', 1, 'RASCUNHO', NULL, NULL); END; $s$);

SELECT pg_temp.esperar_erro('Modelo: INSERT ATIVO sem template variável (ck_modelo_publicado_com_templates)',
$s$ BEGIN PERFORM pg_temp.md('VER_PSV', 1, 'ATIVO', pg_temp.te_com_idx('VER te psv'), NULL); END; $s$,
'23514', '%ck_modelo_publicado_com_templates%');

SELECT pg_temp.esperar_erro('Modelo: publicar (UPDATE) rascunho sem template variável',
$s$ BEGIN
  PERFORM pg_temp.md('VER_PUV', 1, 'RASCUNHO', pg_temp.te_com_idx('VER te puv'), NULL);
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_PUV';
END; $s$, '23514', '%ck_modelo_publicado_com_templates%');

SELECT pg_temp.esperar_erro('Modelo: publicar (UPDATE) rascunho sem template estrutural',
$s$ BEGIN
  PERFORM pg_temp.md('VER_PUE', 1, 'RASCUNHO', NULL, pg_temp.tv('VER tv pue'));
  UPDATE catalogo.modelo SET situacao = 'ATIVO' WHERE id_modelo = 'VER_PUE';
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Unicidade deferida: as três constraints são DEFERRABLE INITIALLY DEFERRED',
$s$ DECLARE n INT;
BEGIN
  SELECT count(*) INTO n FROM pg_constraint
   WHERE connamespace = 'catalogo'::regnamespace AND contype = 'u' AND condeferrable AND condeferred
     AND conname IN ('uk_template_estrutural_campo_ordem', 'uk_template_estrutural_campo_posicao_indexador',
                     'uk_template_variavel_campo_ordem');
  IF n <> 3 THEN RAISE EXCEPTION 'constraints deferidas encontradas = %', n; END IF;
END; $s$);

-- Troca com dois UPDATEs: o primeiro deixa a ordem repetida no meio da transação.
-- O IMMEDIATE no fim checa o estado final ainda dentro do cenário (equivale ao COMMIT).
SELECT pg_temp.esperar_sucesso('Unicidade deferida: troca de ordem (estrutural e variável) na mesma transação',
$s$ DECLARE t UUID; v UUID; c1 BIGINT; c2 BIGINT; o INT;
BEGIN
  t := pg_temp.te('VER te troca'); v := pg_temp.tv('VER tv troca');
  c1 := pg_temp.campo('ver_tr1'); c2 := pg_temp.campo('ver_tr2');
  PERFORM pg_temp.ae(t, c1, 1); PERFORM pg_temp.ae(t, c2, 2);
  PERFORM pg_temp.av(v, c1, 1); PERFORM pg_temp.av(v, c2, 2);
  UPDATE catalogo.template_estrutural_campo SET ordem = 2 WHERE id_template_estrutural = t AND id_campo = c1;
  UPDATE catalogo.template_estrutural_campo SET ordem = 1 WHERE id_template_estrutural = t AND id_campo = c2;
  UPDATE catalogo.template_variavel_campo SET ordem = 2 WHERE id_template_variavel = v AND id_campo = c1;
  UPDATE catalogo.template_variavel_campo SET ordem = 1 WHERE id_template_variavel = v AND id_campo = c2;
  SET CONSTRAINTS ALL IMMEDIATE;
  SELECT ordem INTO o FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = t AND id_campo = c2;
  IF o <> 1 THEN RAISE EXCEPTION 'ordem final do campo 2 = %', o; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Unicidade deferida: troca de indexadores 1 e 2 na mesma transação',
$s$ DECLARE t UUID; c1 BIGINT; c2 BIGINT;
BEGIN
  t := pg_temp.te('VER te trocaidx');
  c1 := pg_temp.campo('ver_ti1'); c2 := pg_temp.campo('ver_ti2');
  PERFORM pg_temp.ae(t, c1, 1, 1); PERFORM pg_temp.ae(t, c2, 2, 2);
  UPDATE catalogo.template_estrutural_campo SET posicao_indexador = 2 WHERE id_template_estrutural = t AND id_campo = c1;
  UPDATE catalogo.template_estrutural_campo SET posicao_indexador = 1 WHERE id_template_estrutural = t AND id_campo = c2;
  SET CONSTRAINTS ALL IMMEDIATE;
END; $s$);

-- Ordem do flush do Hibernate: INSERT antes de DELETE. Reaproveitar a ordem de um campo retirado.
SELECT pg_temp.esperar_sucesso('Unicidade deferida: INSERT reaproveita a ordem antes do DELETE do campo retirado',
$s$ DECLARE t UUID; c1 BIGINT;
BEGIN
  t := pg_temp.te('VER te reapr'); c1 := pg_temp.campo('ver_ra1');
  PERFORM pg_temp.ae(t, c1, 1);
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_ra2'), 1);
  DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = t AND id_campo = c1;
  SET CONSTRAINTS ALL IMMEDIATE;
END; $s$);

SELECT pg_temp.esperar_erro('Unicidade deferida: ordem repetida no template variável (SET CONSTRAINTS IMMEDIATE)',
$s$ DECLARE v UUID;
BEGIN
  SET CONSTRAINTS catalogo.uk_template_variavel_campo_ordem IMMEDIATE;
  v := pg_temp.tv('VER tv ordrep');
  PERFORM pg_temp.av(v, pg_temp.campo('ver_vo1'), 1); PERFORM pg_temp.av(v, pg_temp.campo('ver_vo2'), 1);
END; $s$, '23505');

SELECT pg_temp.esperar_erro('Unicidade deferida: estado final inválido rejeitado na checagem (ALL IMMEDIATE no fim)',
$s$ DECLARE t UUID;
BEGIN
  t := pg_temp.te('VER te fiminv');
  PERFORM pg_temp.ae(t, pg_temp.campo('ver_fi1'), 1, 1); PERFORM pg_temp.ae(t, pg_temp.campo('ver_fi2'), 2, 1);
  SET CONSTRAINTS ALL IMMEDIATE;
END; $s$, '23505');

SELECT pg_temp.esperar_sucesso('View: RASCUNHO sem templates aparece com templates nulos e listas vazias',
$s$ DECLARE r RECORD;
BEGIN
  PERFORM pg_temp.md('VER_VSEM', 1, 'RASCUNHO', NULL, NULL);
  SELECT * INTO r FROM catalogo.vw_modelo_completo WHERE id_modelo = 'VER_VSEM' AND versao = 1;
  IF NOT FOUND THEN RAISE EXCEPTION 'linha ausente na view'; END IF;
  IF r.id_template_estrutural IS NOT NULL OR r.nome_template_estrutural IS NOT NULL
     OR r.situacao_template_estrutural IS NOT NULL OR r.id_template_variavel IS NOT NULL
     OR r.nome_template_variavel IS NOT NULL OR r.situacao_template_variavel IS NOT NULL THEN
    RAISE EXCEPTION 'templates deveriam ser nulos: %', row_to_json(r);
  END IF;
  IF r.campos_estruturais <> '[]'::jsonb OR r.campos_variaveis <> '[]'::jsonb THEN
    RAISE EXCEPTION 'listas deveriam ser vazias: % %', r.campos_estruturais, r.campos_variaveis;
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('View: situação dos templates (COMPPIX v2 PUBLICADO; rascunho novo RASCUNHO)',
$s$ DECLARE se TEXT; sv TEXT;
BEGIN
  SELECT situacao_template_estrutural, situacao_template_variavel INTO se, sv
    FROM catalogo.vw_modelo_completo WHERE id_modelo = 'COMPPIX' AND versao = 2;
  IF se IS DISTINCT FROM 'PUBLICADO' OR sv IS DISTINCT FROM 'PUBLICADO' THEN
    RAISE EXCEPTION 'COMPPIX v2: estrutural=% variavel=%', se, sv;
  END IF;
  PERFORM pg_temp.md('VER_VSIT', 1, 'RASCUNHO', pg_temp.te('VER te vsit'), pg_temp.tv('VER tv vsit'));
  SELECT situacao_template_estrutural, situacao_template_variavel INTO se, sv
    FROM catalogo.vw_modelo_completo WHERE id_modelo = 'VER_VSIT';
  IF se IS DISTINCT FROM 'RASCUNHO' OR sv IS DISTINCT FROM 'RASCUNHO' THEN
    RAISE EXCEPTION 'rascunho: estrutural=% variavel=%', se, sv;
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('View: colunas novas no fim (contrato da query preservado)',
$s$ DECLARE cols TEXT;
BEGIN
  SELECT string_agg(column_name, ',' ORDER BY ordinal_position) INTO cols
    FROM information_schema.columns WHERE table_schema = 'catalogo' AND table_name = 'vw_modelo_completo';
  IF cols <> 'id_modelo,versao,descricao,situacao,id_template_estrutural,nome_template_estrutural,'
             'id_template_variavel,nome_template_variavel,campos_estruturais,campos_variaveis,'
             'situacao_template_estrutural,situacao_template_variavel' THEN
    RAISE EXCEPTION 'colunas da view: %', cols;
  END IF;
END; $s$);

-- Invariante sobre os dados reais (não cria nada, só lê o seed): nenhum modelo ATIVO/INATIVO pode ter
-- template em RASCUNHO. Se alguém publicar por SQL sem marcar os templates, o cenário falha.
SELECT pg_temp.esperar_sucesso('Invariante: modelo publicado => templates PUBLICADO (nenhum ATIVO/INATIVO com template RASCUNHO)',
$s$ DECLARE div TEXT;
BEGIN
  SELECT string_agg(m.id_modelo || ' v' || m.versao, ', ') INTO div
    FROM catalogo.modelo m
    LEFT JOIN catalogo.template_estrutural te ON te.id_template_estrutural = m.id_template_estrutural
    LEFT JOIN catalogo.template_variavel tv ON tv.id_template_variavel = m.id_template_variavel
   WHERE m.situacao <> 'RASCUNHO'
     AND (te.situacao IS DISTINCT FROM 'PUBLICADO' OR tv.situacao IS DISTINCT FROM 'PUBLICADO');
  IF div IS NOT NULL THEN RAISE EXCEPTION 'modelos publicados com template em RASCUNHO: %', div; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Roles: escrita tem UPDATE (situacao) nos dois templates (privilégio de coluna)',
$s$ BEGIN
  IF NOT has_column_privilege('catalogo_escrita', 'catalogo.template_estrutural', 'situacao', 'UPDATE')
     OR NOT has_column_privilege('catalogo_escrita', 'catalogo.template_variavel', 'situacao', 'UPDATE') THEN
    RAISE EXCEPTION 'catalogo_escrita sem UPDATE (situacao) em template';
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Escrita marca template como publicado (UPDATE situacao, aceito pela v1.0.09)',
$s$ DECLARE t UUID; n INT;
BEGIN
  t := pg_temp.te('VER te pubw');
  SET LOCAL ROLE catalogo_escrita;
  UPDATE catalogo.template_estrutural SET situacao = 'PUBLICADO' WHERE id_template_estrutural = t;
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> 1 THEN RAISE EXCEPTION 'linhas atualizadas = %', n; END IF;
END; $s$);

SELECT pg_temp.esperar_erro('Roles: leitura tenta ler chave_idempotencia',
$s$ BEGIN
  SET LOCAL ROLE catalogo_leitura;
  PERFORM 1 FROM catalogo.chave_idempotencia LIMIT 1;
END; $s$, '42501');

SELECT pg_temp.esperar_sucesso('Idempotência: escrita insere, grava a resposta, lê e apaga; não altera chave nem criação',
$s$ DECLARE n INT;
BEGIN
  SET LOCAL ROLE catalogo_escrita;
  INSERT INTO catalogo.chave_idempotencia (rota, chave, hash_corpo)
  VALUES ('POST /campos', 'ver-chave-1', 'abc') ON CONFLICT DO NOTHING;
  INSERT INTO catalogo.chave_idempotencia (rota, chave, hash_corpo)
  VALUES ('POST /campos', 'ver-chave-1', 'abc') ON CONFLICT DO NOTHING;
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> 0 THEN RAISE EXCEPTION 'segunda inserção da mesma chave gravou % linha(s)', n; END IF;
  UPDATE catalogo.chave_idempotencia
     SET status_http = 201, location = '/campos/1', corpo_resposta = '{"idCampo": 1}'
   WHERE rota = 'POST /campos' AND chave = 'ver-chave-1';
  PERFORM 1 FROM catalogo.chave_idempotencia WHERE rota = 'POST /campos' AND chave = 'ver-chave-1' AND status_http = 201;
  IF NOT FOUND THEN RAISE EXCEPTION 'resposta não gravada'; END IF;
  IF has_column_privilege('catalogo_escrita', 'catalogo.chave_idempotencia', 'data_hora_criacao', 'UPDATE')
     OR has_column_privilege('catalogo_escrita', 'catalogo.chave_idempotencia', 'chave', 'UPDATE')
     OR has_column_privilege('catalogo_escrita', 'catalogo.chave_idempotencia', 'hash_corpo', 'UPDATE') THEN
    RAISE EXCEPTION 'catalogo_escrita pode alterar chave, hash_corpo ou data_hora_criacao';
  END IF;
  DELETE FROM catalogo.chave_idempotencia WHERE data_hora_criacao < now() - interval '24 hours';
  DELETE FROM catalogo.chave_idempotencia WHERE rota = 'POST /campos' AND chave = 'ver-chave-1';
END; $s$);

SELECT pg_temp.esperar_sucesso('Esquema: triggers de imutabilidade dos templates habilitados (tgenabled = O)',
$s$ DECLARE n INT;
BEGIN
  SELECT count(*) INTO n FROM pg_trigger
   WHERE tgname IN ('trg_template_estrutural_imutavel', 'trg_template_variavel_imutavel') AND tgenabled = 'O';
  IF n <> 2 THEN RAISE EXCEPTION 'triggers de template habilitados = % (esperado 2)', n; END IF;
END; $s$);

-- ============================================================================
-- GRUPO 12: COMPROVANTES (v1.0.10: schema comprovantes, imutabilidade por
--           privilégio, FK ao modelo, CHECKs de objeto nos jsonb, índices)
-- ============================================================================

SELECT pg_temp.esperar_sucesso('Comprovantes: escrita insere com modelo válido',
$s$ DECLARE t UUID; v UUID; n INT;
BEGIN
  -- Modelo de referência criado como superusuário (helper do script)
  t := pg_temp.te_com_idx('VER te comp'); v := pg_temp.tv('VER tv comp');
  PERFORM pg_temp.md('VER_COMP', 1, 'ATIVO', t, v);
  -- A partir daqui, só o que a escrita pode fazer: INSERT (nada de SELECT/UPDATE/DELETE).
  -- O INSERT sem id_comprovante nem data_hora_emissao só funciona se os defaults existirem.
  SET LOCAL ROLE catalogo_escrita;
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_COMP', 1, '{"valor": "10.00"}', '{"1": "VER123"}');
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> 1 THEN RAISE EXCEPTION 'linhas inseridas = %', n; END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Comprovantes: defaults de id (uuidv7) e data_hora_emissao (now)',
$s$ DECLARE id UUID; dh TIMESTAMPTZ; t UUID; v UUID;
BEGIN
  -- Cenários são isolados: o modelo do cenário anterior não existe mais; recria o de referência
  t := pg_temp.te_com_idx('VER te def'); v := pg_temp.tv('VER tv def');
  PERFORM pg_temp.md('VER_COMP', 1, 'ATIVO', t, v);
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_COMP', 1, '{}', '{}')
  RETURNING id_comprovante, data_hora_emissao INTO id, dh;
  IF id IS NULL THEN RAISE EXCEPTION 'id_comprovante nulo'; END IF;
  IF substring(id::text, 15, 1) <> '7' THEN
    RAISE EXCEPTION 'id não é uuidv7 (nibble de versão = %)', substring(id::text, 15, 1);
  END IF;
  IF dh IS NULL THEN RAISE EXCEPTION 'data_hora_emissao nula'; END IF;
END; $s$);

-- Sem WHERE de propósito: a escrita não tem SELECT, então um WHERE que lê colunas
-- geraria 42501 mesmo com UPDATE/DELETE concedido, e o cenário passaria por engano.
-- Sem WHERE, o 42501 só pode vir da falta do privilégio de UPDATE/DELETE. Se o
-- privilégio for concedido, o comando roda (tabela vazia ou não) e o cenário falha.
-- O efeito é desfeito pela subtransação do helper esperar_erro, e o script termina em ROLLBACK.
SELECT pg_temp.esperar_erro('Comprovantes: escrita tenta UPDATE',
$s$ BEGIN
  SET LOCAL ROLE catalogo_escrita;
  UPDATE comprovantes.comprovante SET valores = '{}';
END; $s$, '42501');

SELECT pg_temp.esperar_erro('Comprovantes: escrita tenta DELETE',
$s$ BEGIN
  SET LOCAL ROLE catalogo_escrita;
  DELETE FROM comprovantes.comprovante;
END; $s$, '42501');

SELECT pg_temp.esperar_erro('Comprovantes: escrita tenta SELECT',
$s$ BEGIN
  SET LOCAL ROLE catalogo_escrita;
  PERFORM 1 FROM comprovantes.comprovante LIMIT 1;
END; $s$, '42501');

SELECT pg_temp.esperar_erro('Comprovantes: leitura tenta INSERT',
$s$ BEGIN
  SET LOCAL ROLE catalogo_leitura;
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_COMP', 1, '{}', '{}');
END; $s$, '42501');

SELECT pg_temp.esperar_sucesso('Comprovantes: leitura consulta por contenção de indexador',
$s$ DECLARE n INT; t UUID; v UUID;
BEGIN
  -- Cenários são isolados: o modelo do cenário anterior não existe mais; recria o de referência.
  -- te_com_idx: sem indexador na posição 1 a publicação do modelo barra com 23514 (regra do GRUPO 8).
  t := pg_temp.te_com_idx('VER te cont'); v := pg_temp.tv('VER tv cont');
  PERFORM pg_temp.md('VER_COMP', 1, 'ATIVO', t, v);
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_COMP', 1, '{"valor": "10.00"}', '{"1": "VER123"}');
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_COMP', 1, '{"valor": "20.00"}', '{"1": "OUTRO"}');
  SET LOCAL ROLE catalogo_leitura;
  SELECT count(*) INTO n FROM comprovantes.comprovante WHERE indexadores @> '{"1": "VER123"}';
  IF n <> 1 THEN RAISE EXCEPTION 'contenção devolveu % linha(s) (esperado 1)', n; END IF;
END; $s$);

SELECT pg_temp.esperar_erro('Comprovantes: FK barra par (id_modelo, versao) inexistente',
$s$ BEGIN
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_NAO', 99, '{}', '{}');
END; $s$, '23503');

SELECT pg_temp.esperar_erro('Comprovantes: CHECK barra valores que não é objeto',
$s$ DECLARE t UUID; v UUID;
BEGIN
  -- te_com_idx: sem indexador 1 a publicação barra com 23514 ANTES do CHECK pretendido
  t := pg_temp.te_com_idx('VER te ckv'); v := pg_temp.tv('VER tv ckv');
  PERFORM pg_temp.md('VER_CKV', 1, 'ATIVO', t, v);
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_CKV', 1, '["nao-objeto"]', '{}');
END; $s$, '23514');

SELECT pg_temp.esperar_erro('Comprovantes: CHECK barra indexadores que não é objeto',
$s$ DECLARE t UUID; v UUID;
BEGIN
  -- te_com_idx: sem indexador 1 a publicação barra com 23514 ANTES do CHECK pretendido
  t := pg_temp.te_com_idx('VER te cki'); v := pg_temp.tv('VER tv cki');
  PERFORM pg_temp.md('VER_CKI', 1, 'ATIVO', t, v);
  INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores)
  VALUES ('VER_CKI', 1, '{}', '"nao-objeto"');
END; $s$, '23514');

SELECT pg_temp.esperar_sucesso('Comprovantes: privilégios D4 (escrita só INSERT, leitura só SELECT)',
$s$ BEGIN
  IF NOT has_table_privilege('catalogo_escrita', 'comprovantes.comprovante', 'INSERT') THEN
    RAISE EXCEPTION 'escrita sem INSERT em comprovante';
  END IF;
  IF has_table_privilege('catalogo_escrita', 'comprovantes.comprovante', 'SELECT')
     OR has_table_privilege('catalogo_escrita', 'comprovantes.comprovante', 'UPDATE')
     OR has_table_privilege('catalogo_escrita', 'comprovantes.comprovante', 'DELETE') THEN
    RAISE EXCEPTION 'escrita com privilégio além de INSERT';
  END IF;
  IF NOT has_table_privilege('catalogo_leitura', 'comprovantes.comprovante', 'SELECT') THEN
    RAISE EXCEPTION 'leitura sem SELECT em comprovante';
  END IF;
  IF has_table_privilege('catalogo_leitura', 'comprovantes.comprovante', 'INSERT')
     OR has_table_privilege('catalogo_leitura', 'comprovantes.comprovante', 'UPDATE')
     OR has_table_privilege('catalogo_leitura', 'comprovantes.comprovante', 'DELETE') THEN
    RAISE EXCEPTION 'leitura com privilégio além de SELECT';
  END IF;
  -- TRUNCATE também é privilégio de tabela (não aparece em INSERT/UPDATE/DELETE): confere nas duas roles
  IF has_table_privilege('catalogo_escrita', 'comprovantes.comprovante', 'TRUNCATE')
     OR has_table_privilege('catalogo_leitura', 'comprovantes.comprovante', 'TRUNCATE') THEN
    RAISE EXCEPTION 'TRUNCATE concedido em comprovante';
  END IF;
  -- Privilégio por coluna: GRANT UPDATE (coluna) não aparece em has_table_privilege,
  -- por isso confere-se has_any_column_privilege. Escrita não lê nem altera colunas; leitura não escreve.
  IF has_any_column_privilege('catalogo_escrita', 'comprovantes.comprovante', 'UPDATE')
     OR has_any_column_privilege('catalogo_escrita', 'comprovantes.comprovante', 'SELECT') THEN
    RAISE EXCEPTION 'escrita com privilégio de coluna em UPDATE ou SELECT';
  END IF;
  IF has_any_column_privilege('catalogo_leitura', 'comprovantes.comprovante', 'INSERT')
     OR has_any_column_privilege('catalogo_leitura', 'comprovantes.comprovante', 'UPDATE') THEN
    RAISE EXCEPTION 'leitura com privilégio de coluna em INSERT ou UPDATE';
  END IF;
END; $s$);

SELECT pg_temp.esperar_sucesso('Comprovantes: índices D10/D3 (GIN jsonb_path_ops e btree de listagem)',
$s$ DECLARE d1 TEXT; d2 TEXT;
BEGIN
  SELECT indexdef INTO d1 FROM pg_indexes
   WHERE schemaname = 'comprovantes' AND indexname = 'ix_comprovante_indexadores_gin';
  IF d1 IS NULL OR d1 NOT LIKE '%gin%' OR d1 NOT LIKE '%jsonb_path_ops%' THEN
    RAISE EXCEPTION 'índice GIN jsonb_path_ops ausente: %', d1;
  END IF;
  SELECT indexdef INTO d2 FROM pg_indexes
   WHERE schemaname = 'comprovantes' AND indexname = 'ix_comprovante_emissao_desc';
  IF d2 IS NULL OR d2 NOT LIKE '%data_hora_emissao DESC%' OR d2 NOT LIKE '%id_comprovante DESC%' THEN
    RAISE EXCEPTION 'índice de listagem ausente: %', d2;
  END IF;
END; $s$);

-- ============================================================================
-- RESULTADO FINAL
-- ============================================================================

\echo '===== RESULTADO DA VERIFICAÇÃO ====='
SELECT numero, status, descricao, COALESCE(detalhe, '') AS detalhe
  FROM resultado ORDER BY numero;

SELECT count(*) AS total,
       count(*) FILTER (WHERE status = 'OK') AS ok,
       count(*) FILTER (WHERE status = 'FALHA') AS falhas,
       (count(*) FILTER (WHERE status = 'FALHA')) > 0 AS tem_falha
  FROM resultado \gset

ROLLBACK;

\echo 'Cenários:' :total ' OK:' :ok ' FALHA:' :falhas

-- Saída: o psql não aceita código em "\q", então a falha é sinalizada por um erro SQL
-- deliberado com ON_ERROR_STOP ligado, que encerra o psql com código 3 (só chega aqui depois do ROLLBACK).
\if :tem_falha
  \echo 'VERIFICAÇÃO FALHOU'
  \set ON_ERROR_STOP on
  DO $$ BEGIN RAISE EXCEPTION 'VERIFICACAO FALHOU: existem cenarios com status FALHA'; END $$;
\else
  \echo 'VERIFICAÇÃO OK'
\endif
