import { screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from './teste/setup.ts';
import { consultasPadrao } from './teste/consultas.ts';
import { renderizarRota } from './teste/renderizar.tsx';

// Fumaça da casca: menu lateral com as três áreas e a rota inicial mostrando a lista de modelos.
beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('App (fumaça)', () => {
  it('renderiza o menu (Modelos, Campos, Templates) e a lista de modelos na rota inicial', async () => {
    renderizarRota('/');

    expect(await screen.findByRole('heading', { name: 'Modelos' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Campos' })).toHaveAttribute('href', '/campos');
    expect(screen.getByRole('link', { name: 'Templates' })).toHaveAttribute('href', '/templates');
    expect(await screen.findByText('COMPTED')).toBeInTheDocument();
  });
});
