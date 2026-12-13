import { useQuery } from '@tanstack/react-query';
import { clienteQuery } from '../clientes.ts';
import type { operations } from '../gerado/query.ts';
import { executar } from '../executar.ts';
import { chaves } from '../chaves.ts';

export type FiltrosModelos = NonNullable<operations['listarModelos']['parameters']['query']>;

// Lista paginada de modelos (query). Chave `['modelos', filtros]`.
export function useModelos(filtros: FiltrosModelos) {
  return useQuery({
    queryKey: chaves.modelos(filtros),
    queryFn: async () => (await executar(() => clienteQuery.GET('/modelos', { params: { query: filtros } }))).dados,
  });
}

// Detalhe de um modelo com templates e campos (query). Chave `['modelo', idModelo, versao]`.
export function useModelo(idModelo: string, versao: number) {
  return useQuery({
    queryKey: chaves.modelo(idModelo, versao),
    queryFn: async () =>
      (
        await executar(() =>
          clienteQuery.GET('/modelos/{idModelo}/versoes/{versao}', {
            params: { path: { idModelo, versao } },
          }),
        )
      ).dados,
  });
}
