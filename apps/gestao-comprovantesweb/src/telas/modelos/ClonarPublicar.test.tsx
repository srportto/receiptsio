import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { QueryClient } from '@tanstack/react-query';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { rotas } from '../../App.tsx';
import { chaves } from '../../api/chaves.ts';
import { criarQueryClient } from '../../api/queryClient.ts';
import { Providers } from '../../providers.tsx';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { detalhesModelo } from '../../teste/exemplos.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.4: clonar (diálogo com chave de intenção) e publicar (ETag da command, 422 junto do checklist).

const COMMAND = '*/api/command';
const QUERY = '*/api/query';

// Modelo como a command devolve (ModeloEditavel). Os templates ficam fora: os cenários não dependem deles.
function modeloCommand(versao: number, situacao: string, descricao: string) {
  return {
    idModelo: 'COMPPIX',
    versao,
    descricao,
    situacao,
    idTemplateEstrutural: null,
    idTemplateVariavel: null,
    dataHoraCriacao: '2026-12-13T10:00:00-03:00',
    dataHoraAtualizacao: '2026-12-13T10:00:00-03:00',
  };
}

// Detalhe da query (sem templates) para as telas que leem a versão.
function detalheQuery(idModelo: string, versao: number, descricao: string, situacao: string) {
  return {
    idModelo,
    versao,
    descricao,
    situacao,
    dataHoraCriacao: '2026-12-13T10:00:00-03:00',
    dataHoraAtualizacao: '2026-12-13T10:00:00-03:00',
    templateEstrutural: null,
    templateVariavel: null,
  };
}

// Atraso curto para que um duplo clique chegue antes da resposta da command.
function pausa(ms: number) {
  return new Promise((resolver) => setTimeout(resolver, ms));
}

// Renderiza o portal com um cache já preenchido (para simular um ETag guardado antes).
function renderizarComCliente(caminho: string, cliente: QueryClient) {
  const roteador = createMemoryRouter(rotas, { initialEntries: [caminho] });
  return render(
    <Providers cliente={cliente}>
      <RouterProvider router={roteador} />
    </Providers>,
  );
}

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('clonar modelo (4.4)', () => {
  // Handlers do clone de COMPPIX v2 para a v4: POST do clone, GET e PATCH da v4 e detalhe da query da v4.
  function instalarClone(clones: { corpo: unknown; chave: string | null }[], atraso = 0) {
    servidor.use(
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, async ({ request }) => {
        clones.push({ corpo: await request.json(), chave: request.headers.get('Idempotency-Key') });
        if (atraso > 0) await pausa(atraso);
        return HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), {
          status: 201,
          // O ETag do POST é o mesmo que o GET da v4 devolve ("2"): a edição usa o da resposta, sem reler.
          headers: { Location: '/modelos/COMPPIX/versoes/4', ETag: '"2"' },
        });
      }),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), { headers: { ETag: '"2"' } }),
      ),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(detalheQuery('COMPPIX', 4, 'Comprovante de PIX', 'RASCUNHO')),
      ),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () =>
        HttpResponse.json(detalheQuery('COMPPIX', 2, 'Comprovante de PIX', 'ATIVO')),
      ),
    );
  }

  it('clonar COMPPIX v2 abre o editor da v4 devolvida (Location) e a descrição salva com PATCH usando o ETag da resposta do clone (POST)', async () => {
    const usuario = userEvent.setup();
    const clones: { corpo: unknown; chave: string | null }[] = [];
    const patches: { ifMatch: string | null; corpo: unknown }[] = [];
    instalarClone(clones);
    servidor.use(
      http.patch(`${COMMAND}/modelos/COMPPIX/versoes/4`, async ({ request }) => {
        patches.push({ ifMatch: request.headers.get('If-Match'), corpo: await request.json() });
        return HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'PIX v4 com QR'), { headers: { ETag: '"3"' } });
      }),
    );
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/cria o próximo rascunho/i)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(clones).toHaveLength(1);
    expect(clones[0]?.corpo).toEqual({ descricao: 'Comprovante de PIX' });

    const campo = await screen.findByLabelText('Descrição do modelo');
    await usuario.clear(campo);
    await usuario.type(campo, 'PIX v4 com QR');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));

    await waitFor(() => expect(patches).toHaveLength(1));
    expect(patches[0]?.ifMatch).toBe('"2"');
    expect(patches[0]?.corpo).toEqual({ descricao: 'PIX v4 com QR' });
  });

  it('duplo clique em Criar clone envia uma única requisição', async () => {
    const usuario = userEvent.setup();
    const clones: { corpo: unknown; chave: string | null }[] = [];
    instalarClone(clones, 50);
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.dblClick(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(clones).toHaveLength(1);
    expect(clones[0]?.chave).toBeTruthy();
  });
});

describe('publicar modelo (4.4)', () => {
  it('publicação aceita: busca o ETag na command, envia If-Match e Idempotency-Key, e mostra Ativo depois de invalidar', async () => {
    const usuario = userEvent.setup();
    let publicado = false;
    const publicacoes: { ifMatch: string | null; chave: string | null }[] = [];
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json({ ...detalhesModelo['COMPPIX/3'], situacao: publicado ? 'ATIVO' : 'RASCUNHO' }),
      ),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloCommand(3, 'RASCUNHO', 'Comprovante de PIX (rascunho v3)'), {
          headers: { ETag: '"3"' },
        }),
      ),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/3/publicacao`, ({ request }) => {
        publicacoes.push({ ifMatch: request.headers.get('If-Match'), chave: request.headers.get('Idempotency-Key') });
        publicado = true;
        return HttpResponse.json(modeloCommand(3, 'ATIVO', 'Comprovante de PIX (rascunho v3)'), {
          headers: { ETag: '"4"' },
        });
      }),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3');

    await usuario.click(await screen.findByRole('button', { name: 'Publicar' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/não inativa as outras versões/i)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Confirmar publicação' }));

    expect(await screen.findByText('Ativo')).toBeInTheDocument();
    expect(publicacoes).toHaveLength(1);
    expect(publicacoes[0]?.ifMatch).toBe('"3"');
    expect(publicacoes[0]?.chave).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Publicar' })).not.toBeInTheDocument();
  });

  // Regressão (N1): publicar remove os GET editáveis (modelo e template). Sem isso, quem reabrir o editor
  // veria o template publicado como rascunho do cache. Espiona-se o QueryClient que a tela usa.
  it('publicar remove do cache as leituras editáveis (modeloEditavel e templateEditavel)', async () => {
    const usuario = userEvent.setup();
    const espiao = vi.spyOn(QueryClient.prototype, 'removeQueries');
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/3`, () => HttpResponse.json(detalhesModelo['COMPPIX/3'])),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloCommand(3, 'RASCUNHO', 'Comprovante de PIX (rascunho v3)'), { headers: { ETag: '"3"' } }),
      ),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/3/publicacao`, () =>
        HttpResponse.json(modeloCommand(3, 'ATIVO', 'Comprovante de PIX (rascunho v3)'), { headers: { ETag: '"4"' } }),
      ),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3');

    await usuario.click(await screen.findByRole('button', { name: 'Publicar' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Confirmar publicação' }));

    await waitFor(() => {
      const chavesRemovidas = espiao.mock.calls.map(([filtros]) => filtros?.queryKey);
      expect(chavesRemovidas).toEqual(expect.arrayContaining([['modeloEditavel'], ['templateEditavel']]));
    });
    espiao.mockRestore();
  });

  // Regressão (I2): a publicação não pode usar o ETag do cache (pode estar velho). Lê o ETag na command no
  // instante da confirmação. Aqui o cache tem "3" e a command já devolve "4" (outra pessoa salvou).
  it('publicar ignora o ETag em cache e envia If-Match com o ETag lido na command no momento da confirmação', async () => {
    const usuario = userEvent.setup();
    const ifMatch: (string | null)[] = [];
    const cliente = criarQueryClient();
    cliente.setQueryData(chaves.modeloEditavel('COMPPIX', 3), {
      dados: modeloCommand(3, 'RASCUNHO', 'Comprovante de PIX (rascunho v3)'),
      etag: '"3"',
    });
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/3`, () => HttpResponse.json(detalheQuery('COMPPIX', 3, 'Comprovante de PIX (rascunho v3)', 'RASCUNHO'))),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloCommand(3, 'RASCUNHO', 'Comprovante de PIX (rascunho v3)'), { headers: { ETag: '"4"' } }),
      ),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/3/publicacao`, ({ request }) => {
        ifMatch.push(request.headers.get('If-Match'));
        return HttpResponse.json(modeloCommand(3, 'ATIVO', 'Comprovante de PIX (rascunho v3)'), { headers: { ETag: '"5"' } });
      }),
    );
    renderizarComCliente('/modelos/COMPPIX/versoes/3', cliente);

    await usuario.click(await screen.findByRole('button', { name: 'Publicar' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Confirmar publicação' }));

    await waitFor(() => expect(ifMatch).toHaveLength(1));
    expect(ifMatch).toEqual(['"4"']);
  });

  it('publicação recusada COMPBOL v2: 422 mostra "falta indexador na posição 1" junto do checklist e fica na mesma rota', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPBOL/versoes/2`, () =>
        HttpResponse.json(modeloCommand(2, 'RASCUNHO', 'Comprovante de boleto (rascunho)'), {
          headers: { ETag: '"1"' },
        }),
      ),
      http.post(`${COMMAND}/modelos/COMPBOL/versoes/2/publicacao`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Pré-condições de publicação violadas',
            status: 422,
            errors: [
              {
                parametro: 'templateEstrutural.posicaoIndexador',
                mensagem: 'o template estrutural não tem campo na posição de indexador 1',
              },
            ],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const { roteador } = renderizarRota('/modelos/COMPBOL/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Publicar' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Confirmar publicação' }));

    const checklist = await screen.findByRole('list', { name: 'Checklist de publicação' });
    const aviso = await screen.findByText('falta indexador na posição 1');
    expect(checklist.parentElement).toContainElement(aviso);
    expect(roteador.state.location.pathname).toBe('/modelos/COMPBOL/versoes/2');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('409 mostra que o modelo já está publicado', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPBOL/versoes/2`, () =>
        HttpResponse.json(modeloCommand(2, 'RASCUNHO', 'x'), { headers: { ETag: '"1"' } }),
      ),
      http.post(`${COMMAND}/modelos/COMPBOL/versoes/2/publicacao`, () =>
        problema(409, 'Modelo já publicado', 'O modelo COMPBOL versão 2 já está ATIVO.'),
      ),
    );
    renderizarRota('/modelos/COMPBOL/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Publicar' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Confirmar publicação' }));

    expect(await screen.findByText(/já publicado/i)).toBeInTheDocument();
  });
});
