import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.2: editor do rascunho (descrição, criar e vincular template, renomear, somente leitura).

const COMMAND = '*/api/command';
const ID_ESTRUTURAL_PIX = '0190a1b2-0000-7000-8000-000000000012';
const ID_VARIAVEL_PIX = '0190a1b2-0000-7000-8000-000000000021';
const ID_VARIAVEL_BOLETO = '0190a1b2-0000-7000-8000-000000000002';
const ID_ESTRUTURAL_BOLETO = '0190a1b2-0000-7000-8000-000000000001';
const ID_ESTRUTURAL_NOVO = '0190a1b2-0000-7000-8000-0000000000aa';

// Visão editável do modelo (command), com ETag. Os ids dos templates vêm daqui.
function modeloEditavel(versao: { idModelo: string; numero: number; descricao: string; situacao?: string; estrutural?: string | null; variavel?: string | null }) {
  return {
    idModelo: versao.idModelo,
    versao: versao.numero,
    descricao: versao.descricao,
    situacao: versao.situacao ?? 'RASCUNHO',
    idTemplateEstrutural: versao.estrutural ?? null,
    idTemplateVariavel: versao.variavel ?? null,
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
  };
}

function templateEditavel(idTemplate: string, nome: string, situacao: string) {
  return {
    idTemplate,
    nome,
    descricao: null,
    situacao,
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
    campos: [],
  };
}

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('editor do rascunho (4.2)', () => {
  it('abrir COMPPIX v3 lê o modelo e os templates vinculados na command (ETag) e mostra o checklist', async () => {
    const chamadas: string[] = [];
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, ({ request }) => {
        chamadas.push(new URL(request.url).pathname);
        return HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', estrutural: ID_ESTRUTURAL_PIX, variavel: ID_VARIAVEL_PIX }),
          { headers: { ETag: '"3"' } },
        );
      }),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, ({ request }) => {
        chamadas.push(new URL(request.url).pathname);
        return HttpResponse.json(templateEditavel(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', 'RASCUNHO'), {
          headers: { ETag: '"1"' },
        });
      }),
      http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}`, ({ request }) => {
        chamadas.push(new URL(request.url).pathname);
        return HttpResponse.json(templateEditavel(ID_VARIAVEL_PIX, 'Variáveis PIX v1', 'PUBLICADO'), {
          headers: { ETag: '"1"' },
        });
      }),
    );

    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    expect(await screen.findByRole('heading', { name: 'COMPPIX v3' })).toBeInTheDocument();
    expect(chamadas).toEqual(
      expect.arrayContaining([
        '/api/command/modelos/COMPPIX/versoes/3',
        `/api/command/templates-estruturais/${ID_ESTRUTURAL_PIX}`,
        `/api/command/templates-variaveis/${ID_VARIAVEL_PIX}`,
      ]),
    );
    expect(await screen.findByText('Campo com indexador na posição 1')).toBeInTheDocument();
  });

  it('modelo que não é rascunho mostra a mensagem e o link para o detalhe', async () => {
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPTED/versoes/1`, () =>
        HttpResponse.json(modeloEditavel({ idModelo: 'COMPTED', numero: 1, descricao: 'TED', situacao: 'ATIVO' }), {
          headers: { ETag: '"1"' },
        }),
      ),
    );
    renderizarRota('/modelos/COMPTED/versoes/1/editar');

    expect(await screen.findByText(/somente rascunhos podem ser editados/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Voltar para o detalhe/ })).toHaveAttribute(
      'href',
      '/modelos/COMPTED/versoes/1',
    );
  });

  it('salvar a descrição envia If-Match com o ETag atual e usa o ETag devolvido no salvamento seguinte', async () => {
    const usuario = userEvent.setup();
    const ifMatch: (string | null)[] = [];
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)' }), {
          headers: { ETag: '"3"' },
        }),
      ),
      http.patch(`${COMMAND}/modelos/COMPPIX/versoes/3`, ({ request }) => {
        ifMatch.push(request.headers.get('If-Match'));
        const etagNovo = ifMatch.length === 1 ? '"4"' : '"5"';
        return HttpResponse.json(modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Descrição nova' }), {
          headers: { ETag: etagNovo },
        });
      }),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const campo = await screen.findByLabelText('Descrição do modelo');
    await usuario.clear(campo);
    await usuario.type(campo, 'Descrição nova');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));
    await waitFor(() => expect(ifMatch).toHaveLength(1));

    await usuario.type(campo, ' v2');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));
    await waitFor(() => expect(ifMatch).toHaveLength(2));

    expect(ifMatch).toEqual(['"3"', '"4"']);
  });

  it('412 ao salvar mostra "alterado por outra pessoa", mantém o texto digitado e recarrega os GET editáveis', async () => {
    const usuario = userEvent.setup();
    let leituras = 0;
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPBOL/versoes/2`, () => {
        leituras += 1;
        return HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPBOL', numero: 2, descricao: 'Comprovante de boleto (rascunho)', estrutural: ID_ESTRUTURAL_BOLETO, variavel: ID_VARIAVEL_BOLETO }),
          { headers: { ETag: '"2"' } },
        );
      }),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_BOLETO}`, () =>
        HttpResponse.json(templateEditavel(ID_ESTRUTURAL_BOLETO, 'Estrutura BOLETO v2', 'RASCUNHO'), { headers: { ETag: '"1"' } }),
      ),
      http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_BOLETO}`, () =>
        HttpResponse.json(templateEditavel(ID_VARIAVEL_BOLETO, 'Variável BOLETO v2', 'RASCUNHO'), { headers: { ETag: '"5"' } }),
      ),
      http.patch(`${COMMAND}/modelos/COMPBOL/versoes/2`, () =>
        problema(412, 'Recurso alterado por outra pessoa', 'O modelo mudou desde a leitura.'),
      ),
    );
    renderizarRota('/modelos/COMPBOL/versoes/2/editar');

    const campo = await screen.findByLabelText('Descrição do modelo');
    await usuario.clear(campo);
    await usuario.type(campo, 'texto digitado');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));

    expect(await screen.findByText(/alterado por outra pessoa/)).toBeInTheDocument();
    expect(campo).toHaveValue('texto digitado');
    const leiturasAntes = leituras;
    await usuario.click(screen.getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(leituras).toBeGreaterThan(leiturasAntes));
    expect(campo).toHaveValue('texto digitado');
  });

  it('renomear o template variável envia PATCH com o If-Match lido na command', async () => {
    const usuario = userEvent.setup();
    let ifMatch: string | null = null;
    let caminho = '';
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPBOL/versoes/2`, () =>
        HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPBOL', numero: 2, descricao: 'Comprovante de boleto (rascunho)', estrutural: ID_ESTRUTURAL_BOLETO, variavel: ID_VARIAVEL_BOLETO }),
          { headers: { ETag: '"2"' } },
        ),
      ),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_BOLETO}`, () =>
        HttpResponse.json(templateEditavel(ID_ESTRUTURAL_BOLETO, 'Estrutura BOLETO v2', 'RASCUNHO'), { headers: { ETag: '"1"' } }),
      ),
      http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_BOLETO}`, () =>
        HttpResponse.json(templateEditavel(ID_VARIAVEL_BOLETO, 'Variável BOLETO v2', 'RASCUNHO'), { headers: { ETag: '"5"' } }),
      ),
      http.patch(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_BOLETO}`, ({ request }) => {
        caminho = new URL(request.url).pathname;
        ifMatch = request.headers.get('If-Match');
        return HttpResponse.json(templateEditavel(ID_VARIAVEL_BOLETO, 'Variáveis BOLETO v2 (nova)', 'RASCUNHO'), {
          headers: { ETag: '"6"' },
        });
      }),
    );
    renderizarRota('/modelos/COMPBOL/versoes/2/editar');

    const regiao = await screen.findByRole('region', { name: 'Template variável' });
    const nome = await within(regiao).findByLabelText('Nome do template');
    await usuario.clear(nome);
    await usuario.type(nome, 'Variáveis BOLETO v2 (nova)');
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar nome e descrição' }));

    await waitFor(() => expect(caminho).toBe(`/api/command/templates-variaveis/${ID_VARIAVEL_BOLETO}`));
    expect(ifMatch).toBe('"5"');
  });

  it('template PUBLICADO vinculado aparece só para leitura, com a orientação de clonar', async () => {
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', variavel: ID_VARIAVEL_PIX }), {
          headers: { ETag: '"3"' },
        }),
      ),
      http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}`, () =>
        HttpResponse.json(templateEditavel(ID_VARIAVEL_PIX, 'Variáveis PIX v1', 'PUBLICADO'), { headers: { ETag: '"1"' } }),
      ),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template variável' });
    expect(await within(regiao).findByText(/clone o modelo ou crie outro template/)).toBeInTheDocument();
    expect(within(regiao).queryByLabelText('Nome do template')).not.toBeInTheDocument();
  });

  it('criar template estrutural: POST uma vez; PATCH 503 mostra "criado, mas não vinculado"; "Vincular" repete só o PATCH', async () => {
    const usuario = userEvent.setup();
    let postagens = 0;
    let patchs: { ifMatch: string | null; corpo: unknown }[] = [];
    let falhasRestantes = 1;
    let modelo = modeloEditavel({ idModelo: 'COMPDOC', numero: 1, descricao: 'Comprovante de DOC (em montagem)' });
    let etag = '"1"';
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPDOC/versoes/1`, () => HttpResponse.json(modelo, { headers: { ETag: etag } })),
      http.post(`${COMMAND}/templates-estruturais`, () => {
        postagens += 1;
        return HttpResponse.json(templateEditavel(ID_ESTRUTURAL_NOVO, 'Estrutura DOC v1', 'RASCUNHO'), {
          status: 201,
          headers: { Location: `/templates-estruturais/${ID_ESTRUTURAL_NOVO}`, ETag: '"1"' },
        });
      }),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_NOVO}`, () =>
        HttpResponse.json(templateEditavel(ID_ESTRUTURAL_NOVO, 'Estrutura DOC v1', 'RASCUNHO'), { headers: { ETag: '"1"' } }),
      ),
      http.patch(`${COMMAND}/modelos/COMPDOC/versoes/1`, async ({ request }) => {
        const corpo = await request.json();
        patchs = [...patchs, { ifMatch: request.headers.get('If-Match'), corpo }];
        if (falhasRestantes > 0) {
          falhasRestantes -= 1;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        etag = '"2"';
        modelo = { ...modelo, idTemplateEstrutural: ID_ESTRUTURAL_NOVO };
        return HttpResponse.json(modelo, { headers: { ETag: etag } });
      }),
    );
    renderizarRota('/modelos/COMPDOC/versoes/1/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await usuario.click(within(regiao).getByRole('button', { name: 'Criar template estrutural' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.type(within(dialogo).getByLabelText('Nome do template'), 'Estrutura DOC v1');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar template' }));

    expect(await within(regiao).findByText(/criado, mas não vinculado/)).toBeInTheDocument();
    expect(postagens).toBe(1);
    expect(patchs).toHaveLength(1);
    expect(patchs[0]).toEqual({ ifMatch: '"1"', corpo: { idTemplateEstrutural: ID_ESTRUTURAL_NOVO } });

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));

    await waitFor(() => expect(within(regiao).queryByText(/criado, mas não vinculado/)).not.toBeInTheDocument());
    // Vinculado e em rascunho: o formulário de renomear aparece já com o nome do template.
    expect(await within(regiao).findByLabelText('Nome do template')).toHaveValue('Estrutura DOC v1');
    expect(postagens).toBe(1);
    expect(patchs).toHaveLength(2);
    expect(patchs[1]).toEqual({ ifMatch: '"1"', corpo: { idTemplateEstrutural: ID_ESTRUTURAL_NOVO } });
  });

  // Regressão (I1): a leitura de edição não pode ser refeita pelo foco da janela. Se fosse, o ETag novo
  // (outra pessoa salvou) chegaria ao formulário com o texto antigo, e o salvamento sobrescreveria sem 412.
  it('refoco da janela não relê a edição: a descrição sai com o If-Match lido na abertura e recebe 412', async () => {
    const usuario = userEvent.setup();
    const ifMatch: (string | null)[] = [];
    let leituras = 0;
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPFOC/versoes/1`, () => {
        leituras += 1;
        return leituras === 1
          ? HttpResponse.json(modeloEditavel({ idModelo: 'COMPFOC', numero: 1, descricao: 'x' }), { headers: { ETag: '"3"' } })
          : HttpResponse.json(modeloEditavel({ idModelo: 'COMPFOC', numero: 1, descricao: 'y' }), { headers: { ETag: '"4"' } });
      }),
      http.patch(`${COMMAND}/modelos/COMPFOC/versoes/1`, ({ request }) => {
        ifMatch.push(request.headers.get('If-Match'));
        if (request.headers.get('If-Match') !== '"3"') {
          return HttpResponse.json(modeloEditavel({ idModelo: 'COMPFOC', numero: 1, descricao: 'y' }), { headers: { ETag: '"5"' } });
        }
        return problema(412, 'Recurso alterado por outra pessoa', 'O modelo mudou desde a leitura.');
      }),
    );
    renderizarRota('/modelos/COMPFOC/versoes/1/editar');

    const campo = await screen.findByLabelText('Descrição do modelo');
    expect(campo).toHaveValue('x');
    window.dispatchEvent(new Event('visibilitychange'));
    await usuario.clear(campo);
    await usuario.type(campo, 'minha versão');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));

    expect(await screen.findByText(/alterado por outra pessoa/)).toBeInTheDocument();
    expect(ifMatch).toEqual(['"3"']);
    expect(leituras).toBe(1);
  });

  // Regressão (N1): o editor não pode reabrir com o template do cache se outro modelo o publicou meanwhile.
  // Ao desmontar, o editor remove os GET editáveis; a reabertura lê a command de novo (ETag novo).
  it('reabrir o editor depois de o template ser publicado por outro modelo mostra somente leitura (relê a command)', async () => {
    let publicado = false;
    let leiturasTemplate = 0;
    servidor.use(
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX', estrutural: ID_ESTRUTURAL_PIX }), {
          headers: { ETag: '"3"' },
        }),
      ),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () => {
        leiturasTemplate += 1;
        return publicado
          ? HttpResponse.json(templateEditavel(ID_ESTRUTURAL_PIX, 'Estrutura PIX', 'PUBLICADO'), { headers: { ETag: '"2"' } })
          : HttpResponse.json(templateEditavel(ID_ESTRUTURAL_PIX, 'Estrutura PIX', 'RASCUNHO'), { headers: { ETag: '"1"' } });
      }),
    );
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    expect(await screen.findByLabelText('Nome do template')).toBeInTheDocument();
    expect(leiturasTemplate).toBe(1);

    await act(() => roteador.navigate('/modelos'));
    await waitFor(() => expect(screen.queryByLabelText('Nome do template')).not.toBeInTheDocument());

    publicado = true;
    await act(() => roteador.navigate('/modelos/COMPPIX/versoes/3/editar'));

    expect(await screen.findByText('Somente leitura')).toBeInTheDocument();
    expect(screen.queryByLabelText('Nome do template')).not.toBeInTheDocument();
    expect(leiturasTemplate).toBe(2);
  });
});
