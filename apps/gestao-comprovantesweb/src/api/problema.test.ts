import { describe, expect, it } from 'vitest';
import { converterCaminhoFormulario, erroDeRede, paraErroApi } from './problema.ts';

// Monta a resposta HTTP que o openapi-fetch recebe, com corpo JSON (Problem Details) ou texto.
function resposta(status: number, corpo: unknown, cabecalhos: Record<string, string> = {}): Response {
  const cabecalhosFinais: Record<string, string> = { ...cabecalhos };
  let texto: string;
  if (typeof corpo === 'string') {
    texto = corpo;
  } else {
    cabecalhosFinais['Content-Type'] = 'application/problem+json';
    texto = JSON.stringify(corpo);
  }
  return new Response(texto, { status, headers: cabecalhosFinais });
}

// Corpo já parseado, como o openapi-fetch entrega em `error`.
function problema(status: number, titulo: string, extras: Record<string, unknown> = {}) {
  return { type: 'about:blank', title: titulo, status, ...extras };
}

describe('converterCaminhoFormulario', () => {
  it('converte índices de lista para o caminho do React Hook Form', () => {
    expect(converterCaminhoFormulario('campos[2].ordem')).toBe('campos.2.ordem');
    expect(converterCaminhoFormulario('campos[1].idCampo')).toBe('campos.1.idCampo');
  });

  it('mantém caminhos sem índice', () => {
    expect(converterCaminhoFormulario('templateEstrutural.posicaoIndexador')).toBe(
      'templateEstrutural.posicaoIndexador',
    );
  });
});

describe('paraErroApi', () => {
  it('400 com vários erros agrupa as mensagens por campo', () => {
    const erro = paraErroApi(
      resposta(400, problema(400, 'Requisição inválida')),
      problema(400, 'Requisição inválida', {
        errors: [
          { parametro: 'idModelo', mensagem: 'deve casar com ^[A-Z0-9_]{1,10}$' },
          { parametro: 'descricao', mensagem: 'é obrigatória' },
          { parametro: 'descricao', mensagem: 'até 1000 caracteres' },
        ],
      }),
    );

    expect(erro.status).toBe(400);
    expect(erro.tipo).toBe('validacao');
    expect(erro.titulo).toBe('Requisição inválida');
    expect(erro.errosPorCampo).toEqual({
      idModelo: ['deve casar com ^[A-Z0-9_]{1,10}$'],
      descricao: ['é obrigatória', 'até 1000 caracteres'],
    });
  });

  it('422 por item de lista usa o caminho do formulário', () => {
    const erro = paraErroApi(
      resposta(422, 'x'),
      problema(422, 'Dados inconsistentes', {
        detail: 'Há erros na lista de campos.',
        errors: [{ parametro: 'campos[1].idCampo', mensagem: 'campo inexistente' }],
      }),
    );

    expect(erro.tipo).toBe('validacao');
    expect(erro.detalhe).toBe('Há erros na lista de campos.');
    expect(erro.errosPorCampo).toEqual({ 'campos.1.idCampo': ['campo inexistente'] });
  });

  it('412 vira tipo versao (recurso alterado por outra pessoa)', () => {
    const erro = paraErroApi(
      resposta(412, 'x'),
      problema(412, 'Versão desatualizada', { detail: 'O If-Match não corresponde ao ETag atual.' }),
    );

    expect(erro.status).toBe(412);
    expect(erro.tipo).toBe('versao');
    expect(erro.detalhe).toBe('O If-Match não corresponde ao ETag atual.');
    expect(erro.errosPorCampo).toEqual({});
  });

  it('428 vira tipo precondicao', () => {
    const erro = paraErroApi(resposta(428, 'x'), problema(428, 'If-Match ausente'));

    expect(erro.status).toBe(428);
    expect(erro.tipo).toBe('precondicao');
  });

  it('409 vira tipo conflito e mostra o detail da API', () => {
    const erro = paraErroApi(
      resposta(409, 'x'),
      problema(409, 'Campo já existe', { detail: 'Já existe campo com o mesmo nome e tipo.' }),
    );

    expect(erro.status).toBe(409);
    expect(erro.tipo).toBe('conflito');
    expect(erro.detalhe).toBe('Já existe campo com o mesmo nome e tipo.');
  });

  it('404 vira tipo naoEncontrado', () => {
    const erro = paraErroApi(resposta(404, 'x'), problema(404, 'Modelo não encontrado'));

    expect(erro.status).toBe(404);
    expect(erro.tipo).toBe('naoEncontrado');
    expect(erro.titulo).toBe('Modelo não encontrado');
  });

  it('503 com Retry-After em segundos numéricos preenche retryAfter', () => {
    const erro = paraErroApi(
      resposta(503, 'x', { 'Retry-After': '30' }),
      problema(503, 'Serviço indisponível'),
    );

    expect(erro.status).toBe(503);
    expect(erro.tipo).toBe('indisponivel');
    expect(erro.retryAfter).toBe(30);
  });

  it('503 sem Retry-After deixa retryAfter indefinido', () => {
    const erro = paraErroApi(resposta(503, 'x'), problema(503, 'Serviço indisponível'));

    expect(erro.tipo).toBe('indisponivel');
    expect(erro.retryAfter).toBeUndefined();
  });

  it('503 com Retry-After que não é número de segundos é ignorado', () => {
    const erro = paraErroApi(
      resposta(503, 'x', { 'Retry-After': 'Wed, 21 Oct 2026 07:28:00 GMT' }),
      problema(503, 'Serviço indisponível'),
    );

    expect(erro.retryAfter).toBeUndefined();
  });

  // Gateway/proxy fora do ar devolve 502 com corpo vazio (text/plain), sem Problem Details.
  it('502 do gateway com corpo vazio vira tipo indisponivel', () => {
    const erro = paraErroApi(resposta(502, ''), undefined);

    expect(erro.status).toBe(502);
    expect(erro.tipo).toBe('indisponivel');
    expect(erro.titulo).toBe('Serviço indisponível');
    expect(erro.retryAfter).toBeUndefined();
  });

  it('504 do gateway vira tipo indisponivel', () => {
    const erro = paraErroApi(resposta(504, ''), undefined);

    expect(erro.status).toBe(504);
    expect(erro.tipo).toBe('indisponivel');
    expect(erro.titulo).toBe('Serviço indisponível');
  });

  it('502 com Retry-After em segundos preenche retryAfter', () => {
    const erro = paraErroApi(resposta(502, '', { 'Retry-After': '5' }), undefined);

    expect(erro.tipo).toBe('indisponivel');
    expect(erro.retryAfter).toBe(5);
  });

  it('500 vira tipo inesperado com mensagem genérica, sem detalhe técnico', () => {
    const erro = paraErroApi(
      resposta(500, 'x'),
      problema(500, 'Erro interno', { detail: 'ORA-00001 unique constraint' }),
    );

    expect(erro.status).toBe(500);
    expect(erro.tipo).toBe('inesperado');
    expect(erro.titulo).toBe('Erro inesperado');
    expect(erro.detalhe).toBeUndefined();
  });

  it('corpo não JSON recebe título genérico do tipo', () => {
    const erro = paraErroApi(resposta(503, '<html>Bad Gateway</html>'), '<html>Bad Gateway</html>');

    expect(erro.tipo).toBe('indisponivel');
    expect(erro.titulo).toBe('Serviço indisponível');
    expect(erro.errosPorCampo).toEqual({});
  });

  it('corpo ausente (undefined) recebe título genérico', () => {
    const erro = paraErroApi(resposta(412, ''), undefined);

    expect(erro.tipo).toBe('versao');
    expect(erro.titulo).toBe('Recurso alterado por outra pessoa');
  });

  it('ignora entradas de errors mal formadas', () => {
    const erro = paraErroApi(
      resposta(400, 'x'),
      problema(400, 'Requisição inválida', { errors: [{ parametro: 'x' }, 'lixo', { parametro: 'a', mensagem: 'ok' }] }),
    );

    expect(erro.errosPorCampo).toEqual({ a: ['ok'] });
  });
});

describe('erroDeRede', () => {
  it('falha de rede vira tipo rede com status 0 e título genérico', () => {
    const erro = erroDeRede();

    expect(erro.status).toBe(0);
    expect(erro.tipo).toBe('rede');
    expect(erro.titulo).toBe('Falha de conexão');
    expect(erro.detalhe).toBeUndefined();
    expect(erro.errosPorCampo).toEqual({});
  });
});
