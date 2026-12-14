## 1. Contratos

- [x] 1.1 Command, em `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`: `TemplateCriacao` com `idTemplateOrigem` opcional e 422 no `POST` dos dois tipos; `ClonagemModelo` com `idTemplateEstrutural` e `idTemplateVariavel` opcionais e não nulos (design D2), com exemplos e 422 de template inexistente; `TemplateAlteracao` inalterado. Prova: `mvn -q test -Dtest=ExemplosContratoTest,ContratoCamelCaseTest` verde, com casos novos que rejeitam `idTemplateVariavel: null` no clone e `idTemplateOrigem` no `PATCH`.
- [x] 1.2 Query, em `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml`: `TemplateResumo` com `quantidadeModelosQueUsam` e `possuiIndexador1` (nulo no variável), obrigatórios, com exemplos. Prova: `ExemplosContratoTest` da query verde, e `ContratoOpenApiTest` falhando antes da tarefa 2.1 (RED).

## 2. Query (TDD: teste falhando primeiro)

- [x] 2.1 `TemplateResumo`, `CatalogoTemplatesJdbc` e a representação web com os dois campos (design D5). Prova: `CatalogoTemplatesJdbcTest` e `TemplatesApiTest` cobrindo "Uso do template", "Template sem uso", "Indexador 1" e "Indexador em template variável"; `ContratoOpenApiTest` verde.
- [x] 2.2 Conferir o plano da listagem com volume sintético (10 mil templates e 10 mil modelos). Prova: `EXPLAIN (ANALYZE, BUFFERS)` com a saída registrada, mostrando as subconsultas atendidas pelos índices de `modelo` e de associação, e executadas só para as linhas da página.

## 3. Command (TDD: teste falhando primeiro)

- [x] 3.1 `NovoTemplate` com `idTemplateOrigem` opcional e forma canônica que só o inclui quando informado (design D4). Prova: `CorpoCanonicoTest` com o hash de um corpo sem origem igual ao valor de hoje, fixado no teste, e hash diferente com origem; `AgregadosTest` ou equivalente para UUID malformado.
- [x] 3.2 `CriarTemplateService` com cópia da origem na mesma transação e releitura do template (design D3), nos dois tipos, com conjunto de propriedades próprio do `POST`. Prova: `TemplatesApiTest` cobrindo todos os cenários novos do requisito "Criar template" (cópia de publicado com origem inalterada, cópia editável, descrição não herdada, origem inexistente, origem do outro tipo, retry, `idTemplateOrigem` no `PATCH` → 400).
- [x] 3.3 Atomicidade da cópia. Prova: teste de integração nos moldes de `ClonagemAtomicidadeTest`, com falha injetada em `copiarAssociacoes`, que não deixa template novo nem chave de idempotência gravada.
- [x] 3.4 `ClonagemModelo` com os dois ids opcionais e forma canônica estável para corpos sem eles (design D2 e D4); no controller, `null` explícito recusado, porque `CorpoJson.texto()` não o distingue de ausente. Prova: `CorpoCanonicoTest` com o hash de `{}` e de `{descricao}` iguais aos de hoje, e `ClonagemModeloApiTest` com `idTemplateVariavel: null` → 400 apontando a propriedade e nada criado.
- [x] 3.5 `ClonarModeloService` referenciando os templates informados e copiando só os ausentes, com a ordem de recusas do D2. Prova: `ClonagemModeloApiTest` cobrindo os cenários novos do requisito "Clonar modelo como nova versão", com contagem de linhas em `template_estrutural` e `template_variavel` antes e depois; os cenários antigos continuam verdes sem alteração.
- [x] 3.6 Contrato e suíte completa. Prova: `ContratoOpenApiTest` verde para as respostas novas; `mvn -q verify` verde na command e na query, saída lida, sem testes pulados.
- [x] 3.7 Recusar com 400 `descricao: null` no clone (decisão da pessoa em 2026-12-14): o contrato já não permite `null`, mas a borda o tratava como ausente e herdava a descrição da origem. Prova: teste de API falhando antes (201) e passando depois, sem nenhum registro criado; suíte completa da command.

## 4. Portal: base

- [x] 4.1 `npm run gerar:api` e ajuste dos handlers e exemplos do MSW. Prova: `npm run verificar:api` e `npm run typecheck` com código 0.
- [x] 4.2 `useCriarTemplate` com `idTemplateOrigem`; criar modelo, clonar e alterar vínculo invalidando também `templates` e `template` (design D10). Prova: `comandos.test.tsx` verificando as chaves invalidadas em cada mutação.
- [x] 4.3 `ModalTemplate` com origem opcional: nome e descrição sugeridos, nome limitado a 100 caracteres. Prova: teste de componente para criar vazio, copiar (o corpo enviado traz `idTemplateOrigem`) e 422 em `idTemplateOrigem` mostrado no modal.
- [x] 4.4 `SeletorTemplate` (design D1 e D6): lista paginada, filtros, busca com pausa de 300 ms, prévia, Usar, Copiar, Criar novo, avisos e opções extras por contexto. Prova: testes de componente para os sete cenários do requisito "Seletor de template", incluindo a contagem de requisições em "Uma consulta por pausa".

## 5. Portal: telas

- [x] 5.1 Regressão da troca de template (design D9), escrita antes da implementação de "Trocar": A → B → A seguido de salvar envia os campos e o `ETag` de A. Prova: o teste falha sem `key={idTemplate}` (saída registrada) e passa com a correção.
- [x] 5.2 Editor: vincular pelo seletor, Trocar, Desvincular, copiar o publicado para editar, confirmação com alterações não salvas, erro de vínculo visível com template já vinculado e ações do modelo desabilitadas durante o `PATCH`. Prova: `EditorRascunho.test.tsx` cobrindo os cenários novos de "Editar rascunho"; os testes existentes continuam verdes.
- [x] 5.3 Clonar: `DialogoClonar` lendo a origem por `useModelo`, com os dois seletores, o padrão "copiar da origem" e a chave de intenção incluindo as escolhas. Prova: `ClonarPublicar.test.tsx` cobrindo os três cenários novos de "Clonar modelo" e verificando que o padrão envia o corpo sem ids de template.
- [x] 5.4 Novo modelo: conferência do código na query, versões com Clonar, seletores liberados conforme o D7 e envio com os ids. Prova: `NovoModelo.test.tsx` cobrindo os cenários de "Criar modelo", incluindo conferência indisponível, 409 no intervalo e repetição após 503 com um único template criado.
- [x] 5.5 Lista de templates com a coluna de uso. Prova: `templates.test.tsx` cobrindo "Uso na lista de templates".
- [x] 5.6 Suíte do portal. Prova: `npm run typecheck`, `npm run lint` e `npm test` verdes, saída lida, sem testes pulados.

## 6. Documentação e ponta a ponta

- [x] 6.1 Atualizar os READMEs dos dois contratos e do portal, `IMPLEMENTACAO_SUMARIO.md` e as coleções Bruno (copiar template, clonar com template informado, clone com template inexistente). Prova: requisições novas executadas contra as aplicações de pé, com a saída registrada.
- [x] 6.2 Roteiro ponta a ponta com banco recém-criado, query, command e portal de pé: executar cada critério observável da proposta. Prova: resultado registrado por passo (capturas ou saída da automação) e consultas SQL confirmando que o clone com variável informado criou um único template e que A → B → A não alterou os campos de B.

## 7. Revisão

- [x] 7.1 Revisão do código do portal, com foco na troca de template (formulário, `ETag` e cache), chave por intenção e tratamento dos erros. Prova: relatório da revisão, com pendências corrigidas e revisadas de novo.
- [x] 7.2 Auditoria do `java-revisor` (modo `auditoria`) sobre as mudanças em `apps/gestao-comprovantescommand` e `apps/gestao-comprovantesquery`, com veredicto APROVADO. Prova: relatório do agent; auditoria repetida até APROVADO.
