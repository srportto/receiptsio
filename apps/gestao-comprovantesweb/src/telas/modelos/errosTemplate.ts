import type { ErroDeApi } from '../../api/problema.ts';

// Erros de validação dos ids de template (422 do clone e da criação) que aparecem junto do seletor certo.
export interface ErrosSeletor {
  estrutural?: string;
  variavel?: string;
}

const PARAMETROS_SELETOR: readonly string[] = ['idTemplateEstrutural', 'idTemplateVariavel'];

// Separa o erro de um envio: os parâmetros de template vão para o seletor; o resto fica no aviso geral.
// `tratados` são parâmetros que a tela já mostrou no próprio campo. Nenhum erro some: o aviso geral só sai
// quando todo o erro de validação já aparece em algum lugar.
export function separarErrosTemplate(
  falha: ErroDeApi,
  tratados: readonly string[] = [],
): { porSeletor: ErrosSeletor; geral: ErroDeApi | undefined } {
  const parametros = Object.keys(falha.errosPorCampo);
  const porSeletor: ErrosSeletor = {
    estrutural: falha.errosPorCampo.idTemplateEstrutural?.join(' '),
    variavel: falha.errosPorCampo.idTemplateVariavel?.join(' '),
  };
  const mostradoNoSeletor = porSeletor.estrutural !== undefined || porSeletor.variavel !== undefined;
  const mostradoNoCampo = parametros.some((parametro) => tratados.includes(parametro));
  const sobra = parametros.some((parametro) => !PARAMETROS_SELETOR.includes(parametro) && !tratados.includes(parametro));
  const geral = falha.tipo === 'validacao' && (mostradoNoSeletor || mostradoNoCampo) && !sobra ? undefined : falha;
  return { porSeletor, geral };
}
