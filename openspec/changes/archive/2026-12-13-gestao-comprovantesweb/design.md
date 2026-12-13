## Context

O repositório tem duas APIs Java (query em `:9080`, command em `:9081`) sobre o mesmo PostgreSQL, com contratos
OpenAPI 3.1 em `docs/contratos-rest/` como fonte da verdade. Não há front-end nenhum. As duas APIs **proíbem CORS**
(`GarantiasEstaticasTest` da command barra `@CrossOrigin`), porque essa responsabilidade é da camada web. A
escrita exige `Idempotency-Key` em todo `POST` e `If-Match` em toda alteração, e todos os erros seguem a RFC 9457.

O portal é um protótipo para uma pessoa ou poucas, em `localhost`, sem login nem auditoria. Ambiente: Windows 11,
Node 24 e npm 12. As faixas de portas reservadas do Windows mudam a cada boot (hoje 2940–3039 inclui a 3000). No
modo auto, a instalação de pacotes externos pode ser negada.

```
 navegador ──► http://localhost:5173 (Vite dev server, só loopback)
                 ├─ /            → SPA React
                 ├─ /api/query/*   ──proxy──► http://localhost:9080/*
                 └─ /api/command/* ──proxy──► http://localhost:9081/*
```

## Goals / Non-Goals

**Goals:**
- Fluxo completo listar → detalhar → criar ou clonar → editar → publicar, com os contratos reais.
- Tipos derivados do contrato, para a tela quebrar na compilação quando o contrato mudar.
- Tratamento correto de idempotência, concorrência otimista e Problem Details.

**Non-Goals:** build de produção servido, implantação, login, auditoria, i18n, e2e automatizado com navegador,
mudanças nas APIs.

## Decisions

### D1. Vite + React + TypeScript (estrito), em `apps/gestao-comprovantesweb`
SPA com React Router. `tsconfig` com `strict` e `noUncheckedIndexedAccess`. Scripts: `dev`, `test`,
`typecheck`, `lint`, `gerar:api`.
*Alternativas:* Next.js (SSR e rotas de servidor sem uso num protótipo local, e porta padrão 3000, hoje
reservada); Create React App (descontinuado).

### D2. Proxy do Vite em vez de CORS
`server.proxy` encaminha `/api/query` e `/api/command` com `rewrite` do prefixo. Os alvos vêm de `QUERY_URL` e
`COMMAND_URL` (padrões 9080 e 9081). `server.host = '127.0.0.1'`, `server.port = PORTAL_PORT ?? 5173` e
`strictPort: true`, para que uma porta reservada falhe explicitamente.
*Alternativa:* habilitar CORS nas APIs (com `Access-Control-Expose-Headers: ETag, Location`). Descartada: quebra
uma garantia estática das APIs e põe nelas uma responsabilidade que é do gateway.
*Consequência:* sem o servidor de dev o portal não funciona. Aceito para um protótipo.

### D3. Tipos gerados do contrato: `openapi-typescript` + `openapi-fetch`
`npm run gerar:api` gera `src/api/gerado/query.ts` e `src/api/gerado/command.ts` a partir dos dois `openapi.yaml`.
Os arquivos gerados são versionados, e o `typecheck` falha se ficarem defasados (o CI local roda `gerar:api` e
compara com `git diff --exit-code`). Dois clientes `openapi-fetch` com `baseUrl` `/api/query` e `/api/command`.
*Alternativas:* tipos escritos à mão (divergem do contrato em silêncio); `orval` ou `openapi-generator` (geram
hooks e classes demais para o tamanho do protótipo).

### D4. Estado do servidor com TanStack Query; formulários com React Hook Form
Chaves de cache por recurso (`['modelos', filtros]`, `['modelo', id, v]`, `['template', tipo, id]`,
`['campos', filtros]`). Toda mutação bem-sucedida invalida as chaves afetadas (requisito "Dados sempre atuais").
Sem `retry` automático nas mutações (o contrato proíbe repetir sem a decisão do cliente). Nas consultas, `retry`
desligado para 4xx e no máximo 1 para falha de rede. Formulários com React Hook Form, e validação com Zod
espelhando as regras do contrato (padrão de `idModelo`, tamanhos, regras da lista de associações). O schema Zod
é a validação da tela. A API continua sendo a autoridade.
*Alternativa:* Redux ou Zustand para dados do servidor. Descartada: o problema é cache e invalidação, que o
TanStack Query resolve.

### D5. Componentes com Mantine
Mantine (tabela, formulário, modal, notificações, badges de situação) instalado via npm, sem CLI de geração.
*Alternativa:* shadcn/ui + Tailwind. Descartada: depende de CLI (`npx shadcn`), que costuma ser bloqueado neste
ambiente, e de mais configuração. MUI: mais pesado, sem ganho para o protótipo.

### D6. Camada `api/` com três responsabilidades explícitas
```
 src/api/
   clientes.ts        dois clientes openapi-fetch
   problema.ts        Problem Details → ErroApi { status, titulo, detalhe, errosPorCampo, retryAfter }
   intencao.ts        useIntencao(): guarda a Idempotency-Key de uma intenção até sucesso ou nova intenção
   etag.ts            lê o ETag da resposta e o devolve junto do recurso
   consultas/*.ts     hooks de leitura (query)
   comandos/*.ts      hooks de escrita (command), sempre com If-Match ou Idempotency-Key
```
**Idempotência:** `useIntencao` cria a chave (`crypto.randomUUID()`) quando o diálogo abre ou o formulário muda.
Ela é preservada entre tentativas e descartada no sucesso. Assim, "Tentar novamente" após 503 reenvia a mesma
chave, e um envio com dados alterados gera chave nova (evita 422 por corpo diferente).
**ETag:** o editor guarda o par (recurso, ETag) vindo do `GET` da command e o substitui pelo `ETag` de cada
resposta de escrita. Um 412 limpa o par e oferece recarregar, mantendo o rascunho do formulário em memória.
**Mapa de erros por campo:** `parametro` → caminho do formulário (`campos[2].ordem` vira `campos.2.ordem` no
React Hook Form).

### D7. Editor da lista de campos como estado local com "salvar"
A lista é editada localmente (adicionar, remover, arrastar para reordenar, indexador, nulo, descrição) e salva
num único `PUT …/campos`, coerente com a semântica de substituição inteira do contrato. A `ordem` é derivada da
posição na tela (1..n). O indexador é um seletor 1–5 que mostra as posições livres. Sair com alterações não salvas
pede confirmação.
*Alternativa:* salvar a cada mudança. Descartada: cada salvamento troca o `ETag` e multiplica os 412 sem ganho.

### D8. Fluxo de criação de template a partir do editor
"Criar template estrutural" faz `POST /templates-estruturais` (com chave de intenção) e depois `PATCH` do modelo
vinculando o template (com o `ETag` do modelo). São duas requisições, não atômicas: se a segunda falhar, o
template fica órfão em `RASCUNHO`, e o editor mostra "template criado, mas não vinculado" com a ação "vincular",
que repete só o `PATCH`. A tela de templates lista órfãos.
*Alternativa:* uma rota composta na command. Descartada nesta change: o órfão é recuperável e visível, e o clone
(caminho principal de versão nova) já é atômico no backend.

### D9. Testes
- **Unidade e componentes:** Vitest + Testing Library + MSW. Os handlers do MSW respondem com os `examples` dos
  `openapi.yaml` e com Problem Details. Testes para `problema.ts`, `useIntencao` (mesma chave no retry, nova chave
  ao mudar os dados), validações Zod da lista de campos, e telas (lista com filtros na URL, checklist, 412, 422
  por linha, 503 com retry).
- **Contrato do front:** `typecheck` com os tipos regenerados.
- **Ponta a ponta:** roteiro executado com banco, query, command e portal de pé (os critérios da proposta),
  registrado com a saída e capturas. Pode ser feito com automação de navegador da sessão, se houver. Playwright
  fica fora por baixar navegadores e depender de instalação externa.

## Risks / Trade-offs

- [`npm install` negado no modo auto] → a tarefa 1.1 pede à pessoa que rode `! npm install` e registra isso.
  Sem dependências, nada da change avança.
- [Porta 5173 cair numa faixa reservada após reboot] → `strictPort` falha com mensagem, e `PORTAL_PORT` troca a porta.
- [As changes de query e command mudarem o contrato durante a implementação] → os tipos regenerados quebram a
  compilação no ponto exato. O MSW usa os exemplos do contrato.
- [Template órfão ao criar e vincular] → D8: recuperável na tela.
- [Sem autenticação] → aceito: o portal só escuta em loopback, e as APIs também são locais.
- [Divergência entre a validação Zod e a da API] → a API é a autoridade, e os erros dela são mostrados por campo (D6).

## Migration Plan

Aplicação nova. Subida: banco (`docker compose`), query e command (`mvn spring-boot:run`), depois
`npm install` (uma vez) e `npm run dev` em `apps/gestao-comprovantesweb`. Rollback: parar o servidor de dev.
Nada fica gravado fora das APIs.

## Open Questions

- Herdadas da change de command (P1–P5): mudam textos e diálogos (por exemplo, o aviso de publicação e o nome
  sugerido dos templates copiados), não a arquitetura.
- Agrupar versões por `idModelo` na lista (a query não agrupa e a paginação corta grupos): fica para depois de usar o protótipo.
