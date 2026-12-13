import createClient from 'openapi-fetch';
import type { paths as CaminhosQuery } from './gerado/query';
import type { paths as CaminhosCommand } from './gerado/command';

// Clientes tipados pelos contratos gerados. O navegador só fala com o proxy do
// servidor de desenvolvimento (mesma origem), nunca direto com as portas 9080/9081.
// A base é absoluta (origem do próprio portal) porque o `Request` do openapi-fetch não aceita URL relativa
// fora do navegador; na prática a requisição continua na mesma origem.
const origemPortal = typeof window !== 'undefined' ? window.location.origin : 'http://127.0.0.1';
// O `fetch` é resolvido a cada chamada (e não no momento de criar o cliente), para que interceptadores
// instalados depois, como o MSW nos testes, valham para as requisições.
const buscar = (requisicao: Request): Promise<Response> => globalThis.fetch(requisicao);
export const clienteQuery = createClient<CaminhosQuery>({ baseUrl: `${origemPortal}/api/query`, fetch: buscar });
export const clienteCommand = createClient<CaminhosCommand>({ baseUrl: `${origemPortal}/api/command`, fetch: buscar });
