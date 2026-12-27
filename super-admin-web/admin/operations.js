import { currentSection, showAdminSection, hideAdminNavigation } from "./admin-layout.js";
import { connection, screen, err, status, escape, input, button, option, data } from "../onboarding/common.js";

let client;
const session = () => sessionStorage.getItem("banr-admin-session");
const ops = (p_action, p_data = {}) => data(client.rpc("banr_admin_ops", { p_token: session(), p_action, p_data }));
const section = () => currentSection(["doctors", "patients", "appointments", "opd", "settings"], "doctors");
const signOut = document.querySelector("#sign-out");
const panel = body => '<section class="panel raised stack">' + body + '</section>';
const date = value => value ? new Date(value).toLocaleString() : "—";

let docQuery = { facility_id: "", status: "", search: "", offset: 0 };
let patQuery = { status: "", search: "", offset: 0 };
let apptQuery = { facility_id: "", status: "", source: "", day: "", search: "", offset: 0 };
let opdQuery = { facility_id: "", status: "" };
let autoRefreshId = null;

function clearAutoRefresh() {
  if (autoRefreshId) {
    clearInterval(autoRefreshId);
    autoRefreshId = null;
  }
}

function renderDoctors(res) {
  const facilities = res.facilities ?? [];
  const items = res.items ?? [];
  const filterForm = '<form data-form="doc-filters" class="panel raised stack"><div class="admin-toolbar">' +
    input("Search doctor, specialty or facility", "search", docQuery.search, "type=search maxlength=120") +
    '<label class="field">Facility<select name="facility_id">' + option("", "All facilities", docQuery.facility_id) +
    facilities.map(f => option(f.id, f.name, docQuery.facility_id)).join("") + '</select></label>' +
    '<label class="field">Booking Status<select name="status">' + option("", "All", docQuery.status) +
    option("available", "Available", docQuery.status) + option("paused", "Paused", docQuery.status) + '</select></label>' +
    button("Filter Doctors", 'type="submit"') + '</div></form>';

  const addCard = '<form data-form="doctor" data-id="" class="panel raised stack"><h3>Add Doctor</h3>' +
    '<label class="field">Clinic or Hospital<select name="facility_id" required>' + option("", "Choose facility") +
    facilities.map(f => option(f.id, f.name + " (" + f.type + ")", docQuery.facility_id)).join("") + '</select></label>' +
    input("Doctor name", "name", "", "required maxlength=120") +
    input("Specialty", "specialty", "", "required maxlength=120") +
    '<div class="split">' + input("Consultation fee (INR)", "fee", "500", "required type=number min=0 max=100000") +
    input("Minutes per patient", "consultation_minutes", "10", "required type=number min=1 max=180") + '</div>' +
    '<label class="field">Booking Availability<select name="available_for_booking">' +
    option("true", "Available for booking", "true") + option("false", "Paused", "true") + '</select></label>' +
    button("Add Doctor", 'type="submit"') + '</form>';

  const cards = items.map(d => '<form data-form="doctor" data-id="' + escape(d.id) + '" data-facility="' + escape(d.facility_id) + '" class="panel raised stack">' +
    '<div class="row"><h3>' + escape(d.name) + '</h3>' +
    '<span class="admin-badge ' + (d.available_for_booking ? 'admin-badge--ok' : 'admin-badge--warn') + '">' + (d.available_for_booking ? 'Available' : 'Paused') + '</span></div>' +
    '<p class="text-small">' + escape(d.facility_name) + ' (' + escape(d.facility_type) + ') · ' + escape(d.upcoming_sessions) + ' upcoming OPDs</p>' +
    '<input type="hidden" name="facility_id" value="' + escape(d.facility_id) + '">' +
    input("Doctor name", "name", d.name, "required maxlength=120") +
    input("Specialty", "specialty", d.specialty, "required maxlength=120") +
    '<div class="split">' + input("Fee (INR)", "fee", d.fee, "required type=number min=0 max=100000") +
    input("Minutes", "consultation_minutes", d.consultation_minutes, "required type=number min=1 max=180") + '</div>' +
    '<label class="field">Booking Availability<select name="available_for_booking">' +
    option("true", "Available for booking", String(d.available_for_booking)) +
    option("false", "Paused", String(d.available_for_booking)) + '</select></label>' +
    '<div class="actions">' + button("Save Doctor", 'type="submit"') +
    '<button type="button" data-action="doctor_delete" data-id="' + escape(d.id) + '">Delete Doctor</button></div></form>').join("");

  const pager = '<div class="actions">' +
    (docQuery.offset ? '<button type="button" data-page="doc-prev">Previous</button>' : '') +
    (items.length === 50 ? '<button type="button" data-page="doc-next">Next</button>' : '') + '</div>';

  return filterForm + '<div class="admin-grid">' + addCard + cards + '</div>' +
    (!items.length ? panel('<p>No doctors match your filters.</p>') : '') + pager;
}

function renderPatients(res) {
  const items = res.items ?? [];
  const filterForm = '<form data-form="pat-filters" class="panel raised stack"><div class="admin-toolbar">' +
    input("Search name, email or mobile", "search", patQuery.search, "type=search maxlength=120") +
    '<label class="field">Account Status<select name="status">' + option("", "All statuses", patQuery.status) +
    ["active", "suspended", "blocked"].map(s => option(s, s, patQuery.status)).join("") + '</select></label>' +
    button("Filter Patients", 'type="submit"') + '</div></form>';

  const table = items.length ? '<div class="panel raised admin-table-wrap"><table class="admin-table"><thead><tr>' +
    '<th>Patient</th><th>Contact</th><th>Bookings</th><th>Account Status</th><th>Actions</th></tr></thead><tbody>' +
    items.map(p => {
      const badgeClass = p.account_status === "active" ? "admin-badge--ok" : p.account_status === "suspended" ? "admin-badge--warn" : "admin-badge--err";
      return '<tr><td><strong>' + escape(p.name) + '</strong><br><span class="text-small">' + escape(p.age) + ' yrs · ' + escape(p.sex) + '</span></td>' +
        '<td>' + escape(p.email || "—") + ' ' + (p.email_verified ? '<span class="admin-badge admin-badge--ok">Verified</span>' : '<span class="admin-badge admin-badge--warn">Unverified</span>') +
        (p.mobile ? '<br><span class="text-small">' + escape(p.mobile) + '</span>' : '') + '</td>' +
        '<td>' + escape(p.total_bookings) + ' total<br><span class="text-small">' + escape(p.active_bookings) + ' active</span></td>' +
        '<td><span class="admin-badge ' + badgeClass + '">' + escape(p.account_status) + '</span>' +
        (p.status_reason ? '<br><span class="text-small">' + escape(p.status_reason) + '</span>' : '') + '</td>' +
        '<td><div class="actions">' +
        (p.account_status !== "active" ? '<button type="button" class="primary" data-action="patient_active" data-id="' + escape(p.user_id) + '">Restore Active</button>' : '') +
        (p.account_status !== "suspended" ? '<button type="button" data-action="patient_suspend" data-id="' + escape(p.user_id) + '">Suspend</button>' : '') +
        (p.account_status !== "blocked" ? '<button type="button" data-action="patient_block" data-id="' + escape(p.user_id) + '">Block</button>' : '') +
        '</div></td></tr>';
    }).join("") + '</tbody></table></div>' : panel('<p>No patient profiles match your filters.</p>');

  const pager = '<div class="actions">' +
    (patQuery.offset ? '<button type="button" data-page="pat-prev">Previous</button>' : '') +
    (items.length === 50 ? '<button type="button" data-page="pat-next">Next</button>' : '') + '</div>';
  return filterForm + table + pager;
}

function renderAppointments(res) {
  const facilities = res.facilities ?? [];
  const items = res.items ?? [];
  const filterForm = '<form data-form="appt-filters" class="panel raised stack"><div class="admin-toolbar">' +
    input("Search #token, patient, phone, doctor", "search", apptQuery.search, "type=search maxlength=120") +
    '<label class="field">Facility<select name="facility_id">' + option("", "All facilities", apptQuery.facility_id) +
    facilities.map(f => option(f.id, f.name, apptQuery.facility_id)).join("") + '</select></label>' +
    '<label class="field">Status<select name="status">' + option("", "All statuses", apptQuery.status) +
    ["waiting", "serving", "completed", "no_show", "cancelled"].map(s => option(s, s, apptQuery.status)).join("") + '</select></label>' +
    '<label class="field">Source<select name="source">' + option("", "All sources", apptQuery.source) +
    option("online", "Online", apptQuery.source) + option("walkin", "Walk-in", apptQuery.source) + '</select></label>' +
    input("IST Date", "day", apptQuery.day, "type=date") +
    button("Filter Appointments", 'type="submit"') + '</div></form>';

  const table = items.length ? '<div class="panel raised admin-table-wrap"><table class="admin-table"><thead><tr>' +
    '<th>Token</th><th>Patient</th><th>Facility &amp; Doctor</th><th>Session</th><th>Source</th><th>Status</th><th>Action</th></tr></thead><tbody>' +
    items.map(a => {
      const badgeClass = a.status === "completed" ? "admin-badge--ok" : a.status === "serving" || a.status === "waiting" ? "admin-badge--warn" : "admin-badge--err";
      return '<tr><td><strong>#' + escape(a.token) + '</strong></td>' +
        '<td>' + escape(a.patient_name) + '<br><span class="text-small">' + escape(a.contact || "—") + '</span></td>' +
        '<td>' + escape(a.facility_name) + '<br><span class="text-small">' + escape(a.doctor_name) + '</span></td>' +
        '<td>' + escape(a.session_name) + '<br><span class="text-small">' + escape(date(a.starts_at)) + '</span></td>' +
        '<td>' + escape(a.source) + '</td>' +
        '<td><span class="admin-badge ' + badgeClass + '">' + escape(a.status) + '</span></td>' +
        '<td>' + (a.status === "waiting" ? '<button type="button" data-action="appt_cancel" data-id="' + escape(a.id) + '">Cancel</button>' : '—') + '</td></tr>';
    }).join("") + '</tbody></table></div>' : panel('<p>No appointments match your filters.</p>');

  const pager = '<div class="actions">' +
    (apptQuery.offset ? '<button type="button" data-page="appt-prev">Previous</button>' : '') +
    (items.length === 50 ? '<button type="button" data-page="appt-next">Next</button>' : '') + '</div>';
  return filterForm + table + pager;
}

function renderOpdMonitor(res, facilities) {
  const items = res.items ?? [];
  const openCount = items.filter(s => s.status === "open").length;
  const pausedCount = items.filter(s => s.status === "paused").length;
  const lateCount = items.filter(s => s.status === "late").length;
  const waitingTotal = items.reduce((sum, s) => sum + Number(s.waiting_count || 0), 0);

  const summary = '<div class="admin-summary-grid">' +
    `<div class="panel raised admin-metric"><span>Open OPDs</span><strong>${openCount}</strong></div>` +
    `<div class="panel raised admin-metric"><span>Paused / Late</span><strong>${pausedCount} / ${lateCount}</strong></div>` +
    `<div class="panel raised admin-metric"><span>Waiting Patients</span><strong>${waitingTotal}</strong></div>` +
    '</div>';

  const toolbar = '<form data-form="opd-filters" class="panel raised stack"><div class="admin-toolbar">' +
    '<label class="field">Facility<select name="facility_id">' + option("", "All facilities", opdQuery.facility_id) +
    facilities.map(f => option(f.id, f.name, opdQuery.facility_id)).join("") + '</select></label>' +
    '<label class="field">Session Status<select name="status">' + option("", "All statuses", opdQuery.status) +
    ["scheduled", "late", "open", "paused", "closed"].map(s => option(s, s, opdQuery.status)).join("") + '</select></label>' +
    button("Apply", 'type="submit"') +
    '<button type="button" data-action="opd_refresh">Refresh Now</button>' +
    '<label class="admin-toggle-row"><input type="checkbox" data-auto-refresh' + (autoRefreshId ? " checked" : "") + '> Auto-refresh (10s)</label>' +
    '</div></form>';

  const table = items.length ? '<div class="panel raised admin-table-wrap"><table class="admin-table"><thead><tr>' +
    '<th>Facility &amp; Doctor</th><th>Session Window</th><th>Status</th><th>Current Token</th><th>Waiting</th><th>Booked / Cap</th><th>Admin Controls</th></tr></thead><tbody>' +
    items.map(s => {
      const badgeClass = s.status === "open" ? "admin-badge--ok" : (s.status === "paused" || s.status === "late") ? "admin-badge--warn" : "";
      return '<tr><td><strong>' + escape(s.facility_name) + '</strong> (' + escape(s.facility_type) + ')<br>' +
        '<span class="text-small">' + escape(s.doctor_name) + ' · ' + escape(s.specialty) + '</span></td>' +
        '<td>' + escape(s.session_name) + '<br><span class="text-small">' + escape(date(s.starts_at)) + '</span>' +
        (s.revised_start_at ? '<br><span class="text-small">Revised: ' + escape(date(s.revised_start_at)) + '</span>' : '') + '</td>' +
        '<td><span class="admin-badge ' + badgeClass + '">' + escape(s.status) + '</span></td>' +
        '<td><strong>' + (s.current_token ? '#' + escape(s.current_token) : '—') + '</strong></td>' +
        '<td>' + escape(s.waiting_count) + '</td>' +
        '<td>' + escape(s.booked_count) + ' / ' + escape(s.capacity) + '</td>' +
        '<td><div class="actions">' +
        (s.status === "open" ? '<button type="button" data-action="opd_pause" data-id="' + escape(s.id) + '">Pause OPD</button>' : '') +
        (s.status !== "closed" ? '<button type="button" data-action="opd_close" data-id="' + escape(s.id) + '">Close OPD</button>' : 'Closed') +
        '</div></td></tr>';
    }).join("") + '</tbody></table></div>' : panel('<p>No active or recent OPD sessions match your filters.</p>');

  return summary + toolbar + table;
}

function renderSettings(cfg) {
  return '<form data-form="settings" class="panel raised stack"><h2>Global Platform Settings</h2>' +
    '<label class="admin-toggle-row"><input type="checkbox" name="pause_new_bookings"' + (cfg.pause_new_bookings ? ' checked' : '') + '> Pause new patient bookings platform-wide</label>' +
    '<label class="admin-toggle-row"><input type="checkbox" name="pause_provider_onboarding"' + (cfg.pause_provider_onboarding ? ' checked' : '') + '> Pause new provider onboarding submissions</label>' +
    input("Platform maintenance banner notice", "maintenance_notice", cfg.maintenance_notice || "", "maxlength=280") +
    '<div class="split">' + input("Default advance booking days (0-90)", "default_advance_days", cfg.default_advance_days ?? 7, "required type=number min=0 max=90") +
    input("Default consultation minutes (1-180)", "default_consultation_minutes", cfg.default_consultation_minutes ?? 10, "required type=number min=1 max=180") + '</div>' +
    input("Platform support phone", "support_phone", cfg.support_phone || "", "type=tel maxlength=24") +
    button("Save Platform Settings", 'type="submit"') + '</form>';
}

async function draw() {
  const selected = section();
  if (selected !== "opd") clearAutoRefresh();
  let html;
  if (selected === "doctors") {
    html = renderDoctors(await ops("doctors_list", { ...docQuery, limit: 50 }));
  } else if (selected === "patients") {
    html = renderPatients(await ops("patients_list", { ...patQuery, limit: 50 }));
  } else if (selected === "appointments") {
    html = renderAppointments(await ops("appointments_list", { ...apptQuery, limit: 50 }));
  } else if (selected === "opd") {
    const [opdRes, docsRes] = await Promise.all([ops("opd_monitor", { ...opdQuery, limit: 100 }), ops("doctors_list", { limit: 10 })]);
    html = renderOpdMonitor(opdRes, docsRes.facilities ?? []);
  } else {
    html = renderSettings(await ops("platform_settings_get", {}));
  }
  screen.innerHTML = html;
  signOut.hidden = false;
  showAdminSection(selected);
}

let busy = false;
async function run(actionFn) {
  if (busy) return;
  busy = true;
  err.textContent = status.textContent = "";
  try { await actionFn(); }
  catch (failure) {
    if (failure.code === "PGRST202") {
      clearAutoRefresh();
      const selected = section();
      const hint = selected === "opd" ? ' Clinic staff can use Live OPD in the <a href="../provider/">Provider portal</a>.' : "";
      screen.innerHTML = panel('<p class="admin-notice-warn" role="status">This management page is unavailable on the connected server.' + hint + '</p><a href="./">Back to dashboard</a>');
      signOut.hidden = false;
      showAdminSection(selected);
      return;
    }
    err.textContent = failure.message || "Operation could not be completed.";
    if (failure.code === "42501") {
      clearAutoRefresh();
      hideAdminNavigation();
      signOut.hidden = true;
      screen.innerHTML = '<p><a href="../admin/">Sign in to Super Admin</a></p>';
    }
  } finally { busy = false; }
}

screen.addEventListener("change", event => {
  const auto = event.target.closest("[data-auto-refresh]");
  if (!auto) return;
  clearAutoRefresh();
  if (auto.checked) {
    autoRefreshId = setInterval(() => {
      if (!busy && section() === "opd" && session()) void run(draw);
    }, 10000);
  }
});

screen.addEventListener("click", event => {
  const pager = event.target.closest("[data-page]");
  if (pager) {
    const kind = pager.dataset.page;
    if (kind === "doc-next") docQuery.offset += 50;
    else if (kind === "doc-prev") docQuery.offset = Math.max(0, docQuery.offset - 50);
    else if (kind === "pat-next") patQuery.offset += 50;
    else if (kind === "pat-prev") patQuery.offset = Math.max(0, patQuery.offset - 50);
    else if (kind === "appt-next") apptQuery.offset += 50;
    else if (kind === "appt-prev") apptQuery.offset = Math.max(0, apptQuery.offset - 50);
    void run(draw);
    return;
  }

  const control = event.target.closest("[data-action]");
  if (!control) return;
  const { action, id } = control.dataset;
  void run(async () => {
    if (action === "opd_refresh") { await draw(); status.textContent = "Live queues refreshed."; return; }
    if (action === "doctor_delete") {
      if (!confirm("Delete this doctor? Doctors with existing OPD sessions cannot be deleted.")) return;
      await ops("doctor_delete", { id });
      await draw(); status.textContent = "Doctor deleted."; return;
    }
    if (action === "patient_active") {
      await ops("patient_status", { user_id: id, account_status: "active" });
      await draw(); status.textContent = "Patient account restored."; return;
    }
    if (action === "patient_suspend" || action === "patient_block") {
      const accountStatus = action === "patient_suspend" ? "suspended" : "blocked";
      const reason = prompt(`Enter reason to set patient status to ${accountStatus}:`);
      if (!reason || !reason.trim()) return;
      await ops("patient_status", { user_id: id, account_status: accountStatus, reason: reason.trim() });
      await draw(); status.textContent = `Patient account ${accountStatus}.`; return;
    }
    if (action === "appt_cancel") {
      const reason = prompt("Reason for cancelling this appointment (optional):") ?? "";
      if (!confirm("Cancel this waiting appointment and release its slot?")) return;
      await ops("appointment_cancel", { id, reason: reason.trim() });
      await draw(); status.textContent = "Appointment cancelled."; return;
    }
    if (action === "opd_pause" || action === "opd_close") {
      const nextStatus = action === "opd_pause" ? "paused" : "closed";
      if (nextStatus === "closed" && !confirm("Closing this OPD will cancel any remaining waiting/serving appointments. Continue?")) return;
      const reason = prompt(`Optional reason to mark OPD ${nextStatus}:`) ?? "";
      await ops("opd_set_status", { session_id: id, status: nextStatus, reason: reason.trim() });
      await draw(); status.textContent = `OPD session marked ${nextStatus}.`;
    }
  });
});

screen.addEventListener("submit", event => {
  event.preventDefault();
  const form = event.target;
  const fields = Object.fromEntries(new FormData(form));
  void run(async () => {
    if (form.dataset.form === "doc-filters") { docQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "pat-filters") { patQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "appt-filters") { apptQuery = { ...fields, offset: 0 }; await draw(); return; }
    if (form.dataset.form === "opd-filters") { opdQuery = { ...fields }; await draw(); return; }
    if (form.dataset.form === "doctor") {
      await ops("doctor_save", {
        id: form.dataset.id || null,
        facility_id: fields.facility_id,
        name: fields.name,
        specialty: fields.specialty,
        fee: Number(fields.fee),
        consultation_minutes: Number(fields.consultation_minutes),
        available_for_booking: fields.available_for_booking === "true",
      });
      await draw(); status.textContent = "Doctor saved."; return;
    }
    if (form.dataset.form === "settings") {
      await ops("platform_settings_save", {
        pause_new_bookings: form.elements.pause_new_bookings.checked,
        pause_provider_onboarding: form.elements.pause_provider_onboarding.checked,
        maintenance_notice: fields.maintenance_notice,
        default_advance_days: Number(fields.default_advance_days),
        default_consultation_minutes: Number(fields.default_consultation_minutes),
        support_phone: fields.support_phone,
      });
      await draw(); status.textContent = "Platform settings saved.";
    }
  });
});

window.addEventListener("hashchange", () => {
  if (session()) void run(async () => {
    await draw();
    document.querySelector("#page-title").focus();
  });
});

signOut.addEventListener("click", () => void run(async () => {
  clearAutoRefresh();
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
