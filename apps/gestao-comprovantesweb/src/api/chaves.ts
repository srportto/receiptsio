import type { QueryClient } from '@tanstack/react-query';

// Chaves de cache por recurso (design D4). O primeiro item é o prefixo usado na invalidação.
// Os dados de edição (command, com ETag) usam prefixos próprios: não são invalidados junto com a leitura,
// porque a própria mutação grava o ETag novo no cache.

export type TipoTemplate = 'estrutural' | 'variavel';

export const chaves = {
  modelos: (filtros: object) => ['modelos', filtros] as const,
  modelo: (idModelo: string, versao: number) => ['modelo', idModelo, versao] as const,
  campos: (filtros: object) => ['campos', filtros] as const,
  templates: (tipo: TipoTemplate, filtros: object) => ['templates', tipo, filtros] as const,
  template: (tipo: TipoTemplate, idTemplate: string) => ['template', tipo, idTemplate] as const,
  modeloEditavel: (idModelo: string, versao: number) => ['modeloEditavel', idModelo, versao] as const,
  templateEditavel: (tipo: TipoTemplate, idTemplate: string) => ['templateEditavel', tipo, idTemplate] as const,
};

// Prefixos de invalidação. Invalidar um prefixo atinge todas as chaves que começam por ele.
export const prefixos = {
  modelos: 'modelos',
  modelo: 'modelo',
  campos: 'campos',
  templates: 'templates',
  template: 'template',
} as const;

export type Prefixo = (typeof prefixos)[keyof typeof prefixos];

// Prefixos das leituras de edição (command, com ETag). Como têm `refetchOnMount: false`, uma invalidação não as
// relê ao reabrir a tela: por isso saem do cache por remoção, e a próxima abertura lê a command de novo (ETag novo).
export const prefixosEditaveis = ['modeloEditavel', 'templateEditavel'] as const;

export function removerEditaveis(cliente: QueryClient): void {
  for (const prefixo of prefixosEditaveis) {
    cliente.removeQueries({ queryKey: [prefixo] });
  }
}

// Invalida as chaves afetadas por uma escrita bem-sucedida, para que as telas releiam a query.
export function invalidarChaves(cliente: QueryClient, afetadas: readonly Prefixo[]): Promise<void> {
  return Promise.all(afetadas.map((prefixo) => cliente.invalidateQueries({ queryKey: [prefixo] }))).then(() => undefined);
}

// Recarrega o que a tela lê: os GET editáveis (command, com ETag) e as consultas (query). Usado pelo "Recarregar"
// do aviso de 412. Os textos digitados ficam nos formulários e não são afetados.
export function recarregarDados(cliente: QueryClient): Promise<void> {
  const editaveis = ['modeloEditavel', 'templateEditavel'];
  const consultas = Object.values(prefixos);
  return Promise.all([...editaveis, ...consultas].map((prefixo) => cliente.invalidateQueries({ queryKey: [prefixo] }))).then(
    () => undefined,
  );
}
