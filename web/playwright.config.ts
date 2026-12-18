import { defineConfig, devices } from "@playwright/test";

// End-to-end tests drive the real stack: Spring Boot (demo profile) on :8080
// against the compose infrastructure, and the Next.js app on :3000.
// Locally, servers that are already running are reused.
export default defineConfig({
  testDir: "./e2e",
  timeout: 60_000,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: { baseURL: "http://localhost:3000", trace: "retain-on-failure", screenshot: "only-on-failure" },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
  webServer: [
    {
      command: "cd ../backend && ./gradlew bootRun --args=--spring.profiles.active=demo",
      url: "http://localhost:8080/actuator/health/readiness",
      reuseExistingServer: !process.env.CI,
      timeout: 240_000,
    },
    {
      command: process.env.CI ? "pnpm build && pnpm start" : "pnpm dev",
      url: "http://localhost:3000",
      reuseExistingServer: !process.env.CI,
      timeout: 240_000,
    },
  ],
});
