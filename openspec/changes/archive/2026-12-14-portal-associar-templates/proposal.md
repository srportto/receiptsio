## Why

No portal, um modelo só ganha template de dois jeitos: criando um vazio no editor ou clonando uma versão, que sempre
copia os dois. Quem quer reaproveitar uma estrutura existente em outro modelo precisa remontar a lista de campos ou
usar REST, embora as APIs já listem templates e aceitem associá-los. A pessoa deve poder escolher o template
estrutural e o variável (da lista, por cópia ou novo) assim que informa o modelo, ao criar ou ao clonar.

## What Changes

- **Portal: seletor de template**, um componente só, usado em três lugares (Novo modelo, Clonar e Editor de rascunho).
  Para cada tipo, a pessoa pode:
  - **usar** um template da lista (busca por nome e situação, com prévia dos campos e de quem o usa);
  - **copiar** um template da lista para um rascunho novo e editável;
  - **criar** um template vazio;
  - no clone, manter **copiar da origem** (padrão, comportamento de hoje); na criação, **definir depois**.
- **Portal: Novo modelo** confere o código digitado na query. Se já existir, oferece clonar uma das versões ali mesmo.
- **Portal: Editor** ganha **Trocar** e **Desvincular** para template já vinculado, com confirmação quando há
  alterações não salvas.
- **Portal:** usar um `RASCUNHO` que outro modelo já referencia é permitido, com aviso e com "Copiar" em destaque.
- **Command: clone** aceita `idTemplateEstrutural` e `idTemplateVariavel` opcionais. Ausente continua copiando o da
  origem; informado, referencia o template existente sem copiá-lo.
- **Command: criação de template** aceita `idTemplateOrigem` opcional: o template nasce `RASCUNHO` com as associações
  da origem, numa única transação.
- **Query: listagem de templates** passa a trazer `quantidadeModelosQueUsam` e `possuiIndexador1` em cada item.
- **Banco:** nenhuma migration.

As mudanças de contrato são aditivas: nenhum cliente atual quebra.

## Critérios observáveis (DoR)

Com o seed e as três aplicações de pé:

- A pessoa digita `COMPDOC` em Novo modelo, usa `Estrutura PIX v2` (publicado) como estrutural, copia
  `Variáveis PIX v2` como variável e cria. O editor abre com o estrutural somente leitura e o variável editável, com
  os 5 campos copiados.
- Ela digita `COMPPIX` em Novo modelo e, sem sair da tela, vê as versões existentes e abre o clone da v2.
- Ela clona `COMPPIX` v2 mantendo "copiar da origem" no estrutural e usando `Variáveis TED v1` no variável. O clone
  nasce com um único template novo: nenhuma cópia do variável da origem é criada.
- No editor de um rascunho, ela troca o estrutural A por B e volta para A: a tela mostra sempre os campos do template
  vinculado, e salvar nunca grava os campos de um template no outro.
- Se o vínculo falhar durante uma troca, o erro aparece com a opção de repetir só o vínculo.

Limites: uso de uma ou poucas pessoas. A lista do seletor é paginada (10 por página), e a busca só dispara depois de
uma pausa na digitação. Os templates seguem limitados a 200 campos. Recuperação: toda criação usa `Idempotency-Key`,
e repetir depois de um 503 não duplica nada.

## Fora de escopo

Excluir template, modelo ou campo (um rascunho sem uso continua visível e reaproveitável pelo seletor); bloquear no
backend o compartilhamento de `RASCUNHO`; clonar para outro `idModelo`; clone "sem template" quando a origem tem
(basta desvincular no editor); nome de template único; aplicação nova.

## Capabilities

### New Capabilities
<!-- nenhuma: a change estende capacidades existentes -->

### Modified Capabilities
- `portal-gestao-catalogo`: requisito novo do seletor de template; mudam "Criar modelo", "Clonar modelo", "Editar
  rascunho" e "Listas de campos e de templates".
- `edicao-catalogo-modelos`: mudam "Criar template" (origem opcional) e "Clonar modelo como nova versão" (templates
  informados).
- `consulta-catalogo-modelos`: muda "Listagem de templates" (uso e indexador 1 por item).

## Impact

- `apps/gestao-comprovantesweb`: componente novo de seleção; `NovoModelo`, `ClonarModelo`, `EditorRascunho`,
  `EditorListaCampos`, `ModalTemplate` e `ListaTemplates`; invalidação de cache; tipos gerados de novo.
- `apps/gestao-comprovantescommand`: `ClonarModeloService`, `CriarTemplateService`, `ClonagemModelo`, `NovoTemplate`
  e os controllers de modelos e de templates.
- `apps/gestao-comprovantesquery`: `CatalogoTemplatesJdbc`, `TemplateResumo` e a representação web.
- `docs/contratos-rest`: os dois `openapi.yaml`, os READMEs e as coleções Bruno.
- Sem dependência nova, sem migration e sem mudança de permissão no banco.
