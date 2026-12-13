import { Alert, Anchor, Card, Group, Loader, Stack, Text, Title } from '@mantine/core';
import { Link, useParams } from 'react-router';
import { useTemplate } from '../../api/consultas/templates.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { TabelaCampos } from '../../componentes/TabelaCampos.tsx';
import { formatarDataHora } from '../../utilitarios/formatacao.ts';
import { lerEnum, TIPOS_TEMPLATE } from '../../utilitarios/parametros.ts';

// Detalhe de um template com os campos e os modelos que o usam (query).
export function DetalheTemplate() {
  const { tipo: tipoTexto = '', idTemplate = '' } = useParams();
  const tipo = lerEnum(tipoTexto, TIPOS_TEMPLATE);
  // Tipo desconhecido na URL: não há o que consultar, então a tela trata como não encontrado.
  const consulta = useTemplate(tipo ?? 'estrutural', idTemplate);

  if (tipo === undefined) {
    const naoEncontrado = new ErroDeApi({ status: 404, titulo: 'Template não encontrado', errosPorCampo: {}, tipo: 'naoEncontrado' });
    return <EstadoErro erro={naoEncontrado} voltarPara="/templates" />;
  }

  if (consulta.isPending) {
    return <Loader aria-label="Carregando template" />;
  }

  if (consulta.isError) {
    return <EstadoErro erro={consulta.error} voltarPara="/templates" aoTentarNovamente={() => void consulta.refetch()} />;
  }

  const template = consulta.data;
  const usadoPor = template.modelosQueUsam;

  return (
    <Stack>
      <Group gap="sm">
        <Title order={2}>{template.nome}</Title>
        <BadgeSituacao situacao={template.situacao} />
      </Group>
      {template.descricao && <Text>{template.descricao}</Text>}
      <Text size="sm" c="dimmed">
        Criado em {formatarDataHora(template.dataHoraCriacao)} · Atualizado em {formatarDataHora(template.dataHoraAtualizacao)}
      </Text>

      <Title order={3}>Campos</Title>
      <TabelaCampos
        campos={template.campos}
        mostrarIndexador={tipo === 'estrutural'}
        rotulo={`Campos do template ${template.nome}`}
      />

      <Card withBorder>
        <Stack gap="xs">
          <Title order={3}>Usado por</Title>
          {usadoPor.length === 0 ? (
            <Text c="dimmed">não usado por nenhum modelo</Text>
          ) : (
            <Stack gap={4}>
              {usadoPor.map((modelo) => (
                <Anchor
                  key={`${modelo.idModelo}-${modelo.versao}`}
                  component={Link}
                  to={`/modelos/${modelo.idModelo}/versoes/${modelo.versao}`}
                >
                  {`${modelo.idModelo} v${modelo.versao} (${modelo.situacao === 'ATIVO' ? 'Ativo' : modelo.situacao === 'INATIVO' ? 'Inativo' : 'Rascunho'})`}
                </Anchor>
              ))}
            </Stack>
          )}
          {template.modelosQueUsamTruncado && (
            <Alert color="yellow" title="Lista truncada">
              Há mais de 200 modelos que usam este template; a lista mostra só os primeiros.
            </Alert>
          )}
        </Stack>
      </Card>
    </Stack>
  );
}
