const { defineConfig, devices } = require("@playwright/test");

module.exports = defineConfig({
  testDir: "./e2e",
  fullyParallel: true,
  reporter: "list",
  use: {
    baseURL: "http://localhost:8080",
    trace: "on-first-retry",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
  webServer: {
    command: "../mvnw -f .. spring-boot:run -q",
    url: "http://localhost:8080/hello",
    timeout: 120_000,
    reuseExistingServer: !process.env.CI,
  },
});
