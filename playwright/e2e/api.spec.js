const { test, expect } = require("@playwright/test");

test.describe("REST API", () => {
  test("GET /hello is public and returns a greeting", async ({ request }) => {
    const res = await request.get("/hello");
    expect(res.status()).toBe(200);
    expect(await res.text()).toBe("Hello, World!");
  });

  test("GET / without a session redirects to /login", async ({ request }) => {
    const res = await request.get("/", { maxRedirects: 0 });
    expect(res.status()).toBe(302);
    expect(res.headers()["location"]).toMatch(/\/login$/);
  });

  test("GET /api/me without a session is unauthorized", async ({ request }) => {
    const res = await request.get("/api/me");
    expect(res.status()).toBe(401);
  });

  test("logs in with valid credentials and unlocks authenticated endpoints", async ({ request }) => {
    const csrf = await (await request.get("/api/csrf")).json();

    const loginRes = await request.post("/api/login", {
      headers: { [csrf.headerName]: csrf.token },
      data: { username: "admin", password: "admin" },
    });
    expect(loginRes.status()).toBe(200);
    const loginBody = await loginRes.json();
    expect(loginBody.username).toBe("admin");
    expect(loginBody.roles).toContain("ROLE_USER");

    // The session cookie set by /api/login carries over to the next request.
    const meRes = await request.get("/api/me");
    expect(meRes.status()).toBe(200);
    expect((await meRes.json()).username).toBe("admin");

    const homeRes = await request.get("/");
    expect(homeRes.status()).toBe(200);
    expect(await homeRes.text()).toContain("Hello, admin!");
  });

  test("rejects an invalid password", async ({ request }) => {
    const csrf = await (await request.get("/api/csrf")).json();

    const res = await request.post("/api/login", {
      headers: { [csrf.headerName]: csrf.token },
      data: { username: "admin", password: "wrong-password" },
    });
    expect(res.status()).toBe(401);
  });

  test("logs out and re-locks authenticated endpoints", async ({ request }) => {
    const loginCsrf = await (await request.get("/api/csrf")).json();
    await request.post("/api/login", {
      headers: { [loginCsrf.headerName]: loginCsrf.token },
      data: { username: "admin", password: "admin" },
    });

    const logoutCsrf = await (await request.get("/api/csrf")).json();
    const logoutRes = await request.post("/api/logout", {
      headers: { [logoutCsrf.headerName]: logoutCsrf.token },
    });
    expect(logoutRes.status()).toBe(200);

    const meRes = await request.get("/api/me");
    expect(meRes.status()).toBe(401);
  });
});
