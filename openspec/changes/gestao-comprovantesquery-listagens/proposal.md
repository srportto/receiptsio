## Why

O portal web de gestão do catálogo (change `gestao-comprovantesweb`) precisa que a pessoa **escolha campos** ao
montar um template e **encontre templates** (inclusive rascunhos que ficaram sem modelo). Hoje a
`gestao-comprovantesquery` só lista e detalha modelos, e o command só consulta campo e template por id. Sem uma
listagem de campos, associar campo a template exige saber o `idCampo` de cor, o que bloqueia a tela. A decisão do
projeto é que toda consulta do portal venha da query.

## What Changes

- `GET /campos`: listagem paginada de campos, com filtros opcionais `nome` (contém, sem distinguir maiúsculas) e
  `tipoDado`.
- `GET /templates-estruturais` e `GET /templates-variaveis`: listagem paginada de templates, com filtros opcionais
  `situacao` e `nome`. Cada item traz a quantidade de campos associados.
- `GET /templates-estruturais/{idTemplate}` e `GET /templates-variaveis/{idTemplate}`: detalhe do template com os
  campos (em `ordem`) e os modelos que o referenciam (`modelosQueUsam`). Na prática a tela só mostra isso como
  aviso, porque o clone copia templates (ver `gestao-comprovantescommand-publicacao-clone`), mas o N:N continua
  existindo no banco.
- Contrato `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` ganha as rotas e os schemas. Mudança só
  **aditiva**: as rotas e os schemas existentes não mudam.
- A coleção Bruno da query ganha requisições para as novas rotas.

Critérios observáveis (DoR):
- Com o seed carregado, `GET /campos?nome=pix` devolve `chave_pix_recebedor`; `GET /campos?tipoDado=DECIMAL`
  devolve só campos `DECIMAL`.
- `GET /templates-estruturais?situacao=RASCUNHO` devolve os rascunhos do seed (`Estrutura PIX v3 (rascunho)`,
  `Estrutura Boleto v2 (rascunho)`), cada um com `quantidadeCampos`.
- `GET /templates-estruturais/{id}` do template do `COMPPIX` v2 traz `modelosQueUsam = [{COMPPIX, 2, ATIVO}]`.
- Toda resposta valida contra o `openapi.yaml` (teste de contrato existente estendido).

Limites de carga e recuperação: herdam os da query (pool, `statement_timeout`, teto de 100 itens por página,
503 com `Retry-After`). Tráfego administrativo, poucas pessoas; catálogo de centenas a poucos milhares de campos e
templates.

## Fora de escopo

- Detalhe de campo com "onde é usado" e `GET /campos/{idCampo}` na query (o command já tem a consulta por id).
- Busca textual por descrição de modelo e agrupamento de versões por `idModelo` na listagem de modelos.
- Paginação por cursor, ordenação customizada.
- Qualquer escrita, CORS, autenticação, autorização.
- `ETag` na query: a visão editável (com `ETag`) continua no command.

## Capabilities

### New Capabilities
<!-- nenhuma: as rotas novas pertencem à capacidade de consulta existente -->

### Modified Capabilities
- `consulta-catalogo-modelos`: ganha listagem de campos, listagem e detalhe de templates, e as regras de
  validação dos novos parâmetros.

## Impact

- `apps/gestao-comprovantesquery`: novos casos de uso, portas de saída e consultas JDBC; controllers novos;
  testes de API, de contrato e de persistência.
- `docs/contratos-rest/gestao-comprovantesquery/` (`openapi.yaml`, `README.md`, `bruno/`).
- Banco: nenhuma migration. As consultas leem `catalogo.campo`, `catalogo.template_*`, `catalogo.template_*_campo`
  e `catalogo.modelo` com a role `catalogo_leitura`, que já tem `SELECT`.
- Consumidor: `gestao-comprovantesweb`.
