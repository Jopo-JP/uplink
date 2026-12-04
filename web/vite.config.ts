import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

// The mod serves the built files; `pnpm dev` proxies the API to a running dev server.
const apiTarget = process.env.UPLINK_API ?? "http://127.0.0.1:25580";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { "@": path.resolve(import.meta.dirname, "src") },
  },
  server: {
    proxy: {
      "/api": {
        target: apiTarget,
        changeOrigin: true,
        // Uplink checks Origin on writes; in dev the page origin is Vite's, so present the API's own.
        configure: (proxy) => {
          proxy.on("proxyReq", (request) => {
            if (request.getHeader("origin")) request.setHeader("origin", apiTarget);
          });
        },
      },
    },
  },
  build: {
    // Assets get content hashes, the mod caches them forever; index.html is never cached.
    assetsDir: "assets",
    sourcemap: false,
  },
  test: {
    environment: "jsdom",
    // Playwright end-to-end tests live in e2e/ and run with `pnpm e2e`.
    include: ["src/**/*.test.{ts,tsx}"],
  },
});
