import { useEffect, useState } from 'react';
import { Alert, Button, Card, Checkbox, Group, Modal, NativeSelect, Stack, Text, TextInput, Textarea, Title } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useFieldArray, useForm, useWatch } from 'react-hook-form';
import { useBlocker } from 'react-router';
import { z } from 'zod';
import { useEscritaTemplateEmCurso, useSubstituirCampos } from '../../api/comandos/templates.ts';
import type { TipoTemplate } from '../../api/chaves.ts';
import { useCampos, type FiltrosCampos } from '../../api/consultas/campos.ts';
import { useTemplate } from '../../api/consultas/templates.ts';
import type { components } from '../../api/gerado/command.ts';
import { ErroDeApi, rotuloCaminho } from '../../api/problema.ts';
import { TIPOS_DADO } from '../../utilitarios/parametros.ts';
import { FormularioCampo } from '../campos/FormularioCampo.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';

type CampoEditavel = components['schemas']['CampoEstrutural'] | components['schemas']['CampoVariavel'];

// Linha editável. `posicaoIndexador` é texto ('' = nenhum) para o Select nativo; só vale no estrutural.
const esquemaLinha = z.object({
  idCampo: z.number(),
  nomeCampo: z.string(),
  tipoDado: z.string(),
  aceitaNuloVazio: z.boolean(),
  posicaoIndexador: z.string(),
  descricaoCampoTemplate: z.string().max(1000, 'A descrição pode ter no máximo 1000 caracteres.'),
});

// Regras do contrato validadas na tela antes do envio (a API continua sendo a autoridade).
const esquemaLista = z
  .object({
    campos: z.array(esquemaLinha).max(200, 'A lista pode ter no máximo 200 campos.'),
  })
  .superRefine((valor, ctx) => {
    valor.campos.forEach((linha, indice) => {
      const anteriores = valor.campos.slice(0, indice);
      if (anteriores.some((outra) => outra.idCampo === linha.idCampo)) {
        ctx.addIssue({ code: 'custom', path: ['campos', indice, 'idCampo'], message: 'Este campo já está na lista.' });
      }
      if (linha.posicaoIndexador === '') return;
      if (linha.aceitaNuloVazio) {
        ctx.addIssue({
          code: 'custom',
          path: ['campos', indice, 'aceitaNuloVazio'],
          message: 'Campo indexador não pode aceitar nulo ou vazio.',
        });
      }
      if (anteriores.some((outra) => outra.posicaoIndexador === linha.posicaoIndexador)) {
        ctx.addIssue({
          code: 'custom',
          path: ['campos', indice, 'posicaoIndexador'],
          message: 'Esta posição de indexador já está em outra linha.',
        });
      }
    });
  });

type Valores = z.infer<typeof esquemaLista>;
type Linha = Valores['campos'][number];

// Campos de uma linha que a tela exibe. Erro da API nesses caminhos vai para a linha; o resto vai para o aviso geral.
type CampoVisivel = 'idCampo' | 'posicaoIndexador' | 'aceitaNuloVazio' | 'descricaoCampoTemplate';
const CAMINHO_VISIVEL = /^campos\.\d+\.(idCampo|posicaoIndexador|aceitaNuloVazio|descricaoCampoTemplate)$/;

function ehCaminhoVisivel(caminho: string): caminho is `campos.${number}.${CampoVisivel}` {
  return CAMINHO_VISIVEL.test(caminho);
}

// Posição do indexador como texto; vazio quando o campo não é indexador (ou no variável).
function posicaoDe(campo: CampoEditavel): string {
  return 'posicaoIndexador' in campo && campo.posicaoIndexador !== null ? String(campo.posicaoIndexador) : '';
}

function paraValores(campos: CampoEditavel[]): Valores {
  return {
    campos: campos.map((campo) => ({
      idCampo: campo.idCampo,
      nomeCampo: campo.nomeCampo,
      tipoDado: campo.tipoDado,
      aceitaNuloVazio: campo.aceitaNuloVazio,
      posicaoIndexador: posicaoDe(campo),
      descricaoCampoTemplate: campo.descricaoCampoTemplate ?? '',
    })),
  };
}

// Corpo do PUT: a lista inteira, com `ordem` igual à posição na tela (1..n).
function montarItens(tipo: TipoTemplate, linhas: Linha[]): components['schemas']['AssociacaoEstruturalEntrada'][] {
  return linhas.map((linha, indice) => ({
    idCampo: linha.idCampo,
    ordem: indice + 1,
    aceitaNuloVazio: linha.aceitaNuloVazio,
    descricaoCampoTemplate: linha.descricaoCampoTemplate === '' ? null : linha.descricaoCampoTemplate,
    ...(tipo === 'estrutural' && linha.posicaoIndexador !== '' ? { posicaoIndexador: Number(linha.posicaoIndexador) } : {}),
  }));
}

// Opções do indexador: "nenhum" e as posições que nenhuma outra linha ocupa.
function opcoesIndexador(indice: number, linhas: Linha[]) {
  const ocupadas = new Set(linhas.filter((_, outro) => outro !== indice).map((linha) => linha.posicaoIndexador));
  const livres = [1, 2, 3, 4, 5].filter((posicao) => !ocupadas.has(String(posicao)));
  return [{ value: '', label: 'nenhum' }, ...livres.map((posicao) => ({ value: String(posicao), label: String(posicao) }))];
}

interface Propriedades {
  tipo: TipoTemplate;
  idModelo: string;
  versao: number;
  idTemplate: string;
  // ETag atual do template: vem do cache de edição, que o salvamento atualiza.
  etag: string;
  campos: CampoEditavel[];
  aoRecarregar: () => void;
  // Informa ao bloco se há alteração não salva (para pedir confirmação antes de trocar ou desvincular).
  aoAlterarSujeira: (sujo: boolean) => void;
}

// Editor da lista de campos (design D7): estado local com "salvar". Um único PUT envia a lista inteira.
export function EditorListaCampos({ tipo, idModelo, versao, idTemplate, etag, campos, aoRecarregar, aoAlterarSujeira }: Propriedades) {
  const formulario = useForm<Valores>({ resolver: zodResolver(esquemaLista), defaultValues: paraValores(campos) });
  const lista = useFieldArray({ control: formulario.control, name: 'campos' });
  const linhas = useWatch({ control: formulario.control, name: 'campos' });
  const { errors, isDirty } = formulario.formState;

  // Ao desmontar (troca ou saída do template), a alteração deixa de existir: o bloco é avisado com `false`.
  useEffect(() => {
    aoAlterarSujeira(isDirty);
  }, [isDirty, aoAlterarSujeira]);
  useEffect(() => () => aoAlterarSujeira(false), [aoAlterarSujeira]);
  const salvar = useSubstituirCampos(tipo);
  // Nome e lista do mesmo template usam o mesmo ETag: enquanto uma escrita está em curso, a outra espera (evita 412 próprio).
  const escritaEmCurso = useEscritaTemplateEmCurso(idTemplate);
  const detalhe = useTemplate(tipo, idTemplate);
  const [erroGeral, definirErroGeral] = useState<ErroDeApi | undefined>(undefined);
  // Mensagens de 422 que não têm campo visível nas linhas (ex.: `ordem`, a lista inteira).
  const [avisosGerais, definirAvisosGerais] = useState<string[]>([]);
  const [criandoCampo, definirCriandoCampo] = useState(false);
  const [termo, definirTermo] = useState('');
  const [tipoBusca, definirTipoBusca] = useState('');

  const filtros: FiltrosCampos = {
    nome: termo === '' ? undefined : termo,
    tipoDado: tipoBusca === '' ? undefined : (tipoBusca as NonNullable<FiltrosCampos['tipoDado']>),
    size: 20,
  };
  const busca = useCampos(filtros);
  const outrosModelos = (detalhe.data?.modelosQueUsam ?? []).filter(
    (modelo) => !(modelo.idModelo === idModelo && modelo.versao === versao),
  );

  // Sair com alterações não salvas pede confirmação (bloqueio do roteador) e avisa o navegador ao fechar.
  const bloqueio = useBlocker(
    ({ currentLocation, nextLocation }) => isDirty && currentLocation.pathname !== nextLocation.pathname,
  );
  useEffect(() => {
    if (!isDirty) return;
    function avisarAntesDeFechar(evento: BeforeUnloadEvent) {
      evento.preventDefault();
    }
    window.addEventListener('beforeunload', avisarAntesDeFechar);
    return () => window.removeEventListener('beforeunload', avisarAntesDeFechar);
  }, [isDirty]);

  function adicionar(campo: { idCampo: number; nomeCampo: string; tipoDado: string }) {
    lista.append({
      idCampo: campo.idCampo,
      nomeCampo: campo.nomeCampo,
      tipoDado: campo.tipoDado,
      aceitaNuloVazio: false,
      posicaoIndexador: '',
      descricaoCampoTemplate: '',
    });
  }

  function enviar(valores: Valores) {
    definirErroGeral(undefined);
    definirAvisosGerais([]);
    salvar.mutate(
      { idTemplate, etag, corpo: { campos: montarItens(tipo, valores.campos) } },
      {
        // A lista gravada vira a nova referência: não há alteração pendente.
        onSuccess: (resultado) => formulario.reset(paraValores(resultado.dados.campos)),
        onError: (falha) => {
          if (!(falha instanceof ErroDeApi)) return;
          if (falha.tipo === 'validacao' && Object.keys(falha.errosPorCampo).length > 0) {
            // 422: o que cai numa linha visível vai para ela; o que sobra vai para o aviso geral (nenhum erro some).
            const sobras: string[] = [];
            for (const [caminho, mensagens] of Object.entries(falha.errosPorCampo)) {
              const texto = mensagens.join(' ');
              if (ehCaminhoVisivel(caminho)) {
                formulario.setError(caminho, { type: 'server', message: texto });
              } else {
                sobras.push(`${rotuloCaminho(caminho)}: ${texto}`);
              }
            }
            definirAvisosGerais(sobras);
            return;
          }
          definirErroGeral(falha);
        },
      },
    );
  }

  // Erro da lista inteira (mais de 200 itens): o zod o põe em `campos` ou em `campos.root`, conforme o caminho.
  const erroDaLista = errors.campos?.root?.message ?? errors.campos?.message;

  const mensagensLinha = (indice: number, campo: keyof Linha) => {
    const erro = errors.campos?.[indice]?.[campo];
    return erro?.message ? <Text c="red" size="sm">{erro.message}</Text> : null;
  };

  return (
    <Card withBorder component="section" aria-label="Lista de campos">
      <Stack gap="sm">
        <Title order={4}>Lista de campos</Title>

        {outrosModelos.length > 0 && (
          <Alert color="orange" title="Template usado por outro modelo">
            <Text size="sm">{`Alterar este template afeta também: ${outrosModelos.map((modelo) => `${modelo.idModelo} v${modelo.versao}`).join(', ')}.`}</Text>
          </Alert>
        )}

        <Stack gap="xs">
          <Group align="flex-end" grow>
            <TextInput label="Buscar campo por nome" value={termo} onChange={(evento) => definirTermo(evento.currentTarget.value)} />
            <NativeSelect
              label="Tipo do campo"
              data={[{ value: '', label: 'Todos os tipos' }, ...TIPOS_DADO.map((tipoDado) => ({ value: tipoDado, label: tipoDado }))]}
              value={tipoBusca}
              onChange={(evento) => definirTipoBusca(evento.currentTarget.value)}
            />
            <Button variant="default" onClick={() => definirCriandoCampo(true)}>
              Criar campo novo
            </Button>
          </Group>
          {(busca.data?.items ?? []).map((campo) => (
            <Group key={campo.idCampo} justify="space-between">
              <Text size="sm">{`${campo.nomeCampo} (${campo.tipoDado})`}</Text>
              <Button size="xs" variant="light" aria-label={`Adicionar ${campo.nomeCampo}`} onClick={() => adicionar(campo)}>
                Adicionar
              </Button>
            </Group>
          ))}
        </Stack>

        <form onSubmit={formulario.handleSubmit(enviar)} noValidate>
          <Stack gap="sm">
            {lista.fields.length === 0 && <Text c="dimmed">Nenhum campo na lista. Use a busca para adicionar.</Text>}
            <Stack component="ol" gap="xs" aria-label="Lista de campos do template" p={0} m={0}>
              {lista.fields.map((campo, indice) => {
                const linha = linhas[indice];
                const nome = linha?.nomeCampo ?? campo.nomeCampo;
                return (
                  <Card key={campo.id} component="li" withBorder>
                    <Stack gap="xs">
                      <Group justify="space-between" align="flex-start">
                        <Text fw={500}>{`${indice + 1}. ${nome} (${linha?.tipoDado ?? campo.tipoDado})`}</Text>
                        <Group gap="xs">
                          <Button size="xs" variant="default" aria-label={`Subir ${nome}`} disabled={indice === 0} onClick={() => lista.move(indice, indice - 1)}>
                            Subir
                          </Button>
                          <Button
                            size="xs"
                            variant="default"
                            aria-label={`Descer ${nome}`}
                            disabled={indice === lista.fields.length - 1}
                            onClick={() => lista.move(indice, indice + 1)}
                          >
                            Descer
                          </Button>
                          <Button size="xs" variant="subtle" color="red" aria-label={`Remover ${nome}`} onClick={() => lista.remove(indice)}>
                            Remover
                          </Button>
                        </Group>
                      </Group>
                      {mensagensLinha(indice, 'idCampo')}
                      <Group align="flex-start" grow>
                        {tipo === 'estrutural' && (
                          <NativeSelect
                            label="Indexador"
                            data={opcoesIndexador(indice, linhas ?? [])}
                            {...formulario.register(`campos.${indice}.posicaoIndexador`)}
                          />
                        )}
                        <Checkbox label="Aceita nulo ou vazio" {...formulario.register(`campos.${indice}.aceitaNuloVazio`)} />
                        <Textarea
                          label="Descrição no template"
                          autosize
                          minRows={1}
                          {...formulario.register(`campos.${indice}.descricaoCampoTemplate`)}
                        />
                      </Group>
                      {mensagensLinha(indice, 'posicaoIndexador')}
                      {mensagensLinha(indice, 'aceitaNuloVazio')}
                      {mensagensLinha(indice, 'descricaoCampoTemplate')}
                    </Stack>
                  </Card>
                );
              })}
            </Stack>

            {erroDaLista !== undefined && <Alert color="red">{erroDaLista}</Alert>}
            {avisosGerais.length > 0 && (
              <Alert color="red" title="Revise a lista de campos">
                <Stack gap={4}>
                  {avisosGerais.map((aviso) => (
                    <Text key={aviso} size="sm">
                      {aviso}
                    </Text>
                  ))}
                </Stack>
              </Alert>
            )}
            {erroGeral && (
              <AvisoErroSalvar
                erro={erroGeral}
                aoRecarregar={aoRecarregar}
                aoTentarNovamente={() => void formulario.handleSubmit(enviar)()}
              />
            )}

            <Group justify="flex-end">
              <Button type="submit" loading={salvar.isPending} disabled={escritaEmCurso}>
                Salvar campos
              </Button>
            </Group>
          </Stack>
        </form>
      </Stack>

      <FormularioCampo
        aberto={criandoCampo}
        aoFechar={() => definirCriandoCampo(false)}
        aoCriado={(campo) => adicionar(campo)}
      />

      {bloqueio.state === 'blocked' && (
        <Modal opened onClose={() => bloqueio.reset()} title="Alterações não salvas" centered>
          <Stack>
            <Text size="sm">Há alterações não salvas na lista de campos. Sair agora descarta essas alterações.</Text>
            <Group justify="flex-end">
              <Button variant="default" onClick={() => bloqueio.reset()}>
                Continuar editando
              </Button>
              <Button color="red" onClick={() => bloqueio.proceed()}>
                Sair sem salvar
              </Button>
            </Group>
          </Stack>
        </Modal>
      )}
    </Card>
  );
}
