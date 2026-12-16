# BANR

BANR includes the supplied Android app, the updated Provider web portal and facility registration flow, the existing patient website, and a separate Super Admin web workspace.

## Project layout

| Location | Purpose |
| --- | --- |
| `app/`, `gradle/`, root Gradle files | Updated Kotlin/Jetpack Compose Android app, resources and existing Android tests |
| Root `package.json`, `index.html`, `app.js`, `provider/`, `onboarding/` | Patient website, updated Provider portal and facility registration flow |
| `super-admin-web/` | Super Admin workspace with the uploaded admin changes and recovered baseline dependencies |
| `integration/` | Supplied integration documentation, proposed web patches and Supabase migrations |
| `docs/IMPORT_NOTES_2026-12-16.md` | Initial Android/Admin import provenance and recovery results |
| `docs/PROVIDER_IMPORT_NOTES_2026-12-16.md` | Subsequent Provider import, shared-function alignment and validation |

The Android and web clients have separate build commands. Root `npm run build` builds the patient page at `/`, the Provider portal at `/provider/`, and facility registration at `/onboarding/`. Building or committing source does not apply Supabase migrations or deploy Edge Functions.

## Android app

Open this repository in Android Studio. The supplied project uses Gradle 9.3.1, Android Gradle Plugin 9.1.1 and Android SDK 36 (minor API 1); install the SDK components required by the project before building.

The Android Secrets Gradle Plugin reads `.env`, falling back to `.env.example`. Its public client configuration names are `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY`. The website uses the separate `VITE_SUPABASE_URL` and `VITE_SUPABASE_PUBLISHABLE_KEY` names. Private server credentials do not belong in either client.

Run the existing local tests and lint with:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

The supplied signing configuration expects a local `debug.keystore` for debug APKs. Release signing reads `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`. Signing files are intentionally excluded from Git; the imported signing configuration has not been changed.

The source import was checked for complete resources, XML validity and wrapper integrity. Android compilation, unit tests and lint could not run in the import environment because the Gradle distribution download was unreachable and an Android SDK was unavailable. This is not an Android build certification.

## Super Admin workspace

```bash
cd super-admin-web
npm ci
node --test tests/super-admin.test.mjs
npm run build
```

Configure this workspace using `super-admin-web/.env.example`. Its Vite build emits `/admin/`, `/admin/onboarding.html` and `/admin/operations.html` into its own `dist/` directory. A separate deployment can use `super-admin-web` as its root directory; the existing hosting project has not been reconfigured.

The upload contained 34 empty Super Admin files. They were restored from the same repository's existing `build/provider-onboarding` branch at commit `c5fc56e9bc6c7c7f8774b9c1a7c3de250d57db2e`, while all 11 nonempty updated Super Admin files were initially retained byte-for-byte. The subsequent Provider import aligns the two shared Edge Function files with the complete Provider versions; the other nine updated Admin files retain their uploaded contents. See both import notes for the full mapping.

## Updated Provider portal and registration

The subsequent `BANR-Provider.zip` import updates `/provider/` and adds `/onboarding/`, including registration, account verification, resuming an application and links between the portal and application flow. Provider QR links target the patient app at the same origin root. Facility links open its doctor list, doctor links open the selected doctor’s booking flow, and tracking links retain the existing walk-in flow. The patient entry handler was extended to recognize the new Provider URLs.

The uploaded portal stylesheet is stored as `provider/portal.css` and loaded by the Provider and registration pages. The existing patient stylesheet remains `app.css`, so adding the Provider upload does not change the patient page's styling.

The website and Admin workspace use public `VITE_SUPABASE_URL` and `VITE_SUPABASE_PUBLISHABLE_KEY` configuration. The Provider example also includes `VITE_WALK_IN_SMS_ENABLED=false`; importing that flag does not add or enable a live SMS service.

The shared Edge Function deployment sources live in `supabase/functions/`. Their two copies under `super-admin-web/supabase/functions/` are aligned byte-for-byte. Use one copy when deploying; do not deploy the same named functions twice. The Provider versions support its registration actions and the Admin upload, delivery and document actions. See `PROVIDER-ONBOARDING.md` for the supplied backend configuration notes and review existing database state before applying any SQL. No backend deployment or database mutation was performed during these imports.

## Web regression tests

```bash
node --test tests/patient-qr-entry.test.mjs
node --test integration/web-repo/admin-only/admin-banner.test.mjs
```

The QR suite executes the patient entry point and navigation handlers with local DOM/backend stubs. The other Node suites use static checks and in-memory workflow simulations. They do not verify a live Supabase project or deployed authentication.

## Existing patient and provider website

Patient web app for clinic discovery, OPD booking, email sign-in and live tokens.

## Run locally

Use Node.js 22.12+ and run `npm ci` followed by `npm run dev`. Without Supabase configuration the app runs in a labeled demo mode. Demo OTP is 123456. Use sample patient details.

## Connect the new BANR Supabase project

1. Run `supabase/patient.sql` once in the SQL Editor of a new BANR project. Leave `banr_private` outside the Data API's exposed schemas.
2. Enable Email in Supabase Auth and configure the production Site URL and allowed redirect URLs. For databases initialized before email sign-in, run `supabase/email-auth.sql`.
3. Copy `.env.example` to `.env.local` and set the project URL and publishable key. The app runs in live mode when both are set.
4. Add the actual facilities, doctors and OPD sessions to the new database. Facility location selection filters the catalog by area or address.
5. Run `npm run build` for the Vercel deployment. Set the same public environment variables in Vercel and use `dist` as the output directory.

A facility QR can point to `/?facility=<facility-id>`. Walk-in lookup requires a verified mobile number. Email sign-in supports online bookings and their tokens. The patient app reads queue state every five seconds on the tracking screen. A staff workflow must eventually supply walk-in records and queue changes.

## Patient content

Edit `patient-content.js` to update BANR support email, approved refund terms and Home promotions. Set `sponsored: true` on paid slides. For Expert Q&A, add `topic`, `question`, `answer` and a `review` record with `status: "reviewed"`, `verified: true`, `name`, `credential` and `date` only after verifying the healthcare professional and receiving approval. Keep unapproved answers outside the frontend source because source content is public.

## Provider portal

The staff portal uses `/provider/` and the same project URL and publishable key as the patient app. Apply `supabase/provider.sql` after the patient schema is installed. Create or invite each staff account in Supabase Auth, then assign the confirmed Auth user ID and facility ID in `banr_private.provider_staff` using the SQL Editor. Staff assignments are managed by the database owner. Use a dedicated staff account and keep `banr_private` outside the Data API's exposed schemas.

OPD times are entered in India Standard Time. A new session copies its doctor's consultation duration, and an upcoming unbooked session can be edited. Walk-ins and online bookings share the same session limit and token sequence. The facility QR opens the patient facility entry point, including the doctor list and the existing verified-mobile walk-in lookup.
