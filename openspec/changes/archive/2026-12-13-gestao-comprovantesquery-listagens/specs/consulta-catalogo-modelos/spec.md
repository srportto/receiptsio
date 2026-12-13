## MODIFIED Requirements

### Requirement: Contrato REST como fonte da verdade
O contrato da API SHALL estar em `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` (OpenAPI 3.1), e a aplicação MUST NOT conter anotações OpenAPI. Toda resposta de sucesso e de erro MUST ser válida contra os schemas desse arquivo.

#### Scenario: Resposta válida contra o contrato
- **WHEN** a listagem e o detalhe de modelos, a listagem de campos e a listagem e o detalhe dos dois tipos de template são consultados com dados do seed
- **THEN** o corpo de cada resposta valida contra os schemas `PaginaModelos`, `ModeloDetalhe`, `PaginaCampos`, `PaginaTemplates`, `TemplateEstruturalDetalhe` e `TemplateVariavelDetalhe` do `openapi.yaml`

#### Scenario: Aplicação sem anotações de contrato
- **WHEN** se procura `io.swagger` ou `springdoc` no código e nas dependências da aplicação
- **THEN** não há nenhuma ocorrência

## ADDED Requirements

### Requirement: Listagem de campos
`GET /campos` SHALL devolver `{ items, pagination }` com os campos do catálogo, em ordem fixa (`nomeCampo` crescente sem distinguir maiúsculas, depois `tipoDado` crescente, depois `idCampo` crescente). Cada item MUST conter `idCampo`, `nomeCampo`, `tipoDado`, `descricaoBase` (nulo quando ausente) e `dataHoraAtualizacao`. A listagem SHALL aceitar os filtros opcionais `nome` (o `nomeCampo` contém o texto, sem distinguir maiúsculas; `%` e `_` são tratados como caracteres literais) e `tipoDado` (igualdade), combináveis por E lógico. A paginação MUST seguir as mesmas regras da listagem de modelos (`page` a partir de 1, padrão 1; `size` de 1 a 100, padrão 20).

#### Scenario: Todos os campos
- **WHEN** o cliente chama `GET /campos?size=100` com o seed carregado
- **THEN** recebe 200 com todos os campos do seed em ordem de `nomeCampo`, e `pagination.totalElements` igual ao total de linhas de `catalogo.campo`

#### Scenario: Filtro por parte do nome
- **WHEN** o cliente chama `GET /campos?nome=PIX`
- **THEN** recebe `chave_pix_recebedor` e nenhum campo cujo nome não contenha `pix`

#### Scenario: Filtro por tipo
- **WHEN** o cliente chama `GET /campos?tipoDado=DECIMAL`
- **THEN** todos os itens têm `tipoDado` igual a `DECIMAL`

#### Scenario: Curinga tratado como literal
- **WHEN** o cliente chama `GET /campos?nome=%25`
- **THEN** recebe 200 apenas com campos cujo nome contém o caractere `%` (nenhum no seed), e não a lista inteira

#### Scenario: Nenhum campo no filtro
- **WHEN** nenhum campo atende ao filtro
- **THEN** recebe 200 com `items` vazio, `totalElements` 0 e `totalPages` 0

### Requirement: Listagem de templates
`GET /templates-estruturais` e `GET /templates-variaveis` SHALL devolver `{ items, pagination }` com os templates do tipo, em ordem fixa (`nome` crescente sem distinguir maiúsculas, depois `idTemplate` crescente). Cada item MUST conter `idTemplate`, `nome`, `descricao` (nula quando ausente), `situacao` (`RASCUNHO` ou `PUBLICADO`), `quantidadeCampos` e `dataHoraAtualizacao`. As listagens SHALL aceitar os filtros opcionais `situacao` e `nome` (contém, sem distinguir maiúsculas, `%` e `_` literais), combináveis por E lógico, e a mesma paginação da listagem de modelos.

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

### Requirement: Detalhe do template com campos e modelos que o usam
`GET /templates-estruturais/{idTemplate}` e `GET /templates-variaveis/{idTemplate}` SHALL devolver o template (`idTemplate`, `nome`, `descricao`, `situacao`, `dataHoraCriacao`, `dataHoraAtualizacao`), a lista `campos` em `ordem` crescente, com o mesmo formato de campo do detalhe de modelo (`CampoEstrutural` com `posicaoIndexador`, `CampoVariavel` sem ele), e a lista `modelosQueUsam` com `idModelo`, `versao` e `situacao` de cada modelo que referencia o template, em ordem `idModelo` crescente e `versao` decrescente. A resposta MUST NOT trazer `ETag` nem versão técnica do recurso: a visão editável fica na aplicação de escrita. Template inexistente MUST responder 404.

#### Scenario: Template publicado de um modelo ativo
- **WHEN** o cliente detalha o template estrutural do `COMPPIX` v2
- **THEN** recebe 200 com `situacao = PUBLICADO`, os campos em ordem e `modelosQueUsam = [{ idModelo: COMPPIX, versao: 2, situacao: ATIVO }]`

#### Scenario: Template órfão
- **WHEN** o cliente detalha um template que nenhum modelo referencia
- **THEN** recebe 200 com `modelosQueUsam` vazio

#### Scenario: Template inexistente
- **WHEN** o cliente detalha um `idTemplate` que não existe
- **THEN** recebe 404 `application/problem+json`

#### Scenario: Tipo errado
- **WHEN** o cliente chama `GET /templates-variaveis/{idTemplate}` com o id de um template estrutural
- **THEN** recebe 404

### Requirement: Validação dos parâmetros das listagens de campos e templates
As rotas de campos e templates SHALL rejeitar com 400 `application/problem+json`, listando cada parâmetro inválido em `errors` e sem consultar o banco: `tipoDado` fora do domínio (`TEXTO`, `INTEIRO`, `DECIMAL`, `DATA`, `DATA_HORA`, `BOOLEANO`, `UUID`), `situacao` de template fora de `RASCUNHO`/`PUBLICADO`, `nome` vazio, com mais de 100 caracteres ou com caractere de controle, `page` menor que 1, `size` fora de 1 a 100 e `idTemplate` no path que não seja UUID.

#### Scenario: Tipo de dado desconhecido
- **WHEN** o cliente chama `GET /campos?tipoDado=MOEDA`
- **THEN** recebe 400 com `errors` contendo `tipoDado`

#### Scenario: Situação de modelo usada em template
- **WHEN** o cliente chama `GET /templates-estruturais?situacao=ATIVO`
- **THEN** recebe 400 com `errors` contendo `situacao`

#### Scenario: Vários erros juntos
- **WHEN** o cliente chama `GET /campos?tipoDado=MOEDA&size=500`
- **THEN** `errors` lista `tipoDado` e `size`

#### Scenario: Id de template inválido
- **WHEN** o cliente chama `GET /templates-estruturais/abc`
- **THEN** recebe 400 com `errors` contendo `idTemplate`

#### Scenario: Nome com caractere de controle
- **WHEN** o cliente chama `GET /campos?nome=%00`
- **THEN** recebe 400 com `errors` contendo `nome`
