-- v1.0.10.-schema-comprovantes.sql
-- Change emissao-consulta-comprovantes (design D1): cria o schema comprovantes com a tabela
-- comprovante — os comprovantes gravados em JSONB no próprio PostgreSQL, schema dedicado,
-- separado do catalogo (fronteira hexagonal: a aplicação fala com o banco por essa tabela;
-- uma futura migração para um banco de documentos NoSQL começa por trocar só essa camada).
--
-- Decisões aplicadas:
--   D1: schema comprovantes dentro do mesmo PostgreSQL (NENHUM banco NoSQL novo);
--   D2: valores é jsonb chaveado pelo nomeCampo do campo do template;
--   D3: indexadores é jsonb com a posição do indexador ("1" a "5") como chave e o valor
--       SEMPRE em texto — é o que permite a contenção indexadores @> '{"1": "ABC"}'
--       responder busca por indexador sem conhecer o modelo;
--   D4: privilégio mínimo — catalogo_escrita recebe só INSERT (sem SELECT, UPDATE ou DELETE);
--       catalogo_leitura recebe só SELECT. A imutabilidade do comprovante é garantida no
--       banco pela AUSÊNCIA de privilégio de alteração, não por trigger (D6: regras de
--       negócio ficam na aplicação; o banco é a rede de segurança: FK, CHECK, privilégios);
--   D10: índice btree (data_hora_emissao DESC, id_comprovante DESC) fixa a ordem de listagem.
--
-- uuidv7(): nativo do PostgreSQL 18, gera UUID ordenável por tempo (melhor para PK do que v4).
--
-- Migração aditiva: não altera nem apaga nada do catalogo. A única alteração fora do schema
-- novo é o COMMENT ON COLUMN em catalogo.modelo.versao (metadado, não dado), que deixa de
-- dizer "comprovantes do NoSQL" — os comprovantes agora vivem em comprovantes.comprovante.
--
-- Tudo numa transação só: se qualquer passo falhar, nada fica aplicado.

BEGIN;

-- ============================================================================
-- 1. Schema dedicado aos comprovantes
-- ============================================================================

CREATE SCHEMA comprovantes;

COMMENT ON SCHEMA comprovantes IS
  'Comprovantes emitidos: um jsonb por documento, gravado no mesmo PostgreSQL do catalogo (D1). Separado do catalogo para manter a fronteira: a aplicação consulta catalogo para definição e comprovantes para emissão/consulta.';

-- ============================================================================
-- 2. Tabela comprovante
-- ============================================================================

CREATE TABLE comprovantes.comprovante (
  -- Identificador do comprovante (uuidv7, ordenável por tempo de criação)
  id_comprovante UUID NOT NULL DEFAULT uuidv7(),

  -- Referência ao modelo que originou o comprovante (FK composta para catalogo.modelo)
  id_modelo VARCHAR(10) NOT NULL,
  versao SMALLINT NOT NULL,

  -- Valores do comprovante: jsonb chaveado pelo nomeCampo (D2)
  valores JSONB NOT NULL,

  -- Indexadores de busca: posição ("1" a "5") -> valor SEMPRE em texto (D3)
  indexadores JSONB NOT NULL,

  -- Instante da emissão: o banco decide (default now()); a aplicação nunca informa este campo
  data_hora_emissao TIMESTAMPTZ NOT NULL DEFAULT now(),

  -- Chave primária
  PRIMARY KEY (id_comprovante),

  -- FK composta: o par (id_modelo, versao) precisa existir em catalogo.modelo
  CONSTRAINT fk_comprovante_modelo
    FOREIGN KEY (id_modelo, versao)
    REFERENCES catalogo.modelo (id_modelo, versao),

  -- Rede de segurança (D6): os dois jsonb precisam ser objetos, não array/escalar
  CONSTRAINT chk_comprovante_valores_objeto
    CHECK (jsonb_typeof(valores) = 'object'),
  CONSTRAINT chk_comprovante_indexadores_objeto
    CHECK (jsonb_typeof(indexadores) = 'object')
);

COMMENT ON TABLE comprovantes.comprovante IS
  'Comprovante emitido: valores em jsonb chaveado por nomeCampo (D2) e indexadores de busca em jsonb (posição "1" a "5" como chave, valor sempre texto, D3). Imutável por privilégio: a escrita só sabe INSERT; leitura só sabe SELECT (D4).';

COMMENT ON COLUMN comprovantes.comprovante.id_comprovante IS
  'Identificador do comprovante. uuidv7() nativo do PostgreSQL 18 (ordenável por tempo).';

COMMENT ON COLUMN comprovantes.comprovante.id_modelo IS
  'Modelo que originou o comprovante (parte da FK composta com versao para catalogo.modelo).';

COMMENT ON COLUMN comprovantes.comprovante.versao IS
  'Versão do modelo usada na emissão (parte da FK composta com id_modelo). A referência nunca muda.';

COMMENT ON COLUMN comprovantes.comprovante.valores IS
  'Valores do comprovante em jsonb, chaveado pelo nomeCampo de cada campo do template (D2). Tipos: DECIMAL/TEXTO/UUID -> string; INTEIRO -> inteiro JSON; DATA -> yyyy-mm-dd; DATA_HORA -> ISO 8601; BOOLEANO -> booleano.';

COMMENT ON COLUMN comprovantes.comprovante.indexadores IS
  'Indexadores de busca em jsonb: chave = posição do indexador no template estrutural ("1" a "5"), valor SEMPRE em texto (D3). Busca por contenção: indexadores @> ''{"1": "ABC"}'' (índice GIN).';

COMMENT ON COLUMN comprovantes.comprovante.data_hora_emissao IS
  'Instante da emissão (default now()). A listagem usa a ordem fixa data_hora_emissao DESC, id_comprovante DESC (D10).';

-- ============================================================================
-- 3. Índices
-- ============================================================================

-- GIN jsonb_path_ops para contenção (@>) nos indexadores (D3)
CREATE INDEX ix_comprovante_indexadores_gin
  ON comprovantes.comprovante USING gin (indexadores jsonb_path_ops);

-- Btree para a ordem fixa de listagem: mais recentes primeiro (D10)
CREATE INDEX ix_comprovante_emissao_desc
  ON comprovantes.comprovante (data_hora_emissao DESC, id_comprovante DESC);

-- ============================================================================
-- 4. Privilégios (D4): privilégio mínimo, sem trigger de imutabilidade (D6)
-- ============================================================================

-- Os dois papéis podem navegar no schema (o acesso às tabelas segue o grant abaixo)
GRANT USAGE ON SCHEMA comprovantes TO catalogo_leitura, catalogo_escrita;

-- Escrita: SÓ INSERT em comprovante (imutabilidade por ausência de privilégio)
GRANT INSERT ON comprovantes.comprovante TO catalogo_escrita;

-- Leitura: SÓ SELECT em comprovante
GRANT SELECT ON comprovantes.comprovante TO catalogo_leitura;

-- ============================================================================
-- 5. Metadado do catalogo: comentário que dizia "comprovantes do NoSQL"
-- ============================================================================

COMMENT ON COLUMN catalogo.modelo.versao IS
  'Versão de negócio (1-999). A chave (id_modelo, versao) é a referência gravada em comprovantes.comprovante e nunca muda depois de publicada.';

COMMIT;