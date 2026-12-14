import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { codigosLivres, consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 5.4: tela "Novo modelo" (requisito "Criar modelo"), com conferência do código e seletores de template.

const COMMAND = '*/api/command';
const QUERY = '*/api/query';
const ID_PIX_V2_ESTRUTURAL = '0190a1b2-0000-7000-8000-000000000031';
const ID_PIX_V2_VARIAVEL = '0190a1b2-0000-7000-8000-000000000022';
const ID_NOVO = '019ab5c0-0000-7000-8000-000000000099';

type Usuario = ReturnType<typeof userEvent.setup>;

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

// Editor do rascunho recém-criado (GET editável), usado depois do sucesso.
function editorCompdoc() {
  return http.get(`${COMMAND}/modelos/COMPDOC/versoes/1`, () =>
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
  );
}

// Resposta da listagem com as versões de um código (formato paginado do contrato).
function listaDeVersoes(itens: { idModelo: string; versao: number; descricao: string; situacao: string }[]) {
  return HttpResponse.json({
    items: itens.map((item) => ({ ...item, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' })),
    pagination: { page: 1, size: 100, totalElements: itens.length, totalPages: 1 },
  });
}

// Pausa curta, maior que a janela de 300 ms da conferência.
function pausa(ms: number) {
  return new Promise((resolver) => setTimeout(resolver, ms));
}

// Digita o código do modelo no campo da tela.
async function digitarCodigo(usuario: Usuario, codigo: string) {
  await usuario.type(await screen.findByLabelText(/Código do modelo/), codigo);
}

// Região de cada seletor (estrutural e variável), com o nome que a tela dá a elas.
function regiaoEstrutural() {
  return screen.findByRole('region', { name: 'Template estrutural' });
}

function regiaoVariavel() {
  return screen.findByRole('region', { name: 'Template variável' });
}

beforeEach(() => {
  // COMPDOC é código livre nestes testes (a fixture da query traz COMPDOC v1; aqui o código é novo).
  servidor.use(codigosLivres('COMPDOC'), ...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('novo modelo (5.4)', () => {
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

  // Cenário "Modelo novo": código livre, descrição, seletores em "definir depois" e editor da versão 1.
  it('criar COMPDOC com descrição abre o editor da versão 1 devolvida pela API', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/modelos`, () => modeloCriado('COMPDOC', 'Comprovante de DOC')),
      // O editor abre em seguida e lê o modelo editável (ETag) da command.
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'compdoc');
    expect(await regiaoEstrutural()).toHaveTextContent('Definir depois');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(await screen.findByRole('heading', { name: 'COMPDOC v1' })).toBeInTheDocument();
  });

  // Cenário "Modelo já existente": a conferência mostra as versões sem enviar nada.
  it('COMPPIX já existe: mostra as versões da maior para a menor, com Clonar, o atalho da lista e Criar modelo desabilitado', async () => {
    const usuario = userEvent.setup();
    let posts = 0;
    servidor.use(
      http.post(`${COMMAND}/modelos`, () => {
        posts += 1;
        return modeloCriado('COMPPIX', 'Comprovante de PIX');
      }),
    );
    renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPPIX');
    const versoes = await screen.findByRole('list', { name: 'Versões de COMPPIX' });
    const itens = within(versoes).getAllByRole('listitem');
    expect(itens).toHaveLength(3);
    expect(itens[0]).toHaveTextContent('v4');
    expect(itens[1]).toHaveTextContent('v3');
    expect(itens[2]).toHaveTextContent('v2');
    expect(within(itens[0] as HTMLElement).getByText('Ativo')).toBeInTheDocument();
    expect(within(versoes).getByRole('button', { name: 'Clonar COMPPIX v2' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ver as versões de COMPPIX na lista' })).toHaveAttribute(
      'href',
      '/modelos?idModelo=COMPPIX',
    );
    expect(screen.queryByRole('region', { name: 'Template estrutural' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar modelo' })).toBeDisabled();
    expect(posts).toBe(0);
  });

  // Cenário "Clonar a partir do código existente": o diálogo de clone abre na própria tela.
  it('COMPPIX já existe: Clonar na v2 abre o diálogo de clone sem sair da tela', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () =>
        HttpResponse.json({
          idModelo: 'COMPPIX',
          versao: 2,
          descricao: 'Comprovante de PIX',
          situacao: 'ATIVO',
          dataHoraCriacao: '2026-11-22T15:00:00-03:00',
          dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
          templateEstrutural: null,
          templateVariavel: null,
        }),
      ),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPPIX');
    await usuario.click(await screen.findByRole('button', { name: 'Clonar COMPPIX v2' }));

    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    expect(await within(dialogo).findByLabelText(/Descrição da nova versão/)).toHaveValue('Comprovante de PIX');
    expect(roteador.state.location.pathname).toBe('/modelos/novo');
  });

  // Cenário "Modelo novo com templates": escolhe um publicado e copia outro; o POST leva os dois ids.
  it('criar COMPDOC com Estrutura PIX v2 e uma cópia de Variáveis PIX v2 envia os dois ids e abre o editor', async () => {
    const usuario = userEvent.setup();
    const copias: Record<string, unknown>[] = [];
    const corpos: Record<string, unknown>[] = [];
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async ({ request }) => {
        copias.push((await request.json()) as Record<string, unknown>);
        return HttpResponse.json(
          { idTemplate: ID_NOVO, nome: 'Variáveis DOC v1', descricao: null, situacao: 'RASCUNHO', campos: [] },
          { status: 201, headers: { ETag: '"1"', Location: `/templates-variaveis/${ID_NOVO}` } },
        );
      }),
      http.post(`${COMMAND}/modelos`, async ({ request }) => {
        corpos.push((await request.json()) as Record<string, unknown>);
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(await within(await regiaoEstrutural()).findByRole('button', { name: 'Usar Estrutura PIX v2' }));
    await usuario.click(await within(await regiaoVariavel()).findByRole('button', { name: 'Copiar Variáveis PIX v2' }));
    const modal = await screen.findByRole('dialog', { name: 'Copiar template variável' });
    await usuario.clear(within(modal).getByRole('textbox', { name: 'Nome do template' }));
    await usuario.type(within(modal).getByRole('textbox', { name: 'Nome do template' }), 'Variáveis DOC v1');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    await waitFor(() => expect(copias).toHaveLength(1));
    expect(copias[0]).toMatchObject({ idTemplateOrigem: ID_PIX_V2_VARIAVEL });

    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(corpos).toEqual([
      {
        idModelo: 'COMPDOC',
        descricao: 'Comprovante de DOC',
        idTemplateEstrutural: ID_PIX_V2_ESTRUTURAL,
        idTemplateVariavel: ID_NOVO,
      },
    ]);
  });

  // Cenário "Código inválido": conversão para maiúsculas, espaço apontado e envio bloqueado.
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

  // Cenário "Modelo criado por outra pessoa no intervalo": a conferência disse livre, a criação responde 409.
  it('Modelo criado por outra pessoa no intervalo: 409 mostra a API e a conferência refeita leva às versões para clonar', async () => {
    const usuario = userEvent.setup();
    let criadoPorOutra = false;
    servidor.use(
      http.get(`${QUERY}/modelos`, ({ request }) => {
        const idModelo = new URL(request.url).searchParams.get('idModelo');
        if (idModelo !== 'COMPDOC') return undefined;
        return criadoPorOutra
          ? listaDeVersoes([{ idModelo: 'COMPDOC', versao: 1, descricao: 'Comprovante de DOC', situacao: 'RASCUNHO' }])
          : listaDeVersoes([]);
      }),
      http.post(`${COMMAND}/modelos`, () => {
        criadoPorOutra = true;
        return problema(
          409,
          'Modelo já existe',
          'Modelo COMPDOC já existe. Para criar outra versão, clone uma existente com POST /modelos/COMPDOC/versoes/{versao}/clones',
        );
      }),
    );
    renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await regiaoEstrutural();
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText(/Modelo COMPDOC já existe/)).toBeInTheDocument();
    const versoes = await screen.findByRole('list', { name: 'Versões de COMPDOC' });
    expect(within(versoes).getByRole('button', { name: 'Clonar COMPDOC v1' })).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Template estrutural' })).not.toBeInTheDocument();
  });

  // Cenário "Conferência indisponível": a criação continua disponível, e o resultado vale o que a command responder.
  it('Conferência indisponível: a tela libera os seletores com um aviso discreto e a criação segue', async () => {
    const usuario = userEvent.setup();
    const corpos: Record<string, unknown>[] = [];
    servidor.use(
      http.get(`${QUERY}/modelos`, ({ request }) => {
        const idModelo = new URL(request.url).searchParams.get('idModelo');
        if (idModelo !== 'COMPDOC') return undefined;
        return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
      }),
      http.post(`${COMMAND}/modelos`, async ({ request }) => {
        corpos.push((await request.json()) as Record<string, unknown>);
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    // A query tem uma nova tentativa antes de desistir, por isso a espera é maior que o padrão.
    expect(await screen.findByText(/Não foi possível conferir o código/, undefined, { timeout: 3000 })).toBeInTheDocument();
    expect(await regiaoEstrutural()).toBeInTheDocument();
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    // Depois da nova tentativa da conferência, a navegação leva mais que o padrão de 1 s.
    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(corpos).toEqual([{ idModelo: 'COMPDOC', descricao: 'Comprovante de DOC' }]);
  });

  // Cenário "Repetir depois de escolher template novo": o template criado pelo seletor não se duplica.
  it('Repetir depois de escolher template novo: 503 e nova tentativa usam a mesma chave e um único template', async () => {
    const usuario = userEvent.setup();
    const criados: Record<string, unknown>[] = [];
    const chaves: (string | null)[] = [];
    const corpos: Record<string, unknown>[] = [];
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/templates-estruturais`, async ({ request }) => {
        criados.push((await request.json()) as Record<string, unknown>);
        return HttpResponse.json(
          { idTemplate: ID_NOVO, nome: 'Estrutura DOC v1', descricao: null, situacao: 'RASCUNHO', campos: [] },
          { status: 201, headers: { ETag: '"1"', Location: `/templates-estruturais/${ID_NOVO}` } },
        );
      }),
      http.post(`${COMMAND}/modelos`, async ({ request }) => {
        chaves.push(request.headers.get('Idempotency-Key'));
        corpos.push((await request.json()) as Record<string, unknown>);
        if (primeira) {
          primeira = false;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(within(await regiaoEstrutural()).getByRole('button', { name: 'Criar novo' }));
    const modal = await screen.findByRole('dialog', { name: 'Criar template estrutural' });
    await usuario.type(within(modal).getByRole('textbox', { name: 'Nome do template' }), 'Estrutura DOC v1');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar template' }));
    await waitFor(() => expect(criados).toHaveLength(1));

    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));
    await usuario.click(await screen.findByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(criados).toHaveLength(1);
    expect(chaves).toHaveLength(2);
    expect(chaves[1]).toBe(chaves[0]);
    expect(corpos[1]).toEqual(corpos[0]);
    expect(corpos[0]).toMatchObject({ idTemplateEstrutural: ID_NOVO });
  });

  // Regra da conferência: um código fora do padrão não consulta a query, e pede o código.
  it('código inválido não consulta a query e pede o código, sem seletores', async () => {
    const usuario = userEvent.setup();
    const consultas: URL[] = [];
    servidor.use(
      http.get(`${QUERY}/modelos`, ({ request }) => {
        consultas.push(new URL(request.url));
        return undefined;
      }),
    );
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'comp pix');
    await pausa(400);

    expect(await screen.findByText(/Digite um código válido/)).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Template estrutural' })).not.toBeInTheDocument();
    expect(consultas.filter((url) => url.searchParams.has('idModelo'))).toHaveLength(0);
  });

  // Regressão: digitar COMPPI e depois X não mostra o resultado de COMPPI para COMPPIX.
  it('digitar COMPPI e depois X não mostra o resultado de COMPPI para COMPPIX', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.get(`${QUERY}/modelos`, async ({ request }) => {
        const idModelo = new URL(request.url).searchParams.get('idModelo');
        if (idModelo === 'COMPPI') {
          return listaDeVersoes([{ idModelo: 'COMPPI', versao: 1, descricao: 'Comprovante PIX antigo', situacao: 'ATIVO' }]);
        }
        if (idModelo === 'COMPPIX') {
          // Resposta lenta: a tela precisa ficar "conferindo" enquanto ela não chega.
          await pausa(400);
          return listaDeVersoes([]);
        }
        return undefined;
      }),
    );
    renderizarRota('/modelos/novo');

    const campo = await screen.findByLabelText(/Código do modelo/);
    await usuario.type(campo, 'COMPPI');
    expect(await screen.findByRole('list', { name: 'Versões de COMPPI' })).toBeInTheDocument();

    await usuario.type(campo, 'X');
    expect(screen.queryByRole('list', { name: 'Versões de COMPPI' })).not.toBeInTheDocument();
    expect(screen.getByLabelText('Conferindo o código')).toBeInTheDocument();

    expect(await screen.findByRole('region', { name: 'Template estrutural' }, { timeout: 2000 })).toBeInTheDocument();
    expect(screen.queryByRole('list', { name: 'Versões de COMPPI' })).not.toBeInTheDocument();
    expect(screen.queryByRole('list', { name: 'Versões de COMPPIX' })).not.toBeInTheDocument();
  });

  // Regra do envio: 422 de idTemplate* aparece no seletor certo, e não no aviso geral.
  it('422 com idTemplateVariavel aparece junto do seletor do variável', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/modelos`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Dados inválidos',
            status: 422,
            errors: [{ parametro: 'idTemplateVariavel', mensagem: 'o template variável informado não existe' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(await within(await regiaoVariavel()).findByRole('button', { name: 'Usar Variáveis DOC v1' }));
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await within(await regiaoVariavel()).findByRole('alert')).toHaveTextContent(
      'o template variável informado não existe',
    );
    expect(roteador.state.location.pathname).toBe('/modelos/novo');
  });

  // Regra da tela: Enter na busca, Criar novo, Copiar e Usar não disparam o POST /modelos.
  it('Enter na busca, Usar, Criar novo e Copiar, com cancelamento, não enviam o modelo', async () => {
    const usuario = userEvent.setup();
    let posts = 0;
    servidor.use(
      http.post(`${COMMAND}/modelos`, () => {
        posts += 1;
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
    );
    renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    const estrutural = within(await regiaoEstrutural());
    await usuario.type(estrutural.getByRole('textbox', { name: 'Buscar por nome' }), 'pix{Enter}');
    await usuario.click(await estrutural.findByRole('button', { name: 'Usar Estrutura PIX v2' }));

    const variavel = within(await regiaoVariavel());
    await usuario.click(variavel.getByRole('button', { name: 'Criar novo' }));
    await usuario.click(within(await screen.findByRole('dialog', { name: 'Criar template variável' })).getByRole('button', { name: 'Cancelar' }));
    await usuario.click(await variavel.findByRole('button', { name: 'Copiar Variáveis PIX v2' }));
    await usuario.click(within(await screen.findByRole('dialog', { name: 'Copiar template variável' })).getByRole('button', { name: 'Cancelar' }));

    await pausa(100);
    expect(posts).toBe(0);
  });

  // Regra da tela: trocar o código preserva as escolhas, e um código existente desabilita Criar modelo.
  it('trocar o código preserva a escolha de template; código existente desabilita Criar modelo', async () => {
    const usuario = userEvent.setup();
    renderizarRota('/modelos/novo');

    const campo = await screen.findByLabelText(/Código do modelo/);
    await usuario.type(campo, 'COMPDOC');
    await usuario.click(await within(await regiaoEstrutural()).findByRole('button', { name: 'Usar Estrutura PIX v2' }));
    expect(within(await regiaoEstrutural()).getByText(/somente leitura/i)).toBeInTheDocument();

    await usuario.clear(campo);
    await usuario.type(campo, 'COMPPIX');
    expect(await screen.findByRole('list', { name: 'Versões de COMPPIX' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar modelo' })).toBeDisabled();

    await usuario.clear(campo);
    await usuario.type(campo, 'COMPDOC');
    expect(await regiaoEstrutural()).toBeInTheDocument();
    expect(within(await regiaoEstrutural()).getByText(/somente leitura/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar modelo' })).toBeEnabled();
  });
});

// Correção: a releitura das consultas depois do 201 não pode segurar a navegação.
describe('releitura depois do envio não atrasa a navegação (5.4)', () => {
  it('Novo modelo: a lista relida mostra COMPDOC v1 com atraso e a navegação acontece sem esperar por ela', async () => {
    const usuario = userEvent.setup();
    let criado = false;
    servidor.use(
      http.get(`${QUERY}/modelos`, async ({ request }) => {
        const idModelo = new URL(request.url).searchParams.get('idModelo');
        if (idModelo !== 'COMPDOC') return undefined;
        if (!criado) return listaDeVersoes([]);
        await pausa(1500);
        return listaDeVersoes([{ idModelo: 'COMPDOC', versao: 1, descricao: 'Comprovante de DOC', situacao: 'RASCUNHO' }]);
      }),
      http.post(`${COMMAND}/modelos`, () => {
        criado = true;
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await regiaoEstrutural();
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(screen.queryByText(/já existe|já tem/)).not.toBeInTheDocument();
  });

  it('Clonar a partir do código existente: as consultas relidas depois do 201 nunca respondem, e o editor da versão nova abre', async () => {
    const usuario = userEvent.setup();
    let clonado = false;
    servidor.use(
      http.get(`${QUERY}/modelos`, ({ request }) => {
        const idModelo = new URL(request.url).searchParams.get('idModelo');
        if (idModelo !== 'COMPPIX' || !clonado) return undefined;
        return new Promise<undefined>(() => undefined);
      }),
      http.get(`${QUERY}/modelos/COMPPIX/versoes/2`, () =>
        HttpResponse.json({
          idModelo: 'COMPPIX',
          versao: 2,
          descricao: 'Comprovante de PIX',
          situacao: 'ATIVO',
          dataHoraCriacao: '2026-11-22T15:00:00-03:00',
          dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
          templateEstrutural: null,
          templateVariavel: null,
        }),
      ),
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, () => {
        clonado = true;
        return HttpResponse.json(
          {
            idModelo: 'COMPPIX',
            versao: 4,
            descricao: 'Comprovante de PIX',
            situacao: 'RASCUNHO',
            idTemplateEstrutural: null,
            idTemplateVariavel: null,
            dataHoraCriacao: '2026-12-13T10:00:00-03:00',
            dataHoraAtualizacao: '2026-12-13T10:00:00-03:00',
          },
          { status: 201, headers: { Location: '/modelos/COMPPIX/versoes/4', ETag: '"1"' } },
        );
      }),
      http.get(`${COMMAND}/modelos/COMPPIX/versoes/4`, () =>
        HttpResponse.json(
          {
            idModelo: 'COMPPIX',
            versao: 4,
            descricao: 'Comprovante de PIX',
            situacao: 'RASCUNHO',
            idTemplateEstrutural: null,
            idTemplateVariavel: null,
            dataHoraCriacao: '2026-12-13T10:00:00-03:00',
            dataHoraAtualizacao: '2026-12-13T10:00:00-03:00',
          },
          { headers: { ETag: '"1"' } },
        ),
      ),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPPIX');
    await usuario.click(await screen.findByRole('button', { name: 'Clonar COMPPIX v2' }));
    const dialogo = await screen.findByRole('dialog', { name: 'Clonar modelo' });
    await usuario.click(await within(dialogo).findByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
  });
});

// Revisão M2: o título do 409 vem da API. Chave em processamento não é "código já existe".
describe('409 de chave em processamento (revisão M2)', () => {
  it('mostra o título e o detalhe da API, mantém Criar modelo habilitado e repetir usa a mesma chave', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/modelos`, ({ request }) => {
        chaves.push(request.headers.get('Idempotency-Key'));
        if (primeira) {
          primeira = false;
          return problema(409, 'Requisição em processamento', 'Outra requisição com a mesma Idempotency-Key está em processamento.');
        }
        return modeloCriado('COMPDOC', 'Comprovante de DOC');
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await digitarCodigo(usuario, 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Outra requisição com a mesma Idempotency-Key está em processamento.')).toBeInTheDocument();
    expect(screen.getByText('Requisição em processamento')).toBeInTheDocument();
    expect(screen.queryByText('Modelo já existe')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar modelo' })).toBeEnabled();

    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));
    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(chaves).toHaveLength(2);
    expect(chaves[1]).toBe(chaves[0]);
  });
});
