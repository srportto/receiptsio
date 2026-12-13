import { screen, within } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 3.2: detalhe do modelo. Os dados vêm só da query; a command só seria chamada para ETag (tarefa 4.x).

// Qualquer chamada à command nesta tela é falha: a contagem prova que ela não foi feita.
let chamadasCommand = 0;

beforeEach(() => {
  chamadasCommand = 0;
  servidor.use(...consultasPadrao());
  servidor.use(
    http.all('*/api/command/*', () => {
      chamadasCommand += 1;
      return HttpResponse.json({ type: 'about:blank', title: 'Não deveria ser chamada', status: 500 }, { status: 500 });
    }),
  );
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('detalhe do modelo (3.2)', () => {
  it('COMPTED v1 ATIVO mostra cinco indexadores em ordem, Clonar, e não mostra Editar nem Publicar', async () => {
    renderizarRota('/modelos/COMPTED/versoes/1');

    expect(await screen.findByRole('heading', { name: 'COMPTED v1' })).toBeInTheDocument();
    const tabelaEstrutural = screen.getByRole('table', { name: 'Campos do template Estrutura TED v1' });
    const linhas = within(tabelaEstrutural).getAllByRole('row').slice(1);
    expect(linhas).toHaveLength(5);
    const indexadores = linhas.map((linha) => within(linha).getAllByRole('cell')[4]?.textContent);
    expect(indexadores).toEqual(['1', '2', '3', '4', '5']);

    expect(screen.getByRole('button', { name: 'Clonar' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Editar' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Editar' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Publicar' })).not.toBeInTheDocument();
    expect(screen.queryByRole('list', { name: 'Checklist de publicação' })).not.toBeInTheDocument();
  });

  it('mostra a origem da descrição efetiva: do template ou da descrição base', async () => {
    renderizarRota('/modelos/COMPTED/versoes/1');

    expect(await screen.findByText('Motivo informado pelo pagador')).toBeInTheDocument();
    expect(screen.getByText('origem: do template')).toBeInTheDocument();
    expect(screen.getByText('origem: sem descrição')).toBeInTheDocument();
  });

  it('rascunho sem templates mostra dois "não vinculado" e o checklist aponta os dois', async () => {
    renderizarRota('/modelos/COMPDOC/versoes/1');

    expect(await screen.findAllByText('não vinculado')).toHaveLength(2);
    const checklist = screen.getByRole('list', { name: 'Checklist de publicação' });
    expect(within(checklist).getByText('Template estrutural vinculado').closest('li')).toHaveTextContent('Pendente');
    expect(within(checklist).getByText('Template variável vinculado').closest('li')).toHaveTextContent('Pendente');
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publicar' })).toBeInTheDocument();
  });

  it('COMPBOL v2 mostra o indexador na posição 1 como pendente', async () => {
    renderizarRota('/modelos/COMPBOL/versoes/2');

    const checklist = await screen.findByRole('list', { name: 'Checklist de publicação' });
    expect(within(checklist).getByText(/indexador na posição 1/i).closest('li')).toHaveTextContent('Pendente');
    expect(within(checklist).getByText('Template estrutural vinculado').closest('li')).toHaveTextContent('OK');
    expect(within(checklist).getByText('Template variável vinculado').closest('li')).toHaveTextContent('OK');
  });

  it('nunca chama a command para mostrar os dados', async () => {
    renderizarRota('/modelos/COMPTED/versoes/1');
    await screen.findByRole('heading', { name: 'COMPTED v1' });

    expect(chamadasCommand).toBe(0);
  });

  it('modelo inexistente (404) mostra mensagem com link de volta à lista', async () => {
    renderizarRota('/modelos/COMPNAO/versoes/9');

    expect(await screen.findByText('Não encontrado')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Voltar para a lista' })).toHaveAttribute('href', '/modelos');
  });
});
