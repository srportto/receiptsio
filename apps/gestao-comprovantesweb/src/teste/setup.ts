import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { setupServer } from 'msw/node';

// O jsdom não implementa ResizeObserver; componentes do Mantine (tabelas, paginação, modal) o usam.
if (typeof globalThis.ResizeObserver === 'undefined') {
  globalThis.ResizeObserver = class {
    observe(): void {}
    unobserve(): void {}
    disconnect(): void {}
  } as unknown as typeof ResizeObserver;
}

// Sem `globals` no Vitest, o Testing Library não limpa o DOM sozinho: a limpeza é feita aqui.
afterEach(() => cleanup());

// O Mantine consulta window.matchMedia; o jsdom não implementa.
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  configurable: true,
  value: (consulta: string): MediaQueryList => ({
    matches: false,
    media: consulta,
    onchange: null,
    addListener: () => undefined,
    removeListener: () => undefined,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    dispatchEvent: () => false,
  }),
});

// Servidor MSW compartilhado pelos testes. Qualquer requisição sem handler é erro,
// para que um teste não dependa de rede real nem passe por engano.
export const servidor = setupServer();

// No MSW 3 a opção chama-se `onUnhandledFrame` (antes `onUnhandledRequest`).
beforeAll(() => servidor.listen({ onUnhandledFrame: 'error' }));
afterEach(() => servidor.resetHandlers());
afterAll(() => servidor.close());
