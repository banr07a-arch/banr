# Local review

Open **http://127.0.0.1:4173/admin/**. Sample username: `sample_admin`; sample password: `SamplePassword123!`.

The fixture server binds only to `127.0.0.1`. It supplies a fake public key and loopback API URL through a separate Vite invocation. It never reads `.env` configuration and never contacts Supabase. All sample edits are held in memory and discarded on restart. No real login is needed. Do not enter real credentials.

Run `npm ci` from the repository root. Use an existing Playwright installation and its Chromium browser. Set `PLAYWRIGHT_MODULE` and `CHROMIUM_PATH` if they are outside normal lookup paths. Set the same optional `BANR_PREVIEW_PORT` in both terminals to override port 4173. From `super-admin-web/`, start the fixture server in one terminal and run the checks in another.

```powershell
node tests/preview-server.mjs
```

The preview preserves the user's `/admin/`, `/admin/onboarding.html`, and `/admin/operations.html` entry routes. Sign out returns to the same local sign-in page.

Validation commands:

```powershell
node --test --test-isolation=none tests/super-admin.test.mjs
node ../node_modules/vite/bin/vite.js build
node tests/browser-check.mjs
node tests/home-media-check.mjs
```

The browser check uses an existing installed Playwright runtime and Chromium; it adds no package dependency. On another machine set `PLAYWRIGHT_MODULE` and `CHROMIUM_PATH` to existing installations. It blocks all non-loopback requests; the sole synthetic banner image origin is fulfilled directly by the test browser without a network request. Browser-check artifacts are ignored by Git and saved in `tests/artifacts/`.

`DESIGN.md` records the approved design and differences. `COVERAGE.md` records the checks and unverified external outcomes. `tests/artifacts/control-inventory.json` enumerates original fields, buttons, nested disclosures, actions, names, types, and links. `tests/artifacts/browser-results.json` records individual check results.

## Fixture limitations

The fixtures exercise UI behavior and request payloads. They do not reproduce the database, enforce real authorization, deliver messages, persist changes, or validate production data. The sample file-download and external patient/provider destinations are link-contract checks only. Banner upload responses use a synthetic HTTPS image URL. A preview-only service worker fulfills that one URL with an in-memory sample image; it makes no external request. The automated browser also has a fallback route for this URL. Actual uploaded image storage remains unverified.

Do not deploy the fixture server or include `tests/` as an app entry. The root Vercel Preview and Production build includes the three admin HTML pages alongside the existing patient, Provider and registration pages. Fixtures run only in the local test server.
