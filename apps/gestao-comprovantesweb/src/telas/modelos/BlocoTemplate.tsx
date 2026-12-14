import { useState } from 'react';
import { Alert, Button, Card, Group, Loader, Modal, Stack, Text, Title } from '@mantine/core';
import { useTemplateEditavel } from '../../api/comandos/templates.ts';
import type { TipoTemplate } from '../../api/chaves.ts';
import type { ErroDeApi } from '../../api/problema.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { BadgeSituacao } from '../../componentes/Situacao.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { EditorListaCampos } from './EditorListaCampos.tsx';
import { FormularioRenomear } from './FormularioRenomear.tsx';
import { ModalTemplate } from './ModalTemplate.tsx';
import { SeletorTemplate, type EscolhaTemplate } from './SeletorTemplate.tsx';

// Como o template entrou no modelo: criado agora (POST), escolhido da lista ou desvinculado.
export type OrigemVinculo = 'criado' | 'escolhido' | 'desvinculado';

// Nome do template envolvido no vínculo e a origem, para o texto do aviso.
export interface ContextoVinculo {
  nome: string;
  origem: OrigemVinculo;
}

// Vínculo que falhou. `alvo` nulo = desvinculação. Guardado por tipo: os dois blocos têm pendências próprias.
export interface Pendencia extends ContextoVinculo {
  alvo: string | null;
  erro: ErroDeApi;
}

const ROTULO: Record<TipoTemplate, string> = {
  estrutural: 'Template estrutural',
  variavel: 'Template variável',
};

const TEXTOS_PENDENCIA: Record<OrigemVinculo, { titulo: string; corpo: (nome: string) => string }> = {
  criado: {
    titulo: 'Template criado, mas não vinculado',
    corpo: (nome) =>
      `O template ${nome} foi criado, mas ainda não está vinculado a este modelo. Vincular repete só a ligação: nenhum template novo é criado.`,
  },
  escolhido: {
    titulo: 'Template escolhido, mas não vinculado',
    corpo: (nome) => `O template ${nome} foi escolhido, mas ainda não está vinculado a este modelo. Vincular repete só a ligação.`,
  },
  desvinculado: {
    titulo: 'Template não desvinculado',
    corpo: (nome) => `Não foi possível desvincular o template ${nome} deste modelo. Repetir a desvinculação não altera o template.`,
  },
};

// Origem de uma escolha "usar": o seletor marca `criado` quando o template acabou de ser criado nele (Criar novo ou Copiar).
function origemDaEscolha(escolha: Extract<EscolhaTemplate, { modo: 'usar' }>): OrigemVinculo {
  return escolha.criado === true ? 'criado' : 'escolhido';
}

interface PropriedadesBloco {
  tipo: TipoTemplate;
  idModelo: string;
  versao: number;
  // Template vinculado ao modelo agora (null = sem template).
  idTemplate: string | null;
  pendencia: Pendencia | null;
  // Há um PATCH do modelo em curso: as ações que alteram o modelo ficam desabilitadas.
  emAndamento: boolean;
  aoVincular: (alvo: string | null, contexto: ContextoVinculo) => void;
  aoRecarregar: () => void;
}

// Bloco de um template do modelo: vinculado (com troca, desvinculação e edição), ou sem template (seletor).
export function BlocoTemplate({ tipo, idModelo, versao, idTemplate, pendencia, emAndamento, aoVincular, aoRecarregar }: PropriedadesBloco) {
  const rotulo = ROTULO[tipo];
  // A pendência só vale enquanto o vínculo atual é outro: se o servidor já tem o alvo (Recarregar), o aviso some.
  const pendenciaVigente = pendencia !== null && pendencia.alvo !== idTemplate ? pendencia : null;

  function escolherNoVazio(escolha: EscolhaTemplate) {
    if (escolha.modo !== 'usar') return;
    aoVincular(escolha.idTemplate, { nome: escolha.nome, origem: origemDaEscolha(escolha) });
  }

  return (
    <Card withBorder component="section" aria-label={rotulo}>
      <Stack gap="sm">
        <Title order={3}>{rotulo}</Title>

        {idTemplate !== null ? (
          // key: cada template tem formulários próprios; trocar desmonta os do anterior (design D9).
          // O aviso de falha fica dentro do TemplateVinculado: a repetição precisa saber se há alteração não salva.
          <TemplateVinculado
            key={idTemplate}
            tipo={tipo}
            idModelo={idModelo}
            versao={versao}
            idTemplate={idTemplate}
            pendencia={pendenciaVigente}
            emAndamento={emAndamento}
            aoVincular={aoVincular}
            aoRecarregar={aoRecarregar}
          />
        ) : (
          <Stack gap="xs">
            {pendenciaVigente !== null && (
              <AvisoPendencia
                pendencia={pendenciaVigente}
                emAndamento={emAndamento}
                aoRecarregar={aoRecarregar}
                aoRepetir={() => aoVincular(pendenciaVigente.alvo, { nome: pendenciaVigente.nome, origem: pendenciaVigente.origem })}
              />
            )}
            <Text c="dimmed">não vinculado</Text>
            <SeletorTemplate
              tipo={tipo}
              rotulo={rotulo}
              valor={{ modo: 'depois' }}
              modeloAtual={{ idModelo, versao }}
              desabilitado={emAndamento}
              aoEscolher={escolherNoVazio}
            />
          </Stack>
        )}
      </Stack>
    </Card>
  );
}

interface PropriedadesAviso {
  pendencia: Pendencia;
  emAndamento: boolean;
  aoRecarregar: () => void;
  aoRepetir: () => void;
}

// Falha de vínculo: repete só o PATCH (nunca a criação do template). Em 412, o Recarregar vem antes de repetir.
function AvisoPendencia({ pendencia, emAndamento, aoRecarregar, aoRepetir }: PropriedadesAviso) {
  const texto = TEXTOS_PENDENCIA[pendencia.origem];
  const rotuloAcao = pendencia.alvo === null ? 'Repetir desvinculação' : 'Vincular';
  return (
    <Stack gap="xs">
      <Alert color="orange" title={texto.titulo}>
        <Group justify="space-between" align="center">
          <Text size="sm">{texto.corpo(pendencia.nome)}</Text>
          <Button size="xs" variant="light" disabled={emAndamento} onClick={aoRepetir}>
            {rotuloAcao}
          </Button>
        </Group>
      </Alert>
      <AvisoErroSalvar erro={pendencia.erro} aoRecarregar={aoRecarregar} aoTentarNovamente={emAndamento ? undefined : aoRepetir} />
    </Stack>
  );
}

interface PropriedadesVinculado {
  tipo: TipoTemplate;
  idModelo: string;
  versao: number;
  idTemplate: string;
  pendencia: Pendencia | null;
  emAndamento: boolean;
  aoVincular: (alvo: string | null, contexto: ContextoVinculo) => void;
  aoRecarregar: () => void;
}

interface EscolhaVinculo {
  idTemplate: string;
  nome: string;
  origem: OrigemVinculo;
}

// Ação que espera confirmação: alterações não salvas no template atual (trocar, repetir o vínculo) ou desvinculação.
// `desvinculando` diz se a repetição é de uma desvinculação (o texto muda: descartar, não vincular).
type Confirmacao =
  | { acao: 'abrirTroca' }
  | { acao: 'escolher'; escolha: EscolhaVinculo }
  | { acao: 'repetir'; desvinculando: boolean }
  | { acao: 'desvincular' };

// Template vinculado. Rascunho: renomear e editar a lista. Publicado: só leitura, com a cópia para editar.
// Trocar e Desvincular ficam aqui; a troca abre o seletor sem desmontar os formulários (o texto digitado sobrevive ao cancelar).
// Falha de vínculo também aparece aqui: repetir (Vincular ou Tentar novamente) passa pela mesma confirmação.
function TemplateVinculado({
  tipo,
  idModelo,
  versao,
  idTemplate,
  pendencia,
  emAndamento,
  aoVincular,
  aoRecarregar,
}: PropriedadesVinculado) {
  const consulta = useTemplateEditavel(tipo, idTemplate);
  const [sujoNome, definirSujoNome] = useState(false);
  const [sujoCampos, definirSujoCampos] = useState(false);
  const sujo = sujoNome || sujoCampos;
  const [trocando, definirTrocando] = useState(false);
  // Quando a pessoa já confirmou o descarte ao clicar em Trocar, a escolha seguinte não pede de novo.
  const [trocaConfirmada, definirTrocaConfirmada] = useState(false);
  const [confirmacao, definirConfirmacao] = useState<Confirmacao | null>(null);
  const [copiando, definirCopiando] = useState(false);

  if (consulta.isPending) {
    return <Loader aria-label="Carregando template" />;
  }

  // Sem dados (primeira leitura falhou), o erro ocupa o bloco. Com dados, a releitura que falhou não desmonta os formulários.
  const dados = consulta.data;
  if (dados === undefined) {
    return <EstadoErro erro={consulta.error} aoTentarNovamente={() => void consulta.refetch()} />;
  }

  const { dados: template, etag } = dados;
  const falhaLeitura = consulta.isError ? consulta.error : null;

  function aplicarEscolha(escolha: EscolhaVinculo) {
    definirTrocando(false);
    definirTrocaConfirmada(false);
    aoVincular(escolha.idTemplate, { nome: escolha.nome, origem: escolha.origem });
  }

  function pedirTroca() {
    if (sujo) {
      definirConfirmacao({ acao: 'abrirTroca' });
      return;
    }
    definirTrocaConfirmada(false);
    definirTrocando(true);
  }

  function cancelarTroca() {
    definirTrocando(false);
    definirTrocaConfirmada(false);
  }

  function escolherNaTroca(escolha: EscolhaTemplate) {
    if (escolha.modo !== 'usar') return;
    // O template que já está vinculado só fecha a troca: sem PATCH.
    if (escolha.idTemplate === idTemplate) {
      cancelarTroca();
      return;
    }
    const nova: EscolhaVinculo = { idTemplate: escolha.idTemplate, nome: escolha.nome, origem: origemDaEscolha(escolha) };
    if (sujo && !trocaConfirmada) {
      definirConfirmacao({ acao: 'escolher', escolha: nova });
      return;
    }
    aplicarEscolha(nova);
  }

  // Repetir o vínculo que falhou: com alteração não salva no template atual, pede confirmação antes do PATCH.
  function repetir() {
    if (pendencia === null) return;
    aoVincular(pendencia.alvo, { nome: pendencia.nome, origem: pendencia.origem });
  }

  function pedirRepeticao() {
    if (sujo) {
      definirConfirmacao({ acao: 'repetir', desvinculando: pendencia?.alvo === null });
      return;
    }
    repetir();
  }

  function confirmar() {
    const atual = confirmacao;
    definirConfirmacao(null);
    if (atual === null) return;
    if (atual.acao === 'abrirTroca') {
      definirTrocaConfirmada(true);
      definirTrocando(true);
    } else if (atual.acao === 'escolher') {
      aplicarEscolha(atual.escolha);
    } else if (atual.acao === 'repetir') {
      repetir();
    } else {
      aoVincular(null, { nome: template.nome, origem: 'desvinculado' });
    }
  }

  return (
    <Stack gap="sm">
      {falhaLeitura !== null && <EstadoErro erro={falhaLeitura} aoTentarNovamente={() => void consulta.refetch()} />}
      {pendencia !== null && (
        <AvisoPendencia
          pendencia={pendencia}
          emAndamento={emAndamento}
          aoRecarregar={aoRecarregar}
          aoRepetir={pedirRepeticao}
        />
      )}

      <Group justify="space-between" align="flex-start">
        <Group gap="xs">
          <Text fw={500}>{template.nome}</Text>
          <BadgeSituacao situacao={template.situacao} />
        </Group>
        <Group gap="xs">
          <Button variant="default" disabled={emAndamento} onClick={pedirTroca}>
            Trocar
          </Button>
          <Button variant="subtle" color="red" disabled={emAndamento} onClick={() => definirConfirmacao({ acao: 'desvincular' })}>
            Desvincular
          </Button>
        </Group>
      </Group>

      {trocando && (
        <Stack gap="xs">
          <SeletorTemplate
            tipo={tipo}
            rotulo={ROTULO[tipo]}
            valor={{ modo: 'usar', idTemplate, nome: template.nome, situacao: template.situacao }}
            modeloAtual={{ idModelo, versao }}
            desabilitado={emAndamento}
            aoEscolher={escolherNaTroca}
          />
          <Group>
            <Button variant="default" onClick={cancelarTroca}>
              Cancelar troca
            </Button>
          </Group>
        </Stack>
      )}

      {template.situacao === 'RASCUNHO' ? (
        <Stack gap="sm">
          <FormularioRenomear
            tipo={tipo}
            idTemplate={idTemplate}
            nome={template.nome}
            descricao={template.descricao}
            etag={etag}
            aoRecarregar={aoRecarregar}
            aoAlterarSujeira={definirSujoNome}
          />
          <EditorListaCampos
            tipo={tipo}
            idModelo={idModelo}
            versao={versao}
            idTemplate={idTemplate}
            etag={etag}
            campos={template.campos}
            aoRecarregar={aoRecarregar}
            aoAlterarSujeira={definirSujoCampos}
          />
        </Stack>
      ) : (
        <Stack gap="xs">
          <Alert color="blue" title="Somente leitura">
            Este template está publicado e não pode ser alterado. Para editar, copie-o: a cópia vira o template deste modelo.
          </Alert>
          <Group>
            <Button variant="light" disabled={emAndamento} onClick={() => definirCopiando(true)}>
              Copiar para editar
            </Button>
          </Group>
          {template.campos.length > 0 && (
            <Text size="sm">{`Campos: ${template.campos.map((campo) => campo.nomeCampo).join(', ')}`}</Text>
          )}
        </Stack>
      )}

      {copiando && (
        <ModalTemplate
          tipo={tipo}
          origem={{ idTemplate, nome: template.nome, descricao: template.descricao }}
          aoFechar={() => definirCopiando(false)}
          aoCriado={(idCopia, nomeCopia) => aoVincular(idCopia, { nome: nomeCopia, origem: 'criado' })}
        />
      )}

      {confirmacao !== null && (
        <ModalConfirmacao
          confirmacao={confirmacao}
          nomeTemplate={template.nome}
          sujo={sujo}
          aoConfirmar={confirmar}
          aoCancelar={() => definirConfirmacao(null)}
        />
      )}
    </Stack>
  );
}

interface PropriedadesConfirmacao {
  confirmacao: Confirmacao;
  nomeTemplate: string;
  sujo: boolean;
  aoConfirmar: () => void;
  aoCancelar: () => void;
}

// Confirmação única por ação: trocar ou repetir o vínculo com alterações não salvas, e desvincular (que sempre pede).
function ModalConfirmacao({ confirmacao, nomeTemplate, sujo, aoConfirmar, aoCancelar }: PropriedadesConfirmacao) {
  if (confirmacao.acao === 'desvincular') {
    return (
      <Modal opened onClose={aoCancelar} title="Desvincular template" centered>
        <Stack>
          <Text size="sm">
            {`O template ${nomeTemplate} continua no catálogo; só o vínculo deste modelo é removido.`}
            {sujo ? ' As alterações não salvas neste template serão descartadas.' : ''}
          </Text>
          <Group justify="flex-end">
            <Button variant="default" onClick={aoCancelar}>
              Cancelar
            </Button>
            <Button color="red" onClick={aoConfirmar}>
              Desvincular
            </Button>
          </Group>
        </Stack>
      </Modal>
    );
  }

  // Repetir uma desvinculação descarta as alterações com outro verbo: "Desvincular", não "Vincular".
  const repetindoDesvinculacao = confirmacao.acao === 'repetir' && confirmacao.desvinculando;
  const rotuloConfirmar = repetindoDesvinculacao
    ? 'Desvincular mesmo assim'
    : confirmacao.acao === 'repetir'
      ? 'Vincular mesmo assim'
      : 'Trocar mesmo assim';
  const consequencia = repetindoDesvinculacao ? 'Desvincular' : confirmacao.acao === 'repetir' ? 'Vincular' : 'Trocar';
  return (
    <Modal opened onClose={aoCancelar} title="Alterações não salvas" centered>
      <Stack>
        <Text size="sm">
          {`Há alterações não salvas neste template. ${consequencia} descarta essas alterações. Cancelar mantém o vínculo e o texto digitado.`}
        </Text>
        <Group justify="flex-end">
          <Button variant="default" onClick={aoCancelar}>
            Cancelar
          </Button>
          <Button color="red" onClick={aoConfirmar}>
            {rotuloConfirmar}
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
}
