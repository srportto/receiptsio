# consulta-comprovantes Specification

## Purpose
Especifica a consulta dos comprovantes emitidos pela API de leitura: listagem paginada, com filtros pelos indexadores e itens autocontidos.
## Requirements
### Requirement: Contrato REST como fonte da verdade
O contrato da consulta SHALL estar em `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` (OpenAPI 3.1), e a aplicação MUST NOT conter anotações OpenAPI. Toda resposta MUST ser válida contra os schemas desse arquivo, e erros MUST seguir RFC 9457 (`application/problem+json`).

#### Scenario: Resposta válida contra o contrato
- **WHEN** a listagem é consultada com e sem filtros e os erros são provocados com parâmetros inválidos do seed
- **THEN** o corpo de cada resposta valida contra os schemas do `openapi.yaml` (página de comprovantes e `ProblemDetails`)

#### Scenario: Aplicação sem anotações de contrato
- **WHEN** se procura `io.swagger` ou `springdoc` no código e nas dependências da aplicação
- **THEN** não há nenhuma ocorrência

### Requirement: Propriedades JSON em camelCase e entrada estrita
Todo nome de propriedade nos corpos de resposta SHALL seguir camelCase (`^[a-z][a-zA-Z0-9]*$`), por exemplo `idModelo`, `idComprovante`, `dataHoraEmissao`, `totalElements`. Nomes em `snake_case` do banco MUST ser convertidos no adaptador e MUST NOT aparecer no contrato. Parâmetro de query desconhecido SHALL ser rejeitado com 400.

#### Scenario: Item da listagem sem snake_case
- **WHEN** a listagem retorna ao menos um comprovante
- **THEN** todas as propriedades dos itens e da paginação seguem camelCase, sem nenhum nome em `snake_case`

### Requirement: Listagem com filtros por indexador
`GET /comprovantes` SHALL retornar comprovantes emitidos, com filtros opcionais `indexador1` até `indexador5`, combinados por E. A ausência de um filtro não restringe aquele indexador. A comparação SHALL ser igualdade de texto exato contra o valor persistido na posição correspondente. Filtro vazio ou só com espaços, filtro com o caractere U+0000, parâmetro informado mais de uma vez e parâmetro com codificação inválida MUST responder 400; nenhum deles MUST resultar em 500 nem em lista vazia.

#### Scenario: Listagem sem filtros
- **WHEN** a listagem é consultada sem nenhum filtro
- **THEN** recebe 200 com todos os comprovantes paginados

#### Scenario: Filtro único por indexador
- **WHEN** a listagem é consultada com `indexador2=<valor>` de um modelo que tem indexador na posição 2
- **THEN** recebe 200 apenas com comprovantes cujo indexador da posição 2 é exatamente esse valor

#### Scenario: Filtros combinados
- **WHEN** a listagem é consultada com `indexador1` e `indexador3` preenchidos
- **THEN** recebe 200 apenas com comprovantes que satisfazem os dois filtros ao mesmo tempo

#### Scenario: Sem correspondência
- **WHEN** a listagem é consultada com um filtro que não corresponde a nenhum comprovante
- **THEN** recebe 200 com `items` vazio e `totalElements` igual a 0

#### Scenario: Filtro com caractere nulo
- **WHEN** a listagem é consultada com `indexador2=%00`
- **THEN** recebe 400 com `errors[].parametro = indexador2`

#### Scenario: Parâmetro repetido
- **WHEN** a listagem é consultada com `indexador2=a&indexador2=b`
- **THEN** recebe 400 com `errors[].parametro = indexador2`, junto dos demais erros da requisição

#### Scenario: Codificação inválida
- **WHEN** a listagem é consultada com `indexador2=%ED%A0%80`, que não é UTF-8 válido
- **THEN** recebe 400 em `application/problem+json`

### Requirement: Paginação por offset
A listagem SHALL paginar por offset, com `page` ≥ 1 (padrão 1) e `size` entre 1 e 100 (padrão 20), e o objeto `pagination` MUST conter `page`, `size`, `totalElements` e `totalPages`. Página além da última SHALL responder 200 com `items` vazio.

#### Scenario: Valores padrão
- **WHEN** a listagem é consultada sem `page` nem `size`
- **THEN** recebe 200 com `page` 1 e `size` 20 em `pagination`

#### Scenario: size fora do intervalo
- **WHEN** a listagem é consultada com `size` 0 ou 101
- **THEN** recebe 400 informando o intervalo aceito

#### Scenario: Página além da última
- **WHEN** a listagem é consultada com `page` maior do que o total de páginas
- **THEN** recebe 200 com `items` vazio e `totalElements` consistente com o total real

### Requirement: Itens da listagem autocontidos e ordem fixa
Cada item SHALL trazer `idComprovante`, `idModelo`, `versao`, `indexadores`, `valores` e `dataHoraEmissao`, com `valores` completos e na mesma forma de dados enviada na emissão, e `indexadores` como objeto cujas chaves são as posições de indexador do modelo (`"1"` a `"5"`) e valores em texto. A ordem SHALL ser fixa: `dataHoraEmissao` decrescente, com desempate por `idComprovante` decrescente.

#### Scenario: Item autocontido
- **WHEN** a listagem retorna um comprovante emitido do modelo de exemplo do seed
- **THEN** o item traz todos os campos do corpo `valores` aceitos na emissão e `indexadores` apenas com as posições que o modelo define

#### Scenario: Ordem estável
- **WHEN** a listagem é consultada com vários comprovantes emitidos em momentos diferentes
- **THEN** os itens vêm ordenados de `dataHoraEmissao` mais recente para mais antiga, e quando há empate o `idComprovante` maior vem primeiro

### Requirement: Listagem tolera qualquer comprovante gravado
A listagem SHALL devolver todo comprovante persistido, com cada item de `valores` igual ao que está gravado, qualquer que seja o tamanho do número. O conteúdo de um comprovante MUST NOT fazer a listagem responder erro.

#### Scenario: Número maior que 64 bits já gravado
- **WHEN** existe no banco um comprovante com `numero_lote` igual a `9223372036854775808`, gravado antes da validação de faixa, e a listagem é consultada
- **THEN** recebe 200, e o item traz `9223372036854775808` sem arredondamento

