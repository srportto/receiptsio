import { Alert, Anchor, Button, Group, Text } from '@mantine/core';
import { Link } from 'react-router';
import type { ErroDeApi } from '../../api/problema.ts';

interface PropriedadesAviso {
  erro: ErroDeApi;
  // Recarrega os dados editáveis e as consultas (GET). O texto digitado não é perdido.
  aoRecarregar?: () => void;
  // Repete a ação com a mesma Idempotency-Key (quando a falha permite repetir: 503 e falha de rede).
  aoTentarNovamente?: () => void;
  // Para onde o link de volta leva quando o recurso não existe (404).
  voltarPara?: string;
}

// Aviso padronizado de falha em escrita (requisito "Tratamento dos erros dos contratos").
// 412: alterado por outra pessoa, com Recarregar. 404: não encontrado, com volta. 503: indisponível, com
// Retry-After e Tentar novamente. Rede: sem conexão. 500 e demais: mensagem genérica, sem detalhe técnico.
export function AvisoErroSalvar({ erro, aoRecarregar, aoTentarNovamente, voltarPara = '/modelos' }: PropriedadesAviso) {
  if (erro.tipo === 'versao') {
    return (
      <Alert color="orange" title="Alterado por outra pessoa">
        <Group justify="space-between" align="center">
          <Text size="sm">
            Este recurso foi alterado por outra pessoa desde que foi aberto. O texto digitado foi mantido para você
            reaplicar depois de recarregar.
          </Text>
          {aoRecarregar && (
            <Button size="xs" variant="light" onClick={aoRecarregar}>
              Recarregar
            </Button>
          )}
        </Group>
      </Alert>
    );
  }

  if (erro.tipo === 'naoEncontrado') {
    return (
      <Alert color="red" title="Não encontrado">
        <Text size="sm">{erro.detalhe ?? 'O recurso pedido não existe mais.'}</Text>
        <Anchor component={Link} to={voltarPara} size="sm">
          Voltar para a lista
        </Anchor>
      </Alert>
    );
  }

  if (erro.tipo === 'indisponivel') {
    const espera = erro.retryAfter !== undefined ? `Tente novamente em ${erro.retryAfter} s.` : undefined;
    return (
      <Alert color="orange" title="Serviço indisponível">
        <Group justify="space-between" align="center">
          <Text size="sm">
            {espera ?? 'O serviço de escrita está fora do ar. O texto digitado foi mantido.'}
          </Text>
          {aoTentarNovamente && (
            <Button size="xs" variant="light" onClick={aoTentarNovamente}>
              Tentar novamente
            </Button>
          )}
        </Group>
      </Alert>
    );
  }

  if (erro.tipo === 'rede') {
    return (
      <Alert color="orange" title="Sem conexão com o serviço">
        <Group justify="space-between" align="center">
          <Text size="sm">O texto digitado foi mantido. Verifique a conexão e tente novamente.</Text>
          {aoTentarNovamente && (
            <Button size="xs" variant="light" onClick={aoTentarNovamente}>
              Tentar novamente
            </Button>
          )}
        </Group>
      </Alert>
    );
  }

  if (erro.tipo === 'inesperado') {
    return (
      <Alert color="red" title="Erro inesperado">
        <Text size="sm">Tente novamente mais tarde.</Text>
      </Alert>
    );
  }

  // Validação e conflito: o detalhe da API diz o que corrigir (sem detalhe técnico de erro interno).
  return (
    <Alert color="red" title={erro.titulo}>
      <Text size="sm">{erro.detalhe ?? 'Revise os dados informados e tente novamente.'}</Text>
    </Alert>
  );
}
