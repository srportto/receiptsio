import { useState } from 'react';
import { Alert, Button, Card, Group, List, Loader, Stack, Text, Title } from '@mantine/core';
import { useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { useModelo } from '../../api/consultas/modelos.ts';
import { recarregarDados } from '../../api/chaves.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { ChecklistPublicacao } from '../../componentes/ChecklistPublicacao.tsx';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { TabelaCampos, type CampoDoTemplate } from '../../componentes/TabelaCampos.tsx';
import { formatarDataHora } from '../../utilitarios/formatacao.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { DialogoClonar } from './ClonarModelo.tsx';
import { DialogoPublicar } from './PublicarModelo.tsx';

interface TemplateExibido {
  nome: string;
  situacao: string;
  campos: CampoDoTemplate[];
}

// Bloco de um template do modelo (estrutural ou variável). Ausente vira "não vinculado".
function BlocoTemplate({
  titulo,
  template,
  mostrarIndexador,
}: {
  titulo: string;
  template: TemplateExibido | null;
  mostrarIndexador: boolean;
}) {
  return (
    <Card withBorder>
      <Stack gap="xs">
        <Title order={3}>{titulo}</Title>
        {template === null ? (
          <Text c="dimmed">não vinculado</Text>
        ) : (
          <>
            <Group gap="xs">
              <Text fw={500}>{template.nome}</Text>
              <BadgeSituacao situacao={template.situacao} />
            </Group>
            <TabelaCampos
              campos={template.campos}
              mostrarIndexador={mostrarIndexador}
              rotulo={`Campos do template ${template.nome}`}
            />
          </>
        )}
      </Stack>
    </Card>
  );
}

// Tradução das violações da publicação (422): o parâmetro identifica a pré-condição, a tela mostra o texto de quem usa.
const TEXTO_VIOLACAO: Record<string, string> = {
  idTemplateEstrutural: 'falta o template estrutural',
  idTemplateVariavel: 'falta o template variável',
  'templateEstrutural.posicaoIndexador': 'falta indexador na posição 1',
};

// Erro da publicação, mostrado junto do checklist (sem sair da tela).
function ErroPublicacao({ erro }: { erro: ErroDeApi }) {
  const cliente = useQueryClient();
  const violacoes = Object.entries(erro.errosPorCampo);

  if (erro.tipo === 'validacao' && violacoes.length > 0) {
    return (
      <Alert color="red" title="Publicação recusada">
        <List>
          {violacoes.flatMap(([parametro, mensagens]) =>
            mensagens.map((mensagem) => (
              <List.Item key={`${parametro}-${mensagem}`}>{TEXTO_VIOLACAO[parametro] ?? mensagem}</List.Item>
            )),
          )}
        </List>
      </Alert>
    );
  }

  return <AvisoErroSalvar erro={erro} aoRecarregar={() => void recarregarDados(cliente)} />;
}

// Detalhe de um modelo com templates e campos. Os dados de leitura vêm da query; a command entra só nas ações
// (clonar e publicar), que buscam o ETag quando precisam.
export function DetalheModelo() {
  const { idModelo = '', versao = '' } = useParams();
  const numeroVersao = Number(versao);
  const consulta = useModelo(idModelo, numeroVersao);
  const [dialogo, definirDialogo] = useState<'clonar' | 'publicar' | null>(null);
  const [erroPublicacao, definirErroPublicacao] = useState<ErroDeApi | undefined>(undefined);

  // Sem dados, o erro troca a tela. Com dados (releitura que falhou), o conteúdo continua montado e o erro vai acima,
  // na mesma posição da árvore, para não desmontar o diálogo de clone ou de publicação que estiver aberto.
  if (consulta.data === undefined) {
    if (consulta.isError) {
      return <EstadoErro erro={consulta.error} voltarPara="/modelos" aoTentarNovamente={() => void consulta.refetch()} />;
    }
    return <Loader aria-label="Carregando modelo" />;
  }

  const modelo = consulta.data;
  const rascunho = modelo.situacao === 'RASCUNHO';
  const caminhoEdicao = `/modelos/${idModelo}/versoes/${numeroVersao}/editar`;

  return (
    <Stack>
      {consulta.isError && <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />}
      <Group justify="space-between" align="flex-start">
        <Stack gap={4}>
          <Group gap="sm">
            <Title order={2}>{`${modelo.idModelo} v${modelo.versao}`}</Title>
            <BadgeSituacao situacao={modelo.situacao} />
          </Group>
          <Text>{modelo.descricao}</Text>
          <Text size="sm" c="dimmed">
            Criado em {formatarDataHora(modelo.dataHoraCriacao)} · Atualizado em {formatarDataHora(modelo.dataHoraAtualizacao)}
          </Text>
        </Stack>

        <Group>
          {rascunho && (
            <Button component={Link} to={caminhoEdicao} variant="default">
              Editar
            </Button>
          )}
          <Button variant="default" onClick={() => definirDialogo('clonar')}>
            Clonar
          </Button>
          {rascunho && (
            <Button
              onClick={() => {
                definirErroPublicacao(undefined);
                definirDialogo('publicar');
              }}
            >
              Publicar
            </Button>
          )}
        </Group>
      </Group>

      <BlocoTemplate
        titulo="Template estrutural"
        template={modelo.templateEstrutural}
        mostrarIndexador
      />
      <BlocoTemplate titulo="Template variável" template={modelo.templateVariavel} mostrarIndexador={false} />

      {rascunho && (
        <Stack gap="xs">
          <Title order={3}>Checklist de publicação</Title>
          <ChecklistPublicacao estrutural={modelo.templateEstrutural} variavel={modelo.templateVariavel} />
          {erroPublicacao && <ErroPublicacao erro={erroPublicacao} />}
        </Stack>
      )}

      {dialogo === 'clonar' && (
        <DialogoClonar idModelo={idModelo} versao={numeroVersao} aoFechar={() => definirDialogo(null)} />
      )}
      {dialogo === 'publicar' && (
        <DialogoPublicar
          idModelo={idModelo}
          versao={numeroVersao}
          aoFechar={() => definirDialogo(null)}
          aoErro={definirErroPublicacao}
        />
      )}
    </Stack>
  );
}
