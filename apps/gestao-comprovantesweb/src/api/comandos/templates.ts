import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { clienteCommand } from '../clientes.ts';
import type { components } from '../gerado/command.ts';
import { executar } from '../executar.ts';
import { executarComEtag, opcoesLeituraEdicao, type ComEtag } from '../etag.ts';
import { chaves, invalidarChaves, type TipoTemplate } from '../chaves.ts';

type Schemas = components['schemas'];

// Template como a command o devolve na edição (com campos e ETag).
export type TemplateEditavel = Schemas['TemplateEstrutural'] | Schemas['TemplateVariavel'];

export interface VariaveisCriarTemplate {
  corpo: Schemas['TemplateCriacao'];
  chave: string;
}

export interface VariaveisAlterarTemplate {
  idTemplate: string;
  corpo: Schemas['TemplateAlteracao'];
  etag: string;
}

export interface VariaveisSubstituirCampos {
  idTemplate: string;
  // Estrutural e variável são compatíveis: o corpo variável é aceito onde o estrutural cabe.
  corpo: Schemas['CamposTemplateEstruturalEntrada'] | Schemas['CamposTemplateVariavelEntrada'];
  etag: string;
}

// Edição de template (GET da command, com ETag). Chave `['templateEditavel', tipo, idTemplate]`.
export function useTemplateEditavel(tipo: TipoTemplate, idTemplate: string) {
  return useQuery({
    queryKey: chaves.templateEditavel(tipo, idTemplate),
    ...opcoesLeituraEdicao,
    queryFn: (): Promise<ComEtag<TemplateEditavel>> => {
      if (tipo === 'estrutural') {
        return executarComEtag(() =>
          clienteCommand.GET('/templates-estruturais/{idTemplate}', { params: { path: { idTemplate } } }),
        );
      }
      return executarComEtag(() =>
        clienteCommand.GET('/templates-variaveis/{idTemplate}', { params: { path: { idTemplate } } }),
      );
    },
  });
}

// Cria um template. Não repete sozinho. Sucesso invalida as listas de templates.
export function useCriarTemplate(tipo: TipoTemplate) {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ corpo, chave }: VariaveisCriarTemplate) => {
      const header = { 'Idempotency-Key': chave };
      if (tipo === 'estrutural') {
        return executar(() => clienteCommand.POST('/templates-estruturais', { body: corpo, params: { header } }));
      }
      return executar(() => clienteCommand.POST('/templates-variaveis', { body: corpo, params: { header } }));
    },
    onSuccess: () => invalidarChaves(cliente, ['templates']),
  });
}

// Altera nome ou descrição de um template em rascunho (PATCH merge-patch com If-Match).
export function useAlterarTemplate(tipo: TipoTemplate) {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ idTemplate, corpo, etag }: VariaveisAlterarTemplate): Promise<ComEtag<TemplateEditavel>> => {
      const init = {
        body: corpo,
        params: { path: { idTemplate }, header: { 'If-Match': etag } },
        headers: { 'Content-Type': 'application/merge-patch+json' },
      };
      if (tipo === 'estrutural') {
        return executarComEtag(() => clienteCommand.PATCH('/templates-estruturais/{idTemplate}', init));
      }
      return executarComEtag(() => clienteCommand.PATCH('/templates-variaveis/{idTemplate}', init));
    },
    onSuccess: (dados, variaveis) => {
      // O ETag novo fica no cache de edição: o próximo PATCH usa o último ETag recebido.
      cliente.setQueryData(chaves.templateEditavel(tipo, variaveis.idTemplate), dados);
      return invalidarChaves(cliente, ['template', 'templates', 'modelo']);
    },
  });
}

// Substitui a lista inteira de campos do template (PUT com If-Match).
export function useSubstituirCampos(tipo: TipoTemplate) {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ idTemplate, corpo, etag }: VariaveisSubstituirCampos): Promise<ComEtag<TemplateEditavel>> => {
      const header = { 'If-Match': etag };
      if (tipo === 'estrutural') {
        return executarComEtag(() =>
          clienteCommand.PUT('/templates-estruturais/{idTemplate}/campos', {
            body: corpo,
            params: { path: { idTemplate }, header },
          }),
        );
      }
      return executarComEtag(() =>
        clienteCommand.PUT('/templates-variaveis/{idTemplate}/campos', {
          body: corpo,
          params: { path: { idTemplate }, header },
        }),
      );
    },
    onSuccess: (dados, variaveis) => {
      cliente.setQueryData(chaves.templateEditavel(tipo, variaveis.idTemplate), dados);
      return invalidarChaves(cliente, ['template', 'templates', 'modelo']);
    },
  });
}
