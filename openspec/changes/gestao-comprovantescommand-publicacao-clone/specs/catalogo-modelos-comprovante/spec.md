## ADDED Requirements

### Requirement: Situação do modelo e versões ativas
O modelo SHALL ter `situacao` em `RASCUNHO`, `ATIVO` ou `INATIVO`, criado como `RASCUNHO` por padrão. Um `id_modelo` MAY ter várias versões `ATIVO` ao mesmo tempo: `ATIVO` significa que a versão pode ser usada para emitir comprovantes, e quem emite MUST informar `(id_modelo, versao)`. As transições permitidas são `RASCUNHO → ATIVO`, `ATIVO → INATIVO` e `INATIVO → ATIVO`. Nenhuma situação publicada volta a `RASCUNHO`, e `RASCUNHO → INATIVO` MUST ser rejeitada.

#### Scenario: Duas versões ativas
- **WHEN** `(COMPPIX, 2)` está `ATIVO` e se altera `(COMPPIX, 4)`, existente e publicável, para `ATIVO`
- **THEN** a alteração é aceita e as duas versões ficam `ATIVO`

#### Scenario: Publicado volta a rascunho
- **WHEN** se altera um modelo `ATIVO` para `RASCUNHO`
- **THEN** a alteração é rejeitada

#### Scenario: Rascunho direto para inativo
- **WHEN** se altera um modelo `RASCUNHO` para `INATIVO`
- **THEN** a alteração é rejeitada

## MODIFIED Requirements

### Requirement: Modelo completo pode ser carregado em uma consulta
O catálogo SHALL oferecer a view `catalogo.vw_modelo_completo`, que devolve uma linha por `(id_modelo, versao)`, inclusive para modelo `RASCUNHO` sem templates, com os campos dos dois templates em listas separadas, ordenadas por `ordem`. Cada linha MUST trazer a situação de cada template, ou nulo quando o template não está vinculado. Cada campo MUST trazer tipo, obrigatoriedade, posição de indexador (no estrutural), a descrição do template, a `descricao_base` e a descrição efetiva. Cada lista MUST ter exatamente um elemento por associação, sem duplicação entre templates; sem template, a lista é vazia. O catálogo SHALL oferecer também uma consulta que lista as versões `ATIVO` de um `id_modelo`. Essas consultas são a fonte de carga do cache, que é indexado por `(id_modelo, versao)`.

#### Scenario: Carregar modelo para cache
- **WHEN** se consulta `vw_modelo_completo` para um `(id_modelo, versao)` do seed
- **THEN** o resultado traz os campos dos dois templates na ordem definida, com os indexadores identificados por posição

#### Scenario: Sem duplicação de campos
- **WHEN** se consulta `vw_modelo_completo` para um modelo com N campos estruturais e M campos variáveis
- **THEN** `campos_estruturais` tem exatamente N elementos e `campos_variaveis` tem exatamente M

#### Scenario: Rascunho sem templates
- **WHEN** se consulta `vw_modelo_completo` para um modelo `RASCUNHO` sem templates
- **THEN** a linha existe, com os identificadores, nomes e situações dos templates nulos e as duas listas vazias

#### Scenario: Situação dos templates
- **WHEN** se consulta `vw_modelo_completo` para `COMPPIX` v2
- **THEN** os dois templates aparecem com situação `PUBLICADO`

#### Scenario: Listar versões ativas
- **WHEN** `COMPPIX` v2 e v4 estão `ATIVO` e se consultam as versões ativas de `COMPPIX`
- **THEN** o resultado traz as duas versões, em ordem decrescente de `versao`, ou vazio se nenhuma estiver ativa

## REMOVED Requirements

### Requirement: Situação do modelo e versão vigente
**Reason**: O dono do produto decidiu que um modelo pode ter várias versões `ATIVO` e que publicar não inativa a anterior (premissa P1 da proposta). Deixa de existir uma "versão vigente" única.
**Migration**: As regras de transição seguem no requisito "Situação do modelo e versões ativas". A migration `v1.0.09` remove o índice `uk_modelo_ativo`. Quem resolvia "a vigente" passa a usar `(id_modelo, versao)` explícito ou a consulta de versões ativas.
