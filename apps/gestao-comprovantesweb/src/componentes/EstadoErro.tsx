import { Alert, Anchor, Button, Group, Text } from '@mantine/core';
import { Link } from 'react-router';
import { ErroDeApi } from '../api/problema.ts';

interface PropriedadesEstadoErro {
  erro: unknown;
  // Para onde o link de volta leva (404), normalmente a lista da tela.
  voltarPara?: string;
  // Presente quando a pessoa pode repetir a leitura ou o envio (decisão dela, nunca automática).
  aoTentarNovamente?: () => void;
}

// Mensagem de erro por tipo de falha. Nunca mostra detalhe técnico de erro interno ou de rede.
export function EstadoErro({ erro, voltarPara = '/', aoTentarNovamente }: PropriedadesEstadoErro) {
  const apiErro = erro instanceof ErroDeApi ? erro : undefined;

  if (apiErro?.tipo === 'naoEncontrado') {
    return (
      <Alert color="red" title="Não encontrado">
        <Text size="sm">{apiErro.detalhe ?? 'O recurso pedido não existe.'}</Text>
        <Anchor component={Link} to={voltarPara} size="sm">
          Voltar para a lista
        </Anchor>
      </Alert>
    );
  }

  if (apiErro?.tipo === 'indisponivel') {
    const espera = apiErro.retryAfter !== undefined ? `Tente novamente em ${apiErro.retryAfter} s.` : undefined;
    return (
      <Alert color="orange" title="Serviço indisponível">
        <Group justify="space-between" align="center">
          <Text size="sm">{espera ?? 'O serviço está fora do ar no momento.'}</Text>
          {aoTentarNovamente && (
            <Button size="xs" variant="light" onClick={aoTentarNovamente}>
              Tentar novamente
            </Button>
          )}
        </Group>
      </Alert>
    );
  }

  if (apiErro?.tipo === 'validacao') {
    return (
      <Alert color="red" title="Pedido inválido">
        <Text size="sm">{apiErro.detalhe ?? 'Revise os filtros informados.'}</Text>
      </Alert>
    );
  }

  return (
    <Alert color="red" title="Não foi possível carregar os dados">
      <Group justify="space-between" align="center">
        <Text size="sm">Tente novamente mais tarde.</Text>
        {aoTentarNovamente && (
          <Button size="xs" variant="light" onClick={aoTentarNovamente}>
            Tentar novamente
          </Button>
        )}
      </Group>
    </Alert>
  );
}
