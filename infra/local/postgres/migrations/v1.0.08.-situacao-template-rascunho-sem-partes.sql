-- v1.0.08.-situacao-template-rascunho-sem-partes.sql
-- Evolução mínima para a aplicação de escrita (change gestao-comprovantescommand, design D3):
--   1. situacao do template (RASCUNHO | PUBLICADO) com CHECK;
--   2. backfill: PUBLICADO para template referenciado por modelo ATIVO/INATIVO;
--   3. modelo RASCUNHO pode não ter templates; publicado exige os dois (CHECK);
--   4. unicidade de ordem e de posicao_indexador verificada no COMMIT (DEFERRABLE INITIALLY DEFERRED);
--   5. vw_modelo_completo com LEFT JOIN e a situação dos templates (colunas novas no fim);
--   6. tabela chave_idempotencia (POST idempotente da aplicação de escrita).
--
-- Nenhum trigger novo: a regra "template PUBLICADO não é editado" fica na aplicação (diretriz do
-- projeto). Os triggers da v1.0.05 continuam como rede de segurança.
--
-- Tudo numa transação só: se qualquer passo falhar, nada fica aplicado (inclusive os triggers,
-- que só ficam desabilitados dentro desta transação).
--
-- Roda depois do seed (v1.0.07), por ordem alfabética do entrypoint; o backfill vale tanto para o
-- seed quanto para um banco com dados reais.

BEGIN;

-- ============================================================================
-- 1. Situação do template
-- ADD COLUMN com DEFAULT constante não reescreve a tabela (PostgreSQL 11+).
-- ============================================================================

ALTER TABLE catalogo.template_estrutural
  ADD COLUMN situacao TEXT NOT NULL DEFAULT 'RASCUNHO'
    CONSTRAINT ck_template_estrutural_situacao CHECK (situacao IN ('RASCUNHO', 'PUBLICADO'));

ALTER TABLE catalogo.template_variavel
  ADD COLUMN situacao TEXT NOT NULL DEFAULT 'RASCUNHO'
    CONSTRAINT ck_template_variavel_situacao CHECK (situacao IN ('RASCUNHO', 'PUBLICADO'));

COMMENT ON COLUMN catalogo.template_estrutural.situacao IS
  'RASCUNHO = editável; PUBLICADO = compõe ou compôs versão publicada e não muda mais (crie outro template). Única transição: RASCUNHO -> PUBLICADO, feita pela publicação do modelo. Regra imposta pela aplicação; os triggers da v1.0.05 continuam barrando a edição de template de modelo publicado.';

COMMENT ON COLUMN catalogo.template_variavel.situacao IS
  'RASCUNHO = editável; PUBLICADO = compõe ou compôs versão publicada e não muda mais (crie outro template). Única transição: RASCUNHO -> PUBLICADO, feita pela publicação do modelo. Regra imposta pela aplicação; os triggers da v1.0.05 continuam barrando a edição de template de modelo publicado.';

-- ============================================================================
-- 2. Backfill
-- O UPDATE passa por fn_template_*_imutavel, que REJEITA qualquer alteração de template referenciado
-- por modelo publicado, justamente os que precisam virar PUBLICADO. Por isso só esses dois triggers
-- ficam desabilitados durante o backfill e são reabilitados logo em seguida, na mesma transação
-- (o ALTER TABLE trava a tabela até o COMMIT: nenhuma outra sessão escreve sem o trigger).
-- Não se usa session_replication_role, que desligaria TODOS os triggers (inclusive os de FK).
-- data_version não é incrementado: é migração de esquema, não edição de negócio.
-- ============================================================================

ALTER TABLE catalogo.template_estrutural DISABLE TRIGGER trg_template_estrutural_imutavel;
ALTER TABLE catalogo.template_variavel DISABLE TRIGGER trg_template_variavel_imutavel;

UPDATE catalogo.template_estrutural te
   SET situacao = 'PUBLICADO'
 WHERE EXISTS (SELECT 1 FROM catalogo.modelo m
                WHERE m.id_template_estrutural = te.id_template_estrutural
                  AND m.situacao IN ('ATIVO', 'INATIVO'));

UPDATE catalogo.template_variavel tv
   SET situacao = 'PUBLICADO'
 WHERE EXISTS (SELECT 1 FROM catalogo.modelo m
                WHERE m.id_template_variavel = tv.id_template_variavel
                  AND m.situacao IN ('ATIVO', 'INATIVO'));

ALTER TABLE catalogo.template_estrutural ENABLE TRIGGER trg_template_estrutural_imutavel;
ALTER TABLE catalogo.template_variavel ENABLE TRIGGER trg_template_variavel_imutavel;

-- ============================================================================
-- 3. Modelo em RASCUNHO pode ser montado antes das partes
-- A cardinalidade não muda (um estrutural e um variável); só a obrigatoriedade passa a depender
-- da situação. O trigger de publicação continua correto: com FK nula a busca do indexador 1 não acha
-- nada (rejeita) e, com estrutural presente e variável nulo, esta CHECK rejeita.
-- ============================================================================

ALTER TABLE catalogo.modelo ALTER COLUMN id_template_estrutural DROP NOT NULL;
ALTER TABLE catalogo.modelo ALTER COLUMN id_template_variavel DROP NOT NULL;

ALTER TABLE catalogo.modelo
  ADD CONSTRAINT ck_modelo_publicado_com_templates CHECK (
    situacao = 'RASCUNHO'
    OR (id_template_estrutural IS NOT NULL AND id_template_variavel IS NOT NULL)
  );

COMMENT ON COLUMN catalogo.modelo.id_template_estrutural IS
  'Template estrutural: campos obrigatórios e indexadores. Nulo só em RASCUNHO (ck_modelo_publicado_com_templates).';

COMMENT ON COLUMN catalogo.modelo.id_template_variavel IS
  'Template variável: campos complementares. Nulo só em RASCUNHO (ck_modelo_publicado_com_templates).';

-- ============================================================================
-- 4. Unicidade de ordem e de posicao_indexador verificada no COMMIT
-- Permite trocar ordem/indexador entre dois campos e reaproveitar a ordem de um campo retirado
-- (o Hibernate faz INSERT antes de UPDATE e DELETE no flush). A PK (campo único por template)
-- continua imediata. Os nomes automáticos antigos são longos e truncados; por isso as UNIQUE antigas
-- são localizadas no catálogo do sistema (são as únicas contype = 'u' dessas duas tabelas).
-- Para checar antes do COMMIT: SET CONSTRAINTS <nome> IMMEDIATE.
-- ============================================================================

DO $$
DECLARE
  r RECORD;
BEGIN
  FOR r IN
    SELECT conrelid::regclass AS tabela, conname
      FROM pg_constraint
     WHERE contype = 'u'
       AND conrelid IN ('catalogo.template_estrutural_campo'::regclass, 'catalogo.template_variavel_campo'::regclass)
  LOOP
    EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', r.tabela, r.conname);
  END LOOP;
END
$$;

ALTER TABLE catalogo.template_estrutural_campo
  ADD CONSTRAINT uk_template_estrutural_campo_ordem
    UNIQUE (id_template_estrutural, ordem) DEFERRABLE INITIALLY DEFERRED,
  ADD CONSTRAINT uk_template_estrutural_campo_posicao_indexador
    UNIQUE (id_template_estrutural, posicao_indexador) DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE catalogo.template_variavel_campo
  ADD CONSTRAINT uk_template_variavel_campo_ordem
    UNIQUE (id_template_variavel, ordem) DEFERRABLE INITIALLY DEFERRED;

-- ============================================================================
-- 5. View do modelo completo com LEFT JOIN e situação dos templates
-- CREATE OR REPLACE VIEW só aceita coluna nova no FIM e preserva os GRANTs (leitura e escrita).
-- Sem template, as subconsultas não acham linha e as listas saem '[]'.
-- ============================================================================

CREATE OR REPLACE VIEW catalogo.vw_modelo_completo AS
SELECT
  m.id_modelo,
  m.versao,
  m.descricao,
  m.situacao,
  m.id_template_estrutural,
  te.nome_template AS nome_template_estrutural,
  m.id_template_variavel,
  tv.nome_template AS nome_template_variavel,

  (SELECT COALESCE(jsonb_agg(
            jsonb_build_object(
              'id_campo', c.id_campo,
              'nome_campo', c.nome_campo,
              'tipo_dado', c.tipo_dado,
              'ordem', tec.ordem,
              'aceita_nulo_vazio', tec.aceita_nulo_vazio,
              'posicao_indexador', tec.posicao_indexador,
              'descricao_campo_template', tec.descricao_campo_template,
              'descricao_base', c.descricao_base,
              'descricao_efetiva', COALESCE(tec.descricao_campo_template, c.descricao_base)
            ) ORDER BY tec.ordem
          ), '[]'::jsonb)
     FROM catalogo.template_estrutural_campo tec
     JOIN catalogo.campo c ON c.id_campo = tec.id_campo
    WHERE tec.id_template_estrutural = m.id_template_estrutural) AS campos_estruturais,

  (SELECT COALESCE(jsonb_agg(
            jsonb_build_object(
              'id_campo', c.id_campo,
              'nome_campo', c.nome_campo,
              'tipo_dado', c.tipo_dado,
              'ordem', tvc.ordem,
              'aceita_nulo_vazio', tvc.aceita_nulo_vazio,
              'descricao_campo_template', tvc.descricao_campo_template,
              'descricao_base', c.descricao_base,
              'descricao_efetiva', COALESCE(tvc.descricao_campo_template, c.descricao_base)
            ) ORDER BY tvc.ordem
          ), '[]'::jsonb)
     FROM catalogo.template_variavel_campo tvc
     JOIN catalogo.campo c ON c.id_campo = tvc.id_campo
    WHERE tvc.id_template_variavel = m.id_template_variavel) AS campos_variaveis,

  -- Colunas novas (v1.0.08): nulas quando o template não está vinculado
  te.situacao AS situacao_template_estrutural,
  tv.situacao AS situacao_template_variavel

FROM catalogo.modelo m
LEFT JOIN catalogo.template_estrutural te ON te.id_template_estrutural = m.id_template_estrutural
LEFT JOIN catalogo.template_variavel tv ON tv.id_template_variavel = m.id_template_variavel;

COMMENT ON VIEW catalogo.vw_modelo_completo IS
  'Modelo completo para carga do cache: uma linha por (id_modelo, versao), inclusive RASCUNHO sem templates (colunas do template nulas e listas vazias), com os campos dos dois templates em jsonb, ordenados por ordem e sem duplicação, e a situação de cada template. Use apenas versões publicadas (ATIVO/INATIVO) no cache.';

-- ============================================================================
-- 6. Chaves de idempotência (design D6)
-- Fluxo da aplicação, numa transação: INSERT ... ON CONFLICT DO NOTHING da chave com o hash do corpo;
-- se nova, cria o recurso e grava a resposta (UPDATE de status_http, location, corpo_resposta).
-- Duas requisições com a mesma chave se serializam na PK. Expurgo (> 24 h) feito pela aplicação.
-- ============================================================================

CREATE TABLE catalogo.chave_idempotencia (
  -- Rota (método + caminho) e chave enviada no header Idempotency-Key
  rota TEXT NOT NULL CHECK (btrim(rota) <> ''),
  chave TEXT NOT NULL CHECK (btrim(chave) <> ''),

  -- SHA-256 do corpo canônico da requisição (corpo diferente com a mesma chave -> 422)
  hash_corpo TEXT NOT NULL,

  -- Resposta gravada para o replay (nula até o recurso ser criado, na mesma transação)
  status_http SMALLINT CHECK (status_http BETWEEN 100 AND 599),
  location TEXT,
  corpo_resposta JSONB,

  data_hora_criacao TIMESTAMPTZ NOT NULL DEFAULT now(),

  PRIMARY KEY (rota, chave)
);

-- Expurgo por idade (DELETE ... WHERE data_hora_criacao < now() - 24 h, em lotes)
CREATE INDEX ix_chave_idempotencia_criacao ON catalogo.chave_idempotencia (data_hora_criacao);

COMMENT ON TABLE catalogo.chave_idempotencia IS
  'Chaves de idempotência dos POST da aplicação de escrita: uma linha por (rota, chave), com o hash do corpo e a resposta para replay. Expurgadas pela aplicação após 24 h. Sem acesso para catalogo_leitura.';

-- Privilégios. O ALTER DEFAULT PRIVILEGES da v1.0.06 já deu SELECT à leitura e SELECT/INSERT/DELETE à
-- escrita; aqui se retira tudo da leitura e se explicita a escrita. UPDATE só nas colunas da
-- resposta: rota, chave, hash_corpo e data_hora_criacao não mudam depois do INSERT.
REVOKE ALL ON catalogo.chave_idempotencia FROM catalogo_leitura;
GRANT SELECT, INSERT, DELETE ON catalogo.chave_idempotencia TO catalogo_escrita;
GRANT UPDATE (status_http, location, corpo_resposta) ON catalogo.chave_idempotencia TO catalogo_escrita;

-- Observação: a v1.0.06 concede UPDATE coluna a coluna e NÃO inclui situacao dos templates, então
-- catalogo_escrita fica sem UPDATE (situacao) até a feature de publicação conceder a coluna.

COMMIT;
