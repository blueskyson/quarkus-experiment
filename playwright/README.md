# Playwright E2E Tests

Integration tests for the Spring Boot app, driving it through real HTTP requests
(the `request` fixture) and through the browser UI (`/app.html`). This directory
is a self-contained Node subproject — it doesn't affect the Maven build.

## Setup

```bash
cd playwright
npm install
npx playwright install chromium
```

## Running the tests

```bash
cd playwright
npx playwright test          # headless, prints results to the terminal
npx playwright test --ui     # interactive runner with time-travel debugging
npx playwright test --headed # headless minus headless — watch the browser
```

The Spring Boot app is started automatically (see `webServer` in
`playwright.config.js`) if nothing is already listening on `http://localhost:8080`.
To use an app you're already running in another terminal, just leave it running —
the config detects and reuses it locally (always started fresh in CI).

After a run, view the HTML report:

```bash
npx playwright show-report
```

## Structure

```
playwright/
├── playwright.config.js   # baseURL, auto-started dev server, browser project
└── e2e/
    ├── api.spec.js        # request fixture against /hello, /, /api/csrf,
    │                       # /api/login, /api/logout, /api/me — no browser UI
    └── login-ui.spec.js   # drives the login form on /app.html and checks
                            # that / becomes reachable after logging in
```

## Test accounts

The app seeds one user on startup (`DataSeeder`): username `admin`, password
`admin`, role `USER`. The tests use these credentials; if you change the seed
data, update the specs to match.

## Adding a test

Drop a new `*.spec.js` file under `playwright/e2e/`. Playwright auto-discovers
it via `testDir` in `playwright.config.js` — no other wiring needed.
