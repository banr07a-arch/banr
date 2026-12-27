import { httpsUrl } from "../managed-content.js";
import { uploadDisplayImage } from "./home-media.js";
import { currentSection, showAdminSection, hideAdminNavigation } from "./admin-layout.js";
import { connection, screen, err, status, escape, input, area, button, option, data, edge } from "../onboarding/common.js";

let client;
const session = () => sessionStorage.getItem("banr-admin-session");
const admin = (p_action, p_data = {}) => data(client.rpc("banr_onboarding_admin", { p_token: session(), p_action, p_data }));
async function ops(p_action, p_data = {}) {
  const res = await client.rpc("banr_admin_ops", { p_token: session(), p_action, p_data });
  if (res.error) throw res.error;
  return res.data;
}

const stages = ["Requested", "Link Sent", "Link Opened", "Registered", "Email Verified", "Profile Completed", "Pending Approval", "Correction Required", "Approved", "Rejected"];
const date = value => value ? new Date(value).toLocaleString() : "";
let query = { search: "", status: "", mode: "", offset: 0 };
let dirQuery = { search: "", type: "", status: "", offset: 0 };
let supportQuery = { search: "", status: "", offset: 0 };
let auditQuery = { search: "", module: "", offset: 0 };

const signOut = document.querySelector("#sign-out");
const section = () => currentSection(["requests", "plans", "templates", "directory", "support", "audit"], "requests");
const panel = body => '<section class="panel raised stack">' + body + '</section>';
const action = (label, name, id) => button(label, 'type="button" data-action="' + name + '" data-id="' + escape(id) + '"');

const sampleTemplateVars = {
  contact: "Dr. Ayesha Khan",
  facility: "Crescent Care Clinic",
  mode: "Self Registration",
  link: "https://banr.example/onboarding/?token=sample",
  verification_link: "https://banr.example/verify",
  portal: "https://banr.example/provider/",
  reason: "Upload a clearer clinic registration certificate.",
};
function renderTemplatePreview(text) {
  return String(text ?? "").replace(/\{\{([a-z_]+)\}\}/g, (_, k) => sampleTemplateVars[k] ?? "");
}

function requestCard(r) {
  return '<article class="panel raised stack' + (r.stuck ? ' stuck' : '') + '"><h3>' + escape(r.facility_name) + '</h3>' +
    '<p>' + escape(r.contact_name) + ' · ' + escape(r.phone) + ' · ' + escape(r.email) + '</p>' +
    '<p>' + escape(r.mode === 'self' ? 'Self Registration' : 'Assisted Onboarding') + ' · ' + escape(date(r.created_at)) + '</p>' +
    (r.claim_facility_id ? '<p>Directory claim · ' + escape(r.claim_facility_id) + '</p>' : '') +
    (r.claim_external_id ? '<p>External claim · <a href="https://www.openstreetmap.org/' + escape(r.claim_external_id.slice(4)) + '" target="_blank" rel="noopener noreferrer">Open source listing</a></p>' : '') +
    '<p><strong>' + escape(r.status) + '</strong>' + (r.stuck ? ' · Waiting over 48 hours' : '') + '</p>' +
    (r.contacted_at ? '<p>Contacted ' + escape(date(r.contacted_at)) + '</p>' : '') +
    '<div class="actions">' + action("Review", "review", r.id) + action("Mark contacted", "contact", r.id) +
    (["Requested", "Link Sent", "Link Opened"].includes(r.status) ?
      (r.mode === "self" ? action("Resend link", "resend", r.id) : action("Start registration", "convert", r.id)) : "") +
    '</div><details><summary>Follow-up notes</summary><ul>' + r.notes.map(n => '<li>' + escape(n.text) + ' · ' + escape(date(n.at)) + '</li>').join("") +
    '</ul><form data-form="note" data-id="' + escape(r.id) + '" class="stack">' + area("Add note", "note", "", "required maxlength=3000") +
    button("Save Note", 'type="submit"') + '</form></details><div data-review="' + escape(r.id) + '"></div></article>';
}

function planCard(plan = { details: {}, active: true }) {
  const p = plan.details;
  return '<form data-form="plan" data-id="' + escape(plan.id ?? "") + '" class="panel raised stack"><h3>' +
    escape(p.name || "Add subscription plan") + '</h3><div class="split">' + input("Name", "name", p.name, "required") +
    input("Price", "price", p.price, "required type=number step=any") +
    input("Currency", "currency", p.currency ?? "INR", "required") + input("Billing cycle", "cycle", p.cycle ?? "monthly", "required") + '</div>' +
    '<label class="field">Billing unit<select name="billing_unit">' + option("", "Per plan", p.billing_unit || "") + option("provider_id", "Per Provider ID", p.billing_unit) + '</select></label>' +
    area("Features, one per line", "features", p.features?.join("\n")) +
    area("Subscription terms, one per line", "terms", p.terms?.join("\n"), "maxlength=6000") +
    area("Limits, one per line (name=value)", "limits", Object.entries(p.limits ?? {}).map(([k, v]) => k + "=" + v).join("\n")) +
    '<label class="field">Visibility<select name="active">' + option("true", "Active", String(plan.active)) + option("false", "Inactive", String(plan.active)) + '</select></label>' +
    '<div class="actions">' + button(plan.id ? "Save Plan" : "Add Plan", 'type="submit"') +
    (plan.id ? action("Delete Plan", "delete-plan", plan.id) : "") + '</div></form>';
}

function subscriptionRow(sub, plans) {
  const endDate = sub.current_period_end ? sub.current_period_end.slice(0, 10) : "";
  return '<form data-form="subscription" data-id="' + escape(sub.facility_id) + '" class="panel raised stack">' +
    '<div class="row"><h3>' + escape(sub.facility_name) + '</h3>' +
    '<span class="admin-badge ' + (sub.status === 'active' ? 'admin-badge--ok' : sub.status === 'past_due' || sub.status === 'cancelled' ? 'admin-badge--err' : 'admin-badge--warn') + '">' + escape(sub.status || 'unassigned') + '</span></div>' +
    '<p class="text-small">' + escape(sub.type) + (sub.is_suspended ? ' · Suspended' : sub.booking_enabled ? ' · Service active' : ' · Directory only') + '</p>' +
    '<div class="split"><label class="field">Plan<select name="plan_id">' + option("", "No plan assigned", sub.plan_id || "") +
    plans.map(p => option(p.id, `${p.name} (${p.currency} ${p.price}/${p.cycle})${p.active ? "" : " [Inactive]"}`, sub.plan_id)).join("") +
    '</select></label><label class="field">Status<select name="status">' +
    ["trial", "active", "past_due", "cancelled"].map(s => option(s, s, sub.status || "trial")).join("") +
    '</select></label></div>' +
    '<div class="split">' + input("Period end date", "current_period_end", endDate, "type=date") +
    input("Billing / invoice reference", "billing_reference", sub.billing_reference || "", "maxlength=120") + '</div>' +
    area("Billing notes", "notes", sub.notes || "", "maxlength=500") +
    '<div class="actions">' + button("Save Subscription", 'type="submit"') + '</div></form>';
}

function templateCard(t) {
  const hasSms = ["registration", "approval", "rejection", "correction"].includes(t.key);
  const renderedEmail = renderTemplatePreview(t.body);
  const renderedSms = renderTemplatePreview(t.sms_body || t.body);
  return '<form data-form="template" data-id="' + escape(t.key) + '" class="panel raised stack"><h3>' + escape(t.key) + '</h3>' +
    input("Email subject", "subject", t.subject, "required maxlength=200") +
    area("Email message", "body", t.body, "required maxlength=10000") +
    (hasSms ? area("SMS text (optional; blank uses email message · max 480 chars)", "sms_body", t.sms_body || "", "maxlength=480") : "") +
    '<details><summary>Rendered sample preview</summary><div class="admin-preview-box">' +
    '<strong>Subject: ' + escape(renderTemplatePreview(t.subject)) + '</strong>' +
    '<pre data-preview-email>' + escape(renderedEmail) + '</pre>' +
    (hasSms ? '<p class="text-small"><strong>SMS (' + renderedSms.length + ' chars):</strong></p><pre data-preview-sms>' + escape(renderedSms) + '</pre>' : '') +
    '</div></details>' +
    button("Save Template", 'type="submit"') + '</form>';
}

function nearbyCardPreview(f) {
  const photo = httpsUrl(f.photo_url);
  return '<figure class="admin-nearby-preview"><div class="admin-nearby-preview__card">' +
    '<img alt="" data-nearby-image referrerpolicy="no-referrer" loading="lazy"' + (photo ? ' src="' + escape(photo) + '"' : ' hidden') + '>' +
    '<div class="admin-nearby-preview__text"><strong data-nearby-name>' + escape(f.name || "Facility name") + '</strong>' +
    '<span>Distance from patient location</span><span data-nearby-hours>' + escape(f.hours || "Hours unavailable") + '</span></div>' +
    '</div><figcaption class="text-small">Patient Home preview. Distance is calculated by the app, not entered here.</figcaption></figure>';
}

function updateNearbyPreview(form, updatePhoto = false) {
  const preview = form.querySelector(".admin-nearby-preview");
  preview.querySelector("[data-nearby-name]").textContent = form.elements.name.value.trim() || "Facility name";
  preview.querySelector("[data-nearby-hours]").textContent = form.elements.hours.value.trim() || "Hours unavailable";
  if (updatePhoto) {
    const url = httpsUrl(form.elements.photo_url.value.trim());
    const image = preview.querySelector("[data-nearby-image]");
    if (url) { image.src = url; image.hidden = false; }
    else { image.removeAttribute("src"); image.hidden = true; }
  }
}

function directoryCard(f = {}, allFacilities = [], v2Enabled = true) {
  const state = f.is_suspended ? "Suspended" : f.booking_enabled ? "Appointment service active" : "Directory only";
  const badgeClass = f.is_suspended ? "admin-badge--err" : f.booking_enabled ? "admin-badge--ok" : "";
  const alternatives = f.id && !f.booking_enabled ? allFacilities.filter(row => row.id !== f.id && row.type === f.type) : [];
  return '<form class="panel raised stack" data-form="directory" data-id="' + escape(f.id || "") + '">' +
    '<div class="row"><h3>' + escape(f.name || "Add directory facility") + '</h3>' +
    (f.id ? '<span class="admin-badge ' + badgeClass + '">' + escape(state) + '</span>' : '') + '</div>' +
    (f.id && f.assigned ? '<p class="text-small">Staff assigned</p>' : '') +
    (f.is_suspended && f.suspension_reason ? '<p class="admin-notice-warn">Suspension reason: ' + escape(f.suspension_reason) + '</p>' : '') +
    input("Name", "name", f.name, "required maxlength=120") +
    '<label class="field">Facility type<select name="type">' + option("Clinic", "Clinic", f.type) + option("Hospital", "Hospital", f.type) + '</select></label>' +
    input("Area", "area", f.area, "required maxlength=120") + area("Address", "address", f.address, "required maxlength=500") +
    input("Public phone", "contact", f.contact, "type=tel") + input("Website (HTTPS)", "website", f.website, "type=url") +
    '<h4>Patient Home card</h4>' + input("Operating hours (patient-facing)", "hours", f.hours, 'maxlength=150 placeholder="e.g. Mon–Sat, 9 AM–8 PM"') +
    input("Public photo URL (HTTPS)", "photo_url", f.photo_url, "type=url") +
    '<label class="field">Upload public facility photo<input type="file" data-facility-photo accept="image/png,image/jpeg,image/webp"></label>' +
    '<p class="text-small">PNG, JPG or WebP, up to 5 MB. Use a photo approved for public display.</p>' +
    '<p class="text-small" role="status" data-facility-photo-status></p>' + nearbyCardPreview(f) +
    '<div class="split">' + input("Latitude", "latitude", f.latitude, "type=number step=any min=-90 max=90") +
    input("Longitude", "longitude", f.longitude, "type=number step=any min=-180 max=180") + '</div>' +
    '<div class="actions">' + button("Save Directory Details", 'type="submit"') +
    (f.id && !f.is_suspended ? action(f.booking_enabled ? "Deactivate Appointment Service" : "Activate Appointment Service", f.booking_enabled ? "service_off" : "service_on", f.id) : '') +
    (f.id && v2Enabled ? (f.is_suspended ? action("Restore Facility", "facility_unsuspend", f.id) : action("Suspend Facility", "facility_suspend", f.id)) : '') +
    '</div>' +
    (alternatives.length ? '<details><summary>Merge duplicate listing</summary><label class="field">Keep this listing<select name="canonical"><option value="">Choose original</option>' +
      alternatives.map(row => option(row.id, row.name + " · " + row.area)).join("") + '</select></label>' +
      action("Merge into original", "directory_merge", f.id) + '</details>' : '') + '</form>';
}

function auditSection(rows, v2Enabled) {
  const modules = ["auth", "content", "staff", "onboarding", "directory", "doctors", "patients", "appointments", "opd", "subscriptions", "support", "settings"];
  const filterForm = v2Enabled ? '<form data-form="audit-filters" class="panel raised stack"><div class="admin-toolbar">' +
    input("Search actor, action or target", "search", auditQuery.search, "type=search maxlength=120") +
    '<label class="field">Module<select name="module">' + option("", "All modules", auditQuery.module) +
    modules.map(m => option(m, m, auditQuery.module)).join("") + '</select></label>' +
    button("Filter Logs", 'type="submit"') + '</div></form>' : '';
  const list = rows.length
    ? '<div class="panel raised admin-table-wrap"><table class="admin-table"><thead><tr><th>When</th><th>Actor</th><th>Module</th><th>Action</th><th>Target</th><th>Details</th></tr></thead><tbody>' +
      rows.map(row => {
        const det = row.details && Object.keys(row.details).length ? JSON.stringify(row.details) : "";
        return '<tr><td>' + escape(date(row.at)) + '</td><td>' + escape(row.actor || "admin") + '</td><td>' +
          escape(row.module || "directory") + '</td><td>' + escape(String(row.action || "").replaceAll("_", " ")) +
          '</td><td>' + escape(row.subject || "") + '</td><td>' + escape(det) + '</td></tr>';
      }).join("") + '</tbody></table></div>'
    : panel('<p>No admin activity recorded matching your filter.</p>');
  const pager = v2Enabled ? '<div class="actions">' +
    (auditQuery.offset ? action("Previous", "audit-prev", "") : "") +
    (rows.length === 50 ? action("Next", "audit-next", "") : "") + '</div>' : '';
  return filterForm + list + pager;
}

function supportSection(rows, v2Enabled) {
  const filterForm = v2Enabled ? '<form data-form="support-filters" class="panel raised stack"><div class="admin-toolbar">' +
    input("Search subject, message or email", "search", supportQuery.search, "type=search maxlength=120") +
    '<label class="field">Status<select name="status">' + option("", "All statuses", supportQuery.status) +
    ["Open", "In Progress", "Resolved"].map(s => option(s, s, supportQuery.status)).join("") + '</select></label>' +
    button("Filter Tickets", 'type="submit"') + '</div></form>' : '';
  const cards = rows.length ? rows.map(row => {
    const badgeClass = row.status === "Resolved" ? "admin-badge--ok" : row.status === "In Progress" ? "admin-badge--warn" : "admin-badge--err";
    return '<form data-form="support-ticket" data-id="' + escape(row.id) + '" class="panel raised stack">' +
      '<div class="row"><h3>' + escape(row.subject) + '</h3><span class="admin-badge ' + badgeClass + '">' + escape(row.status) + '</span></div>' +
      '<p class="text-small">' + escape(row.category || "general") + (row.user_email ? ' · ' + escape(row.user_email) : '') + ' · ' + escape(date(row.created_at)) + '</p>' +
      '<p>' + escape(row.message) + '</p>' +
      (v2Enabled
        ? area("Admin response (visible to patient)", "admin_response", row.admin_response || "", "maxlength=1500") +
          '<div class="actions">' +
          '<button type="submit" value="In Progress">Save &amp; Mark In Progress</button>' +
          '<button class="primary" type="submit" value="Resolved">Save &amp; Mark Resolved</button>' +
          (row.status !== "Open" ? '<button type="submit" value="Open">Reopen</button>' : '') + '</div>'
        : (row.status === "Open" ? action("Mark resolved", "support_resolve", row.id) : '')) +
      '</form>';
  }).join("") : panel('<p>No support requests match your filters.</p>');
  const pager = v2Enabled ? '<div class="actions">' +
    (supportQuery.offset ? action("Previous", "support-prev", "") : "") +
    (rows.length === 50 ? action("Next", "support-next", "") : "") + '</div>' : '';
  return filterForm + cards + pager;
}

let directory = [];
let v2Available = true;

async function tryOps(p_action, p_data = {}) {
  try {
    const res = await ops(p_action, p_data);
    v2Available = true;
    return res;
  } catch (failure) {
    if (failure.code === "42501") throw failure;
    v2Available = false;
    return null;
  }
}

async function draw() {
  const result = await admin("dashboard", query);
  const selected = section();
  let body;
  directory = result.directory ?? [];

  if (selected === "directory") {
    const dirData = await tryOps("directory_page", { ...dirQuery, limit: 40 });
    const list = dirData ? dirData.items : directory;
    body = (v2Available ? '<form data-form="dir-filters" class="panel raised stack"><div class="admin-toolbar">' +
        input("Search name, area, address or ID", "search", dirQuery.search, "type=search maxlength=120") +
        '<label class="field">Type<select name="type">' + option("", "All types", dirQuery.type) + option("Clinic", "Clinic", dirQuery.type) + option("Hospital", "Hospital", dirQuery.type) + '</select></label>' +
        '<label class="field">Status<select name="status">' + option("", "All statuses", dirQuery.status) + option("active", "Booking Active", dirQuery.status) + option("directory", "Directory Only", dirQuery.status) + option("suspended", "Suspended", dirQuery.status) + '</select></label>' +
        button("Filter Directory", 'type="submit"') + '</div></form>' : '') +
      '<div class="admin-grid">' + directoryCard({}, directory, v2Available) + list.map(f => directoryCard(f, directory, v2Available)).join("") + '</div>' +
      (v2Available ? '<div class="actions">' + (dirQuery.offset ? action("Previous", "dir-prev", "") : "") + (list.length === 40 ? action("Next", "dir-next", "") : "") + '</div>' : '');
  } else if (selected === "audit") {
    const auditData = await tryOps("audit_list", { ...auditQuery, limit: 50 });
    body = auditSection(auditData ? auditData.items : (result.audit ?? []), v2Available);
  } else if (selected === "support") {
    const supportData = await tryOps("support_list", { ...supportQuery, limit: 50 });
    body = supportSection(supportData ? supportData.items : (result.support ?? []), v2Available);
  } else if (selected === "plans") {
    const subsData = await tryOps("subscriptions_list", {});
    const planForms = '<div class="admin-grid">' + planCard() + result.plans.map(planCard).join("") + '</div>';
    const subsSection = subsData
      ? '<section class="stack"><h2>Facility Subscriptions</h2>' +
        (subsData.items.length ? '<div class="admin-grid">' + subsData.items.map(s => subscriptionRow(s, subsData.plans)).join("") + '</div>' : panel("<p>No onboarding-eligible facilities yet.</p>")) +
        '</section>'
      : '';
    body = planForms + subsSection;
  } else if (selected === "templates") {
    body = panel('<p>Available placeholders: {{contact}}, {{facility}}, {{mode}}, {{link}}, {{verification_link}}, {{portal}}, {{reason}}.</p>') +
      '<div class="admin-grid">' + result.templates.map(templateCard).join("") + '</div>';
  } else {
    body = '<form data-form="filters" class="panel raised stack"><h2>Provider Requests</h2>' +
      input("Search by name, phone or email", "search", query.search, "type=search maxlength=150") +
      '<div class="split"><label class="field">Status<select name="status">' + option("", "All statuses", query.status) +
      stages.map(stage => option(stage, stage, query.status)).join("") +
      '</select></label><label class="field">Mode<select name="mode">' + option("", "All modes", query.mode) +
      option("self", "Self Registration", query.mode) + option("assisted", "Assisted Onboarding", query.mode) +
      '</select></label></div>' + button("Apply Filters", 'type="submit"') + '</form>' +
      (result.requests.length ? result.requests.map(requestCard).join("") : panel("<p>No requests match your filters.</p>")) +
      '<div class="actions">' + (query.offset ? action("Previous", "previous", "") : "") +
      (result.requests.length === 100 ? action("Next", "next", "") : "") + '</div>';
  }
  const basic = !v2Available && ["directory", "audit", "support", "plans"].includes(selected);
  screen.innerHTML = (basic ? '<p class="admin-notice-warn" role="status">Showing the basic view. Some records and controls may be unavailable.</p>' : "") + body;
  signOut.hidden = false;
  showAdminSection(selected);
}

function reviewMarkup(id, r) {
  const profile = r.profile;
  const detail = (title, value) => value ? '<p><strong>' + escape(title) + '</strong> · ' + escape(value) + '</p>' : "";
  const files = [...(profile.photos ?? []), ...(profile.documents ?? [])];
  return panel('<h4>Application details</h4>' +
    detail("Contact phone", r.phone) + '<p>' + (r.phoneVerified ? 'Phone verified by SMS' : 'Phone not verified by SMS. Confirm contact and authority independently before approval.') + '</p>' +
    (Object.keys(profile).length ? Object.entries({
      Type: profile.type, Address: profile.address, Area: profile.area, License: profile.license,
      Specialties: profile.specialties, Hours: profile.hours, "Payout (optional)": profile.payout,
    }).map(([k, v]) => detail(k, v)).join("") : "<p>Profile not yet completed.</p>") +
    (profile.latitude && profile.longitude ? detail("Map pin", profile.latitude + ", " + profile.longitude) : "") +
    (r.plan ? detail("Plan", r.plan.name + " · " + r.plan.currency + " " + r.plan.price + " / " + r.plan.cycle) : "") +
    (profile.doctors?.length ? '<h4>Doctors</h4><ul>' + profile.doctors.map(d => '<li>' + escape(d.name) + ' · ' + escape(d.specialty) + '</li>').join("") + '</ul>' : "") +
    (files.length ? '<h4>Private files</h4><ul>' + files.map(path => '<li><button type="button" data-action="document" data-id="' + escape(id) + '" data-path="' + escape(path) + '">' + escape(path.split("/").at(-1)) + '</button></li>').join("") + '</ul>' : "") +
    '<form data-form="claim-link" data-id="' + escape(id) + '" class="stack"><label class="field">Match an existing directory facility<select name="facility" required>' +
    option("", "Choose facility") + directory.filter(f => !f.booking_enabled).map(f => option(f.id, f.name + " · " + f.area)).join("") +
    '</select></label>' + button("Link Claim", 'type="submit"') + '</form>' +
    '<h4>Stage history</h4><ul>' + r.history.map(h => '<li>' + escape(h.status) + ' · ' + escape(date(h.at)) + '</li>').join("") + '</ul>' +
    '<h4>Message log</h4>' + (r.messages.length ? '<ul>' + r.messages.map(m => '<li>' + escape(m.channel) + ' · ' + escape(m.template) + ' · ' +
      escape(m.sentAt ? "Sent" : m.failedAt ? "Failed" : "Queued") + ' · ' + escape(m.attempts) + ' attempts' +
      (m.lastError ? ' · ' + escape(m.lastError) : "") + '</li>').join("") + '</ul>' : "<p>No messages.</p>") +
    (r.history.at(-1)?.status === "Pending Approval" ? '<form data-form="decision" data-id="' + escape(id) + '" class="stack">' +
      area("Reason (required for corrections or rejection)", "reason", "", "maxlength=3000") +
      (!r.phoneVerified ? '<label><input type="checkbox" name="contact_reviewed" value="yes"> I independently verified the facility contact number and the applicant’s authority to represent this facility.</label>' +
        area("Contact and authority review note (required to approve)", "contact_review_note", "", "maxlength=1000") : "") +
      '<div class="actions">' + button("Approve", 'type="submit" value="approve"') +
      '<button type="submit" value="correction">Request correction</button><button type="submit" value="reject">Reject</button></div></form>' : ""));
}

let busy = false;
async function run(actionFn) {
  if (busy) return;
  busy = true;
  err.textContent = status.textContent = "";
  try { await actionFn(); }
  catch (failure) {
    if (failure.code === "PGRST202") {
      screen.innerHTML = panel('<p class="admin-notice-warn" role="status">This page needs a service that is unavailable on the connected server.</p><a href="./">Back to dashboard</a>');
      signOut.hidden = false;
      showAdminSection(section());
      return;
    }
    err.textContent = failure.message || "Action could not be completed.";
    if (failure.code === "42501") {
      hideAdminNavigation();
      signOut.hidden = true;
      screen.innerHTML = '<p><a href="../admin/">Sign in to Super Admin</a></p>';
    }
  } finally { busy = false; }
}
async function send(id) {
  await edge(client, { action: "deliver", id, session: session() }).catch(() => {});
}

screen.addEventListener("error", event => {
  if (event.target.matches?.("[data-nearby-image]")) event.target.hidden = true;
}, true);

screen.addEventListener("change", event => {
  const form = event.target.closest('form[data-form="directory"]');
  if (!form) return;
  if (event.target.name === "photo_url") updateNearbyPreview(form, true);
  const picker = event.target.closest("[data-facility-photo]");
  const file = picker?.files?.[0];
  if (!file) return;
  const feedback = form.querySelector("[data-facility-photo-status]");
  const save = form.querySelector('button[type="submit"]');
  picker.disabled = true; save.disabled = true;
  feedback.textContent = "Uploading photo…";
  const initialUrl = form.elements.photo_url.value;
  void (async () => {
    try {
      const { url } = await uploadDisplayImage(client, session(), file);
      if (form.elements.photo_url.value !== initialUrl) {
        feedback.textContent = "Photo URL was edited while the upload ran. Your edit was kept.";
        return;
      }
      form.elements.photo_url.value = url;
      updateNearbyPreview(form, true);
      feedback.textContent = "Photo uploaded. Save Directory Details to publish the photo on the facility record.";
    } catch (failure) {
      feedback.textContent = failure.message || "Upload failed.";
    } finally {
      picker.disabled = false; save.disabled = false; picker.value = "";
    }
  })();
});

screen.addEventListener("input", event => {
  const directory = event.target.closest('form[data-form="directory"]');
  if (directory && ["name", "hours"].includes(event.target.name)) updateNearbyPreview(directory);
  const form = event.target.closest('form[data-form="template"]');
  if (!form) return;
  const emailPre = form.querySelector("[data-preview-email]");
  if (emailPre) emailPre.textContent = renderTemplatePreview(form.elements.body?.value);
  const smsPre = form.querySelector("[data-preview-sms]");
  if (smsPre) {
    const txt = renderTemplatePreview(form.elements.sms_body?.value || form.elements.body?.value);
    smsPre.textContent = txt;
  }
});

screen.addEventListener("click", event => {
  const control = event.target.closest("[data-action]");
  if (!control) return;
  void run(async () => {
    const { action: name, id } = control.dataset;
    if (name === "review") {
      const r = await admin("request", { id });
      control.closest("article").querySelector("[data-review]").innerHTML = reviewMarkup(id, r);
      return;
    }
    if (name === "document") {
      const result = await edge(client, { action: "document", id, path: control.dataset.path, session: session() });
      const link = document.createElement("a");
      link.href = result.url; link.textContent = "Download file (expires in 1 minute)";
      control.replaceWith(link); return;
    }
    if (name === "next" || name === "previous") { query.offset += name === "next" ? 100 : -100; await draw(); return; }
    if (name === "dir-next" || name === "dir-prev") { dirQuery.offset = Math.max(0, dirQuery.offset + (name === "dir-next" ? 40 : -40)); await draw(); return; }
    if (name === "support-next" || name === "support-prev") { supportQuery.offset = Math.max(0, supportQuery.offset + (name === "support-next" ? 50 : -50)); await draw(); return; }
    if (name === "audit-next" || name === "audit-prev") { auditQuery.offset = Math.max(0, auditQuery.offset + (name === "audit-next" ? 50 : -50)); await draw(); return; }

    if (name === "facility_suspend") {
      const reason = prompt("Enter suspension reason (hidden from public booking & catalog):");
      if (!reason || reason.trim().length < 3) return;
      await ops("facility_suspend", { facility_id: id, reason: reason.trim() });
      await draw(); status.textContent = "Facility suspended."; return;
    }
    if (name === "facility_unsuspend") {
      await ops("facility_unsuspend", { facility_id: id });
      await draw(); status.textContent = "Facility restored to catalog."; return;
    }

    if (name === "delete-plan" && !confirm("Delete this subscription plan? Existing applications keep their selected plan.")) return;
    let args = ["service_on", "service_off"].includes(name) ? { facility: id } : { id };
    if (name === "directory_merge") {
      const canonical = control.closest("form").elements.canonical.value;
      if (!canonical) throw new Error("Choose the original listing to keep.");
      if (!confirm("Hide this duplicate and redirect visitors to the original facility?")) return;
      args = { facility: id, canonical };
    }
    await admin(name === "delete-plan" ? "plan_delete" : name, args);
    if (["resend", "convert"].includes(name)) await send(id);
    await draw(); status.textContent = "Saved.";
  });
});

screen.addEventListener("submit", event => {
  event.preventDefault();
  const form = event.target, fields = Object.fromEntries(new FormData(form)), id = form.dataset.id;
  void run(async () => {
    if (form.dataset.form === "filters") { query = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "dir-filters") { dirQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "support-filters") { supportQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "audit-filters") { auditQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "subscription") {
      await ops("subscription_save", { facility_id: id, ...fields });
    } else if (form.dataset.form === "support-ticket") {
      const nextStatus = event.submitter?.value || "Resolved";
      await ops("support_update", { id, status: nextStatus, admin_response: fields.admin_response });
    } else if (form.dataset.form === "directory") {
      if (form.querySelector("[data-facility-photo]").disabled) throw new Error("Wait for the facility photo upload to finish.");
      if (fields.photo_url?.trim() && !httpsUrl(fields.photo_url.trim())) throw new Error("Facility photo URL must use HTTPS.");
      await admin("directory_save", { facility: id, ...fields });
    } else if (form.dataset.form === "claim-link") {
      await admin("link_claim", { id, facility: fields.facility });
    } else if (form.dataset.form === "plan") {
      const limits = Object.fromEntries(fields.limits.split("\n").filter(line => line.trim()).map(line => {
        const [key, ...rest] = line.split("="), raw = rest.join("=").trim();
        if (!key.trim() || !raw) throw new Error("Enter limits as name=value, one per line.");
        return [key.trim(), Number.isFinite(Number(raw)) ? Number(raw) : raw];
      }));
      await admin("plan_save", {
        id, active: fields.active === "true", details: {
          name: fields.name.trim(), price: Number(fields.price), currency: fields.currency.trim(), cycle: fields.cycle.trim(),
          features: fields.features.split("\n").map(x => x.trim()).filter(Boolean),
          billing_unit: fields.billing_unit, terms: fields.terms.split("\n").map(x => x.trim()).filter(Boolean), limits,
        },
      });
    } else if (form.dataset.form === "template") {
      await admin("template_save", { key: id, ...fields });
    } else if (form.dataset.form === "note") {
      await admin("note", { id, note: fields.note });
    } else {
      const name = event.submitter?.value;
      if (!["approve", "reject", "correction"].includes(name)) return;
      if (name === "approve" && form.elements.contact_reviewed && (!form.elements.contact_reviewed.checked || (fields.contact_review_note || "").trim().length < 10)) throw new Error("Verify the contact and authority independently and enter a review note before approval.");
      if (name === "approve" && !confirm("Approve and publish this provider to the patient app?")) return;
      await admin(name, { id, reason: fields.reason, contact_reviewed: fields.contact_reviewed === "yes", contact_review_note: (fields.contact_review_note || "").trim() });
      await send(id);
    }
    await draw(); status.textContent = "Saved.";
  });
});

window.addEventListener("hashchange", () => {
  if (session()) void run(async () => {
    await draw();
    document.querySelector("#page-title").focus();
  });
});
signOut.addEventListener("click", () => void run(async () => {
  try {
    await data(client.rpc("banr_admin_session", { p_token: session(), p_action: "signout", p_data: {} }));
  } finally {
    sessionStorage.removeItem("banr-admin-session");
    location.assign("./");
  }
}));
screen.textContent = "Loading…";
void run(async () => {
  client = connection({ auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false } });
  if (!session()) { screen.innerHTML = '<p><a href="../admin/">Sign in to Super Admin</a></p>'; return; }
  await draw();
});
