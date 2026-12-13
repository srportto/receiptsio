## Context

A `gestao-comprovantesquery` já está de pé (hexagonal, `JdbcClient`, role `catalogo_leitura`, contrato OpenAPI 3.1
validado por teste, limites de pool e prazo). Hoje ela tem só duas rotas, ambas de modelo. O portal web
(`gestao-comprovantesweb`) precisa de três telas de leitura novas:

```
 Editor de template ──► "adicionar campo"   ──► GET /campos?nome=&tipoDado=
 Lista de templates ──► órfãos e rascunhos   ──► GET /templates-*?situacao=&nome=
 Detalhe do template ─► campos + "usado por" ──► GET /templates-*/{id}
```

Fatos do banco que moldam o desenho:
- `catalogo.campo`: único por `(lower(nome_campo), tipo_dado)`. Centenas de linhas no horizonte.
- `catalogo.template_estrutural` e `catalogo.template_variavel` têm `situacao` (v1.0.08), `nome_template` e `descricao`.
- `catalogo.template_*_campo` tem PK `(id_template_*, id_campo)`, o que serve à contagem por template.
- `catalogo.modelo` tem índices nas duas FKs de template, o que serve a `modelosQueUsam`.
- O command e a query leem o mesmo banco: o que o command grava aparece na query na hora.

## Goals / Non-Goals

**Goals:**
- Três consultas novas (campos, templates, detalhe de template), no mesmo estilo e com os mesmos limites das
  rotas existentes.
- Contrato aditivo, sem quebrar os consumidores atuais.

**Non-Goals:**
- `ETag` ou versão técnica na query (D4).
- Busca textual com índice (`pg_trgm`) ou ordenação escolhida pelo cliente.
- Migrations: nenhuma tabela, índice ou grant novo.

## Decisions

### D1. Mesma arquitetura e mesma fonte: tabelas, não `vw_modelo_completo`
Novos casos de uso `ListarCampos`, `ListarTemplates` (parametrizado pelo tipo) e `DetalharTemplate`, com portas
de saída `CatalogoCampos` e `CatalogoTemplates` e adaptadores JDBC. As listagens leem as tabelas diretamente. O
detalhe do template monta os campos com o mesmo `JOIN` campo ↔ associação que a view usa, ordenado por `ordem`.
*Alternativa:* uma view `vw_template_completo`. Descartada: exigiria migration (e grant) para um SQL que fica
legível e testado no adaptador. Se o cache um dia precisar dele, a view entra numa change própria.

### D2. Contagem de campos por subconsulta correlata
`quantidadeCampos` = `(SELECT count(*) FROM template_*_campo WHERE id_template_* = t.id_template_*)`, que usa o
prefixo da PK. Só roda para as até 100 linhas da página.
*Alternativa:* `LEFT JOIN ... GROUP BY`. Equivalente aqui, mas a subconsulta mantém o `count(*)` total da
paginação simples.

### D3. Filtro `nome` com `ILIKE` escapado, sem índice
`lower(nome) LIKE '%' || :termo || '%' ESCAPE '\'`, em que o adaptador escapa `\`, `%` e `_` antes de ligar o
parâmetro. A forma do SQL é fixa: nada da entrada é concatenado. Com centenas ou poucos milhares de linhas, o
*seq scan* fica abaixo de 1 ms.
*Alternativa:* índice GIN `pg_trgm`. Descartada por proporcionalidade. Gatilho de revisão: `EXPLAIN ANALYZE` da
listagem acima de 50 ms ou catálogo acima de ~50 mil campos.

### D4. A query não expõe `ETag`
O detalhe do template na query serve para **exibir**. Para editar, o portal abre a visão editável do command
(`GET /templates-*/{id}`), que devolve o `ETag` exigido no `If-Match`. Assim o contrato de leitura não fica preso
ao protocolo de concorrência da escrita, e a regra "toda consulta vem da query" vale para as telas de leitura.
*Alternativa:* incluir `dataVersion` no detalhe da query. Descartada: duplicaria o controle de concorrência em
dois contratos e induziria o cliente a montar `If-Match` a partir de uma leitura que não é a do recurso editável.

### D5. `modelosQueUsam` sem paginação
Na prática, um template é usado por um ou dois modelos, porque o clone copia templates. A lista vem inteira,
limitada por segurança a 200 itens (`LIMIT 201`; acima disso, 200 itens e `modelosQueUsamTruncado = true`).
*Alternativa:* rota paginada `GET /templates-*/{id}/modelos`. Descartada por ora. Gatilho: aparecer template com
mais de 200 modelos.

### D6. Limites herdados
Mesmo pool, `queryTimeout` e prazo da transação (5 s) e o mesmo teto de `size` (100). A listagem roda duas
consultas (página e `count`) na mesma transação `readOnly`, como a de modelos. Erros: os mesmos mapeamentos (400
com `errors[]`, 404, 503 com `Retry-After`, 500 genérico).

### D7. Contrato e prova
Os schemas novos (`CampoResumo`, `PaginaCampos`, `TemplateResumo`, `PaginaTemplates`, `ModeloReferencia`,
`TemplateEstruturalDetalhe`, `TemplateVariavelDetalhe`) entram no `openapi.yaml`. O `ContratoOpenApiTest`
existente passa a validar as rotas novas. Testes de API sobre o seed real (Testcontainers), como nas rotas
atuais.

## Risks / Trade-offs

- [Nome do schema `TemplateEstrutural` já existe (nullable, embutido no detalhe de modelo)] → os schemas novos
  usam o sufixo `Detalhe`. Os existentes não mudam, o que evita quebrar o contrato.
- [O filtro `nome` sem índice degrada num catálogo grande] → gatilho em D3.
- [`modelosQueUsam` grande] → teto e sinalização em D5.
- [Páginas e totais podem divergir sob escrita concorrente] → aceito, como na listagem de modelos.

## Migration Plan

Sem migration. Publicar a versão nova da aplicação. Rollback: voltar a versão anterior (as rotas novas somem e
nada no banco muda). O contrato só ganha rotas, então os consumidores atuais não são afetados.

## Open Questions

- Nenhuma que bloqueie. A ordem padrão das listagens (por nome) pode ser revista depois de usar o portal.
