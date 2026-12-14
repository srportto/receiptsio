import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 3.3 (templates): lista com os dois tipos e detalhe com "usado por".

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('lista e detalhe de templates (3.3)', () => {
  it('template órfão (sem modelos) mostra "não usado por nenhum modelo"', async () => {
    const usuario = userEvent.setup();
    renderizarRota('/templates');

    await usuario.click(await screen.findByText('Variáveis'));
    await usuario.click(await screen.findByRole('link', { name: 'Variáveis DOC v1' }));

    expect(await screen.findByText('não usado por nenhum modelo')).toBeInTheDocument();
    expect(screen.getByRole('table', { name: 'Campos do template Variáveis DOC v1' })).toBeInTheDocument();
  });

  // Tarefa 5.5: coluna "Uso" com "1 modelo" ou "sem uso".
  it('uso na lista de templates: 1 modelo para o template usado e "sem uso" para o que nenhum modelo usa', async () => {
    const usuario = userEvent.setup();
    renderizarRota('/templates');

    const linhaPix = (await screen.findByRole('link', { name: 'Estrutura PIX v2' })).closest('tr');
    expect(linhaPix).not.toBeNull();
    expect(within(linhaPix as HTMLElement).getByText('1 modelo')).toBeInTheDocument();

    await usuario.click(screen.getByText('Variáveis'));
    const linhaDoc = (await screen.findByRole('link', { name: 'Variáveis DOC v1' })).closest('tr');
    expect(linhaDoc).not.toBeNull();
    expect(within(linhaDoc as HTMLElement).getByText('sem uso')).toBeInTheDocument();
  });

  it('template estrutural em uso lista os modelos que o usam, com link para o detalhe', async () => {
    const usuario = userEvent.setup();
    renderizarRota('/templates');

    await usuario.click(await screen.findByRole('link', { name: 'Estrutura TED v1' }));

    const usadoPor = await screen.findByRole('link', { name: 'COMPTED v1 (Ativo)' });
    expect(usadoPor).toHaveAttribute('href', '/modelos/COMPTED/versoes/1');
    expect(screen.queryByText('não usado por nenhum modelo')).not.toBeInTheDocument();
  });
});
