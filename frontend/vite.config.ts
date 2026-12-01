import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      // 开发期把 /api 代理到本地后端，生产由 Nginx 同源反代
      '/api': {
        target: 'http://localhost:8081',
        changeOrigin: true
      }
    }
  }
})
