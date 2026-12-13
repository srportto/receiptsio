// Regenera os tipos num diretório temporário e compara com os versionados em src/api/gerado.
// Sai com código 1 e mensagem por arquivo divergente se algum contrato mudou sem regerar os tipos.
import { readFileSync, rmSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { CONTRATOS, DIRETORIO_GERADO, gerarTipos } from './api-geracao.mjs';

const temporario = mkdtempSync(join(tmpdir(), 'api-verificacao-'));
const divergentes = [];

try {
  gerarTipos(temporario);

  for (const { nome } of CONTRATOS) {
    const arquivo = `${nome}.ts`;
    const esperado = readFileSync(join(temporario, arquivo), 'utf8');
    let versionado = null;
    try {
      versionado = readFileSync(join(DIRETORIO_GERADO, arquivo), 'utf8');
    } catch {
      // arquivo ausente conta como divergente
    }
    if (versionado !== esperado) {
      divergentes.push(join('src', 'api', 'gerado', arquivo));
    }
  }
} finally {
  rmSync(temporario, { recursive: true, force: true });
}

if (divergentes.length > 0) {
  for (const arquivo of divergentes) {
    console.error(`ERRO: ${arquivo} diverge do contrato OpenAPI.`);
  }
  console.error('Rode "npm run gerar:api" e revise o diff antes de commitar.');
  process.exit(1);
}

console.log('Tipos gerados estão em dia com os contratos OpenAPI.');
