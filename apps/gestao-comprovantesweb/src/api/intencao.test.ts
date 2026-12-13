import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { useIntencao } from './intencao.ts';

describe('useIntencao', () => {
  it('mantém a mesma chave entre tentativas enquanto os dados não mudam', () => {
    const { result, rerender } = renderHook(({ dados }) => useIntencao(dados), {
      initialProps: { dados: { idModelo: 'COMPPIX', descricao: 'Pix' } },
    });
    const primeiraChave = result.current.chave;

    // Mesmo conteúdo com outra ordem de chaves: a assinatura é estável, então a chave não muda.
    rerender({ dados: { descricao: 'Pix', idModelo: 'COMPPIX' } });

    expect(primeiraChave).toMatch(/^[0-9a-f-]{36}$/);
    expect(result.current.chave).toBe(primeiraChave);
  });

  it('gera chave nova quando os dados mudam', () => {
    const { result, rerender } = renderHook(({ dados }) => useIntencao(dados), {
      initialProps: { dados: { idModelo: 'COMPPIX', descricao: 'Pix' } },
    });
    const primeiraChave = result.current.chave;

    rerender({ dados: { idModelo: 'COMPPIX', descricao: 'Pix revisado' } });

    expect(result.current.chave).not.toBe(primeiraChave);
  });

  it('gera chave nova quando um novo componente monta (nova abertura do diálogo)', () => {
    const primeira = renderHook(() => useIntencao({ a: 1 }));
    const chaveAbertura1 = primeira.result.current.chave;
    primeira.unmount();

    const segunda = renderHook(() => useIntencao({ a: 1 }));

    expect(segunda.result.current.chave).not.toBe(chaveAbertura1);
  });

  it('após concluir (sucesso), a próxima tentativa usa chave nova', () => {
    const { result } = renderHook(() => useIntencao({ a: 1 }));
    const chaveConcluida = result.current.chave;

    act(() => {
      result.current.concluir();
    });

    expect(result.current.chave).not.toBe(chaveConcluida);
  });
});
