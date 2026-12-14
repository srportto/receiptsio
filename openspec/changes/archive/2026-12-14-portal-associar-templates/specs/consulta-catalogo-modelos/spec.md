## MODIFIED Requirements

### Requirement: Listagem de templates
`GET /templates-estruturais` e `GET /templates-variaveis` SHALL devolver `{ items, pagination }` com os templates do tipo, em ordem fixa (`nome` crescente sem distinguir maiúsculas, depois `idTemplate` crescente). Cada item MUST conter `idTemplate`, `nome`, `descricao` (nula quando ausente), `situacao` (`RASCUNHO` ou `PUBLICADO`), `quantidadeCampos`, `quantidadeModelosQueUsam` (modelos de qualquer situação que referenciam o template), `possuiIndexador1` (se há campo na posição de indexador 1; sempre nulo nos templates variáveis) e `dataHoraAtualizacao`. As listagens SHALL aceitar os filtros opcionais `situacao` e `nome` (contém, sem distinguir maiúsculas, `%` e `_` literais), combináveis por E lógico, e a mesma paginação da listagem de modelos.

#### Scenario: Rascunhos estruturais do seed
- **WHEN** o cliente chama `GET /templates-estruturais?situacao=RASCUNHO`
- **THEN** recebe `Estrutura Boleto v2 (rascunho)` e `Estrutura PIX v3 (rascunho)`, nessa ordem, todos com `situacao = RASCUNHO`

#### Scenario: Quantidade de campos
- **WHEN** o cliente lista os templates estruturais e o template `Estrutura PIX v3 (rascunho)` tem 4 associações
- **THEN** o item desse template traz `quantidadeCampos = 4`

#### Scenario: Template sem campos
- **WHEN** existe um template variável criado sem nenhuma associação
- **THEN** o item dele aparece na listagem com `quantidadeCampos = 0`

#### Scenario: Filtro por nome
- **WHEN** o cliente chama `GET /templates-variaveis?nome=pix`
- **THEN** recebe só templates variáveis cujo nome contém `pix`, em qualquer situação

#### Scenario: Uso do template
- **WHEN** o cliente lista os templates estruturais, e o do `COMPPIX` v2 também é referenciado por um rascunho de `COMPDOC`
- **THEN** o item desse template traz `quantidadeModelosQueUsam = 2`

#### Scenario: Template sem uso
- **WHEN** existe um template que nenhum modelo referencia
- **THEN** o item dele traz `quantidadeModelosQueUsam = 0`

#### Scenario: Indexador 1
- **WHEN** o cliente lista os templates estruturais com o seed carregado
- **THEN** `Estrutura PIX v3 (rascunho)` traz `possuiIndexador1 = true` e `Estrutura Boleto v2 (rascunho)` traz `possuiIndexador1 = false`

#### Scenario: Indexador em template variável
- **WHEN** o cliente lista os templates variáveis
- **THEN** todos os itens trazem `possuiIndexador1` nulo
