import { useRef, useState, type FormEvent } from 'react';
import { Alert, Anchor, Button, Group, Stack, TextInput, Textarea, Title } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { z } from 'zod';
import { useCriarModelo } from '../../api/comandos/modelos.ts';
import { useIntencao } from '../../api/intencao.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';

// Espelha o contrato `ModeloCriacao`: idModelo no padrão ^[A-Z0-9_]{1,10}$ e descrição com algum caractere não branco.
// Não há campo de versão: a versão 1 é atribuída pela command.
const esquema = z.object({
  idModelo: z
    .string()
    .regex(/^[A-Z0-9_]{1,10}$/, 'Use de 1 a 10 letras maiúsculas, números ou _, sem espaços.'),
  descricao: z
    .string()
    .trim()
    .min(1, 'Informe a descrição do modelo.')
    .max(1000, 'A descrição pode ter no máximo 1000 caracteres.'),
});

type Valores = z.infer<typeof esquema>;

// Tela "Novo modelo" (tarefa 4.1). Em sucesso abre o editor da versão devolvida pela API.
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
  const [codigoEnviado, definirCodigoEnviado] = useState('');
  const envioEmCurso = useRef(false);
  // Valores atuais: mudança neles gera uma intenção nova (chave nova); repetição sem mudança reaproveita a chave.
  const valoresAtuais = useWatch({ control });
  const intencao = useIntencao(valoresAtuais);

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
    definirCodigoEnviado(valores.idModelo);
    criar.mutate(
      {
        corpo: { idModelo: valores.idModelo, descricao: valores.descricao },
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
          if (erro.tipo === 'validacao' && erro.errosPorCampo.idModelo) {
            setError('idModelo', { type: 'server', message: erro.errosPorCampo.idModelo.join(' ') });
            return;
          }
          definirErroGeral(erro);
        },
      },
    );
  }

  const enviando = criar.isPending;

  return (
    <Stack>
      <Title order={2}>Novo modelo</Title>
      <form onSubmit={aoEnviar} noValidate>
        <Stack maw={560}>
          <Controller
            name="idModelo"
            control={control}
            render={({ field }) => (
              <TextInput
                label="Código do modelo"
                description="Até 10 letras maiúsculas, números ou _. Ex.: COMPPIX"
                value={field.value}
                onChange={(evento) => field.onChange(evento.currentTarget.value.toUpperCase())}
                onBlur={field.onBlur}
                name={field.name}
                ref={field.ref}
                error={errors.idModelo?.message}
              />
            )}
          />
          <Textarea label="Descrição" autosize minRows={2} error={errors.descricao?.message} {...register('descricao')} />

          {erroGeral?.tipo === 'conflito' && (
            <Alert color="orange" title="Modelo já existe">
              <Stack gap="xs">
                <span>{erroGeral.detalhe ?? erroGeral.titulo}</span>
                <Anchor component={Link} to={`/modelos?idModelo=${codigoEnviado}`} size="sm">
                  {`Ver as versões de ${codigoEnviado} para clonar uma delas`}
                </Anchor>
              </Stack>
            </Alert>
          )}

          {/* Repetir usa a mesma Idempotency-Key enquanto os dados não mudarem (ver useIntencao). */}
          {erroGeral && erroGeral.tipo !== 'conflito' && (
            <AvisoErroSalvar erro={erroGeral} aoTentarNovamente={() => void handleSubmit(enviar)()} />
          )}

          <Group justify="flex-end">
            <Button type="submit" loading={enviando}>
              Criar modelo
            </Button>
          </Group>
        </Stack>
      </form>
    </Stack>
  );
}
