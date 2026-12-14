import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { codigosLivres, consultasPadrao, problema } from '../../teste/consultas.ts';
import { renderizarRota } from '../../teste/renderizar.tsx';

// Tarefa 4.5: tratamento transversal dos erros dos contratos nos fluxos de escrita.

const COMMAND = '*/api/command';
const QUERY = '*/api/query';

function modeloCriado(idModelo: string, versao: number, descricao: string) {
  return HttpResponse.json(
    {
      idModelo,
      versao,
      descricao,
      situacao: 'RASCUNHO',
      idTemplateEstrutural: null,
      idTemplateVariavel: null,
      dataHoraCriacao: '2026-12-01T10:00:00-03:00',
      dataHoraAtualizacao: '2026-12-01T10:00:00-03:00',
    },
    { status: 201, headers: { Location: `/modelos/${idModelo}/versoes/${versao}`, ETag: '"1"' } },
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

// Servidor "com memória" para a criação: cada Idempotency-Key gera no máximo um recurso.
// A primeira chamada responde 503 sem criar nada; as seguintes criam (ou repetem o recurso da chave).
function criacaoComFalhaInicial(chaves: (string | null)[], recursos: Map<string, string>) {
  let primeira = true;
  return http.post(`${COMMAND}/modelos`, async ({ request }) => {
    const chave = request.headers.get('Idempotency-Key');
    chaves.push(chave);
    if (primeira) {
      primeira = false;
      return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
    }
    const corpo = (await request.json()) as { idModelo: string; descricao: string };
    if (chave !== null && !recursos.has(chave)) recursos.set(chave, corpo.idModelo);
    return modeloCriado(corpo.idModelo, 1, corpo.descricao);
  });
}

beforeEach(() => {
  // COMPDOC é código livre nestes testes (a fixture da query traz COMPDOC v1, que faria a tela pedir outro código).
  servidor.use(codigosLivres('COMPDOC'), ...consultasPadrao());
});

afterEach(() => {
  servidor.resetHandlers();
});

describe('tratamento dos erros nos fluxos de escrita (4.5)', () => {
  it('Command fora do ar: criar modelo com 503 mostra "Serviço indisponível", o tempo de espera e o botão Tentar novamente', async () => {
    const usuario = userEvent.setup();
    servidor.use(http.post(`${COMMAND}/modelos`, () => problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' })));
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Serviço indisponível')).toBeInTheDocument();
    expect(screen.getByText('Tente novamente em 5 s.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
    // O texto digitado continua no formulário.
    expect(screen.getByLabelText(/Código do modelo/)).toHaveValue('COMPDOC');
  });

  it('Repetir depois de indisponibilidade: 503 e depois 201 com a MESMA chave; um único modelo criado', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    const recursos = new Map<string, string>();
    servidor.use(criacaoComFalhaInicial(chaves, recursos), editorCompdoc());
    const { roteador } = renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));
    await usuario.click(await screen.findByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(chaves).toHaveLength(2);
    expect(chaves[0]).toBeTruthy();
    expect(chaves[1]).toBe(chaves[0]);
    expect([...recursos.values()]).toEqual(['COMPDOC']);
    expect(recursos.size).toBe(1);
  });

  // Gateway/proxy com a command parada: 502 sem Problem Details (text/plain, corpo vazio).
  it('Command parada (502 sem corpo): mostra "Serviço indisponível" e Tentar novamente reenvia com a MESMA Idempotency-Key', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    const recursos = new Map<string, string>();
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/modelos`, async ({ request }) => {
        const chave = request.headers.get('Idempotency-Key');
        chaves.push(chave);
        if (primeira) {
          primeira = false;
          return new HttpResponse('', { status: 502, headers: { 'Content-Type': 'text/plain' } });
        }
        const corpo = (await request.json()) as { idModelo: string; descricao: string };
        if (chave !== null && !recursos.has(chave)) recursos.set(chave, corpo.idModelo);
        return modeloCriado(corpo.idModelo, 1, corpo.descricao);
      }),
      editorCompdoc(),
    );
    const { roteador } = renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Serviço indisponível')).toBeInTheDocument();
    expect(screen.queryByText('Erro inesperado')).not.toBeInTheDocument();
    await usuario.click(screen.getByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPDOC/versoes/1/editar'));
    expect(chaves).toHaveLength(2);
    expect(chaves[0]).toBeTruthy();
    expect(chaves[1]).toBe(chaves[0]);
    expect(recursos.size).toBe(1);
  });

  it('mudar a descrição depois do 503 e enviar usa uma Idempotency-Key nova', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    const recursos = new Map<string, string>();
    servidor.use(criacaoComFalhaInicial(chaves, recursos), editorCompdoc());
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));
    await screen.findByRole('button', { name: 'Tentar novamente' });
    await usuario.type(screen.getByLabelText(/Descrição/), ' v2');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    await waitFor(() => expect(chaves).toHaveLength(2));
    expect(chaves[1]).not.toBe(chaves[0]);
  });

  it('500 mostra mensagem genérica, sem o detalhe técnico da API', async () => {
    const usuario = userEvent.setup();
    servidor.use(http.post(`${COMMAND}/modelos`, () => problema(500, 'Erro interno', 'NullPointerException em ModeloService')));
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Erro inesperado')).toBeInTheDocument();
    expect(screen.queryByText(/NullPointerException/)).not.toBeInTheDocument();
  });

  it('404 mostra "Não encontrado" com link de volta à lista', async () => {
    const usuario = userEvent.setup();
    servidor.use(http.post(`${COMMAND}/modelos`, () => problema(404, 'Recurso não encontrado', 'Não existe o modelo COMPDOC.')));
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Não encontrado')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Voltar para a lista' })).toHaveAttribute('href', '/modelos');
  });

  it('falha de rede mostra "Sem conexão com o serviço"', async () => {
    const usuario = userEvent.setup();
    servidor.use(http.post(`${COMMAND}/modelos`, () => HttpResponse.error()));
    renderizarRota('/modelos/novo');

    await usuario.type(await screen.findByLabelText(/Código do modelo/), 'COMPDOC');
    await usuario.type(screen.getByLabelText(/Descrição/), 'Comprovante de DOC');
    await usuario.click(screen.getByRole('button', { name: 'Criar modelo' }));

    expect(await screen.findByText('Sem conexão com o serviço')).toBeInTheDocument();
  });
});

describe('clone com 503 (4.5 + 4.4)', () => {
  function instalarCloneComFalhaInicial(chaves: (string | null)[], recursos: Map<string, string>) {
    let primeira = true;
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
      http.post(`${COMMAND}/modelos/COMPPIX/versoes/2/clones`, ({ request }) => {
        const chave = request.headers.get('Idempotency-Key');
        chaves.push(chave);
        if (primeira) {
          primeira = false;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        if (chave !== null && !recursos.has(chave)) recursos.set(chave, 'COMPPIX/4');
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
  }

  it('Repetir depois de indisponibilidade: clone 503 e depois 201 com a MESMA chave; um único clone', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    const recursos = new Map<string, string>();
    instalarCloneComFalhaInicial(chaves, recursos);
    const { roteador } = renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    await usuario.click(await within(dialogo).findByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(roteador.state.location.pathname).toBe('/modelos/COMPPIX/versoes/4/editar'));
    expect(chaves).toHaveLength(2);
    expect(chaves[1]).toBe(chaves[0]);
    expect(recursos.size).toBe(1);
  });

  it('mudar a descrição depois do 503 e enviar o clone usa uma Idempotency-Key nova', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    const recursos = new Map<string, string>();
    instalarCloneComFalhaInicial(chaves, recursos);
    renderizarRota('/modelos/COMPPIX/versoes/2');

    await usuario.click(await screen.findByRole('button', { name: 'Clonar' }));
    const dialogo = await screen.findByRole('dialog');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));
    await within(dialogo).findByRole('button', { name: 'Tentar novamente' });
    await usuario.type(within(dialogo).getByLabelText(/Descrição da nova versão/), ' com QR');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Criar clone' }));

    await waitFor(() => expect(chaves).toHaveLength(2));
    expect(chaves[1]).not.toBe(chaves[0]);
  });
});
