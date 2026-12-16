import { defineConfig } from "@playwright/test";
import { fileURLToPath } from "node:url";
export default defineConfig({
  testDir: "./e2e",
  outputDir: "../运行结果/vue/test-results",
  workers: 1,
  timeout: 65000,
  reporter: "list",
  webServer: {
    // 从实际前端目录启动，独立端口只转发到验收后端。
    cwd: fileURLToPath(new URL("../../vue/", import.meta.url)),
    command: "npm run dev -- --mode e2e",
    url: "http://127.0.0.1:15174",
    reuseExistingServer: false,
  },
  use: {
    baseURL: "http://127.0.0.1:15174",
    channel: "chrome",
    viewport: { width: 1366, height: 768 },
    trace: "off",
  },
});
