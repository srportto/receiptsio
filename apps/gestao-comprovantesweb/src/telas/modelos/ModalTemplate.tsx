import { useRef, useState, type FormEvent } from 'react';
import { Alert, Button, Group, Modal, Stack, Text, TextInput, Textarea } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { useCriarTemplate } from '../../api/comandos/templates.ts';
import { useIntencao } from '../../api/intencao.ts';
import type { TipoTemplate } from '../../api/chaves.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';

// Espelha o contrato `TemplateCriacao`: nome não vazio, até 100 caracteres, descrição opcional.
export const esquemaTemplate = z.object({
  nome: z
    .string()
    .trim()
    .min(1, 'Informe o nome do template.')
    .max(100, 'O nome pode ter no máximo 100 caracteres.'),
  descricao: z.string().trim().max(1000, 'A descrição pode ter no máximo 1000 caracteres.'),
});

type Valores = z.infer<typeof esquemaTemplate>;

// Limite do nome do contrato e sufixo sugerido na cópia. O sufixo é preservado; a origem é truncada.
const LIMITE_NOME = 100;
const SUFIXO_COPIA = ' (cópia)';

// Template de origem da cópia: id (vai como `idTemplateOrigem`), nome e descrição sugeridos.
export interface OrigemCopia {
  idTemplate: string;
  nome: string;
  descricao: string | null;
}

// Nome sugerido na cópia: "<nome da origem> (cópia)", com no máximo 100 caracteres no total.
export function nomeSugeridoCopia(nomeOrigem: string): string {
  return nomeOrigem.slice(0, LIMITE_NOME - SUFIXO_COPIA.length) + SUFIXO_COPIA;
}

interface PropriedadesModal {
  tipo: TipoTemplate;
  // Presente só na cópia: sem ela, o modal cria um template vazio.
  origem?: OrigemCopia;
  aoFechar: () => void;
  // Chamado quando o template foi criado (POST 201). O vínculo ao modelo é feito pelo editor ou pelo seletor.
  aoCriado: (idTemplate: string, nome: string) => void;
}

// Diálogo de criação de template (design D8). Montado a cada abertura, então cada abertura tem chave nova.
// O POST não repete sozinho: "Criar template" (ou "Criar cópia") reenvia com a mesma chave só por decisão da pessoa.
export function ModalTemplate({ tipo, origem, aoFechar, aoCriado }: PropriedadesModal) {
  const rotulo = tipo === 'estrutural' ? 'estrutural' : 'variável';
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const criar = useCriarTemplate(tipo);
  // Guarda síncrona contra duplo clique: a segunda submissão chega antes de a validação assíncrona terminar.
  const enviando = useRef(false);
  const formulario = useForm<Valores>({
    resolver: zodResolver(esquemaTemplate),
    defaultValues: {
      nome: origem ? nomeSugeridoCopia(origem.nome) : '',
      descricao: origem?.descricao ?? '',
    },
  });
  const valoresAtuais = useWatch({ control: formulario.control });
  const intencao = useIntencao(valoresAtuais);
  const { register, handleSubmit, formState: { errors } } = formulario;

  function enviar(dados: Valores) {
    definirErro(undefined);
    criar.mutate(
      {
        corpo: {
          nome: dados.nome,
          descricao: dados.descricao === '' ? null : dados.descricao,
          ...(origem ? { idTemplateOrigem: origem.idTemplate } : {}),
        },
        chave: intencao.chave,
      },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          aoCriado(resultado.dados.idTemplate, resultado.dados.nome);
          aoFechar();
        },
        onError: (falha) => {
          enviando.current = false;
          if (falha instanceof ErroDeApi) definirErro(falha);
        },
      },
    );
  }

  // O modal fica num portal, mas o React ainda o liga ao <form> da tela que o abriu: o submit não pode borbulhar.
  function submeter(evento: FormEvent<HTMLFormElement>) {
    evento.stopPropagation();
    if (enviando.current) return;
    enviando.current = true;
    void handleSubmit(enviar, () => {
      enviando.current = false;
    })(evento);
  }

  // Com a criação em andamento o modal não fecha: sem isso, o template criado chegaria ao pai depois de desmontado e
  // reabrir o modal criaria outro. Depois de erro (ou sucesso), fechar volta a funcionar.
  function fecharSeLivre() {
    if (!criar.isPending) aoFechar();
  }

  const erroOrigem = erro?.errosPorCampo.idTemplateOrigem !== undefined;
  const titulo = origem ? `Copiar template ${rotulo}` : `Criar template ${rotulo}`;
  const textoBotao = origem ? 'Criar cópia' : 'Criar template';

  return (
    <Modal
      opened
      onClose={fecharSeLivre}
      title={titulo}
      centered
      closeButtonProps={{ 'aria-label': 'Fechar' }}
    >
      <form onSubmit={submeter} noValidate>
        <Stack>
          <TextInput label="Nome do template" error={errors.nome?.message} {...register('nome')} />
          <Textarea label="Descrição do template" autosize minRows={2} error={errors.descricao?.message} {...register('descricao')} />
          {erroOrigem && (
            <Alert color="red" title="Template de origem indisponível">
              <Text size="sm">
                O template que você copiou não existe mais ou não é do tipo {rotulo}. Feche e escolha outro template.
              </Text>
            </Alert>
          )}
          {erro && !erroOrigem && <AvisoErroSalvar erro={erro} aoRecarregar={() => definirErro(undefined)} />}
          <Group justify="flex-end">
            <Button variant="default" onClick={aoFechar} disabled={criar.isPending}>
              Cancelar
            </Button>
            <Button type="submit" loading={criar.isPending}>
              {erro?.tipo === 'indisponivel' ? 'Tentar novamente' : textoBotao}
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
}
