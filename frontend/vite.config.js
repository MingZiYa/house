import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 后端 Spring Boot 默认 8080；开发用 proxy 免跨域，生产 build 直接输出到 static/
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api':   { target: 'http://localhost:8080', changeOrigin: true },
      '/search': { target: 'http://localhost:8080', changeOrigin: true },
      '/add':    { target: 'http://localhost:8080', changeOrigin: true },
      '/update': { target: 'http://localhost:8080', changeOrigin: true },
      '/update-relation': { target: 'http://localhost:8080', changeOrigin: true },
      '/update-status':   { target: 'http://localhost:8080', changeOrigin: true },
      '/import':  { target: 'http://localhost:8080', changeOrigin: true },
      '/export':  { target: 'http://localhost:8080', changeOrigin: true },
      '/template': { target: 'http://localhost:8080', changeOrigin: true }
    }
  },
  build: {
    outDir: '../src/main/resources/static',
    emptyOutDir: false,
    assetsDir: 'assets'
  }
})
