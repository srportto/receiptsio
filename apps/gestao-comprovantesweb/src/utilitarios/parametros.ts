// Leitura e escrita dos filtros e da página na URL (`useSearchParams`), para que recarregar ou
// compartilhar o link mantenha a visão.

export const TIPOS_DADO = ['TEXTO', 'INTEIRO', 'DECIMAL', 'DATA', 'DATA_HORA', 'BOOLEANO', 'UUID'] as const;
export const SITUACOES_MODELO = ['RASCUNHO', 'ATIVO', 'INATIVO'] as const;
export const SITUACOES_TEMPLATE = ['RASCUNHO', 'PUBLICADO'] as const;
export const TIPOS_TEMPLATE = ['estrutural', 'variavel'] as const;
export type TipoTemplateUrl = (typeof TIPOS_TEMPLATE)[number];

// Devolve o valor da URL só se ele fizer parte da lista válida; valor inválido vira ausente.
export function lerEnum<T extends string>(valor: string | null, validos: readonly T[]): T | undefined {
  return validos.find((item) => item === valor);
}

// Página a partir de 1; qualquer valor inválido cai na primeira página.
export function lerPagina(valor: string | null): number {
  const numero = Number(valor);
  return Number.isInteger(numero) && numero >= 1 ? numero : 1;
}

// Aplica mudanças nos parâmetros: valor undefined ou vazio remove o parâmetro.
export function alterarParametros(
  atual: URLSearchParams,
  mudancas: Record<string, string | undefined>,
): URLSearchParams {
  const novo = new URLSearchParams(atual);
  for (const [chave, valor] of Object.entries(mudancas)) {
    if (valor === undefined || valor === '') {
      novo.delete(chave);
    } else {
      novo.set(chave, valor);
    }
  }
  return novo;
}
