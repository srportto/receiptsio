## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Listagem tolera qualquer comprovante gravado
A listagem SHALL devolver todo comprovante persistido, com cada item de `valores` igual ao que está gravado, qualquer que seja o tamanho do número. O conteúdo de um comprovante MUST NOT fazer a listagem responder erro.

#### Scenario: Número maior que 64 bits já gravado
- **WHEN** existe no banco um comprovante com `numero_lote` igual a `9223372036854775808`, gravado antes da validação de faixa, e a listagem é consultada
- **THEN** recebe 200, e o item traz `9223372036854775808` sem arredondamento
