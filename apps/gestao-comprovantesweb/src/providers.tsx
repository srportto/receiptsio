import { useState, type ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { Notifications } from '@mantine/notifications';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { criarQueryClient } from './api/queryClient.ts';

interface PropriedadesProviders {
  children: ReactNode;
  cliente?: QueryClient;
}

// Providers globais do portal: tema do Mantine, notificações e cache do TanStack Query.
export function Providers({ children, cliente }: PropriedadesProviders) {
  // useState garante um único cliente por montagem, mesmo sem a prop `cliente`.
  const [clienteFinal] = useState<QueryClient>(() => cliente ?? criarQueryClient());
  return (
    <MantineProvider>
      <Notifications />
      <QueryClientProvider client={clienteFinal}>{children}</QueryClientProvider>
    </MantineProvider>
  );
}
