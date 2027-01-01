import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// 前端开发服务器默认使用 5174 端口（避免与本机其他项目常用的 5173 冲突）。
// 通过 /api 代理访问后端，开发环境无需处理跨域；代理目标可在 frontend/.env 中通过
// VITE_PROXY_TARGET 覆盖（默认 http://127.0.0.1:8080）。
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      host: '0.0.0.0',
      port: 5174,
      strictPort: true,
      proxy: {
        '/api': {
          target: env.VITE_PROXY_TARGET || 'http://127.0.0.1:8080',
          changeOrigin: true,
          configure: (proxy) => {
            proxy.on('proxyReq', (proxyReq) => {
              // 代理下浏览器与页面同源，移除 Origin，避免 localhost / 127.0.0.1 / 局域网 IP 访问时被后端 CORS 白名单误拒
              proxyReq.removeHeader('origin')
            })
          },
        },
      },
    },
    preview: {
      host: '0.0.0.0',
      port: 4173,
    },
    build: {
      // ECharts 体积较大，拆分为独立 chunk 后放宽单 chunk 体积告警阈值
      chunkSizeWarningLimit: 1500,
      rollupOptions: {
        output: {
          manualChunks: {
            vue: ['vue', 'vue-router', 'pinia'],
            'element-plus': ['element-plus', '@element-plus/icons-vue'],
            echarts: ['echarts'],
            axios: ['axios'],
          },
        },
      },
    },
  }
})
