import { Table, Text } from '@mantine/core';
import { rotulosSimNao } from '../utilitarios/formatacao.ts';

// Linha de campo de um template, comum aos contratos estrutural e variável.
export interface CampoDoTemplate {
  idCampo: number;
  nomeCampo: string;
  tipoDado: string;
  ordem: number;
  aceitaNuloVazio: boolean;
  posicaoIndexador?: number | null;
  descricaoCampoTemplate: string | null;
  descricaoBase: string | null;
  descricaoEfetiva: string | null;
}

// Diz de onde vem a descrição efetiva: do template, da descrição base do campo, ou de nenhuma.
function origemDescricao(campo: CampoDoTemplate): string {
  if (campo.descricaoCampoTemplate) return 'do template';
  if (campo.descricaoBase) return 'da descrição base';
  return 'sem descrição';
}

interface PropriedadesTabela {
  campos: CampoDoTemplate[];
  // Só o template estrutural tem posição de indexador.
  mostrarIndexador: boolean;
  // Nome acessível da tabela (ex.: "Campos do template Estrutura PIX v2").
  rotulo: string;
}

export function TabelaCampos({ campos, mostrarIndexador, rotulo }: PropriedadesTabela) {
  if (campos.length === 0) {
    return <Text c="dimmed" size="sm">Nenhum campo neste template.</Text>;
  }

  return (
    <Table striped withTableBorder verticalSpacing="xs" aria-label={rotulo}>
      <Table.Thead>
        <Table.Tr>
          <Table.Th>Ordem</Table.Th>
          <Table.Th>Campo</Table.Th>
          <Table.Th>Tipo</Table.Th>
          <Table.Th>Aceita nulo ou vazio</Table.Th>
          {mostrarIndexador && <Table.Th>Indexador</Table.Th>}
          <Table.Th>Descrição</Table.Th>
        </Table.Tr>
      </Table.Thead>
      <Table.Tbody>
        {campos.map((campo) => (
          <Table.Tr key={campo.idCampo}>
            <Table.Td>{campo.ordem}</Table.Td>
            <Table.Td>{campo.nomeCampo}</Table.Td>
            <Table.Td>{campo.tipoDado}</Table.Td>
            <Table.Td>{rotulosSimNao(campo.aceitaNuloVazio)}</Table.Td>
            {mostrarIndexador && <Table.Td>{campo.posicaoIndexador ?? '—'}</Table.Td>}
            <Table.Td>
              <Text size="sm">{campo.descricaoEfetiva ?? '—'}</Text>
              <Text size="xs" c="dimmed">origem: {origemDescricao(campo)}</Text>
            </Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  );
}
