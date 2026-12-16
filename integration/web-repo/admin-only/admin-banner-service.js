export const BANNER_BUCKET = "banr-banners";
export const MAX_BANNER_BYTES = 2 * 1024 * 1024; // 2 MiB
export const ALLOWED_BANNER_TYPES = Object.freeze({
  "image/png": "png",
  "image/jpeg": "jpg",
  "image/webp": "webp",
});
const ALLOWED_EXTENSIONS = new Set(["png", "jpg", "jpeg", "webp"]);
const PRIVATE_HOST_RE = /^(localhost|127\.|0\.0\.0\.0|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|\[?::1\]?$)/i;

export function esc(value) {
  return String(value ?? "").replace(/[&<>"']/g, (ch) => (
    { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[ch]
  ));
}

export function validateHttpsUrl(rawUrl) {
  const trimmed = String(rawUrl ?? "").trim();
  if (!trimmed) return null;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error("Banner image URL must be a valid HTTPS URL.");
  }
  if (parsed.protocol !== "https:") {
    throw new Error("Banner image URL must use HTTPS.");
  }
  if (!parsed.hostname || PRIVATE_HOST_RE.test(parsed.hostname)) {
    throw new Error("Banner image URL cannot point to localhost or a private network address.");
  }
  return parsed.toString();
}

export function validateScheduleWindow(startsAt, endsAt) {
  const start = startsAt ? String(startsAt).trim() : null;
  const end = endsAt ? String(endsAt).trim() : null;
  if (start && Number.isNaN(Date.parse(start))) {
    throw new Error("Start date/time is invalid.");
  }
  if (end && Number.isNaN(Date.parse(end))) {
    throw new Error("End date/time is invalid.");
  }
  if (start && end && Date.parse(end) <= Date.parse(start)) {
    throw new Error("End date/time must be after start date/time.");
  }
  return {
    startsAt: start ? new Date(Date.parse(start)).toISOString() : null,
    endsAt: end ? new Date(Date.parse(end)).toISOString() : null,
  };
}

function hasValidImageMagicBytes(bytes, mimeType) {
  if (!bytes || bytes.length < 12) return false;
  if (mimeType === "image/png") {
    return bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47;
  }
  if (mimeType === "image/jpeg") {
    return bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
  }
  if (mimeType === "image/webp") {
    const riff = String.fromCharCode(bytes[0], bytes[1], bytes[2], bytes[3]);
    const webp = String.fromCharCode(bytes[8], bytes[9], bytes[10], bytes[11]);
    return riff === "RIFF" && webp === "WEBP";
  }
  return false;
}

export async function validateBannerImageFile(file) {
  if (!file || typeof file !== "object") {
    throw new Error("Choose an image file to upload.");
  }
  const mime = String(file.type ?? "").toLowerCase();
  const ext = String(file.name ?? "").split(".").pop()?.toLowerCase() ?? "";
  if (!ALLOWED_BANNER_TYPES[mime] || !ALLOWED_EXTENSIONS.has(ext)) {
    throw new Error("Only PNG, JPEG, or WebP banner images are allowed.");
  }
  const size = Number(file.size ?? 0);
  if (!Number.isFinite(size) || size <= 0) {
    throw new Error("Banner image file cannot be empty.");
  }
  if (size > MAX_BANNER_BYTES) {
    throw new Error("Banner image must be 2 MB or smaller.");
  }
  if (typeof file.arrayBuffer === "function") {
    const buffer = await file.arrayBuffer();
    const bytes = new Uint8Array(buffer);
    if (!hasValidImageMagicBytes(bytes, mime)) {
      throw new Error("Uploaded file contents do not match a valid PNG, JPEG, or WebP image.");
    }
  }
  const canonicalExt = ALLOWED_BANNER_TYPES[mime];
  const baseSlug = String(file.name ?? "banner")
    .replace(/\.[^.]+$/, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 32) || "banner";
  const year = new Date().getUTCFullYear();
  const uniqueSuffix = typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
    ? crypto.randomUUID().slice(0, 8)
    : Math.random().toString(36).slice(2, 10);
  return {
    mimeType: mime,
    storagePath: `banners/${year}/${baseSlug}-${uniqueSuffix}.${canonicalExt}`,
  };
}

export function validateBannerPayload(input) {
  const title = String(input?.title ?? "").trim();
  if (title.length < 1 || title.length > 120) {
    throw new Error("Banner title must be between 1 and 120 characters.");
  }
  const description = String(input?.description ?? "").trim();
  if (description.length > 280) {
    throw new Error("Banner description must be 280 characters or fewer.");
  }
  const imageUrl = validateHttpsUrl(input?.imageUrl ?? input?.image_url ?? null);
  const storagePath = input?.storagePath ?? input?.storage_path ?? null;
  if (storagePath && !/^banners\/\d{4}\/[a-z0-9-]+\.(png|jpg|jpeg|webp)$/.test(String(storagePath))) {
    throw new Error("Invalid banner storage path.");
  }
  const sortOrder = Number(input?.sortOrder ?? input?.sort_order ?? 0);
  if (!Number.isInteger(sortOrder) || sortOrder < 0) {
    throw new Error("Sort order must be 0 or greater.");
  }
  const { startsAt, endsAt } = validateScheduleWindow(
    input?.startsAt ?? input?.starts_at ?? null,
    input?.endsAt ?? input?.ends_at ?? null,
  );
  return {
    id: input?.id ?? null,
    title,
    description,
    imageUrl,
    storagePath: storagePath ? String(storagePath) : null,
    sponsored: Boolean(input?.sponsored),
    sortOrder,
    isPublished: Boolean(input?.isPublished ?? input?.is_published),
    startsAt,
    endsAt,
  };
}

async function unwrap(promise) {
  const result = await promise;
  if (result?.error) {
    throw new Error(result.error.message || "Request failed.");
  }
  return result?.data;
}

export function createAdminBannerService(supabaseClient) {
  if (!supabaseClient) {
    throw new Error("Supabase client is required.");
  }

  async function verifyAdminSession() {
    const sessionData = await unwrap(supabaseClient.auth.getSession());
    if (!sessionData?.session) return { user: null, isAdmin: false };
    const userData = await unwrap(supabaseClient.auth.getUser());
    const user = userData?.user ?? null;
    if (!user) return { user: null, isAdmin: false };
    const status = await unwrap(supabaseClient.rpc("banr_admin_status"));
    if (!status?.is_admin) {
      return { user, isAdmin: false };
    }
    return { user, isAdmin: true };
  }

  async function signInOwner(email, password) {
    const normalizedEmail = String(email ?? "").trim();
    const rawPassword = String(password ?? "");
    if (!normalizedEmail || !rawPassword) {
      throw new Error("Enter your owner email and password.");
    }
    const authData = await unwrap(
      supabaseClient.auth.signInWithPassword({ email: normalizedEmail, password: rawPassword }),
    );
    const status = await unwrap(supabaseClient.rpc("banr_admin_status"));
    if (!status?.is_admin) {
      await supabaseClient.auth.signOut();
      throw new Error("This account is not authorized as a BANR Super Admin.");
    }
    return authData.user;
  }

  async function signOutOwner() {
    await unwrap(supabaseClient.auth.signOut());
  }

  async function listBanners() {
    return (await unwrap(supabaseClient.rpc("banr_admin_list_banners"))) ?? [];
  }

  async function uploadBannerImage(file) {
    const { mimeType, storagePath } = await validateBannerImageFile(file);
    await unwrap(
      supabaseClient.storage.from(BANNER_BUCKET).upload(storagePath, file, {
        contentType: mimeType,
        upsert: false,
        cacheControl: "3600",
      }),
    );
    const { data } = supabaseClient.storage.from(BANNER_BUCKET).getPublicUrl(storagePath);
    const publicUrl = validateHttpsUrl(data?.publicUrl);
    return { storagePath, publicUrl };
  }

  async function upsertBanner(payload) {
    const clean = validateBannerPayload(payload);
    return unwrap(
      supabaseClient.rpc("banr_admin_upsert_banner", {
        p_id: clean.id,
        p_title: clean.title,
        p_description: clean.description,
        p_image_url: clean.imageUrl,
        p_storage_path: clean.storagePath,
        p_sponsored: clean.sponsored,
        p_sort_order: clean.sortOrder,
        p_is_published: clean.isPublished,
        p_starts_at: clean.startsAt,
        p_ends_at: clean.endsAt,
      }),
    );
  }

  async function saveDraft(payload) {
    return upsertBanner({ ...payload, isPublished: false });
  }

  async function reorderBanners(orderedIds) {
    if (!Array.isArray(orderedIds) || orderedIds.length === 0) {
      throw new Error("Provide banner IDs to reorder.");
    }
    return (await unwrap(
      supabaseClient.rpc("banr_admin_reorder_banners", { p_ordered_ids: orderedIds }),
    )) ?? [];
  }

  async function setBannerPublished(id, isPublished) {
    if (!id) throw new Error("Banner ID is required.");
    return unwrap(
      supabaseClient.rpc("banr_admin_set_banner_published", {
        p_id: id,
        p_is_published: Boolean(isPublished),
      }),
    );
  }

  async function removeBannerFromDisplay(id, { keepDraft = true } = {}) {
    if (!id) throw new Error("Banner ID is required.");
    if (keepDraft) {
      return setBannerPublished(id, false);
    }
    const deleted = await unwrap(
      supabaseClient.rpc("banr_admin_delete_banner", { p_id: id }),
    );
    if (deleted?.storage_path) {
      await supabaseClient.storage.from(BANNER_BUCKET).remove([deleted.storage_path]);
    }
    return deleted;
  }

  async function getPublicHomeBanners() {
    const nowIso = new Date().toISOString();
    const rows = await unwrap(
      supabaseClient
        .from("home_banners")
        .select("id,title,description,image_url,sponsored,sort_order,starts_at,ends_at")
        .eq("is_published", true)
        .order("sort_order", { ascending: true }),
    );
    return (rows ?? []).filter((row) => (
      (!row.starts_at || Date.parse(row.starts_at) <= Date.parse(nowIso)) &&
      (!row.ends_at || Date.parse(row.ends_at) > Date.parse(nowIso))
    ));
  }

  return {
    verifyAdminSession,
    signInOwner,
    signOutOwner,
    listBanners,
    uploadBannerImage,
    saveDraft,
    upsertBanner,
    reorderBanners,
    setBannerPublished,
    removeBannerFromDisplay,
    getPublicHomeBanners,
  };
}
