-- v1.0.09.-varias-versoes-ativas-e-publicacao.sql
-- Change gestao-comprovantescommand-publicacao-clone (design D1):
--   1. remove o índice único parcial uk_modelo_ativo: um id_modelo pode ter VÁRIAS versões ATIVO;
--   2. concede UPDATE (situacao) nos dois templates à catalogo_escrita, usado pela publicação do modelo.
--
-- Por que a regra mudou: o dono do produto decidiu que publicar não inativa a versão anterior. Não
-- existe mais "a versão vigente" de um id_modelo: quem emite comprovante informa (id_modelo, versao).
-- Com uk_modelo_ativo mantido, a segunda publicação do mesmo código falharia, por isso o índice sai.
--
-- Nenhum trigger novo: a regra "só RASCUNHO -> PUBLICADO" fica na aplicação de escrita (mesma decisão
-- da v1.0.08 para o INSERT de template). Os triggers da v1.0.05 continuam barrando a edição de template
-- de modelo publicado.
--
-- Risco aceito: a catalogo_escrita passa a poder voltar um template de PUBLICADO para RASCUNHO por SQL.
-- O verificador (verificar-catalogo.sql) confere a invariante "modelo publicado => templates PUBLICADO".
--
-- Não há índice novo para max(versao) por id_modelo: a PK (id_modelo, versao) já atende essa consulta.
--
-- Tudo numa transação só: se qualquer passo falhar, nada fica aplicado.

BEGIN;

-- ============================================================================
-- 1. Várias versões ATIVO por id_modelo
-- ============================================================================

DROP INDEX catalogo.uk_modelo_ativo;

COMMENT ON COLUMN catalogo.modelo.situacao IS
  'RASCUNHO = em construção; ATIVO = publicado e disponível para emissão de comprovante (um id_modelo pode ter várias versões ATIVO; quem emite informa (id_modelo, versao)); INATIVO = publicado e retirado. ATIVO e INATIVO são imutáveis (só situacao muda).';

-- ============================================================================
-- 2. Publicação do modelo marca os templates como PUBLICADO
-- A coluna situacao é a única dos templates que a escrita pode alterar. Só a transição
-- RASCUNHO -> PUBLICADO é feita pela aplicação; o banco não impõe essa regra (risco aceito, ver topo).
-- ============================================================================

GRANT UPDATE (situacao) ON catalogo.template_estrutural, catalogo.template_variavel TO catalogo_escrita;

COMMIT;
