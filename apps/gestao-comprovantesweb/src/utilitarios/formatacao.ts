// Formatação compartilhada pelas telas. Datas da API chegam com offset; a tela mostra o horário de São Paulo.

const formatadorDataHora = new Intl.DateTimeFormat('pt-BR', {
  timeZone: 'America/Sao_Paulo',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export function formatarDataHora(iso: string): string {
  return formatadorDataHora.format(new Date(iso));
}

export const rotulosSimNao = (valor: boolean): string => (valor ? 'Sim' : 'Não');

// "sem uso", "1 modelo" ou "N modelos", conforme a quantidade de modelos que usam o template.
export function rotuloUso(quantidade: number): string {
  if (quantidade === 0) return 'sem uso';
  return quantidade === 1 ? '1 modelo' : `${quantidade} modelos`;
}
