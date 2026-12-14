import { http, HttpResponse } from 'msw';
import type { components } from '../api/gerado/query.ts';
import {
  camposResumo,
  detalhesModelo,
  detalhesTemplateEstrutural,
  detalhesTemplateVariavel,
  modelosResumo,
  templatesEstruturais,
  templatesVariaveis,
} from './exemplos.ts';

// Handlers MSW da aplicação de leitura (query). O MSW casa pelo caminho, sem a query string;
// por isso os filtros são lidos de `request.url`. Os testes sobrescrevem handlers com `servidor.use`.
const QUERY = '*/api/query';

// Resposta Problem Details (RFC 9457) para os cenários de erro.
export function problema(status: number, titulo: string, detalhe?: string, cabecalhos: Record<string, string> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: titulo, status, ...(detalhe ? { detail: detalhe } : {}) },
    { status, headers: { 'Content-Type': 'application/problem+json', ...cabecalhos } },
  );
}

// Aplica a paginação da query (page a partir de 1, size padrão 20) e devolve o envelope do contrato.
function paginar<T>(itens: T[], parametros: URLSearchParams) {
  const pagina = Number(parametros.get('page') ?? 1);
  const tamanho = Number(parametros.get('size') ?? 20);
  const inicio = (pagina - 1) * tamanho;
  return {
    items: itens.slice(inicio, inicio + tamanho),
    pagination: {
      page: pagina,
      size: tamanho,
      totalElements: itens.length,
      totalPages: Math.ceil(itens.length / tamanho),
    },
  };
}

// Handlers padrão com os dados de `exemplos.ts`. Instalados em `beforeEach` pelos testes de tela.
export function consultasPadrao() {
  return [
    http.get(`${QUERY}/modelos`, ({ request }) => {
      const parametros = new URL(request.url).searchParams;
      const situacao = parametros.get('situacao');
      const idModelo = parametros.get('idModelo');
      const filtrados = modelosResumo
        .filter((modelo) => (!situacao || modelo.situacao === situacao) && (!idModelo || modelo.idModelo === idModelo))
        .sort((a, b) => a.idModelo.localeCompare(b.idModelo) || b.versao - a.versao);
      return HttpResponse.json(paginar(filtrados, parametros));
    }),

    http.get(`${QUERY}/modelos/:idModelo/versoes/:versao`, ({ params }) => {
      const chave = `${params.idModelo}/${params.versao}`;
      const detalhe = detalhesModelo[chave];
      if (!detalhe) {
        return problema(404, 'Modelo não encontrado', `Não existe o modelo ${chave}.`);
      }
      return HttpResponse.json(detalhe);
    }),

    http.get(`${QUERY}/campos`, ({ request }) => {
      const parametros = new URL(request.url).searchParams;
      const nome = parametros.get('nome')?.toLowerCase();
      const tipo = parametros.get('tipoDado');
      const filtrados = camposResumo.filter(
        (campo) => (!nome || campo.nomeCampo.includes(nome)) && (!tipo || campo.tipoDado === tipo),
      );
      return HttpResponse.json(paginar(filtrados, parametros));
    }),

    http.get(`${QUERY}/templates-estruturais`, ({ request }) => {
      const parametros = new URL(request.url).searchParams;
      const situacao = parametros.get('situacao');
      const nome = parametros.get('nome')?.toLowerCase();
      const filtrados = templatesEstruturais.filter(
        (template) => (!situacao || template.situacao === situacao) && (!nome || template.nome.toLowerCase().includes(nome)),
      );
      return HttpResponse.json(paginar(filtrados, parametros));
    }),

    http.get(`${QUERY}/templates-variaveis`, ({ request }) => {
      const parametros = new URL(request.url).searchParams;
      const situacao = parametros.get('situacao');
      const nome = parametros.get('nome')?.toLowerCase();
      const filtrados = templatesVariaveis.filter(
        (template) => (!situacao || template.situacao === situacao) && (!nome || template.nome.toLowerCase().includes(nome)),
      );
      return HttpResponse.json(paginar(filtrados, parametros));
    }),

    http.get(`${QUERY}/templates-estruturais/:idTemplate`, ({ params }) => {
      const detalhe = detalhesTemplateEstrutural[String(params.idTemplate)];
      if (!detalhe) return problema(404, 'Template não encontrado', `Não existe o template estrutural ${params.idTemplate}.`);
      return HttpResponse.json(detalhe);
    }),

    http.get(`${QUERY}/templates-variaveis/:idTemplate`, ({ params }) => {
      const detalhe = detalhesTemplateVariavel[String(params.idTemplate)];
      if (!detalhe) return problema(404, 'Template não encontrado', `Não existe o template variável ${params.idTemplate}.`);
      return HttpResponse.json(detalhe);
    }),
  ];
}

// Códigos de modelo que a listagem responde como inexistentes (sem versões). Os demais códigos seguem para os
// handlers padrão: o MSW passa adiante quando o resolver devolve `undefined`. Usado nos testes de "código novo".
export function codigosLivres(...codigos: string[]) {
  return http.get(`${QUERY}/modelos`, ({ request }) => {
    const parametros = new URL(request.url).searchParams;
    const idModelo = parametros.get('idModelo');
    if (idModelo === null || !codigos.includes(idModelo)) return undefined;
    return HttpResponse.json(paginar<components['schemas']['ModeloResumo']>([], parametros));
  });
}
