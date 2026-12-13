// Conversão dos erros da API (RFC 9457, Problem Details) para um formato único usado pelas telas.

export type TipoErro =
  | 'validacao'
  | 'conflito'
  | 'versao'
  | 'precondicao'
  | 'indisponivel'
  | 'naoEncontrado'
  | 'inesperado'
  | 'rede';

export interface ErroApi {
  status: number;
  titulo: string;
  detalhe?: string;
  // Chave é o caminho do React Hook Form (`campos.2.ordem`), valor são as mensagens do campo.
  errosPorCampo: Record<string, string[]>;
  retryAfter?: number;
  tipo: TipoErro;
}

// Erro lançado pelas camadas de API. É um Error para que o TanStack Query e as telas o tratem como exceção.
export class ErroDeApi extends Error {
  readonly status: number;
  readonly titulo: string;
  readonly detalhe?: string;
  readonly errosPorCampo: Record<string, string[]>;
  readonly retryAfter?: number;
  readonly tipo: TipoErro;

  constructor(erro: ErroApi) {
    super(erro.titulo);
    this.name = 'ErroDeApi';
    this.status = erro.status;
    this.titulo = erro.titulo;
    this.detalhe = erro.detalhe;
    this.errosPorCampo = erro.errosPorCampo;
    this.retryAfter = erro.retryAfter;
    this.tipo = erro.tipo;
  }
}

// Títulos usados quando a API não traz um título útil (corpo ausente ou não JSON) e para erros
// internos, que nunca mostram detalhe técnico na tela.
const TITULO_GENERICO: Record<TipoErro, string> = {
  validacao: 'Dados inválidos',
  conflito: 'Conflito com o estado atual',
  versao: 'Recurso alterado por outra pessoa',
  precondicao: 'Versão do recurso não informada',
  indisponivel: 'Serviço indisponível',
  naoEncontrado: 'Não encontrado',
  inesperado: 'Erro inesperado',
  rede: 'Falha de conexão',
};

function tipoPorStatus(status: number): TipoErro {
  if (status === 400 || status === 422) return 'validacao';
  if (status === 409) return 'conflito';
  if (status === 412) return 'versao';
  if (status === 428) return 'precondicao';
  if (status === 404) return 'naoEncontrado';
  // 502/504 vêm do gateway/proxy quando a command está fora do ar, sem Problem Details.
  if (status === 502 || status === 503 || status === 504) return 'indisponivel';
  return 'inesperado';
}

function ehRegistro(valor: unknown): valor is Record<string, unknown> {
  return typeof valor === 'object' && valor !== null && !Array.isArray(valor);
}

// Converte `campos[2].ordem` em `campos.2.ordem`, o caminho aceito pelo React Hook Form.
export function converterCaminhoFormulario(parametro: string): string {
  return parametro.replace(/\[(\d+)\]/g, '.$1');
}

// Rótulo amigável de um caminho de erro, para o aviso geral do formulário (`campos.2.ordem` -> "Linha 3, ordem").
export function rotuloCaminho(caminho: string): string {
  const linha = /^campos\.(\d+)\.(\w+)$/.exec(caminho);
  if (linha !== null) return `Linha ${Number(linha[1]) + 1}, ${linha[2]}`;
  if (caminho === 'campos') return 'Lista de campos';
  return caminho;
}

// Lê `errors[]` do Problem Details. Entradas fora do formato são ignoradas.
function agruparErros(lista: unknown): Record<string, string[]> {
  const agrupados: Record<string, string[]> = {};
  const itens: unknown[] = Array.isArray(lista) ? lista : [];
  for (const item of itens) {
    if (!ehRegistro(item)) continue;
    const { parametro, mensagem } = item;
    if (typeof parametro !== 'string' || typeof mensagem !== 'string') continue;
    const caminho = converterCaminhoFormulario(parametro);
    agrupados[caminho] = [...(agrupados[caminho] ?? []), mensagem];
  }
  return agrupados;
}

// Retry-After só é aceito em segundos inteiros, como o contrato define.
function lerRetryAfter(resposta: Response): number | undefined {
  const valor = resposta.headers.get('Retry-After');
  if (valor === null || !/^\d+$/.test(valor.trim())) return undefined;
  return Number(valor.trim());
}

// Monta o ErroApi a partir da resposta HTTP e do corpo já parseado (ou texto, se não for JSON).
export function paraErroApi(resposta: Response, corpo: unknown): ErroApi {
  const tipo = tipoPorStatus(resposta.status);
  const problema = ehRegistro(corpo) ? corpo : {};
  const titulo = typeof problema.title === 'string' && problema.title !== '' ? problema.title : TITULO_GENERICO[tipo];
  // Detalhe técnico de erro interno não sai da camada de API.
  const detalheBruto = tipo === 'inesperado' ? undefined : problema.detail;
  const detalhe = typeof detalheBruto === 'string' && detalheBruto !== '' ? detalheBruto : undefined;

  return {
    status: resposta.status,
    titulo: tipo === 'inesperado' ? TITULO_GENERICO.inesperado : titulo,
    detalhe,
    errosPorCampo: agruparErros(problema.errors),
    retryAfter: lerRetryAfter(resposta),
    tipo,
  };
}

// Falha de rede (fetch rejeitou): não há resposta HTTP.
export function erroDeRede(): ErroApi {
  return { status: 0, titulo: TITULO_GENERICO.rede, errosPorCampo: {}, tipo: 'rede' };
}

// Resposta de sucesso sem o que a camada precisa (corpo ou ETag ausente): trata-se como erro inesperado.
export function erroInesperado(): ErroApi {
  return { status: 0, titulo: TITULO_GENERICO.inesperado, errosPorCampo: {}, tipo: 'inesperado' };
}
