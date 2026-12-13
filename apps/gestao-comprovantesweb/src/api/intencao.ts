import { useCallback, useState } from 'react';

// Guarda a Idempotency-Key de uma intenção de escrita. A mesma chave é reutilizada em toda repetição
// (inclusive depois de 503 ou falha de rede) enquanto os dados não mudam. A chave é trocada quando os
// dados mudam, quando o componente é montado de novo (nova abertura) e depois de `concluir()` (sucesso).

interface EstadoIntencao {
  chave: string;
  assinatura: string;
  concluida: boolean;
}

// Ordena as chaves dos objetos recursivamente, para que a mesma informação gere sempre a mesma assinatura.
function ordenarChaves(valor: unknown): unknown {
  if (Array.isArray(valor)) return valor.map(ordenarChaves);
  if (typeof valor === 'object' && valor !== null) {
    const registro: Record<string, unknown> = {};
    for (const chave of Object.keys(valor).sort()) {
      registro[chave] = ordenarChaves((valor as Record<string, unknown>)[chave]);
    }
    return registro;
  }
  return valor;
}

// Assinatura estável dos dados do formulário, usada para detectar mudança.
function assinar(dados: unknown): string {
  return JSON.stringify(ordenarChaves(dados)) ?? '';
}

export interface Intencao {
  chave: string;
  concluir: () => void;
}

export function useIntencao(dados: unknown): Intencao {
  const assinatura = assinar(dados);
  const [estado, definirEstado] = useState<EstadoIntencao>(() => ({
    chave: crypto.randomUUID(),
    assinatura,
    concluida: false,
  }));

  // Dados alterados ou intenção já concluída: começa uma intenção nova, com chave nova.
  let vigente = estado;
  if (estado.assinatura !== assinatura || estado.concluida) {
    vigente = { chave: crypto.randomUUID(), assinatura, concluida: false };
    definirEstado(vigente);
  }

  const concluir = useCallback(() => {
    definirEstado((anterior) => ({ ...anterior, concluida: true }));
  }, []);

  return { chave: vigente.chave, concluir };
}
