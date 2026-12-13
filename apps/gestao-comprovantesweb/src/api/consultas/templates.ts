import { useQuery } from '@tanstack/react-query';
import { clienteQuery } from '../clientes.ts';
import type { operations } from '../gerado/query.ts';
import { executar } from '../executar.ts';
import { chaves, type TipoTemplate } from '../chaves.ts';

export type FiltrosTemplates = NonNullable<operations['listarTemplatesEstruturais']['parameters']['query']>;

// Lista paginada de templates de um tipo (query). Chave `['templates', tipo, filtros]`.
export function useTemplates(tipo: TipoTemplate, filtros: FiltrosTemplates) {
  return useQuery({
    queryKey: chaves.templates(tipo, filtros),
    queryFn: async () => {
      if (tipo === 'estrutural') {
        return (await executar(() => clienteQuery.GET('/templates-estruturais', { params: { query: filtros } }))).dados;
      }
      return (await executar(() => clienteQuery.GET('/templates-variaveis', { params: { query: filtros } }))).dados;
    },
  });
}

// Detalhe de um template com os campos (query). Chave `['template', tipo, idTemplate]`.
export function useTemplate(tipo: TipoTemplate, idTemplate: string) {
  return useQuery({
    queryKey: chaves.template(tipo, idTemplate),
    queryFn: async () => {
      if (tipo === 'estrutural') {
        return (
          await executar(() =>
            clienteQuery.GET('/templates-estruturais/{idTemplate}', { params: { path: { idTemplate } } }),
          )
        ).dados;
      }
      return (
        await executar(() => clienteQuery.GET('/templates-variaveis/{idTemplate}', { params: { path: { idTemplate } } }))
      ).dados;
    },
  });
}
