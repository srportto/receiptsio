import type { ReactNode } from 'react';
import { QueryClientProvider, type QueryClient } from '@tanstack/react-query';
import { criarQueryClient } from '../api/queryClient.ts';

// Envoltório de testes: usa o mesmo QueryClient de produção (com as regras de retry), salvo se for passado outro.
export function criarEnvoltorio(cliente: QueryClient = criarQueryClient()) {
  function Envoltorio({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={cliente}>{children}</QueryClientProvider>;
  }
  return { cliente, Envoltorio };
}
