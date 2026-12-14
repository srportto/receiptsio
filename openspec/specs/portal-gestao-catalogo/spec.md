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
A tela "Novo modelo" SHALL pedir `idModelo` (validado na tela contra `^[A-Z0-9_]{1,10}$`, com conversão para maiúsculas ao digitar) e `descricao` (obrigatória, até 1000 caracteres), sem campo de versão. Com um `idModelo` válido, depois de uma pausa na digitação, o portal MUST conferir na query se ele já existe. Se não existir, MUST liberar o seletor dos dois templates, cada um com a opção padrão "definir depois". Se existir, MUST mostrar, na própria tela e no lugar dos seletores, as versões existentes em ordem decrescente, cada uma com a ação Clonar, e o atalho para a lista filtrada. Se a conferência falhar, MUST liberar os seletores e deixar a decisão para a command. O envio MUST criar o modelo pela command com os templates escolhidos. Em caso de sucesso, MUST abrir o editor do rascunho criado (versão 1). Se a command responder que o `idModelo` já existe, MUST mostrar a mensagem da API e as versões existentes para clonar. Se o envio falhar, a escolha dos templates MUST ser mantida, e repetir MUST NOT criar outro template.

#### Scenario: Modelo novo
- **WHEN** a pessoa cria `COMPDOC` com uma descrição e deixa os dois templates para depois
- **THEN** o portal abre o editor de `COMPDOC` v1 em `RASCUNHO`

#### Scenario: Modelo já existente
- **WHEN** a pessoa digita `COMPPIX`
- **THEN** vê, sem enviar nada, que o modelo já existe, as versões dele com a ação Clonar e um atalho para a lista filtrada por `COMPPIX`

#### Scenario: Código inválido
- **WHEN** a pessoa digita `comp pix`
- **THEN** o campo é convertido para maiúsculas, o espaço é apontado como inválido e o envio fica bloqueado até corrigir

#### Scenario: Modelo novo com templates
- **WHEN** a pessoa cria `COMPDOC` usando `Estrutura PIX v2` e uma cópia de `Variáveis PIX v2`
- **THEN** o portal envia os dois ids na criação e abre o editor com o estrutural somente leitura e o variável editável

#### Scenario: Clonar a partir do código existente
- **WHEN** a pessoa digita `COMPPIX` e escolhe Clonar na v2
- **THEN** o diálogo de clone da v2 abre sem sair da tela

#### Scenario: Modelo criado por outra pessoa no intervalo
- **WHEN** a conferência não encontrou `COMPDOC`, mas a criação responde 409
- **THEN** vê a mensagem da API e as versões de `COMPDOC` para clonar

#### Scenario: Conferência indisponível
- **WHEN** a query está fora do ar e a pessoa digita um código válido
- **THEN** a criação continua disponível, e o resultado vale o que a command responder

#### Scenario: Repetir depois de escolher template novo
- **WHEN** a pessoa cria um template pelo seletor, o envio do modelo responde 503 e ela tenta novamente
- **THEN** o modelo é criado com o mesmo template, e existe um único template novo

### Requirement: Editar rascunho
O editor SHALL permitir, num modelo `RASCUNHO`: alterar a descrição do modelo; escolher, pelo seletor de template, o estrutural ou o variável quando ausente e vinculá-lo ao modelo; trocar ou desvincular um template já vinculado; renomear um template e alterar a descrição dele enquanto estiver `RASCUNHO`; e editar a lista de campos do template. A edição da lista SHALL permitir buscar campos existentes (por nome e tipo) e adicioná-los, criar um campo novo sem sair do editor, remover, reordenar, marcar a posição de indexador (1 a 5, só no estrutural), marcar "aceita nulo ou vazio" e informar a descrição do campo no template. O portal MUST impedir na tela as violações conhecidas do contrato antes de enviar: campo repetido, ordem repetida, indexador repetido, indexador que aceita nulo e mais de 200 itens. Salvar a lista MUST enviar a lista final inteira (`PUT …/campos`). Um template `PUBLICADO` vinculado a um rascunho MUST aparecer somente para leitura, com a ação de copiá-lo para um rascunho editável, que passa a ser o template vinculado. Trocar e desvincular MUST alterar só o vínculo do modelo (o template anterior continua no catálogo) e MUST pedir confirmação quando houver alterações não salvas no template atual. Depois de uma troca, os formulários MUST mostrar e salvar somente os dados do template vinculado. Se o vínculo falhar, inclusive quando já há um template vinculado, o editor MUST mostrar o erro e permitir repetir só o vínculo. Enquanto uma alteração do modelo está em curso, as outras ações que alteram o modelo MUST ficar desabilitadas.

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
- **THEN** a lista de campos desse template aparece só para leitura, com a ação de copiar para editar

#### Scenario: Template usado por outro modelo
- **WHEN** o template em edição também é referenciado por outro modelo
- **THEN** o editor avisa quais modelos o usam antes de salvar

#### Scenario: Vincular template existente
- **WHEN** o rascunho não tem template variável e a pessoa escolhe Usar em `Variáveis TED v1`
- **THEN** o portal altera o vínculo do modelo com o `ETag` atual e mostra os campos de `Variáveis TED v1`

#### Scenario: Copiar o publicado vinculado
- **WHEN** o rascunho referencia um template `PUBLICADO` e a pessoa escolhe copiar para editar
- **THEN** o portal cria a cópia em `RASCUNHO`, vincula a cópia ao modelo e mostra a lista de campos editável, e o publicado não muda

#### Scenario: Trocar e voltar
- **WHEN** a pessoa troca o estrutural A por B, volta para A e salva a lista de campos
- **THEN** a tela mostra os campos de A, e o envio leva os campos e o `ETag` de A

#### Scenario: Trocar com alterações não salvas
- **WHEN** a pessoa altera a lista de campos, não salva e escolhe Trocar
- **THEN** o portal pede confirmação; ao cancelar, o vínculo e as alterações digitadas continuam

#### Scenario: Desvincular
- **WHEN** a pessoa desvincula o template variável e confirma
- **THEN** o bloco aparece como "não vinculado", o checklist aponta a pendência e o template continua no catálogo

#### Scenario: Falha ao trocar
- **WHEN** o template novo foi criado, mas o vínculo responde 503 num modelo que já tinha template
- **THEN** o editor continua mostrando o template anterior, avisa que o novo não foi vinculado e oferece Vincular, que repete só o vínculo

### Requirement: Clonar modelo
A ação Clonar SHALL pedir confirmação, com a descrição opcional do modelo novo (preenchida com a da origem) e, para cada template, o seletor com a opção padrão "copiar da origem" (ou "definir depois", se a origem não tem aquele template), e criar o clone pela command. O envio MUST informar só os templates escolhidos no seletor; para os mantidos em "copiar da origem", a cópia é feita pela command. Se o envio falhar, as escolhas MUST ser mantidas. Em caso de sucesso, MUST abrir o editor da versão nova devolvida pela API, onde a pessoa pode alterar a descrição do modelo e renomear os templates copiados.

#### Scenario: Clonar versão ativa
- **WHEN** a pessoa clona `COMPPIX` v2 e a maior versão é a 3
- **THEN** o portal abre o editor de `COMPPIX` v4 com dois templates `RASCUNHO` copiados do v2

#### Scenario: Editar a descrição depois do clone
- **WHEN** a pessoa clona `COMPPIX` v2, mantém a descrição sugerida e, já no editor do v4, troca a descrição e salva
- **THEN** o v4 mostra a descrição nova, e o v2 continua com a descrição de antes

#### Scenario: Clonar trocando um template
- **WHEN** a pessoa clona `COMPPIX` v2, mantém o estrutural em "copiar da origem" e usa `Variáveis TED v1` no variável
- **THEN** o portal envia só `idTemplateVariavel`, e o editor da versão nova mostra o estrutural copiado e editável e `Variáveis TED v1` somente leitura

#### Scenario: Cancelar a criação de template dentro do clone
- **WHEN** a pessoa abre Criar novo a partir do diálogo de clone e cancela
- **THEN** volta ao diálogo de clone com a descrição e as outras escolhas preservadas

#### Scenario: Template escolhido deixou de existir
- **WHEN** o clone responde 422 com `parametro = idTemplateVariavel`
- **THEN** o erro aparece junto do seletor do variável, e nenhuma versão nova é aberta

### Requirement: Publicar modelo
A ação Publicar SHALL pedir confirmação, informando que a versão publicada fica imutável e que as outras versões ativas continuam ativas. O portal MUST obter o `ETag` atual do modelo na command e enviar a publicação. Se a API responder 422, o portal MUST mostrar cada item de `errors[]` junto do checklist, sem sair da tela. Em caso de sucesso, MUST mostrar o modelo como `ATIVO`, somente leitura.

#### Scenario: Publicação aceita
- **WHEN** a pessoa publica `COMPPIX` v4 completo
- **THEN** o modelo aparece `ATIVO` e a lista mostra v2 e v4 ativas

#### Scenario: Publicação recusada
- **WHEN** a pessoa publica `COMPBOL` v2
- **THEN** vê o erro do indexador 1 junto do checklist e o modelo continua `RASCUNHO`

### Requirement: Listas de campos e de templates
O portal SHALL ter a tela de campos (lista paginada com busca por nome, filtro por tipo e criação de campo) e a tela de templates (lista paginada dos dois tipos, com filtros de situação e nome, quantidade de campos e quantos modelos usam cada template, ou "sem uso"). O detalhe de um template SHALL mostrar os campos e os modelos que o usam, com link para cada um.

#### Scenario: Buscar campo
- **WHEN** a pessoa busca `pix` na tela de campos
- **THEN** vê `chave_pix_recebedor`

#### Scenario: Template órfão
- **WHEN** a pessoa filtra templates em `RASCUNHO` e abre um que nenhum modelo usa
- **THEN** o detalhe mostra "não usado por nenhum modelo"

#### Scenario: Uso na lista de templates
- **WHEN** a pessoa abre a lista de templates estruturais com o seed carregado
- **THEN** `Estrutura PIX v2` aparece com 1 modelo, e um template que nenhum modelo referencia aparece como "sem uso"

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

### Requirement: Seletor de template
O portal SHALL oferecer, nas telas de criação, clone e edição de rascunho, o mesmo seletor para o template estrutural e para o variável. O seletor SHALL listar, pela query, os templates do tipo, de forma paginada (10 por página), com filtro por nome e por situação, mostrando em cada item `nome`, situação, quantidade de campos, data de atualização, quantos modelos o usam (ou "sem uso") e, no estrutural, se há indexador na posição 1. A busca por nome MUST aguardar uma pausa na digitação antes de consultar. Cada item SHALL oferecer uma prévia com os campos e os modelos que usam o template, a ação **Usar** (referencia o template existente) e a ação **Copiar** (cria um template novo em `RASCUNHO` com os mesmos campos). O seletor SHALL oferecer também **Criar novo** (template vazio). Copiar e Criar novo MUST pedir nome (obrigatório) e descrição, criar o template pela command e deixá-lo escolhido; na cópia, os dois campos vêm sugeridos a partir da origem, com o nome limitado a 100 caracteres.

Ao usar um template `PUBLICADO`, o seletor MUST informar que os campos ficam somente para leitura. Ao usar um template `RASCUNHO` referenciado por outro modelo, MUST avisar quais modelos o usam, que a edição afeta todos e que a publicação de um deles torna o template imutável, destacando Copiar como alternativa; o uso MUST continuar permitido. Uma falha na listagem MUST ser mostrada no próprio seletor, com nova tentativa, sem perder o que foi digitado ou escolhido na tela.

#### Scenario: Buscar e usar um publicado
- **WHEN** a pessoa busca `pix` no seletor estrutural e escolhe Usar em `Estrutura PIX v2`
- **THEN** o template fica escolhido, com o aviso de que os campos são somente leitura, e nenhum template é criado

#### Scenario: Copiar um template
- **WHEN** a pessoa escolhe Copiar em `Variáveis PIX v2` e confirma o nome `Variáveis DOC v1`
- **THEN** o portal cria o template com `idTemplateOrigem` igual ao id de `Variáveis PIX v2` e deixa `Variáveis DOC v1` escolhido

#### Scenario: Criar template vazio
- **WHEN** a pessoa escolhe Criar novo e informa o nome
- **THEN** o portal cria o template sem origem e o deixa escolhido

#### Scenario: Rascunho usado por outro modelo
- **WHEN** a pessoa escolhe Usar em `Estrutura PIX v3 (rascunho)` para um modelo que não é o `COMPPIX` v3
- **THEN** vê o aviso citando `COMPPIX` v3, com Copiar em destaque, e pode confirmar o uso mesmo assim

#### Scenario: Rascunho sem uso
- **WHEN** existe um template `RASCUNHO` que nenhum modelo referencia
- **THEN** ele aparece na lista como "sem uso" e pode ser usado sem aviso

#### Scenario: Uma consulta por pausa
- **WHEN** a pessoa digita `boleto` sem pausar
- **THEN** o portal faz uma única consulta com o termo completo, e não uma por tecla

#### Scenario: Query fora do ar
- **WHEN** a listagem de templates responde 503
- **THEN** o seletor mostra a indisponibilidade com nova tentativa, e a descrição já digitada continua na tela

