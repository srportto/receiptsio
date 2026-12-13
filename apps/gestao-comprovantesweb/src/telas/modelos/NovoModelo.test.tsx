import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.1: tela "Novo modelo" (requisito "Criar modelo").

const COMMAND = '*/api/command';

// Modelo criado pela command: versão 1 em RASCUNHO, com o Location e o ETag do contrato.
function modeloCriado(idModelo: string, descricao: string) {
  return HttpResponse.json(
    {
      idModelo,
      versao: 1,
      descricao,
      situacao: 'RASCUNHO',
      idTemplateEstrutural: null,
      idTemplateVariavel: null,
      dataHoraCriacao: '2026-12-01T10:00:00-03:00',
      dataHoraAtualizacao: '2026-12-01T10:00:00-03:00',
    },
    {
      status: 201,
      headers: { Location: `/modelos/${idModelo}/versoes/1`, ETag: '"1"' },
    },
  );
}

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('novo modelo (4.1)', () => {
  // Regressão (M4): duplo clique em "Criar modelo" envia um único POST.
  it('duplo clique em Criar modelo envia uma única requisição', async () => {
    const usuario = userEvent.setup();
    let posts = 0;
    servidor.use(
      http.post(`${COMMAND}/modelos`, async () => {
        posts += 1;
        await new Promise((resolver) => setTimeout(resolver, 100));
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
    );
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    // Duas ações no mesmo tick (antes do re-render que desabilita o botão): a segunda não pode gerar outro POST.
    const formulario = screen.getByRole('button', { name: 'Criar modelo' }).closest('form');
    if (formulario === null) throw new Error('formulário não encontrado');
    fireEvent.submit(formulario);
    fireEvent.submit(formulario);

    await waitFor(() => expect(posts).toBeGreaterThan(0));
    await new Promise((resolver) => setTimeout(resolver, 300));
    expect(posts).toBe(1);
  });

  it('criar COMPDOC com descrição abre o editor da versão 1 devolvida pela API', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/modelos`, () => modeloCriado('COMPDOC', 'Comprovante de DOC')),
      // O editor abre em seguida e lê o modelo editável (ETag) da command.
      http.get(`${COMMAND}/modelos/COMPDOC/versoes/1`, () =>
        HttpResponse.json(
          {
            idModelo: 'COMPDOC',
            versao: 1,
            descricao: 'Comprovante de DOC',
            situacao: 'RASCUNHO',
            idTemplateEstrutural: null,
            idTemplateVariavel: null,
            dataHoraCriacao: '2026-12-01T10:00:00-03:00',
            dataHoraAtualizacao: '2026-12-01T10:00:00-03:00',
          },
          { headers: { ETag: '"1"' } },
        ),
      ),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'compdoc');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(await screen.findByRole('heading', { name: 'COMPDOC v1' })).toBeInTheDocument();
  });

  it('criar COMPPIX já existente mostra a mensagem da API e um atalho para a lista filtrada', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/modelos`, () =>
        problema(
          409,
          'Modelo já existe',
          'Modelo COMPPIX já existe. Para criar outra versão, clone uma existente com POST /modelos/COMPPIX/versoes/{versao}/clones',
        ),
      ),
    );
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPPIX');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de PIX');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText(/Modelo COMPPIX já existe/)).toBeInTheDocument();
    const atalho = screen.getByRole('link', { name: /Ver as versões de COMPPIX/ });
    expect(atalho).toHaveAttribute('href', '/modelos?idModelo=COMPPIX');
  });

  it('digitar "comp pix" converte para maiúsculas, aponta o espaço e não envia o POST', async () => {
    const usuario = userEvent.setup();
    let postagens = 0;
    servidor.use(
      http.post(`${COMMAND}/modelos`, () => {
        postagens += 1;
        return modeloCriado('COMP PIX', 'Comprovante');
      }),
    );
    renderizarRota('/modelos/novo');

    const campo = await screen.findByLabelText(/Código do modelo/);
    await usuario.type(campo, 'comp pix');
    expect(campo).toHaveValue('COMP PIX');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText(/sem espaços/)).toBeInTheDocument();
    expect(postagens).toBe(0);
  });
});
