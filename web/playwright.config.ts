import { defineConfig, devices } from "@playwright/test";

/**
 * End-to-end tests: the real web UI (Vite) against Uplink's real API with simulated server data
 * (`./gradlew :common:devServer`, see DevApiServer). No Minecraft needed.
 */
const api = "http://127.0.0.1:25585";

export default defineConfig({
  testDir: "e2e",
  timeout: 60_000,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["list"]] : "list",
  use: {
    baseURL: "http://localhost:5180",
    trace: "retain-on-failure",
  },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"] } },
    { name: "phone", use: { ...devices["Pixel 7"] } },
  ],
  webServer: [
    {
      command: "./gradlew :common:devServer --console=plain -q",
      cwd: "..",
      url: `${api}/api/v1/health`,
      timeout: 240_000,
      reuseExistingServer: !process.env.CI,
    },
    {
      command: "pnpm exec vite --port 5180 --strictPort --bypass-lock",
      env: { UPLINK_API: api },
      url: "http://localhost:5180",
      reuseExistingServer: !process.env.CI,
    },
  ],
});
