# portal-gestao-catalogo Specification

## Purpose
TBD - created by archiving change gestao-comprovantesweb. Update Purpose after archive.
## Requirements
### Requirement: Execução local com proxy para as APIs
O portal SHALL subir em `localhost` pelo servidor de desenvolvimento, na porta 5173 por padrão (configurável por variável de ambiente), e MUST encaminhar `/api/query/*` para a `gestao-comprovantesquery` e `/api/command/*` para a `gestao-comprovantescommand`, removendo o prefixo. Os endereços das duas APIs MUST ser configuráveis (padrão `http://localhost:9080` e `http://localhost:9081`). O navegador MUST falar só com a origem do portal, de modo que nenhuma API precise de CORS, e os headers `ETag` e `Location` fiquem legíveis. O servidor MUST escutar só na interface de loopback.

#### Scenario: Consulta pelo proxy
- **WHEN** o portal pede `GET /api/query/modelos`
- **THEN** a requisição chega à query como `GET /modelos` e a resposta volta ao navegador sem erro de CORS

#### Scenario: ETag legível
- **WHEN** o portal pede `GET /api/command/modelos/COMPPIX/versoes/3`
- **THEN** o código do portal lê o valor do header `ETag` da resposta

#### Scenario: Porta ocupada ou reservada
- **WHEN** a porta configurada não está disponível
- **THEN** o servidor não sobe e informa a porta, em vez de escolher outra silenciosamente

### Requirement: Consultas pela aplicação de leitura
Toda tela de leitura (lista de modelos, detalhe do modelo, lista e busca de campos, lista e detalhe de templates) SHALL obter os dados da `gestao-comprovantesquery`. A visão editável da `gestao-comprovantescommand` (`GET` de modelo e de template, com `ETag`) MUST ser usada só para obter o `ETag` ao abrir ou salvar uma edição e ao publicar.

#### Scenario: Detalhe vem da query
- **WHEN** a pessoa abre o detalhe de `COMPPIX` v2
- **THEN** o portal chama `GET /api/query/modelos/COMPPIX/versoes/2` e não chama a command

#### Scenario: Edição busca o ETag na command
- **WHEN** a pessoa abre o editor do rascunho `COMPPIX` v3
- **THEN** o portal chama `GET /api/command/modelos/COMPPIX/versoes/3` e os `GET` dos templates vinculados para obter os `ETag`

### Requirement: Lista de modelos
A tela inicial SHALL listar os modelos de forma paginada (20 por página), em ordem `idModelo` crescente e `versao` decrescente, mostrando `idModelo`, `versao`, `descricao`, a situação com indicação visual distinta para `RASCUNHO`, `ATIVO` e `INATIVO`, e `dataHoraAtualizacao` no horário de São Paulo. A tela SHALL oferecer o filtro de situação (Todos, Rascunhos, Ativos, Inativos) e o filtro por `idModelo`. Os filtros e a página MUST ficar na URL, para que recarregar ou compartilhar o link mantenha a visão.

#### Scenario: Somente ativos
- **WHEN** a pessoa escolhe "Ativos" com o seed carregado
- **THEN** a lista mostra só versões `ATIVO` e a URL contém `situacao=ATIVO`

#### Scenario: Várias versões ativas
- **WHEN** `COMPPIX` v2 e v4 estão `ATIVO`
- **THEN** as duas aparecem como ativas, sem destaque de "vigente"

#### Scenario: Lista vazia
- **WHEN** nenhum modelo atende ao filtro
- **THEN** a tela mostra uma mensagem de lista vazia, e não um erro

### Requirement: Detalhe da estrutura do modelo
O detalhe SHALL mostrar o cabeçalho do modelo (`idModelo`, `versao`, `descricao`, situação, datas) e, para cada template, o nome, a situação e a tabela de campos em `ordem`, com `nomeCampo`, `tipoDado`, se aceita nulo ou vazio, a posição de indexador (só no estrutural) e a descrição efetiva, indicando quando ela vem do template e quando vem da descrição base. Um template ausente MUST aparecer como "não vinculado". As ações oferecidas dependem da situação: **Editar** e **Publicar** só para `RASCUNHO`; **Clonar** para qualquer situação.

#### Scenario: Modelo publicado
- **WHEN** a pessoa abre `COMPTED` v1 (`ATIVO`)
- **THEN** vê os cinco indexadores em ordem, a ação Clonar, e não vê Editar nem Publicar

#### Scenario: Rascunho sem templates
- **WHEN** a pessoa abre um rascunho criado só com a descrição
- **THEN** os dois templates aparecem como "não vinculado" e o checklist de publicação aponta os dois

### Requirement: Checklist de publicação
O detalhe e o editor de um rascunho SHALL mostrar um checklist calculado pelo portal com os dados da query: template estrutural vinculado, template variável vinculado e campo na posição de indexador 1. O checklist MUST ser só informativo: a ação Publicar fica disponível mesmo com itens pendentes, e o resultado vale o que a command responder.

#### Scenario: Rascunho sem indexador 1
- **WHEN** a pessoa abre `COMPBOL` v2
- **THEN** o checklist mostra "indexador na posição 1" como pendente

### Requirement: Criar modelo
A tela "Novo modelo" SHALL pedir `idModelo` (validado na tela contra `^[A-Z0-9_]{1,10}$`, com conversão para maiúsculas ao digitar) e `descricao` (obrigatória, até 1000 caracteres), sem campo de versão, e criar o modelo pela command. Em caso de sucesso, MUST abrir o editor do rascunho criado (versão 1). Se o `idModelo` já existir, MUST mostrar a mensagem da API e oferecer abrir a lista de versões desse `idModelo` para cloná-las.

#### Scenario: Modelo novo
- **WHEN** a pessoa cria `COMPDOC` com uma descrição
- **THEN** o portal abre o editor de `COMPDOC` v1 em `RASCUNHO`

#### Scenario: Modelo já existente
- **WHEN** a pessoa cria `COMPPIX`
- **THEN** vê a mensagem de que o modelo já existe e um atalho para a lista filtrada por `COMPPIX`

#### Scenario: Código inválido
- **WHEN** a pessoa digita `comp pix`
- **THEN** o campo é convertido para maiúsculas, o espaço é apontado como inválido e o envio fica bloqueado até corrigir

### Requirement: Editar rascunho
O editor SHALL permitir, num modelo `RASCUNHO`: alterar a descrição do modelo; criar um template estrutural ou variável quando ausente (criar o template e vinculá-lo ao modelo); renomear um template e alterar a descrição dele enquanto estiver `RASCUNHO`; e editar a lista de campos do template. A edição da lista SHALL permitir buscar campos existentes (por nome e tipo) e adicioná-los, criar um campo novo sem sair do editor, remover, reordenar, marcar a posição de indexador (1 a 5, só no estrutural), marcar "aceita nulo ou vazio" e informar a descrição do campo no template. O portal MUST impedir na tela as violações conhecidas do contrato antes de enviar: campo repetido, ordem repetida, indexador repetido, indexador que aceita nulo e mais de 200 itens. Salvar a lista MUST enviar a lista final inteira (`PUT …/campos`). Um template `PUBLICADO` vinculado a um rascunho MUST aparecer somente para leitura, com a orientação de clonar ou criar outro template.

#### Scenario: Montar o template estrutural
- **WHEN** a pessoa adiciona `id_transacao` como indexador 1 e `valor` como campo comum, e salva
- **THEN** o portal envia a lista com os dois itens e mostra o template atualizado com o novo `ETag`

#### Scenario: Indexador que aceita nulo
- **WHEN** a pessoa marca um campo indexador como "aceita nulo ou vazio"
- **THEN** a tela aponta a regra e não permite salvar

#### Scenario: Criar campo dentro do editor
- **WHEN** a pessoa não encontra o campo, cria `codigo_autenticacao` do tipo `TEXTO` pelo atalho do editor
- **THEN** o campo novo fica disponível na busca e pode ser adicionado sem perder a lista em edição

#### Scenario: Template publicado vinculado
- **WHEN** o rascunho referencia um template `PUBLICADO`
- **THEN** a lista de campos desse template aparece só para leitura, com a orientação de clonar

#### Scenario: Template usado por outro modelo
- **WHEN** o template em edição também é referenciado por outro modelo
- **THEN** o editor avisa quais modelos o usam antes de salvar

### Requirement: Clonar modelo
A ação Clonar SHALL pedir confirmação, com a descrição opcional do modelo novo (preenchida com a da origem), e criar o clone pela command. Em caso de sucesso, MUST abrir o editor da versão nova devolvida pela API, onde a pessoa pode alterar a descrição do modelo e renomear os templates copiados.

#### Scenario: Clonar versão ativa
- **WHEN** a pessoa clona `COMPPIX` v2 e a maior versão é a 3
- **THEN** o portal abre o editor de `COMPPIX` v4 com dois templates `RASCUNHO` copiados do v2

#### Scenario: Editar a descrição depois do clone
- **WHEN** a pessoa clona `COMPPIX` v2, mantém a descrição sugerida e, já no editor do v4, troca a descrição e salva
- **THEN** o v4 mostra a descrição nova, e o v2 continua com a descrição de antes

### Requirement: Publicar modelo
A ação Publicar SHALL pedir confirmação, informando que a versão publicada fica imutável e que as outras versões ativas continuam ativas. O portal MUST obter o `ETag` atual do modelo na command e enviar a publicação. Se a API responder 422, o portal MUST mostrar cada item de `errors[]` junto do checklist, sem sair da tela. Em caso de sucesso, MUST mostrar o modelo como `ATIVO`, somente leitura.

#### Scenario: Publicação aceita
- **WHEN** a pessoa publica `COMPPIX` v4 completo
- **THEN** o modelo aparece `ATIVO` e a lista mostra v2 e v4 ativas

#### Scenario: Publicação recusada
- **WHEN** a pessoa publica `COMPBOL` v2
- **THEN** vê o erro do indexador 1 junto do checklist e o modelo continua `RASCUNHO`

### Requirement: Listas de campos e de templates
O portal SHALL ter a tela de campos (lista paginada com busca por nome, filtro por tipo e criação de campo) e a tela de templates (lista paginada dos dois tipos, com filtros de situação e nome, e quantidade de campos). O detalhe de um template SHALL mostrar os campos e os modelos que o usam, com link para cada um.

#### Scenario: Buscar campo
- **WHEN** a pessoa busca `pix` na tela de campos
- **THEN** vê `chave_pix_recebedor`

#### Scenario: Template órfão
- **WHEN** a pessoa filtra templates em `RASCUNHO` e abre um que nenhum modelo usa
- **THEN** o detalhe mostra "não usado por nenhum modelo"

### Requirement: Envio idempotente e repetição segura
Cada intenção de criação (criar campo, template ou modelo, clonar, publicar) SHALL gerar uma `Idempotency-Key` (UUID) uma única vez e reutilizá-la em toda repetição da mesma intenção, inclusive depois de erro 503 ou de falha de rede. Uma intenção nova (outro envio do formulário com dados alterados ou outra abertura do diálogo) MUST gerar uma chave nova. O portal MUST NOT repetir automaticamente: a repetição é uma ação da pessoa, e o botão fica desabilitado enquanto há envio em curso.

#### Scenario: Repetir depois de indisponibilidade
- **WHEN** a criação de um template responde 503 e a pessoa clica "Tentar novamente" depois que a command volta
- **THEN** o portal reenvia com a mesma `Idempotency-Key`, e existe um único template criado

#### Scenario: Duplo clique
- **WHEN** a pessoa clica duas vezes em "Clonar" rapidamente
- **THEN** só uma requisição é enviada

### Requirement: Tratamento dos erros dos contratos
O portal SHALL interpretar as respostas `application/problem+json`: 400 e 422 com `errors[]` MUST ser mostrados junto do campo correspondente quando o `parametro` identificar um campo da tela (inclusive caminhos de lista como `campos[2].ordem`), e numa lista de erros nos outros casos; 409 MUST mostrar o `detail` da API; 412 MUST informar que o recurso foi alterado por outra pessoa e oferecer recarregar, preservando o que foi digitado para a pessoa reaplicar; 404 MUST mostrar "não encontrado" com volta à lista; 503 MUST mostrar indisponibilidade, com o tempo de `Retry-After` quando houver, e a opção de tentar novamente; 500 e falhas de rede MUST mostrar uma mensagem genérica, sem detalhes técnicos.

#### Scenario: Edição concorrente
- **WHEN** a pessoa salva a lista de campos com um `ETag` que outra aba já invalidou
- **THEN** vê "alterado por outra pessoa", pode recarregar o template e a lista digitada fica disponível para reaplicar

#### Scenario: Erro em item da lista
- **WHEN** a API responde 422 com `parametro = campos[1].idCampo`
- **THEN** o erro aparece na segunda linha da lista de campos

#### Scenario: Command fora do ar
- **WHEN** a command está parada e a pessoa salva a descrição
- **THEN** vê "serviço indisponível" com a opção de tentar novamente, e a tela não perde o texto digitado

### Requirement: Dados sempre atuais após escrita
Depois de toda escrita bem-sucedida, o portal SHALL recarregar da query as telas afetadas (lista e detalhe do modelo, detalhe e lista de templates, lista de campos), para que a pessoa veja o estado gravado, e não um estado presumido.

#### Scenario: Lista atualizada após publicar
- **WHEN** a pessoa publica um rascunho e volta para a lista
- **THEN** o modelo aparece `ATIVO` sem precisar recarregar a página

