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
  const resultado = render(
    <Providers cliente={cliente}>
      <RouterProvider router={roteador} />
    </Providers>,
  );
  return { roteador, ...resultado };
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

// Tarefa 5.3: clone com escolha de template em dois seletores (regiões "Template estrutural" e "Template variável").
describe('clonar modelo com escolha de template (5.3)', () => {
  const ID_PIX_V2_ESTRUTURAL = '0190a1b2-0000-7000-8000-000000000031';
  const ID_PIX_V2_VARIAVEL = '0190a1b2-0000-7000-8000-000000000022';
  const ID_TED_VARIAVEL = '0190a1b2-0000-7000-8000-000000000052';

  // Origem COMPPIX v2 com os dois templates (o padrão do clone é copiar cada um).
  const origemComTemplates = {
    idModelo: 'COMPPIX',
    versao: 2,
    descricao: 'Comprovante de PIX',
    situacao: 'ATIVO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    templateEstrutural: { idTemplate: ID_PIX_V2_ESTRUTURAL, nome: 'Estrutura PIX v2', situacao: 'PUBLICADO', campos: [] },
    templateVariavel: { idTemplate: ID_PIX_V2_VARIAVEL, nome: 'Variáveis PIX v2', situacao: 'PUBLICADO', campos: [] },
  };

  function respostaClonado() {
    return HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), {
      status: 201,
      headers: { Location: '/modelos/COMPPIX/versoes/4', ETag: '"2"' },
    });
  }

  // Origem com templates e POST do clone que grava cada corpo recebido; a resposta é escolhida pelo teste.
  function instalarCloneComTemplates(corpos: unknown[], resposta: () => Response) {
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () => HttpResponse.json(origemComTemplates)),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, async ({ request }) => {
        corpos.push(await request.json());
        return resposta();
      }),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), { headers: { ETag: '"2"' } }),
      ),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(detalheQuery('COMPPIX', 4, 'Comprovante de PIX', 'RASCUNHO')),
      ),
    );
  }

  // Abre o diálogo de clone a partir da tela de detalhe da v2 e devolve o diálogo e as duas regiões.
  async function abrirClone(usuario: ReturnType<typeof userEvent.setup>) {
    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    return {
      dialogo,
      estrutural: within(dialogo).getByRole('region', { name: 'Template estrutural' }),
      variavel: within(dialogo).getByRole('region', { name: 'Template variável' }),
    };
  }

  it('padrão "copiar da origem": o corpo vai sem ids de template, e cada seletor mostra o que será copiado', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    instalarCloneComTemplates(corpos, respostaClonado);
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    const { dialogo, estrutural, variavel } = await abrirClone(usuario);
    expect(await within(estrutural).findByText('Copiar da origem: Estrutura PIX v2')).toBeInTheDocument();
    expect(within(variavel).getByText('Copiar da origem: Variáveis PIX v2')).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(corpos).toEqual([{ descricao: 'Comprovante de PIX' }]);
  });

  it('clonar trocando um template: o corpo leva só idTemplateVariavel, e o estrutural segue em copiar da origem', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    instalarCloneComTemplates(corpos, respostaClonado);
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    const { dialogo, estrutural, variavel } = await abrirClone(usuario);
    await usuario.click(await within(variavel).findByRole('button', { name: 'Usar Variáveis TED v1' }));
    expect(within(variavel).getByText(/somente leitura/i)).toBeInTheDocument();
    expect(within(estrutural).getByText('Copiar da origem: Estrutura PIX v2')).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(corpos).toEqual([{ descricao: 'Comprovante de PIX', idTemplateVariavel: ID_TED_VARIAVEL }]);
  });

  it('cancelar a criação de template dentro do clone: Esc fecha só o de template, e Cancelar também mantém o clone com a descrição e a outra escolha', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    instalarCloneComTemplates(corpos, respostaClonado);
    renderizarRota('/modelos/COMPPIX/versoes/2');

    const { estrutural, variavel } = await abrirClone(usuario);
    await usuario.click(await within(estrutural).findByRole('button', { name: 'Usar Estrutura PIX v2' }));
    expect(within(estrutural).getByText(/somente leitura/i)).toBeInTheDocument();

    // Esc no modal interno: fecha só a criação; o diálogo de clone (closeOnEscape desligado) continua.
    await usuario.click(within(variavel).getByRole('button', { name: 'Criar novo' }));
    expect(await screen.findByRole('dialog', { name: 'Criar template variável' })).toBeInTheDocument();
    await usuario.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Criar template variável' })).not.toBeInTheDocument());
    const dialogo = screen.getByRole('dialog', { name: 'Clonar modelo' });
    expect(within(dialogo).getByLabelText(/Descrição da nova versão/)).toHaveValue('Comprovante de PIX');
    expect(within(estrutural).getByText(/somente leitura/i)).toBeInTheDocument();

    // Cancelar na criação: volta ao clone com as mesmas escolhas.
    await usuario.click(within(variavel).getByRole('button', { name: 'Criar novo' }));
    const criacao = await screen.findByRole('dialog', { name: 'Criar template variável' });
    await usuario.click(within(criacao).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Criar template variável' })).not.toBeInTheDocument());
    expect(within(screen.getByRole('dialog', { name: 'Clonar modelo' })).getByLabelText(/Descrição da nova versão/)).toHaveValue(
      'Comprovante de PIX',
    );
    expect(within(estrutural).getByText(/somente leitura/i)).toBeInTheDocument();
    expect(corpos).toEqual([]);
  });

  it('422 com idTemplateVariavel aparece no seletor do variável, sem abrir a versão; trocar a escolha tira o erro', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    instalarCloneComTemplates(corpos, () =>
      HttpResponse.json(
        {
          type: 'about:blank',
          title: 'Dados inválidos',
          status: 422,
          errors: [{ parametro: 'idTemplateVariavel', mensagem: 'o template variável informado não existe' }],
        },
        { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    const { dialogo, variavel } = await abrirClone(usuario);
    await usuario.click(await within(variavel).findByRole('button', { name: 'Usar Variáveis TED v1' }));
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    expect(await within(variavel).findByRole('alert')).toHaveTextContent('o template variável informado não existe');
    expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/2');
    expect(screen.getByRole('dialog', { name: 'Clonar modelo' })).toBeInTheDocument();

    await usuario.click(within(variavel).getByRole('button', { name: 'Usar Variáveis DOC v1' }));
    await waitFor(() => expect(within(variavel).queryByRole('alert')).not.toBeInTheDocument());
  });

  it('releitura da origem que falha com dados em cache: o formulário segue com a descrição e a escolha, e o clone envia o corpo certo', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    const cliente = criarQueryClient();
    instalarCloneComTemplates(corpos, respostaClonado);
    const { roteador } = renderizarComCliente('/modelos/COMPPIX/versoes/2', cliente);

    const { dialogo, variavel } = await abrirClone(usuario);
    const campo = within(dialogo).getByLabelText(/Descrição da nova versão/);
    await usuario.clear(campo);
    await usuario.type(campo, 'Clone com ajuste');
    await usuario.click(await within(variavel).findByRole('button', { name: 'Usar Variáveis TED v1' }));

    // A query passa a responder 503; a releitura (invalidação) esgota a nova tentativa e falha.
    servidor.use(http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () => problema(503, 'Serviço indisponível')));
    await cliente.invalidateQueries({ queryKey: ['modelo', 'COMPPIX', 2] });
    await waitFor(() => expect(cliente.getQueryState(['modelo', 'COMPPIX', 2])?.status).toBe('error'), { timeout: 5000 });

    expect(screen.getByRole('dialog', { name: 'Clonar modelo' })).toBe(dialogo);
    expect(within(dialogo).getByLabelText(/Descrição da nova versão/)).toHaveValue('Clone com ajuste');
    expect(within(variavel).getByText(/somente leitura/i)).toBeInTheDocument();
    expect(within(variavel).queryByRole('alert')).not.toBeInTheDocument();

    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(corpos).toEqual([{ descricao: 'Clone com ajuste', idTemplateVariavel: ID_TED_VARIAVEL }]);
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

// Revisão M3: com o clone em andamento o diálogo não fecha (Cancelar desabilitado, X e Esc sem efeito).
describe('clonar modelo: pendência não fecha o diálogo (revisão)', () => {
  function instalarCloneLento(resposta: () => Promise<Response> | Response) {
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () => HttpResponse.json(detalheQuery('COMPPIX', 2, 'Comprovante de PIX', 'ATIVO'))),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, () => resposta()),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), { headers: { ETag: '"2"' } }),
      ),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(detalheQuery('COMPPIX', 4, 'Comprovante de PIX', 'RASCUNHO')),
      ),
    );
  }

  it('com o clone em andamento, Esc e X não fecham e Cancelar fica desabilitado; o clone termina e abre a versão nova', async () => {
    const usuario = userEvent.setup();
    instalarCloneLento(async () => {
      await pausa(1200);
      return HttpResponse.json(modeloCommand(4, 'RASCUNHO', 'Comprovante de PIX'), {
        status: 201,
        headers: { Location: '/modelos/COMPPIX/versoes/4', ETag: '"2"' },
      });
    });
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    await waitFor(() => expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toBeDisabled());

    await usuario.keyboard('{Escape}');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Fechar' }));
    expect(screen.getByRole('dialog', { name: 'Clonar modelo' })).toBeInTheDocument();

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'), { timeout: 3000 });
  });

  it('depois de erro, Cancelar volta a fechar o diálogo sem abrir versão', async () => {
    const usuario = userEvent.setup();
    instalarCloneLento(async () => {
      await pausa(200);
      return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
    });
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    expect(await within(dialogo).findByText('Serviço indisponível')).toBeInTheDocument();

    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Clonar modelo' })).not.toBeInTheDocument());
    expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/2');
  });
});
