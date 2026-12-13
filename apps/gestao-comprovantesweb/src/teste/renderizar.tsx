import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { rotas } from '../App.tsx';
import { criarQueryClient } from '../api/queryClient.ts';
import { Providers } from '../providers.tsx';

// Renderiza o portal inteiro (rotas e providers de produção) numa rota em memória.
// O QueryClient é o de produção, com as regras de repetição; o roteador é devolvido para inspecionar a URL.
export function renderizarRota(caminho: string) {
  const roteador = createMemoryRouter(rotas, { initialEntries: [caminho] });
  const resultado = render(
    <Providers cliente={criarQueryClient()}>
      <RouterProvider router={roteador} />
    </Providers>,
  );
  return { roteador, ...resultado };
}
