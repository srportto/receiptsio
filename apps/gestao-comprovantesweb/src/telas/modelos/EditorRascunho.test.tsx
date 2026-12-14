import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.2: editor do rascunho (descrição, criar e vincular template, renomear, somente leitura).

const COMMAND = '*/api/command';
const QUERY = '*/api/query';
const ID_ESTRUTURAL_PIX = '0190a1b2-0000-7000-8000-000000000012';
const ID_VARIAVEL_PIX = '0190a1b2-0000-7000-8000-000000000021';
const ID_VARIAVEL_BOLETO = '0190a1b2-0000-7000-8000-000000000002';
const ID_ESTRUTURAL_BOLETO = '0190a1b2-0000-7000-8000-000000000001';
const ID_ESTRUTURAL_NOVO = '0190a1b2-0000-7000-8000-0000000000aa';
const ID_ESTRUTURAL_TROCA = '0190a1b2-0000-7000-8000-0000000000bb';
const ID_VARIAVEL_DOC = '0190a1b2-0000-7000-8000-000000000041';
const ID_VARIAVEL_COPIA = '0190a1b2-0000-7000-8000-0000000000cc';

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
    expect(await within(regiao).findByText(/não pode ser alterado/)).toBeInTheDocument();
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
    await usuario.click(within(regiao).getByRole('button', { name: 'Criar novo' }));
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

// Template como a command o devolve na edição, com campos (usado pela troca de template).
function templateComCampos(idTemplate: string, nome: string, campos: unknown[], situacao = 'RASCUNHO') {
  return {
    idTemplate,
    nome,
    descricao: null,
    situacao,
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
    campos,
  };
}

function campoDoTemplate(idCampo: number, nomeCampo: string, ordem: number, posicaoIndexador: number | null) {
  return {
    idCampo,
    nomeCampo,
    tipoDado: 'TEXTO',
    ordem,
    aceitaNuloVazio: false,
    posicaoIndexador,
    descricaoCampoTemplate: null,
    descricaoBase: null,
    descricaoEfetiva: null,
  };
}

// Resposta da query com dois estruturais rascunho sem uso (a escolha vai direto, sem confirmação).
function listaEstruturaisTroca() {
  const item = (idTemplate: string, nome: string) => ({
    idTemplate,
    nome,
    descricao: null,
    situacao: 'RASCUNHO',
    quantidadeCampos: 1,
    quantidadeModelosQueUsam: 0,
    possuiIndexador1: false,
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
  });
  return http.get(`${QUERY}/templates-estruturais`, () =>
    HttpResponse.json({
      items: [item(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)'), item(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)')],
      pagination: { page: 1, size: 10, totalElements: 2, totalPages: 1 },
    }),
  );
}

// Regressão da troca (design D9): A → B → A não pode misturar os formulários de B com o id e o ETag de A.
describe('troca de template no editor (5.1)', () => {
  it('A → B → A e salvar a lista envia os campos e o ETag de A', async () => {
    const usuario = userEvent.setup();
    const puts: { caminho: string; corpo: unknown; ifMatch: string | null }[] = [];
    let vinculado = ID_ESTRUTURAL_PIX;
    let versaoModelo = 1;
    servidor.use(
      listaEstruturaisTroca(),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', estrutural: vinculado }),
          { headers: { ETag: `"${versaoModelo}"` } },
        ),
      ),
      http.patch(`${COMMAND}/modelos/COMPPIX/versoes/3`, async ({ request }) => {
        const corpo = (await request.json()) as { idTemplateEstrutural: string };
        vinculado = corpo.idTemplateEstrutural;
        versaoModelo += 1;
        return HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', estrutural: vinculado }),
          { headers: { ETag: `"${versaoModelo}"` } },
        );
      }),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"1"' },
        }),
      ),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_TROCA}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)', [campoDoTemplate(20, 'valor', 1, null)]), {
          headers: { ETag: '"7"' },
        }),
      ),
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, async ({ request }) => {
        puts.push({ caminho: new URL(request.url).pathname, corpo: await request.json(), ifMatch: request.headers.get('If-Match') });
        return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"2"' },
        });
      }),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    await within(regiao).findByText(/1\. valor/);

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    expect(await within(regiao).findByText(/1\. id_transacao/)).toBeInTheDocument();

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(puts).toHaveLength(1));
    expect(puts[0]).toEqual({
      caminho: `/api/command/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`,
      ifMatch: '"1"',
      corpo: { campos: [{ idCampo: 1, ordem: 1, aceitaNuloVazio: false, posicaoIndexador: 1, descricaoCampoTemplate: null }] },
    });
  });

  it('A → B → A: o formulário de nome do template mostra o nome de A e renomeia A com o ETag de A', async () => {
    const usuario = userEvent.setup();
    const patchs: { caminho: string; ifMatch: string | null }[] = [];
    let vinculado = ID_ESTRUTURAL_PIX;
    let versaoModelo = 1;
    servidor.use(
      listaEstruturaisTroca(),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
        HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', estrutural: vinculado }),
          { headers: { ETag: `"${versaoModelo}"` } },
        ),
      ),
      http.patch(`${COMMAND}/modelos/COMPPIX/versoes/3`, async ({ request }) => {
        const corpo = (await request.json()) as { idTemplateEstrutural: string };
        vinculado = corpo.idTemplateEstrutural;
        versaoModelo += 1;
        return HttpResponse.json(
          modeloEditavel({ idModelo: 'COMPPIX', numero: 3, descricao: 'Comprovante de PIX (rascunho v3)', estrutural: vinculado }),
          { headers: { ETag: `"${versaoModelo}"` } },
        );
      }),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"1"' },
        }),
      ),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_TROCA}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)', [campoDoTemplate(20, 'valor', 1, null)]), {
          headers: { ETag: '"7"' },
        }),
      ),
      http.patch(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, ({ request }) => {
        patchs.push({ caminho: new URL(request.url).pathname, ifMatch: request.headers.get('If-Match') });
        return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (nova)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"2"' },
        });
      }),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    const nome = await within(regiao).findByLabelText('Nome do template');
    expect(nome).toHaveValue('Estrutura PIX v3 (rascunho)');

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    await waitFor(() => expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Estrutura TROCA v1 (rascunho)'));

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    await waitFor(() => expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Estrutura PIX v3 (rascunho)'));

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar nome e descrição' }));
    await waitFor(() => expect(patchs).toHaveLength(1));
    expect(patchs[0]).toEqual({ caminho: `/api/command/templates-estruturais/${ID_ESTRUTURAL_PIX}`, ifMatch: '"1"' });
  });
});

// Estado do modelo COMPPIX v3 nos testes de vínculo: cada PATCH aplica o vínculo e gera um ETag novo.
interface EstadoModelo {
  estrutural: string | null;
  variavel: string | null;
  etag: number;
  // Quantas vezes a command leu o modelo (GET com ETag).
  leituras?: number;
  // Com a command fora do ar, a leitura responde 503 (o cliente repete uma vez sozinho, depois mostra o erro).
  foraDoAr?: boolean;
}

interface OpcoesModelo {
  // Tentativas (1 = primeira) que respondem 503 sem aplicar nada.
  falhas?: number[];
  // Tentativas que respondem 412 sem aplicar o vínculo (outra pessoa salvou outra coisa: o ETag avança).
  conflitos?: number[];
  // Tentativas que aplicam o vínculo e respondem 412 (outra pessoa já vinculou o mesmo template).
  conflitosAplicados?: number[];
  // Segura a resposta até a promessa resolver.
  espera?: Promise<void>;
}

interface Escrita {
  caminho: string;
  corpo: Record<string, unknown>;
  ifMatch: string | null;
}

function modeloDoEstado(estado: EstadoModelo) {
  return modeloEditavel({
    idModelo: 'COMPPIX',
    numero: 3,
    descricao: 'Comprovante de PIX (rascunho v3)',
    estrutural: estado.estrutural,
    variavel: estado.variavel,
  });
}

// Modelo com PATCH. `falhas` lista as tentativas (1 = primeira) que respondem 503 sem aplicar nada; `conflitos`, as que
// respondem 412 (outra pessoa salvou: o ETag avança); `espera` segura a resposta.
function handlersModelo(estado: EstadoModelo, escritas: Escrita[], opcoes: OpcoesModelo = {}) {
  let tentativas = 0;
  return [
    http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () => {
      estado.leituras = (estado.leituras ?? 0) + 1;
      if (estado.foraDoAr) return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
      return HttpResponse.json(modeloDoEstado(estado), { headers: { ETag: `"${estado.etag}"` } });
    }),
    http.patch(`${COMMAND}/modelos/COMPPIX/versoes/3`, async ({ request }) => {
      tentativas += 1;
      const corpo = (await request.json()) as Record<string, unknown>;
      escritas.push({ caminho: new URL(request.url).pathname, corpo, ifMatch: request.headers.get('If-Match') });
      if (opcoes.espera) await opcoes.espera;
      if (opcoes.falhas?.includes(tentativas)) {
        return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
      }
      if (opcoes.conflitos?.includes(tentativas)) {
        estado.etag += 1;
        return problema(412, 'Recurso alterado por outra pessoa', 'O modelo mudou desde a leitura.');
      }
      if ('idTemplateEstrutural' in corpo) estado.estrutural = corpo.idTemplateEstrutural as string | null;
      if ('idTemplateVariavel' in corpo) estado.variavel = corpo.idTemplateVariavel as string | null;
      if (opcoes.conflitosAplicados?.includes(tentativas)) {
        estado.etag += 1;
        return problema(412, 'Recurso alterado por outra pessoa', 'O modelo mudou desde a leitura.');
      }
      estado.etag += 1;
      return HttpResponse.json(modeloDoEstado(estado), { headers: { ETag: `"${estado.etag}"` } });
    }),
  ];
}

// Templates lidos pela command: estruturais A (PIX, com id_transacao) e B (TROCA, com valor); variáveis DOC e PIX (publicado).
function handlersTemplates() {
  return [
    http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
      HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
        headers: { ETag: '"1"' },
      }),
    ),
    http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_TROCA}`, () =>
      HttpResponse.json(templateComCampos(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)', [campoDoTemplate(20, 'valor', 1, null)]), {
        headers: { ETag: '"7"' },
      }),
    ),
    http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_DOC}`, () =>
      HttpResponse.json(
        templateComCampos(ID_VARIAVEL_DOC, 'Variáveis DOC v1', [
          { idCampo: 8, nomeCampo: 'motivo_pagamento', tipoDado: 'TEXTO', ordem: 1, aceitaNuloVazio: true, descricaoCampoTemplate: null, descricaoBase: null, descricaoEfetiva: null },
        ]),
        { headers: { ETag: '"5"' } },
      ),
    ),
    http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}`, () =>
      HttpResponse.json(templateComCampos(ID_VARIAVEL_PIX, 'Variáveis PIX v1', [], 'PUBLICADO'), { headers: { ETag: '"1"' } }),
    ),
  ];
}

// Template A mutável: o teste altera nome, campos e ETag como se outra pessoa tivesse salvado; `leituras` conta os GET.
interface TemplateMutavel {
  nome: string;
  campos: unknown[];
  etag: string;
  leituras: number;
}

function handlersTemplateMutavel(template: TemplateMutavel, ifMatchCampos: (string | null)[]) {
  return [
    http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () => {
      template.leituras += 1;
      return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, template.nome, template.campos), {
        headers: { ETag: template.etag },
      });
    }),
    http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, ({ request }) => {
      ifMatchCampos.push(request.headers.get('If-Match'));
      return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, template.nome, template.campos), { headers: { ETag: '"10"' } });
    }),
  ];
}

function prepararEditor(estado: EstadoModelo, escritas: Escrita[], opcoes?: OpcoesModelo) {
  servidor.use(listaEstruturaisTroca(), ...handlersTemplates(), ...handlersModelo(estado, escritas, opcoes));
  return renderizarRota('/modelos/COMPPIX/versoes/3/editar');
}

describe('editor: vincular, copiar, trocar e desvincular (5.2)', () => {
  it('bloco sem template: escolher um rascunho sem uso vincula na hora, pelo PATCH com o ETag atual do modelo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template variável' });
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Variáveis DOC v1' }));

    expect(await within(regiao).findByText(/1\. motivo_pagamento/)).toBeInTheDocument();
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Variáveis DOC v1');
    expect(escritas).toEqual([
      { caminho: '/api/command/modelos/COMPPIX/versoes/3', corpo: { idTemplateVariavel: ID_VARIAVEL_DOC }, ifMatch: '"3"' },
    ]);
  });

  it('publicado vinculado: Copiar para editar cria a cópia pelo ModalTemplate, vincula a cópia e não escreve no publicado', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const postagens: Record<string, unknown>[] = [];
    const escritasNoPublicado: string[] = [];
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async ({ request }) => {
        postagens.push((await request.json()) as Record<string, unknown>);
        return HttpResponse.json(templateComCampos(ID_VARIAVEL_COPIA, 'Variáveis PIX v1 (cópia)', []), {
          status: 201,
          headers: { Location: `/templates-variaveis/${ID_VARIAVEL_COPIA}`, ETag: '"1"' },
        });
      }),
      http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_COPIA}`, () =>
        HttpResponse.json(templateComCampos(ID_VARIAVEL_COPIA, 'Variáveis PIX v1 (cópia)', []), { headers: { ETag: '"1"' } }),
      ),
      http.patch(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}`, () => {
        escritasNoPublicado.push('PATCH');
        return HttpResponse.json(templateComCampos(ID_VARIAVEL_PIX, 'alterado', [], 'PUBLICADO'), { headers: { ETag: '"2"' } });
      }),
      http.put(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}/campos`, () => {
        escritasNoPublicado.push('PUT');
        return HttpResponse.json(templateComCampos(ID_VARIAVEL_PIX, 'alterado', [], 'PUBLICADO'), { headers: { ETag: '"2"' } });
      }),
    );
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: ID_VARIAVEL_PIX, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template variável' });
    await within(regiao).findByText(/não pode ser alterado/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Copiar para editar' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar cópia' }));

    await waitFor(() => expect(escritas).toHaveLength(1));
    expect(postagens).toEqual([{ nome: 'Variáveis PIX v1 (cópia)', descricao: null, idTemplateOrigem: ID_VARIAVEL_PIX }]);
    expect(escritas[0]).toEqual({
      caminho: '/api/command/modelos/COMPPIX/versoes/3',
      corpo: { idTemplateVariavel: ID_VARIAVEL_COPIA },
      ifMatch: '"3"',
    });
    expect(await within(regiao).findByLabelText('Nome do template')).toHaveValue('Variáveis PIX v1 (cópia)');
    expect(escritasNoPublicado).toEqual([]);
  });

  it('Trocar com alterações não salvas pede confirmação; cancelar mantém o vínculo e o texto digitado', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    const descricao = within(regiao).getByLabelText('Descrição no template');
    await usuario.type(descricao, ' texto digitado');

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/Há alterações não salvas/)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(within(regiao).queryByRole('button', { name: 'Cancelar troca' })).not.toBeInTheDocument();
    expect(descricao).toHaveValue(' texto digitado');
    expect(escritas).toEqual([]);

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Trocar mesmo assim' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));

    await waitFor(() => expect(escritas).toHaveLength(1));
    expect(escritas[0]).toEqual({
      caminho: '/api/command/modelos/COMPPIX/versoes/3',
      corpo: { idTemplateEstrutural: ID_ESTRUTURAL_TROCA },
      ifMatch: '"3"',
    });
  });

  it('alteração só no nome do template também pede confirmação antes de trocar', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    const nome = await within(regiao).findByLabelText('Nome do template');
    await usuario.type(nome, ' (nova)');
    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));

    expect(await screen.findByRole('dialog')).toHaveTextContent(/Há alterações não salvas/);
    expect(escritas).toEqual([]);
  });

  it('Desvincular: confirma, envia null no id do tipo e diz que o template continua no catálogo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: null, variavel: ID_VARIAVEL_DOC, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template variável' });
    await within(regiao).findByLabelText('Nome do template');
    await usuario.click(within(regiao).getByRole('button', { name: 'Desvincular' }));

    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/continua no catálogo/)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Desvincular' }));

    await waitFor(() => expect(escritas).toHaveLength(1));
    expect(escritas[0]).toEqual({
      caminho: '/api/command/modelos/COMPPIX/versoes/3',
      corpo: { idTemplateVariavel: null },
      ifMatch: '"3"',
    });
    expect(await within(regiao).findByText('não vinculado')).toBeInTheDocument();
    expect(within(regiao).getByRole('button', { name: 'Usar Variáveis DOC v1' })).toBeInTheDocument();
  });

  it('Falha ao trocar com template já vinculado: mostra o anterior, avisa "escolhido, mas não vinculado" e Vincular repete só o PATCH', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, { falhas: [1] });

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));

    expect(await within(regiao).findByText(/escolhido, mas não vinculado/)).toBeInTheDocument();
    expect(within(regiao).getByText(/1\. id_transacao/)).toBeInTheDocument();
    expect(escritas).toHaveLength(1);

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));

    await within(regiao).findByText(/1\. valor/);
    await waitFor(() => expect(within(regiao).queryByText(/escolhido, mas não vinculado/)).not.toBeInTheDocument());
    expect(escritas).toHaveLength(2);
    expect(escritas[1]).toEqual({
      caminho: '/api/command/modelos/COMPPIX/versoes/3',
      corpo: { idTemplateEstrutural: ID_ESTRUTURAL_TROCA },
      ifMatch: '"3"',
    });
  });

  it('412 no vínculo: Recarregar e depois Vincular repetem só o PATCH, com o ETag novo do modelo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const estado: EstadoModelo = { estrutural: null, variavel: null, etag: 3 };
    prepararEditor(estado, escritas, { conflitos: [1] });

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));

    expect(await within(regiao).findByText('Alterado por outra pessoa')).toBeInTheDocument();
    const leiturasAntes = estado.leituras ?? 0;
    await usuario.click(within(regiao).getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(estado.leituras ?? 0).toBeGreaterThan(leiturasAntes));
    expect(within(regiao).getByText(/escolhido, mas não vinculado/)).toBeInTheDocument();

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));

    await within(regiao).findByText(/1\. valor/);
    expect(escritas.map((escrita) => escrita.ifMatch)).toEqual(['"3"', '"4"']);
    expect(escritas[1]?.corpo).toEqual({ idTemplateEstrutural: ID_ESTRUTURAL_TROCA });
  });

  // Revisão: a falha de vínculo fica com o template A vinculado. Repetir o vínculo para B com A editado (sujo) descarta
  // o texto digitado, então pede confirmação; a repetição sem alteração segue direta.
  async function prepararFalhaComListaEditada() {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, { falhas: [1] });
    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    expect(await within(regiao).findByText(/escolhido, mas não vinculado/)).toBeInTheDocument();
    return { usuario, escritas, regiao };
  }

  it('Vincular com alteração não salva no template atual pede confirmação; cancelar não envia PATCH e mantém tudo', async () => {
    const { usuario, escritas, regiao } = await prepararFalhaComListaEditada();
    const descricao = within(regiao).getByLabelText('Descrição no template');
    await usuario.type(descricao, ' editado');

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/Alterações não salvas/)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(escritas).toHaveLength(1);
    expect(descricao).toHaveValue(' editado');
    expect(within(regiao).getByText(/1\. id_transacao/)).toBeInTheDocument();
    expect(within(regiao).getByText(/escolhido, mas não vinculado/)).toBeInTheDocument();

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Vincular mesmo assim' }));

    await within(regiao).findByText(/1\. valor/);
    expect(escritas).toHaveLength(2);
    expect(escritas[1]).toEqual({
      caminho: '/api/command/modelos/COMPPIX/versoes/3',
      corpo: { idTemplateEstrutural: ID_ESTRUTURAL_TROCA },
      ifMatch: '"3"',
    });
  });

  it('Tentar novamente com alteração não salva no template atual também pede confirmação antes de repetir', async () => {
    const { usuario, escritas, regiao } = await prepararFalhaComListaEditada();
    await usuario.type(within(regiao).getByLabelText('Descrição no template'), ' editado');

    await usuario.click(within(regiao).getByRole('button', { name: 'Tentar novamente' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/Alterações não salvas/)).toBeInTheDocument();
    expect(escritas).toHaveLength(1);
    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await usuario.click(within(regiao).getByRole('button', { name: 'Tentar novamente' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Vincular mesmo assim' }));

    await within(regiao).findByText(/1\. valor/);
    expect(escritas).toHaveLength(2);
  });

  it('Vincular sem alteração não salva repete direto, sem confirmação', async () => {
    const { usuario, escritas, regiao } = await prepararFalhaComListaEditada();

    await usuario.click(within(regiao).getByRole('button', { name: 'Vincular' }));

    await within(regiao).findByText(/1\. valor/);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(escritas).toHaveLength(2);
  });

  // Revisão D9: A é relido só quando a pessoa volta a ele. Se A foi lido de novo logo após o vínculo de B, a volta
  // mostra o conteúdo do momento da troca (cache de staleTime infinito) e o ETag velho.
  it('troca A → B → A: sem GET de A entre o vínculo de B e a volta; a tela mostra A atual e Salvar usa o ETag novo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const estado: EstadoModelo = { estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 };
    const templateA: TemplateMutavel = { nome: 'Estrutura PIX v3 (rascunho)', campos: [campoDoTemplate(1, 'id_transacao', 1, 1)], etag: '"1"', leituras: 0 };
    const ifMatchCampos: (string | null)[] = [];
    servidor.use(
      listaEstruturaisTroca(),
      ...handlersModelo(estado, escritas),
      ...handlersTemplateMutavel(templateA, ifMatchCampos),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_TROCA}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)', [campoDoTemplate(20, 'valor', 1, null)]), {
          headers: { ETag: '"7"' },
        }),
      ),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    const leiturasAntesDaTroca = templateA.leituras;

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    await within(regiao).findByText(/1\. valor/);
    expect(templateA.leituras).toBe(leiturasAntesDaTroca);

    // Outra pessoa altera A enquanto o modelo aponta para B.
    templateA.nome = 'Estrutura PIX v3 (alterada por outra pessoa)';
    templateA.campos = [campoDoTemplate(5, 'campo_novo', 1, null)];
    templateA.etag = '"9"';

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));

    await within(regiao).findByText(/1\. campo_novo/);
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Estrutura PIX v3 (alterada por outra pessoa)');
    expect(templateA.leituras).toBe(leiturasAntesDaTroca + 1);

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(ifMatchCampos).toHaveLength(1));
    expect(ifMatchCampos).toEqual(['"9"']);
  });

  it('desvincular A e vincular A de novo: sem GET de A enquanto desvinculado; A volta com o conteúdo e o ETag atuais', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const estado: EstadoModelo = { estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 };
    const templateA: TemplateMutavel = { nome: 'Estrutura PIX v3 (rascunho)', campos: [campoDoTemplate(1, 'id_transacao', 1, 1)], etag: '"1"', leituras: 0 };
    const ifMatchCampos: (string | null)[] = [];
    servidor.use(listaEstruturaisTroca(), ...handlersModelo(estado, escritas), ...handlersTemplateMutavel(templateA, ifMatchCampos));
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    const leiturasAntesDaDesvinculacao = templateA.leituras;

    await usuario.click(within(regiao).getByRole('button', { name: 'Desvincular' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desvincular' }));
    expect(await within(regiao).findByText('não vinculado')).toBeInTheDocument();
    expect(templateA.leituras).toBe(leiturasAntesDaDesvinculacao);

    templateA.nome = 'Estrutura PIX v3 (alterada por outra pessoa)';
    templateA.campos = [campoDoTemplate(5, 'campo_novo', 1, null)];
    templateA.etag = '"9"';

    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    await within(regiao).findByText(/1\. campo_novo/);
    expect(templateA.leituras).toBe(leiturasAntesDaDesvinculacao + 1);

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(ifMatchCampos).toHaveLength(1));
    expect(ifMatchCampos).toEqual(['"9"']);
    expect(escritas.map((escrita) => escrita.corpo)).toEqual([{ idTemplateEstrutural: null }, { idTemplateEstrutural: ID_ESTRUTURAL_PIX }]);
  });

  // Regressão da key (design D9): o PUT de A responde depois que a tela já está em B. A resposta recoloca A no cache
  // (setQueryData), então voltar para A não passa pelo carregamento: sem `key={idTemplate}`, os formulários de B
  // seriam reaproveitados com o id e o ETag de A.
  it('PUT de A responde depois da troca para B: voltar para A mostra A e Salvar campos usa o ETag da resposta do PUT', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const estado: EstadoModelo = { estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 };
    const putsA: { ifMatch: string | null }[] = [];
    let liberarPut: () => void = () => undefined;
    const respostaPut = new Promise<void>((resolver) => {
      liberarPut = resolver;
    });
    servidor.use(
      listaEstruturaisTroca(),
      ...handlersModelo(estado, escritas),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"1"' },
        }),
      ),
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_TROCA}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_TROCA, 'Estrutura TROCA v1 (rascunho)', [campoDoTemplate(20, 'valor', 1, null)]), {
          headers: { ETag: '"7"' },
        }),
      ),
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, async ({ request }) => {
        putsA.push({ ifMatch: request.headers.get('If-Match') });
        if (putsA.length === 1) {
          // Primeiro PUT: a resposta só chega depois que a tela já mostra B.
          await respostaPut;
        }
        return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: `"${4 + putsA.length}"` },
        });
      }),
    );
    renderizarRota('/modelos/COMPPIX/versoes/3/editar');

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(putsA).toHaveLength(1));

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    await within(regiao).findByText(/1\. valor/);

    await act(async () => {
      liberarPut();
    });
    await waitFor(() => expect(putsA).toHaveLength(1));

    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    await within(regiao).findByText(/1\. id_transacao/);
    expect(within(regiao).queryByText(/1\. valor/)).not.toBeInTheDocument();
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Estrutura PIX v3 (rascunho)');

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(putsA).toHaveLength(2));
    expect(putsA[1]?.ifMatch).toBe('"5"');
  });

  it('escolher o template que já está vinculado só fecha a troca, sem PATCH', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas);

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));

    await waitFor(() => expect(within(regiao).queryByRole('button', { name: 'Cancelar troca' })).not.toBeInTheDocument());
    expect(escritas).toEqual([]);
  });

  it('falhas de vínculo dos dois tipos coexistem: agir no variável não apaga a pendência do estrutural', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, { falhas: [1] });

    const estrutural = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(estrutural).findByText(/1\. id_transacao/);
    await usuario.click(within(estrutural).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(estrutural).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    expect(await within(estrutural).findByText(/escolhido, mas não vinculado/)).toBeInTheDocument();

    const variavel = screen.getByRole('region', { name: 'Template variável' });
    await usuario.click(await within(variavel).findByRole('button', { name: 'Usar Variáveis DOC v1' }));
    await within(variavel).findByText(/1\. motivo_pagamento/);

    expect(within(estrutural).getByText(/escolhido, mas não vinculado/)).toBeInTheDocument();
    expect(escritas.map((escrita) => escrita.corpo)).toEqual([
      { idTemplateEstrutural: ID_ESTRUTURAL_TROCA },
      { idTemplateVariavel: ID_VARIAVEL_DOC },
    ]);
  });

  it('enquanto um PATCH do modelo está em curso, Trocar, Desvincular e Salvar descrição ficam desabilitados', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    let liberar: () => void = () => undefined;
    const espera = new Promise<void>((resolver) => {
      liberar = resolver;
    });
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: ID_VARIAVEL_DOC, etag: 3 }, escritas, { espera });

    const estrutural = await screen.findByRole('region', { name: 'Template estrutural' });
    const variavel = await screen.findByRole('region', { name: 'Template variável' });
    await within(estrutural).findByText(/1\. id_transacao/);
    await within(variavel).findByLabelText('Nome do template');
    await usuario.click(within(estrutural).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(estrutural).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));

    await waitFor(() => expect(within(estrutural).getByRole('button', { name: 'Trocar' })).toBeDisabled());
    expect(within(variavel).getByRole('button', { name: 'Trocar' })).toBeDisabled();
    expect(within(variavel).getByRole('button', { name: 'Desvincular' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Salvar descrição' })).toBeDisabled();

    liberar();
    await within(estrutural).findByText(/1\. valor/);
    await waitFor(() => expect(within(estrutural).getByRole('button', { name: 'Trocar' })).toBeEnabled());
    expect(screen.getByRole('button', { name: 'Salvar descrição' })).toBeEnabled();
  });

  it('pendência não salva no outro bloco sobrevive à troca neste bloco', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: ID_VARIAVEL_DOC, etag: 3 }, escritas);

    const variavel = await screen.findByRole('region', { name: 'Template variável' });
    const nomeVariavel = await within(variavel).findByLabelText('Nome do template');
    await usuario.clear(nomeVariavel);
    await usuario.type(nomeVariavel, 'Nome digitado no variável');

    const estrutural = screen.getByRole('region', { name: 'Template estrutural' });
    await usuario.click(within(estrutural).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(estrutural).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    await waitFor(() => expect(escritas).toHaveLength(1));
    await within(estrutural).findByText(/1\. valor/);

    expect(within(variavel).getByLabelText('Nome do template')).toHaveValue('Nome digitado no variável');
  });

  it('depois de salvar o nome do template, o formulário fica limpo: trocar em seguida não pede confirmação', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    servidor.use(
      http.patch(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_DOC}`, () =>
        HttpResponse.json(templateComCampos(ID_VARIAVEL_DOC, 'Nome salvo', []), { headers: { ETag: '"6"' } }),
      ),
    );
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: ID_VARIAVEL_DOC, etag: 3 }, escritas);

    const variavel = await screen.findByRole('region', { name: 'Template variável' });
    const nome = await within(variavel).findByLabelText('Nome do template');
    await usuario.clear(nome);
    await usuario.type(nome, 'Nome salvo');
    await usuario.click(within(variavel).getByRole('button', { name: 'Salvar nome e descrição' }));
    await waitFor(() => expect(within(variavel).getByLabelText('Nome do template')).toHaveValue('Nome salvo'));

    await usuario.click(within(variavel).getByRole('button', { name: 'Trocar' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await within(variavel).findByRole('button', { name: 'Cancelar troca' })).toBeInTheDocument();
  });
});

// Renderiza o editor com handlers próprios do teste (sem os templates padrão de prepararEditor, que se sobreporiam).
function renderizarComHandlers(estado: EstadoModelo, escritas: Escrita[], handlers: ReturnType<typeof http.get>[], opcoes?: OpcoesModelo) {
  servidor.use(listaEstruturaisTroca(), ...handlersModelo(estado, escritas, opcoes), ...handlers);
  return renderizarRota('/modelos/COMPPIX/versoes/3/editar');
}

interface PixMutavel {
  etag: string;
  foraDoAr: boolean;
  leituras: number;
}

// Template A (PIX) com GET que pode cair e uma escrita (PATCH do nome ou PUT dos campos) que responde 412 na primeira vez.
function handlersPixMutavel(pix: PixMutavel, escritas: (string | null)[], escrita: 'nome' | 'campos') {
  const responder = ({ request }: { request: Request }) => {
    escritas.push(request.headers.get('If-Match'));
    if (escritas.length === 1) {
      pix.etag = '"2"';
      return problema(412, 'Recurso alterado por outra pessoa', 'O template mudou desde a leitura.');
    }
    pix.etag = '"3"';
    return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
      headers: { ETag: pix.etag },
    });
  };
  return [
    http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () => {
      pix.leituras += 1;
      if (pix.foraDoAr) return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
      return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
        headers: { ETag: pix.etag },
      });
    }),
    escrita === 'nome'
      ? http.patch(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, responder)
      : http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, responder),
  ];
}

// Revisão do editor (I1, M1, M5, M6): falha de releitura com dados na tela, pendência já resolvida no servidor,
// escritas concorrentes no mesmo template e texto da desvinculação.
describe('revisão do editor: releitura falha, pendência vigente, escrita concorrente e desvincular', () => {
  // I1: a releitura do modelo falha depois de 412. O texto digitado e o formulário ficam; o erro aparece acima; a nova
  // tentativa usa o ETag novo e salva sem 412.
  it('I1: releitura do modelo falha (503) depois de 412: o texto fica, o erro aparece e a nova tentativa salva com o ETag novo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const estado: EstadoModelo = { estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 };
    prepararEditor(estado, escritas, { conflitos: [1] });

    const campo = await screen.findByLabelText('Descrição do modelo');
    await usuario.clear(campo);
    await usuario.type(campo, 'texto digitado');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));
    expect(await screen.findByText(/alterado por outra pessoa/)).toBeInTheDocument();

    estado.foraDoAr = true;
    const leiturasAntes = estado.leituras ?? 0;
    await usuario.click(screen.getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(estado.leituras ?? 0).toBeGreaterThan(leiturasAntes));
    expect(await screen.findByText('Serviço indisponível', {}, { timeout: 3000 })).toBeInTheDocument();
    expect(screen.getByLabelText('Descrição do modelo')).toHaveValue('texto digitado');

    estado.foraDoAr = false;
    await usuario.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    await waitFor(() => expect(screen.queryByText('Serviço indisponível')).not.toBeInTheDocument());
    expect(screen.getByLabelText('Descrição do modelo')).toHaveValue('texto digitado');

    await usuario.clear(screen.getByLabelText('Descrição do modelo'));
    await usuario.type(screen.getByLabelText('Descrição do modelo'), 'texto novo');
    await usuario.click(screen.getByRole('button', { name: 'Salvar descrição' }));
    await waitFor(() => expect(escritas).toHaveLength(2));
    expect(escritas[1]?.ifMatch).toBe('"4"');
  });

  // I1: a releitura do template (nome) falha depois de 412 no nome. O nome digitado fica; o erro aparece dentro do bloco.
  it('I1: releitura do template falha (503) depois de 412 no nome: o nome digitado fica e a nova tentativa usa o ETag novo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const ifMatchNome: (string | null)[] = [];
    const pix: PixMutavel = { etag: '"1"', foraDoAr: false, leituras: 0 };
    renderizarComHandlers({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, handlersPixMutavel(pix, ifMatchNome, 'nome'));

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    const nome = await within(regiao).findByLabelText('Nome do template');
    await usuario.clear(nome);
    await usuario.type(nome, 'Nome digitado');
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar nome e descrição' }));
    expect(await within(regiao).findByText(/alterado por outra pessoa/)).toBeInTheDocument();

    pix.foraDoAr = true;
    const leiturasAntes = pix.leituras;
    await usuario.click(within(regiao).getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(pix.leituras).toBeGreaterThan(leiturasAntes));
    expect(await within(regiao).findByText('Serviço indisponível', {}, { timeout: 3000 })).toBeInTheDocument();
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Nome digitado');

    pix.foraDoAr = false;
    await usuario.click(within(regiao).getByRole('button', { name: 'Tentar novamente' }));
    await waitFor(() => expect(within(regiao).queryByText('Serviço indisponível')).not.toBeInTheDocument());
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Nome digitado');

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar nome e descrição' }));
    await waitFor(() => expect(ifMatchNome).toHaveLength(2));
    expect(ifMatchNome[1]).toBe('"2"');
  });

  // I1: a releitura do template (campos) falha depois de 412 na lista. A lista alterada fica; o erro aparece dentro do bloco.
  it('I1: releitura do template falha (503) depois de 412 na lista: a lista alterada fica e a nova tentativa usa o ETag novo', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const ifMatchCampos: (string | null)[] = [];
    const pix: PixMutavel = { etag: '"1"', foraDoAr: false, leituras: 0 };
    renderizarComHandlers({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, handlersPixMutavel(pix, ifMatchCampos, 'campos'));

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.type(within(regiao).getByLabelText('Descrição no template'), 'x');
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    expect(await within(regiao).findByText(/alterado por outra pessoa/)).toBeInTheDocument();

    pix.foraDoAr = true;
    const leiturasAntes = pix.leituras;
    await usuario.click(within(regiao).getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(pix.leituras).toBeGreaterThan(leiturasAntes));
    expect(await within(regiao).findByText('Serviço indisponível', {}, { timeout: 3000 })).toBeInTheDocument();
    expect(within(regiao).getByLabelText('Descrição no template')).toHaveValue('x');

    pix.foraDoAr = false;
    await usuario.click(within(regiao).getByRole('button', { name: 'Tentar novamente' }));
    await waitFor(() => expect(within(regiao).queryByText('Serviço indisponível')).not.toBeInTheDocument());
    expect(within(regiao).getByLabelText('Descrição no template')).toHaveValue('x');

    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(ifMatchCampos).toHaveLength(2));
    expect(ifMatchCampos[1]).toBe('"2"');
  });

  // M1: o servidor já tem o template escolhido (o PATCH respondeu 412 com o vínculo aplicado). Depois de Recarregar, o
  // aviso "escolhido, mas não vinculado" some: a pendência deixa de valer quando o vínculo atual é o mesmo alvo.
  it('M1: falha 412 ao trocar, mas o servidor já tem o template escolhido: depois de Recarregar o aviso de pendência some', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, { conflitosAplicados: [1] });

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Trocar' }));
    await usuario.click(await within(regiao).findByRole('button', { name: 'Usar Estrutura TROCA v1 (rascunho)' }));
    expect(await within(regiao).findByText(/alterado por outra pessoa/)).toBeInTheDocument();

    await usuario.click(within(regiao).getByRole('button', { name: 'Recarregar' }));
    await within(regiao).findByText(/1\. valor/);
    expect(within(regiao).queryByText(/escolhido, mas não vinculado/)).not.toBeInTheDocument();
    expect(within(regiao).queryByText(/alterado por outra pessoa/)).not.toBeInTheDocument();
    expect(within(regiao).getByLabelText('Nome do template')).toHaveValue('Estrutura TROCA v1 (rascunho)');
    expect(escritas).toHaveLength(1);
  });

  // M5: o nome e a lista do mesmo template usam o mesmo ETag. Enquanto um salva, o outro fica desabilitado; senão um
  // duplo clique geraria um 412 causado pelo próprio editor.
  it('M5: salvar o nome e salvar a lista do mesmo template não correm juntos: enquanto um está em curso, o outro fica desabilitado', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    const patchs: (string | null)[] = [];
    const puts: (string | null)[] = [];
    let etagTemplate = '"1"';
    let liberar: () => void = () => undefined;
    const espera = new Promise<void>((resolver) => {
      liberar = resolver;
    });
    renderizarComHandlers({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, [
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
        HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Estrutura PIX v3 (rascunho)', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: etagTemplate },
        }),
      ),
      http.patch(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, async ({ request }) => {
        patchs.push(request.headers.get('If-Match'));
        await espera;
        etagTemplate = '"2"';
        return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Nome salvo', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: etagTemplate },
        });
      }),
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, ({ request }) => {
        puts.push(request.headers.get('If-Match'));
        return HttpResponse.json(templateComCampos(ID_ESTRUTURAL_PIX, 'Nome salvo', [campoDoTemplate(1, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"3"' },
        });
      }),
    ]);

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    const nome = await within(regiao).findByLabelText('Nome do template');
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.clear(nome);
    await usuario.type(nome, 'Nome novo');
    await usuario.type(within(regiao).getByLabelText('Descrição no template'), 'x');
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar nome e descrição' }));

    await waitFor(() => expect(within(regiao).getByRole('button', { name: 'Salvar campos' })).toBeDisabled());
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    expect(puts).toEqual([]);

    liberar();
    await waitFor(() => expect(within(regiao).getByRole('button', { name: 'Salvar campos' })).toBeEnabled());
    await usuario.click(within(regiao).getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(puts).toHaveLength(1));
    expect(patchs).toEqual(['"1"']);
    expect(puts).toEqual(['"2"']);
  });

  // M6: repetir a desvinculação com alteração não salva. O texto e o botão falam em desvincular, não em vincular.
  it('M6: repetir a desvinculação com alteração não salva diz que Desvincular descarta, e confirma com "Desvincular mesmo assim"', async () => {
    const usuario = userEvent.setup();
    const escritas: Escrita[] = [];
    prepararEditor({ estrutural: ID_ESTRUTURAL_PIX, variavel: null, etag: 3 }, escritas, { falhas: [1] });

    const regiao = await screen.findByRole('region', { name: 'Template estrutural' });
    await within(regiao).findByText(/1\. id_transacao/);
    await usuario.click(within(regiao).getByRole('button', { name: 'Desvincular' }));
    const primeiroDialogo = await screen.findByRole('dialog');
    await usuario.click(within(primeiroDialogo).getByRole('button', { name: 'Desvincular' }));
    expect(await within(regiao).findByText(/Template não desvinculado/)).toBeInTheDocument();

    await usuario.type(within(regiao).getByLabelText('Descrição no template'), 'x');
    await usuario.click(within(regiao).getByRole('button', { name: 'Repetir desvinculação' }));
    const dialogo = await screen.findByRole('dialog');
    expect(within(dialogo).getByText(/Desvincular descarta/)).toBeInTheDocument();
    await usuario.click(within(dialogo).getByRole('button', { name: 'Desvincular mesmo assim' }));

    await waitFor(() => expect(escritas).toHaveLength(2));
    expect(escritas[1]?.corpo).toEqual({ idTemplateEstrutural: null });
    expect(escritas[1]?.ifMatch).toBe('"3"');
  });
});
