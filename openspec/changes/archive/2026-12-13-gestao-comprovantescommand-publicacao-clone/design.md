## Context

A `gestao-comprovantescommand` (Spring Boot 4, hexagonal, JPA, role `catalogo_escrita`) monta rascunhos com
criação idempotente (`CriacaoIdempotente` grava status, `Location`, `ETag` e corpo junto da chave) e concorrência
otimista (`data_version` → `ETag`). A change anterior deixou dois contratos para a publicação (design D4 de
`2026-11-28-gestao-comprovantescommand`):

1. Na mesma transação e **antes** de mudar o modelo para `ATIVO`, marcar os templates `PUBLICADO` incrementando
   `data_version`. Depois de o modelo publicado, o trigger `fn_template_*_imutavel` rejeitaria o `UPDATE` do template.
2. Conceder `UPDATE (situacao)` dos templates à `catalogo_escrita`.

Decisões novas do dono do produto (proposta): o clone copia templates, publicar não inativa a vigente, várias
versões podem estar `ATIVO` e a versão é calculada pelo backend. As premissas P1 a P5 da proposta ainda serão revistas.

Fatos do banco:
- `uk_modelo_ativo` (índice único parcial, v1.0.04) impede a segunda `ATIVO`.
- O trigger `fn_modelo_imutavel` já valida o indexador 1 na publicação e trava templates (`FOR UPDATE`) e campos
  (`FOR SHARE`). Continua como rede de segurança.
- `ck_modelo_publicado_com_templates` exige os dois templates num modelo publicado.
- Sessão: `lock_timeout` 2 s e `statement_timeout` 5 s. Estouro vira 503 sem retry interno.

## Goals / Non-Goals

**Goals:**
- Publicação, clone e versão automática, atômicos e idempotentes, sem trigger novo.
- Várias versões `ATIVO`, com o banco e o verificador coerentes com a regra nova.
- `PATCH` do template variável.

**Non-Goals:** inativar e reativar (P3), clone para outro `idModelo` (P4), exclusões, alterar campo, cache.

## Decisions

### D1. Migration `v1.0.09`: só estrutura e privilégio, sem trigger
Numa transação: `DROP INDEX catalogo.uk_modelo_ativo` e
`GRANT UPDATE (situacao) ON catalogo.template_estrutural, catalogo.template_variavel TO catalogo_escrita`.
Um índice comum `(id_modelo, versao DESC)` não é necessário, porque a PK `(id_modelo, versao)` já serve ao
`max(versao)` por `id_modelo` (varredura reversa do índice).
*Alternativa:* manter `uk_modelo_ativo` e inativar a anterior na publicação. Descartada pela decisão do dono do
produto. *Risco aceito:* a `catalogo_escrita` passa a poder voltar um template a `RASCUNHO` por SQL. A regra
"só `RASCUNHO → PUBLICADO`" fica na aplicação, como já acontece com o `INSERT` de template (decisão registrada na
change anterior). O verificador ganha a checagem de invariante "modelo publicado ⇒ templates `PUBLICADO`".

### D2. Versão calculada sob advisory lock por `idModelo`
Na transação de criação e de clone, a aplicação executa
`SELECT pg_advisory_xact_lock(hashtextextended('catalogo.modelo:' || :idModelo, 0))`, depois
`SELECT max(versao) FROM catalogo.modelo WHERE id_modelo = :idModelo` e insere com `max + 1` (ou 1, na criação).
O lock é liberado no commit ou no rollback. Duas criações concorrentes do mesmo `idModelo` se enfileiram, e a
segunda enxerga a versão da primeira (novo snapshot por comando em READ COMMITTED). Quem espera além do
`lock_timeout` recebe 503.
*Alternativas:* (a) `FOR UPDATE` na última versão: não cobre um `idModelo` ainda inexistente; (b) deixar a PK
colidir e responder 409: erro por coincidência de tempo; (c) repetir internamente: proibido pela política do
contrato (sem retry interno); (d) tabela de sequência por modelo: mais uma tabela e mais um grant para o mesmo efeito.
*Colisão de hash:* dois `idModelo` diferentes com o mesmo hash de 64 bits só se serializam sem necessidade, sem
erro de correção.

### D3. Publicação: ordem dos passos e verificação antes do banco
Numa transação:

```
 0. idempotência: reserva a chave (rota com path; hash = If-Match). Replay devolve a resposta gravada
    ANTES de qualquer checagem de ETag (senão o retry de sucesso viraria 412/409)
 1. SELECT modelo FOR UPDATE           → 404 | 409 se não RASCUNHO | 412 se data_version ≠ If-Match
 2. SELECT templates FOR UPDATE        (estrutural, depois variável: mesma ordem do trigger)
 3. pré-condições, todas juntas        → 422 errors[] (estrutural ausente, variável ausente, sem indexador 1)
 4. UPDATE template SET situacao = 'PUBLICADO', data_version + 1   (só os RASCUNHO)
 5. UPDATE modelo SET situacao = 'ATIVO', data_version + 1, data_hora_atualizacao = now()
    └─ o trigger fn_modelo_imutavel revalida (rede de segurança; 23514 → 409)
```

O passo 2 se enfileira com qualquer `PUT …/campos` em curso, porque a substituição atualiza a linha do template
(`data_version`). A edição que chegar depois do passo 4 encontra o template `PUBLICADO` (409) ou um `ETag`
desatualizado (412). O passo 4 precede o 5 pelo contrato herdado.
*Alternativa:* deixar só o trigger validar. Descartada: o trigger responde a primeira violação com mensagem de
banco, e a tela precisa de todas, em `errors[]`.
*Rota e verbo:* `POST …/publicacao` (ação sobre o recurso, sem corpo), com `Idempotency-Key` pela regra
transversal de todo `POST`. *Alternativa:* `PATCH` com `situacao`. Descartada: o contrato já trata `situacao`
no corpo como propriedade desconhecida, e uma ação com pré-condições próprias fica mais clara como recurso de
processo.

### D4. Clone numa transação, com cópia em lote
Fluxo: idempotência (rota com path, hash do corpo) → advisory lock (D2) → carrega a origem (404) → `max + 1` (422
se passar de 999) → cria os templates novos (UUIDv7 da aplicação, `RASCUNHO`, nome com sufixo P5) → copia as
associações com `INSERT … SELECT` a partir das associações da origem (uma instrução por tipo) → cria o modelo
`RASCUNHO` → grava a resposta. São até 400 associações, bem dentro do `statement_timeout`.
*Alternativa:* o portal orquestrar o clone com as rotas existentes. Descartada: são de 4 a 6 chamadas sem
atomicidade, e, sem `DELETE`, uma falha no meio deixa templates órfãos.
*Alternativa:* compartilhar os templates em vez de copiar. Descartada pelo dono do produto: o template publicado é
imutável, e o clone ficaria impossível de editar.
*Sufixo do nome (P5):* `nomeOrigem` é truncado para `100 - len(" (cópia vN)")` antes de receber o sufixo. A regra
fica numa função de domínio com teste próprio.

### D5. `POST /modelos` sem `versao` (BREAKING) e 409 para `idModelo` existente (P2)
`ModeloCriacao` perde `versao` (com `additionalProperties: false`, enviar `versao` vira 400). Criação: advisory
lock (D2) → se existe alguma versão do `idModelo`, 409 com `detail` "use o clone" → insere a v1.
*Alternativa (P2):* criar uma versão vazia `max + 1`. Fica fácil trocar: muda só o ramo "já existe".
*Compatibilidade:* o único cliente é a coleção Bruno, atualizada na mesma change. O portal nasce no contrato novo.

### D6. `PATCH /templates-variaveis/{id}`
O caso de uso `AlterarTemplateEstrutural` é generalizado por tipo, ou ganha um irmão. Mesma semântica de merge
patch, `If-Match`, 409 para `PUBLICADO` e 23514 → 409.

### D7. Erros novos
| Situação | Status | `errors[].parametro` |
|---|---|---|
| Pré-condição de publicação | 422 | `idTemplateEstrutural`, `idTemplateVariavel`, `templateEstrutural.posicaoIndexador` |
| Versões esgotadas (999) | 422 | `versao` |
| Publicar modelo já publicado | 409 | — |
| `idModelo` já existe no `POST /modelos` | 409 | — (`detail` indica o clone) |
| Origem do clone inexistente | 404 | — |
| Advisory lock ou lock de linha além do `lock_timeout` | 503 + `Retry-After` | — |

### D8. Documentos que dizem "vigente" ou "uma só ativa"
Atualizados nesta change: `verificar-catalogo.sql` (o cenário "Duas versões ativas" passa a esperar sucesso; sai
"Troca de versão vigente"; "Resolver vigente" vira "Listar ativas"), `exemplos-queries.sql`, `explicacao.md`
(tabela de regras e o ponteiro `:vigente` do cache), `README.md` do banco, a descrição de `Situacao` nos dois
`openapi.yaml`, o comentário de `Situacao.java` na query e o `02-listar-ativos.bru`.

## Risks / Trade-offs

- [P1 revertida: o dono quer de novo "a vigente"] → a regra "maior versão `ATIVO`" é uma consulta, sem mudar o
  esquema. Só a spec e o verificador mudam.
- [O NoSQL ou o cache planejado esperavam uma única ativa] → nada disso está implementado. A spec registra que
  quem emite informa `(id_modelo, versao)`.
- [A role de escrita pode desfazer `PUBLICADO` por SQL] → aceito (D1), com a checagem de invariante no verificador.
- [Rascunho que compartilha template com outro rascunho: publicar um congela o template do outro] → comportamento
  esperado. O portal mostra "usado por" (query). O clone, que copia, evita o caso.
- [Advisory lock esquecido num caminho de criação] → toda criação de modelo passa por uma única porta
  (`Modelos.proximaVersao`/`criar`) que adquire o lock. Um teste de concorrência real prova as versões 4 e 5.
- [Retry de publicação após sucesso] → resolvido pela ordem do passo 0 (D3). Um teste prova que o replay devolve 200.
- [Mudança incompatível no `POST /modelos`] → só a coleção Bruno consome hoje, e ela é atualizada aqui.

## Migration Plan

1. Aplicar a `v1.0.09` (o entrypoint roda em ordem alfabética, depois da v1.0.08). Num banco existente, aplicar
   manualmente com o superusuário.
2. Publicar a versão nova da command.
3. Atualizar a coleção Bruno.

Rollback: voltar a aplicação; script de volta em `infra/local/postgres/rollback/rollback-v1.0.09.sql`. Recriar o `uk_modelo_ativo` só é possível se nenhum `id_modelo` tiver mais de uma
`ATIVO`: o script de rollback confere antes e aborta com a lista dos conflitos. O `REVOKE UPDATE (situacao)` pode
ser feito a qualquer momento.

## Open Questions

- P1 a P5 da proposta (revisão do dono do produto).
- Se P3 entrar (inativar/reativar), as rotas seguem o mesmo padrão da publicação: `POST` com `If-Match` e
  `Idempotency-Key`, sem pré-condição de template.
