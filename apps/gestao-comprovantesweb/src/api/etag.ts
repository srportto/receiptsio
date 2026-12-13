import { executar, type RespostaOpenApi } from './executar.ts';
import { ErroDeApi, erroInesperado } from './problema.ts';

// Recurso lido junto do seu ETag. O ETag é guardado exatamente como veio (ex.: `"3"`, com aspas)
// e reenviado igual no header If-Match.
export interface ComEtag<D> {
  dados: D;
  etag: string;
}

// Opções das leituras de edição (command, com ETag). O formulário lê os valores uma vez e guarda o texto digitado;
// se a query se refizesse sozinha (foco da janela, reconexão, remontagem), o ETag novo chegaria junto do texto
// antigo e um salvamento sobrescreveria a alteração de outra pessoa sem 412. Por isso só é relida por
// `invalidateQueries` explícito ("Recarregar") ou pelo `setQueryData` das próprias escritas.
export const opcoesLeituraEdicao = {
  staleTime: Infinity,
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
  refetchOnMount: false,
} as const;

// Executa uma chamada da command que devolve ETag (GET de edição e escritas que alteram o recurso).
export async function executarComEtag<D>(chamada: () => Promise<RespostaOpenApi<D>>): Promise<ComEtag<D>> {
  const { dados, resposta } = await executar(chamada);
  const etag = resposta.headers.get('ETag');
  if (etag === null || etag === '') {
    throw new ErroDeApi(erroInesperado());
  }
  return { dados, etag };
}
