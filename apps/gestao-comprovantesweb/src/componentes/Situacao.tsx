import { Badge } from '@mantine/core';

// Cores distintas por situação: rascunho em amarelo, ativo em verde, inativo em cinza, publicado em azul.
const CORES: Record<string, string> = {
  RASCUNHO: 'yellow',
  ATIVO: 'green',
  INATIVO: 'gray',
  PUBLICADO: 'blue',
};

const ROTULOS: Record<string, string> = {
  RASCUNHO: 'Rascunho',
  ATIVO: 'Ativo',
  INATIVO: 'Inativo',
  PUBLICADO: 'Publicado',
};

export function BadgeSituacao({ situacao }: { situacao: string }) {
  return (
    // Largura mínima do conteúdo: numa célula estreita o badge não pode encolher e cortar o texto da situação.
    <Badge color={CORES[situacao] ?? 'gray'} variant="light" miw="max-content">
      {ROTULOS[situacao] ?? situacao}
    </Badge>
  );
}
