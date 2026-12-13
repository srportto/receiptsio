## 1. Contrato

- [ ] 1.1 Escrever no `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` as rotas `GET /campos`, `GET /templates-estruturais`, `GET /templates-variaveis`, `GET /templates-estruturais/{idTemplate}` e `GET /templates-variaveis/{idTemplate}`, com os schemas `CampoResumo`, `PaginaCampos`, `TemplateResumo`, `PaginaTemplates`, `ModeloReferencia`, `TemplateEstruturalDetalhe` e `TemplateVariavelDetalhe` (design D7), os parâmetros e os exemplos do seed. Nenhum schema existente muda. Prova: o `ContratoOpenApiTest` atual continua verde (`mvn -q test -Dtest=ContratoOpenApiTest`) e um teste novo valida um exemplo de cada schema novo e rejeita um corpo com `situacao = ATIVO` em `TemplateResumo`.

## 2. Domínio e aplicação (TDD: teste falhando primeiro)

- [ ] 2.1 Tipos `FiltroCampos` (`nome` 1 a 100, `tipoDado`) e `FiltroTemplates` (`situacao` de template, `nome`), reaproveitando `PageRequest` e o acúmulo de erros de `Validacao`. Prova: testes de unidade para `tipoDado` desconhecido, `situacao = ATIVO`, `nome` vazio e com 101 caracteres, e vários erros juntos.
- [ ] 2.2 Modelos de leitura (`CampoResumo`, `TemplateResumo`, `TemplateDetalhe` com `modelosQueUsam`) e portas `CatalogoCampos` e `CatalogoTemplates`. Casos de uso `ListarCampos`, `ListarTemplates` e `DetalharTemplate` (404 como exceção de domínio). Prova: testes de unidade dos casos de uso com a porta simulada (filtro repassado e template ausente vira `TemplateNaoEncontradoException`).

## 3. Adaptador de persistência

- [ ] 3.1 Listagem de campos com filtro `nome` escapado (D3), `tipoDado`, ordem fixa e `count(*)` na mesma transação `readOnly`. Prova: teste de integração (Testcontainers, seed real) para sem filtro, `nome=PIX`, `tipoDado=DECIMAL`, `nome=%` (nenhum resultado) e página além da última.
- [ ] 3.2 Listagem de templates (os dois tipos) com `quantidadeCampos` por subconsulta (D2), filtros e ordem fixa. Prova: teste de integração com `situacao=RASCUNHO` (os dois rascunhos estruturais do seed, em ordem), contagem igual a `SELECT count(*)` direto na associação e template criado sem campos com contagem 0.
- [ ] 3.3 Detalhe de template com os campos em `ordem` e `modelosQueUsam` (teto de D5). Prova: teste de integração com o estrutural do `COMPPIX` v2 (`[{COMPPIX, 2, ATIVO}]`), template órfão (lista vazia), id de outro tipo (vazio, portanto 404) e `EXPLAIN` da consulta de `modelosQueUsam` usando `ix_modelo_template_*` (saída lida).

## 4. API REST

- [ ] 4.1 Controllers das cinco rotas, com conversão para camelCase e validação antes do banco. Prova: testes de API para cada cenário da spec `consulta-catalogo-modelos` desta change, incluindo 400 de `idTemplate` não UUID sem consultar o banco e 405 em métodos de escrita.
- [ ] 4.2 Estender o teste de contrato para que toda resposta dos testes de API das rotas novas valide contra o `openapi.yaml`. Prova: teste verde. Prova negativa: renomear temporariamente `quantidadeCampos` no mapeamento faz o teste falhar (depois revertido).
- [ ] 4.3 Comportamento sob falha nas rotas novas: banco parado responde 503 com `Retry-After`, e um erro inesperado responde 500 sem vazamento. Prova: os testes existentes de banco fora do ar e de erro inesperado são parametrizados para incluir `GET /campos` e `GET /templates-estruturais/{id}`.

## 5. Documentação e ponta a ponta

- [ ] 5.1 Atualizar `docs/contratos-rest/gestao-comprovantesquery/README.md` (tabela de operações) e o `README.md` da aplicação. Adicionar à coleção Bruno requisições para as cinco rotas, com testes (ids de template descobertos pela listagem). Prova: execução da coleção com banco e aplicação de pé, todas as requisições verdes e saída lida. Sem o CLI do Bruno, as mesmas chamadas via `curl`, com a saída registrada.
- [ ] 5.2 Atualizar `IMPLEMENTACAO_SUMARIO.md`.

## 6. Auditoria

- [ ] 6.1 Auditoria do `java-revisor` (modo `auditoria`) sobre as mudanças em `apps/gestao-comprovantesquery`, com veredicto APROVADO. Prova: relatório do agent; pendências corrigidas e a auditoria repetida até APROVADO.
