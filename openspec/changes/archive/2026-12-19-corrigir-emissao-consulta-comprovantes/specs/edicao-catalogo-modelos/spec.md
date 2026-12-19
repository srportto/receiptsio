## MODIFIED Requirements

### Requirement: Publicar modelo
`POST /modelos/{idModelo}/versoes/{versao}/publicacao`, sem corpo, com `If-Match` (o `ETag` do modelo) e `Idempotency-Key`, SHALL levar o modelo de `RASCUNHO` para `ATIVO` numa única transação e responder 200 com o modelo e o novo `ETag`. Antes de mudar o modelo, a publicação MUST marcar como `PUBLICADO` cada template referenciado que ainda esteja `RASCUNHO`, incrementando o `data_version` dele. Templates já `PUBLICADO` ficam como estão. A publicação MUST NOT alterar outras versões do mesmo `idModelo`. As pré-condições MUST ser verificadas pela aplicação, com os templates travados contra edição, e todas as violações MUST ser reportadas juntas em 422 com `errors[]`: template estrutural ausente (`idTemplateEstrutural`), template variável ausente (`idTemplateVariavel`), template estrutural sem campo na posição de indexador 1 (`templateEstrutural.posicaoIndexador`) e dois campos diferentes com o mesmo `nomeCampo`, sem diferenciar maiúsculas de minúsculas, na união dos dois templates (`templates.nomeCampo`, com os nomes na mensagem). O mesmo campo presente nos dois templates MUST ser aceito. Modelo `ATIVO` ou `INATIVO` MUST responder 409. Modelo inexistente MUST responder 404. Uma rejeição pelo banco não antecipada (trigger de publicação) MUST responder 409.

#### Scenario: Publicar com outra versão ativa
- **WHEN** `COMPPIX` v2 está `ATIVO` e o cliente publica `COMPPIX` v4 (rascunho completo, com indexador 1) com o `ETag` atual
- **THEN** recebe 200 com `situacao = ATIVO`, a v2 continua `ATIVO` e os dois templates da v4 ficam `PUBLICADO`

#### Scenario: Pré-condições violadas
- **WHEN** o cliente publica `COMPBOL` v2, cujo template estrutural não tem indexador na posição 1
- **THEN** recebe 422 com `errors[]` apontando `templateEstrutural.posicaoIndexador`, e o modelo e os templates não mudam

#### Scenario: Rascunho sem templates
- **WHEN** o cliente publica um rascunho sem nenhum template
- **THEN** recebe 422 com `errors[]` apontando `idTemplateEstrutural` e `idTemplateVariavel`

#### Scenario: Já publicado
- **WHEN** o cliente publica `COMPPIX` v2, que já está `ATIVO`
- **THEN** recebe 409

#### Scenario: Template compartilhado já publicado
- **WHEN** o rascunho referencia um template estrutural `PUBLICADO` de outra versão e um variável `RASCUNHO`
- **THEN** a publicação é aceita, só o variável muda para `PUBLICADO` e o estrutural fica com o mesmo `ETag`

#### Scenario: Edição concorrente
- **WHEN** uma requisição substitui os campos do template estrutural do rascunho enquanto outra o publica
- **THEN** a publicação valida o template já com a edição confirmada, ou a edição é rejeitada (409 ou 412) depois da publicação; nunca ficam as duas confirmadas sem a validação ter visto a edição

#### Scenario: Nomes de campo ambíguos
- **WHEN** o cliente publica um rascunho com indexador 1 cujos templates têm dois campos `codigo`, um `TEXTO` e outro `INTEIRO`, no mesmo template ou um em cada
- **THEN** recebe 422 com `errors[]` apontando `templates.nomeCampo` e nomeando `codigo`, e o modelo e os templates não mudam

#### Scenario: Mesmo campo nos dois templates
- **WHEN** o cliente publica um rascunho que tem o mesmo campo (mesmo `idCampo`) no template estrutural e no variável
- **THEN** a publicação é aceita
