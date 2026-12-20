import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'
// base './'：H5 产物放进安卓壳 assets，经本地拦截以 https 域名加载（file:// 下 ES module 会被 CORS 拦截白屏），资源用相对路径
export default defineConfig({
  base: './',
  plugins: [
    uni(),
  ],
})
