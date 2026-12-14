# gestao-comprovantesweb

Portal web protótipo para gestão do catálogo de modelos de comprovante: lista e detalhe de modelos, campos e templates,
criação de modelo, edição do rascunho, clone e publicação. Uso local (`localhost`), sem login.

O portal fala só com as APIs `gestao-comprovantesquery` (leitura, porta 9080) e `gestao-comprovantescommand` (escrita, porta 9081),
sempre pelo proxy do servidor de desenvolvimento. O navegador nunca chama as portas 9080/9081 diretamente.

## Pré-requisitos

- Node 24 (`engines` do `package.json`) e npm
- Docker (banco do catálogo)
- Java 25 e Maven (APIs query e command)

## Instalação

```
cd apps/gestao-comprovantesweb
npm install
```

Feito uma vez. As dependências são escritas à mão no `package.json` (sem `npm create` nem `npx`).

## Variáveis

| Variável      | Padrão                  | Função                                                          |
|---------------|-------------------------|-----------------------------------------------------------------|
| `PORTAL_PORT` | `5173`                  | Porta do servidor de desenvolvimento (`127.0.0.1`, `strictPort`) |
| `QUERY_URL`   | `http://localhost:9080` | Alvo do proxy `/api/query` (API de leitura)                     |
| `COMMAND_URL` | `http://localhost:9081` | Alvo do proxy `/api/command` (API de escrita)                   |

A porta 3000 fica numa faixa reservada do Windows em algumas máquinas; por isso o padrão é a 5173.

## Ordem de subida

1. **Banco** com as migrations até a `v1.0.09` (`infra/local/postgres`, ver o README de lá). Volume novo aplica todas as migrations.
2. **API query** (`apps/gestao-comprovantesquery`, `mvn spring-boot:run`), porta 9080. Variáveis `DB_HOST`, `DB_PORT`, `DB_NAME`,
   `DB_CATALOGO_LEITURA_PASSWORD` (role `catalogo_leitura`, só leitura).
3. **API command** (`apps/gestao-comprovantescommand`, `mvn spring-boot:run`), porta 9081. Variáveis `DB_HOST`, `DB_PORT`, `DB_NAME`,
   `DB_CATALOGO_ESCRITA_PASSWORD` (role `catalogo_escrita`).
4. **Portal**: `npm run dev` nesta pasta. Abrir `http://127.0.0.1:5173`.

Confira as APIs com `GET /disponibilidade` (9080 e 9081) antes de abrir o portal. O servidor de desenvolvimento sobe mesmo sem as
APIs; com elas fora do ar, as telas mostram o erro correspondente.

Para parar: encerrar o `npm run dev` (não há estado gravado fora das APIs).

## Scripts

| Script                | O que faz                                                                                  |
|-----------------------|--------------------------------------------------------------------------------------------|
| `npm run dev`         | Servidor de desenvolvimento Vite com o proxy `/api/query` e `/api/command`                  |
| `npm test`            | Testes Vitest (Testing Library e MSW, ambiente jsdom), uma execução sem modo de observação  |
| `npm run typecheck`   | `tsc -b` com TypeScript estrito                                                            |
| `npm run lint`        | ESLint sobre o projeto                                                                     |
| `npm run gerar:api`   | Regenera os tipos em `src/api/gerado` a partir dos contratos OpenAPI                        |
| `npm run verificar:api` | Regenera os tipos num diretório temporário e falha se algum arquivo versionado divergir  |

## Como regenerar os tipos da API

Os tipos de `src/api/gerado/query.ts` e `src/api/gerado/command.ts` vêm de
`docs/contratos-rest/gestao-comprovantesquery/openapi.yaml` e `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`.
Quando um contrato mudar:

1. `npm run gerar:api`
2. `npm run typecheck` e `npm test`
3. `npm run verificar:api` deve sair com código 0 ("Tipos gerados estão em dia com os contratos OpenAPI.")

`verificar:api` falha quando um contrato mudou sem regeneração. Não editar os arquivos de `gerado` à mão.

## Estrutura de pastas

```
src/
  api/          clientes tipados (openapi-fetch), Problem Details (problema.ts), ETag (etag.ts),
                chave de intenção (intencao.ts), chaves do cache (chaves.ts), executar.ts
    consultas/  hooks de leitura (TanStack Query) sobre a query
    comandos/   hooks de escrita sobre a command (criar, alterar, clonar, publicar, substituir campos)
    gerado/     tipos gerados dos contratos OpenAPI (não editar)
  telas/        campos/, modelos/ (lista, detalhe, novo modelo, editor do rascunho, clone, publicação, seletor de template), templates/
  componentes/  Layout, EstadoErro, Situacao, ChecklistPublicacao, TabelaCampos, EmBreve
  utilitarios/  formatação de datas e parâmetros de URL
  teste/        setup do Vitest, MSW e renderização com provedores
scripts/        geração e verificação dos tipos da API
```

## Decisões

- **Proxy em vez de CORS.** As APIs não têm CORS. O navegador fala com `/api/query` e `/api/command` na mesma origem, e o
  servidor de desenvolvimento repassa para `QUERY_URL` e `COMMAND_URL` (reescrevendo o prefixo). Não há CORS aberto nas APIs.
- **Chave de intenção (`Idempotency-Key`).** Cada intenção de escrita (criar modelo, clonar, criar template, publicar) recebe uma
  chave que é reutilizada em toda repetição, inclusive depois de 503 ou falha de rede, enquanto os dados não mudam. A chave é
  trocada quando os dados mudam, quando a tela é aberta de novo e depois do sucesso. Assim, "tentar novamente" nunca cria duplicata.
  Nenhuma mutação repete sozinha.
- **ETag.** Toda leitura de edição (`GET` da command) guarda o `ETag` como veio. Alterações (`PATCH`, `PUT`, publicação) enviam
  `If-Match` com o último `ETag` recebido; a resposta de sucesso substitui o `ETag` no cache. 412 mostra "alterado por outra
  pessoa" e oferece recarregar, sem perder o texto digitado.
- **Problem Details.** `problema.ts` converte a resposta de erro para um formato único (`ErroApi`), com `errosPorCampo` a partir de
  `errors[]` (`campos[2].ordem` vira `campos.2.ordem`) e `Retry-After` quando existir. Corpo que não é JSON e falha de rede
  também viram erro tratado.

## Escolha de template

O mesmo seletor (`src/telas/modelos/SeletorTemplate.tsx`) atende Novo modelo, Clonar e o editor do rascunho, para o template
estrutural e para o variável. Ele lista os templates pela query, 10 por página, com filtro por situação e por nome (a busca
só dispara 300 ms depois da última tecla). Cada linha mostra situação, campos, uso ("sem uso" ou o número de modelos) e, no
estrutural, indexador 1. A **Prévia** abre os campos e os modelos que usam o template.

- **Usar** referencia o template. Um publicado fica somente leitura. Um rascunho que outro modelo já usa pede confirmação, com a
  lista dos modelos e o botão **Copiar** em destaque.
- **Copiar** e **Criar novo** abrem o `ModalTemplate`, que cria o template pela command (a cópia manda `idTemplateOrigem`, com
  nome e descrição sugeridos da origem) e deixa o template criado como escolha.

Nas telas:

- **Novo modelo** (`NovoModelo.tsx`): depois de digitar um código válido e de uma pausa, confere na query se ele existe. Se existir,
  lista as versões com **Clonar** no lugar dos seletores. Se a conferência falhar, os seletores ficam liberados e o envio decide.
- **Clonar** (`ClonarModelo.tsx`): cada seletor começa em "copiar da origem" (ou "definir depois", se a origem não tem aquele
  template). Só os templates trocados são enviados.
- **Editor do rascunho** (`BlocoTemplate.tsx`, `EditorRascunho.tsx`): template vinculado tem **Trocar** (pede confirmação se há
  alteração não salva) e **Desvincular**. Template publicado é somente leitura, com **Copiar para editar**. Sem template, aparece
  o seletor. Cada template tem seus próprios formulários, e a troca os desmonta. Falha de vínculo mostra **Vincular**, que repete
  só a ligação.
- **Lista de templates** (`src/telas/templates/ListaTemplates.tsx`): coluna **Uso**.

## Testes

`npm test` roda os testes de camada de API (Problem Details, chave de intenção, ETag, invalidação) e de tela (lista, detalhe,
campos, templates, editor, clone e publicação), com MSW no lugar das APIs.

## Limitação conhecida (resolvida)

Com a command parada, o proxy do Vite responde 502 (sem corpo de Problem Details). Isso era tratado como erro inesperado;
agora 502 e 504 sem Problem Details viram "Serviço indisponível" com "Tentar novamente", com a mesma `Idempotency-Key`.
Ver `IMPLEMENTACAO_SUMARIO.md`, seção 7.2.
