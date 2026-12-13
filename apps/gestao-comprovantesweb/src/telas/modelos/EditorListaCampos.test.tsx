import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.3: editor da lista de campos do template (estado local, salvo num único PUT com If-Match).

const COMMAND = '*/api/command';
const QUERY = '*/api/query';
const ID_ESTRUTURAL_PIX = '0190a1b2-0000-7000-8000-000000000012';
const ID_VARIAVEL_PIX = '0190a1b2-0000-7000-8000-000000000021';
const ROTA_EDITOR = '/modelos/COMPPIX/versoes/3/editar';

const ID_TRANSACAO = 1;
const ID_CHAVE_PIX = 13;

function modeloEditavel() {
  return {
    idModelo: 'COMPPIX',
    versao: 3,
    descricao: 'Comprovante de PIX (rascunho v3)',
    situacao: 'RASCUNHO',
    idTemplateEstrutural: ID_ESTRUTURAL_PIX,
    idTemplateVariavel: ID_VARIAVEL_PIX,
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
  };
}

// Campo como a command devolve no template estrutural (com nome, tipo e posição de indexador).
function campoEstrutural(idCampo: number, nomeCampo: string, ordem: number, posicaoIndexador: number | null, aceitaNuloVazio = false) {
  return {
    idCampo,
    nomeCampo,
    tipoDado: 'TEXTO',
    ordem,
    aceitaNuloVazio,
    posicaoIndexador,
    descricaoCampoTemplate: null,
    descricaoBase: null,
    descricaoEfetiva: null,
  };
}

function templateEstrutural(campos: ReturnType<typeof campoEstrutural>[], situacao = 'RASCUNHO') {
  return {
    idTemplate: ID_ESTRUTURAL_PIX,
    nome: 'Estrutura PIX v3 (rascunho)',
    descricao: null,
    situacao,
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
    campos,
  };
}

function templateVariavelPublicado() {
  return {
    idTemplate: ID_VARIAVEL_PIX,
    nome: 'Variáveis PIX v1',
    descricao: null,
    situacao: 'PUBLICADO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    campos: [],
  };
}

// Handlers da command para o editor: modelo, template estrutural (GET e PUT de campos) e variável publicado.
// Os PUT são registrados em `puts` (corpo e If-Match) e respondem com a lista gravada e um ETag novo.
function instalarCommand(campos: ReturnType<typeof campoEstrutural>[], puts: { corpo: unknown; ifMatch: string | null }[], etagInicial = '"1"') {
  servidor.use(
    http.get(`${COMMAND}/modelos/COMPPIX/versoes/3`, () =>
      HttpResponse.json(modeloEditavel(), { headers: { ETag: '"3"' } }),
    ),
    http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
      HttpResponse.json(templateEstrutural(campos), { headers: { ETag: etagInicial } }),
    ),
    http.get(`${COMMAND}/templates-variaveis/${ID_VARIAVEL_PIX}`, () =>
      HttpResponse.json(templateVariavelPublicado(), { headers: { ETag: '"1"' } }),
    ),
    http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, async ({ request }) => {
      const corpo = (await request.json()) as { campos: { idCampo: number; ordem: number; posicaoIndexador?: number }[] };
      puts.push({ corpo, ifMatch: request.headers.get('If-Match') });
      const gravados = corpo.campos.map((item) =>
        campoEstrutural(
          item.idCampo,
          item.idCampo === ID_TRANSACAO ? 'id_transacao' : item.idCampo === ID_CHAVE_PIX ? 'chave_pix_recebedor' : `campo_${item.idCampo}`,
          item.ordem,
          item.posicaoIndexador ?? null,
        ),
      );
      return HttpResponse.json(templateEstrutural(gravados), { headers: { ETag: `"${puts.length + 1}"` } });
    }),
  );
}

// Campos "usado por" vêm da query (detalhe do template estrutural).
function usadoPor(modelos: { idModelo: string; versao: number; situacao: string }[]) {
  return http.get(`${QUERY}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () =>
    HttpResponse.json({
      idTemplate: ID_ESTRUTURAL_PIX,
      nome: 'Estrutura PIX v3 (rascunho)',
      descricao: null,
      situacao: 'RASCUNHO',
      dataHoraCriacao: '2026-11-23T09:00:00-03:00',
      dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
      campos: [],
      modelosQueUsam: modelos,
      modelosQueUsamTruncado: false,
    }),
  );
}

// Adiciona um campo pela busca do editor.
async function adicionarPelaBusca(usuario: ReturnType<typeof userEvent.setup>, termo: string, nome: string) {
  const busca = await screen.findByLabelText('Buscar campo por nome');
  await usuario.clear(busca);
  await usuario.type(busca, termo);
  await usuario.click(await screen.findByRole('button', { name: `Adicionar ${nome}` }));
}

function linha(indice: number): HTMLElement {
  const item = linhas()[indice];
  if (!item) throw new Error(`Linha ${indice} ausente`);
  return item;
}

function linhas() {
  return within(screen.getByRole('list', { name: 'Lista de campos do template' })).getAllByRole('listitem');
}

beforeEach(() => {
  servidor.use(...consultasPadrao(), usadoPor([{ idModelo: 'COMPPIX', versao: 3, situacao: 'RASCUNHO' }]));
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('editor da lista de campos (4.3)', () => {
  it('Montar o template estrutural: busca, indexador 1, reordenar e salvar envia a lista final com If-Match, depois usa o ETag novo', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([], puts);
    renderizarRota(ROTA_EDITOR);

    await adicionarPelaBusca(usuario, 'id_transacao', 'id_transacao');
    await adicionarPelaBusca(usuario, 'chave_pix', 'chave_pix_recebedor');

    await usuario.selectOptions(within(linha(0)).getByLabelText('Indexador'), '1');
    await usuario.click(screen.getByRole('button', { name: 'Subir chave_pix_recebedor' }));
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(puts).toHaveLength(1));

    expect(puts[0]).toEqual({
      ifMatch: '"1"',
      corpo: {
        campos: [
          { idCampo: ID_CHAVE_PIX, ordem: 1, aceitaNuloVazio: false, descricaoCampoTemplate: null },
          { idCampo: ID_TRANSACAO, ordem: 2, aceitaNuloVazio: false, descricaoCampoTemplate: null, posicaoIndexador: 1 },
        ],
      },
    });

    // Depois do 200, o próximo salvamento usa o ETag devolvido (o "2" do primeiro PUT).
    await usuario.click(within(linha(0)).getByLabelText('Aceita nulo ou vazio'));
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));
    await waitFor(() => expect(puts).toHaveLength(2));
    expect(puts[1]?.ifMatch).toBe('"2"');
  });

  it('Indexador que aceita nulo: a linha mostra o erro e nenhum PUT é enviado', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([], puts);
    renderizarRota(ROTA_EDITOR);

    await adicionarPelaBusca(usuario, 'id_transacao', 'id_transacao');
    await usuario.selectOptions(within(linha(0)).getByLabelText('Indexador'), '1');
    await usuario.click(within(linha(0)).getByLabelText('Aceita nulo ou vazio'));
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));

    expect(await within(linha(0)).findByText('Campo indexador não pode aceitar nulo ou vazio.')).toBeInTheDocument();
    expect(puts).toHaveLength(0);
  });

  it('Campo repetido: a segunda linha mostra o erro e nenhum PUT é enviado', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([], puts);
    renderizarRota(ROTA_EDITOR);

    await adicionarPelaBusca(usuario, 'chave_pix', 'chave_pix_recebedor');
    await adicionarPelaBusca(usuario, 'chave_pix', 'chave_pix_recebedor');
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));

    expect(await within(linha(1)).findByText('Este campo já está na lista.')).toBeInTheDocument();
    expect(within(linha(0)).queryByText('Este campo já está na lista.')).not.toBeInTheDocument();
    expect(puts).toHaveLength(0);
  });

  it('mais de 200 itens: mensagem geral e nenhum PUT é enviado', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    const muitos = Array.from({ length: 201 }, (_, i) => campoEstrutural(1000 + i, `campo_${i}`, i + 1, null));
    instalarCommand(muitos, puts);
    renderizarRota(ROTA_EDITOR);

    await screen.findByRole('list', { name: 'Lista de campos do template' });
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));

    expect(await screen.findByText('A lista pode ter no máximo 200 campos.')).toBeInTheDocument();
    expect(puts).toHaveLength(0);
  });

  it('Criar campo dentro do editor: a linha editada fica intacta e o campo novo entra na lista', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([], puts);
    servidor.use(
      http.post(`${COMMAND}/campos`, () =>
        HttpResponse.json(
          {
            idCampo: 77,
            nomeCampo: 'codigo_autenticacao',
            tipoDado: 'TEXTO',
            descricaoBase: null,
            dataHoraCriacao: '2026-11-23T10:00:00-03:00',
            dataHoraAtualizacao: '2026-11-23T10:00:00-03:00',
          },
          { status: 201 },
        ),
      ),
    );
    renderizarRota(ROTA_EDITOR);

    await adicionarPelaBusca(usuario, 'id_transacao', 'id_transacao');
    await usuario.click(within(linha(0)).getByLabelText('Aceita nulo ou vazio'));
    await usuario.click(await screen.findByRole('button', { name: 'Criar campo novo' }));

    const formulario = await screen.findByRole('dialog');
    await usuario.type(within(formulario).getByLabelText(/Nome do campo/), 'codigo_autenticacao');
    await usuario.click(within(formulario).getByRole('button', { name: 'Criar campo' }));

    await waitFor(() => expect(linhas()).toHaveLength(2));
    expect(within(linha(0)).getByText(/id_transacao/)).toBeInTheDocument();
    expect(within(linha(0)).getByLabelText('Aceita nulo ou vazio')).toBeChecked();
    expect(within(linha(1)).getByText(/codigo_autenticacao/)).toBeInTheDocument();
    expect(puts).toHaveLength(0);
  });

  it('Template usado por outro modelo: o alerta lista o outro modelo antes de salvar', async () => {
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1)], puts);
    servidor.use(
      usadoPor([
        { idModelo: 'COMPPIX', versao: 3, situacao: 'RASCUNHO' },
        { idModelo: 'COMPBOL', versao: 1, situacao: 'ATIVO' },
      ]),
    );
    renderizarRota(ROTA_EDITOR);

    expect(await screen.findByText('Alterar este template afeta também: COMPBOL v1.')).toBeInTheDocument();
  });

  it('422 em campos[1].idCampo: o erro aparece na segunda linha', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand(
      [campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1), campoEstrutural(ID_CHAVE_PIX, 'chave_pix_recebedor', 2, null, true)],
      puts,
    );
    servidor.use(
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Campo inexistente',
            status: 422,
            errors: [{ parametro: 'campos[1].idCampo', mensagem: 'Campo 13 não existe mais.' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderizarRota(ROTA_EDITOR);

    const descricao = await within(await waitForLinha(1)).findByLabelText('Descrição no template');
    await usuario.type(descricao, 'Nova descrição');
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));

    expect(await within(linha(1)).findByText('Campo 13 não existe mais.')).toBeInTheDocument();
    expect(within(linha(0)).queryByText('Campo 13 não existe mais.')).not.toBeInTheDocument();
  });

  // Regressão (I3): erro de campo que não tem linha visível (ex.: ordem) não pode sumir; vai para o aviso geral.
  it('422 em campos[2].ordem (sem campo visível) aparece no aviso geral do formulário', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1)], puts);
    servidor.use(
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Dados inválidos',
            status: 422,
            errors: [{ parametro: 'campos[2].ordem', mensagem: 'Ordem duplicada.' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    renderizarRota(ROTA_EDITOR);

    await usuario.click(await screen.findByRole('button', { name: 'Salvar campos' }));

    expect(await screen.findByText(/Linha 3, ordem: Ordem duplicada\./)).toBeInTheDocument();
  });

  // Regressão (M1): o formulário de campo novo não guarda o texto de uma abertura anterior.
  it('depois de criar um campo, reabrir "Criar campo novo" mostra o formulário vazio', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([], puts);
    servidor.use(
      http.post(`${COMMAND}/campos`, () =>
        HttpResponse.json(
          {
            idCampo: 77,
            nomeCampo: 'codigo_autenticacao',
            tipoDado: 'TEXTO',
            descricaoBase: null,
            dataHoraCriacao: '2026-11-23T10:00:00-03:00',
            dataHoraAtualizacao: '2026-11-23T10:00:00-03:00',
          },
          { status: 201 },
        ),
      ),
    );
    renderizarRota(ROTA_EDITOR);

    await usuario.click(await screen.findByRole('button', { name: 'Criar campo novo' }));
    const primeiro = await screen.findByRole('dialog');
    await usuario.type(within(primeiro).getByLabelText(/Nome do campo/), 'codigo_autenticacao');
    await usuario.click(within(primeiro).getByRole('button', { name: 'Criar campo' }));
    await waitFor(() => expect(linhas()).toHaveLength(1));

    await usuario.click(screen.getByRole('button', { name: 'Criar campo novo' }));
    const reaberto = await screen.findByRole('dialog');
    expect(within(reaberto).getByLabelText(/Nome do campo/)).toHaveValue('');
  });

  // Regressão (M2): o aviso de falha de salvamento oferece "Tentar novamente", que reenvia a lista.
  it('503 ao salvar a lista oferece Tentar novamente, que reenvia o PUT', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    let tentativas = 0;
    instalarCommand([campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1)], puts);
    servidor.use(
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, () => {
        tentativas += 1;
        if (tentativas === 1) return problema(503, 'Serviço indisponível');
        return HttpResponse.json(templateEstrutural([campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1)]), {
          headers: { ETag: '"2"' },
        });
      }),
    );
    renderizarRota(ROTA_EDITOR);

    await usuario.click(await screen.findByRole('button', { name: 'Salvar campos' }));
    await usuario.click(await screen.findByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(tentativas).toBe(2));
  });

  it('sair com alterações não salvas pede confirmação antes de navegar', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    instalarCommand([campoEstrutural(ID_TRANSACAO, 'id_transacao', 1, 1), campoEstrutural(ID_CHAVE_PIX, 'chave_pix_recebedor', 2, null)], puts);
    const { roteador } = renderizarRota(ROTA_EDITOR);

    await usuario.type(within(await waitForLinha(1)).getByLabelText('Descrição no template'), 'x');
    await usuario.click(screen.getByRole('link', { name: 'Ver detalhe' }));

    const confirmacao = await screen.findByRole('dialog');
    expect(within(confirmacao).getByText(/Há alterações não salvas/)).toBeInTheDocument();
    expect(roteador.state.location.pathname).toBe(ROTA_EDITOR);

    await usuario.click(within(confirmacao).getByRole('button', { name: 'Sair sem salvar' }));
    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/3'));
    expect(puts).toHaveLength(0);
  });

  it('Edição concorrente: 412 ao salvar a lista mostra "alterado por outra pessoa", Recarregar refaz o GET e as linhas digitadas continuam', async () => {
    const usuario = userEvent.setup();
    const puts: { corpo: unknown; ifMatch: string | null }[] = [];
    let lidosDoTemplate = 0;
    instalarCommand([], puts);
    servidor.use(
      http.get(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}`, () => {
        lidosDoTemplate += 1;
        return HttpResponse.json(templateEstrutural([]), { headers: { ETag: '"1"' } });
      }),
      http.put(`${COMMAND}/templates-estruturais/${ID_ESTRUTURAL_PIX}/campos`, () =>
        problema(412, 'Recurso alterado por outra pessoa', 'O template mudou desde a leitura.'),
      ),
    );
    renderizarRota(ROTA_EDITOR);

    await adicionarPelaBusca(usuario, 'id_transacao', 'id_transacao');
    await usuario.selectOptions(within(linha(0)).getByLabelText('Indexador'), '1');
    const leituras = lidosDoTemplate;
    await usuario.click(screen.getByRole('button', { name: 'Salvar campos' }));

    expect(await screen.findByText('Alterado por outra pessoa')).toBeInTheDocument();
    expect(linha(0)).toHaveTextContent('id_transacao');

    await usuario.click(screen.getByRole('button', { name: 'Recarregar' }));
    await waitFor(() => expect(lidosDoTemplate).toBeGreaterThan(leituras));
    expect(linha(0)).toHaveTextContent('id_transacao');
    expect(within(linha(0)).getByLabelText('Indexador')).toHaveValue('1');
  });
});

// Espera a linha de índice informado (0 = primeira) aparecer na lista do editor.
async function waitForLinha(indice: number): Promise<HTMLElement> {
  await screen.findByRole('list', { name: 'Lista de campos do template' });
  await waitFor(() => expect(linhas().length).toBeGreaterThan(indice));
  return linha(indice);
}
