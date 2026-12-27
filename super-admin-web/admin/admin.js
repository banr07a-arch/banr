import { currentSection, showAdminSection, hideAdminNavigation } from "./admin-layout.js";
import { uploadDisplayImage } from "./home-media.js";
import { createClient } from "@supabase/supabase-js";
import { patientDefaults, providerDefaults, contentWithDefaults, httpsUrl } from "../managed-content.js";

const url = import.meta.env.VITE_SUPABASE_URL;
const key = import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY;
const client = url && key ? createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false } }) : null;
const recoveryOwner = "banr07a@gmail.com";
const recoveryKey = "banr-owner-recovery";
const recoveryRedirect = new URL("./", location.href).href;
const recoveryMemory = new Map();
let recoveryUserId = null;
const recovery = url && key ? createClient(url, key, { auth: {
  flowType: "pkce", storageKey: recoveryKey, persistSession: true,
  autoRefreshToken: false, detectSessionInUrl: false,
  storage: {
    getItem: key => (key.startsWith(recoveryKey + "-") && key.endsWith("-code-verifier")) ? localStorage.getItem(key) : recoveryMemory.get(key) ?? null,
    setItem: (key, value) => (key.startsWith(recoveryKey + "-") && key.endsWith("-code-verifier")) ? localStorage.setItem(key, value) : recoveryMemory.set(key, value),
    removeItem: key => (key.startsWith(recoveryKey + "-") && key.endsWith("-code-verifier")) ? localStorage.removeItem(key) : recoveryMemory.delete(key),
  },
} }) : null;

function recoveryForm() {
  hideAdminNavigation();
  signOut.hidden = true;
  screen.innerHTML = '<form class="panel raised stack" data-form="recovery"><h2>Set Your BANR Password</h2>' +
    '<label class="field">New password<input type="password" name="password" autocomplete="new-password" minlength="12" required></label>' +
    '<label class="field">Confirm password<input type="password" name="confirm" autocomplete="new-password" minlength="12" required></label>' +
    button("Save New Password", "submit") + '</form>';
}
const sessionKey = "banr-admin-session";
let token = sessionStorage.getItem(sessionKey) || "";
const screen = document.querySelector("#screen");
const error = document.querySelector("#error");
const status = document.querySelector("#status");
const signOut = document.querySelector("#sign-out");
const defaults = { patient: patientDefaults, provider: providerDefaults };
const escape = value => String(value ?? "").replace(/[&<>"']/g, ch =>
  ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[ch]);
const button = (label, type = "button") => `<button class="primary" type="${type}">${label}</button>`;
const input = (label, key, value = "", type = "text") =>
  `<label class="field">${label}<input name="${key}" value="${escape(value)}" type="${type}"></label>`;
const area = (label, key, value = "") =>
  `<label class="field">${label}<textarea name="${key}">${escape(value)}</textarea></label>`;

const groups = {
  hero: ["Home banner · Slide 1", "banner"],
  promotions: ["Home banners · Slides 2 & 3", "banner"],
  providerBanner: ["Join as a Provider card", "banner"],
  helpFAQs: ["Help Center", "pair"], privacySections: ["Privacy Policy", "pair"],
  refundTerms: ["Refund Policy", "text"], about: ["About BANR", "text"],
  expertAnswers: ["Expert Q&A", "expert"],
};
const singleBanner = key => key === "hero" || key === "providerBanner";
const isHomeSlide = key => key === "hero" || key === "promotions";
const HOME_ARTWORK = "image-only-v1";

function item(kind, value, key, index = 0) {
  let fields;
  if (kind === "banner") {
    fields = (key === "providerBanner" ? '<input type="hidden" name="title" value="Join as a Provider"><input type="hidden" name="description" value=""><input type="hidden" name="link" value=""><input type="checkbox" name="sponsored" hidden>' :
      input("Slide label (not shown on artwork)", "title", value?.title) +
      '<input type="hidden" name="description" value="' + escape(value?.description ?? "") + '">') +
      '<label class="field">Upload banner image from device<input type="file" data-banner-file accept="image/png,image/jpeg,image/webp"></label>' +
      (isHomeSlide(key) ? '<p class="text-small">The Home slide fills a wide 15:4 frame with no text overlay. Keep the subject near the centre; the edges may be cropped. A slide without an image is not shown in the image-only carousel.</p>' : '<p class="text-small">Recommended provider artwork: 1280 × 720 px (16:9).</p>') +
      '<p class="text-small">PNG, JPG or WebP, up to 5 MB. Use artwork suitable for public display.</p>' +
      '<input type="hidden" name="imageUrl" value="' + escape(httpsUrl(value?.imageUrl)) + '">' +
      '<input type="hidden" name="imageLayout" value="' + (value?.imageLayout === "full" ? "full" : "") + '">' +
      (isHomeSlide(key) ? '<input type="hidden" name="presentation" value="' + (value?.presentation === HOME_ARTWORK ? HOME_ARTWORK : "") + '">' : "") +
      (key === "providerBanner" ? '' : input("Button link (HTTPS)", "link", value?.link, "url") +
      '<label><input name="sponsored" type="checkbox"' + (value?.sponsored === true ? " checked" : "") + '> Sponsored ad</label>') +
      '<p data-banner-feedback role="status">' +
      (httpsUrl(value?.imageUrl) ? 'Saved banner image.' : 'No image selected.') + '</p>' +
      '<div class="banner-actions"><button class="primary" type="submit" data-confirm-banner>Confirm &amp; publish</button>' +
      '<button type="button" data-clear-banner' + (httpsUrl(value?.imageUrl) ? '' : ' disabled') + '>Remove image</button>' +
      '<a href="../" data-view-banner target="_blank" rel="noopener" hidden>View in Patient App</a></div>' +
      '<p class="text-small">Confirm publishes all edits on this Patient App page.</p>' +
      '<img data-banner-preview class="admin-banner-preview" alt="Artwork preview"' +
      (httpsUrl(value?.imageUrl) ? ' src="' + escape(httpsUrl(value?.imageUrl)) + '"' : ' hidden') + '>';
  } else if (kind === "pair") {
    fields = input("Heading or question", "heading", value?.[0]) + area("Text", "body", value?.[1]);
  } else if (kind === "expert") {
    fields = input("Topic", "topic", value?.topic) + input("Question", "question", value?.question) +
      area("Answer", "answer", value?.answer) + input("Reviewer name", "reviewer", value?.review?.name) +
      input("Reviewer credential", "credential", value?.review?.credential) + input("Review date", "reviewDate", value?.review?.date, "date") +
      '<label><input name="approved" type="checkbox"' + (value?.review?.status === "reviewed" && value?.review?.verified === true ? " checked" : "") +
      '> Publish after verifying the reviewer and getting approval</label>';
  } else fields = area("Text", "body", value);
  const controls = singleBanner(key) ? "" : '<div><button type="button" data-move="-1">Move up</button> ' +
    '<button type="button" data-move="1">Move down</button> <button type="button" data-remove>Remove</button></div>';
  return `<fieldset class="stack"><legend>${key === "hero" ? "Slide 1" : key === "promotions" ? "Slide " + (index + 2) : key === "providerBanner" ? "Provider card artwork" : "Entry"}</legend>${fields}${controls}</fieldset>`;
}

function group(key, value) {
  const [label, kind] = groups[key];
  const entries = key === "providerBanner" ? [value] : key === "hero" ? (value ? [value] : []) : value;
  return `<details class="raised" data-group="${key}"><summary>${label}</summary>
    ${key === "promotions" ? '<p>Upload the image for Slide 2 and Slide 3 below.</p>' : ""}
    <div class="stack items">${entries.map((entry, index) => item(kind, entry, key, index)).join("")}</div>
    ${key === "providerBanner" ? "" : '<button type="button" data-add>' +
      (key === "hero" ? "Add custom Slide 1" : key === "promotions" ? "Add another slide" : "Add entry") + '</button>'}</details>`;
}

function readItem(kind, entry, key, index, activateHomeArtwork) {
  const get = name => entry.querySelector('[name="' + name + '"]');
  const value = name => get(name).value.trim();
  if (kind === "banner") {
    const imageUrl = value("imageUrl"), link = value("link");
    if ((imageUrl && !httpsUrl(imageUrl)) || (link && !httpsUrl(link))) throw new Error("Banner links must use HTTPS.");
    const home = isHomeSlide(key);
    const title = value("title") || (home ? "Home slide " + (key === "hero" ? 1 : index + 2) : "Join as a Provider");
    const description = value("description"); // Existing metadata is kept for older app versions.
    const artwork = home && imageUrl && (activateHomeArtwork || value("presentation") === HOME_ARTWORK);
    return { title, description, imageUrl, imageLayout: home ? (imageUrl ? "full" : "") : value("imageLayout"), link, sponsored: get("sponsored").checked, ...(artwork ? { presentation: HOME_ARTWORK } : {}) };
  }
  if (kind === "pair") return [value("heading"), value("body")];
  if (kind === "expert") {
    const answer = { topic: value("topic"), question: value("question"), answer: value("answer") };
    if (get("approved").checked) {
      const name = value("reviewer"), credential = value("credential"), date = value("reviewDate");
      if (![answer.topic, answer.question, answer.answer, name, credential, date].every(Boolean)) {
        throw new Error("Complete the answer and reviewer details before publishing.");
      }
      answer.review = { status: "reviewed", verified: true, name, credential, date };
    }
    return answer;
  }
  return value("body");
}

async function data(request) {
  const result = await request;
  if (result.error) throw result.error;
  return result.data;
}
const admin = (p_action, p_data = {}) => data(client.rpc("banr_admin_session", { p_token: token, p_action, p_data }));

function login(mode = "username") {
  hideAdminNavigation();
  signOut.hidden = true;
  const isSetup = mode === "setup";
  const isEmail = mode === "email";
  screen.innerHTML = '<form class="panel raised stack" data-form="login" data-mode="' + mode + '">' +
    '<h2>' + (isSetup ? 'Set Super Admin Password' : 'Super Admin Sign In') + '</h2>' +
    '<div class="admin-login-tabs" role="tablist" aria-label="Sign in method">' +
    '<button type="button" data-login-mode="username" aria-pressed="' + (!isEmail) + '">Username</button>' +
    '<button type="button" data-login-mode="email" aria-pressed="' + isEmail + '">Verified Email</button>' +
    '</div>' +
    (isEmail
      ? '<label class="field">Super Admin Email<input name="email" type="email" autocomplete="email" required></label>' +
        '<label class="field">Password<input name="password" type="password" autocomplete="current-password" required></label>' +
        button("Sign In with Email", "submit") +
        '<button type="button" data-reset-banr>Forgot BANR Password?</button>'
      : '<label class="field">Username<input name="username" autocomplete="username" required minlength="3" maxlength="32" autocapitalize="none" spellcheck="false"></label>' +
        '<label class="field">Password<input name="password" type="password" autocomplete="current-password" required></label>' +
        (isSetup ? '<label class="field">Setup code<input name="setup" autocomplete="off" required></label><p>Use a password with at least 12 characters.</p>' : '') +
        button(isSetup ? "Set Password" : "Sign In", "submit") +
        (isSetup ? '<button type="button" data-login-mode="username">Back to sign in</button>' :
          '<button type="button" data-login-mode="setup">First-time setup</button>')) +
    '</form>';
}

async function fetchAnalytics() {
  const res = await client.rpc("banr_admin_ops", { p_token: token, p_action: "analytics", p_data: {} });
  if (res.error) {
    if (res.error.code === "42501") throw res.error;
    return null;
  }
  return res.data;
}

async function dashboard() {
  const [settings, analytics] = await Promise.all([admin("load"), fetchAnalytics()]);
  const content = await Promise.all(Object.keys(defaults).map(async key =>
    contentWithDefaults(defaults[key], await admin("content", { key }))));
  const [patient, provider] = content;
  screen.innerHTML = overview(settings, analytics) + '<form class="panel raised stack" data-form="patient"><h2>Patient App Content &amp; Banners</h2>' +
    '<div class="admin-grid">' + input("Header subtitle", "subtitle", patient.subtitle) +
    input("Support email", "supportEmail", patient.supportEmail, "email") + '</div>' +
    '<div class="admin-grid">' + Object.keys(groups).map(key => group(key, patient[key])).join("") + '</div>' +
    '<p>Home uses image-only slides. Publishing updates the patient content feed; the installed app must support that feed. Only reviewed Expert Q&amp;A entries are published.</p>' +
    button("Publish Patient Content", "submit") + '</form>' +
    '<form class="panel raised stack" data-form="provider"><h2>Provider Portal</h2>' +
    input("Header subtitle", "subtitle", provider.subtitle) + area("Notice for signed-in staff", "notice", provider.notice) +
    button("Publish Provider Content", "submit") + '<a href="../provider/">Open Provider Portal</a></form>' +
    '<form class="panel raised stack" data-form="staff"><h2>Clinic Staff Access</h2>' +
    '<p>Create and confirm the staff login in Supabase, then assign a clinic or hospital here.</p>' +
    input("Staff email", "email", "", "email") +
    '<label class="field">Clinic or hospital<select name="facility" required><option value="">Choose a facility</option>' +
    settings.facilities.map(f => `<option value="${escape(f.id)}">${escape(f.name)}</option>`).join("") + '</select></label>' +
    '<div><button class="primary" value="grant_staff">Grant Access</button> <button value="revoke_staff">Remove Access</button></div>' +
    '<div data-staff-list class="stack"></div></form>';
  showStaff(settings.staff);
  signOut.hidden = false;
  syncSection();
}

function overview(settings, analytics) {
  const metrics = analytics ? [
    ["Clinics & Hospitals", `${analytics.facilities.active_booking} active`, `${analytics.facilities.total} total · ${analytics.facilities.suspended} suspended`, "onboarding.html#directory"],
    ["Provider Requests", `${analytics.onboarding.pending_approval} pending`, `${analytics.onboarding.stuck_48h} waiting 48h+ · ${analytics.onboarding.approved} approved`, "onboarding.html#requests"],
    ["Doctors & Patients", `${analytics.doctors.bookable} / ${analytics.patients.total}`, `${analytics.doctors.total} doctors · ${analytics.patients.suspended} suspended patients`, "operations.html#doctors"],
    ["Today's Appointments", analytics.today_appointments.total, `${analytics.today_appointments.online} online · ${analytics.today_appointments.walkin} walk-in`, "operations.html#appointments"],
    ["Live OPD Sessions", `${analytics.live_opd.open} open`, `${analytics.live_opd.paused} paused · ${analytics.live_opd.late} late · ${analytics.live_opd.scheduled_today} scheduled`, "operations.html#opd"],
    ["Support Tickets", `${analytics.support.open} open`, `${analytics.support.in_progress} in progress · ${analytics.support.resolved} resolved`, "onboarding.html#support"],
  ] : [
    ["Facilities available for assignment", settings.facilities.length, "Clinics & hospitals directory", "onboarding.html#directory"],
    ["Staff assignments", settings.staff.length, "Active clinic & hospital logins", "./#staff"],
    ["Provider requests", "Review", "Open onboarding queue", "onboarding.html#requests"],
  ];

  const tools = [
    ["Patient App Content & Banners", "Upload and reorder Home slides, provider artwork, FAQs, policies, and Expert Q&A.", "./#patient"],
    ["Provider Portal Content", "Update the portal subtitle and signed-in staff notice.", "./#provider"],
    ["Provider Onboarding & Directory", "Review registrations, approve/reject/request corrections, manage directory & subscriptions.", "onboarding.html#requests"],
    ["Doctors & Patients", "Manage doctor consultation settings, booking availability, and patient account statuses.", "operations.html#doctors"],
    ["Appointments & Live OPD", "Monitor live clinic/hospital queues, tokens, delays, and cancel waiting appointments.", "operations.html#opd"],
    ["Platform Settings & Audit Logs", "Configure global booking pauses, maintenance notices, and inspect admin activity logs.", "operations.html#settings"],
  ];

  return '<div data-admin-overview class="stack">' +
    (analytics ? '' : '<p class="admin-notice-warn">Extended statistics are unavailable. Doctor, patient, appointment, OPD and settings pages may also be unavailable. You can still manage app content and staff access here.</p>') +
    '<div class="admin-summary-grid" aria-label="Dashboard summary">' +
    metrics.map(([label, value, sub, href]) =>
      `<a class="panel raised admin-metric" href="${href}"><span>${escape(label)}</span><strong>${escape(value)}</strong><small>${escape(sub)}</small></a>`
    ).join("") +
    '</div><section class="panel raised stack"><h2>Manage BANR Platform</h2><div class="admin-tool-list">' +
    tools.map(([label, description, href]) => `<a href="${href}"><strong>${escape(label)}</strong><span>${escape(description)}</span><span aria-hidden="true">›</span></a>`).join("") +
    '</div></section></div>';
}

function syncSection() {
  if (!screen.querySelector('[data-form="patient"]')) return;
  const selected = currentSection(["dashboard", "patient", "provider", "staff"], "dashboard");
  showAdminSection(selected);
  screen.querySelector("[data-admin-overview]").hidden = selected !== "dashboard";
  for (const form of screen.querySelectorAll("form[data-form]")) form.hidden = form.dataset.form !== selected;
}
window.addEventListener("hashchange", () => {
  syncSection();
  document.querySelector("#page-title").focus();
});

function showStaff(staff) {
  screen.querySelector("[data-staff-list]").innerHTML = staff.length
    ? '<h3>Current staff assignments</h3><ul>' +
      staff.map(row => `<li>${escape(row.email)} · ${escape(row.facility)}</li>`).join("") + '</ul>'
    : '<p>No clinic staff assigned.</p>';
}

let busy = false;
async function run(action, feedback) {
  if (busy) return;
  busy = true;
  error.textContent = status.textContent = "";
  try { await action(); }
  catch (failure) {
    const message = failure.message || "Action failed.";
    error.textContent = message;
    if (feedback) feedback.textContent = message;
  }
  finally { busy = false; }
}

let pendingBannerUploads = 0;
screen.addEventListener("change", async event => {
  const picker = event.target.closest("[data-banner-file]");
  const file = picker?.files[0];
  if (!file) return;
  const entry = picker.closest("fieldset");
  const feedback = entry.querySelector("[data-banner-feedback]");
  picker.disabled = true;
  pendingBannerUploads++;
  try {
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024) {
      throw new Error("Choose a PNG, JPG or WebP image up to 5 MB.");
    }
    feedback.textContent = "Uploading.";
    const { url: uploaded, dimensions } = await uploadDisplayImage(client, token, file);
    if (isHomeSlide(entry.closest("[data-group]").dataset.group)) entry.closest("form").dataset.homeArtworkChanged = "true";
    entry.querySelector('[name="imageUrl"]').value = uploaded;
    entry.querySelector('[name="imageLayout"]').value = "full";
    const preview = entry.querySelector("[data-banner-preview]");
    preview.src = uploaded;
    preview.hidden = false;
    entry.querySelector("[data-clear-banner]").disabled = false;
    entry.querySelector("[data-view-banner]").hidden = true;
    feedback.textContent = "Uploaded · " + dimensions + ". Ready to publish.";
  } catch (failure) {
    feedback.textContent = failure.message || "Upload failed.";
  } finally {
    pendingBannerUploads--;
    picker.value = "";
    picker.disabled = false;
  }
});

screen.addEventListener("click", event => {
  const reset = event.target.closest("[data-reset-banr]");
  if (reset) {
    const email = reset.form.elements.email.value.trim().toLowerCase();
    reset.disabled = true;
    void run(async () => {
      try {
        if (email !== recoveryOwner) throw new Error("Enter your BANR owner email first.");
        await data(recovery.auth.resetPasswordForEmail(email, { redirectTo: recoveryRedirect }));
        status.textContent = "Check your BANR inbox. Open the reset link in this same browser.";
      } finally { reset.disabled = false; }
    });
    return;
  }
  const clear = event.target.closest("[data-clear-banner]");
  if (clear) {
    const entry = clear.closest("fieldset");
    if (entry.querySelector("[data-banner-file]").disabled) return;
    if (isHomeSlide(entry.closest("[data-group]").dataset.group)) entry.closest("form").dataset.homeArtworkChanged = "true";
    entry.querySelector('[name="imageUrl"]').value = "";
    entry.querySelector('[name="imageLayout"]').value = "";
    const preview = entry.querySelector("[data-banner-preview]");
    preview.removeAttribute("src");
    preview.hidden = true;
    clear.disabled = true;
    entry.querySelector("[data-view-banner]").hidden = true;
    entry.querySelector("[data-banner-feedback]").textContent = "Image removed from draft. Confirm & publish to apply.";
    return;
  }
  const mode = event.target.closest("[data-login-mode]");
  if (mode) { error.textContent = ""; login(mode.dataset.loginMode); return; }
  const target = event.target.closest("[data-add],[data-remove],[data-move]");
  if (!target) return;
  if (target.hasAttribute("data-add")) {
    const groupEl = target.closest("[data-group]");
    const entries = groupEl.querySelector(".items");
    if (groupEl.dataset.group === "hero" && entries.childElementCount) return;
    entries.insertAdjacentHTML("beforeend", item(groups[groupEl.dataset.group][1], undefined, groupEl.dataset.group, entries.childElementCount));
  } else {
    const entry = target.closest("fieldset");
    const groupEl = entry.closest("[data-group]");
    if (target.hasAttribute("data-remove")) entry.remove();
    else if (target.dataset.move === "-1" && entry.previousElementSibling) entry.before(entry.previousElementSibling);
    else if (target.dataset.move === "1" && entry.nextElementSibling) entry.after(entry.nextElementSibling);
    if (groupEl.dataset.group === "promotions") {
      groupEl.querySelectorAll("legend").forEach((legend, index) => { legend.textContent = "Slide " + (index + 2); });
    }
  }
});

screen.addEventListener("submit", event => {
  event.preventDefault();
  const entry = event.submitter?.closest("[data-group] fieldset");
  const bannerFeedback = entry?.querySelector("[data-banner-feedback]");
  void run(async () => {
    const form = event.target;
    const key = form.dataset.form;
    const raw = Object.fromEntries(new FormData(form));
    if (key === "recovery") {
      if (!recoveryUserId) throw new Error("Open a fresh BANR password reset link.");
      if (raw.password !== raw.confirm) throw new Error("The two passwords do not match.");
      if (raw.password.length < 12) throw new Error("Use at least 12 characters.");
      const { user } = await data(recovery.auth.getUser());
      if (user?.id !== recoveryUserId || user.email?.toLowerCase() !== recoveryOwner) {
        throw new Error("This is not the BANR owner recovery session.");
      }
      await data(recovery.auth.updateUser({ password: raw.password }));
      recoveryUserId = null;
      await recovery.auth.signOut({ scope: "local" }).catch(() => {});
      login("email");
      status.textContent = "Password saved. Sign in with your new password.";
      return;
    }
    if (key === "login") {
      if (form.dataset.mode === "email") {
        const email = raw.email?.trim().toLowerCase();
        if (!email || !raw.password) throw new Error("Enter your Super Admin email and password.");
        const { error: authErr } = await client.auth.signInWithPassword({ email, password: raw.password });
        if (authErr) throw new Error(authErr.message || "Email sign-in failed.");
        try {
          token = await data(client.rpc("banr_admin_email_session"));
        } finally {
          await client.auth.signOut().catch(() => {});
        }
        if (!token) throw new Error("Super Admin access required for this account.");
      } else {
        const username = raw.username.trim().toLowerCase();
        if (!/^[a-z0-9][a-z0-9_-]{2,31}$/.test(username)) throw new Error("Enter a valid username.");
        const length = new TextEncoder().encode(raw.password).length;
        if (length < 12 || length > 72) throw new Error("Use a password between 12 and 72 bytes.");
        token = await data(client.rpc("banr_admin_credentials", {
          p_username: username, p_password: raw.password, p_setup: raw.setup?.trim() || null,
        }));
        if (!token) throw new Error("Sign-in failed. Check your details and try again later.");
      }
      sessionStorage.setItem(sessionKey, token);
      screen.replaceChildren();
      await dashboard();
      return;
    }
    if (key === "staff") {
      if (!raw.email.trim()) throw new Error("Enter the staff email address.");
      const action = event.submitter?.value;
      if (!["grant_staff", "revoke_staff"].includes(action)) return;
      await admin(action, raw);
      showStaff((await admin("load")).staff);
      status.textContent = action === "grant_staff" ? "Clinic access granted." : "Clinic access removed.";
      return;
    }
    if (key === "patient" && pendingBannerUploads) throw new Error("Wait for the banner image to finish uploading.");
    const payload = { subtitle: raw.subtitle.trim() };
    if (key === "provider") payload.notice = raw.notice.trim();
    else {
      payload.supportEmail = raw.supportEmail.trim();
      const activateHomeArtwork = form.dataset.homeArtworkChanged === "true" || isHomeSlide(entry?.closest("[data-group]")?.dataset.group);
      for (const [name, [, kind]] of Object.entries(groups)) {
        const entries = Array.from(form.querySelectorAll('[data-group="' + name + '"] fieldset'),
          (entryEl, index) => readItem(kind, entryEl, name, index, activateHomeArtwork));
        payload[name] = name === "providerBanner" ? (entries[0]?.imageUrl ? entries[0] : null) :
          name === "hero" ? (entries[0] ?? null) : name === "expertAnswers"
          ? entries.filter(entryItem => entryItem.review?.verified) : entries;
      }
    }
    const value = contentWithDefaults(defaults[key], payload, true);
    if (bannerFeedback) bannerFeedback.textContent = "Publishing to Patient App…";
    await admin("save_content", { key, value });
    if (key === "patient") {
      const published = await data(client.rpc("banr_app_content", { p_key: "patient" }));
      const comparable = content => [content?.hero, content?.providerBanner, ...(content?.promotions ?? [])]
        .map(banner => banner ? [banner.title, banner.description ?? "", banner.imageUrl ?? "", banner.imageLayout ?? "", banner.link ?? "", banner.sponsored === true, banner.presentation ?? ""] : null);
      if (JSON.stringify(comparable(published)) !== JSON.stringify(comparable(value))) {
        throw new Error("Saved, but the Patient App could not confirm the banner update. Try opening the app again.");
      }
      delete form.dataset.homeArtworkChanged;
      for (const group of ["hero", "promotions"]) {
        const items = group === "hero" ? [published?.hero] : published?.promotions ?? [];
        form.querySelectorAll('[data-group="' + group + '"] [name="presentation"]').forEach((input, index) => {
          input.value = items[index]?.presentation === HOME_ARTWORK ? HOME_ARTWORK : "";
        });
      }
      for (const row of form.querySelectorAll("[data-banner-feedback]")) {
        row.textContent = "Published to Patient App.";
        row.closest("fieldset").querySelector("[data-view-banner]").hidden = false;
      }
      status.textContent = "Published and verified in the patient content feed.";
    } else status.textContent = "Published. Changes appear when the app is reopened.";
  }, bannerFeedback);
});

signOut.addEventListener("click", () => void run(async () => {
  try { await admin("signout"); }
  finally { token = ""; sessionStorage.removeItem(sessionKey); login(); }
}));

if (!client) error.textContent = "Connect BANR to Supabase to use Super Admin.";
else void run(async () => {
  const callback = new URL(location.href);
  const recoveryCode = callback.searchParams.get("code");
  const recoveryFlow = callback.searchParams.get("sb_flow_id");
  const hasAuthError = callback.searchParams.has("error") || callback.hash.startsWith("#error=");
  if (recoveryCode || hasAuthError) {
    history.replaceState(null, "", callback.pathname);
    if (!recoveryCode) { login("email"); throw new Error("Reset link expired or was already used. Request a new one."); }
    try {
      const session = await data(recovery.auth.exchangeCodeForSession(recoveryCode, recoveryFlow ? { flowId: recoveryFlow } : undefined));
      if (session.redirectType !== "recovery" || !session.user?.id ||
          session.user.email?.toLowerCase() !== recoveryOwner) {
        throw new Error("This is not a valid BANR owner recovery link.");
      }
      recoveryUserId = session.user.id;
      token = "";
      sessionStorage.removeItem(sessionKey);
      recoveryForm();
      return;
    } catch (failure) {
      await recovery.auth.signOut({ scope: "local" }).catch(() => {});
      login("email");
      throw new Error("Open a fresh password reset link in the same browser that requested it.");
    }
  }
  if (!token) { login(); return; }
  try { await dashboard(); }
  catch (failure) {
    if (failure.code !== "42501") throw failure;
    token = "";
    sessionStorage.removeItem(sessionKey);
    login();
  }
});
