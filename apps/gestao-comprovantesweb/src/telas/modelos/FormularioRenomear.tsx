import { useEffect, useState } from 'react';
import { Button, Group, Stack, TextInput, Textarea } from '@mantine/core';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { useAlterarTemplate, useEscritaTemplateEmCurso } from '../../api/comandos/templates.ts';
import type { TipoTemplate } from '../../api/chaves.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';
import { esquemaTemplate } from './ModalTemplate.tsx';

interface PropriedadesRenomear {
  tipo: TipoTemplate;
  idTemplate: string;
  nome: string;
  descricao: string | null;
  etag: string;
  aoRecarregar: () => void;
  // Informa ao bloco se há alteração não salva (para pedir confirmação antes de trocar ou desvincular).
  aoAlterarSujeira: (sujo: boolean) => void;
}

// Renomear template e alterar a descrição enquanto RASCUNHO: PATCH com If-Match do ETag do template.
export function FormularioRenomear({ tipo, idTemplate, nome, descricao, etag, aoRecarregar, aoAlterarSujeira }: PropriedadesRenomear) {
  const formulario = useForm<z.infer<typeof esquemaTemplate>>({
    resolver: zodResolver(esquemaTemplate),
    defaultValues: { nome, descricao: descricao ?? '' },
  });
  const alterar = useAlterarTemplate(tipo);
  // Nome e lista do mesmo template usam o mesmo ETag: enquanto uma escrita está em curso, a outra espera (evita 412 próprio).
  const escritaEmCurso = useEscritaTemplateEmCurso(idTemplate);
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const { errors, isDirty } = formulario.formState;

  // Ao desmontar (troca ou saída do template), a alteração deixa de existir: o bloco é avisado com `false`.
  useEffect(() => {
    aoAlterarSujeira(isDirty);
  }, [isDirty, aoAlterarSujeira]);
  useEffect(() => () => aoAlterarSujeira(false), [aoAlterarSujeira]);

  function enviar(dados: z.infer<typeof esquemaTemplate>) {
    definirErro(undefined);
    alterar.mutate(
      {
        idTemplate,
        etag,
        corpo: { nome: dados.nome, descricao: dados.descricao === '' ? null : dados.descricao },
      },
      {
        // Salvo: o texto gravado vira a referência, e o formulário deixa de estar sujo.
        onSuccess: (resultado) => formulario.reset({ nome: resultado.dados.nome, descricao: resultado.dados.descricao ?? '' }),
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
          <Button type="submit" variant="light" loading={alterar.isPending} disabled={escritaEmCurso}>
            Salvar nome e descrição
          </Button>
        </Group>
      </Stack>
    </form>
  );
}
