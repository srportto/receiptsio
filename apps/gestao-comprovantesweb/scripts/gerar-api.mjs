// Regenera os tipos versionados em src/api/gerado a partir dos contratos OpenAPI.
import { DIRETORIO_GERADO, gerarTipos } from './api-geracao.mjs';

gerarTipos(DIRETORIO_GERADO);
console.log(`Tipos gerados em ${DIRETORIO_GERADO}`);
