import { fileURLToPath, URL } from "node:url";
import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
// 日常开发和浏览器验收使用两组端口，避免测试请求写入预览账本。
export default defineConfig(({ mode }) => ({
  resolve: { alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) } },
  plugins: [vue()],
  server: {
    host: "127.0.0.1",
    port: mode === "e2e" ? 15174 : 15173,
    strictPort: true,
    proxy: {
      "/api":
        mode === "e2e" ? "http://127.0.0.1:18766" : "http://127.0.0.1:18765",
    },
  },
}));
