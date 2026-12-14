import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { rotas } from '../../App.tsx';
import { criarQueryClient } from '../../api/queryClient.ts';
import { Providers } from '../../providers.tsx';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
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

// Renderiza o portal com um QueryClient que o teste controla (para provocar a releitura da query).
function renderizarComCliente(caminho: string, cliente: ReturnType<typeof criarQueryClient>) {
  const roteador = createMemoryRouter(rotas, { initialEntries: [caminho] });
  render(
    <Providers cliente={cliente}>
      <RouterProvider router={roteador} />
    </Providers>,
  );
  return roteador;
}

describe('releitura do detalhe que falha com dados em cache (revisão)', () => {
  const QUERY = '*/api/query';
  const COMMAND = '*/api/command';
  const ID_TED_VARIAVEL = '0190a1b2-0000-7000-8000-000000000052';

  const origem = {
    idModelo: 'COMPPIX',
    versao: 2,
    descricao: 'Comprovante de PIX',
    situacao: 'ATIVO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    templateEstrutural: { idTemplate: '0190a1b2-0000-7000-8000-000000000031', nome: 'Estrutura PIX v2', situacao: 'PUBLICADO', campos: [] },
    templateVariavel: { idTemplate: '0190a1b2-0000-7000-8000-000000000022', nome: 'Variáveis PIX v2', situacao: 'PUBLICADO', campos: [] },
  };

  it('com o diálogo de clone aberto, a releitura que falha mostra o erro acima do conteúdo, sem desmontar o diálogo, e a descrição e a escolha continuam', async () => {
    const usuario = userEvent.setup();
    const cliente = criarQueryClient();
    const corpos: unknown[] = [];
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () => HttpResponse.json(origem)),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, async ({ request }) => {
        corpos.push(await request.json());
        return HttpResponse.json(
          { idModelo: 'COMPPIX', versao: 4, descricao: 'Comprovante de PIX', situacao: 'RASCUNHO', dataHoraCriacao: '2026-11-22T15:00:00-03:00', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
          { status: 201, headers: { Location: '/modelos/COMPPIX/versoes/4', ETag: '"2"' } },
        );
      }),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json({ idModelo: 'COMPPIX', versao: 4, descricao: 'Comprovante de PIX', situacao: 'RASCUNHO', dataHoraCriacao: '2026-11-22T15:00:00-03:00', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' }, { headers: { ETag: '"2"' } }),
      ),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json({ ...origem, versao: 4, situacao: 'RASCUNHO', templateVariavel: null, templateEstrutural: null }),
      ),
    );
    const roteador = renderizarComCliente('/modelos/COMPPIX/versoes/2', cliente);

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    const campo = within(dialogo).getByLabelText(/Descrição da nova versão/);
    await usuario.clear(campo);
    await usuario.type(campo, 'Clone com ajuste');
    const variavel = within(dialogo).getByRole('region', { name: 'Template variável' });
    await usuario.click(await within(variavel).findByRole('button', { name: 'Usar Variáveis TED v1' }));

    // A query passa a responder 503; a releitura esgota a nova tentativa e falha.
    servidor.use(http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () => problema(503, 'Serviço indisponível')));
    await cliente.invalidateQueries({ queryKey: ['modelo', 'COMPPIX', 2] });
    await waitFor(() => expect(cliente.getQueryState(['modelo', 'COMPPIX', 2])?.status).toBe('error'), { timeout: 5000 });

    // O erro aparece acima do conteúdo e o diálogo segue o mesmo (não foi remontado).
    const aviso = await screen.findByText('Serviço indisponível');
    const titulo = screen.getByRole('heading', { name: 'COMPPIX v2' });
    expect(aviso.compareDocumentPosition(titulo) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Clonar modelo' })).toBe(dialogo);
    expect(within(dialogo).getByLabelText(/Descrição da nova versão/)).toHaveValue('Clone com ajuste');
    expect(within(variavel).getByText(/somente leitura/i)).toBeInTheDocument();

    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(corpos).toEqual([{ descricao: 'Clone com ajuste', idTemplateVariavel: ID_TED_VARIAVEL }]);
  });
});
