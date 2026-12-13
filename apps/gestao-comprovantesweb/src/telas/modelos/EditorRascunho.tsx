import { useEffect, useState } from 'react';
import { Alert, Anchor, Button, Card, Group, Loader, Stack, Text, TextInput, Textarea, Title } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { Link, useParams } from 'react-router';
import { z } from 'zod';
import { useAlterarModelo, useModeloEditavel } from '../../api/comandos/modelos.ts';
import { useAlterarTemplate, useTemplateEditavel } from '../../api/comandos/templates.ts';
import { useModelo } from '../../api/consultas/modelos.ts';
import { recarregarDados, removerEditaveis, type TipoTemplate } from '../../api/chaves.ts';
import type { components } from '../../api/gerado/command.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { ChecklistPublicacao } from '../../componentes/ChecklistPublicacao.tsx';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { EditorListaCampos } from './EditorListaCampos.tsx';
import { ModalTemplate, esquemaTemplate } from './ModalTemplate.tsx';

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

  if (consulta.isError) {
    return <EstadoErro erro={consulta.error} voltarPara="/modelos" aoTentarNovamente={() => void consulta.refetch()} />;
  }

  const { dados: modelo, etag } = consulta.data;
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

  return <ConteudoEditor idModelo={idModelo} versao={numeroVersao} modelo={modelo} etag={etag} />;
}

interface PropriedadesConteudo {
  idModelo: string;
  versao: number;
  modelo: ModeloComando;
  etag: string;
}

interface Pendencia {
  tipo: TipoTemplate;
  idTemplate: string;
  nome: string;
}

// Conteúdo do editor de um rascunho já carregado.
function ConteudoEditor({ idModelo, versao, modelo, etag }: PropriedadesConteudo) {
  const cliente = useQueryClient();
  const consultaModelo = useModelo(idModelo, versao);
  const vincular = useAlterarModelo();
  const [pendencia, definirPendencia] = useState<Pendencia | null>(null);
  const [erroVinculo, definirErroVinculo] = useState<ErroDeApi | undefined>(undefined);
  const [criando, definirCriando] = useState<TipoTemplate | null>(null);

  // Recarrega os GET editáveis (command, com ETag). Os textos digitados continuam nos formulários.
  // Decisão de design ("mantém o digitado"): depois do Recarregar o ETag novo passa a valer para o próximo salvamento,
  // e o texto digitado continua. O formulário não é reinicializado com o valor do servidor, então quem salvar de novo
  // sobrescreve a alteração de outra pessoa: é escolha consciente de quem digitou, feita depois do aviso de 412.
  function recarregar() {
    void recarregarDados(cliente);
  }

  // Só o PATCH de vínculo é repetido: o template já foi criado (design D8).
  function vincularTemplate(tipo: TipoTemplate, idTemplate: string) {
    definirErroVinculo(undefined);
    vincular.mutate(
      {
        idModelo,
        versao,
        etag,
        corpo: tipo === 'estrutural' ? { idTemplateEstrutural: idTemplate } : { idTemplateVariavel: idTemplate },
      },
      {
        onSuccess: () => definirPendencia(null),
        onError: (falha) => {
          if (falha instanceof ErroDeApi) definirErroVinculo(falha);
        },
      },
    );
  }

  return (
    <Stack>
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
        aoRecarregar={recarregar}
      />

      <BlocoTemplate
        tipo="estrutural"
        rotulo="Template estrutural"
        idModelo={idModelo}
        versao={versao}
        idTemplate={modelo.idTemplateEstrutural}
        pendencia={pendencia?.tipo === 'estrutural' ? pendencia : null}
        erroVinculo={pendencia?.tipo === 'estrutural' ? erroVinculo : undefined}
        aoCriar={() => definirCriando('estrutural')}
        aoVincular={() => pendencia && vincularTemplate('estrutural', pendencia.idTemplate)}
        aoRecarregar={recarregar}
      />
      <BlocoTemplate
        tipo="variavel"
        rotulo="Template variável"
        idModelo={idModelo}
        versao={versao}
        idTemplate={modelo.idTemplateVariavel}
        pendencia={pendencia?.tipo === 'variavel' ? pendencia : null}
        erroVinculo={pendencia?.tipo === 'variavel' ? erroVinculo : undefined}
        aoCriar={() => definirCriando('variavel')}
        aoVincular={() => pendencia && vincularTemplate('variavel', pendencia.idTemplate)}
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

      {criando !== null && (
        <ModalTemplate
          tipo={criando}
          aoFechar={() => definirCriando(null)}
          aoCriado={(idTemplate, nome) => {
            // Template criado (POST 201): agora o PATCH de vínculo. Se ele falhar, fica a ação "Vincular".
            definirPendencia({ tipo: criando, idTemplate, nome });
            vincularTemplate(criando, idTemplate);
          }}
        />
      )}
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
  aoRecarregar: () => void;
}

// Descrição do modelo: PATCH com If-Match do ETag atual. O ETag devolvido substitui o anterior no cache.
function FormularioDescricao({ idModelo, versao, etag, descricaoInicial, aoRecarregar }: PropriedadesDescricao) {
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
            <Button type="submit" loading={alterar.isPending}>
              Salvar descrição
            </Button>
          </Group>
        </Stack>
      </form>
    </Card>
  );
}

interface PropriedadesBloco {
  tipo: TipoTemplate;
  rotulo: string;
  idModelo: string;
  versao: number;
  idTemplate: string | null;
  pendencia: Pendencia | null;
  erroVinculo: ErroDeApi | undefined;
  aoCriar: () => void;
  aoVincular: () => void;
  aoRecarregar: () => void;
}

// Bloco de um template do modelo: vinculado (editável se rascunho), criado sem vínculo ou ausente.
function BlocoTemplate({
  tipo,
  rotulo,
  idModelo,
  versao,
  idTemplate,
  pendencia,
  erroVinculo,
  aoCriar,
  aoVincular,
  aoRecarregar,
}: PropriedadesBloco) {
  return (
    <Card withBorder component="section" aria-label={rotulo}>
      <Stack gap="sm">
        <Title order={3}>{rotulo}</Title>
        {idTemplate !== null ? (
          <TemplateVinculado
            tipo={tipo}
            idModelo={idModelo}
            versao={versao}
            idTemplate={idTemplate}
            aoRecarregar={aoRecarregar}
          />
        ) : pendencia !== null ? (
          <Stack gap="xs">
            <Alert color="orange" title="Template criado, mas não vinculado">
              <Group justify="space-between" align="center">
                <Text size="sm">
                  {`O template ${pendencia.nome} foi criado, mas ainda não está vinculado a este modelo. Vincular repete só a ligação: nenhum template novo é criado.`}
                </Text>
                <Button size="xs" variant="light" onClick={aoVincular}>
                  Vincular
                </Button>
              </Group>
            </Alert>
            {erroVinculo && <AvisoErroSalvar erro={erroVinculo} aoRecarregar={aoRecarregar} aoTentarNovamente={aoVincular} />}
          </Stack>
        ) : (
          <Stack gap="xs" align="flex-start">
            <Text c="dimmed">não vinculado</Text>
            <Button variant="default" onClick={aoCriar}>
              {`Criar ${rotulo.toLowerCase()}`}
            </Button>
          </Stack>
        )}
      </Stack>
    </Card>
  );
}

interface PropriedadesVinculado {
  tipo: TipoTemplate;
  idModelo: string;
  versao: number;
  idTemplate: string;
  aoRecarregar: () => void;
}

// Template vinculado: rascunho pode ser renomeado e ter a lista de campos editada (4.3);
// publicado fica somente leitura, com a orientação de clonar.
function TemplateVinculado({ tipo, idModelo, versao, idTemplate, aoRecarregar }: PropriedadesVinculado) {
  const consulta = useTemplateEditavel(tipo, idTemplate);

  if (consulta.isPending) {
    return <Loader aria-label="Carregando template" />;
  }

  if (consulta.isError) {
    return <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />;
  }

  const { dados: template, etag } = consulta.data;
  if (template.situacao !== 'RASCUNHO') {
    return (
      <Stack gap="xs">
        <Group gap="xs">
          <Text fw={500}>{template.nome}</Text>
          <BadgeSituacao situacao={template.situacao} />
        </Group>
        <Alert color="blue" title="Somente leitura">
          Este template está publicado: clone o modelo ou crie outro template para alterar os campos.
        </Alert>
        {template.campos.length > 0 && (
          <Text size="sm">{`Campos: ${template.campos.map((campo) => campo.nomeCampo).join(', ')}`}</Text>
        )}
      </Stack>
    );
  }

  return (
    <Stack gap="sm">
      <FormularioRenomear
        tipo={tipo}
        idTemplate={idTemplate}
        nome={template.nome}
        descricao={template.descricao}
        etag={etag}
        aoRecarregar={aoRecarregar}
      />
      <EditorListaCampos
        tipo={tipo}
        idModelo={idModelo}
        versao={versao}
        idTemplate={idTemplate}
        etag={etag}
        campos={template.campos}
        aoRecarregar={aoRecarregar}
      />
    </Stack>
  );
}

interface PropriedadesRenomear {
  tipo: TipoTemplate;
  idTemplate: string;
  nome: string;
  descricao: string | null;
  etag: string;
  aoRecarregar: () => void;
}

// Renomear template e alterar a descrição enquanto RASCUNHO: PATCH com If-Match do ETag do template.
function FormularioRenomear({ tipo, idTemplate, nome, descricao, etag, aoRecarregar }: PropriedadesRenomear) {
  const formulario = useForm<z.infer<typeof esquemaTemplate>>({
    resolver: zodResolver(esquemaTemplate),
    defaultValues: { nome, descricao: descricao ?? '' },
  });
  const alterar = useAlterarTemplate(tipo);
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const { errors } = formulario.formState;

  function enviar(dados: z.infer<typeof esquemaTemplate>) {
    definirErro(undefined);
    alterar.mutate(
      {
        idTemplate,
        etag,
        corpo: { nome: dados.nome, descricao: dados.descricao === '' ? null : dados.descricao },
      },
      {
        onError: (falha) => {
          if (falha instanceof ErroDeApi) definirErro(falha);
        },
      },
    );
  }

  return (
    <form onSubmit={formulario.handleSubmit(enviar)} noValidate>
      <Stack gap="sm">
        <TextInput label="Nome do template" error={errors.nome?.message} {...formulario.register('nome')} />
        <Textarea
          label="Descrição do template"
          autosize
          minRows={2}
          error={errors.descricao?.message}
          {...formulario.register('descricao')}
        />
        {erro && <AvisoErroSalvar erro={erro} aoRecarregar={aoRecarregar} aoTentarNovamente={() => void formulario.handleSubmit(enviar)()} />}
        <Group justify="flex-end">
          <Button type="submit" variant="light" loading={alterar.isPending}>
            Salvar nome e descrição
          </Button>
        </Group>
      </Stack>
    </form>
  );
}
