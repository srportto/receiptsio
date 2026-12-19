# gestao-comprovantesquery — instruções para agentes

API REST **somente leitura** do catálogo de modelos de comprovante (schema `catalogo` do PostgreSQL local).
Porta padrão **9080**. Usa a role `catalogo_leitura`, que só tem `SELECT`.

Leia antes de mexer: [`docs/documenta-catalogo/`](../../docs/documenta-catalogo/README.md) (manual, arquitetura e manutenção).

## Stack

- Java 25 (sem preview), Spring Boot 4, JDBC (`JdbcTemplate`), Maven. **Sem JPA**: as consultas são SQL explícito.
- Arquitetura hexagonal clássica: `domain` / `application` / `infrastructure`.

## Regras que não podem ser quebradas

1. **Somente leitura, em duas camadas.** O Hikari está com `read-only` e `readOnlyMode: always`, e o banco só dá `SELECT` à role.
   Nunca adicione escrita nesta aplicação. Escrita é papel da `gestao-comprovantescommand`.
2. **Contrato primeiro.** A fonte da verdade é [`docs/contratos-rest/gestao-comprovantesquery/openapi.yaml`](../../docs/contratos-rest/gestao-comprovantesquery/openapi.yaml).
   Os testes de contrato validam as respostas contra ele.
3. **Snake_case não sai do adaptador.** O banco usa `snake_case`; a API responde em `camelCase`. A conversão fica em `infrastructure/persistence`.
4. **Timeouts curtos.** Consulta acima de 5 s vira 503 (`query-timeout`), e pool esgotado (2 s) também vira 503. Não remova esses limites sem decisão de capacidade.
5. **Sem segurança embutida.** Sem Spring Security e sem CORS. O portal fala com ela pelo proxy do Vite.
6. **Paginação por offset**, validada nos parâmetros (`ParametrosInvalidosException` → 400).
7. **Comentários em código sempre em português.**
8. **Prova é execução com saída lida.** `-DskipTests` nunca é prova.

## Configuração (variáveis de ambiente)

| Variável | Obrigatória | Padrão | Uso |
|---|---|---|---|
| `DB_NAME` | sim | — | nome do banco |
| `DB_CATALOGO_LEITURA_PASSWORD` | sim | — | senha da role `catalogo_leitura` |
| `DB_HOST` | não | `localhost` | host do PostgreSQL |
| `DB_PORT` | não | `5432` | porta do PostgreSQL |
| `SERVER_PORT` | não | `9080` | porta HTTP |

Sem as obrigatórias, a subida falha nomeando a variável ausente. O Spring Boot **não** lê o `.env` da raiz sozinho.

## Comandos

```bash
cd apps/gestao-comprovantesquery
mvn test                      # unitários, de contrato e de persistência (Testcontainers: Docker ativo e imagem do catálogo construída)
mvn spring-boot:run           # sobe em http://localhost:9080 (exige o PostgreSQL de pé)
```

Os testes de persistência usam um PostgreSQL real (`BancoDeTeste`), com a imagem construída por `infra/local/postgres` e as migrations aplicadas.
Os dados são os do seed (`v1.0.07`); os testes só leem.

## Mapa do código

```
src/main/java/br/com/srportto/gestaocomprovantesquery/
├── domain/
│   ├── model/          # ModeloResumo, ModeloDetalhe, TemplateDetalhe, Pagina, FiltroCampos...
│   ├── port/in/        # casos de uso de leitura (Listar*, Detalhar*)
│   ├── port/out/       # Catalogo* (contratos de leitura)
│   └── exception/      # ModeloNaoEncontrado, TemplateNaoEncontrado, ParametrosInvalidos, CatalogoIndisponivel
├── application/        # *Service: uma classe por caso de uso
└── infrastructure/
    ├── web/            # controllers REST, ApiExceptionHandler (Problem Details), DisponibilidadeController
    ├── persistence/    # Catalogo*Jdbc: SQL, mapeamento snake_case → domínio, LIKE escapado
    └── config/         # beans, VerificaConfiguracaoBanco
```

## Rotas

| Rota | Operação |
|---|---|
| `GET /modelos` | listar modelos (filtros de situação e `idModelo`, paginado) |
| `GET /modelos/{idModelo}/versoes/{versao}` | detalhe do modelo com os campos dos dois templates |
| `GET /campos` | listar campos (busca por nome, filtro por tipo, paginado) |
| `GET /templates-estruturais`, `GET /templates-variaveis` | listar templates |
| `GET /templates-estruturais/{idTemplate}`, `GET /templates-variaveis/{idTemplate}` | detalhe do template e modelos que o usam |
| `GET /disponibilidade` | smoke test (não é probe) |
| `GET /actuator/health/liveness`, `/readiness`, `/dependencias` | probes e diagnóstico |

## Onde mexer

- Novo filtro ou ordenação: `domain/model` (filtro) → `*Jdbc` (SQL) → teste de persistência com o seed.
- Novo campo na resposta: contrato `openapi.yaml` → modelo de domínio → `*Jdbc` → teste de contrato.
- Consulta nova: a view `catalogo.vw_modelo_completo` já existe para o detalhe do modelo; reaproveite-a antes de criar SQL novo.

## Fontes de referência

- [`README.md`](README.md): tabela de rotas e a lista de erros.
- [`docs/documenta-catalogo/03-arquitetura-catalogo-e-modelo-de-dados.md`](../../docs/documenta-catalogo/03-arquitetura-catalogo-e-modelo-de-dados.md): modelo de dados e regras.
- [`docs/documenta-catalogo/04-manutencao-backend.md`](../../docs/documenta-catalogo/04-manutencao-backend.md): guia para quem dá manutenção.
