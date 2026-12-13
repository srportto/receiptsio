import { useRef, useState } from 'react';
import { Button, Group, Modal, Stack, Text, Textarea } from '@mantine/core';
import { useNavigate } from 'react-router';
import { useClonarModelo } from '../../api/comandos/modelos.ts';
import { useIntencao } from '../../api/intencao.ts';
import { ErroDeApi } from '../../api/problema.ts';
import { AvisoErroSalvar } from './AvisoErroSalvar.tsx';

interface PropriedadesClonar {
  idModelo: string;
  versao: number;
  // Descrição da origem: vem preenchida no campo opcional da nova versão.
  descricaoOrigem: string;
  aoFechar: () => void;
}

// Diálogo de clone (requisito "Clonar modelo"). Montado a cada abertura, então cada abertura tem chave nova.
// Um clique em "Criar clone" envia uma única requisição; repetir só acontece por "Tentar novamente" (mesma chave).
export function DialogoClonar({ idModelo, versao, descricaoOrigem, aoFechar }: PropriedadesClonar) {
  const navegar = useNavigate();
  const clonar = useClonarModelo();
  const [descricao, definirDescricao] = useState(descricaoOrigem);
  const [erro, definirErro] = useState<ErroDeApi | undefined>(undefined);
  // Chave muda só se a descrição mudar (um 503 seguido de reenvio com o mesmo texto reaproveita a chave).
  const intencao = useIntencao({ descricao: descricao.trim() });
  // Guarda síncrona contra duplo clique: a segunda ação chega antes do re-render que desabilita o botão.
  const enviando = useRef(false);

  function confirmar() {
    if (enviando.current) return;
    enviando.current = true;
    definirErro(undefined);
    const texto = descricao.trim();
    clonar.mutate(
      { idModelo, versao, corpo: texto === '' ? {} : { descricao: texto }, chave: intencao.chave },
      {
        onSuccess: (resultado) => {
          intencao.concluir();
          aoFechar();
          // Abre o editor da versão devolvida pela API (não calcula o número da versão).
          navegar(`/modelos/${resultado.dados.idModelo}/versoes/${resultado.dados.versao}/editar`);
        },
        onError: (falha) => {
          enviando.current = false;
          if (falha instanceof ErroDeApi) definirErro(falha);
        },
      },
    );
  }

  return (
    <Modal opened onClose={aoFechar} title="Clonar modelo" centered>
      <Stack>
        <Text size="sm">
          Cria o próximo rascunho deste modelo, com os templates copiados em rascunho. A versão atual não muda.
        </Text>
        <Textarea
          label="Descrição da nova versão (opcional)"
          description="Vazio: a nova versão herda a descrição desta."
          autosize
          minRows={2}
          value={descricao}
          onChange={(evento) => definirDescricao(evento.currentTarget.value)}
        />
        {erro && <AvisoErroSalvar erro={erro} aoTentarNovamente={confirmar} />}
        <Group justify="flex-end">
          <Button variant="default" onClick={aoFechar}>
            Cancelar
          </Button>
          <Button onClick={confirmar} loading={clonar.isPending} disabled={clonar.isPending}>
            Criar clone
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
}
