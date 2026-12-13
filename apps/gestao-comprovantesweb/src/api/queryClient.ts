import { QueryClient } from '@tanstack/react-query';
import { ErroDeApi } from './problema.ts';

// Decide se uma consulta que falhou deve tentar de novo.
// 4xx nunca repete (o pedido está errado); 5xx e falha de rede repetem no máximo uma vez.
function repetirConsulta(contagem: number, erro: unknown): boolean {
  if (erro instanceof ErroDeApi) {
    if (erro.status >= 400 && erro.status < 500) return false;
    if (erro.tipo === 'indisponivel' || erro.tipo === 'rede' || erro.status >= 500) return contagem < 1;
    return false;
  }
  return contagem < 1;
}

// QueryClient do portal. Mutações nunca repetem sozinhas: o contrato proíbe repetir sem decisão do cliente.
export function criarQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: repetirConsulta },
      mutations: { retry: false },
    },
  });
}
