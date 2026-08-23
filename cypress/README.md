# Cypress E2E Tests

Integration tests for the Spring Boot app, driving it through real HTTP requests
(`cy.request`) and through the browser UI (`/app.html`). This directory is a
self-contained Node subproject — it doesn't affect the Maven build.

## Setup

```bash
cd cypress
npm install
```

## Running the tests

The Spring Boot app must be running on `http://localhost:8080` first:

```bash
# from the project root, in one terminal
./mvnw spring-boot:run
```

Then, in another terminal:

```bash
cd cypress
npx cypress run     # headless, prints results to the terminal
npx cypress open     # interactive runner with a visible browser
```

### Interactive mode (`cypress open`)

```bash
cd cypress
env -u ELECTRON_RUN_AS_NODE npx cypress open
```

This opens the Cypress app instead of just printing results:

1. Choose **E2E Testing**.
2. Pick a browser (e.g. Chrome) and click **Start E2E Testing**.
3. Click a spec file (`api.cy.js` or `login-ui.cy.js`) — a real browser window
   opens and runs it live.
4. In the left-hand command log, click any step (e.g. a `cy.get` or `click`)
   to time-travel: the browser snapshot on the right jumps back to exactly
   what the page looked like at that point. Useful for demos and for
   debugging a failing assertion.

To watch a headless run with the browser window still visible instead:

```bash
npx cypress run --headed --no-exit
```

`--headed` shows the browser while the test runs; `--no-exit` keeps it open
after the run finishes instead of closing immediately.

### `ELECTRON_RUN_AS_NODE`

If your shell has `ELECTRON_RUN_AS_NODE=1` set, Cypress's Electron binary runs
as plain Node instead of launching, and fails with `bad option: --no-sandbox`.
Check with `echo $ELECTRON_RUN_AS_NODE`; if it's set, unset it just for the
Cypress command:

```bash
env -u ELECTRON_RUN_AS_NODE npx cypress run
```

## Structure

```
cypress/
├── cypress.config.js   # baseUrl (http://localhost:8080) and spec location
└── e2e/
    ├── api.cy.js        # cy.request against /hello, /, /api/csrf, /api/login,
    │                     # /api/logout, /api/me — no browser UI involved
    └── login-ui.cy.js    # drives the login form on /app.html and checks
                          # that / becomes reachable after logging in
```

## Test accounts

The app seeds one user on startup (`DataSeeder`): username `admin`, password
`admin`, role `USER`. The tests use these credentials; if you change the seed
data, update the specs to match.

## Adding a test

Drop a new `*.cy.js` file under `cypress/e2e/`. Cypress auto-discovers it
via the `specPattern` in `cypress.config.js` — no other wiring needed.
