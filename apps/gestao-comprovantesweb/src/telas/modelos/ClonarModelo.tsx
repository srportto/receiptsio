import { useRef, useState } from 'react';
import { Button, Group, Loader, Modal, Stack, Text, Textarea } from '@mantine/core';
import { useNavigate } from 'react-router';
import { useModelo } from '../../api/consultas/modelos.ts';
import { useClonarModelo } from '../../api/comandos/modelos.ts';
import type { components as ComponentesCommand } from '../../api/gerado/command.ts';
import type { components as ComponentesQuery } from '../../api/gerado/query.ts';
import { useIntencao } from '../../api/intencao.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { EstadoErro } from '../../componentes/EstadoErro.tsx';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { separarErrosTemplate, type ErrosSeletor } from './errosTemplate.ts';
import { SeletorTemplate, type EscolhaTemplate } from './SeletorTemplate.tsx';

type CorpoClone = ComponentesCommand['schemas']['ClonagemModelo'];
type ModeloOrigem = ComponentesQuery['schemas']['ModeloDetalhe'];
// Só o nome importa aqui: estrutural e variável têm formatos de campos diferentes, mas o mesmo cabeçalho.
type TemplateOrigem = { nome: string } | null;

// Padrão de cada seletor: copiar da origem quando ela tem aquele template; senão, definir depois.
function opcaoPadraoDe(template: TemplateOrigem): 'copiarDaOrigem' | 'depois' {
  return template ? 'copiarDaOrigem' : 'depois';
}

function escolhaPadraoDe(template: TemplateOrigem): EscolhaTemplate {
  return template ? { modo: 'copiarDaOrigem' } : { modo: 'depois' };
}

// Corpo do clone: a descrição é sempre a de hoje; os ids só entram quando a pessoa escolheu outro template.
// Com tudo no padrão o corpo é igual ao de antes da escolha de template (sem null, que a API recusa).
function montarCorpo(descricao: string, estrutural: EscolhaTemplate, variavel: EscolhaTemplate): CorpoClone {
  const texto = descricao.trim();
  const corpo: CorpoClone = texto === '' ? {} : { descricao: texto };
  if (estrutural.modo === 'usar') corpo.idTemplateEstrutural = estrutural.idTemplate;
  if (variavel.modo === 'usar') corpo.idTemplateVariavel = variavel.idTemplate;
  return corpo;
}

interface PropriedadesClonar {
  idModelo: string;
  versao: number;
  aoFechar: () => void;
}

// Diálogo de clone (requisito "Clonar modelo"). Lê a origem pela query e só monta o formulário com ela carregada.
// Aberto a partir do detalhe e do "Novo modelo", então não depende da tela. Esc e clique fora não fecham:
// o diálogo tem seletores com modais próprios, e fechar por engano perderia as escolhas.
export function DialogoClonar({ idModelo, versao, aoFechar }: PropriedadesClonar) {
  const origem = useModelo(idModelo, versao);
  // O clone fica aqui (e não no formulário) para o fechamento saber se há envio em andamento.
  const clonar = useClonarModelo();
  // Com o clone em andamento o diálogo não fecha: fechar antes da resposta deixaria a versão nova sem destino.
  function fechar() {
    if (!clonar.isPending) aoFechar();
  }

  return (
    <Modal
      opened
      onClose={fechar}
      title="Clonar modelo"
      centered
      size={1100}
      closeOnEscape={false}
      closeOnClickOutside={false}
      closeButtonProps={{ 'aria-label': 'Fechar' }}
    >
      {/* Erro só bloqueia sem dados: uma releitura que falha com a origem já lida mantém o formulário montado. */}
      {origem.data === undefined && origem.isPending && <Loader aria-label="Carregando modelo de origem" />}
      {origem.data === undefined && origem.isError && (
        <Stack>
          <EstadoErro erro={origem.error} aoTentarNovamente={() => void origem.refetch()} />
          <Group justify="flex-end">
            <Button variant="default" onClick={aoFechar}>
              Cancelar
            </Button>
          </Group>
        </Stack>
      )}
      {origem.data !== undefined && (
        <FormularioClonar idModelo={idModelo} versao={versao} origem={origem.data} aoFechar={aoFechar} clonar={clonar} />
      )}
    </Modal>
  );
}

interface PropriedadesFormulario {
  idModelo: string;
  versao: number;
  origem: ModeloOrigem;
  aoFechar: () => void;
  clonar: ReturnType<typeof useClonarModelo>;
}

// Formulário do clone. Montado só com a origem carregada, então a descrição já vem preenchida.
// Um clique em "Criar clone" envia uma única requisição; repetir só acontece por "Tentar novamente" (mesma chave).
function FormularioClonar({ idModelo, versao, origem, aoFechar, clonar }: PropriedadesFormulario) {
  const navegar = useNavigate();
  const [descricao, definirDescricao] = useState(origem.descricao);
  const [escolhaEstrutural, definirEscolhaEstrutural] = useState<EscolhaTemplate>(() =>
    escolhaPadraoDe(origem.templateEstrutural),
  );
  const [escolhaVariavel, definirEscolhaVariavel] = useState<EscolhaTemplate>(() =>
    escolhaPadraoDe(origem.templateVariavel),
  );
  // Erro geral (aviso comum) e erro de cada seletor. O erro de um seletor some quando a pessoa troca a escolha dele.
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const [errosSeletor, definirErrosSeletor] = useState<ErrosSeletor>({});
  const corpo = montarCorpo(descricao, escolhaEstrutural, escolhaVariavel);
  // A chave muda quando o corpo muda (descrição ou escolha); um 503 seguido de reenvio sem mudança reaproveita a chave.
  const intencao = useIntencao(corpo);
  // Guarda síncrona contra duplo clique: a segunda ação chega antes do re-render que desabilita o botão.
  const enviando = useRef(false);

  function escolherEstrutural(escolha: EscolhaTemplate) {
    definirEscolhaEstrutural(escolha);
    definirErrosSeletor((atual) => ({ ...atual, estrutural: undefined }));
  }

  function escolherVariavel(escolha: EscolhaTemplate) {
    definirEscolhaVariavel(escolha);
    definirErrosSeletor((atual) => ({ ...atual, variavel: undefined }));
  }

  function confirmar() {
    if (enviando.current) return;
    enviando.current = true;
    definirErro(undefined);
    definirErrosSeletor({});
    clonar.mutate(
      { idModelo, versao, corpo, chave: intencao.chave },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          aoFechar();
          // Abre o editor da versão devolvida pela API (não calcula o número da versão).
          navegar(`/modelos/${resultado.dados.idModelo}/versoes/${resultado.dados.versao}/editar`);
        },
        onError: (falha) => {
          enviando.current = false;
          if (!(falha instanceof ErroDeApi)) return;
          const { porSeletor, geral } = separarErrosTemplate(falha);
          definirErrosSeletor(porSeletor);
          definirErro(geral);
        },
      },
    );
  }

  return (
    <Stack>
      <Text size="sm">
        Cria o próximo rascunho deste modelo. Os templates que você não trocar são copiados em rascunho. A versão
        atual não muda.
      </Text>
      <Textarea
        label="Descrição da nova versão (opcional)"
        description="Vazio: a nova versão herda a descrição desta."
        autosize
        minRows={2}
        value={descricao}
        onChange={(evento) => definirDescricao(evento.currentTarget.value)}
      />
      <section aria-label="Template estrutural">
        <SeletorTemplate
          tipo="estrutural"
          rotulo="Template estrutural"
          valor={escolhaEstrutural}
          aoEscolher={escolherEstrutural}
          opcaoPadrao={opcaoPadraoDe(origem.templateEstrutural)}
          nomeOrigem={origem.templateEstrutural?.nome}
          erro={errosSeletor.estrutural}
          desabilitado={clonar.isPending}
        />
      </section>
      <section aria-label="Template variável">
        <SeletorTemplate
          tipo="variavel"
          rotulo="Template variável"
          valor={escolhaVariavel}
          aoEscolher={escolherVariavel}
          opcaoPadrao={opcaoPadraoDe(origem.templateVariavel)}
          nomeOrigem={origem.templateVariavel?.nome}
          erro={errosSeletor.variavel}
          desabilitado={clonar.isPending}
        />
      </section>
      {erro && <AvisoErroSalvar erro={erro} aoTentarNovamente={confirmar} />}
      <Group justify="flex-end">
        <Button variant="default" onClick={aoFechar} disabled={clonar.isPending}>
          Cancelar
        </Button>
        <Button onClick={confirmar} loading={clonar.isPending} disabled={clonar.isPending}>
          Criar clone
        </Button>
      </Group>
    </Stack>
  );
}
