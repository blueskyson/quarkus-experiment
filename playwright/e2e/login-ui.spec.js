const { test, expect } = require("@playwright/test");

test.describe("Session auth demo page (/app.html)", () => {
  test.beforeEach(async ({ page }) => {
    await page.goto("/app.html");
  });

  test("shows the login form when no session exists", async ({ page }) => {
    await expect(page.locator("#status")).toHaveText("Not logged in");
    await expect(page.locator("#login-form")).toBeVisible();
    await expect(page.locator("#logout-btn")).toBeHidden();
  });

  test("logs in with valid credentials and can log back out", async ({ page }) => {
    await page.fill("#username", "admin");
    await page.fill("#password", "admin");
    await page.click("#login-form button[type=submit]");

    await expect(page.locator("#log")).toContainText("POST /api/login -> 200");
    await expect(page.locator("#status")).toContainText('Logged in as "admin"');
    await expect(page.locator("#status")).toContainText("ROLE_USER");
    await expect(page.locator("#login-form")).toBeHidden();
    await expect(page.locator("#logout-btn")).toBeVisible();

    await page.click("#logout-btn");

    await expect(page.locator("#log")).toContainText("POST /api/logout -> 200");
    await expect(page.locator("#status")).toHaveText("Not logged in");
    await expect(page.locator("#login-form")).toBeVisible();
  });

  test("keeps the user logged out after an invalid password", async ({ page }) => {
    await page.fill("#username", "admin");
    await page.fill("#password", "wrong-password");
    await page.click("#login-form button[type=submit]");

    await expect(page.locator("#log")).toContainText("POST /api/login -> 401");
    await expect(page.locator("#status")).toHaveText("Not logged in");
  });
});

test.describe("Protected home page (/)", () => {
  test("unlocks after logging in through the UI", async ({ page }) => {
    await page.goto("/app.html");
    await page.fill("#username", "admin");
    await page.fill("#password", "admin");
    await page.click("#login-form button[type=submit]");
    await expect(page.locator("#status")).toContainText('Logged in as "admin"');

    await page.goto("/");
    await expect(page.locator("body")).toContainText("Hello, admin! This is the home page.");
  });
});
