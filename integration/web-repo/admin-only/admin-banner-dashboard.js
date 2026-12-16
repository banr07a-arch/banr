import { createAdminBannerService, esc } from "./admin-banner-service.js";

function toDatetimeLocalValue(isoString) {
  if (!isoString) return "";
  const ms = Date.parse(isoString);
  if (Number.isNaN(ms)) return "";
  const d = new Date(ms);
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function mountAdminBannerDashboard({ container, supabaseClient, onStatusChange } = {}) {
  if (!container) throw new Error("Mount container element is required.");
  const service = createAdminBannerService(supabaseClient);

  const state = {
    loading: true,
    busy: false,
    user: null,
    isAdmin: false,
    error: "",
    status: "",
    banners: [],
    editingId: null,
    draft: {
      title: "",
      description: "",
      imageUrl: "",
      storagePath: "",
      sponsored: false,
      sortOrder: 0,
      isPublished: false,
      startsAt: "",
      endsAt: "",
    },
  };

  function setStatus(message, isError = false) {
    state.error = isError ? message : "";
    state.status = isError ? "" : message;
    if (typeof onStatusChange === "function") {
      onStatusChange({ error: state.error, status: state.status });
    }
  }

  function resetDraft(nextSortOrder = state.banners.length) {
    state.editingId = null;
    state.draft = {
      title: "",
      description: "",
      imageUrl: "",
      storagePath: "",
      sponsored: false,
      sortOrder: nextSortOrder,
      isPublished: false,
      startsAt: "",
      endsAt: "",
    };
  }

  function loadBannerIntoEditor(banner) {
    state.editingId = banner.id;
    state.draft = {
      title: banner.title ?? "",
      description: banner.description ?? "",
      imageUrl: banner.image_url ?? "",
      storagePath: banner.storage_path ?? "",
      sponsored: Boolean(banner.sponsored),
      sortOrder: Number(banner.sort_order ?? 0),
      isPublished: Boolean(banner.is_published),
      startsAt: toDatetimeLocalValue(banner.starts_at),
      endsAt: toDatetimeLocalValue(banner.ends_at),
    };
    setStatus(`Editing "${banner.title}".`);
    render();
  }

  function renderPreviewCard(draft) {
    const title = draft.title.trim() || "Skip the Wait, Book Your OPD with BANR";
    const description = draft.description.trim() || "Live Token · Wait Time · Easy Booking";
    const safeUrl = /^https:\/\//i.test(draft.imageUrl.trim()) ? draft.imageUrl.trim() : "";
    const statusBadge = draft.isPublished ? "Published on Home" : "Draft (Hidden from Patient App)";
    return `
      <div class="admin-preview-wrap">
        <div class="admin-preview-meta">
          <span class="admin-pill ${draft.isPublished ? "is-live" : "is-draft"}">${esc(statusBadge)}</span>
          ${draft.sponsored ? '<span class="admin-pill">Sponsored</span>' : ""}
        </div>
        <article class="hero admin-hero-preview">
          ${safeUrl ? `<img src="${esc(safeUrl)}" alt="${esc(title)}">` : ""}
          <h2>${esc(title)}</h2>
          <p>${esc(description)}</p>
          ${draft.sponsored ? '<p class="sponsored">Sponsored</p>' : ""}
        </article>
      </div>
    `;
  }

  function renderSignIn() {
    return `
      <section class="admin-auth-shell">
        <div class="panel raised stack admin-auth-card">
          <h1 class="pagehead">Super Admin Sign In</h1>
          <p class="subtle">Sign in with your verified BANR owner email and password. Authorization is enforced server-side for every banner write.</p>
          <form class="stack" data-admin-form="signin">
            <label class="field">Owner Email
              <input type="email" name="email" autocomplete="email" required placeholder="owner@domain.com">
            </label>
            <label class="field">Password
              <input type="password" name="password" autocomplete="current-password" required>
            </label>
            <button class="primary" type="submit" ${state.busy ? "disabled" : ""}>Sign In to Super Admin</button>
          </form>
        </div>
      </section>
    `;
  }

  function renderDashboard() {
    const sorted = [...state.banners].sort((a, b) => (a.sort_order ?? 0) - (b.sort_order ?? 0));
    const publishedCount = sorted.filter((b) => b.is_published).length;
    const draftCount = sorted.length - publishedCount;

    return `
      <div class="admin-topbar-row">
        <div>
          <h1 class="pagehead">Home Banner Management</h1>
          <p class="subtle">Signed in as ${esc(state.user?.email)} · ${publishedCount} published · ${draftCount} draft</p>
        </div>
        <div class="admin-topbar-actions">
          <button type="button" class="chip" data-admin-action="new-banner" ${state.busy ? "disabled" : ""}>+ New Banner</button>
          <button type="button" class="chip" data-admin-action="refresh" ${state.busy ? "disabled" : ""}>Refresh</button>
          <button type="button" class="link" data-admin-action="signout" ${state.busy ? "disabled" : ""}>Sign Out</button>
        </div>
      </div>

      <div class="admin-desktop-grid">
        <section class="panel raised stack" aria-label="Banner list">
          <div class="row">
            <h2>Banners (${sorted.length})</h2>
            <span class="small">Top-to-bottom order matches Patient Home</span>
          </div>
          ${sorted.length === 0
            ? '<p class="notice">No custom banners yet. Create a draft or publish your first Home banner on the right.</p>'
            : `<ul class="admin-banner-list">${sorted.map((banner, idx) => `
              <li class="admin-banner-row ${state.editingId === banner.id ? "is-selected" : ""}">
                <div class="admin-banner-thumb">
                  ${banner.image_url
                    ? `<img src="${esc(banner.image_url)}" alt="">`
                    : '<span class="small">Text hero</span>'}
                </div>
                <div class="admin-banner-info">
                  <div class="admin-banner-title-line">
                    <strong>${esc(banner.title)}</strong>
                    <span class="admin-pill ${banner.is_published ? "is-live" : "is-draft"}">${banner.is_published ? "Published" : "Draft"}</span>
                    ${banner.sponsored ? '<span class="admin-pill">Sponsored</span>' : ""}
                  </div>
                  <p class="small">${esc(banner.description || "No subtitle")}</p>
                  <p class="small">Position #${idx + 1}</p>
                </div>
                <div class="admin-banner-controls">
                  <button type="button" class="chip" data-admin-action="move-up:${esc(banner.id)}" ${state.busy || idx === 0 ? "disabled" : ""} aria-label="Move ${esc(banner.title)} up">↑</button>
                  <button type="button" class="chip" data-admin-action="move-down:${esc(banner.id)}" ${state.busy || idx === sorted.length - 1 ? "disabled" : ""} aria-label="Move ${esc(banner.title)} down">↓</button>
                  <button type="button" class="chip" data-admin-action="edit:${esc(banner.id)}" ${state.busy ? "disabled" : ""}>Edit</button>
                  <button type="button" class="chip" data-admin-action="toggle-publish:${esc(banner.id)}" ${state.busy ? "disabled" : ""}>${banner.is_published ? "Remove from Display" : "Publish"}</button>
                  <button type="button" class="chip admin-danger" data-admin-action="delete:${esc(banner.id)}" ${state.busy ? "disabled" : ""}>Delete</button>
                </div>
              </li>
            `).join("")}</ul>`}
        </section>

        <section class="panel raised stack" aria-label="Banner editor and preview">
          <div class="row">
            <h2>${state.editingId ? "Edit Banner" : "Create Banner"}</h2>
            ${state.editingId ? '<button type="button" class="link" data-admin-action="new-banner">Cancel Edit</button>' : ""}
          </div>

          ${renderPreviewCard(state.draft)}

          <form class="stack" data-admin-form="banner">
            <label class="field">Title *
              <input type="text" name="title" maxlength="120" required value="${esc(state.draft.title)}" placeholder="e.g. Same-Day Dental Checkups">
            </label>
            <label class="field">Description
              <input type="text" name="description" maxlength="280" value="${esc(state.draft.description)}" placeholder="e.g. Book verified local clinics in seconds">
            </label>
            <div class="admin-upload-box stack">
              <label class="field">Upload Banner Image (PNG, JPEG, WebP · max 2 MB)
                <input type="file" name="bannerFile" accept="image/png,image/jpeg,image/webp">
              </label>
              <label class="field">Image HTTPS URL (auto-filled on upload)
                <input type="url" name="imageUrl" value="${esc(state.draft.imageUrl)}" placeholder="https://...">
              </label>
            </div>
            <div class="admin-two-col">
              <label class="field">Starts At (optional)
                <input type="datetime-local" name="startsAt" value="${esc(state.draft.startsAt)}">
              </label>
              <label class="field">Ends At (optional)
                <input type="datetime-local" name="endsAt" value="${esc(state.draft.endsAt)}">
              </label>
            </div>
            <label class="admin-checkbox">
              <input type="checkbox" name="sponsored" ${state.draft.sponsored ? "checked" : ""}>
              <span>Show "Sponsored" label</span>
            </label>
            <div class="admin-editor-actions">
              <button type="submit" class="chip" data-submit-mode="draft" ${state.busy ? "disabled" : ""}>Save Draft</button>
              <button type="submit" class="primary" data-submit-mode="publish" ${state.busy ? "disabled" : ""}>${state.editingId && state.draft.isPublished ? "Update Published Banner" : "Publish to Home"}</button>
            </div>
          </form>
        </section>
      </div>
    `;
  }

  function render() {
    const feedback = `
      ${state.error ? `<p role="alert" class="err admin-banner-alert">${esc(state.error)}</p>` : ""}
      ${state.status ? `<p role="status" class="notice admin-banner-status">${esc(state.status)}</p>` : ""}
    `;
    if (state.loading) {
      container.innerHTML = `${feedback}<p class="panel raised" role="status">Verifying Super Admin session…</p>`;
      return;
    }
    container.innerHTML = feedback + (state.isAdmin ? renderDashboard() : renderSignIn());
  }

  async function refreshBanners() {
    state.banners = await service.listBanners();
    if (!state.editingId) {
      state.draft.sortOrder = state.banners.length;
    }
  }

  async function init() {
    state.loading = true;
    render();
    try {
      const { user, isAdmin } = await service.verifyAdminSession();
      if (user && !isAdmin) {
        await service.signOutOwner();
        state.user = null;
        state.isAdmin = false;
        setStatus("Signed-out non-admin session. Only authorized BANR owners can open this portal.", true);
      } else {
        state.user = user;
        state.isAdmin = isAdmin;
        if (isAdmin) {
          await refreshBanners();
        }
      }
    } catch (err) {
      setStatus(err.message || "Could not verify Super Admin session.", true);
    } finally {
      state.loading = false;
      render();
    }
  }

  function syncDraftFromForm(form) {
    const fd = new FormData(form);
    state.draft.title = String(fd.get("title") ?? "");
    state.draft.description = String(fd.get("description") ?? "");
    state.draft.imageUrl = String(fd.get("imageUrl") ?? "");
    state.draft.startsAt = String(fd.get("startsAt") ?? "");
    state.draft.endsAt = String(fd.get("endsAt") ?? "");
    state.draft.sponsored = fd.get("sponsored") === "on";
  }

  container.addEventListener("input", (event) => {
    const form = event.target.closest('form[data-admin-form="banner"]');
    if (!form) return;
    syncDraftFromForm(form);
    const previewWrap = container.querySelector(".admin-preview-wrap");
    if (previewWrap) {
      previewWrap.outerHTML = renderPreviewCard(state.draft);
    }
  });

  container.addEventListener("change", async (event) => {
    if (event.target.name !== "bannerFile") return;
    const file = event.target.files?.[0];
    if (!file || state.busy) return;
    state.busy = true;
    setStatus("Uploading banner image…");
    render();
    try {
      const { storagePath, publicUrl } = await service.uploadBannerImage(file);
      state.draft.storagePath = storagePath;
      state.draft.imageUrl = publicUrl;
      setStatus("Banner image uploaded. Preview updated — save draft or publish.");
    } catch (err) {
      setStatus(err.message || "Image upload rejected.", true);
    } finally {
      state.busy = false;
      render();
    }
  });

  container.addEventListener("click", async (event) => {
    const button = event.target.closest("[data-admin-action]");
    if (!button || state.busy) return;
    const [action, id] = button.dataset.adminAction.split(":");

    if (action === "new-banner") {
      resetDraft();
      setStatus("Ready to create a new banner.");
      render();
      return;
    }

    if (action === "edit") {
      const target = state.banners.find((b) => b.id === id);
      if (target) loadBannerIntoEditor(target);
      return;
    }

    state.busy = true;
    render();
    try {
      if (action === "signout") {
        await service.signOutOwner();
        state.user = null;
        state.isAdmin = false;
        state.banners = [];
        resetDraft(0);
        setStatus("Signed out.");
      } else if (action === "refresh") {
        await refreshBanners();
        setStatus("Banners refreshed.");
      } else if (action === "move-up" || action === "move-down") {
        const sorted = [...state.banners].sort((a, b) => (a.sort_order ?? 0) - (b.sort_order ?? 0));
        const idx = sorted.findIndex((b) => b.id === id);
        const swapIdx = action === "move-up" ? idx - 1 : idx + 1;
        if (idx >= 0 && swapIdx >= 0 && swapIdx < sorted.length) {
          const ids = sorted.map((b) => b.id);
          [ids[idx], ids[swapIdx]] = [ids[swapIdx], ids[idx]];
          state.banners = await service.reorderBanners(ids);
          setStatus("Banner order updated.");
        }
      } else if (action === "toggle-publish") {
        const target = state.banners.find((b) => b.id === id);
        if (target) {
          const nextPublished = !target.is_published;
          await service.setBannerPublished(id, nextPublished);
          await refreshBanners();
          if (state.editingId === id) {
            state.draft.isPublished = nextPublished;
          }
          setStatus(nextPublished ? "Banner published to Home." : "Banner removed from public display (kept as draft).");
        }
      } else if (action === "delete") {
        const target = state.banners.find((b) => b.id === id);
        const confirmed = typeof window === "undefined" || typeof window.confirm !== "function"
          ? true
          : window.confirm(`Permanently delete "${target?.title ?? "this banner"}"?`);
        if (confirmed) {
          await service.removeBannerFromDisplay(id, { keepDraft: false });
          await refreshBanners();
          if (state.editingId === id) resetDraft();
          setStatus("Banner deleted.");
        }
      }
    } catch (err) {
      setStatus(err.message || "Action failed.", true);
    } finally {
      state.busy = false;
      render();
    }
  });

  container.addEventListener("submit", async (event) => {
    const form = event.target.closest("form[data-admin-form]");
    if (!form || state.busy) return;
    event.preventDefault();
    const formType = form.dataset.adminForm;
    state.busy = true;
    render();
    try {
      if (formType === "signin") {
        const fd = new FormData(form);
        const user = await service.signInOwner(fd.get("email"), fd.get("password"));
        state.user = user;
        state.isAdmin = true;
        await refreshBanners();
        resetDraft();
        setStatus("Signed in as BANR Super Admin.");
      } else if (formType === "banner") {
        syncDraftFromForm(form);
        const submitMode = event.submitter?.dataset?.submitMode;
        const shouldPublish = submitMode === "publish";
        const saved = await service.upsertBanner({
          id: state.editingId,
          ...state.draft,
          isPublished: shouldPublish,
        });
        await refreshBanners();
        if (saved) loadBannerIntoEditor(saved);
        setStatus(shouldPublish ? "Banner published." : "Draft saved (not visible to public).");
      }
    } catch (err) {
      setStatus(err.message || "Could not complete request.", true);
    } finally {
      state.busy = false;
      render();
    }
  });

  void init();
  return { refresh: refreshBanners, service };
}
