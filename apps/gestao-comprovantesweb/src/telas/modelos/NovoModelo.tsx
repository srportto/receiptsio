import { useRef, useState, type FormEvent } from 'react';
import { Alert, Anchor, Button, Group, List, Loader, Stack, Text, TextInput, Textarea, Title } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { zodResolver } from '@hookform/resolvers/zod';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { z } from 'zod';
import { useCriarModelo } from '../../api/comandos/modelos.ts';
import { useVersoesDoCodigo } from '../../api/consultas/modelos.ts';
import type { components } from '../../api/gerado/query.ts';
import type { components as ComponentesCommand } from '../../api/gerado/command.ts';
import { useIntencao } from '../../api/intencao.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { DialogoClonar } from './ClonarModelo.tsx';
import { separarErrosTemplate, type ErrosSeletor } from './errosTemplate.ts';
import { SeletorTemplate, type EscolhaTemplate } from './SeletorTemplate.tsx';

type VersaoResumo = components['schemas']['ModeloResumo'];
type CorpoCriacao = ComponentesCommand['schemas']['ModeloCriacao'];

// Espelha o contrato `ModeloCriacao`: idModelo no padrão ^[A-Z0-9_]{1,10}$ e descrição com algum caractere não branco.
// Não há campo de versão: a versão 1 é atribuída pela command.
const PADRAO_CODIGO = /^[A-Z0-9_]{1,10}$/;

const esquema = z.object({
  idModelo: z.string().regex(PADRAO_CODIGO, 'Use de 1 a 10 letras maiúsculas, números ou _, sem espaços.'),
  descricao: z
    .string()
    .trim()
    .min(1, 'Informe a descrição do modelo.')
    .max(1000, 'A descrição pode ter no máximo 1000 caracteres.'),
});

type Valores = z.infer<typeof esquema>;

// Pausa na digitação antes de conferir o código na query.
const ESPERA_CONFERENCIA_MS = 300;

// Estado da conferência do código digitado AGORA. Uma resposta só vale para o código atual: enquanto o código
// digitado difere do conferido, a tela fica "conferindo", nunca com o resultado de outro código.
type Conferencia =
  | { estado: 'invalido' }
  | { estado: 'conferindo' }
  | { estado: 'livre' }
  | { estado: 'existe'; versoes: VersaoResumo[] }
  | { estado: 'falhou' };

// O id do template só entra no envio quando a pessoa escolheu um existente (nunca null).
function idDe(escolha: EscolhaTemplate): string | undefined {
  return escolha.modo === 'usar' ? escolha.idTemplate : undefined;
}

// Corpo da criação: os ids de template só aparecem quando escolhidos; "definir depois" não manda nada.
function montarCorpo(valores: Valores, estrutural: EscolhaTemplate, variavel: EscolhaTemplate): CorpoCriacao {
  const corpo: CorpoCriacao = { idModelo: valores.idModelo, descricao: valores.descricao };
  const idEstrutural = idDe(estrutural);
  const idVariavel = idDe(variavel);
  if (idEstrutural !== undefined) corpo.idTemplateEstrutural = idEstrutural;
  if (idVariavel !== undefined) corpo.idTemplateVariavel = idVariavel;
  return corpo;
}

interface PropriedadesVersoes {
  codigo: string;
  versoes: VersaoResumo[];
  aoClonar: (versao: number) => void;
}

// Aviso de código existente, no lugar dos seletores: versões em ordem decrescente, Clonar por versão e atalho da lista.
function VersoesExistentes({ codigo, versoes, aoClonar }: PropriedadesVersoes) {
  const quantidade = versoes.length === 1 ? '1 versão' : `${versoes.length} versões`;
  return (
    <Alert color="orange" title="Modelo já existe">
      <Stack gap="sm">
        <Text size="sm">{`${codigo} já tem ${quantidade}. Clone uma delas para criar a próxima versão.`}</Text>
        <List aria-label={`Versões de ${codigo}`} spacing="xs" listStyleType="none">
          {versoes.map((versao) => (
            <List.Item key={versao.versao}>
              <Group gap="xs">
                <Text fw={500} size="sm">{`v${versao.versao}`}</Text>
                <BadgeSituacao situacao={versao.situacao} />
                <Text size="sm" c="dimmed">
                  {versao.descricao}
                </Text>
                <Button
                  type="button"
                  size="xs"
                  variant="light"
                  aria-label={`Clonar ${codigo} v${versao.versao}`}
                  onClick={() => aoClonar(versao.versao)}
                >
                  Clonar
                </Button>
              </Group>
            </List.Item>
          ))}
        </List>
        <Anchor component={Link} to={`/modelos?idModelo=${codigo}`} size="sm">
          {`Ver as versões de ${codigo} na lista`}
        </Anchor>
      </Stack>
    </Alert>
  );
}

// Tela "Novo modelo" (tarefa 5.4). Em sucesso abre o editor da versão devolvida pela API.
export function NovoModelo() {
  const navegar = useNavigate();
  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<Valores>({
    resolver: zodResolver(esquema),
    defaultValues: { idModelo: '', descricao: '' },
  });
  const criar = useCriarModelo();
  const [erroGeral, definirErroGeral] = useState<ErroDeApi | undefined>(undefined);
  // 409 da criação: a mensagem da API fica com o código que a causou, e some quando o código muda.
  const [conflito, definirConflito] = useState<{ codigo: string; erro: ErroDeApi } | undefined>(undefined);
  const [versaoParaClonar, definirVersaoParaClonar] = useState<number | null>(null);
  const [escolhaEstrutural, definirEscolhaEstrutural] = useState<EscolhaTemplate>({ modo: 'depois' });
  const [escolhaVariavel, definirEscolhaVariavel] = useState<EscolhaTemplate>({ modo: 'depois' });
  const [errosSeletor, definirErrosSeletor] = useState<ErrosSeletor>({});
  const envioEmCurso = useRef(false);

  // Valores atuais: mudança neles (ou nas escolhas de template) gera uma intenção nova; repetição sem mudança reaproveita a chave.
  const valoresAtuais = useWatch({ control });
  const codigo = valoresAtuais.idModelo ?? '';
  const intencao = useIntencao({
    ...valoresAtuais,
    idTemplateEstrutural: idDe(escolhaEstrutural),
    idTemplateVariavel: idDe(escolhaVariavel),
  });

  // Conferência: só código válido, depois da pausa na digitação. A query é chaveada pelo código conferido.
  const [codigoConferido] = useDebouncedValue(codigo, ESPERA_CONFERENCIA_MS);
  const consultaVersoes = useVersoesDoCodigo(codigoConferido, PADRAO_CODIGO.test(codigoConferido));
  let conferencia: Conferencia;
  if (!PADRAO_CODIGO.test(codigo)) {
    conferencia = { estado: 'invalido' };
  } else if (codigoConferido !== codigo || consultaVersoes.isPending) {
    conferencia = { estado: 'conferindo' };
  } else if (consultaVersoes.isError) {
    conferencia = { estado: 'falhou' };
  } else {
    const versoes = consultaVersoes.data.items
      .filter((versao) => versao.idModelo === codigo)
      .sort((a, b) => b.versao - a.versao);
    conferencia = versoes.length > 0 ? { estado: 'existe', versoes } : { estado: 'livre' };
  }

  // Guarda síncrona contra duplo clique: a segunda ação chega antes do re-render que desabilita o botão.
  // Fica no handler do evento (não no render); a guarda se solta se a validação falhar ou se a chamada terminar com erro.
  function aoEnviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    if (envioEmCurso.current) return;
    envioEmCurso.current = true;
    void handleSubmit(enviar, () => {
      envioEmCurso.current = false;
    })(evento);
  }

  function enviar(valores: Valores) {
    definirErroGeral(undefined);
    definirConflito(undefined);
    criar.mutate(
      {
        corpo: montarCorpo(valores, escolhaEstrutural, escolhaVariavel),
        chave: intencao.chave,
      },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          // Usa a versão e o endereço devolvidos pela API, não um valor fixo.
          navegar(`/modelos/${resultado.dados.idModelo}/versoes/${resultado.dados.versao}/editar`);
        },
        onError: (erro) => {
          envioEmCurso.current = false;
          if (!(erro instanceof ErroDeApi)) return;
          if (erro.tipo === 'conflito') {
            // Outra pessoa criou o código no intervalo: a conferência refaz a consulta (sem cache) e mostra as versões.
            definirConflito({ codigo: valores.idModelo, erro });
            void consultaVersoes.refetch();
            return;
          }
          const { porSeletor, geral } = separarErrosTemplate(erro, ['idModelo']);
          definirErrosSeletor(porSeletor);
          if (erro.tipo === 'validacao' && erro.errosPorCampo.idModelo) {
            setError('idModelo', { type: 'server', message: erro.errosPorCampo.idModelo.join(' ') });
          }
          definirErroGeral(geral);
        },
      },
    );
  }

  function escolherEstrutural(escolha: EscolhaTemplate) {
    definirEscolhaEstrutural(escolha);
    definirErrosSeletor((atual) => ({ ...atual, estrutural: undefined }));
  }

  function escolherVariavel(escolha: EscolhaTemplate) {
    definirEscolhaVariavel(escolha);
    definirErrosSeletor((atual) => ({ ...atual, variavel: undefined }));
  }

  const enviando = criar.isPending;

  return (
    <Stack>
      <Title order={2}>Novo modelo</Title>
      {/* Os seletores ficam dentro do formulário: Enter e as ações deles não podem enviar o modelo. */}
      <form onSubmit={aoEnviar} noValidate>
        <Stack>
          <Controller
            name="idModelo"
            control={control}
            render={({ field }) => (
              <TextInput
                maw={560}
                label="Código do modelo"
                description="Até 10 letras maiúsculas, números ou _. Ex.: COMPPIX"
                value={field.value}
                onChange={(evento) => {
                  field.onChange(evento.currentTarget.value.toUpperCase());
                  // Um aviso de conflito vale só para o código que o causou.
                  definirConflito(undefined);
                }}
                onBlur={field.onBlur}
                name={field.name}
                ref={field.ref}
                error={errors.idModelo?.message}
              />
            )}
          />
          <Textarea maw={560} label="Descrição" autosize minRows={2} error={errors.descricao?.message} {...register('descricao')} />

          {conferencia.estado === 'invalido' && (
            <Text size="sm" c="dimmed">
              Digite um código válido (de 1 a 10 letras maiúsculas, números ou _) para escolher os templates.
            </Text>
          )}

          {conferencia.estado === 'conferindo' && <Loader aria-label="Conferindo o código" />}

          {conferencia.estado === 'existe' && (
            <VersoesExistentes
              codigo={codigo}
              versoes={conferencia.versoes}
              aoClonar={(versao) => definirVersaoParaClonar(versao)}
            />
          )}

          {(conferencia.estado === 'livre' || conferencia.estado === 'falhou') && (
            <Stack gap="sm">
              {conferencia.estado === 'falhou' && (
                <Text size="sm" c="dimmed">
                  Não foi possível conferir o código agora. Os templates podem ser escolhidos mesmo assim: o envio
                  confirma se o modelo já existe.
                </Text>
              )}
              <section aria-label="Template estrutural">
                <SeletorTemplate
                  tipo="estrutural"
                  rotulo="Template estrutural"
                  valor={escolhaEstrutural}
                  aoEscolher={escolherEstrutural}
                  opcaoPadrao="depois"
                  erro={errosSeletor.estrutural}
                  desabilitado={enviando}
                />
              </section>
              <section aria-label="Template variável">
                <SeletorTemplate
                  tipo="variavel"
                  rotulo="Template variável"
                  valor={escolhaVariavel}
                  aoEscolher={escolherVariavel}
                  opcaoPadrao="depois"
                  erro={errosSeletor.variavel}
                  desabilitado={enviando}
                />
              </section>
            </Stack>
          )}

          {conflito !== undefined && conflito.codigo === codigo && (
            <Alert color="orange" title={conflito.erro.titulo}>
              <Text size="sm">{conflito.erro.detalhe ?? conflito.erro.titulo}</Text>
            </Alert>
          )}

          {/* Repetir usa a mesma Idempotency-Key enquanto os dados não mudarem (ver useIntencao). */}
          {erroGeral && (
            <AvisoErroSalvar erro={erroGeral} aoTentarNovamente={() => void handleSubmit(enviar)()} />
          )}

          <Group justify="flex-end">
            <Button type="submit" loading={enviando} disabled={conferencia.estado === 'existe'}>
              Criar modelo
            </Button>
          </Group>
        </Stack>
      </form>

      {versaoParaClonar !== null && (
        <DialogoClonar idModelo={codigo} versao={versaoParaClonar} aoFechar={() => definirVersaoParaClonar(null)} />
      )}
    </Stack>
  );
}
