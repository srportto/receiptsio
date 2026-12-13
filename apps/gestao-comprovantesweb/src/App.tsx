import type { RouteObject } from 'react-router';
import { Layout } from './componentes/Layout.tsx';
import { NovoModelo } from './telas/modelos/NovoModelo.tsx';
import { EditorRascunho } from './telas/modelos/EditorRascunho.tsx';
import { ListaModelos } from './telas/modelos/ListaModelos.tsx';
import { DetalheModelo } from './telas/modelos/DetalheModelo.tsx';
import { ListaCampos } from './telas/campos/ListaCampos.tsx';
import { ListaTemplates } from './telas/templates/ListaTemplates.tsx';
import { DetalheTemplate } from './telas/templates/DetalheTemplate.tsx';

// Rotas do portal. Usadas pelo `RouterProvider` em `main.tsx` e pelos testes.
// As rotas de escrita de modelo (novo e editor) estão implementadas; a lista de campos do editor é a tarefa 4.3.
export const rotas: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      { path: '/', element: <ListaModelos /> },
      { path: '/modelos', element: <ListaModelos /> },
      { path: '/modelos/novo', element: <NovoModelo /> },
      { path: '/modelos/:idModelo/versoes/:versao', element: <DetalheModelo /> },
      { path: '/modelos/:idModelo/versoes/:versao/editar', element: <EditorRascunho /> },
      { path: '/campos', element: <ListaCampos /> },
      { path: '/templates', element: <ListaTemplates /> },
      { path: '/templates/:tipo/:idTemplate', element: <DetalheTemplate /> },
    ],
  },
];
