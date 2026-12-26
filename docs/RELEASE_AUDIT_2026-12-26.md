# BANR release audit — 26 December 2026

Base: update/banr-complete-2026-12-17 (1eb6dc5); use a separate branch for fixes.
Production data and deployments were not modified.

## Verified
- BANR GitHub read/write, Vercel production dashboard Ready, Supabase project access.
- Source builds patient, provider, onboarding and Super Admin preview entrypoints.
- 14 existing Node tests passed (including synthetic admin workflow and QR routing); not a real patient booking.
- Database metadata confirms core appointment, provider queue/action, booking settings, doctor delete, and existing content views. Android's home_banners and app_content exist as views, so older SQL files creating these as tables are not safe to run unchanged.
- Existing canonical cancellation procedure checks authenticated patient's ownership, source, scheduled/late session, expiry and waiting status; anonymous callers cannot execute it.

## Safe patch
`supabase/android-cancellation-compatibility.sql` adds the missing Android RPC name as a security-invoker wrapper around the existing canonical procedure. The existing procedure retains all authorization and state checks. Tested locally with isolated synthetic PostgreSQL via PGlite 0.6.4; no live patient records. Optional test requires that pinned dependency in an isolated test workspace. The patch has not been applied to Supabase.

## Remaining release blockers
- Reconcile Android provider onboarding, session appointments and support contracts and Super Admin's missing banr_admin_ops with the existing live schema; do not blindly apply old migrations.
- Verify actual deployed web project configuration, authenticated integration, and isolated registration → approval → doctor → appointment → OPD/token flow with synthetic data.
- Verify handset package, installed signing certificate and original signing setup; complete privacy, deletion, backups, Android signed AAB and iOS build/store requirements.
