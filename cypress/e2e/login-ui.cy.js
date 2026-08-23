describe("Session auth demo page (/app.html)", () => {
  beforeEach(() => {
    cy.visit("/app.html");
  });

  it("shows the login form when no session exists", () => {
    cy.get("#status").should("have.text", "Not logged in");
    cy.get("#login-form").should("be.visible");
    cy.get("#logout-btn").should("not.be.visible");
  });

  it("logs in with valid credentials and can log back out", () => {
    cy.get("#username").clear().type("admin");
    cy.get("#password").clear().type("admin");
    cy.get("#login-form button[type=submit]").click();

    cy.get("#log").should("contain.text", "POST /api/login -> 200");
    cy.get("#status").should("contain.text", 'Logged in as "admin"');
    cy.get("#status").should("contain.text", "ROLE_USER");
    cy.get("#login-form").should("not.be.visible");
    cy.get("#logout-btn").should("be.visible");

    cy.get("#logout-btn").click();

    cy.get("#log").should("contain.text", "POST /api/logout -> 200");
    cy.get("#status").should("have.text", "Not logged in");
    cy.get("#login-form").should("be.visible");
  });

  it("keeps the user logged out after an invalid password", () => {
    cy.get("#username").clear().type("admin");
    cy.get("#password").clear().type("wrong-password");
    cy.get("#login-form button[type=submit]").click();

    cy.get("#log").should("contain.text", "POST /api/login -> 401");
    cy.get("#status").should("have.text", "Not logged in");
  });
});

describe("Protected home page (/)", () => {
  it("unlocks after logging in through the UI", () => {
    cy.visit("/app.html");
    cy.get("#username").clear().type("admin");
    cy.get("#password").clear().type("admin");
    cy.get("#login-form button[type=submit]").click();
    cy.get("#status").should("contain.text", 'Logged in as "admin"');

    cy.visit("/");
    cy.contains("Hello, admin! This is the home page.");
  });
});
