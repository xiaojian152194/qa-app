import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  // '': 读取所有环境变量（含非 VITE_ 前缀的密钥）
  const env = loadEnv(mode, process.cwd(), '')
  const gateway = 'https://ai-yuliao.hep.com.cn'
  const auth = `Bearer ${env.SFM_APP_KEY ?? ''}`
  // 启动期提示缺失凭证，避免静默退化为空头 Bearer
  for (const key of ['SFM_APP_KEY', 'SFM_APP_CODE', 'SFM_WORKSPACE_CODE']) {
    if (!env[key]) console.warn(`[sfm-proxy] 缺少环境变量 ${key}，请检查 web/.env.local`)
  }
  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api/chat': {
          target: gateway,
          changeOrigin: true,
          secure: true,
          rewrite: p =>
            p.replace(/^\/api\/chat(?=\/|$)/, '/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat'),
          configure: proxy => {
            proxy.on('proxyReq', proxyReq => {
              proxyReq.setHeader('Authorization', auth)
              proxyReq.setHeader('appCode', env.SFM_APP_CODE ?? '')
            })
          },
        },
        '/api/kb': {
          target: gateway,
          changeOrigin: true,
          secure: true,
          rewrite: p =>
            p.replace(/^\/api\/kb(?=\/|$)/, '/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb'),
          configure: proxy => {
            proxy.on('proxyReq', proxyReq => {
              proxyReq.setHeader('Authorization', auth)
              proxyReq.setHeader('x-sfm-workspacecode', env.SFM_WORKSPACE_CODE ?? '')
            })
          },
        },
      },
    },
  }
})
