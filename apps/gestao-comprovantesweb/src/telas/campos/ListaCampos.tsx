import { Button, Group, Loader, NativeSelect, Pagination, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { useCampos } from '../../api/consultas/campos.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { formatarDataHora } from '../../utilitarios/formatacao.ts';
import { alterarParametros, lerEnum, lerPagina, TIPOS_DADO } from '../../utilitarios/parametros.ts';
import { FormularioCampo } from './FormularioCampo.tsx';

const TAMANHO_PAGINA = 20;

// Lista do catálogo global de campos, com busca por nome, filtro de tipo e criação de campo.
// Busca, tipo e página ficam na URL (`nome`, `tipoDado`, `page`).
export function ListaCampos() {
  const [parametros, definirParametros] = useSearchParams();
  const [novoAberto, definirNovoAberto] = useState(false);

  const nome = parametros.get('nome') ?? '';
  const tipoDado = lerEnum(parametros.get('tipoDado'), TIPOS_DADO);
  const pagina = lerPagina(parametros.get('page'));

  // A query rejeita nome vazio ou só com espaços (400), então esses casos não são enviados.
  const nomeEnviado = nome.trim() === '' ? undefined : nome;
  const consulta = useCampos({ nome: nomeEnviado, tipoDado, page: pagina, size: TAMANHO_PAGINA });

  function alterarFiltro(mudancas: Record<string, string | undefined>) {
    definirParametros((atual) => alterarParametros(atual, { ...mudancas, page: '1' }), { replace: true });
  }

  return (
    <Stack>
      <Group justify="space-between" align="flex-end">
        <Title order={2}>Campos</Title>
        <Button onClick={() => definirNovoAberto(true)}>Novo campo</Button>
      </Group>

      <Group align="flex-end">
        <TextInput
          label="Buscar por nome"
          placeholder="pix"
          value={nome}
          onChange={(evento) => alterarFiltro({ nome: evento.currentTarget.value })}
        />
        <NativeSelect
          label="Tipo"
          value={tipoDado ?? ''}
          data={[{ value: '', label: 'Todos os tipos' }, ...TIPOS_DADO.map((tipo) => ({ value: tipo, label: tipo }))]}
          onChange={(evento) => alterarFiltro({ tipoDado: evento.currentTarget.value })}
        />
      </Group>

      {consulta.isPending && <Loader aria-label="Carregando campos" />}

      {consulta.isError && <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />}

      {consulta.isSuccess && consulta.data.items.length === 0 && (
        <Text c="dimmed">Nenhum campo encontrado para o filtro.</Text>
      )}

      {consulta.isSuccess && consulta.data.items.length > 0 && (
        <>
          <Table striped highlightOnHover withTableBorder>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Campo</Table.Th>
                <Table.Th>Tipo</Table.Th>
                <Table.Th>Descrição base</Table.Th>
                <Table.Th>Atualizado em</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {consulta.data.items.map((campo) => (
                <Table.Tr key={campo.idCampo}>
                  <Table.Td>{campo.nomeCampo}</Table.Td>
                  <Table.Td>{campo.tipoDado}</Table.Td>
                  <Table.Td>{campo.descricaoBase ?? '—'}</Table.Td>
                  <Table.Td>{formatarDataHora(campo.dataHoraAtualizacao)}</Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>

          {consulta.data.pagination.totalPages > 1 && (
            <Pagination
              total={consulta.data.pagination.totalPages}
              value={pagina}
              onChange={(novaPagina) =>
                definirParametros((atual) => alterarParametros(atual, { page: String(novaPagina) }), { replace: true })
              }
            />
          )}
        </>
      )}

      <FormularioCampo aberto={novoAberto} aoFechar={() => definirNovoAberto(false)} />
    </Stack>
  );
}
