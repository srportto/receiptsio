# gestao-comprovantescommand — instruções para agentes

API REST de **escrita** do catálogo de modelos de comprovante (schema `catalogo` do PostgreSQL local).
Porta padrão **9081**. Usa a role `catalogo_escrita` (privilégio mínimo, sem DDL).

Leia antes de mexer: [`docs/documenta-catalogo/`](../../docs/documenta-catalogo/README.md) (manual, arquitetura e manutenção).

## Stack

- Java 25 (sem preview), Spring Boot 4.0.7, Spring Data JPA (Hibernate), Maven.
- Arquitetura hexagonal clássica: `domain` / `application` / `infrastructure`.

## Regras que não podem ser quebradas

1. **Contrato primeiro.** A fonte da verdade é [`docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`](../../docs/contratos-rest/gestao-comprovantescommand/openapi.yaml).
   A aplicação não tem anotações OpenAPI. Se rota, corpo ou status mudar, altere o `yaml` e os testes de contrato junto.
2. **Concorrência otimista.** Toda alteração (`PATCH`, `PUT …/campos`, `POST …/publicacao`) exige `If-Match` com o `ETag` atual
   (`"<dataVersion>"`). Sem header: 428. ETag velho: 412.
3. **Idempotência.** Todo `POST` exige `Idempotency-Key`. Mesma chave com mesmo corpo devolve a resposta original; com corpo diferente, conflito.
4. **`situacao` nunca vem no corpo da requisição.** Ela muda só pela publicação (`RASCUNHO → ATIVO`) e pelo clone (que cria nova versão em `RASCUNHO`).
5. **Versão é atribuída pelo backend.** O cliente nunca envia `versao`.
6. **Schema é das migrations.** `ddl-auto: none`. Nunca deixar o Hibernate criar ou alterar tabela. Mudança de schema vai em
   `infra/local/postgres/migrations/` (nova migration numerada).
7. **Tabela nova precisa de grants.** A role `catalogo_escrita` só tem `UPDATE` por coluna. Sem a lista de colunas na migration, a escrita recebe `permission denied`.
8. **Domínio puro.** `domain/` não importa Spring nem JPA. Entidades JPA ficam só em `infrastructure/persistence`.
9. **Sem segurança embutida.** Não há Spring Security nem CORS. Autenticação é do gateway à frente. Não adicione auth aqui sem decisão explícita.
10. **Comentários em código sempre em português.**
11. **Prova é execução com saída lida.** `-DskipTests` nunca é prova de que algo funciona.

## Configuração (variáveis de ambiente)

| Variável | Obrigatória | Padrão | Uso |
|---|---|---|---|
| `DB_NAME` | sim | — | nome do banco |
| `DB_CATALOGO_ESCRITA_PASSWORD` | sim | — | senha da role `catalogo_escrita` |
| `DB_HOST` | não | `localhost` | host do PostgreSQL |
| `DB_PORT` | não | `5432` | porta do PostgreSQL |
| `SERVER_PORT` | não | `9081` | porta HTTP |

Sem as obrigatórias, a subida falha nomeando a variável ausente (sem imprimir valores).
O Spring Boot **não** lê o `.env` da raiz sozinho: exporte as variáveis na sessão antes de subir.

## Comandos

```bash
cd apps/gestao-comprovantescommand
mvn test                      # unitários e de contrato (testes com banco real usam Testcontainers: Docker precisa estar ativo)
mvn spring-boot:run           # sobe em http://localhost:9081 (exige o PostgreSQL de pé)
mvn clean package -DskipTests # só para gerar o jar local; NÃO é prova de nada
```

## Mapa do código

```
src/main/java/br/com/srportto/gestaocomprovantescommand/
├── domain/
│   ├── model/          # regras puras: Campo, Template*, Modelo, valores (IdModelo, Versao, Ordem...)
│   ├── port/in/        # casos de uso expostos (interfaces *UseCase)
│   ├── port/out/       # o que o domínio precisa do mundo (Campos, Modelos, Templates...)
│   └── exception/      # exceções de domínio (ExcecaoDeDominio e filhas)
├── application/usecase/  # *Service: orquestra domínio + portas de saída, define transação
└── infrastructure/
    ├── web/            # controllers REST, ApiExceptionHandler (Problem Details), Cabecalhos (ETag, If-Match)
    ├── persistence/    # entidades JPA, repositórios, adaptadores JDBC (idempotência)
    └── config/         # beans, validação de configuração do banco, agendamento do expurgo
```

Fluxo típico de uma escrita: `Controller` → `port/in` (UseCase) → `*Service` (transação) → `port/out` → adaptador em `persistence`.

## Rotas

| Rota | Operação |
|---|---|
| `POST /campos`, `GET /campos/{idCampo}` | criar e consultar campo |
| `POST /templates-estruturais`, `POST /templates-variaveis` | criar template (vazio ou cópia) |
| `GET/PATCH /templates-estruturais/{id}`, `GET/PATCH /templates-variaveis/{id}` | consultar e renomear/redescrever |
| `PUT /templates-*/{id}/campos` | substituir a lista inteira de campos |
| `POST /modelos`, `GET/PATCH /modelos/{idModelo}/versoes/{versao}` | criar, consultar e alterar modelo |
| `POST /modelos/{idModelo}/versoes/{versao}/publicacao` | publicar |
| `POST /modelos/{idModelo}/versoes/{versao}/clones` | clonar como nova versão |
| `GET /disponibilidade` | smoke test (não é probe) |
| `GET /actuator/health/liveness`, `/readiness`, `/dependencias` | probes e diagnóstico |

## Onde mexer

- Nova regra de negócio: `domain/model` + teste unitário do domínio.
- Novo endpoint: contrato no `openapi.yaml` → use case em `port/in` e `application/usecase` → controller → teste de contrato.
- Nova coluna ou tabela: migration em `infra/local/postgres/migrations/` + grant da role de escrita + adaptador JPA.
- Erro novo para o cliente: exceção de domínio → mapeamento em `ApiExceptionHandler` → código documentado no `openapi.yaml`.

## Fontes de referência

- [`README.md`](README.md): tabela de operações e erros específicos.
- [`docs/documenta-catalogo/03-arquitetura-catalogo-e-modelo-de-dados.md`](../../docs/documenta-catalogo/03-arquitetura-catalogo-e-modelo-de-dados.md): regras, concorrência e situações.
- [`docs/documenta-catalogo/04-manutencao-backend.md`](../../docs/documenta-catalogo/04-manutencao-backend.md): guia para quem dá manutenção.
