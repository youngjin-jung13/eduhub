import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// /api 요청은 백엔드로 프록시하므로 CORS 설정이 필요 없다.
// 기본 대상은 로컬 데모 백엔드(8082, local 프로필 + db/seed-local).
// 다른 백엔드를 쓰려면 EDUHUB_API_TARGET으로 지정한다.
//   예) EDUHUB_API_TARGET=http://localhost:8080 npm run dev
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', 'EDUHUB_');
  return {
    plugins: [react()],
    server: {
      port: 3000,
      strictPort: true,
      proxy: {
        '/api': env.EDUHUB_API_TARGET || 'http://localhost:8082',
      },
    },
  };
});
