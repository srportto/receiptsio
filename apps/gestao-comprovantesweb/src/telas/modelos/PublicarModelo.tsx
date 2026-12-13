import { useRef, useState } from 'react';
import { Button, Group, Modal, Stack, Text } from '@mantine/core';
import { notifications } from '@mantine/notifications';
import { useQueryClient, type QueryClient } from '@tanstack/react-query';
import { buscarModeloEditavel, usePublicarModelo, type VariaveisPublicarModelo } from '../../api/comandos/modelos.ts';
import { chaves } from '../../api/chaves.ts';
import type { ComEtag } from '../../api/etag.ts';
import { useIntencao } from '../../api/intencao.ts';
import { ErroDeApi } from '../../api/problema.ts';
import type { components } from '../../api/gerado/command.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';

type Modelo = components['schemas']['Modelo'];

interface PropriedadesPublicar {
  idModelo: string;
  versao: number;
  aoFechar: () => void;
  // Falhas que não se repetem sozinhas (422, 409, 412...) vão para a tela, junto do checklist.
  aoErro: (erro: ErroDeApi) => void;
}

// ETag atual do modelo, lido na command no instante da confirmação. Não usa o cache: o ETag guardado pode estar
// velho (outra pessoa salvou), e publicar com ele daria 412. `staleTime: 0` força o GET; o detalhe da query não traz ETag.
async function etagAtual(cliente: QueryClient, idModelo: string, versao: number): Promise<string> {
  const lido = await cliente.fetchQuery<ComEtag<Modelo>>({
    queryKey: chaves.modeloEditavel(idModelo, versao),
    queryFn: () => buscarModeloEditavel(idModelo, versao),
    staleTime: 0,
  });
  return lido.etag;
}

// Diálogo de publicação (requisito "Publicar modelo"). Confirmar busca o ETag e envia POST com If-Match.
export function DialogoPublicar({ idModelo, versao, aoFechar, aoErro }: PropriedadesPublicar) {
  const cliente = useQueryClient();
  const publicar = usePublicarModelo();
  // Montado a cada abertura: cada abertura do diálogo tem chave nova.
  const intencao = useIntencao({ idModelo, versao });
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  const enviando = useRef(false);

  // Falha de rede ou indisponibilidade pode ser repetida aqui (mesma chave); as demais vão para a tela.
  function tratarFalha(falha: unknown) {
    enviando.current = false;
    if (!(falha instanceof ErroDeApi)) return;
    if (falha.tipo === 'indisponivel' || falha.tipo === 'rede') {
      definirErro(falha);
      return;
    }
    aoFechar();
    aoErro(falha);
  }

  async function confirmar() {
    if (enviando.current) return;
    enviando.current = true;
    definirErro(undefined);
    try {
      const etag = await etagAtual(cliente, idModelo, versao);
      const variaveis: VariaveisPublicarModelo = { idModelo, versao, etag, chave: intencao.chave };
      publicar.mutate(variaveis, {
        onSuccess: () => {
          intencao.concluir();
          aoFechar();
          notifications.show({ color: 'green', message: `${idModelo} v${versao} publicado` });
        },
        onError: tratarFalha,
      });
    } catch (falha) {
      tratarFalha(falha);
    }
  }

  return (
    <Modal opened onClose={aoFechar} title="Publicar modelo" centered>
      <Stack>
        <Text size="sm">
          {`Publicar ${idModelo} v${versao} torna esta versão ATIVO e imutável. Publicar não inativa as outras versões ativas do modelo.`}
        </Text>
        {erro && <AvisoErroSalvar erro={erro} aoTentarNovamente={() => void confirmar()} />}
        <Group justify="flex-end">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          <Button onClick={() => void confirmar()} loading={publicar.isPending} disabled={publicar.isPending}>
            Confirmar publicação
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
}
