## ADDED Requirements

### Requirement: Template tem situação própria
Os templates estrutural e variável SHALL ter `situacao` com domínio fechado `RASCUNHO` ou `PUBLICADO`, com `RASCUNHO` como padrão. `PUBLICADO` significa que o template compõe ou compôs uma versão publicada e não pode mais ser editado. A transição permitida é apenas `RASCUNHO → PUBLICADO`. Essa regra e a imutabilidade do template `PUBLICADO` são impostas pela aplicação de escrita (`edicao-catalogo-modelos`), sem trigger novo no banco; os triggers de imutabilidade existentes continuam valendo. A migration que cria a coluna MUST marcar como `PUBLICADO` todo template referenciado por modelo `ATIVO` ou `INATIVO`.

#### Scenario: Template novo
- **WHEN** se insere um template sem informar `situacao`
- **THEN** o template é gravado com `situacao = RASCUNHO`

#### Scenario: Situação fora do domínio
- **WHEN** se insere um template com `situacao = ATIVO`
- **THEN** a inserção é rejeitada por violação de CHECK

#### Scenario: Backfill dos templates publicados
- **WHEN** a migration roda sobre um banco em que um template é referenciado por modelo `ATIVO` ou `INATIVO`
- **THEN** esse template fica `PUBLICADO`, e os templates referenciados só por modelos `RASCUNHO`, ou por nenhum, ficam `RASCUNHO`

## MODIFIED Requirements

### Requirement: Modelo é composto por um template estrutural e um variável
Todo modelo publicado (`ATIVO` ou `INATIVO`) SHALL referenciar exatamente um template estrutural e exatamente um template variável existentes. Um modelo `RASCUNHO` MAY ainda não ter um ou os dois templates. Um template MAY ser referenciado por vários modelos.

#### Scenario: Rascunho sem templates
- **WHEN** se insere um modelo `RASCUNHO` com `id_template_estrutural` e `id_template_variavel` nulos
- **THEN** a inserção é aceita

#### Scenario: Publicado sem template variável
- **WHEN** se insere ou se publica um modelo com `id_template_variavel` nulo
- **THEN** a operação é rejeitada por violação de CHECK

#### Scenario: Template inexistente
- **WHEN** se insere um modelo referenciando um UUID de template estrutural que não existe
- **THEN** a inserção é rejeitada por violação de chave estrangeira

#### Scenario: Template reutilizado
- **WHEN** dois modelos distintos referenciam o mesmo template estrutural
- **THEN** ambos são aceitos

### Requirement: Campo aparece no máximo uma vez por template
Cada template (estrutural ou variável) SHALL conter um mesmo campo no máximo uma vez, e cada posição de `ordem` MUST ser única dentro do template. A unicidade de `ordem` MUST ser verificada ao fim da transação (constraint deferível), para permitir reordenar campos dentro de uma transação.

#### Scenario: Campo repetido no template
- **WHEN** se associa ao template T um campo que já está associado a T
- **THEN** a associação é rejeitada por violação de chave primária

#### Scenario: Ordem repetida no template
- **WHEN** se associam dois campos diferentes ao template T com a mesma `ordem` e a transação é confirmada (ou a constraint é verificada com `SET CONSTRAINTS ... IMMEDIATE`)
- **THEN** a operação é rejeitada por violação de unicidade

#### Scenario: Troca de ordem na mesma transação
- **WHEN** numa transação se trocam as ordens 1 e 2 de dois campos de T, com dois UPDATEs
- **THEN** a transação é confirmada e a ordem final reflete a troca

### Requirement: Indexadores ocupam posições de 1 a 5 no template estrutural
A associação template estrutural–campo SHALL ter `posicao_indexador` nula (campo não indexador) ou entre 1 e 5. Cada posição MUST ser única dentro do template, verificada ao fim da transação (constraint deferível). Um campo indexador MUST NOT aceitar nulo/vazio. O template variável MUST NOT ter indexadores.

#### Scenario: Posição fora da faixa
- **WHEN** se associa um campo com `posicao_indexador = 6`
- **THEN** a associação é rejeitada por violação de CHECK

#### Scenario: Posição repetida
- **WHEN** o template T já tem um indexador na posição 2, se associa outro campo na posição 2 e a transação é confirmada (ou a constraint é verificada com `SET CONSTRAINTS ... IMMEDIATE`)
- **THEN** a operação é rejeitada por violação de unicidade

#### Scenario: Troca de indexadores na mesma transação
- **WHEN** numa transação se trocam as posições de indexador 1 e 2 entre dois campos de T
- **THEN** a transação é confirmada

#### Scenario: Indexador que aceita nulo
- **WHEN** se associa um campo com `posicao_indexador = 1` e `aceita_nulo_vazio = true`
- **THEN** a associação é rejeitada por violação de CHECK

### Requirement: Modelo completo pode ser carregado em uma consulta
O catálogo SHALL oferecer a view `catalogo.vw_modelo_completo`, que devolve uma linha por `(id_modelo, versao)`, inclusive para modelo `RASCUNHO` sem templates, com os campos dos dois templates em listas separadas, ordenadas por `ordem`. Cada linha MUST trazer a situação de cada template, ou nulo quando o template não está vinculado. Cada campo MUST trazer tipo, obrigatoriedade, posição de indexador (no estrutural), a descrição do template, a `descricao_base` e a descrição efetiva. Cada lista MUST ter exatamente um elemento por associação, sem duplicação entre templates; sem template, a lista é vazia. O catálogo SHALL oferecer também uma consulta que resolve a versão `ATIVO` de um `id_modelo`. Essas consultas são a fonte de carga do cache.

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

#### Scenario: Resolver versão vigente
- **WHEN** se consulta a versão vigente de `COMPPIX`
- **THEN** o resultado é a única versão em `ATIVO`, ou vazio se nenhuma estiver ativa
