import { useIsMutating, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { clienteCommand } from '../clientes.ts';
import type { components } from '../gerado/command.ts';
import { executar } from '../executar.ts';
import { executarComEtag, opcoesLeituraEdicao, type ComEtag } from '../etag.ts';
import { chaves, invalidarChaves, removerEditaveis } from '../chaves.ts';

type Schemas = components['schemas'];

// Chave das alterações do modelo (PATCH com o ETag do modelo). Permite saber, em qualquer tela, se uma está em curso.
const chaveAlterarModelo = ['alterarModelo'] as const;

export interface VariaveisCriarModelo {
  corpo: Schemas['ModeloCriacao'];
  chave: string;
}

export interface VariaveisAlterarModelo {
  idModelo: string;
  versao: number;
  corpo: Schemas['ModeloAlteracao'];
  etag: string;
}

export interface VariaveisClonarModelo {
  idModelo: string;
  versao: number;
  corpo: Schemas['ClonagemModelo'];
  chave: string;
}

export interface VariaveisPublicarModelo {
  idModelo: string;
  versao: number;
  etag: string;
  chave: string;
}

// Lê a visão editável do modelo na command (com ETag). Usada pela consulta e pela publicação (que precisa do ETag).
export function buscarModeloEditavel(idModelo: string, versao: number): Promise<ComEtag<Schemas['Modelo']>> {
  return executarComEtag(() =>
    clienteCommand.GET('/modelos/{idModelo}/versoes/{versao}', { params: { path: { idModelo, versao } } }),
  );
}

// Visão editável do modelo (GET da command, com ETag). Chave `['modeloEditavel', idModelo, versao]`.
export function useModeloEditavel(idModelo: string, versao: number) {
  return useQuery({
    queryKey: chaves.modeloEditavel(idModelo, versao),
    queryFn: () => buscarModeloEditavel(idModelo, versao),
    ...opcoesLeituraEdicao,
  });
}

// Cria um modelo (versão 1, RASCUNHO). Não repete sozinho. Sucesso invalida a lista de modelos.
export function useCriarModelo() {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ corpo, chave }: VariaveisCriarModelo) =>
      executar(() =>
        clienteCommand.POST('/modelos', { body: corpo, params: { header: { 'Idempotency-Key': chave } } }),
      ),
    // Criar modelo muda "usado por" dos templates escolhidos (design D10).
    // Sem `return`: o TanStack espera a promessa antes do onSuccess do mutate (que navega). A releitura das
    // consultas fica em segundo plano; a tela não pode esperar a query (lenta ou fora do ar) para abrir o editor.
    onSuccess: () => {
      void invalidarChaves(cliente, ['modelos', 'templates', 'template']);
    },
  });
}

// Verdadeiro enquanto qualquer alteração do modelo (PATCH) estiver em curso: todas usam o mesmo ETag.
export function useAlterarModeloEmCurso(): boolean {
  return useIsMutating({ mutationKey: chaveAlterarModelo }) > 0;
}

// Altera a descrição ou os templates de um rascunho (PATCH merge-patch com If-Match).
// O ETag devolvido substitui o anterior no cache de edição.
export function useAlterarModelo() {
  const cliente = useQueryClient();
  return useMutation({
    mutationKey: chaveAlterarModelo,
    mutationFn: ({ idModelo, versao, corpo, etag }: VariaveisAlterarModelo): Promise<ComEtag<Schemas['Modelo']>> =>
      executarComEtag(() =>
        clienteCommand.PATCH('/modelos/{idModelo}/versoes/{versao}', {
          body: corpo,
          params: { path: { idModelo, versao }, header: { 'If-Match': etag } },
          headers: { 'Content-Type': 'application/merge-patch+json' },
        }),
      ),
    onSuccess: (dados, variaveis) => {
      cliente.setQueryData(chaves.modeloEditavel(variaveis.idModelo, variaveis.versao), dados);
      // O vínculo muda "usado por" de templates (design D10). Sem `return` (ver useCriarModelo): o ETag já está no
      // cache e a releitura não segura a mutação.
      void invalidarChaves(cliente, ['modelos', 'modelo', 'templates', 'template']);
    },
  });
}

// Clona uma versão para uma nova versão em RASCUNHO. Não repete sozinho.
// A resposta traz o ETag da versão nova, que já vai para o cache de edição.
export function useClonarModelo() {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ idModelo, versao, corpo, chave }: VariaveisClonarModelo): Promise<ComEtag<Schemas['Modelo']>> =>
      executarComEtag(() =>
        clienteCommand.POST('/modelos/{idModelo}/versoes/{versao}/clones', {
          body: corpo,
          params: { path: { idModelo, versao }, header: { 'Idempotency-Key': chave } },
        }),
      ),
    onSuccess: (dados) => {
      cliente.setQueryData(chaves.modeloEditavel(dados.dados.idModelo, dados.dados.versao), dados);
      // O clone referencia ou copia templates: "usado por" muda (design D10). Sem `return` (ver useCriarModelo):
      // o editor da versão nova abre sem esperar a releitura.
      void invalidarChaves(cliente, ['modelos', 'templates', 'template']);
    },
  });
}

// Publica um rascunho (RASCUNHO -> ATIVO). Exige If-Match com o ETag atual e Idempotency-Key.
export function usePublicarModelo() {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ idModelo, versao, etag, chave }: VariaveisPublicarModelo): Promise<ComEtag<Schemas['Modelo']>> =>
      executarComEtag(() =>
        clienteCommand.POST('/modelos/{idModelo}/versoes/{versao}/publicacao', {
          params: { path: { idModelo, versao }, header: { 'If-Match': etag, 'Idempotency-Key': chave } },
        }),
      ),
    onSuccess: (dados, variaveis) => {
      cliente.setQueryData(chaves.modeloEditavel(variaveis.idModelo, variaveis.versao), dados);
      // Um template publicado não pode voltar do cache de edição como rascunho: as editáveis saem do cache.
      removerEditaveis(cliente);
      // Sem `return` (ver useCriarModelo): a publicação não espera a releitura das consultas.
      void invalidarChaves(cliente, ['modelos', 'modelo', 'templates', 'template']);
    },
  });
}
