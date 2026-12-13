import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';
// `renderizarRota` monta o portal inteiro (rotas e providers de produção).

// Tarefa 3.1: lista de modelos com filtros e página na URL.

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

// Linhas da tabela cujo texto contém o idModelo informado.
function linhasDo(idModelo: string): HTMLElement[] {
  return screen.getAllByRole('row').filter((linha) => within(linha).queryByText(idModelo) !== null);
}

describe('lista de modelos (3.1)', () => {
  it('escolher "Ativos" mostra só versões ATIVO e grava situacao=ATIVO na URL', async () => {
    const usuario = userEvent.setup();
    const { roteador } = renderizarRota('/modelos');
    await screen.findByText('COMPDOC');

    await usuario.click(screen.getByText('Ativos'));

    await waitFor(() => expect(roteador.state.location.search).toContain('situacao=ATIVO'));
    await waitFor(() => expect(screen.queryByText('Rascunho')).not.toBeInTheDocument());
    expect(screen.getAllByText('Ativo')).toHaveLength(4);
    expect(screen.queryByText('Inativo')).not.toBeInTheDocument();
  });

  it('COMPPIX v2 e v4 aparecem como ativas, sem nenhum texto "vigente"', async () => {
    const usuario = userEvent.setup();
    const { roteador } = renderizarRota('/modelos');
    await usuario.click(await screen.findByText('Ativos'));
    await waitFor(() => expect(roteador.state.location.search).toContain('situacao=ATIVO'));
    await screen.findByText('COMPTED');

    const linhasPix = linhasDo('COMPPIX');
    expect(linhasPix).toHaveLength(2);
    for (const linha of linhasPix) {
      expect(within(linha).getByText('Ativo')).toBeInTheDocument();
    }
    expect(screen.queryByText(/vigente/i)).not.toBeInTheDocument();
  });

  it('formata dataHoraAtualizacao no horário de São Paulo', async () => {
    renderizarRota('/modelos');

    // 2026-11-22T15:00:00-03:00 já é 15:00 em São Paulo.
    const linha = (await screen.findAllByRole('row')).find((item) => within(item).queryByText('COMPBOL') !== null);
    expect(linha).toBeDefined();
    expect(within(linha as HTMLElement).getByText('22/11/2026, 15:00')).toBeInTheDocument();
  });

  it('lista vazia mostra mensagem, e não erro', async () => {
    const usuario = userEvent.setup();
    const { roteador } = renderizarRota('/modelos?idModelo=NAOEXISTE');
    await screen.findByText('Nenhum modelo encontrado para o filtro.');

    expect(roteador.state.location.search).toContain('idModelo=NAOEXISTE');
    expect(screen.queryByText('Não foi possível carregar os dados')).not.toBeInTheDocument();
    await usuario.clear(screen.getByLabelText('Buscar por idModelo'));
    await screen.findByText('COMPTED');
  });

  it('montar com ?situacao=ATIVO&page=1 mantém o filtro, como ao recarregar a página', async () => {
    const { roteador } = renderizarRota('/modelos?situacao=ATIVO&page=1');

    expect(await screen.findByText('COMPTED')).toBeInTheDocument();
    expect(screen.queryByText('COMPDOC')).not.toBeInTheDocument();
    expect(screen.getByRole('radio', { name: 'Ativos' })).toBeChecked();
    expect(roteador.state.location.search).toBe('?situacao=ATIVO&page=1');
  });

  it('erro 503 mostra mensagem de serviço indisponível', async () => {
    servidor.use(
      http.get('*/api/query/modelos', () =>
        problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '7' }),
      ),
    );

    renderizarRota('/modelos');

    // A query repete uma vez antes de desistir (regra de produção), por isso a espera é maior.
    expect(await screen.findByText('Serviço indisponível', undefined, { timeout: 4000 })).toBeInTheDocument();
    expect(screen.getByText('Tente novamente em 7 s.')).toBeInTheDocument();
  });

  it('o botão Novo modelo leva à rota de criação', async () => {
    renderizarRota('/modelos');

    const botao = await screen.findByRole('link', { name: 'Novo modelo' });
    expect(botao).toHaveAttribute('href', '/modelos/novo');
  });
});
