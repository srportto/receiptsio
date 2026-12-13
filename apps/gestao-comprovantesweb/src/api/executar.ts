import { ErroDeApi, erroDeRede, erroInesperado, paraErroApi } from './problema.ts';

// Formato devolvido pelo openapi-fetch: `data` no sucesso, `error` (JSON ou texto) quando a resposta não é 2xx.
export interface RespostaOpenApi<D> {
  data?: D;
  error?: unknown;
  response: Response;
}

export interface ResultadoExecucao<D> {
  dados: D;
  resposta: Response;
}

// Executa uma chamada do openapi-fetch e converte qualquer falha em ErroDeApi (lançado).
// Nada é repetido aqui: a repetição é decisão de quem chama (consultas ou ação da pessoa).
export async function executar<D>(chamada: () => Promise<RespostaOpenApi<D>>): Promise<ResultadoExecucao<D>> {
  let resultado: RespostaOpenApi<D>;
  try {
    resultado = await chamada();
  } catch {
    // Qualquer falha antes da resposta (fetch rejeitou) é tratada como falha de rede.
    throw new ErroDeApi(erroDeRede());
  }

  if (!resultado.response.ok) {
    throw new ErroDeApi(paraErroApi(resultado.response, resultado.error));
  }
  if (resultado.data === undefined) {
    throw new ErroDeApi(erroInesperado());
  }
  return { dados: resultado.data, resposta: resultado.response };
}
