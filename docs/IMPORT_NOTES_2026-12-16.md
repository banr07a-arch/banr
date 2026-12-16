# BANR source import — 16 December 2026

This records the initial import in commit `5ea1abb`. A later Provider upload updates the web portal and supersedes the two shared Edge Function copies described here; see [the Provider import notes](PROVIDER_IMPORT_NOTES_2026-12-16.md) for the subsequent changes.

## Source and baseline

- Supplied archive: `banr (1).zip`.
- Archive SHA-256: `1caf207e36e7df99c26ded94aadaffa6c72ca09a4f436ae4dcbcd8d9df000c0e`.
- Repository: `https://github.com/banr07a-arch/banr`.
- Base `main` commit: `cf0ca475795ccac11071c8f8b8dfb58301f00293`.
- Local update branch: `update/uploaded-app-2026-12-16`.
- Recovery source for empty Super Admin export entries: `build/provider-onboarding` at `c5fc56e9bc6c7c7f8774b9c1a7c3de250d57db2e`.

## What was imported

The 52 Android `app/` files, three Gradle support files, five root Android project/metadata files, and 11 `integration/` files were imported with their original contents. `gradlew` was made executable. The supplied Android `.env.example` entries and `.gitignore` rules were merged into the existing root configuration, preserving the website configuration. The root README now explains both build systems.

The existing root patient/provider web source, root npm manifest and lockfile, and root Vite routes were retained. Supabase migrations, Edge Functions and proposed web patches were added as source files only. No database changes, Edge Function deployment or website deployment was performed by this import.

## Empty export recovery

The archive has 226 entries that are files, of which 99 are zero-byte. In `super-admin-web/`, 34 of the 45 files are empty. Each of these 34 was recovered from its exact relative path in the pinned repository branch above. No unrelated branch changes were merged. The 11 nonempty files from the upload were copied unchanged.

### Updated files retained from the upload

```text
admin/admin-layout.css
admin/admin-layout.js
admin/admin.js
admin/onboarding-admin.js
admin/operations.html
admin/operations.js
supabase/functions/banr-banner-upload/index.ts
supabase/functions/banr-onboarding/index.ts
supabase/super-admin-platform-v2.sql
tests/super-admin.test.mjs
vite.config.js
```

### Files restored from the existing repository branch

For each path below, the mapping is `c5fc56e9bc6c7c7f8774b9c1a7c3de250d57db2e:<path>` to `super-admin-web/<path>`.

```text
.env.example
.gitignore
PROVIDER-ONBOARDING.md
README.md
admin/index.html
admin/onboarding.html
app.css
assets/banr-official-logo.jpg
assets/clinic.webp
assets/hero.webp
assets/hospital.webp
managed-content.js
onboarding/common.js
onboarding/onboarding.css
package-lock.json
package.json
patient-content.js
supabase/admin-username.sql
supabase/banner-assets.sql
supabase/directory-merge-and-sms-templates.sql
supabase/directory-service-lifecycle.sql
supabase/doctor-availability.sql
supabase/elixir-directory.sql
supabase/email-auth.sql
supabase/external-claims-and-support.sql
supabase/facility-direct-registration-and-corrections.sql
supabase/facility-onboarding-phase-one.sql
supabase/patient.sql
supabase/provider-card-artwork.sql
supabase/provider-doctor-delete.sql
supabase/provider-monthly-plan.sql
supabase/provider-onboarding.sql
supabase/provider.sql
supabase/super-admin.sql
```

## Export material excluded from the import

`.aistudio/` contains generated editor artifacts and duplicated imported files. `public/assets/aistudio/` contains salted historical upload snapshots, including empty copies of the same missing files. Neither is part of the assembled Android or web build, so both were excluded from source synchronization. The original uploaded archive remains the record of these artifacts.

No actual `.env` files, signing keystores, dependency directories or build outputs were added to Git.

## Validation

| Check | Result |
| --- | --- |
| Archive CRC and path integrity | Passed |
| All 52 Android app files contain data | Passed |
| Android XML parsing | Passed for 10 XML files |
| Static Android resource references, version catalog and wrapper JAR | Passed |
| Nonempty imported source contents compared with upload | Identical |
| All 34 recovered Super Admin file contents compared with pinned branch | Identical |
| Super Admin relative module and asset references | No missing references found |
| Root `npm ci --ignore-scripts --no-audit --no-fund` | Passed |
| Root `npm run build` | Passed, patient and provider entry pages emitted |
| Super Admin `npm ci --ignore-scripts --no-audit --no-fund` | Passed |
| Super Admin `npm run build` | Passed, three admin entry pages emitted |
| `node --test super-admin-web/tests/super-admin.test.mjs` | 5 passed, 0 failed |
| `node --test integration/web-repo/admin-only/admin-banner.test.mjs` | 4 passed, 0 failed |
| Git whitespace check | Existing trailing/EOF whitespace warnings in four imported files were retained to preserve the original source and patch bytes |
| Android unit tests and lint | Blocked before compilation: Gradle distribution could not be downloaded; Android SDK unavailable |
| Live backend, authentication and deployed app behavior | Not tested by this source import |

The nine passing Node tests are static or synthetic checks; they are not a live system acceptance test. The Android project contains its existing tests, but those tests were not executed here.
