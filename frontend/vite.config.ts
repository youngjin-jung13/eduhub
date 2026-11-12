import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// /api 요청은 백엔드(8080)로 프록시하므로 CORS 설정이 필요 없다.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 3001,
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
