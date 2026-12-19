# 🧾 receiptsio

Plataforma de **comprovantes**. Este repositório contém, hoje, o **catálogo de modelos de comprovante** rodando localmente: o portal de gestão, as duas APIs e o banco PostgreSQL.

> 📚 **Documentação completa:** [`docs/documenta-catalogo/`](docs/documenta-catalogo/README.md)

---

## 🧭 Por onde começar

| Você quer… | Vá para |
|---|---|
| 🙋 usar o portal para criar e publicar modelos | [Manual do portal](docs/documenta-catalogo/01-manual-do-portal.md) |
| 🧑‍💻 entender a arquitetura e dar manutenção no backend | [Arquitetura do ecossistema](docs/documenta-catalogo/02-arquitetura-ecossistema.md) → [Manutenção do backend](docs/documenta-catalogo/04-manutencao-backend.md) |
| 🐳 subir o ambiente na sua máquina | [Operação local](docs/documenta-catalogo/05-operacao-local.md) |
| 🤖 trabalhar com um agente de IA no código | `AGENTS.md` (ou `CLAUDE.md`) dentro de cada app |

---

## 🗺️ O ecossistema em uma figura

```mermaid
flowchart LR
    U["🙋 Pessoa usuária"] --> P["🖥️ Portal<br/>gestao-comprovantesweb<br/>:5173"]
    P -->|"/api/query"| Q["📖 API de leitura<br/>gestao-comprovantesquery<br/>:9080"]
    P -->|"/api/command"| C["✍️ API de escrita<br/>gestao-comprovantescommand<br/>:9081"]
    Q --> DB[("🐘 PostgreSQL 18<br/>schema catalogo<br/>:5432")]
    C --> DB
```

---

## 📁 Estrutura do repositório

```
receiptsio/
├── 📂 apps/
│   ├── 🖥️ gestao-comprovantesweb/        portal (React + Vite)      AGENTS.md · CLAUDE.md
│   ├── 📖 gestao-comprovantesquery/      API de leitura (Java)      AGENTS.md · CLAUDE.md
│   └── ✍️ gestao-comprovantescommand/    API de escrita (Java)      AGENTS.md · CLAUDE.md
├── 📂 docs/
│   ├── 📚 documenta-catalogo/            documentação do catálogo
│   └── 📑 contratos-rest/                openapi.yaml e coleções Bruno (fonte da verdade da API)
├── 📂 infra/local/postgres/              banco, migrations, seed e provas
├── 📂 openspec/                          especificações de comportamento
└── 📄 .env.example                       modelo das variáveis (o .env real não vai para o Git)
```

---

## 🚀 Início rápido

```bash
# 1. Variáveis de ambiente
cp .env.example .env            # e preencha as senhas

# 2. Banco (PostgreSQL 18 em Docker)
cd infra/local/postgres
docker compose --env-file ../../../.env -f postgres-db-v18.yml up -d --build

# 3. APIs (cada uma em um terminal, com o .env carregado na sessão)
cd apps/gestao-comprovantesquery && mvn spring-boot:run     # porta 9080
cd apps/gestao-comprovantescommand && mvn spring-boot:run   # porta 9081

# 4. Portal
cd apps/gestao-comprovantesweb && npm install && npm run dev  # http://localhost:5173
```

> O passo a passo completo, com as provas e a solução de problemas, está no [guia de operação local](docs/documenta-catalogo/05-operacao-local.md).

---

## 🧱 Tecnologias

| Camada | Tecnologia |
|---|---|
| 🖥️ Portal | React 19, TypeScript, Vite, Mantine, TanStack Query |
| 📖 / ✍️ APIs | Java 25, Spring Boot 4, arquitetura hexagonal |
| 🐘 Banco | PostgreSQL 18 com pg_cron, pg_partman e pgvector |
| 📑 Contratos | OpenAPI 3.1 e RFC 9457 (Problem Details) |
| 🐳 Ambiente | Docker Compose (banco) |

---

## 🚧 Estado atual

| Item | Situação |
|---|---|
| ✅ Catálogo de modelos (criar, editar, clonar, publicar) | funcionando localmente |
| ✅ Provas do banco (75 cenários e concorrência) | executáveis em `infra/local/postgres/` |
| 🚧 Cache de leitura e emissão de comprovante | previstos, ainda não implementados |
| 🔐 Autenticação | ausente de propósito: protótipo de uso local |
| 🧪 Integração contínua | a pasta `.github/` ainda está vazia |

---

## 🔒 Segurança

- O `.env` com segredos **não é versionado** (está no `.gitignore`).
- Cada API usa uma **role própria** no banco: a leitura só consegue `SELECT`; a escrita não altera o schema.
- O portal escuta só em loopback (`127.0.0.1`). As APIs usam o padrão do Spring Boot, que aceita conexões de qualquer interface: **não as exponha na rede** sem um gateway com autenticação na frente.

---

## 📄 Licença

Veja o arquivo [`LICENSE`](LICENSE).
