## 1. Esqueleto

- [x] 1.1 Criar `apps/gestao-comprovantesweb` (Vite + React + TypeScript estrito, design D1) com `package.json` escrito à mão (sem `npm create`/`npx`), React Router, Mantine, TanStack Query, React Hook Form, Zod, `openapi-fetch`, `openapi-typescript`, Vitest, Testing Library e MSW. Se a instalação for negada no modo auto, pedir à pessoa `! npm install` e registrar. Prova: `npm run typecheck` e `npm test` (um teste de fumaça) passam, com a saída lida.
- [x] 1.2 Proxy e servidor (design D2): `/api/query` e `/api/command` com `rewrite`, alvos de `QUERY_URL`/`COMMAND_URL`, `host 127.0.0.1`, `PORTAL_PORT` com `strictPort`. Prova: com a query de pé, `curl -i http://127.0.0.1:5173/api/query/modelos` devolve 200 com JSON; com a porta ocupada, `npm run dev` falha nomeando a porta.
- [x] 1.3 `npm run gerar:api` (design D3), gerando `src/api/gerado/{query,command}.ts` a partir dos `openapi.yaml`, e um script de verificação que regenera e falha com diferença. Prova: o script passa com os arquivos versionados; alterar um schema localmente faz o `typecheck` ou a verificação falhar (depois revertido).

## 2. Camada de API (TDD: teste falhando primeiro)

- [x] 2.1 `problema.ts`: Problem Details → `ErroApi` (status, título, detalhe, `errosPorCampo` com a conversão `campos[2].ordem` → `campos.2.ordem`, `Retry-After`), mais as falhas de rede e corpo não JSON. Prova: testes Vitest para 400 com vários erros, 422 por item de lista, 412, 503 com e sem `Retry-After`, 500 e falha de rede.
- [x] 2.2 `useIntencao` (design D6): a mesma chave entre tentativas, chave nova com dados alterados ou nova abertura, e descarte no sucesso. Prova: testes de hook (Testing Library) para os três casos.
- [x] 2.3 Leitura do `ETag` e hooks de consulta (query) e de comando (command) com invalidação (design D4). Prova: testes com MSW verificando que um 503 numa mutação não repete sozinho, que uma mutação bem-sucedida invalida as chaves esperadas e que o `If-Match` enviado é o último `ETag` recebido.

## 3. Telas de leitura

- [x] 3.1 Lista de modelos com filtros e página na URL e indicação de situação (requisito "Lista de modelos"). Prova: testes de componente com MSW (ativos, várias ativas sem "vigente", lista vazia, URL preservada ao recarregar).
- [x] 3.2 Detalhe do modelo com templates, campos, descrição efetiva com origem, template "não vinculado", ações por situação e checklist (requisitos "Detalhe da estrutura do modelo" e "Checklist de publicação"). Prova: testes de componente para `COMPTED` v1 (5 indexadores, só Clonar), rascunho sem templates e `COMPBOL` v2 (indexador 1 pendente).
- [x] 3.3 Telas de campos e de templates, com busca, filtros, detalhe com "usado por" e criação de campo (requisito "Listas de campos e de templates"). Prova: testes de componente (buscar `pix`, template órfão, criar campo com 409 de nome e tipo repetidos mostrado no formulário).

## 4. Fluxos de escrita

- [x] 4.1 Novo modelo (requisito "Criar modelo"): validação Zod de `idModelo` com conversão para maiúsculas, sem campo de versão, 409 com atalho para a lista filtrada e abertura do editor da v1 no sucesso. Prova: testes de componente para os três cenários.
- [x] 4.2 Editor do rascunho: descrição do modelo, criar e vincular template com a recuperação de "criado, mas não vinculado" (design D8), renomear template e templates `PUBLICADO` somente para leitura. Prova: testes de componente, incluindo a falha do `PATCH` de vínculo seguida da ação "vincular".
- [x] 4.3 Editor da lista de campos (design D7): adicionar pela busca, criar campo sem perder a lista, remover, reordenar, indexador 1–5 com as posições livres, aceita nulo, descrição no template, as validações da tela (repetidos, indexador nulo, mais de 200 itens), aviso de "usado por" e confirmação ao sair sem salvar. Prova: testes de componente para "Montar o template estrutural", "Indexador que aceita nulo", "Criar campo dentro do editor", "Template usado por outro modelo" e 422 em `campos[1].idCampo` mostrado na segunda linha.
- [x] 4.4 Clonar e publicar (requisitos "Clonar modelo" e "Publicar modelo"): diálogos com confirmação e chave de intenção; publicar busca o `ETag` na command; 422 junto do checklist. Prova: testes de componente para clonar (abre o editor da versão devolvida e a descrição é editável e salva com `PATCH`), duplo clique (uma requisição), publicação aceita e recusada.
- [x] 4.5 Tratamento de erros transversal (requisito "Tratamento dos erros dos contratos"): 412 com recarregar e a lista digitada preservada, 404 com volta, 503 com "tentar novamente" usando a mesma chave, 500 genérico. Prova: testes de componente para "Edição concorrente", "Command fora do ar" e "Repetir depois de indisponibilidade" (o MSW conta um único recurso criado para a mesma chave).

## 5. Documentação e ponta a ponta

- [x] 5.1 `README.md` de `apps/gestao-comprovantesweb`: pré-requisitos, `npm install`, variáveis (`PORTAL_PORT`, `QUERY_URL`, `COMMAND_URL`), ordem de subida (banco, query, command, portal), scripts e como regenerar os tipos. Atualizar `IMPLEMENTACAO_SUMARIO.md`.
- [x] 5.2 Roteiro ponta a ponta com as changes `gestao-comprovantesquery-listagens` e `gestao-comprovantescommand-publicacao-clone` implementadas, banco recém-criado e as três aplicações de pé: executar cada critério observável da proposta (ativos do seed; clonar `COMPPIX` v2 → v4, alterar a descrição, renomear, adicionar `canal_pagamento`, publicar e ver v2 e v4 ativas; publicar `COMPBOL` v2 recusado; duas abas com 412; command parada com 503 e retry sem duplicata). Prova: registro do resultado de cada passo (capturas ou saída da automação de navegador) e consulta SQL confirmando um único template criado no passo do retry.
- [x] 5.3 `npm run typecheck`, `npm run lint` e `npm test` verdes. Prova: saída lida, sem testes pulados.

## 6. Revisão

- [x] 6.1 Revisão de código do portal (o `java-revisor` não se aplica, porque não há código Java), com foco em idempotência (chave por intenção), uso do `If-Match`, tratamento de Problem Details e ausência de chamadas diretas às portas 9080/9081 a partir do navegador. Prova: relatório da revisão; pendências corrigidas e revisadas de novo.
