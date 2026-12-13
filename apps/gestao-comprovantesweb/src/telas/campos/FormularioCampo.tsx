import { useState } from 'react';
import { Alert, Button, Group, Modal, NativeSelect, Stack, Text, TextInput, Textarea } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { useCriarCampo } from '../../api/comandos/campos.ts';
import { ErroDeApi, rotuloCaminho } from '../../api/problema.ts';
import type { components } from '../../api/gerado/command.ts';
import { useIntencao } from '../../api/intencao.ts';
import { TIPOS_DADO } from '../../utilitarios/parametros.ts';

// Espelha o contrato `CampoCriacao` da command: nomeCampo (texto não vazio, até 100), tipoDado e descricaoBase opcional.
const esquema = z.object({
  nomeCampo: z
    .string()
    .trim()
    .min(1, 'Informe o nome do campo.')
    .max(100, 'O nome pode ter no máximo 100 caracteres.'),
  tipoDado: z.enum(TIPOS_DADO),
  descricaoBase: z.string().trim(),
});

type Valores = z.infer<typeof esquema>;

interface PropriedadesFormulario {
  aberto: boolean;
  aoFechar: () => void;
  // Recebe o campo criado (201), para quem chamou o modal (ex.: o editor da lista de campos) usá-lo.
  aoCriado?: (campo: components['schemas']['Campo']) => void;
}

// Modal de criação de campo. Só é montado enquanto aberto: cada abertura começa com o formulário vazio
// (sem o texto da abertura anterior) e com uma Idempotency-Key nova.
export function FormularioCampo(propriedades: PropriedadesFormulario) {
  if (!propriedades.aberto) return null;
  return <FormularioCampoAberto {...propriedades} />;
}

// A Idempotency-Key vem de `useIntencao`: repetir o envio com os mesmos dados reaproveita a chave;
// alterar os dados gera uma intenção nova.
function FormularioCampoAberto({ aoFechar, aoCriado }: Omit<PropriedadesFormulario, 'aberto'>) {
  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<Valores>({
    resolver: zodResolver(esquema),
    defaultValues: { nomeCampo: '', tipoDado: 'TEXTO', descricaoBase: '' },
  });
  const [erroGeral, definirErroGeral] = useState<ErroDeApi | undefined>(undefined);
  // 422 de parâmetros que este formulário não exibe (ex.: `tipoOrigem`): vão para um aviso geral, sem sumir.
  const [avisosGerais, definirAvisosGerais] = useState<string[]>([]);
  const criar = useCriarCampo();
  // Valores atuais do formulário: mudança neles gera uma intenção nova (chave nova).
  const valoresAtuais = useWatch({ control });
  const intencao = useIntencao(valoresAtuais);

  function enviar(valores: Valores) {
    definirErroGeral(undefined);
    definirAvisosGerais([]);
    criar.mutate(
      {
        corpo: {
          nomeCampo: valores.nomeCampo,
          tipoDado: valores.tipoDado,
          descricaoBase: valores.descricaoBase === '' ? null : valores.descricaoBase,
        },
        chave: intencao.chave,
      },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          aoCriado?.(resultado.dados);
          aoFechar();
        },
        onError: (erro) => {
          if (!(erro instanceof ErroDeApi)) return;
          if (erro.tipo === 'conflito') {
            // 409: nome e tipo repetidos. A mensagem da API vai no campo nome, onde a pessoa corrige.
            setError('nomeCampo', { type: 'server', message: erro.detalhe ?? erro.titulo });
            return;
          }
          if (erro.tipo === 'validacao' && Object.keys(erro.errosPorCampo).length > 0) {
            const sobras: string[] = [];
            for (const [caminho, mensagens] of Object.entries(erro.errosPorCampo)) {
              if (caminho === 'nomeCampo' || caminho === 'tipoDado' || caminho === 'descricaoBase') {
                setError(caminho, { type: 'server', message: mensagens.join(' ') });
              } else {
                sobras.push(`${rotuloCaminho(caminho)}: ${mensagens.join(' ')}`);
              }
            }
            definirAvisosGerais(sobras);
            return;
          }
          definirErroGeral(erro);
        },
      },
    );
  }

  const enviando = criar.isPending;

  return (
    <Modal opened onClose={aoFechar} title="Novo campo" centered>
      <form onSubmit={handleSubmit(enviar)} noValidate>
        <Stack>
          <TextInput
            label="Nome do campo"
            required
            error={errors.nomeCampo?.message}
            {...register('nomeCampo')}
          />
          <NativeSelect label="Tipo de dado" data={[...TIPOS_DADO]} error={errors.tipoDado?.message} {...register('tipoDado')} />
          <Textarea label="Descrição base (opcional)" error={errors.descricaoBase?.message} {...register('descricaoBase')} />

          {avisosGerais.length > 0 && (
            <Alert color="red" title="Revise os dados informados">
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
            <Alert color={erroGeral.tipo === 'indisponivel' ? 'orange' : 'red'} title={erroGeral.titulo}>
              {erroGeral.tipo === 'indisponivel'
                ? 'O serviço de escrita está indisponível. Tente novamente: o envio usa a mesma chave, então não cria o campo duas vezes.'
                : 'Não foi possível criar o campo. Tente novamente mais tarde.'}
            </Alert>
          )}

          <Group justify="flex-end">
            <Button variant="default" onClick={aoFechar}>
              Cancelar
            </Button>
            <Button type="submit" loading={enviando}>
              {erroGeral?.tipo === 'indisponivel' ? 'Tentar novamente' : 'Criar campo'}
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
}
