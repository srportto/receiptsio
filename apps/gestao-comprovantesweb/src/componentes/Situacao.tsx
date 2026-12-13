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
    <Badge color={CORES[situacao] ?? 'gray'} variant="light">
      {ROTULOS[situacao] ?? situacao}
    </Badge>
  );
}
