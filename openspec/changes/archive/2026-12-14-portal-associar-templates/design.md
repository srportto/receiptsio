## Context

As APIs já cobrem parte do fluxo: a query lista templates com filtro e paginação, `POST /modelos` aceita os dois ids
de template e o `PATCH` do modelo troca ou desvincula. Três lacunas impedem a feature:

1. o portal não oferece escolha de template em nenhuma tela;
2. o clone sempre copia os dois templates (`ClonarModeloService`), então trocar depois deixa uma cópia sem uso, e não
   há rota de exclusão;
3. um template novo só nasce vazio. A cópia em lote (`copiarAssociacoes`) existe, mas só o clone a usa.

Regras vigentes que condicionam o desenho: template `PUBLICADO` é imutável; publicar um modelo publica os templates
que ele referencia; regra de negócio fica na aplicação, não em trigger; o contrato OpenAPI é a fonte da verdade.

```
 Novo modelo ─┐                        ┌─ GET  /templates-*            (query: lista, uso, indexador 1)
 Clonar ──────┼─► SeletorTemplate ─────┼─ GET  /templates-*/{id}       (query: prévia e "usado por")
 Editor ──────┘        │               └─ POST /templates-*            (command: criar ou copiar)
                       ▼
              id escolhido (ou "copiar da origem" / "definir depois")
                       │
       ┌───────────────┼──────────────────────────┐
 POST /modelos   POST …/clones {ids?}     PATCH /modelos/… {id}
```

## Goals / Non-Goals

**Goals:**
- Escolher, copiar ou criar cada template nas três telas, com o mesmo comportamento.
- Nenhuma cópia desnecessária no clone.
- Nunca gravar a lista de campos de um template em outro.
- Contratos só com mudanças aditivas.

**Non-Goals:** exclusão de rascunhos sem uso, migration, trigger, bloqueio de compartilhamento no backend e os demais
itens de "Fora de escopo" da proposta.

## Decisions

### D1. "Usar" referencia e "Copiar" cria rascunho; a escolha é explícita
Os dois verbos aparecem em cada linha da lista, porque o efeito é diferente:

| Template escolhido | Usar | Copiar |
|---|---|---|
| `PUBLICADO` | seguro; os campos ficam só para leitura | rascunho novo e editável |
| `RASCUNHO` sem uso | ideal: reaproveita o rascunho | permitido |
| `RASCUNHO` usado por outro modelo | permitido, com aviso: editar afeta os dois, e publicar um congela o template do outro | ação em destaque |

*Alternativa:* sempre referenciar. Descartada: um publicado não pode ser ajustado, e "a estrutura do PIX mais um
campo" exigiria remontar a lista.
*Alternativa:* sempre copiar. Descartada: multiplica templates idênticos e impede compartilhar uma estrutura de propósito.
*Alternativa:* bloquear na command o compartilhamento de `RASCUNHO`. Descartada: mudaria uma regra já aceita
(design D2/D3 da change de publicação) e não há dano sem recuperação. O portal avisa.

### D2. Clone: propriedades opcionais, ausente copia, `null` é recusado
`ClonagemModelo` ganha `idTemplateEstrutural` e `idTemplateVariavel`, cada um independente:

- **ausente** → copia o da origem (comportamento atual, inclusive "origem sem template gera clone sem ele");
- **UUID existente** → o clone o referencia, e nada é copiado daquele tipo;
- **UUID inexistente** → 422 com o `parametro` correspondente (`Referencias.conferirTemplates`);
- **`null`** → 400.

O `null` é recusado porque no `POST /modelos` e no `PATCH` ele significa "sem template". Aceitá-lo aqui como "copiar"
surpreenderia o cliente, e aceitá-lo como "sem" exigiria que o hash de idempotência distinguisse ausente de nulo, o
que `CorpoCanonico` não faz de propósito. Desvincular continua disponível no editor.
A recusa é feita na borda web: `CorpoJson.texto()` devolve `null` tanto para ausente quanto para nulo, então o
controller precisa checar a presença da propriedade. Sem isso, um `null` viraria cópia sem nenhum aviso.

Ordem das recusas: 400 → 404 (origem) → 422 (versões esgotadas) → 422 (templates). Tudo na transação e sob o lock de
`idModelo` que já existem.
*Alternativa:* o portal clonar e depois fazer `PATCH`. Descartada: deixa cópia sem uso a cada troca e não é atômico.
*Alternativa:* objeto com ação (`{acao: COPIAR | USAR, id}`). Descartada: mais contrato para os mesmos dois casos.

### D3. Criar template a partir de outro: `idTemplateOrigem` no `POST`
`TemplateCriacao` ganha `idTemplateOrigem` (UUID, opcional). Na mesma transação idempotente: confere a origem, cria o
template `RASCUNHO`, chama `copiarAssociacoes` e relê o template para que a resposta traga os campos copiados.

- `nome` continua obrigatório. `descricao` ausente fica nula: não é herdada. O portal sugere as duas a partir da origem.
- A origem pode ser `RASCUNHO` ou `PUBLICADO` e não é alterada nem travada. O `INSERT … SELECT` é uma instrução só e
  enxerga um estado confirmado e consistente das associações, mesmo com uma edição concorrente.
- Origem inexistente ou do outro tipo → 422 em `idTemplateOrigem`.
- O `PATCH` de template compartilha hoje o conjunto `PROPRIEDADES_TEMPLATE` com o `POST`. A criação MUST usar um
  conjunto próprio, para `idTemplateOrigem` continuar sendo propriedade desconhecida (400) no `PATCH`.

*Alternativa:* `POST /templates-*/{id}/clones`. Descartada: o clone de modelo existe por causa da versão calculada
pelo servidor. Aqui o resultado é um template comum, com nome dado pela pessoa.
*Alternativa:* o portal criar vazio e fazer `PUT …/campos`. Descartada: duas chamadas não atômicas para algo que a
command já sabe fazer.

### D4. Hash de idempotência estável para os corpos atuais
`ClonagemModelo.canonico()` e `NovoTemplate.canonico()` só incluem as propriedades novas quando informadas. Assim o
hash de um corpo sem elas não muda, e um retry que atravesse o deploy ainda recebe a resposta original em vez de 422.

### D5. Query: uso e indexador 1 na listagem
`TemplateResumo` ganha dois campos, porque o nome não é único e não basta para escolher:

- `quantidadeModelosQueUsam` (inteiro ≥ 0): subconsulta em `catalogo.modelo`, atendida por
  `ix_modelo_template_estrutural` e `ix_modelo_template_variavel`;
- `possuiIndexador1` (booleano no estrutural, `null` no variável): `EXISTS` atendido por
  `uk_template_estrutural_campo_posicao_indexador`.

As subconsultas rodam só para as linhas da página (no máximo 100). O nome dos modelos vem do detalhe, que já existe,
quando a pessoa abre a prévia. Sem migration: índices e `SELECT` já existem. A busca `ILIKE '%x%'` segue sequencial.
Gatilho para um índice `pg_trgm`: a listagem passar de 100 ms no p95 com o volume real.
*Alternativa:* trazer `modelosQueUsam` em cada item. Descartada: lista sem limite natural dentro de outra lista.

### D6. `SeletorTemplate`: componente controlado, sem conhecer a tela
Recebe `tipo`, o valor escolhido, as opções extras do contexto (`copiarDaOrigem`, `definirDepois`) e o modelo atual
(para não avisar de uso por ele mesmo); devolve a escolha. Não faz `POST /modelos`, clone nem `PATCH`: cada tela decide.
A escolha é uma união discriminada: `copiarDaOrigem | depois | { usar: idTemplate, nome, situacao }`.

A lista usa `GET /templates-*` com 10 itens por página e `useDebouncedValue` (300 ms, de `@mantine/hooks`, já
instalado), para não disparar uma consulta por tecla.

### D7. "Copiar" e "Criar novo" gravam na hora, pelo `ModalTemplate`
Ao confirmar o modal, o `POST` do template acontece, e o resultado vira a escolha `usar`. O envio do modelo (ou do
clone) só referencia ids. Se a pessoa desistir, sobra um rascunho sem uso, que aparece na lista com "sem uso" e pode
ser reaproveitado.
*Alternativa:* adiar a criação até o envio do modelo. Descartada: exige coordenar até três `POST` com falha parcial.
*Alternativa:* template aninhado no corpo do modelo. Descartada: contrato maior para evitar um resíduo já visível e
reaproveitável.

Para reduzir esse resíduo, em Novo modelo o seletor só é liberado depois que o código é válido e a query confirma que
ele não existe. Se a conferência falhar (503 ou rede), o seletor é liberado mesmo assim, e o 409 da command decide.

### D8. Código existente leva ao clone sem sair da tela
Com o código válido e depois da pausa na digitação, o portal consulta `GET /modelos?idModelo=X&size=100`. Havendo
versões, mostra-as (da maior para a menor) com "Clonar", que abre o `DialogoClonar`. O 409 do `POST` refaz essa
consulta e leva ao mesmo estado. O `DialogoClonar` passa a obter a origem por `useModelo`, pois agora é aberto também
fora do detalhe.

Durante a conferência, "Criar modelo" continua habilitado: a escrita não depende da query, e o 409 da command decide se o
código já existe. As escolhas de template já feitas valem mesmo com os seletores ocultos nesse intervalo.

### D9. Trocar template no editor sem misturar formulários
Os formulários do editor leem os valores só ao montar, e as leituras editáveis ficam em cache (`staleTime: Infinity`).
Na sequência A → B → A, o React reaproveitaria o formulário de B com o id e o `ETag` de A, e salvar gravaria os campos
de B em A, sem 412. Decisões:

- `TemplateVinculado` recebe `key={idTemplate}`, o que desmonta os formulários a cada troca;
- depois de trocar ou desvincular, a leitura editável do template anterior sai do cache, quando ele já saiu da tela (antes
  disso, a remoção provocaria uma releitura que voltaria ao cache);
- uma releitura que falha com dados já carregados mantém os formulários na tela, com o erro acima deles;
- `EditorListaCampos` e `FormularioRenomear` informam se há alteração pendente, e "Trocar" e "Desvincular" pedem
  confirmação nesse caso (o `useBlocker` atual só cobre navegação);
- o aviso "não vinculado" e o erro de vínculo aparecem também quando já existe um template vinculado (hoje só aparecem
  com o bloco vazio);
- os vínculos dos dois tipos compartilham o `ETag` do modelo: enquanto um `PATCH` do modelo está em curso, as ações de
  vínculo e de descrição ficam desabilitadas.

### D10. Invalidação de cache
Criar modelo, clonar e alterar o vínculo mudam "usado por" e `quantidadeModelosQueUsam`. Essas mutações passam a
invalidar também `templates` e `template`. Nenhuma escrita espera a releitura: a invalidação roda em segundo plano. Com a
espera, a conferência do código relia a lista antes da navegação e acusava "Modelo já existe" para o modelo recém-criado,
e uma query fora do ar prendia a tela depois de a escrita já ter sido feita.

## Falhas e recuperação

| Situação | Resposta | Efeito no portal |
|---|---|---|
| `idTemplateOrigem` inexistente | 422 `idTemplateOrigem` | erro no modal; nada é criado |
| Template informado no clone inexistente | 422 `idTemplate*` | erro junto do seletor; nada é criado |
| Rascunho escolhido foi publicado no intervalo | aceito | o editor o mostra somente para leitura |
| `POST` do template ok, `POST /modelos` ou clone falha | 4xx/503 | a escolha fica mantida; repetir não cria outro template |
| `PATCH` de vínculo falha | 412/503 | aviso com "Vincular" (repete só o vínculo) ou "Recarregar" |
| Query fora do ar | 503 | o seletor mostra o erro com nova tentativa; "Criar novo" e "Copiar da origem" continuam |

Limites de tempo, pool, lock e corpo (64 KB) são os que as aplicações já têm. Nenhuma dependência remota nova.

## Risks / Trade-offs

- [Rascunho compartilhado é publicado por outro modelo e fica imutável] → aviso antes de usar e "Copiar" em destaque.
  Depois disso, o editor oferece copiar o template publicado.
- [Rascunhos sem uso se acumulam] → D2 elimina a principal fonte, e a lista os mostra como reaproveitáveis. A exclusão
  fica para outra change; a role de escrita já tem `DELETE`.
- [Clone com template compartilhado contraria a expectativa "clone é independente"] → o padrão continua sendo copiar.
- [Modal de criação dentro do modal de clone] → o clone usa um modal largo, e o de template abre por cima. O teste de
  componente cobre fechar o de cima sem perder as escolhas do de baixo.
- [Portal novo com command antiga] → o clone com ids receberia 400 por propriedade desconhecida. A ordem de subida
  abaixo evita.

## Migration Plan

1. Contratos; depois query e command (mudanças aditivas, em qualquer ordem entre si).
2. Portal, com os tipos gerados de novo.

Rollback: voltar o portal e depois as APIs. Não há estado de banco a desfazer.

## Open Questions

Nenhuma que impeça a implementação.
