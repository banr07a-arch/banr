# BANR Super Admin Web-Only Patch (Banners First)

## Scope & Status
- **Implemented locally in this workspace (staging/patch artifacts only)**:
  - `integration/web-repo/admin-only/admin-banner-service.js` — owner sign-in + server-side `banr_admin_status` check, strict PNG/JPEG/WebP + magic-byte + 2 MB upload validation, HTTPS/non-private URL check, draft/edit/reorder/publish/unpublish/remove-from-display service calls, and public published-only `getPublicHomeBanners()`.
  - `integration/web-repo/admin-only/admin-banner-dashboard.js` — desktop banner dashboard UI (owner sign-in, two-column banner list + live Home hero preview + editor form, XSS-escaped rendering).
  - `integration/web-repo/admin-only/admin-banners.css` — desktop layout styles reusing BANR `app.css` palette and `.hero`/`.raised`/`.panel` classes.
  - `integration/web-repo/admin-only/admin-entry.js` — mounts into the existing `/admin/` container (`#admin-banners-root` or existing PR #8/#9 `#admin-screen`).
  - `integration/web-repo/admin-only/backend_banners_read.patch` — minimal patch for `backend.js` adding read-only `homeBanners()` filtered to `is_published = true` and active schedule windows.
  - `integration/web-repo/admin-only/admin-banner.test.mjs` — synthetic Node test suite (`node --test`) verifying owner vs non-admin access, draft hiding, publish/unpublish/remove reflection, and invalid upload rejection.
  - `integration/supabase/migrations/20261215_admin_only_banners.sql` — minimal reviewed SQL migration for `banr_private.super_admins`, `banr_private.admin_audit_logs`, `public.home_banners`, `banr-banners` storage bucket, and `banr_admin_*` RPCs.
- **Proposed only for external repo (`banr07a-arch/banr`, PR #8/#9 `/admin/`)**:
  - Copying/wiring these `admin-only/` modules into the `/admin/` route of `banr07a-arch/banr` (because the external GitHub repo PR #8/#9 source is not in this workspace).
- **Explicitly untouched / deferred**:
  - Live site (`banr-git-build-provider-onboarding-gufran7.vercel.app/admin/`, `banr-vert.vercel.app/provider/`): **unchanged**.
  - Live Supabase database (`qiqzalnzpjdcugswkugh` or PR #8 target): **unchanged** (no migration applied, no real admin credentials bootstrapped).
  - Android app files (`/app/...`): **untouched** in this run.
  - Provider Portal (`portal.js`), provider onboarding, patient account status, support requests, and token/queue integrations: **deferred** (`20261215_phase1_phase2_super_admin_connect.sql` and `banr_phase1_phase2.patch` were NOT applied).

## What Needs Access
1. **GitHub write access to `banr07a-arch/banr` (PR #8 / PR #9 branch)**: to mount `initSuperAdminBanners(...)` inside the existing `/admin/` page and apply `backend_banners_read.patch`.
2. **Supabase SQL Editor / CLI access + Vercel project env confirmation**:
   - Confirm `VITE_SUPABASE_URL` in the `/admin/` Vercel preview matches the intended Supabase project before running SQL.
   - Review and apply `integration/supabase/migrations/20261215_admin_only_banners.sql`.
   - Link the verified owner Auth UUID manually into `banr_private.super_admins` using Supabase SQL Editor (after the owner confirms their account via email sign-in).

## How to Wire Into Existing `/admin/` (PR #8 / PR #9)
1. Copy `admin-banner-service.js`, `admin-banner-dashboard.js`, `admin-banners.css`, and `admin-entry.js` into `admin/` in `banr07a-arch/banr`.
2. Include `admin-banners.css` in `admin/index.html` alongside `../app.css`, add `<body class="admin-page">`, and add a `<section id="admin-banners-root"></section>` container inside the existing `/admin/` workspace (or pass your existing `/admin/` container & `supabase` client to `initSuperAdminBanners({ container, supabaseClient })`).
3. Ensure `vite.config.js` already lists `admin: "admin/index.html"` under `build.rollupOptions.input` (per PR #8).
4. Optional for patient web banner reads: `git apply integration/web-repo/admin-only/backend_banners_read.patch` and render `await backend.homeBanners()` in `app.js` with fallback to `promotions`.

## How to Test & Deploy
- Run synthetic tests locally in this workspace:
  ```bash
  node --test integration/web-repo/admin-only/admin-banner.test.mjs
  ```
- In `banr07a-arch/banr` after wiring `/admin/`:
  1. Run `npm run build` (`vite build`) to verify `/admin/` bundles cleanly.
  2. Apply `integration/supabase/migrations/20261215_admin_only_banners.sql` in Supabase and link the verified owner Auth UUID in `banr_private.super_admins`.
  3. Deploy preview on Vercel (`VITE_SUPABASE_URL` and `VITE_SUPABASE_PUBLISHABLE_KEY` set), then verify: non-admin login is rejected, draft banner stays absent from public `home_banners` REST query, publishing makes it appear on Home, unpublishing/deleting removes it immediately, and invalid files (`.svg`, `>2 MB`, empty) are blocked.
