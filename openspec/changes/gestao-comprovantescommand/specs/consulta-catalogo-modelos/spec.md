## MODIFIED Requirements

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
