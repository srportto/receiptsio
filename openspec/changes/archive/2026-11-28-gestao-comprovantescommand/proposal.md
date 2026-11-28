## Why

Hoje o catálogo de modelos de comprovante só é montado por SQL: não há como o administrador criar um modelo novo, compor suas partes e escolher os campos sem acesso direto ao banco. A API de consulta (`gestao-comprovantesquery`) mostra o catálogo, mas não o altera. Falta a aplicação de escrita que monta rascunhos com segurança, sem tocar em versões que já podem ter comprovantes gravados no NoSQL.

Além disso, o template não tem situação própria: "editável" é inferido de "nenhum modelo publicado o referencia". Com o reuso N:N de templates, isso deixa a regra implícita e difícil de explicar na tela. O template passa a ter situação explícita.

## What Changes

- Nova aplicação `apps/gestao-comprovantescommand`: API REST de **escrita** do catálogo (Java 25 sem preview, Spring Boot 4, hexagonal, variante REST com banco de `criar-aplicacao-java`), conectada com a role `catalogo_escrita`. Operações:
  - criar modelo (`RASCUNHO`) e alterar modelo enquanto `RASCUNHO` (descrição e os templates que o compõem);
  - criar e alterar template estrutural enquanto `RASCUNHO` (nome, descrição);
  - criar template variável;
  - criar campo;
  - correlacionar campos com template estrutural ou variável enquanto o template estiver em `RASCUNHO`. A operação define a lista completa de associações (ordem, indexador, aceita nulo, descrição no template) de forma atômica. Assim é possível reordenar e trocar indexadores sem estados intermediários inválidos; campo ausente da lista deixa o template;
  - consultar o recurso editável (modelo, template com associações) para obter o `ETag` usado no `If-Match`.
- Template estrutural e variável ganham `situacao` (`RASCUNHO` | `PUBLICADO`). Template `PUBLICADO` é imutável: para mudar, cria-se outro template e outro modelo. Quem impõe a regra é a aplicação; **nenhum trigger novo** é criado no banco. Os triggers existentes (v1.0.05) são mantidos como rede de segurança.
- Migration `v1.0.08`:
  - coluna `situacao` nos dois templates, com backfill (`PUBLICADO` para templates referenciados por modelo `ATIVO`/`INATIVO`);
  - `modelo.id_template_estrutural` e `modelo.id_template_variavel` passam a aceitar nulo enquanto o modelo é `RASCUNHO` (CHECK exige os dois para publicado). A cardinalidade N:N não muda;
  - unicidade de `ordem` e de `posicao_indexador` por template passa a ser `DEFERRABLE INITIALLY DEFERRED` (permite reordenar e trocar indexadores numa transação);
  - `vw_modelo_completo` usa `LEFT JOIN` nos templates e expõe a situação de cada template;
  - tabela de chaves de idempotência para os `POST` de criação.
- **BREAKING** (contrato da `gestao-comprovantesquery`): `templateEstrutural` e `templateVariavel` do detalhe passam a aceitar `null` (rascunho sem partes) e ganham `situacao`. O adaptador da query passa a aceitar template ausente.
- Contrato REST novo em `docs/contratos-rest/gestao-comprovantescommand/` (OpenAPI 3.1 + coleção Bruno), fonte da verdade validada por teste, como na query.
- Fora de escopo:
  - publicar modelo (`RASCUNHO → ATIVO`, `ATIVO ↔ INATIVO`) e ativar os templates (feature futura). Até lá, `PUBLICADO` nasce apenas do backfill;
  - alterar template variável e alterar campo;
  - excluir modelo, template ou campo, e clonar versão;
  - listar campos e templates para a tela (é leitura; cabe à query numa change futura);
  - autenticação, autorização, Spring Security e CORS (camada web/gateway);
  - remoção dos triggers da v1.0.05.

**Pré-requisito:** a change `gestao-comprovantesquery` precisa ser arquivada antes desta, porque esta modifica a capability `consulta-catalogo-modelos` que ela cria. Resta só a auditoria 7.1.

### Prontidão (DoR)

- Critérios observáveis em Dado/Quando/Então nas specs. Cada erro tem status e `type` de Problem Details definidos.
- Carga: tráfego administrativo baixo, com poucos editores simultâneos. Os limites de pool, tempo de consulta, tempo de lock e tamanho de corpo ficam declarados no design.
- Concorrência: duas edições do mesmo recurso não podem confirmar sobre a mesma versão (`If-Match` + lock otimista). A edição de associação incrementa a versão do template.
- Recuperação: retry de `POST` com a mesma `Idempotency-Key` devolve o mesmo resultado sem criar duplicata. Banco fora → 503 com `Retry-After`.

## Capabilities

### New Capabilities
- `edicao-catalogo-modelos`: API REST de escrita do catálogo (modelo, templates, campos, associações em rascunho), com regras de situação, concorrência otimista, idempotência e erros.

### Modified Capabilities
- `catalogo-modelos-comprovante`: o template ganha situação; o modelo `RASCUNHO` pode existir sem templates; a unicidade de ordem e de indexador passa a ser verificada no commit; a view de modelo completo inclui modelos sem templates e a situação dos templates.
- `postgres-local`: o seed passa a ter situação nos templates, coerente com os modelos publicados.
- `consulta-catalogo-modelos`: o detalhe aceita template nulo e expõe a situação do template.

## Impact

- Código novo: `apps/gestao-comprovantescommand` (Maven, JPA/Hibernate, Testcontainers).
- Código alterado: `apps/gestao-comprovantesquery` (adaptador do detalhe, contrato, testes de contrato e coleção Bruno).
- Banco: nova migration `infra/local/postgres/migrations/v1.0.08.-*.sql`, que inclui os grants da nova tabela de idempotência; a `v1.0.06` não muda. Atualização de `verificar-catalogo.sql` (cenários novos e cenários de unicidade com `SET CONSTRAINTS ... IMMEDIATE`).
- Configuração: reaproveita `DB_NAME`, `DB_PORT` e `DB_CATALOGO_ESCRITA_PASSWORD`, que já constam do `.env.example`.
- Por haver código Java, a última tarefa é a auditoria do `java-revisor` com veredicto APROVADO.
