// Geração dos tipos TypeScript a partir dos contratos OpenAPI do repositório.
// Usado por `gerar-api.mjs` (grava em src/api/gerado) e `verificar-api.mjs` (grava em diretório temporário).
// Chama o binário do openapi-typescript com o Node, sem npx.
import { execFileSync } from 'node:child_process';
import { mkdirSync, readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const raizWeb = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const raizRepo = resolve(raizWeb, '../..');

// Diretório versionado com os tipos gerados.
export const DIRETORIO_GERADO = join(raizWeb, 'src', 'api', 'gerado');

// Contratos-fonte (o contrato é a fonte da verdade).
export const CONTRATOS = [
  {
    nome: 'query',
    origem: join(raizRepo, 'docs', 'contratos-rest', 'gestao-comprovantesquery', 'openapi.yaml'),
  },
  {
    nome: 'command',
    origem: join(raizRepo, 'docs', 'contratos-rest', 'gestao-comprovantescommand', 'openapi.yaml'),
  },
];

// Caminho do script de linha de comando do openapi-typescript, lido do campo `bin` do pacote.
function caminhoCliOpenapiTypescript() {
  const pacote = join(raizWeb, 'node_modules', 'openapi-typescript', 'package.json');
  const { bin } = JSON.parse(readFileSync(pacote, 'utf8'));
  const relativo = typeof bin === 'string' ? bin : bin['openapi-typescript'];
  return join(raizWeb, 'node_modules', 'openapi-typescript', relativo);
}

// Gera `<nome>.ts` para cada contrato dentro de `destino`.
export function gerarTipos(destino) {
  mkdirSync(destino, { recursive: true });
  const cli = caminhoCliOpenapiTypescript();
  for (const contrato of CONTRATOS) {
    execFileSync(process.execPath, [cli, contrato.origem, '-o', join(destino, `${contrato.nome}.ts`)], {
      stdio: 'inherit',
    });
  }
}
