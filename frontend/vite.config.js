import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const proxy = {
  '/api': {
    target: process.env.LEARNING_QA_BACKEND || 'http://127.0.0.1:8080',
    changeOrigin: true,
    configure(server) {
      server.on('error', (_, req, res) => {
        if (!res.headersSent && res.writeHead) {
          res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' })
          res.end(JSON.stringify({ error: '连接不到学习服务，请确认后端已启动后重试。' }))
        }
      })
    },
  },
}

export default defineConfig({
  plugins: [vue()],
  server: { host: '127.0.0.1', port: 5173, strictPort: true, proxy },
  preview: { host: '127.0.0.1', port: 4173, strictPort: true, proxy },
})
