# consulta-catalogo-modelos Specification

## Purpose
TBD - created by archiving change gestao-comprovantesquery. Update Purpose after archive.
## Requirements
### Requirement: Contrato REST como fonte da verdade
O contrato da API SHALL estar em `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` (OpenAPI 3.1), e a aplicação MUST NOT conter anotações OpenAPI. Toda resposta de sucesso e de erro MUST ser válida contra os schemas desse arquivo.

#### Scenario: Resposta válida contra o contrato
- **WHEN** a listagem e o detalhe de modelos, a listagem de campos e a listagem e o detalhe dos dois tipos de template são consultados com dados do seed
- **THEN** o corpo de cada resposta valida contra os schemas `PaginaModelos`, `ModeloDetalhe`, `PaginaCampos`, `PaginaTemplates`, `TemplateEstruturalDetalhe` e `TemplateVariavelDetalhe` do `openapi.yaml`

#### Scenario: Aplicação sem anotações de contrato
- **WHEN** se procura `io.swagger` ou `springdoc` no código e nas dependências da aplicação
- **THEN** não há nenhuma ocorrência

### Requirement: Listagem simples de modelos
`GET /modelos` SHALL devolver `{ items, pagination }` com os modelos em ordem fixa (`idModelo` crescente, `versao` decrescente). Cada item MUST conter `idModelo`, `versao`, `descricao`, `situacao` e `dataHoraAtualizacao`. Sem nenhum filtro, MUST listar modelos de todas as situações.

#### Scenario: Sem filtros
- **WHEN** o cliente chama `GET /modelos` com o seed carregado
- **THEN** recebe 200 com os modelos de todas as situações (ATIVO, INATIVO e RASCUNHO) na ordem fixa

#### Scenario: Banco sem modelos
- **WHEN** não há modelo que atenda ao filtro
- **THEN** recebe 200 com `items` vazio e `pagination.totalElements` igual a 0 e `totalPages` igual a 0

### Requirement: Filtros opcionais da listagem
A listagem SHALL aceitar os parâmetros opcionais `situacao` (`RASCUNHO`, `ATIVO` ou `INATIVO`), `idModelo` e `versao`, combináveis por E lógico. A ausência de um parâmetro MUST NOT restringir o resultado por ele.

#### Scenario: Somente ativos
- **WHEN** o cliente chama `GET /modelos?situacao=ATIVO`
- **THEN** todos os itens têm `situacao` igual a `ATIVO`

#### Scenario: Somente rascunhos
- **WHEN** o cliente chama `GET /modelos?situacao=RASCUNHO`
- **THEN** todos os itens têm `situacao` igual a `RASCUNHO`

#### Scenario: Por modelo sem versão
- **WHEN** o cliente chama `GET /modelos?idModelo=COMPPIX`
- **THEN** recebe todas as versões de `COMPPIX`, em qualquer situação

#### Scenario: Por modelo e versão
- **WHEN** o cliente chama `GET /modelos?idModelo=COMPPIX&versao=2`
- **THEN** recebe no máximo um item, o de `COMPPIX` versão 2

#### Scenario: Filtros combinados
- **WHEN** o cliente chama `GET /modelos?idModelo=COMPBOL&situacao=RASCUNHO`
- **THEN** recebe apenas os rascunhos de `COMPBOL`

### Requirement: Paginação por offset
A listagem SHALL paginar por offset com `page` (inteiro a partir de 1, padrão 1) e `size` (de 1 a 100, padrão 20), e MUST devolver o objeto `pagination` com `page`, `size`, `totalElements` e `totalPages`. Uma página além da última MUST devolver `items` vazio, com 200.

#### Scenario: Valores padrão
- **WHEN** o cliente chama `GET /modelos` sem `page` nem `size`
- **THEN** `pagination.page` é 1 e `pagination.size` é 20

#### Scenario: Segunda página
- **WHEN** existem 3 modelos e o cliente chama `GET /modelos?page=2&size=2`
- **THEN** `items` tem 1 elemento, `pagination.totalElements` é 3 e `pagination.totalPages` é 2

#### Scenario: Página além da última
- **WHEN** o cliente chama `GET /modelos?page=99`
- **THEN** recebe 200 com `items` vazio e `totalElements` com o total real

### Requirement: Detalhe do modelo com seus campos
`GET /modelos/{idModelo}/versoes/{versao}` SHALL devolver o modelo (qualquer situação) com `templateEstrutural` e `templateVariavel`. Cada um é `null` quando o modelo `RASCUNHO` ainda não tem aquele template; quando presente, traz `idTemplate`, `nome`, `situacao` (`RASCUNHO` ou `PUBLICADO`) e `campos` ordenados por `ordem`. Cada campo MUST conter `idCampo`, `nomeCampo`, `tipoDado`, `ordem`, `aceitaNuloVazio`, `descricaoCampoTemplate`, `descricaoBase` e `descricaoEfetiva`; os campos estruturais MUST conter também `posicaoIndexador` (nulo quando não é indexador).

#### Scenario: Modelo ativo com indexadores
- **WHEN** o cliente detalha `COMPTED` versão 1 (ATIVO, 5 indexadores do seed)
- **THEN** `templateEstrutural.campos` contém exatamente 5 campos com `posicaoIndexador` de 1 a 5 e os dois templates têm `situacao = PUBLICADO`

#### Scenario: Rascunho
- **WHEN** o cliente detalha `COMPBOL` versão 2 (RASCUNHO)
- **THEN** recebe 200 com `situacao` igual a `RASCUNHO`, templates com `situacao = RASCUNHO` e nenhum campo com `posicaoIndexador` igual a 1

#### Scenario: Rascunho sem templates
- **WHEN** o cliente detalha um modelo `RASCUNHO` criado sem templates
- **THEN** recebe 200 com `templateEstrutural` e `templateVariavel` nulos

#### Scenario: Campos ordenados e sem duplicação
- **WHEN** o cliente detalha qualquer modelo do seed
- **THEN** os campos de cada template vêm em `ordem` crescente e a quantidade bate com a da view `catalogo.vw_modelo_completo`

#### Scenario: Descrição efetiva
- **WHEN** um campo tem `descricaoCampoTemplate` nula
- **THEN** `descricaoEfetiva` é igual a `descricaoBase`

#### Scenario: Modelo inexistente
- **WHEN** o cliente detalha `COMPPIX` versão 999
- **THEN** recebe 404 `application/problem+json`

### Requirement: Validação dos parâmetros
A API SHALL rejeitar com 400 `application/problem+json`, listando cada parâmetro inválido em `errors`, `situacao` fora do conjunto, `idModelo` fora de `^[A-Z0-9_]{1,10}$`, `versao` fora de 1 a 999, `page` menor que 1 e `size` fora de 1 a 100, tanto na query quanto no path. A validação MUST ocorrer antes de qualquer consulta ao banco.

#### Scenario: Situação desconhecida
- **WHEN** o cliente chama `GET /modelos?situacao=XYZ`
- **THEN** recebe 400 com `errors` contendo o parâmetro `situacao`

#### Scenario: Tamanho acima do teto
- **WHEN** o cliente chama `GET /modelos?size=500`
- **THEN** recebe 400 com `errors` contendo o parâmetro `size`

#### Scenario: Vários erros juntos
- **WHEN** o cliente chama `GET /modelos?situacao=XYZ&size=500`
- **THEN** `errors` lista `situacao` e `size`

#### Scenario: Path inválido
- **WHEN** o cliente chama `GET /modelos/comppix/versoes/0`
- **THEN** recebe 400 com `errors` contendo `idModelo` e `versao`, sem consultar o banco

### Requirement: Somente leitura garantida pelo banco
A aplicação SHALL conectar ao banco exclusivamente com a role `catalogo_leitura` e MUST NOT expor nenhum método HTTP de escrita. Mesmo que uma escrita fosse tentada, o banco MUST rejeitá-la.

#### Scenario: Métodos de escrita não existem
- **WHEN** o cliente envia `POST`, `PUT`, `PATCH` ou `DELETE` a `/modelos`
- **THEN** recebe 405 `application/problem+json`

#### Scenario: Role rejeita escrita
- **WHEN** um teste abre a conexão da aplicação e executa `INSERT`, `UPDATE` e `DELETE` em `catalogo.modelo`
- **THEN** cada comando falha com `insufficient_privilege` (SQLSTATE 42501)

### Requirement: Indisponibilidade e erros inesperados
A API SHALL responder 503 `application/problem+json` com `Retry-After` quando o banco estiver indisponível, o pool esgotar ou a consulta exceder o tempo limite, e 500 `application/problem+json` para falha inesperada. Nenhuma resposta MUST expor SQL, nome de tabela, stack trace ou credencial.

#### Scenario: Banco indisponível
- **WHEN** o banco está parado e o cliente chama `GET /modelos`
- **THEN** recebe 503 com `Retry-After` e sem detalhe interno no corpo

#### Scenario: Consulta acima do tempo limite
- **WHEN** a consulta excede o tempo limite configurado
- **THEN** recebe 503 em até o tempo limite somado a uma folga pequena, e a conexão é devolvida ao pool

#### Scenario: Falha inesperada
- **WHEN** ocorre uma exceção não prevista
- **THEN** recebe 500 com `title` genérico, e o detalhe vai apenas para o log

### Requirement: Sem segurança embutida
A aplicação MUST NOT depender de Spring Security nem implementar autenticação, autorização ou CORS; esses controles pertencem à camada web e ao gateway.

#### Scenario: Dependências
- **WHEN** se inspeciona o `pom.xml` e o classpath de execução
- **THEN** não há `spring-boot-starter-security` nem `spring-security-*`

### Requirement: Disponibilidade e configuração externa
A aplicação SHALL expor `GET /disponibilidade` (rota padrão do catálogo) e ler host, porta, nome do banco, usuário e senha do ambiente (`.env` da raiz), sem valores fixos no código ou em arquivos versionados.

#### Scenario: Aplicação saudável
- **WHEN** o banco responde
- **THEN** `GET /disponibilidade` devolve 200

#### Scenario: Senha ausente
- **WHEN** a variável da senha da role `catalogo_leitura` não está definida
- **THEN** a aplicação falha na subida com mensagem que nomeia a variável, sem imprimir valores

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

