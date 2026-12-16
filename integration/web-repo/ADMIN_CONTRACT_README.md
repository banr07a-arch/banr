# BANR Three-App Integration & Contract Verification Notes

## 1. Supabase Project & Contract Check (Nonsecret Identifiers Only)

| App | Project Ref / URL | Verified Source | Contract Status |
| :--- | :--- | :--- | :--- |
| **Android Patient & Provider App** (this workspace) | `qiqzalnzpjdcugswkugh` (`https://qiqzalnzpjdcugswkugh.supabase.co`) | `BuildConfig.SUPABASE_URL` | Verified in workspace (`facilities`, `doctors`, `opd_sessions`, `patient_profiles`, `banr_*` RPCs + Phase 1/2 extensions added gracefully). |
| **Web Patient & Provider Portal** (`banr-vert.vercel.app/provider/`) | **Unverified from container** | Turn 2 snapshot in workspace (`/public/assets/aistudio/*.js`, `*.sql`) has blank `VITE_SUPABASE_URL=` in `.env.example`; Vercel build env is not accessible. | Snapshot schema matches Android base schema (`patient_89b6a623.sql`, `provider_cb700505.sql`, `email-auth_10391317.sql`, `provider-doctor-delete_7454c540.sql`). |
| **Super Admin Web Portal** (`banr-git-build-provider-onboarding-gufran7.vercel.app/admin/`, `github.com/banr07a-arch/banr` PR #8 & #9) | **Unverified from container** | External repo/Vercel preview not attached or publicly indexed from container. | Cannot confirm PR #8 / PR #9 table/RPC names or target `VITE_SUPABASE_URL` without repo/Vercel access. |

**Gate Decision**: Because the two external web deployments' `VITE_SUPABASE_URL` values and PR #8 / PR #9 schemas could not be independently confirmed from this workspace, **no live Supabase database migration, production project switch, or external repo push was executed.**

---

## 2. Shared Contract Summary (Once Same Project Ref Is Confirmed)

Apply `integration/supabase/migrations/20261215_phase1_phase2_super_admin_connect.sql` and reconcile PR #8 / PR #9 with `integration/web-repo/banr_phase1_phase2.patch`:

- **Phase 1 (Banners & Content)**:
  - `public.home_banners` + `banr-banners` storage bucket; RLS allows `anon/authenticated` `SELECT` **only** when `is_published = true` within `[starts_at, ends_at]`.
  - `public.app_content` (`support_email`, `refund_terms`, `help_faqs`, `privacy_sections`, `expert_answers`); RLS allows `SELECT` **only** when `is_published = true`.
  - Super Admin edits/uploads/reorders/publishes via `banr_admin_*` RPCs; Android falls back safely to `PatientContent` defaults when empty or pre-migration.
- **Phase 2 (Account Status, Support, Onboarding & Shared Queues)**:
  - `public.patient_profiles` adds `account_status` / `status_reason` (column-level `UPDATE (name, age, sex)` only for patients; status changes require `banr_admin_set_patient_status`).
  - `public.support_requests` (`SELECT/INSERT` scoped strictly to `auth.uid() = user_id`).
  - `public.provider_onboarding_requests` + `facilities.onboarding_status` (`approved` default for pre-existing rows; new requests stay `pending` until `banr_admin_review_onboarding` approves them, inserts facility/doctor, grants `banr_private.provider_staff`, and logs to `banr_private.admin_audit_logs`).
  - `banr_patient_cancel_appointment` and `banr_provider_session_appointments` share the exact same `banr_private.appointments` + `public.opd_sessions` tables, preserving separate per-doctor queues in hospitals and blocking cross-facility access server-side.
