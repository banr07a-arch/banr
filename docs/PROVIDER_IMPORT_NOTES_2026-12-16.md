# BANR Provider source import — 16 December 2026

## Source

- Supplied archive: `BANR-Provider.zip`.
- Archive SHA-256: `1efc53ee37dcf55f6990bee74a7775b07042268bca056607e08290eff9cad0ea`.
- The archive contains 37 nonempty files under `BANR-Provider/`; CRC and path integrity checks passed.
- Its README identifies the source repository snapshot as `banr07a-arch/banr` at commit `c5fc56e9bc6c7c7f8774b9c1a7c3de250d57db2e`.
- This import follows the Android/Super Admin import in local commit `5ea1abb`, on `update/uploaded-app-2026-12-16`.

## Import mapping

| Source | Repository treatment |
| --- | --- |
| 31 files outside the six exceptions below | Copied to the same root-relative paths with their original bytes; existing identical files remain identical |
| `app.css` | Copied unchanged to `provider/portal.css` |
| `provider/index.html` | Copied with its shared stylesheet reference changed to `./portal.css` |
| `onboarding/index.html` | Copied with its shared stylesheet reference changed to `../provider/portal.css` |
| `vite.config.js` | Merged the Provider and registration entries with the existing patient entry |
| `.env.example` | Merged `VITE_WALK_IN_SMS_ENABLED=false`, retaining the existing public web and Android configuration names |
| `README.md` | Preserved unchanged in `docs/PROVIDER_SOURCE_README.md`; active setup information is merged into the root README |

The supplied dependency manifest and lockfile are identical to those already installed. No dependency versions were changed. The Provider upload adds registration source, shared content, the official logo, schema-extension source and two Edge Functions.

## Routes and appearance

The root Vite build now emits three pages:

- `/`: patient website.
- `/provider/`: updated Provider portal.
- `/onboarding/`: facility registration and application continuation.

The upload's full stylesheet includes global blue-palette and patient-layout overrides. It is loaded only by the Provider and registration pages. Root `app.css` remains unchanged from the existing patient website. Android `app/` contents remain unchanged from the first import.

The Provider now generates three distinct QR destinations:

| QR kind | URL contract | Patient destination |
| --- | --- | --- |
| Facility | `/?listing=<facility-id>` | Facility details and doctor list |
| Doctor | `/?listing=<facility-id>&doctor=<doctor-id>` | Selected doctor's booking flow |
| Token tracking | `/?facility=<facility-id>` | Existing walk-in/token tracking flow |

The older patient website recognized only `facility`. A narrowly scoped patient routing update accompanies this import to recognize `listing` and `doctor`, validate the selected doctor against that facility, and retain the existing tracking behavior. Focused routing regression tests accompany the change. See the validation section for their actual results.

## Shared Edge Functions

`supabase/functions/` is the canonical shared deployment source. The two copies under `super-admin-web/supabase/functions/` were deliberately updated to the Provider-upload versions and are byte-for-byte identical. Deploy one copy per function, not both directories.

The complete Provider handlers support:

- Flat-field `submit`, direct `register_facility`, invited `register` and `verify_again` calls from registration.
- Admin `deliver` and `document` actions with the current `id`, `session` and document path fields.
- Banner uploads through FormData field `image` and the `x-banr-admin-session` header, returning the `url` used by Admin.
- The secret-protected `drain` scheduler action.

The earlier Android/App export's onboarding handler lacked three registration actions, expected nested submission fields, and used query-based invite tokens while the Provider frontend parses a hash fragment. Aligning the handlers resolves those source-contract differences. The Provider document owner-prefix check matches uploaded SQL response shapes and the frontend's upload paths. These are source inspections, not a live service acceptance test.

Canonical function SHA-256 values:

- `banr-onboarding`: `1090f30f760d82559cd6d1977b4e93c835debc5465093078bb0268728cde9a2c`.
- `banr-banner-upload`: `a1476c264ffbe67bda6b3af874bc0f40f9ffc115cdb58979322d68c11cbde757`.

## Backend scope

SQL and Edge Function files are included as source. No migrations were executed, no accounts were created, no messages were sent, and no functions or website were deployed during this import. Updated Provider features depend on their corresponding schema extensions being present in the target database; that live state has not been verified by this import. Importing the disabled SMS flag does not activate an SMS provider or add unprovided SMS features to the patient website.

## Validation

- Final verification completed on 17 December 2026. Root `npm run build` passed after the QR routing adjustment and emitted all three patient, Provider and registration pages.
- All five inspected Provider/configuration JavaScript entry modules and the updated patient `app.js` passed `node --check`.
- The existing Super Admin Node suite passed all five tests after the shared function copies were synchronized. These tests inspect source/SQL and simulate workflows; they do not execute deployed Edge Functions.
- The private-credential pattern scan found no private keys, GitHub tokens, Supabase secret keys or AWS access keys in the Provider archive.
- Both Edge Function copies match the Provider source bytes exactly.
- Source imports retain existing whitespace where necessary for byte-for-byte provenance; whitespace-only findings do not indicate modified application logic.

- `node --test tests/patient-qr-entry.test.mjs` passed all **9 tests**, exercising the actual patient entry point and click handlers with local DOM/backend stubs. Coverage includes delayed catalog loading, facility and doctor destinations, deleted or cross-facility doctors, unknown IDs, Back navigation, unchanged walk-in/token routing, catalog retry and avoiding navigation overrides.
- The 31 same-path imports, relocated stylesheet and preserved source README were verified against the archive. The original patient CSS, HTML, backend adapter, content, location module and dependency files remain identical; only the necessary QR-entry routing changed in `app.js`.
- All Android source and Gradle configuration remain unchanged from the initial app import. Its earlier Android SDK/Gradle download limitation remains; this Provider import does not certify an Android build.

These checks run locally with supplied fixtures. Live Supabase behavior, real camera scanning and deployed screens have not been verified by this import.
