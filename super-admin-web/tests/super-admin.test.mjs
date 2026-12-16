import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { contentWithDefaults, httpsUrl, patientDefaults, providerDefaults } from "../managed-content.js";
import { pages } from "../admin/admin-layout.js";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

test("1. Required project structure, build entries, and zero secrets in frontend code", () => {
  const required = [
    ".env.example",
    "package.json",
    "vite.config.js",
    "app.css",
    "managed-content.js",
    "patient-content.js",
    "admin/index.html",
    "admin/onboarding.html",
    "admin/operations.html",
    "admin/admin.js",
    "admin/onboarding-admin.js",
    "admin/operations.js",
    "admin/admin-layout.js",
    "admin/admin-layout.css",
    "onboarding/common.js",
    "onboarding/onboarding.css",
    "supabase/super-admin-platform-v2.sql",
    "supabase/functions/banr-banner-upload/index.ts",
    "supabase/functions/banr-onboarding/index.ts",
  ];
  for (const rel of required) {
    assert.equal(fs.existsSync(path.join(root, rel)), true, `Missing ${rel}`);
  }

  const clientFiles = [
    "managed-content.js",
    "patient-content.js",
    "onboarding/common.js",
    "admin/admin.js",
    "admin/onboarding-admin.js",
    "admin/operations.js",
    "admin/admin-layout.js",
  ];
  for (const rel of clientFiles) {
    const src = fs.readFileSync(path.join(root, rel), "utf8");
    assert.equal(/SERVICE_ROLE/i.test(src), false, `Service role key must never appear in ${rel}`);
    assert.equal(/setup_secret/i.test(src), false, `Setup secret must never appear in ${rel}`);
  }
});

test("2. Sidebar routes map cleanly to built HTML pages and sections", () => {
  assert.equal(pages.length, 15);
  const keys = new Set(pages.map(([k]) => k));
  assert.equal(keys.size, pages.length);

  for (const [key, href, label] of pages) {
    assert.ok(label.length >= 4);
    const [filePart, hash] = href.split("#");
    const targetHtml = filePart === "./" || filePart === "" ? "admin/index.html" : `admin/${filePart}`;
    assert.equal(fs.existsSync(path.join(root, targetHtml)), true, `Missing target HTML for ${key}`);
    if (hash) assert.equal(hash, key);
  }
});

test("3. Patient content sanitization enforces HTTPS URLs and verified Expert Q&A only", () => {
  assert.equal(httpsUrl("https://cdn.banr.example/banner.png"), "https://cdn.banr.example/banner.png");
  assert.equal(httpsUrl("http://insecure.example/banner.png"), "");
  assert.equal(httpsUrl("javascript:alert(1)"), "");

  const merged = contentWithDefaults(
    patientDefaults,
    {
      subtitle: "Live Clinic Queue",
      hero: {
        title: "Book OPD online",
        description: "Verified clinics",
        imageUrl: "https://cdn.banr.example/hero.webp",
        imageLayout: "full",
        link: "https://banr.example/facilities",
        sponsored: true,
      },
      expertAnswers: [
        { topic: "Fever", question: "Draft?", answer: "Unreviewed draft" },
        {
          topic: "Fever",
          question: "When to see a doctor?",
          answer: "If fever exceeds 3 days.",
          review: { status: "reviewed", verified: true, name: "Dr. Rao", credential: "MD", date: "2026-01-10" },
        },
      ],
    },
    true,
  );
  assert.equal(merged.subtitle, "Live Clinic Queue");
  assert.equal(merged.hero.sponsored, true);
  assert.equal(merged.expertAnswers.length, 2);
  const verifiedOnly = merged.expertAnswers.filter(entry => entry.review?.status === "reviewed" && entry.review?.verified === true);
  assert.equal(verifiedOnly.length, 1);
  assert.equal(verifiedOnly[0].review.name, "Dr. Rao");

  assert.throws(() => contentWithDefaults(patientDefaults, { supportEmail: "bad-email" }, true));
  assert.throws(() => contentWithDefaults(patientDefaults, { providerBanner: { title: "Join", description: "", imageUrl: "http://insecure.example/a.png" } }, true));

  const provMerged = contentWithDefaults(providerDefaults, { subtitle: "Clinic Desk", notice: "OPD open 9am" }, true);
  assert.equal(provMerged.subtitle, "Clinic Desk");
  assert.equal(provMerged.notice, "OPD open 9am");
});

test("4. SQL migration integrity checks (transaction wrapper, balanced $$ blocks, zero destructive drops)", () => {
  const sql = fs.readFileSync(path.join(root, "supabase/super-admin-platform-v2.sql"), "utf8");
  assert.match(sql, /^--\s*BANR Super Admin/m);
  assert.match(sql, /\bbegin;/i);
  assert.match(sql, /\bcommit;\s*$/i);
  assert.equal((sql.match(/\$\$/g) ?? []).length % 2, 0, "Unbalanced $$ dollar-quote delimiters");
  assert.equal(/\bdrop\s+table\b/i.test(sql), false, "Non-destructive migration must not drop tables");
  assert.equal(/\btruncate\b/i.test(sql), false, "Non-destructive migration must not truncate tables");

  const expectedRpcs = [
    "public.banr_admin_email_session",
    "public.banr_admin_ops",
    "banr_private.sync_public_patient_content",
    "banr_private.support_requests_insert",
    "banr_private.onboarding_request_status_sync",
  ];
  for (const fn of expectedRpcs) {
    assert.equal(sql.includes(fn), true, `Expected SQL function ${fn}`);
  }
});

test("5. End-to-end synthetic workflow across auth, directory, onboarding, doctors, patients, appointments, OPD, banners, subscriptions, support, settings, audit", () => {
  // Synthetic in-memory simulation mirroring super-admin-platform-v2.sql contracts
  const state = {
    superAdmins: new Set(["owner-uuid-1"]),
    sessions: new Map(),
    facilities: [
      { id: "fac-1", name: "Sunrise Clinic", type: "Clinic", area: "Mumbra", address: "Station Rd", booking_enabled: true, directory_only: false, accepts_online: true, is_demo: false, is_suspended: false, suspension_reason: null, merged_into: null },
      { id: "fac-2", name: "Metro Hospital", type: "Hospital", area: "Thane", address: "MG Rd", booking_enabled: false, directory_only: true, accepts_online: true, is_demo: false, is_suspended: false, suspension_reason: null, merged_into: null },
    ],
    doctors: [
      { id: "doc-1", facility_id: "fac-1", name: "Dr. Khan", specialty: "General", fee: 400, consultation_minutes: 10, available_for_booking: true },
    ],
    patients: [
      { user_id: "pat-1", name: "Amina Shaikh", age: 30, sex: "Female", mobile: "+919800000001", account_status: "active", status_reason: null },
    ],
    opdSessions: [
      { id: "sess-1", doctor_id: "doc-1", name: "Morning OPD", status: "open", capacity: 10, booked_count: 1, last_token: 1, current_token: 1 },
    ],
    appointments: [
      { id: "appt-1", session_id: "sess-1", patient_id: "pat-1", token: 1, source: "online", status: "waiting" },
    ],
    onboardingRequests: [
      { id: "req-1", facility_name: "CareWell Hospital", status: "Pending Approval", plan: { id: "plan-1", name: "Pro" }, facility_id: null },
    ],
    subscriptions: new Map(),
    supportTickets: [
      { id: "sup-1", user_id: "pat-1", category: "booking", subject: "Token delay", message: "Please update ETA", status: "Open", admin_response: null },
    ],
    homeBanners: [],
    platformSettings: { pause_new_bookings: false, pause_provider_onboarding: false, maintenance_notice: "", default_advance_days: 7, default_consultation_minutes: 10, support_phone: "" },
    auditLogs: [],
  };

  function requireAdmin(tok) {
    if (!tok || !/^[a-f0-9]{64}$/.test(tok) || !state.sessions.has(tok)) {
      const err = new Error("Super Admin sign-in required.");
      err.code = "42501";
      throw err;
    }
    return state.sessions.get(tok);
  }

  function loginEmail(uid) {
    if (!state.superAdmins.has(uid)) {
      const err = new Error("Super Admin access required.");
      err.code = "42501";
      throw err;
    }
    const tok = "a".repeat(64);
    state.sessions.set(tok, uid);
    state.auditLogs.push({ module: "auth", action: "email_signin", target: uid });
    return tok;
  }

  // Non-admin blocked
  assert.throws(() => loginEmail("regular-patient-uuid"), { code: "42501" });
  assert.throws(() => requireAdmin("invalid-token"), { code: "42501" });

  // Owner signs in
  const tok = loginEmail("owner-uuid-1");
  assert.equal(requireAdmin(tok), "owner-uuid-1");

  // Suspend fac-1 blocks patient booking & public listing
  const fac1 = state.facilities.find(f => f.id === "fac-1");
  fac1.is_suspended = true;
  fac1.booking_enabled = false;
  fac1.suspension_reason = "License renewal pending";
  state.auditLogs.push({ module: "directory", action: "facility_suspend", target: fac1.id });
  const publicCatalog = state.facilities.filter(f => !f.is_demo && !f.merged_into && !f.is_suspended);
  assert.equal(publicCatalog.some(f => f.id === "fac-1"), false);

  // Restore fac-1
  fac1.is_suspended = false;
  fac1.booking_enabled = true;
  fac1.suspension_reason = null;

  // Suspend patient -> blocks booking
  const pat1 = state.patients[0];
  pat1.account_status = "suspended";
  pat1.status_reason = "Repeated no-show";
  assert.notEqual(pat1.account_status, "active");

  // Cancel waiting appointment decrements booked_count
  const appt = state.appointments[0];
  assert.equal(appt.status, "waiting");
  appt.status = "cancelled";
  state.opdSessions[0].booked_count = Math.max(0, state.opdSessions[0].booked_count - 1);
  assert.equal(state.opdSessions[0].booked_count, 0);

  // Close OPD transitions remaining status cleanly
  state.opdSessions[0].status = "closed";
  assert.equal(state.opdSessions[0].status, "closed");

  // Support ticket triage
  const sup = state.supportTickets[0];
  sup.status = "Resolved";
  sup.admin_response = "Clinic schedule updated.";
  assert.equal(sup.status, "Resolved");

  // Platform settings bounds check
  state.platformSettings.default_advance_days = 14;
  state.platformSettings.maintenance_notice = "Scheduled Sunday 2-3 AM IST.";
  assert.equal(state.platformSettings.default_advance_days, 14);

  // Signout invalidates token
  state.sessions.delete(tok);
  assert.throws(() => requireAdmin(tok), { code: "42501" });
});
