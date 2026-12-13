import { Badge, Group, List, Text } from '@mantine/core';

interface PropriedadesChecklist {
  // Template estrutural (com posição de indexador por campo) ou nulo quando não vinculado.
  estrutural: { campos: { posicaoIndexador?: number | null }[] } | null;
  // Template variável ou nulo quando não vinculado.
  variavel: object | null;
}

interface ItemChecklist {
  rotulo: string;
  atendido: boolean;
}

// Checklist informativo de publicação, calculado com os dados da query. Não bloqueia a ação Publicar:
// o resultado final é o que a command responder.
export function ChecklistPublicacao({ estrutural, variavel }: PropriedadesChecklist) {
  const itens: ItemChecklist[] = [
    { rotulo: 'Template estrutural vinculado', atendido: estrutural !== null },
    { rotulo: 'Template variável vinculado', atendido: variavel !== null },
    {
      rotulo: 'Campo com indexador na posição 1',
      atendido: estrutural?.campos.some((campo) => campo.posicaoIndexador === 1) ?? false,
    },
  ];

  return (
    <List listStyleType="none" spacing="xs" aria-label="Checklist de publicação">
      {itens.map((item) => (
        <List.Item key={item.rotulo}>
          <Group gap="xs">
            <Badge color={item.atendido ? 'green' : 'red'} variant="light" size="sm">
              {item.atendido ? 'OK' : 'Pendente'}
            </Badge>
            <Text size="sm">{item.rotulo}</Text>
          </Group>
        </List.Item>
      ))}
    </List>
  );
}
