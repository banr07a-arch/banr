# BANR release audit — 26 December 2026

Base: update/banr-complete-2026-12-17 (1eb6dc5); separate release branch. No live patient records used for testing; no production web deployment made in this session.

## Verified
- BANR GitHub read/write, Vercel production dashboard Ready, Supabase project access.
- Source builds patient, provider, onboarding and Super Admin preview entrypoints.
- 14 existing Node tests passed (including synthetic admin workflow and QR routing); not a real patient booking.
- Database metadata confirms core appointment, provider queue/action, booking settings, doctor delete and existing content views. Android home_banners and app_content are views, not tables. Old migrations must not be applied unchanged.

## Applied and live schema verified
- android-cancellation-compatibility.sql: missing Android name delegates to existing owner-checked cancellation. Anonymous execution denied.
- android-provider-session-compatibility.sql: facility-scoped appointment list; anonymous execution denied.
- android-support-compatibility.sql: patient-scoped support view, row policy and insert trigger. Anonymous read and patient admin-response write denied.

All three tested in isolated synthetic PostgreSQL using PGlite 0.6.4 before deployment. Live verification was metadata/permissions only, not real patient bookings.

## Staged; not yet applied
- admin-operations-compatibility.sql: installs the existing Admin operations contract; preserves current login and content views. Adds protected patient/facility suspension status, subscription records, private platform settings and narrow guards on existing booking, provider and onboarding procedures. No external notifications, payments or real appointment changes are triggered by migration.
- Test fixture recreates live schema shape/constraints with synthetic records. Actual PostgreSQL tests cover owner bearer token and revoked owner, doctor edit/delete, patient/facility suspension, protected status fields, booking and onboarding pause, appointment cancellation, patient booking/provider queue start/pause/resume/next, support, subscriptions, audit and banner data preservation. Production approval and authenticated preview testing still required.

## Remaining
- Android provider onboarding RPCs must be unified with existing web onboarding and admin approval instead of creating a second competing facility queue.
- Verify actual live web project configuration, authenticated preview and isolated end-to-end registration → approval → doctor → appointment → OPD/token.
- Verify original installed APK signing certificate and signing setup, privacy and deletion path, backup, signed Android AAB and separate iOS build.
