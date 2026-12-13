import { Stack, Text, Title } from '@mantine/core';

// Placeholder de telas de escrita que entram em tarefas posteriores (4.x).
export function EmBreve({ titulo }: { titulo: string }) {
  return (
    <Stack>
      <Title order={2}>{titulo}</Title>
      <Text c="dimmed">Esta tela será implementada em uma tarefa posterior da change.</Text>
    </Stack>
  );
}
