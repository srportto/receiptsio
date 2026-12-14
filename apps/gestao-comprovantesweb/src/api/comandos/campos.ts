import { useMutation, useQueryClient } from '@tanstack/react-query';
import { clienteCommand } from '../clientes.ts';
import type { components } from '../gerado/command.ts';
import { executar } from '../executar.ts';
import { invalidarChaves } from '../chaves.ts';

export interface VariaveisCriarCampo {
  corpo: components['schemas']['CampoCriacao'];
  // Idempotency-Key da intenção (vinda de useIntencao).
  chave: string;
}

// Cria um campo na command. Não repete sozinho. Sucesso invalida a lista de campos.
export function useCriarCampo() {
  const cliente = useQueryClient();
  return useMutation({
    mutationFn: ({ corpo, chave }: VariaveisCriarCampo) =>
      executar(() =>
        clienteCommand.POST('/campos', {
          body: corpo,
          params: { header: { 'Idempotency-Key': chave } },
        }),
      ),
    // Sem `return` (ver useCriarTemplate): a releitura da lista fica em segundo plano (design D10).
    onSuccess: () => {
      void invalidarChaves(cliente, ['campos']);
    },
  });
}
