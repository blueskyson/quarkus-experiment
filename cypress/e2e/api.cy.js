describe("REST API", () => {
  it("GET /hello is public and returns a greeting", () => {
    cy.request("/hello").then((res) => {
      expect(res.status).to.eq(200);
      expect(res.body).to.eq("Hello, World!");
    });
  });

  it("GET / without a session redirects to /login", () => {
    cy.request({ url: "/", followRedirect: false }).then((res) => {
      expect(res.status).to.eq(302);
      expect(res.redirectedToUrl).to.match(/\/login$/);
    });
  });

  it("GET /api/me without a session is unauthorized", () => {
    cy.request({ url: "/api/me", failOnStatusCode: false }).then((res) => {
      expect(res.status).to.eq(401);
    });
  });

  it("logs in with valid credentials and unlocks authenticated endpoints", () => {
    cy.request("/api/csrf").then(({ body: csrf }) => {
      cy.request({
        method: "POST",
        url: "/api/login",
        headers: { [csrf.headerName]: csrf.token },
        body: { username: "admin", password: "admin" },
      }).then((loginRes) => {
        expect(loginRes.status).to.eq(200);
        expect(loginRes.body.username).to.eq("admin");
        expect(loginRes.body.roles).to.include("ROLE_USER");
      });
    });

    // The session cookie set by /api/login carries over to the next request.
    cy.request("/api/me").then((res) => {
      expect(res.status).to.eq(200);
      expect(res.body.username).to.eq("admin");
    });

    cy.request("/").then((res) => {
      expect(res.status).to.eq(200);
      expect(res.body).to.contain("Hello, admin!");
    });
  });

  it("rejects an invalid password", () => {
    cy.request("/api/csrf").then(({ body: csrf }) => {
      cy.request({
        method: "POST",
        url: "/api/login",
        headers: { [csrf.headerName]: csrf.token },
        body: { username: "admin", password: "wrong-password" },
        failOnStatusCode: false,
      }).then((res) => {
        expect(res.status).to.eq(401);
      });
    });
  });

  it("logs out and re-locks authenticated endpoints", () => {
    cy.request("/api/csrf").then(({ body: csrf }) => {
      cy.request({
        method: "POST",
        url: "/api/login",
        headers: { [csrf.headerName]: csrf.token },
        body: { username: "admin", password: "admin" },
      });
    });

    cy.request("/api/csrf").then(({ body: csrf }) => {
      cy.request({
        method: "POST",
        url: "/api/logout",
        headers: { [csrf.headerName]: csrf.token },
      }).its("status").should("eq", 200);
    });

    cy.request({ url: "/api/me", failOnStatusCode: false }).then((res) => {
      expect(res.status).to.eq(401);
    });
  });
});
