import { useState } from 'react';
import { Button, Group, Modal, Stack, TextInput, Textarea } from '@mantine/core';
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

interface PropriedadesModal {
  tipo: TipoTemplate;
  aoFechar: () => void;
  // Chamado quando o template foi criado (POST 201). O vínculo ao modelo é feito pelo editor.
  aoCriado: (idTemplate: string, nome: string) => void;
}

// Diálogo de criação de template (design D8). Montado a cada abertura, então cada abertura tem chave nova.
// O POST não repete sozinho: "Criar template" reenvia com a mesma chave só por decisão da pessoa.
export function ModalTemplate({ tipo, aoFechar, aoCriado }: PropriedadesModal) {
  const rotulo = tipo === 'estrutural' ? 'estrutural' : 'variável';
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const criar = useCriarTemplate(tipo);
  const formulario = useForm<Valores>({
    resolver: zodResolver(esquemaTemplate),
    defaultValues: { nome: '', descricao: '' },
  });
  const valoresAtuais = useWatch({ control: formulario.control });
  const intencao = useIntencao(valoresAtuais);
  const { register, handleSubmit, formState: { errors } } = formulario;

  function enviar(dados: Valores) {
    definirErro(undefined);
    criar.mutate(
      {
        corpo: { nome: dados.nome, descricao: dados.descricao === '' ? null : dados.descricao },
        chave: intencao.chave,
      },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          aoCriado(resultado.dados.idTemplate, resultado.dados.nome);
          aoFechar();
        },
        onError: (falha) => {
          if (falha instanceof ErroDeApi) definirErro(falha);
        },
      },
    );
  }

  return (
    <Modal opened onClose={aoFechar} title={`Criar template ${rotulo}`} centered>
      <form onSubmit={handleSubmit(enviar)} noValidate>
        <Stack>
          <TextInput label="Nome do template" error={errors.nome?.message} {...register('nome')} />
          <Textarea label="Descrição do template" autosize minRows={2} error={errors.descricao?.message} {...register('descricao')} />
          {erro && <AvisoErroSalvar erro={erro} aoRecarregar={() => definirErro(undefined)} />}
          <Group justify="flex-end">
            <Button variant="default" onClick={aoFechar}>
              Cancelar
            </Button>
            <Button type="submit" loading={criar.isPending}>
              {erro?.tipo === 'indisponivel' ? 'Tentar novamente' : 'Criar template'}
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
}
