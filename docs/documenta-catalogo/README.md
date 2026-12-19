# 📚 Documentação do catálogo de modelos de comprovante

Esta pasta explica o **catálogo local** do receiptsio: o portal de gestão, as duas APIs e o banco PostgreSQL que rodam na sua máquina.

Escolha o seu caminho de leitura:

| Se você é… | Comece por | Depois leia |
|---|---|---|
| 🙋 **Usuário do portal** (quer montar e publicar modelos) | [01 · Manual do portal](01-manual-do-portal.md) | [05 · Operação local](05-operacao-local.md), se precisar subir o ambiente |
| 🧑‍💻 **Engenheiro novo de backend** (vai dar manutenção) | [02 · Arquitetura do ecossistema](02-arquitetura-ecossistema.md) | [03 · Catálogo e modelo de dados](03-arquitetura-catalogo-e-modelo-de-dados.md) → [04 · Manutenção do backend](04-manutencao-backend.md) |
| 🛠️ **Quem vai subir o ambiente** | [05 · Operação local](05-operacao-local.md) | [02 · Arquitetura](02-arquitetura-ecossistema.md) para entender as portas |

## 🗺️ Mapa dos documentos

```mermaid
flowchart LR
    R["📚 README<br/>(este índice)"]
    U["🙋 01 Manual do portal"]
    A["🏗️ 02 Arquitetura do ecossistema"]
    M["🗄️ 03 Catálogo e modelo de dados"]
    B["🔧 04 Manutenção do backend"]
    O["🐳 05 Operação local"]

    R --> U
    R --> A
    A --> M
    M --> B
    A --> O
    U -. "precisa do ambiente" .-> O
```

## 🧩 O que é o catálogo, em uma frase

> É o **cadastro oficial dos modelos de comprovante** (ex.: `COMPPIX`, `COMPTED`): quais campos cada comprovante tem, em que ordem, quais são os indexadores e em qual versão cada modelo está publicado.

## 🧱 Peças do ecossistema

| Ícone | Peça | Porta local | Para que serve |
|:---:|---|:---:|---|
| 🖥️ | **Portal** `gestao-comprovantesweb` | `5173` | tela para usuário: criar, editar, clonar e publicar modelos |
| 📖 | **Query** `gestao-comprovantesquery` | `9080` | API de **leitura** (listas e detalhes) |
| ✍️ | **Command** `gestao-comprovantescommand` | `9081` | API de **escrita** (criar, alterar, publicar, clonar) |
| 🐘 | **PostgreSQL 18** `postgres18-receiptsio` | `5432` | banco do catálogo (schema `catalogo`) |

## 📁 Onde estão os outros arquivos

| Assunto | Local |
|---|---|
| Código das aplicações | `apps/` (cada uma tem `AGENTS.md` e `CLAUDE.md`) |
| Contratos REST (fonte da verdade) | `docs/contratos-rest/` (`openapi.yaml` + coleções Bruno) |
| Banco, migrations e scripts de verificação | `infra/local/postgres/` |
| Especificações de comportamento | `openspec/specs/` |
| Visão geral do repositório | `README.md` (raiz) |

## 🔤 Glossário rápido

| Termo | Significado |
|---|---|
| **Campo** | um dado do comprovante, ex.: `valor`, `data_hora_transacao`. Existe uma vez no dicionário e pode ser reutilizado. |
| **Template estrutural** | a estrutura obrigatória do comprovante. Tem indexadores de 1 a 5. |
| **Template variável** | campos complementares, sem indexador. |
| **Modelo** | um tipo de comprovante, identificado por `idModelo` + `versao`. É montado com um template estrutural e um variável. |
| **Versão** | número atribuído pelo sistema a cada modelo (1, 2, 3...). Nunca é escolhido por quem edita. |
| **Rascunho** | versão em edição. Pode ser alterada e ainda não vale para emissão. |
| **Ativo** | versão publicada e em uso. Publicada é imutável. |
| **Inativo** | versão publicada que foi retirada de uso. Continua imutável. |
| **Publicado** (template) | template já usado por um modelo publicado. Não muda mais. |
| **Indexador** | posição de 1 a 5 em um campo do template estrutural. O indexador 1 é obrigatório para publicar. |
| **ETag** | "carimbo de versão" do recurso. Garante que ninguém sobrescreva uma edição sem ver a atual. |
