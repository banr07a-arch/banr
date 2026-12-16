import test from "node:test";
import assert from "node:assert/strict";
import {
  BANNER_BUCKET,
  MAX_BANNER_BYTES,
  createAdminBannerService,
  esc,
  validateBannerImageFile,
  validateBannerPayload,
} from "./admin-banner-service.js";

function makePngBytes(size = 64) {
  const buf = new Uint8Array(size);
  buf[0] = 0x89;
  buf[1] = 0x50;
  buf[2] = 0x4e;
  buf[3] = 0x47;
  buf[4] = 0x0d;
  buf[5] = 0x0a;
  buf[6] = 0x1a;
  buf[7] = 0x0a;
  return buf;
}

function makeFile({ name = "hero-promo.png", type = "image/png", bytes = makePngBytes() } = {}) {
  return {
    name,
    type,
    size: bytes.byteLength,
    async arrayBuffer() {
      return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength);
    },
  };
}

/**
 * In-memory simulator mirroring 20261215_admin_only_banners.sql:
 * - banr_private.super_admins check on every write & admin list
 * - public.home_banners RLS returning only published + in-window rows
 * - storage bucket banr-banners MIME, size, and super-admin write enforcement
 */
function createSyntheticSupabaseEnv() {
  const users = new Map([
    ["owner-uuid", { id: "owner-uuid", email: "synthetic-owner@example.test", confirmed: true }],
    ["patient-uuid", { id: "patient-uuid", email: "synthetic-patient@example.test", confirmed: true }],
    ["unconfirmed-admin-uuid", { id: "unconfirmed-admin-uuid", email: "pending@example.test", confirmed: false }],
  ]);
  const passwords = new Map([
    ["synthetic-owner@example.test", "correct-horse-battery-staple"],
    ["synthetic-patient@example.test", "patient-pass-1234"],
    ["pending@example.test", "pending-pass-1234"],
  ]);
  const superAdmins = new Set(["owner-uuid", "unconfirmed-admin-uuid"]);
  const storageObjects = new Map();
  const banners = [];
  const auditLogs = [];
  let seq = 1;

  function makeClient() {
    let currentUser = null;

    function isSuperAdmin() {
      if (!currentUser) return false;
      const record = users.get(currentUser.id);
      return Boolean(record && record.confirmed && superAdmins.has(record.id));
    }

    function requireSuperAdmin() {
      if (!isSuperAdmin()) {
        throw new Error("Super Admin authorization required.");
      }
      return currentUser.id;
    }

    return {
      auth: {
        async getSession() {
          return { data: { session: currentUser ? { user: currentUser } : null }, error: null };
        },
        async getUser() {
          return { data: { user: currentUser }, error: null };
        },
        async signInWithPassword({ email, password }) {
          if (passwords.get(email) !== password) {
            return { data: { user: null, session: null }, error: { message: "Invalid login credentials." } };
          }
          const found = [...users.values()].find((u) => u.email === email);
          currentUser = { id: found.id, email: found.email };
          return { data: { user: currentUser, session: { user: currentUser } }, error: null };
        },
        async signOut() {
          currentUser = null;
          return { error: null };
        },
      },
      storage: {
        from(bucket) {
          return {
            async upload(path, file, options) {
              if (bucket !== BANNER_BUCKET) return { data: null, error: { message: "Bucket not found." } };
              if (!isSuperAdmin()) return { data: null, error: { message: "Super Admin authorization required." } };
              const mime = options?.contentType ?? file?.type;
              if (!["image/png", "image/jpeg", "image/webp"].includes(mime)) {
                return { data: null, error: { message: "MIME type not allowed by bucket policy." } };
              }
              if (!file || file.size <= 0 || file.size > MAX_BANNER_BYTES) {
                return { data: null, error: { message: "File exceeds bucket size limit." } };
              }
              if (!/^banners\/\d{4}\/[a-z0-9-]+\.(png|jpg|jpeg|webp)$/.test(path)) {
                return { data: null, error: { message: "Storage path violates RLS policy." } };
              }
              storageObjects.set(path, { mime, size: file.size });
              return { data: { path }, error: null };
            },
            getPublicUrl(path) {
              return {
                data: {
                  publicUrl: `https://qiqzalnzpjdcugswkugh.supabase.co/storage/v1/object/public/${bucket}/${path}`,
                },
              };
            },
            async remove(paths) {
              if (!isSuperAdmin()) return { data: null, error: { message: "Super Admin authorization required." } };
              for (const p of paths) storageObjects.delete(p);
              return { data: paths, error: null };
            },
          };
        },
      },
      from(table) {
        if (table !== "home_banners") throw new Error(`Unsupported table: ${table}`);
        const filters = {};
        const builder = {
          select() { return builder; },
          eq(col, val) { filters[col] = val; return builder; },
          order(col, { ascending = true } = {}) {
            const now = Date.now();
            const visible = banners
              .filter((b) => {
                // Public RLS policy always enforces is_published = true + schedule window
                const rlsPass = b.is_published === true &&
                  (!b.starts_at || Date.parse(b.starts_at) <= now) &&
                  (!b.ends_at || Date.parse(b.ends_at) > now);
                if (!rlsPass) return false;
                if (filters.is_published !== undefined && b.is_published !== filters.is_published) return false;
                return true;
              })
              .sort((a, b) => ascending ? a[col] - b[col] : b[col] - a[col])
              .map((b) => ({ ...b }));
            return Promise.resolve({ data: visible, error: null });
          },
        };
        return builder;
      },
      async rpc(fnName, params = {}) {
        try {
          if (fnName === "banr_admin_status") {
            return { data: { is_admin: isSuperAdmin() }, error: null };
          }
          const actor = requireSuperAdmin();
          if (fnName === "banr_admin_list_banners") {
            return {
              data: [...banners].sort((a, b) => a.sort_order - b.sort_order).map((b) => ({ ...b })),
              error: null,
            };
          }
          if (fnName === "banr_admin_upsert_banner") {
            const title = String(params.p_title ?? "").trim();
            if (!title || title.length > 120) throw new Error("Banner title must be between 1 and 120 characters.");
            if (params.p_image_url && !/^https:\/\/[a-zA-Z0-9.-]+/.test(params.p_image_url)) {
              throw new Error("Banner image URL must be a valid public HTTPS URL.");
            }
            const now = new Date().toISOString();
            if (params.p_id) {
              const existing = banners.find((b) => b.id === params.p_id);
              if (!existing) throw new Error("Banner not found.");
              const before = { ...existing };
              Object.assign(existing, {
                title,
                description: String(params.p_description ?? "").trim(),
                image_url: params.p_image_url ?? null,
                storage_path: params.p_storage_path ?? null,
                sponsored: Boolean(params.p_sponsored),
                sort_order: params.p_sort_order ?? existing.sort_order,
                is_published: Boolean(params.p_is_published),
                starts_at: params.p_starts_at ?? null,
                ends_at: params.p_ends_at ?? null,
                updated_at: now,
                updated_by: actor,
              });
              auditLogs.push({ actor, action: "banner_update", id: existing.id, before, after: { ...existing } });
              return { data: { ...existing }, error: null };
            }
            const created = {
              id: `00000000-0000-4000-8000-${String(seq++).padStart(12, "0")}`,
              title,
              description: String(params.p_description ?? "").trim(),
              image_url: params.p_image_url ?? null,
              storage_path: params.p_storage_path ?? null,
              sponsored: Boolean(params.p_sponsored),
              sort_order: params.p_sort_order ?? 0,
              is_published: Boolean(params.p_is_published),
              starts_at: params.p_starts_at ?? null,
              ends_at: params.p_ends_at ?? null,
              updated_at: now,
              updated_by: actor,
            };
            banners.push(created);
            auditLogs.push({ actor, action: "banner_create", id: created.id, before: null, after: { ...created } });
            return { data: { ...created }, error: null };
          }
          if (fnName === "banr_admin_reorder_banners") {
            const ids = params.p_ordered_ids ?? [];
            ids.forEach((id, idx) => {
              const target = banners.find((b) => b.id === id);
              if (target) {
                target.sort_order = idx;
                target.updated_by = actor;
              }
            });
            auditLogs.push({ actor, action: "banner_reorder", id: "batch", after: ids });
            return {
              data: [...banners].sort((a, b) => a.sort_order - b.sort_order).map((b) => ({ ...b })),
              error: null,
            };
          }
          if (fnName === "banr_admin_set_banner_published") {
            const target = banners.find((b) => b.id === params.p_id);
            if (!target) throw new Error("Banner not found.");
            const before = { ...target };
            target.is_published = Boolean(params.p_is_published);
            target.updated_by = actor;
            auditLogs.push({
              actor,
              action: target.is_published ? "banner_publish" : "banner_unpublish",
              id: target.id,
              before,
              after: { ...target },
            });
            return { data: { ...target }, error: null };
          }
          if (fnName === "banr_admin_delete_banner") {
            const idx = banners.findIndex((b) => b.id === params.p_id);
            if (idx === -1) throw new Error("Banner not found.");
            const [removed] = banners.splice(idx, 1);
            auditLogs.push({ actor, action: "banner_delete", id: removed.id, before: removed, after: null });
            return { data: { deleted: true, id: removed.id, storage_path: removed.storage_path }, error: null };
          }
          throw new Error(`Unknown RPC: ${fnName}`);
        } catch (err) {
          return { data: null, error: { message: err.message } };
        }
      },
    };
  }

  return { makeClient, storageObjects, banners, auditLogs };
}

test("owner vs non-admin enforcement blocks non-admin sign-in and server-side writes", async () => {
  const env = createSyntheticSupabaseEnv();
  const ownerClient = env.makeClient();
  const nonAdminClient = env.makeClient();
  const unconfirmedClient = env.makeClient();

  const ownerSvc = createAdminBannerService(ownerClient);
  const nonAdminSvc = createAdminBannerService(nonAdminClient);
  const unconfirmedSvc = createAdminBannerService(unconfirmedClient);

  // 1. Non-admin sign-in rejected and session automatically cleared
  await assert.rejects(
    () => nonAdminSvc.signInOwner("synthetic-patient@example.test", "patient-pass-1234"),
    /not authorized/i,
  );
  assert.deepEqual(await nonAdminSvc.verifyAdminSession(), { user: null, isAdmin: false });

  // 2. Unconfirmed admin row also rejected server-side
  await assert.rejects(
    () => unconfirmedSvc.signInOwner("pending@example.test", "pending-pass-1234"),
    /not authorized/i,
  );

  // 3. Direct non-admin write calls (simulating forged client state) rejected server-side
  await nonAdminClient.auth.signInWithPassword({
    email: "synthetic-patient@example.test",
    password: "patient-pass-1234",
  });
  await assert.rejects(() => nonAdminSvc.listBanners(), /Super Admin authorization required/i);
  await assert.rejects(
    () => nonAdminSvc.saveDraft({ title: "Unauthorized Banner", description: "Should fail" }),
    /Super Admin authorization required/i,
  );
  await assert.rejects(
    () => nonAdminSvc.uploadBannerImage(makeFile()),
    /Super Admin authorization required/i,
  );
  assert.equal(env.banners.length, 0);
  assert.equal(env.storageObjects.size, 0);
  assert.equal(env.auditLogs.length, 0);

  // 4. Verified owner sign-in succeeds
  const signedInOwner = await ownerSvc.signInOwner(
    "synthetic-owner@example.test",
    "correct-horse-battery-staple",
  );
  assert.equal(signedInOwner.email, "synthetic-owner@example.test");
  assert.deepEqual(await ownerSvc.verifyAdminSession(), {
    user: { id: "owner-uuid", email: "synthetic-owner@example.test" },
    isAdmin: true,
  });
});

test("draft banners stay hidden from public API; edit, reorder, publish, unpublish and delete reflect accurately", async () => {
  const env = createSyntheticSupabaseEnv();
  const ownerSvc = createAdminBannerService(env.makeClient());
  const publicSvc = createAdminBannerService(env.makeClient()); // anon public client

  await ownerSvc.signInOwner("synthetic-owner@example.test", "correct-horse-battery-staple");

  // Upload valid PNG & save draft
  const uploaded = await ownerSvc.uploadBannerImage(makeFile({ name: "Free Health Camp.png" }));
  assert.match(uploaded.storagePath, /^banners\/\d{4}\/free-health-camp-[a-z0-9]+\.png$/);
  assert.equal(env.storageObjects.has(uploaded.storagePath), true);

  const draft = await ownerSvc.saveDraft({
    title: "Monsoon Health Camp",
    description: "Walk in before 11 AM",
    imageUrl: uploaded.publicUrl,
    storagePath: uploaded.storagePath,
    sponsored: true,
    sortOrder: 0,
  });
  assert.equal(draft.is_published, false);

  // Admin sees draft; public API does NOT see draft
  assert.equal((await ownerSvc.listBanners()).length, 1);
  assert.equal((await publicSvc.getPublicHomeBanners()).length, 0);

  // Publish draft -> appears in public API
  await ownerSvc.setBannerPublished(draft.id, true);
  let publicList = await publicSvc.getPublicHomeBanners();
  assert.equal(publicList.length, 1);
  assert.equal(publicList[0].title, "Monsoon Health Camp");

  // Create second published banner & edit first banner
  const second = await ownerSvc.upsertBanner({
    title: "24x7 Emergency Support",
    description: "Verified city hospitals",
    sortOrder: 1,
    isPublished: true,
  });
  await ownerSvc.upsertBanner({
    id: draft.id,
    title: "Updated Monsoon Health Camp",
    description: "Book OPD online with zero queue wait",
    imageUrl: uploaded.publicUrl,
    storagePath: uploaded.storagePath,
    sponsored: false,
    sortOrder: 0,
    isPublished: true,
  });

  // Reorder so second appears first
  await ownerSvc.reorderBanners([second.id, draft.id]);
  publicList = await publicSvc.getPublicHomeBanners();
  assert.deepEqual(
    publicList.map((b) => b.title),
    ["24x7 Emergency Support", "Updated Monsoon Health Camp"],
  );

  // Unpublish ("Remove from display", keep draft) -> disappears from public API, kept for admin
  await ownerSvc.removeBannerFromDisplay(second.id, { keepDraft: true });
  publicList = await publicSvc.getPublicHomeBanners();
  assert.deepEqual(publicList.map((b) => b.title), ["Updated Monsoon Health Camp"]);
  assert.equal((await ownerSvc.listBanners()).length, 2);

  // Permanently delete published banner -> disappears from both & storage object cleaned up
  await ownerSvc.removeBannerFromDisplay(draft.id, { keepDraft: false });
  assert.deepEqual(await publicSvc.getPublicHomeBanners(), []);
  assert.equal(env.storageObjects.has(uploaded.storagePath), false);
  assert.equal((await ownerSvc.listBanners()).length, 1);
  assert.ok(env.auditLogs.length >= 6);
});

test("future-scheduled or expired published banners remain hidden from public API", async () => {
  const env = createSyntheticSupabaseEnv();
  const ownerSvc = createAdminBannerService(env.makeClient());
  const publicSvc = createAdminBannerService(env.makeClient());

  await ownerSvc.signInOwner("synthetic-owner@example.test", "correct-horse-battery-staple");

  const now = Date.now();
  await ownerSvc.upsertBanner({
    title: "Future Campaign",
    startsAt: new Date(now + 3600_000).toISOString(),
    endsAt: new Date(now + 7200_000).toISOString(),
    isPublished: true,
  });
  await ownerSvc.upsertBanner({
    title: "Expired Campaign",
    startsAt: new Date(now - 7200_000).toISOString(),
    endsAt: new Date(now - 3600_000).toISOString(),
    isPublished: true,
  });

  assert.equal((await ownerSvc.listBanners()).length, 2);
  assert.deepEqual(await publicSvc.getPublicHomeBanners(), []);
});

test("invalid uploads, spoofed MIME headers, unsafe URLs, and XSS strings are rejected or escaped", async () => {
  const env = createSyntheticSupabaseEnv();
  const ownerSvc = createAdminBannerService(env.makeClient());
  await ownerSvc.signInOwner("synthetic-owner@example.test", "correct-horse-battery-staple");

  // 1. SVG / HTML MIME rejected
  await assert.rejects(
    () => ownerSvc.uploadBannerImage(makeFile({
      name: "xss.svg",
      type: "image/svg+xml",
      bytes: new TextEncoder().encode("<svg onload=alert(1)></svg>"),
    })),
    /Only PNG, JPEG, or WebP/i,
  );

  // 2. Spoofed PNG (wrong magic bytes) rejected
  await assert.rejects(
    () => ownerSvc.uploadBannerImage(makeFile({
      name: "fake.png",
      type: "image/png",
      bytes: new TextEncoder().encode("<script>alert(1)</script>"),
    })),
    /do not match a valid PNG, JPEG, or WebP/i,
  );

  // 3. Empty file rejected
  await assert.rejects(
    () => validateBannerImageFile(makeFile({ name: "empty.png", type: "image/png", bytes: new Uint8Array(0) })),
    /cannot be empty/i,
  );

  // 4. Oversized (> 2 MB) file rejected
  await assert.rejects(
    () => validateBannerImageFile(makeFile({
      name: "huge.png",
      type: "image/png",
      bytes: makePngBytes(MAX_BANNER_BYTES + 1),
    })),
    /2 MB or smaller/i,
  );

  // 5. Non-HTTPS & private network image URLs rejected
  assert.throws(
    () => validateBannerPayload({ title: "Test", imageUrl: "http://example.com/a.png" }),
    /HTTPS/i,
  );
  assert.throws(
    () => validateBannerPayload({ title: "Test", imageUrl: "javascript:alert(1)" }),
    /HTTPS/i,
  );
  assert.throws(
    () => validateBannerPayload({ title: "Test", imageUrl: "https://127.0.0.1/secret.png" }),
    /private network/i,
  );
  assert.throws(
    () => validateBannerPayload({ title: "Test", imageUrl: "https://192.168.1.10/secret.png" }),
    /private network/i,
  );

  // 6. Invalid date schedule rejected
  assert.throws(
    () => validateBannerPayload({
      title: "Bad Window",
      startsAt: "2026-12-20T10:00:00Z",
      endsAt: "2026-12-19T10:00:00Z",
    }),
    /after start/i,
  );

  // 7. HTML/XSS escaping check
  assert.equal(
    esc('<img src=x onerror="alert(1)">'),
    "&lt;img src=x onerror=&quot;alert(1)&quot;&gt;",
  );
});
