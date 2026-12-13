/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Servidor de desenvolvimento só em loopback. As APIs não têm CORS: o navegador
// fala com elas pelo proxy abaixo, na mesma origem.
export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: Number(process.env.PORTAL_PORT ?? 5173),
    strictPort: true,
    proxy: {
      '/api/query': {
        target: process.env.QUERY_URL ?? 'http://localhost:9080',
        changeOrigin: true,
        rewrite: (caminho) => caminho.replace(/^\/api\/query/, ''),
      },
      '/api/command': {
        target: process.env.COMMAND_URL ?? 'http://localhost:9081',
        changeOrigin: true,
        rewrite: (caminho) => caminho.replace(/^\/api\/command/, ''),
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/teste/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
  },
});
