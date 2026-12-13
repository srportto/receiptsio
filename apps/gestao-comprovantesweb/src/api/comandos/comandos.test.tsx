import { act, renderHook, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { servidor } from '../../teste/setup.ts';
import { criarEnvoltorio } from '../../teste/envoltorio.tsx';
import { ErroDeApi } from '../problema.ts';
import { useCriarTemplate } from './templates.ts';
import { useAlterarModelo, useModeloEditavel, usePublicarModelo } from './modelos.ts';
import { useCriarCampo } from './campos.ts';

// As requisições do portal vão para `/api/command` na mesma origem. O MSW casa com qualquer origem.
const COMMAND = '*/api/command';

const modeloRascunho = {
  idModelo: 'COMPPIX',
  versao: 3,
  descricao: 'Pix',
  situacao: 'RASCUNHO',
  idTemplateEstrutural: null,
  idTemplateVariavel: null,
  dataHoraCriacao: '2026-01-01T10:00:00-03:00',
  dataHoraAtualizacao: '2026-01-02T10:00:00-03:00',
};

const problemaIndisponivel = {
  type: 'about:blank',
  title: 'Serviço indisponível',
  status: 503,
};

afterEach(() => {
  vi.restoreAllMocks();
});

describe('repetição e erros das mutações (2.3)', () => {
  it('(a) 503 numa mutação não repete sozinho: o handler recebe uma única chamada', async () => {
    let chamadas = 0;
    servidor.use(
      http.post(`${COMMAND}/campos`, () => {
        chamadas += 1;
        return HttpResponse.json(problemaIndisponivel, {
          status: 503,
          headers: { 'Retry-After': '2', 'Content-Type': 'application/problem+json' },
        });
      }),
    );
    const { Envoltorio } = criarEnvoltorio();
    const { result } = renderHook(() => useCriarCampo(), { wrapper: Envoltorio });

    let erro: unknown;
    await act(async () => {
      try {
        await result.current.mutateAsync({
          corpo: { nomeCampo: 'pix_chave', tipoDado: 'TEXTO' },
          chave: 'chave-1',
        });
      } catch (causa) {
        erro = causa;
      }
    });
    // Espera além de qualquer janela de retry para provar que não houve repetição.
    await new Promise((resolver) => setTimeout(resolver, 50));

    expect(erro).toBeInstanceOf(ErroDeApi);
    expect(erro).toMatchObject({ tipo: 'indisponivel', status: 503, retryAfter: 2 });
    expect(chamadas).toBe(1);
  });

  it('falha de rede numa mutação vira ErroDeApi do tipo rede e não repete', async () => {
    let chamadas = 0;
    servidor.use(
      http.post(`${COMMAND}/campos`, () => {
        chamadas += 1;
        return HttpResponse.error();
      }),
    );
    const { Envoltorio } = criarEnvoltorio();
    const { result } = renderHook(() => useCriarCampo(), { wrapper: Envoltorio });

    let erro: unknown;
    await act(async () => {
      try {
        await result.current.mutateAsync({ corpo: { nomeCampo: 'x', tipoDado: 'TEXTO' }, chave: 'c' });
      } catch (causa) {
        erro = causa;
      }
    });

    expect(erro).toMatchObject({ tipo: 'rede', status: 0 });
    expect(chamadas).toBe(1);
  });

  it('(b) mutação bem-sucedida invalida as chaves afetadas', async () => {
    servidor.use(
      http.post(`${COMMAND}/campos`, () =>
        HttpResponse.json(
          { idCampo: 7, nomeCampo: 'pix_chave', tipoDado: 'TEXTO', descricaoBase: null },
          { status: 201, headers: { Location: '/campos/7' } },
        ),
      ),
    );
    const { cliente, Envoltorio } = criarEnvoltorio();
    const espiao = vi.spyOn(cliente, 'invalidateQueries');
    const { result } = renderHook(() => useCriarCampo(), { wrapper: Envoltorio });

    await act(async () => {
      await result.current.mutateAsync({ corpo: { nomeCampo: 'pix_chave', tipoDado: 'TEXTO' }, chave: 'c' });
    });

    expect(espiao).toHaveBeenCalledWith({ queryKey: ['campos'] });
  });

  it('(b) publicar invalida lista e detalhe de modelos e de templates', async () => {
    servidor.use(
      http.post(`${COMMAND}/modelos/:idModelo/versoes/:versao/publicacao`, () =>
        HttpResponse.json({ ...modeloRascunho, situacao: 'ATIVO' }, { headers: { ETag: '"4"' } }),
      ),
    );
    const { cliente, Envoltorio } = criarEnvoltorio();
    const espiao = vi.spyOn(cliente, 'invalidateQueries');
    const { result } = renderHook(() => usePublicarModelo(), { wrapper: Envoltorio });

    await act(async () => {
      await result.current.mutateAsync({ idModelo: 'COMPPIX', versao: 3, etag: '"3"', chave: 'pub-1' });
    });

    expect(espiao).toHaveBeenCalledWith({ queryKey: ['modelos'] });
    expect(espiao).toHaveBeenCalledWith({ queryKey: ['modelo'] });
    expect(espiao).toHaveBeenCalledWith({ queryKey: ['templates'] });
    expect(espiao).toHaveBeenCalledWith({ queryKey: ['template'] });
  });

  it('(c) o If-Match enviado é o último ETag recebido (GET "3", PATCH "4", próximo PATCH envia "4")', async () => {
    const ifMatchRecebidos: (string | null)[] = [];
    const tiposConteudo: (string | null)[] = [];
    let versaoAtual = 3;
    servidor.use(
      http.get(`${COMMAND}/modelos/:idModelo/versoes/:versao`, () =>
        HttpResponse.json(modeloRascunho, { headers: { ETag: `"${versaoAtual}"` } }),
      ),
      http.patch(`${COMMAND}/modelos/:idModelo/versoes/:versao`, ({ request }) => {
        ifMatchRecebidos.push(request.headers.get('If-Match'));
        tiposConteudo.push(request.headers.get('Content-Type'));
        versaoAtual += 1;
        return HttpResponse.json(
          { ...modeloRascunho, descricao: 'Pix revisado' },
          { headers: { ETag: `"${versaoAtual}"` } },
        );
      }),
    );
    const { Envoltorio } = criarEnvoltorio();
    const { result } = renderHook(
      () => ({ editavel: useModeloEditavel('COMPPIX', 3), alterar: useAlterarModelo() }),
      { wrapper: Envoltorio },
    );

    await waitFor(() => expect(result.current.editavel.data?.etag).toBe('"3"'));

    await act(async () => {
      await result.current.alterar.mutateAsync({
        idModelo: 'COMPPIX',
        versao: 3,
        corpo: { descricao: 'Pix revisado' },
        etag: result.current.editavel.data?.etag ?? '',
      });
    });
    await waitFor(() => expect(result.current.editavel.data?.etag).toBe('"4"'));

    await act(async () => {
      await result.current.alterar.mutateAsync({
        idModelo: 'COMPPIX',
        versao: 3,
        corpo: { descricao: 'Pix de novo' },
        etag: result.current.editavel.data?.etag ?? '',
      });
    });

    expect(ifMatchRecebidos).toEqual(['"3"', '"4"']);
    expect(tiposConteudo).toEqual(['application/merge-patch+json', 'application/merge-patch+json']);
  });

  it('(d) Idempotency-Key é enviada nos POSTs com a chave da intenção', async () => {
    const chavesRecebidas: (string | null)[] = [];
    servidor.use(
      http.post(`${COMMAND}/campos`, ({ request }) => {
        chavesRecebidas.push(request.headers.get('Idempotency-Key'));
        return HttpResponse.json(
          { idCampo: 7, nomeCampo: 'pix_chave', tipoDado: 'TEXTO', descricaoBase: null },
          { status: 201, headers: { Location: '/campos/7' } },
        );
      }),
      http.post(`${COMMAND}/templates-estruturais`, ({ request }) => {
        chavesRecebidas.push(request.headers.get('Idempotency-Key'));
        return HttpResponse.json(
          { idTemplate: '019ab5c0-0000-7000-8000-000000000001', nome: 'PIX', descricao: null, situacao: 'RASCUNHO', campos: [] },
          { status: 201, headers: { ETag: '"1"', Location: '/templates-estruturais/x' } },
        );
      }),
    );
    const { Envoltorio } = criarEnvoltorio();
    const campo = renderHook(() => useCriarCampo(), { wrapper: Envoltorio });
    const template = renderHook(() => useCriarTemplate('estrutural'), { wrapper: Envoltorio });

    await act(async () => {
      await campo.result.current.mutateAsync({ corpo: { nomeCampo: 'pix_chave', tipoDado: 'TEXTO' }, chave: 'uuid-campo' });
    });
    await act(async () => {
      await template.result.current.mutateAsync({ corpo: { nome: 'PIX' }, chave: 'uuid-template' });
    });

    expect(chavesRecebidas).toEqual(['uuid-campo', 'uuid-template']);
  });
});
