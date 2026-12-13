import { Anchor, Button, Group, Loader, Pagination, SegmentedControl, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useModelos } from '../../api/consultas/modelos.ts';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { formatarDataHora } from '../../utilitarios/formatacao.ts';
import { alterarParametros, lerEnum, lerPagina, SITUACOES_MODELO } from '../../utilitarios/parametros.ts';

const TAMANHO_PAGINA = 20;

const OPCOES_SITUACAO = [
  { label: 'Todos', value: 'TODOS' },
  { label: 'Rascunhos', value: 'RASCUNHO' },
  { label: 'Ativos', value: 'ATIVO' },
  { label: 'Inativos', value: 'INATIVO' },
];

// Lista paginada de modelos. Filtros e página ficam na URL (`situacao`, `idModelo`, `page`).
export function ListaModelos() {
  const [parametros, definirParametros] = useSearchParams();
  const navegar = useNavigate();

  const situacao = lerEnum(parametros.get('situacao'), SITUACOES_MODELO);
  const idModelo = parametros.get('idModelo') ?? '';
  const pagina = lerPagina(parametros.get('page'));

  const consulta = useModelos({
    situacao,
    idModelo: idModelo === '' ? undefined : idModelo,
    page: pagina,
    size: TAMANHO_PAGINA,
  });

  // Mudar um filtro volta para a primeira página, como em qualquer lista filtrada.
  function alterarFiltro(mudancas: Record<string, string | undefined>) {
    definirParametros((atual) => alterarParametros(atual, { ...mudancas, page: '1' }), { replace: true });
  }

  return (
    <Stack>
      <Group justify="space-between" align="flex-end">
        <Title order={2}>Modelos</Title>
        <Button component={Link} to="/modelos/novo">
          Novo modelo
        </Button>
      </Group>

      <Group align="flex-end">
        <SegmentedControl
          data={OPCOES_SITUACAO}
          value={situacao ?? 'TODOS'}
          onChange={(valor) => alterarFiltro({ situacao: valor === 'TODOS' ? undefined : valor })}
        />
        <TextInput
          label="Buscar por idModelo"
          placeholder="COMPPIX"
          value={idModelo}
          onChange={(evento) => alterarFiltro({ idModelo: evento.currentTarget.value.toUpperCase() })}
        />
      </Group>

      {consulta.isPending && <Loader aria-label="Carregando modelos" />}

      {consulta.isError && (
        <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />
      )}

      {consulta.isSuccess && consulta.data.items.length === 0 && (
        <Text c="dimmed">Nenhum modelo encontrado para o filtro.</Text>
      )}

      {consulta.isSuccess && consulta.data.items.length > 0 && (
        <>
          <Table striped highlightOnHover withTableBorder>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>idModelo</Table.Th>
                <Table.Th>Versão</Table.Th>
                <Table.Th>Descrição</Table.Th>
                <Table.Th>Situação</Table.Th>
                <Table.Th>Atualizado em</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {consulta.data.items.map((modelo) => {
                const caminho = `/modelos/${modelo.idModelo}/versoes/${modelo.versao}`;
                return (
                  <Table.Tr key={`${modelo.idModelo}-${modelo.versao}`} style={{ cursor: 'pointer' }} onClick={() => navegar(caminho)}>
                    <Table.Td>
                      <Anchor component={Link} to={caminho} onClick={(evento) => evento.stopPropagation()}>
                        {modelo.idModelo}
                      </Anchor>
                    </Table.Td>
                    <Table.Td>{modelo.versao}</Table.Td>
                    <Table.Td>{modelo.descricao}</Table.Td>
                    <Table.Td>
                      <BadgeSituacao situacao={modelo.situacao} />
                    </Table.Td>
                    <Table.Td>{formatarDataHora(modelo.dataHoraAtualizacao)}</Table.Td>
                  </Table.Tr>
                );
              })}
            </Table.Tbody>
          </Table>

          {consulta.data.pagination.totalPages > 1 && (
            <Pagination
              total={consulta.data.pagination.totalPages}
              value={pagina}
              onChange={(novaPagina) => definirParametros((atual) => alterarParametros(atual, { page: String(novaPagina) }), { replace: true })}
            />
          )}
        </>
      )}
    </Stack>
  );
}
