import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, RouterProvider } from 'react-router';
import '@mantine/core/styles.css';
import '@mantine/notifications/styles.css';
import { rotas } from './App.tsx';
import { Providers } from './providers.tsx';

const roteador = createBrowserRouter(rotas);

const raiz = document.getElementById('root');
if (!raiz) {
  throw new Error('Elemento #root não encontrado no index.html');
}

createRoot(raiz).render(
  <StrictMode>
    <Providers>
      <RouterProvider router={roteador} />
    </Providers>
  </StrictMode>,
);
