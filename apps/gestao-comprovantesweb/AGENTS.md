# gestao-comprovantesweb — instruções para agentes

Portal web **protótipo, de uso local**, para gerir o catálogo de modelos de comprovante.
Não tem login. Roda em `http://localhost:5173` e fala com as duas APIs **pelo proxy do Vite**, na mesma origem.

Leia antes de mexer: [`docs/documenta-catalogo/`](../../docs/documenta-catalogo/README.md) (manual do usuário e arquitetura).

## Stack

- React 19, TypeScript, Vite 8, Mantine 9, TanStack Query, React Router 8.
- Formulários com `react-hook-form` + `zod`. Cliente HTTP com `openapi-fetch`, tipado a partir dos contratos.
- Testes com Vitest, Testing Library e MSW. Node **24+**.

## Regras que não podem ser quebradas

1. **Leitura pela query, escrita pela command.** Listas e detalhe completo vêm de `/api/query`. `/api/command` serve para escrita
   e para o `GET` que obtém o `ETag` antes de editar, salvar ou publicar.
2. **O navegador só fala com a origem do portal.** Não adicione chamada direta a `9080` ou `9081` no código: o proxy existe para evitar CORS.
3. **Tipos gerados não se editam à mão.** Os arquivos em `src/api/gerado/` vêm de `npm run gerar:api` a partir dos contratos em `docs/contratos-rest/`.
   Após mudar um contrato, rode `npm run gerar:api` e `npm run verificar:api`.
4. **ETag em toda alteração.** Ao salvar, enviar `If-Match` com o `ETag` lido. Repetir envio usa a mesma `Idempotency-Key`; repetir não cria outro recurso.
5. **Checklist de publicação é informativo.** A regra de verdade é da command. O portal não bloqueia `Publicar` por causa do checklist.
6. **Estado na URL.** Filtros e página da lista de modelos ficam na URL (`situacao`, `idModelo`, página).
7. **Comentários em código sempre em português.**
8. **Prova é execução com saída lida.** Testes, `typecheck` e `lint` precisam rodar e ter a saída lida.

## Comandos

```bash
cd apps/gestao-comprovantesweb
npm install
npm run dev            # http://127.0.0.1:5173 (exige as APIs de pé para dados reais)
npm test               # Vitest (jsdom)
npm run typecheck      # tsc -b
npm run lint           # eslint
npm run gerar:api      # regenera src/api/gerado a partir dos contratos
npm run verificar:api  # confere se os tipos gerados estão em dia
```

### Variáveis (opcionais)

| Variável | Padrão | Uso |
|---|---|---|
| `PORTAL_PORT` | `5173` | porta do servidor de desenvolvimento (loopback) |
| `QUERY_URL` | `http://localhost:9080` | destino do proxy `/api/query` |
| `COMMAND_URL` | `http://localhost:9081` | destino do proxy `/api/command` |

## Mapa do código

```
src/
├── App.tsx              # tabela de rotas (rotas são exportadas para o main e para os testes)
├── main.tsx             # entrada: createBrowserRouter + Providers
├── providers.tsx        # Mantine, TanStack Query, notificações
├── componentes/         # Layout (menu), Situacao (badge), ChecklistPublicacao, TabelaCampos, EstadoErro
├── api/
│   ├── consultas/       # leituras (query)
│   ├── comandos/        # escritas (command): campos, modelos, templates
│   ├── gerado/          # tipos gerados dos contratos (não editar)
│   ├── etag.ts          # leitura e envio de ETag / If-Match
│   ├── intencao.ts      # guarda a Idempotency-Key da intenção de escrita (reusada nas repetições)
│   └── problema.ts      # tradução de Problem Details em mensagens para a pessoa
├── telas/
│   ├── modelos/         # ListaModelos, NovoModelo, DetalheModelo, EditorRascunho, ClonarModelo, PublicarModelo,
│   │                    # BlocoTemplate, SeletorTemplate, EditorListaCampos, ModalTemplate
│   ├── campos/          # ListaCampos, FormularioCampo
│   └── templates/       # ListaTemplates, DetalheTemplate
└── teste/               # setup de testes, envoltório com providers, exemplos e consultas MSW
```

## Rotas do portal

| Caminho | Tela |
|---|---|
| `/` e `/modelos` | lista de modelos |
| `/modelos/novo` | novo modelo |
| `/modelos/:idModelo/versoes/:versao` | detalhe do modelo |
| `/modelos/:idModelo/versoes/:versao/editar` | editor do rascunho |
| `/campos` | campos |
| `/templates` | templates |
| `/templates/:tipo/:idTemplate` | detalhe do template |

## Onde mexer

- Nova tela: arquivo em `telas/`, rota em `App.tsx`, item no menu em `componentes/Layout.tsx` (array `ITENS_MENU`).
- Nova chamada: leitura em `api/consultas/`, escrita em `api/comandos/`, sempre tipada por `api/gerado/`.
- Novo erro para a pessoa: mapear em `api/problema.ts` e, se preciso, em `telas/modelos/errosTemplate.ts`.
- Mudou o contrato? `npm run gerar:api` antes de qualquer outra coisa.

## Fontes de referência

- [`README.md`](README.md): execução e status da entrega.
- [`docs/documenta-catalogo/01-manual-do-portal.md`](../../docs/documenta-catalogo/01-manual-do-portal.md): o que cada tela faz, para o usuário.
- Spec de comportamento: `openspec/specs/portal-gestao-catalogo/spec.md`.
