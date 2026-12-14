import { useState } from 'react';
import { Alert, Button, Card, Group, Loader, NativeSelect, Pagination, Stack, Table, Text, TextInput } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { useTemplate, useTemplates } from '../../api/consultas/templates.ts';
import type { TipoTemplate } from '../../api/chaves.ts';
import type { components } from '../../api/gerado/query.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { TabelaCampos } from '../../componentes/TabelaCampos.tsx';
import { formatarDataHora, rotuloUso } from '../../utilitarios/formatacao.ts';
import { ModalTemplate, type OrigemCopia } from './ModalTemplate.tsx';

type Resumo = components['schemas']['TemplateResumo'];
type ModeloReferencia = components['schemas']['ModeloReferencia'];
type Situacao = 'RASCUNHO' | 'PUBLICADO';
type FiltroSituacao = '' | Situacao;

// Escolha feita no seletor. "copiarDaOrigem" e "depois" são opções que a tela oferece (ou não);
// "usar" referencia um template existente, e a tela decide o que fazer com ele.
export type EscolhaTemplate =
  | { modo: 'copiarDaOrigem' }
  | { modo: 'depois' }
  // `criado` marca o template que acabou de ser criado pelo seletor (Criar novo ou Copiar); "Usar" da lista não envia.
  | { modo: 'usar'; idTemplate: string; nome: string; situacao: Situacao; criado?: true };

interface PropriedadesSeletor {
  tipo: TipoTemplate;
  rotulo: string;
  valor: EscolhaTemplate;
  aoEscolher: (escolha: EscolhaTemplate) => void;
  // Opção padrão da tela (no clone, "copiar da origem"; na criação, "definir depois"). Ausente, não aparece.
  opcaoPadrao?: 'copiarDaOrigem' | 'depois';
  // Nome do template da origem, para mostrar o que será copiado.
  nomeOrigem?: string;
  // Modelo que está sendo editado: o uso por ele mesmo não conta como "outro modelo".
  modeloAtual?: { idModelo: string; versao: number };
  erro?: string;
  desabilitado?: boolean;
}

const TAMANHO_PAGINA = 10;
// Pausa na digitação antes de consultar a busca por nome.
const ESPERA_BUSCA_MS = 300;
const ROTULO_OPCAO: Record<'copiarDaOrigem' | 'depois', string> = {
  copiarDaOrigem: 'copiar da origem',
  depois: 'definir depois',
};

// Lê o valor do filtro de situação do select (qualquer outro valor vira "todas").
function lerSituacao(valor: string): FiltroSituacao {
  return valor === 'RASCUNHO' || valor === 'PUBLICADO' ? valor : '';
}

function ehModeloAtual(modelo: ModeloReferencia, atual: PropriedadesSeletor['modeloAtual']): boolean {
  return atual !== undefined && modelo.idModelo === atual.idModelo && modelo.versao === atual.versao;
}

// Origem da cópia a partir do item da lista: nome sugerido e descrição vêm dele.
function origemDe(template: Resumo): OrigemCopia {
  return { idTemplate: template.idTemplate, nome: template.nome, descricao: template.descricao };
}

// Texto da escolha atual, sempre visível no seletor.
function DescricaoEscolha({ valor, nomeOrigem }: { valor: EscolhaTemplate; nomeOrigem?: string }) {
  if (valor.modo === 'copiarDaOrigem') {
    return <Text fw={500}>{nomeOrigem ? `Copiar da origem: ${nomeOrigem}` : 'Copiar da origem'}</Text>;
  }
  if (valor.modo === 'depois') {
    return <Text fw={500}>Definir depois</Text>;
  }
  return (
    <Stack gap={4}>
      <Group gap="xs">
        <Text fw={500}>{valor.nome}</Text>
        <BadgeSituacao situacao={valor.situacao} />
      </Group>
      {valor.situacao === 'PUBLICADO' && (
        <Text size="sm" c="dimmed">
          Somente leitura: os campos deste template publicado não podem ser alterados.
        </Text>
      )}
    </Stack>
  );
}

// Prévia dos campos e dos modelos que usam o template. Montada só quando aberta (useTemplate não tem `enabled`).
function PreviaTemplate({ tipo, idTemplate, nome, aoFechar }: { tipo: TipoTemplate; idTemplate: string; nome: string; aoFechar: () => void }) {
  const detalhe = useTemplate(tipo, idTemplate);

  return (
    <Card withBorder>
      <Stack gap="sm">
        <Text fw={500}>{`Prévia de ${nome}`}</Text>
        {detalhe.isPending && <Loader aria-label="Carregando prévia" />}
        {detalhe.isError && <EstadoErro erro={detalhe.error} aoTentarNovamente={() => void detalhe.refetch()} />}
        {detalhe.isSuccess && (
          <>
            <TabelaCampos
              campos={detalhe.data.campos}
              mostrarIndexador={tipo === 'estrutural'}
              rotulo={`Campos do template ${detalhe.data.nome}`}
            />
            {detalhe.data.modelosQueUsam.length === 0 ? (
              <Text size="sm" c="dimmed">
                não usado por nenhum modelo
              </Text>
            ) : (
              detalhe.data.modelosQueUsam.map((modelo) => (
                <Text size="sm" key={`${modelo.idModelo}/${modelo.versao}`}>
                  {`${modelo.idModelo} v${modelo.versao} (${modelo.situacao})`}
                </Text>
              ))
            )}
            {detalhe.data.modelosQueUsamTruncado && (
              <Text size="sm" c="dimmed">
                Há mais modelos além dos listados.
              </Text>
            )}
          </>
        )}
        <Group>
          <Button type="button" size="xs" variant="default" onClick={aoFechar}>
            Fechar prévia
          </Button>
        </Group>
      </Stack>
    </Card>
  );
}

interface PropriedadesConfirmar {
  tipo: TipoTemplate;
  template: Resumo;
  modeloAtual?: PropriedadesSeletor['modeloAtual'];
  aoUsar: () => void;
  aoCopiar: () => void;
  aoCancelar: () => void;
}

// Confirmação de uso de um rascunho. Só aparece quando o template já tem modelos (quantidadeModelosQueUsam > 0).
// Consulta o detalhe para citar os modelos; se a consulta falhar, mostra o erro com nova tentativa e não escolhe.
function ConfirmarUsoRascunho({ tipo, template, modeloAtual, aoUsar, aoCopiar, aoCancelar }: PropriedadesConfirmar) {
  const detalhe = useTemplate(tipo, template.idTemplate);

  // Sem dados, o erro bloqueia (só Cancelar). Com dados (releitura que falhou), o aviso segue com as ações e o erro vai acima.
  if (detalhe.data === undefined) {
    if (detalhe.isError) {
      return (
        <Stack gap="xs">
          <EstadoErro erro={detalhe.error} aoTentarNovamente={() => void detalhe.refetch()} />
          <Group>
            <Button type="button" variant="default" onClick={aoCancelar}>
              Cancelar
            </Button>
          </Group>
        </Stack>
      );
    }
    return <Loader aria-label="Carregando uso do template" />;
  }

  const erroReleitura = detalhe.isError ? (
    <EstadoErro erro={detalhe.error} aoTentarNovamente={() => void detalhe.refetch()} />
  ) : null;

  const outros = detalhe.data.modelosQueUsam.filter((modelo) => !ehModeloAtual(modelo, modeloAtual));

  if (outros.length === 0 && !detalhe.data.modelosQueUsamTruncado) {
    return (
      <Card withBorder>
        <Stack gap="sm">
          {erroReleitura}
          <Text size="sm">Nenhum outro modelo usa este rascunho.</Text>
          <Group justify="flex-end">
            <Button type="button" variant="default" onClick={aoCancelar}>
              Cancelar
            </Button>
            <Button type="button" onClick={aoUsar}>
              Usar
            </Button>
          </Group>
        </Stack>
      </Card>
    );
  }

  const lista = outros.map((modelo) => `${modelo.idModelo} v${modelo.versao}`).join(', ');
  const citacao = outros.length > 0 ? `Este rascunho também é usado por ${lista}.` : 'Este rascunho é usado por muitos modelos.';

  return (
    <Alert color="orange" title="Rascunho usado por outros modelos" role="alert">
      <Stack gap="sm">
        {erroReleitura}
        <Text size="sm">{citacao}</Text>
        <Text size="sm">
          Editar os campos deste rascunho afeta todos os modelos que o usam. Se um deles for publicado, o template fica
          imutável para os demais.
        </Text>
        <Group justify="flex-end">
          <Button type="button" variant="default" onClick={aoCancelar}>
            Cancelar
          </Button>
          <Button type="button" variant="default" onClick={aoUsar}>
            Usar mesmo assim
          </Button>
          <Button type="button" onClick={aoCopiar}>
            Copiar
          </Button>
        </Group>
      </Stack>
    </Alert>
  );
}

// Seletor de template (estrutural ou variável). Controlado: recebe a escolha e devolve a nova; não cria nem vincula nada.
export function SeletorTemplate({
  tipo,
  rotulo,
  valor,
  aoEscolher,
  opcaoPadrao,
  nomeOrigem,
  modeloAtual,
  erro,
  desabilitado = false,
}: PropriedadesSeletor) {
  const [situacao, definirSituacao] = useState<FiltroSituacao>('');
  const [termo, definirTermo] = useState('');
  const [pagina, definirPagina] = useState(1);
  // Só o termo "pausado" vai para a query: uma consulta por pausa, não uma por tecla.
  const [termoPausado] = useDebouncedValue(termo, ESPERA_BUSCA_MS);
  const nome = termoPausado.trim() === '' ? undefined : termoPausado.trim();
  const consulta = useTemplates(tipo, {
    situacao: situacao === '' ? undefined : situacao,
    nome,
    page: pagina,
    size: TAMANHO_PAGINA,
  });

  // Painéis e modal: cada um só existe quando aberto, para não consultar nada antes da hora.
  const [previaAberta, definirPreviaAberta] = useState<{ idTemplate: string; nome: string } | null>(null);
  const [emConfirmacao, definirEmConfirmacao] = useState<Resumo | null>(null);
  const [modal, definirModal] = useState<{ origem?: OrigemCopia } | null>(null);

  // Mudar filtro ou termo volta à primeira página (na própria ação, não num efeito).
  function alterarSituacao(valor: string) {
    definirSituacao(lerSituacao(valor));
    definirPagina(1);
  }

  function alterarTermo(valor: string) {
    definirTermo(valor);
    definirPagina(1);
  }

  // Usar um publicado ou um rascunho sem uso é direto. Um rascunho com modelos passa pela confirmação.
  function usarItem(template: Resumo) {
    if (template.situacao === 'PUBLICADO' || template.quantidadeModelosQueUsam === 0) {
      aoEscolher({ modo: 'usar', idTemplate: template.idTemplate, nome: template.nome, situacao: template.situacao });
      return;
    }
    definirEmConfirmacao(template);
  }

  return (
    <Stack gap="sm">
      <Text fw={500}>{rotulo}</Text>

      {erro && (
        <Alert color="red" role="alert">
          {erro}
        </Alert>
      )}

      <Card withBorder>
        <Stack gap="xs">
          <Text size="xs" c="dimmed">
            Escolha atual
          </Text>
          <DescricaoEscolha valor={valor} nomeOrigem={nomeOrigem} />
          {opcaoPadrao !== undefined && valor.modo !== opcaoPadrao && (
            <Group>
              <Button
                type="button"
                size="xs"
                variant="subtle"
                disabled={desabilitado}
                onClick={() => aoEscolher({ modo: opcaoPadrao })}
              >
                {`Voltar para ${ROTULO_OPCAO[opcaoPadrao]}`}
              </Button>
            </Group>
          )}
        </Stack>
      </Card>

      <Group align="flex-end" justify="space-between">
        <Group align="flex-end">
          <NativeSelect
            label="Situação"
            disabled={desabilitado}
            value={situacao}
            data={[
              { value: '', label: 'Todas' },
              { value: 'RASCUNHO', label: 'Rascunho' },
              { value: 'PUBLICADO', label: 'Publicado' },
            ]}
            onChange={(evento) => alterarSituacao(evento.currentTarget.value)}
          />
          <TextInput
            label="Buscar por nome"
            disabled={desabilitado}
            maxLength={100}
            value={termo}
            onChange={(evento) => alterarTermo(evento.currentTarget.value)}
            // Enter só filtra: o seletor vive dentro do <form> da tela, e o envio daquela tela não pode disparar.
            onKeyDown={(evento) => {
              if (evento.key === 'Enter') evento.preventDefault();
            }}
          />
        </Group>
        <Button type="button" variant="default" disabled={desabilitado} onClick={() => definirModal({})}>
          Criar novo
        </Button>
      </Group>

      {emConfirmacao !== null && (
        <ConfirmarUsoRascunho
          key={emConfirmacao.idTemplate}
          tipo={tipo}
          template={emConfirmacao}
          modeloAtual={modeloAtual}
          aoUsar={() => {
            definirEmConfirmacao(null);
            aoEscolher({ modo: 'usar', idTemplate: emConfirmacao.idTemplate, nome: emConfirmacao.nome, situacao: 'RASCUNHO' });
          }}
          aoCopiar={() => {
            definirModal({ origem: origemDe(emConfirmacao) });
            definirEmConfirmacao(null);
          }}
          aoCancelar={() => definirEmConfirmacao(null)}
        />
      )}

      {consulta.isPending && <Loader aria-label="Carregando templates" />}

      {consulta.isError && <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />}

      {consulta.isSuccess && consulta.data.items.length === 0 && (
        <Text c="dimmed" size="sm">
          Nenhum template encontrado para o filtro.
        </Text>
      )}

      {consulta.isSuccess && consulta.data.items.length > 0 && (
        // Tabela com rolagem horizontal: no diálogo de clone (xl) ela rola em vez de espremer as colunas.
        <Table.ScrollContainer minWidth={820}>
          <Table striped withTableBorder verticalSpacing="xs" aria-label={tipo === 'estrutural' ? 'Templates estruturais' : 'Templates variáveis'}>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Nome</Table.Th>
                <Table.Th>Situação</Table.Th>
                <Table.Th>Campos</Table.Th>
                <Table.Th>Uso</Table.Th>
                {tipo === 'estrutural' && <Table.Th>Indexador 1</Table.Th>}
                <Table.Th>Atualizado em</Table.Th>
                <Table.Th>Ações</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {consulta.data.items.map((template) => (
                <Table.Tr key={template.idTemplate}>
                  <Table.Td>
                    <Text size="sm" fw={500}>
                      {template.nome}
                    </Text>
                    {template.descricao && (
                      <Text size="xs" c="dimmed">
                        {template.descricao}
                      </Text>
                    )}
                  </Table.Td>
                  <Table.Td>
                    <BadgeSituacao situacao={template.situacao} />
                  </Table.Td>
                  <Table.Td>{template.quantidadeCampos}</Table.Td>
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>{rotuloUso(template.quantidadeModelosQueUsam)}</Table.Td>
                  {tipo === 'estrutural' && <Table.Td>{template.possuiIndexador1 ? 'Sim' : 'Não'}</Table.Td>}
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>{formatarDataHora(template.dataHoraAtualizacao)}</Table.Td>
                  <Table.Td>
                    <Group gap="xs" wrap="nowrap">
                      <Button
                        type="button"
                        size="xs"
                        variant="subtle"
                        aria-label={`Prévia de ${template.nome}`}
                        onClick={() => definirPreviaAberta({ idTemplate: template.idTemplate, nome: template.nome })}
                      >
                        Prévia
                      </Button>
                      <Button
                        type="button"
                        size="xs"
                        variant="light"
                        disabled={desabilitado}
                        aria-label={`Usar ${template.nome}`}
                        onClick={() => usarItem(template)}
                      >
                        Usar
                      </Button>
                      <Button
                        type="button"
                        size="xs"
                        variant="light"
                        disabled={desabilitado}
                        aria-label={`Copiar ${template.nome}`}
                        onClick={() => definirModal({ origem: origemDe(template) })}
                      >
                        Copiar
                      </Button>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}

      {consulta.isSuccess && consulta.data.pagination.totalPages > 1 && (
        <Pagination total={consulta.data.pagination.totalPages} value={pagina} onChange={definirPagina} />
      )}

      {previaAberta !== null && (
        <PreviaTemplate
          key={previaAberta.idTemplate}
          tipo={tipo}
          idTemplate={previaAberta.idTemplate}
          nome={previaAberta.nome}
          aoFechar={() => definirPreviaAberta(null)}
        />
      )}

      {modal !== null && (
        <ModalTemplate
          tipo={tipo}
          origem={modal.origem}
          aoFechar={() => definirModal(null)}
          aoCriado={(idTemplate, nomeCriado) =>
            aoEscolher({ modo: 'usar', idTemplate, nome: nomeCriado, situacao: 'RASCUNHO', criado: true })
          }
        />
      )}
    </Stack>
  );
}
