import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';
import { camposResumo } from '../../teste/exemplos.ts';

// Tarefa 3.3 (campos): busca por nome, paginação na URL e criação de campo pelo formulário.

const COMMAND = '*/api/command';

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('lista e criação de campos (3.3)', () => {
  it('buscar "pix" mostra só os campos cujo nome contém pix', async () => {
    const usuario = userEvent.setup();
    let ultimoNome: string | null = null;
    servidor.use(
      http.get('*/api/query/campos', ({ request }) => {
        ultimoNome = new URL(request.url).searchParams.get('nome');
        return HttpResponse.json({
          items: camposResumo.filter((campo) => campo.nomeCampo.includes((ultimoNome ?? '').toLowerCase())),
          pagination: { page: 1, size: 20, totalElements: 1, totalPages: 1 },
        });
      }),
    );
    renderizarRota('/campos');
    await screen.findByText('valor');

    await usuario.type(screen.getByLabelText('Buscar por nome'), 'pix');

    expect(await screen.findByText('chave_pix_recebedor')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText('valor')).not.toBeInTheDocument());
    expect(ultimoNome).toBe('pix');
  });

  it('criar campo com 409 mostra a mensagem no formulário, no campo nome', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/campos`, () =>
        problema(409, 'Campo já cadastrado', 'Já existe um campo com este nome e tipo.'),
      ),
    );
    renderizarRota('/campos');
    await usuario.click(await screen.findByRole('button', { name: 'Novo campo' }));
    const formulario = await screen.findByRole('dialog');

    await usuario.type(within(formulario).getByLabelText(/Nome do campo/), 'chave_pix_recebedor');
    await usuario.click(within(formulario).getByRole('button', { name: 'Criar campo' }));

    expect(await within(formulario).findByText('Já existe um campo com este nome e tipo.')).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });

  // Regressão (I3): 422 com parâmetro que o formulário não tem campo visível aparece no formulário.
  it('criar campo com 422 em parâmetro sem campo visível mostra a mensagem no formulário', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/campos`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Dados inválidos',
            status: 422,
            errors: [{ parametro: 'tipoOrigem', mensagem: 'Tipo de origem não suportado.' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderizarRota('/campos');
    await usuario.click(await screen.findByRole('button', { name: 'Novo campo' }));
    const formulario = await screen.findByRole('dialog');

    await usuario.type(within(formulario).getByLabelText(/Nome do campo/), 'campo_qualquer');
    await usuario.click(within(formulario).getByRole('button', { name: 'Criar campo' }));

    expect(await within(formulario).findByText(/tipoOrigem: Tipo de origem não suportado\./)).toBeInTheDocument();
  });

  it('criar campo com sucesso fecha o formulário e a lista mostra o item novo', async () => {
    const usuario = userEvent.setup();
    const campos = [...camposResumo];
    servidor.use(
      http.get('*/api/query/campos', () =>
        HttpResponse.json({
          items: campos,
          pagination: { page: 1, size: 20, totalElements: campos.length, totalPages: 1 },
        }),
      ),
      http.post(`${COMMAND}/campos`, async ({ request }) => {
        const corpo = (await request.json()) as { nomeCampo: string; tipoDado: string };
        campos.push({
          idCampo: 99,
          nomeCampo: corpo.nomeCampo,
          tipoDado: corpo.tipoDado as 'TEXTO',
          descricaoBase: null,
          dataHoraAtualizacao: '2026-12-01T10:00:00-03:00',
        });
        return HttpResponse.json(campos[campos.length - 1], { status: 201 });
      }),
    );
    renderizarRota('/campos');
    await usuario.click(await screen.findByRole('button', { name: 'Novo campo' }));
    const formulario = await screen.findByRole('dialog');

    await usuario.type(within(formulario).getByLabelText(/Nome do campo/), 'codigo_autenticacao');
    await usuario.click(within(formulario).getByRole('button', { name: 'Criar campo' }));

    expect(await screen.findByText('codigo_autenticacao')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });
});
