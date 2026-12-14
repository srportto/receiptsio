import { useEffect, useRef, useState } from 'react';
import { Anchor, Button, Card, Group, Loader, Stack, Text, TextInput, Title, Alert } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { Link, useParams } from 'react-router';
import { z } from 'zod';
import { useAlterarModelo, useAlterarModeloEmCurso, useModeloEditavel } from '../../api/comandos/modelos.ts';
import { useModelo } from '../../api/consultas/modelos.ts';
import { chaves, recarregarDados, removerEditaveis, type TipoTemplate } from '../../api/chaves.ts';
import type { components } from '../../api/gerado/command.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { ChecklistPublicacao } from '../../componentes/ChecklistPublicacao.tsx';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { BlocoTemplate, type ContextoVinculo, type Pendencia } from './BlocoTemplate.tsx';

type ModeloComando = components['schemas']['Modelo'];

// Editor do rascunho (tarefa 4.2). Dados de edição e ETag vêm da command; o checklist usa a query.
export function EditorRascunho() {
  const { idModelo = '', versao = '' } = useParams();
  const numeroVersao = Number(versao);
  const cliente = useQueryClient();
  const consulta = useModeloEditavel(idModelo, numeroVersao);

  // Ao sair do editor, as leituras editáveis saem do cache: quem reabrir relê a command (ETag e situação atuais),
  // em vez de mostrar um rascunho que outro modelo pode ter publicado no meio tempo (design D6).
  // Os setQueryData do clone e do novo modelo são feitos antes de o editor montar e continuam valendo.
  useEffect(() => () => removerEditaveis(cliente), [cliente]);

  if (consulta.isPending) {
    return <Loader aria-label="Carregando rascunho" />;
  }

  // Sem dados (primeira leitura falhou) não há o que mostrar: o erro ocupa a tela. Com dados, uma releitura que falhou
  // não desmonta os formulários: o erro aparece acima deles (ver ConteudoEditor).
  const dados = consulta.data;
  if (dados === undefined) {
    return <EstadoErro erro={consulta.error} voltarPara="/modelos" aoTentarNovamente={() => void consulta.refetch()} />;
  }

  const { dados: modelo, etag } = dados;
  if (modelo.situacao !== 'RASCUNHO') {
    return (
      <Alert color="orange" title="Somente leitura">
        <Stack gap="xs">
          <Text size="sm">{`Somente rascunhos podem ser editados. Esta versão está ${modelo.situacao}.`}</Text>
          <Anchor component={Link} to={`/modelos/${idModelo}/versoes/${numeroVersao}`} size="sm">
            Voltar para o detalhe
          </Anchor>
        </Stack>
      </Alert>
    );
  }

  return (
    <ConteudoEditor
      idModelo={idModelo}
      versao={numeroVersao}
      modelo={modelo}
      etag={etag}
      erroLeitura={consulta.isError ? consulta.error : null}
      aoTentarNovamente={() => void consulta.refetch()}
    />
  );
}

interface PropriedadesConteudo {
  idModelo: string;
  versao: number;
  modelo: ModeloComando;
  etag: string;
  // Falha da última releitura do modelo (os dados anteriores continuam na tela); null quando não há falha.
  erroLeitura: unknown;
  aoTentarNovamente: () => void;
}

// Conteúdo do editor de um rascunho já carregado.
function ConteudoEditor({ idModelo, versao, modelo, etag, erroLeitura, aoTentarNovamente }: PropriedadesConteudo) {
  const cliente = useQueryClient();
  const consultaModelo = useModelo(idModelo, versao);
  const vincular = useAlterarModelo();
  // Vínculos e descrição usam o mesmo ETag do modelo: enquanto um PATCH estiver em curso, o resto fica desabilitado.
  const emAndamento = useAlterarModeloEmCurso();
  // Falhas de vínculo por tipo: falhar num bloco não apaga a pendência do outro.
  const [pendencias, definirPendencias] = useState<Partial<Record<TipoTemplate, Pendencia>>>({});

  // Template vinculado por tipo na renderização anterior. Quando o vínculo muda (troca, desvinculação, ou Recarregar
  // com mudança feita por outra pessoa), o anterior sai do cache de edição só DEPOIS de sair da tela: o observador dele já
  // foi desmontado, então a remoção não dispara releitura. Voltar a ele relê a command, com o ETag e o conteúdo atuais
  // (design D9). Sem limpeza de efeito: a montagem dupla do StrictMode não cancela leitura alguma.
  const vinculadosAnteriores = useRef({ estrutural: modelo.idTemplateEstrutural, variavel: modelo.idTemplateVariavel });
  useEffect(() => {
    const atuais = { estrutural: modelo.idTemplateEstrutural, variavel: modelo.idTemplateVariavel };
    for (const tipo of ['estrutural', 'variavel'] as const) {
      const anterior = vinculadosAnteriores.current[tipo];
      if (anterior !== null && anterior !== atuais[tipo]) {
        cliente.removeQueries({ queryKey: chaves.templateEditavel(tipo, anterior) });
      }
    }
    vinculadosAnteriores.current = atuais;
  }, [cliente, modelo.idTemplateEstrutural, modelo.idTemplateVariavel]);

  // Recarrega os GET editáveis (command, com ETag). Os textos digitados continuam nos formulários.
  // Decisão de design ("mantém o digitado"): depois do Recarregar o ETag novo passa a valer para o próximo salvamento,
  // e o texto digitado continua. O formulário não é reinicializado com o valor do servidor, então quem salvar de novo
  // sobrescreve a alteração de outra pessoa: é escolha consciente de quem digitou, feita depois do aviso de 412.
  function recarregar() {
    void recarregarDados(cliente);
  }

  // Envia o vínculo com o ETag atual do modelo (alvo nulo = desvincular). Só o PATCH é repetido: o template já existe.
  function vincularTemplate(tipo: TipoTemplate, alvo: string | null, contexto: ContextoVinculo) {
    const corpo = tipo === 'estrutural' ? { idTemplateEstrutural: alvo } : { idTemplateVariavel: alvo };
    vincular.mutate(
      { idModelo, versao, etag, corpo },
      {
        onSuccess: () => definirPendencias((atuais) => ({ ...atuais, [tipo]: undefined })),
        onError: (falha) => {
          if (falha instanceof ErroDeApi) {
            definirPendencias((atuais) => ({ ...atuais, [tipo]: { alvo, ...contexto, erro: falha } }));
          }
        },
      },
    );
  }

  return (
    <Stack>
      {erroLeitura !== null && <EstadoErro erro={erroLeitura} aoTentarNovamente={aoTentarNovamente} />}
      <Group justify="space-between" align="flex-start">
        <Stack gap={4}>
          <Title order={2}>{`${modelo.idModelo} v${modelo.versao}`}</Title>
          <Text size="sm" c="dimmed">
            Rascunho em edição
          </Text>
        </Stack>
        <Button component={Link} to={`/modelos/${idModelo}/versoes/${versao}`} variant="default">
          Ver detalhe
        </Button>
      </Group>

      <FormularioDescricao
        idModelo={idModelo}
        versao={versao}
        etag={etag}
        descricaoInicial={modelo.descricao}
        desabilitado={emAndamento}
        aoRecarregar={recarregar}
      />

      <BlocoTemplate
        tipo="estrutural"
        idModelo={idModelo}
        versao={versao}
        idTemplate={modelo.idTemplateEstrutural}
        pendencia={pendencias.estrutural ?? null}
        emAndamento={emAndamento}
        aoVincular={(alvo, contexto) => vincularTemplate('estrutural', alvo, contexto)}
        aoRecarregar={recarregar}
      />
      <BlocoTemplate
        tipo="variavel"
        idModelo={idModelo}
        versao={versao}
        idTemplate={modelo.idTemplateVariavel}
        pendencia={pendencias.variavel ?? null}
        emAndamento={emAndamento}
        aoVincular={(alvo, contexto) => vincularTemplate('variavel', alvo, contexto)}
        aoRecarregar={recarregar}
      />

      <Card withBorder>
        <Stack gap="xs">
          <Title order={3}>Checklist de publicação</Title>
          {consultaModelo.isError && (
            <EstadoErro erro={consultaModelo.error} aoTentarNovamente={() => void consultaModelo.refetch()} />
          )}
          {consultaModelo.data && (
            <ChecklistPublicacao
              estrutural={consultaModelo.data.templateEstrutural}
              variavel={consultaModelo.data.templateVariavel}
            />
          )}
        </Stack>
      </Card>
    </Stack>
  );
}

const esquemaDescricao = z.object({
  descricao: z
    .string()
    .trim()
    .min(1, 'Informe a descrição do modelo.')
    .max(1000, 'A descrição pode ter no máximo 1000 caracteres.'),
});

interface PropriedadesDescricao {
  idModelo: string;
  versao: number;
  etag: string;
  descricaoInicial: string;
  desabilitado: boolean;
  aoRecarregar: () => void;
}

// Descrição do modelo: PATCH com If-Match do ETag atual. O ETag devolvido substitui o anterior no cache.
function FormularioDescricao({ idModelo, versao, etag, descricaoInicial, desabilitado, aoRecarregar }: PropriedadesDescricao) {
  const formulario = useForm<z.infer<typeof esquemaDescricao>>({
    resolver: zodResolver(esquemaDescricao),
    defaultValues: { descricao: descricaoInicial },
  });
  const alterar = useAlterarModelo();
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);

  function enviar(dados: z.infer<typeof esquemaDescricao>) {
    definirErro(undefined);
    alterar.mutate(
      { idModelo, versao, etag, corpo: { descricao: dados.descricao } },
      {
        onError: (falha) => {
          if (falha instanceof ErroDeApi) definirErro(falha);
        },
      },
    );
  }

  return (
    <Card withBorder>
      <form onSubmit={formulario.handleSubmit(enviar)} noValidate>
        <Stack gap="sm">
          <Title order={3}>Descrição do modelo</Title>
          <TextInput
            label="Descrição do modelo"
            error={formulario.formState.errors.descricao?.message}
            {...formulario.register('descricao')}
          />
          {erro && <AvisoErroSalvar erro={erro} aoRecarregar={aoRecarregar} aoTentarNovamente={() => void formulario.handleSubmit(enviar)()} />}
          <Group justify="flex-end">
            <Button type="submit" loading={alterar.isPending} disabled={desabilitado}>
              Salvar descrição
            </Button>
          </Group>
        </Stack>
      </form>
    </Card>
  );
}
