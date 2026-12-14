import { useState, type FormEvent } from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { Providers } from '../../providers.tsx';
import { servidor } from '../../teste/setup.ts';
import { problema } from '../../teste/consultas.ts';
import { ModalTemplate, type OrigemCopia } from './ModalTemplate.tsx';

// Tarefa 4.3: ModalTemplate com origem opcional (copiar), guarda contra duplo clique e isolamento do <form> externo.

const COMMAND = '*/api/command';
const ID_ORIGEM = '0190a1b2-0000-7000-8000-000000000022';
const ID_NOVO = '019ab5c0-0000-7000-8000-000000000099';

const origemPadrao = { idTemplate: ID_ORIGEM, nome: 'Variáveis PIX v2', descricao: 'Campos opcionais do PIX' };

// Resposta de sucesso do POST de template (201), no formato da command.
function respostaCriado(nome: string, descricao: string | null) {
  return HttpResponse.json(
    { idTemplate: ID_NOVO, nome, descricao, situacao: 'RASCUNHO', campos: [] },
    { status: 201, headers: { ETag: '"1"', Location: `/templates-variaveis/${ID_NOVO}` } },
  );
}

// Pausa curta para que um duplo clique chegue antes da resposta.
function pausa(ms: number) {
  return new Promise((resolver) => setTimeout(resolver, ms));
}

interface PropriedadesHospedeiro {
  origem?: OrigemCopia;
  aoCriado: (idTemplate: string, nome: string) => void;
  aoEnviarExterno: (evento: FormEvent<HTMLFormElement>) => void;
}

// Abre o modal dentro de um <form> externo, como as telas do editor e do clone fazem.
function Hospedeiro({ origem, aoCriado, aoEnviarExterno }: PropriedadesHospedeiro) {
  const [aberto, definirAberto] = useState(false);
  return (
    <form onSubmit={aoEnviarExterno}>
      <button type="button" onClick={() => definirAberto(true)}>
        Abrir modal
      </button>
      {aberto && (
        <ModalTemplate
          tipo="variavel"
          origem={origem}
          aoFechar={() => definirAberto(false)}
          aoCriado={aoCriado}
        />
      )}
    </form>
  );
}

function renderizar(props: Partial<PropriedadesHospedeiro> = {}) {
  const aoEnviarExterno = props.aoEnviarExterno ?? vi.fn();
  const aoCriado = props.aoCriado ?? vi.fn();
  render(
    <Providers>
      <Hospedeiro origem={props.origem} aoCriado={aoCriado} aoEnviarExterno={aoEnviarExterno} />
    </Providers>,
  );
  return { aoEnviarExterno, aoCriado };
}

describe('ModalTemplate sem origem (comportamento atual)', () => {
  it('criar vazio: título, botão e corpo sem idTemplateOrigem', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async ({ request }) => {
        corpos.push(await request.json());
        return respostaCriado('Variáveis DOC v1', null);
      }),
    );
    const { aoCriado } = renderizar();

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    expect(within(modal).getByText('Criar template variável')).toBeInTheDocument();
    expect(within(modal).getByRole('textbox', { name: 'Nome do template' })).toHaveValue('');

    await usuario.type(within(modal).getByRole('textbox', { name: 'Nome do template' }), 'Variáveis DOC v1');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar template' }));

    await waitFor(() => expect(aoCriado).toHaveBeenCalledWith(ID_NOVO, 'Variáveis DOC v1'));
    expect(corpos).toEqual([{ nome: 'Variáveis DOC v1', descricao: null }]);
  });
});

describe('ModalTemplate com origem (copiar)', () => {
  it('sugere nome "(cópia)" e a descrição da origem, com título e botão de cópia', async () => {
    const usuario = userEvent.setup();
    renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');

    expect(within(modal).getByText('Copiar template variável')).toBeInTheDocument();
    expect(within(modal).getByRole('textbox', { name: 'Nome do template' })).toHaveValue('Variáveis PIX v2 (cópia)');
    expect(within(modal).getByRole('textbox', { name: 'Descrição do template' })).toHaveValue('Campos opcionais do PIX');
    expect(within(modal).getByRole('button', { name: 'Criar cópia' })).toBeInTheDocument();
  });

  it('nome sugerido tem no máximo 100 caracteres e trunca a origem, não o sufixo', async () => {
    const usuario = userEvent.setup();
    const nomeLongo = 'A'.repeat(100);
    renderizar({ origem: { idTemplate: ID_ORIGEM, nome: nomeLongo, descricao: null } });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    const nome = within(modal).getByRole('textbox', { name: 'Nome do template' }) as HTMLInputElement;

    expect(nome.value).toHaveLength(100);
    expect(nome.value.endsWith(' (cópia)')).toBe(true);
    expect(nome.value.startsWith('AAAA')).toBe(true);
  });

  it('copiar envia idTemplateOrigem, nome e descrição, e devolve o template criado', async () => {
    const usuario = userEvent.setup();
    const corpos: unknown[] = [];
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async ({ request }) => {
        corpos.push(await request.json());
        return respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX');
      }),
    );
    const { aoCriado } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));

    await waitFor(() => expect(aoCriado).toHaveBeenCalledWith(ID_NOVO, 'Variáveis PIX v2 (cópia)'));
    expect(corpos).toEqual([
      { nome: 'Variáveis PIX v2 (cópia)', descricao: 'Campos opcionais do PIX', idTemplateOrigem: ID_ORIGEM },
    ]);
  });

  it('422 em idTemplateOrigem aparece no modal com mensagem legível e nada é criado', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Dados inválidos',
            status: 422,
            errors: [{ parametro: 'idTemplateOrigem', mensagem: 'Template de origem não encontrado.' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const { aoCriado } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));

    expect(
      await within(modal).findByText(/o template que você copiou não existe mais ou não é do tipo variável/i),
    ).toBeInTheDocument();
    expect(aoCriado).not.toHaveBeenCalled();
  });

  it('duplo clique em "Criar cópia" envia uma única requisição', async () => {
    const usuario = userEvent.setup();
    let chamadas = 0;
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async () => {
        chamadas += 1;
        await pausa(50);
        return respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX');
      }),
    );
    const { aoCriado } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    // Duas submissões no mesmo tick: a segunda chega antes de o botão ficar desabilitado (o duplo clique real).
    const formulario = modal.querySelector('form');
    if (formulario === null) throw new Error('formulário do modal não encontrado');
    fireEvent.submit(formulario);
    fireEvent.submit(formulario);

    await waitFor(() => expect(aoCriado).toHaveBeenCalledTimes(1));
    await pausa(100);
    expect(chamadas).toBe(1);
  });

  it('submit do modal não borbulha para o <form> externo', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, () =>
        respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX'),
      ),
    );
    const { aoEnviarExterno } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(aoEnviarExterno).not.toHaveBeenCalled();
  });
});

// Revisão M3: com a criação em andamento o modal não fecha (Cancelar desabilitado, X e Esc sem efeito);
// depois de erro, fechar volta a funcionar. Revisão (cobertura): chave da repetição e da reabertura.
describe('ModalTemplate: criação pendente, fechar e chave (revisão)', () => {
  it('com a criação em andamento, Esc e X não fecham e Cancelar fica desabilitado; o template criado chega ao pai', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async () => {
        await pausa(300);
        return respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX');
      }),
    );
    const { aoCriado } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    await waitFor(() => expect(within(modal).getByRole('button', { name: 'Cancelar' })).toBeDisabled());

    await usuario.keyboard('{Escape}');
    await usuario.click(within(modal).getByRole('button', { name: 'Fechar' }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    await waitFor(() => expect(aoCriado).toHaveBeenCalledWith(ID_NOVO, 'Variáveis PIX v2 (cópia)'));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('depois de erro, Cancelar e Esc voltam a fechar o modal sem criar nada', async () => {
    const usuario = userEvent.setup();
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, async () => {
        await pausa(200);
        return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
      }),
    );
    const { aoCriado } = renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    expect(await within(modal).findByText('Serviço indisponível')).toBeInTheDocument();
    expect(within(modal).getByRole('button', { name: 'Cancelar' })).toBeEnabled();

    await usuario.click(within(modal).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(aoCriado).not.toHaveBeenCalled();
  });

  it('503 e nova tentativa usam a MESMA Idempotency-Key', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, ({ request }) => {
        chaves.push(request.headers.get('Idempotency-Key'));
        if (primeira) {
          primeira = false;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        return respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX');
      }),
    );
    renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    await usuario.click(await within(modal).findByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(chaves).toHaveLength(2));
    expect(chaves[0]).toBeTruthy();
    expect(chaves[1]).toBe(chaves[0]);
  });

  it('fechar e reabrir o modal gera chave nova', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, ({ request }) => {
        chaves.push(request.headers.get('Idempotency-Key'));
        if (primeira) {
          primeira = false;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        return respostaCriado('Variáveis PIX v2 (cópia)', 'Campos opcionais do PIX');
      }),
    );
    renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    let modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    await within(modal).findByText('Serviço indisponível');
    await usuario.click(within(modal).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));

    await waitFor(() => expect(chaves).toHaveLength(2));
    expect(chaves[0]).toBeTruthy();
    expect(chaves[1]).not.toBe(chaves[0]);
  });

  it('alterar o nome depois do erro gera chave nova', async () => {
    const usuario = userEvent.setup();
    const chaves: (string | null)[] = [];
    let primeira = true;
    servidor.use(
      http.post(`${COMMAND}/templates-variaveis`, ({ request }) => {
        chaves.push(request.headers.get('Idempotency-Key'));
        if (primeira) {
          primeira = false;
          return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        }
        return respostaCriado('Variáveis DOC v1', null);
      }),
    );
    renderizar({ origem: origemPadrao });

    await usuario.click(screen.getByRole('button', { name: 'Abrir modal' }));
    const modal = await screen.findByRole('dialog');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));
    await within(modal).findByText('Serviço indisponível');

    const nome = within(modal).getByRole('textbox', { name: 'Nome do template' });
    await usuario.clear(nome);
    await usuario.type(nome, 'Variáveis DOC v1');
    await usuario.click(within(modal).getByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => expect(chaves).toHaveLength(2));
    expect(chaves[1]).not.toBe(chaves[0]);
  });
});
