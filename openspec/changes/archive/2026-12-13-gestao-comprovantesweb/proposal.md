## Why

Hoje o catálogo de modelos de comprovante só é mantido por chamadas REST (Bruno) ou SQL. Quem tem permissão para
cuidar do catálogo precisa de uma tela para ver os modelos e as versões, entender a estrutura de cada uma, montar
versões novas e publicá-las sem conhecer ids, `ETag` ou `Idempotency-Key`. O portal é um **protótipo local**: o
objetivo é validar o fluxo de trabalho antes de pensar em implantação, login ou auditoria.

## What Changes

- Aplicação web nova `apps/gestao-comprovantesweb` (TypeScript + React, Vite), que sobe só em `localhost`.
  **Não é aplicação Java**: `criar-aplicacao-java` não se aplica.
- Telas e ações:
  - **Modelos:** lista paginada com situação (`RASCUNHO`, `ATIVO`, `INATIVO`), com filtros de situação e `idModelo`.
  - **Detalhe do modelo:** cabeçalho, os dois templates com campos, ordem, indexadores, obrigatoriedade e
    descrições, e um checklist de publicação.
  - **Novo modelo:** `idModelo` e descrição. A versão é atribuída pelo backend.
  - **Editor de rascunho:** descrição do modelo; criar ou vincular template estrutural e variável; renomear
    template; montar a lista de campos (buscar, adicionar, reordenar, indexador, aceita nulo, descrição no template).
  - **Campos:** lista com busca e criação de campo, também acessível de dentro do editor.
  - **Templates:** lista com filtros e detalhe com "usado por".
  - **Clonar** qualquer versão (cria o próximo rascunho com templates copiados) e **publicar** um rascunho.
- Toda **consulta** de tela vem da `gestao-comprovantesquery`. A **escrita** vai para a
  `gestao-comprovantescommand`, e a visão editável do command (`GET` com `ETag`) é usada só ao abrir ou salvar uma
  edição.
- Os navegadores falam com as duas APIs por **proxy do servidor de desenvolvimento** (mesma origem): nenhum backend
  ganha CORS.
- Os tipos das APIs são gerados dos `openapi.yaml` em `docs/contratos-rest/`. O contrato continua sendo a fonte da verdade.

Depende de: `gestao-comprovantesquery-listagens` (campos e templates) e
`gestao-comprovantescommand-publicacao-clone` (publicar, clonar, versão automática, `PATCH` do variável). Pode ser
construído antes, com mocks gerados do contrato. A prova ponta a ponta exige as duas.

## Critérios observáveis (DoR)

- Com o seed e as três aplicações de pé, a pessoa abre `http://localhost:5173`, filtra "Ativos" e vê `COMPPIX` v2,
  `COMPTED` v1 e `COMPBOL` v1.
- Ela clona `COMPPIX` v2, cai no editor do `COMPPIX` v4, altera a descrição do modelo, renomeia os dois templates, adiciona `canal_pagamento` ao
  variável, salva e publica. A lista passa a mostrar v2 e v4 `ATIVO`.
- Publicar `COMPBOL` v2 mostra, sem sair da tela, a violação "falta indexador na posição 1".
- Editar o mesmo rascunho em duas abas e salvar na segunda mostra "alterado por outra pessoa" e oferece recarregar.
- Com a command parada, salvar mostra "serviço indisponível, tente novamente", e tentar de novo após a volta não
  cria nada em duplicidade.

Limites: tráfego de uma ou poucas pessoas. Listas paginadas em 20 (máximo 100, o teto das APIs). Os limites dos
corpos (lista de associações de até 200 itens, textos de 100 e 1000 caracteres) são checados também na tela.

## Fora de escopo

Login, autorização e auditoria (quem alterou, quando); implantação fora de `localhost`, build de produção servido
e HTTPS; inativar e reativar versão; excluir modelo, template ou campo; alterar campo; internacionalização (a
interface é em português); acessibilidade além do padrão da biblioteca de componentes; testes ponta a ponta
automatizados com navegador (o roteiro ponta a ponta é executado e registrado, ver design).

## Capabilities

### New Capabilities
- `portal-gestao-catalogo`: comportamento do portal web de gestão do catálogo (telas, fluxos de criação, edição,
  clone e publicação, tratamento de erros dos contratos e execução local).

### Modified Capabilities
<!-- nenhuma: as mudanças de API estão nas changes de query e command -->

## Impact

- Código novo em `apps/gestao-comprovantesweb` (Node 24, npm). Dependências npm novas (React, Vite, biblioteca de
  componentes, cliente HTTP tipado, TanStack Query, Vitest, Testing Library, MSW).
- Nenhuma mudança nas APIs nem no banco nesta change.
- Ambiente: no modo auto, a instalação de pacotes pode ser negada (memória do projeto), e o `npm install` talvez
  precise ser rodado pela pessoa. A porta 3000 está hoje numa faixa reservada do Windows, por isso o padrão é 5173,
  configurável.
