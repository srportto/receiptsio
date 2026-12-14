import { Anchor, Group, Loader, NativeSelect, Pagination, SegmentedControl, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { Link, useSearchParams } from 'react-router';
import { useTemplates } from '../../api/consultas/templates.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { formatarDataHora, rotuloUso } from '../../utilitarios/formatacao.ts';
import {
  alterarParametros,
  lerEnum,
  lerPagina,
  SITUACOES_TEMPLATE,
  TIPOS_TEMPLATE,
  type TipoTemplateUrl,
} from '../../utilitarios/parametros.ts';

const TAMANHO_PAGINA = 20;

// Lista dos templates dos dois tipos. Tipo, situação, nome e página ficam na URL.
export function ListaTemplates() {
  const [parametros, definirParametros] = useSearchParams();

  const tipo: TipoTemplateUrl = lerEnum(parametros.get('tipo'), TIPOS_TEMPLATE) ?? 'estrutural';
  const situacao = lerEnum(parametros.get('situacao'), SITUACOES_TEMPLATE);
  const nome = parametros.get('nome') ?? '';
  const pagina = lerPagina(parametros.get('page'));

  const consulta = useTemplates(tipo, {
    situacao,
    nome: nome.trim() === '' ? undefined : nome,
    page: pagina,
    size: TAMANHO_PAGINA,
  });

  function alterarFiltro(mudancas: Record<string, string | undefined>) {
    definirParametros((atual) => alterarParametros(atual, { ...mudancas, page: '1' }), { replace: true });
  }

  return (
    <Stack>
      <Title order={2}>Templates</Title>

      <Group align="flex-end">
        <SegmentedControl
          data={[
            { label: 'Estruturais', value: 'estrutural' },
            { label: 'Variáveis', value: 'variavel' },
          ]}
          value={tipo}
          onChange={(valor) => alterarFiltro({ tipo: valor })}
        />
        <NativeSelect
          label="Situação"
          value={situacao ?? ''}
          data={[{ value: '', label: 'Todas' }, ...SITUACOES_TEMPLATE.map((item) => ({ value: item, label: item }))]}
          onChange={(evento) => alterarFiltro({ situacao: evento.currentTarget.value })}
        />
        <TextInput
          label="Buscar por nome"
          value={nome}
          onChange={(evento) => alterarFiltro({ nome: evento.currentTarget.value })}
        />
      </Group>

      {consulta.isPending && <Loader aria-label="Carregando templates" />}

      {consulta.isError && <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />}

      {consulta.isSuccess && consulta.data.items.length === 0 && (
        <Text c="dimmed">Nenhum template encontrado para o filtro.</Text>
      )}

      {consulta.isSuccess && consulta.data.items.length > 0 && (
        <>
          <Table striped highlightOnHover withTableBorder>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Nome</Table.Th>
                <Table.Th>Situação</Table.Th>
                <Table.Th>Campos</Table.Th>
                <Table.Th>Uso</Table.Th>
                <Table.Th>Atualizado em</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {consulta.data.items.map((template) => (
                <Table.Tr key={template.idTemplate}>
                  <Table.Td>
                    <Anchor component={Link} to={`/templates/${tipo}/${template.idTemplate}`}>
                      {template.nome}
                    </Anchor>
                  </Table.Td>
                  <Table.Td>
                    <BadgeSituacao situacao={template.situacao} />
                  </Table.Td>
                  <Table.Td>{template.quantidadeCampos}</Table.Td>
                  <Table.Td>{rotuloUso(template.quantidadeModelosQueUsam)}</Table.Td>
                  <Table.Td>{formatarDataHora(template.dataHoraAtualizacao)}</Table.Td>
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
    </Stack>
  );
}
