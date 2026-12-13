import { useQuery } from '@tanstack/react-query';
import { clienteQuery } from '../clientes.ts';
import type { operations } from '../gerado/query.ts';
import { executar } from '../executar.ts';
import { chaves } from '../chaves.ts';

export type FiltrosCampos = NonNullable<operations['listarCampos']['parameters']['query']>;

// Lista paginada de campos (query). Chave `['campos', filtros]`.
export function useCampos(filtros: FiltrosCampos) {
  return useQuery({
    queryKey: chaves.campos(filtros),
    queryFn: async () => (await executar(() => clienteQuery.GET('/campos', { params: { query: filtros } }))).dados,
  });
}
