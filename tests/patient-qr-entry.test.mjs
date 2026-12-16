import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { Script, createContext } from "node:vm";

const appUrl = new URL("../app.js", import.meta.url);
// Run the real entry point and event handlers with local-only dependency/DOM stubs.
const appSource = readFileSync(appUrl, "utf8")
  .replace(/^import .+;\r?\n/gm, "")
  .replaceAll("import.meta.url", JSON.stringify(appUrl.href));

const catalog = [
  {
    id: "clinic-a", name: "Alpha Clinic", type: "Clinic", area: "Mumbai",
    address: "Alpha Road, Mumbai", hours: "9 AM–6 PM",
    doctors: [
      { id: "doctor-a1", name: "Dr First", specialty: "General", fee: 300 },
      { id: "doctor-a2", name: "Dr Second", specialty: "Dentist", fee: 500 },
    ],
  },
  {
    id: "hospital-b", name: "Beta Hospital", type: "Hospital", area: "Mumbai",
    address: "Beta Road, Mumbai", hours: "9 AM–6 PM",
    doctors: [{ id: "doctor-b1", name: "Dr Elsewhere", specialty: "General", fee: 400 }],
  },
];

function deferred() {
  let resolve;
  const promise = new Promise(done => { resolve = done; });
  return { promise, resolve };
}

function createApp({ search = "", getCatalog = async () => catalog, user = null, appointments = [] } = {}) {
  const listeners = new Map();
  const elements = new Map();
  const storage = new Map();
  const calls = { catalog: 0, sessions: [], facilitySessions: [] };
  const leaf = {
    children: [{ offsetLeft: 0 }], scrollLeft: 0, clientWidth: 1,
    focus() {}, setAttribute() {}, addEventListener() {}, scrollTo() {}, scrollIntoView() {},
  };
  const element = id => {
    if (!elements.has(id)) elements.set(id, {
      ...leaf, innerHTML: "", querySelector: () => leaf, querySelectorAll: () => [],
    });
    return elements.get(id);
  };
  const backend = {
    async facilities() { return structuredClone(await getCatalog(++calls.catalog)); },
    async currentUser() { return user; },
    async profile() { return { name: "Test Patient", age: 30, sex: "Prefer not to say" }; },
    async appointments() { return appointments; },
    authChanges() {},
    async facilitySessions(ids) { calls.facilitySessions.push([...ids]); return []; },
    async sessions(id) { calls.sessions.push(id); return []; },
  };
  const context = createContext({
    URL, URLSearchParams, Intl, Date, console,
    location: { search, origin: "https://banr.example" },
    document: {
      getElementById: element,
      addEventListener: (type, callback) => listeners.set(type, callback),
    },
    localStorage: { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value) },
    setInterval() {}, scrollTo() {}, matchMedia: () => ({ matches: true }),
    backend, live: true,
    currentLocality() {}, searchLocations() {},
    supportEmail: "", refundTerms: [], promotions: [], expertAnswers: [], helpFAQs: [], privacySections: [],
  });
  const ready = new Script(appSource, { filename: "app.js" }).runInContext(context);
  return {
    ready, calls,
    get html() { return element("screen").innerHTML; },
    state() {
      return JSON.parse(new Script("JSON.stringify({page,selected,previous,activeBookingId:activeBooking?.id})").runInContext(context));
    },
    async click(action) {
      await listeners.get("click")({ target: { closest: () => ({ dataset: { action } }) } });
    },
  };
}

test("Facility QR waits for the catalog and opens that facility's doctors", async () => {
  const load = deferred();
  const app = createApp({ search: "?listing=clinic-a", getCatalog: () => load.promise });
  assert.match(app.html, /Loading BANR/);
  assert.deepEqual(app.state().selected, {});
  load.resolve(catalog);
  await app.ready;
  assert.equal(app.state().page, "facility");
  assert.equal(app.state().selected.facility, "clinic-a");
  assert.match(app.html, /Doctors at Alpha Clinic/);
  assert.match(app.html, /Dr First/);
  assert.match(app.html, /Dr Second/);
  assert.deepEqual(app.calls.facilitySessions, [["doctor-a1", "doctor-a2"]]);
  assert.deepEqual(app.calls.sessions, []);
});

test("Doctor QR opens the matching doctor's booking flow and retains normal Back navigation", async () => {
  const app = createApp({ search: "?listing=clinic-a&doctor=doctor-a2" });
  await app.ready;
  assert.equal(app.state().page, "schedule");
  assert.equal(app.state().selected.doctor, 1);
  assert.deepEqual(app.calls.sessions, ["doctor-a2"]);
  assert.match(app.html, /Book Appointment/);
  assert.match(app.html, /Dr Second/);
  await app.click("back");
  assert.equal(app.state().page, "facility");
  await app.click("back");
  assert.equal(app.state().page, "home");
  await app.click("facility:hospital-b");
  assert.equal(app.state().selected.facility, "hospital-b");
  await app.click("nav:home");
  await app.click("retry-catalog");
  assert.equal(app.state().page, "home", "a handled QR must not reopen on later catalog refreshes");
});

for (const [label, doctorId] of [["deleted doctor", "deleted-doctor"], ["another facility's doctor", "doctor-b1"]]) {
  test(`Doctor QR with ${label} falls back to its own facility`, async () => {
    const app = createApp({ search: `?listing=clinic-a&doctor=${doctorId}` });
    await app.ready;
    assert.equal(app.state().page, "facility");
    assert.equal(app.state().selected.facility, "clinic-a");
    assert.equal(app.state().selected.doctor, undefined);
    assert.deepEqual(app.calls.sessions, []);
    assert.doesNotMatch(app.html, /Dr Elsewhere/);
  });
}

test("Unknown facility and unscoped doctor links safely remain on Home", async () => {
  for (const search of ["?listing=deleted-facility&doctor=doctor-a1", "?doctor=doctor-a1", ""]) {
    const app = createApp({ search });
    await app.ready;
    assert.equal(app.state().page, "home");
    assert.deepEqual(app.state().selected, {});
    assert.deepEqual(app.calls.sessions, []);
  }
});

test("Legacy facility QR keeps walk-in tracking priority even if listing parameters are also present", async () => {
  const app = createApp({ search: "?facility=clinic-a&listing=hospital-b&doctor=doctor-b1" });
  await app.ready;
  assert.equal(app.state().page, "walkin");
  assert.match(app.html, /Walk-in Tracking/);
  assert.match(app.html, /Alpha Clinic/);
  assert.deepEqual(app.calls.sessions, []);
});

test("Legacy facility QR still opens the signed-in patient's matching active token", async () => {
  const app = createApp({
    search: "?facility=clinic-a",
    user: { id: "patient-1", email: "patient@example.test", phone: "+919000000017" },
    appointments: [{
      id: "booking-1", facility: "clinic-a", facility_name: "Alpha Clinic", doctor: "Dr First",
      source: "walkin", status: "waiting", opd_status: "open", session_name: "Morning",
      starts_at: new Date(Date.now() - 60_000).toISOString(),
      ends_at: new Date(Date.now() + 3_600_000).toISOString(),
      current_started_at: new Date().toISOString(), current_token: 1, token: 3,
      patients_ahead: 1, consultation_minutes: 3,
    }],
  });
  await app.ready;
  assert.equal(app.state().page, "token");
  assert.equal(app.state().activeBookingId, "booking-1");
  assert.match(app.html, /My Token/);
  assert.match(app.html, /#03/);
  assert.deepEqual(app.calls.sessions, []);
});

test("Catalog failures preserve the Doctor QR until a successful Retry", async () => {
  const app = createApp({
    search: "?listing=clinic-a&doctor=doctor-a2",
    getCatalog: async attempt => {
      if (attempt < 3) throw new Error("Temporary catalog outage");
      return catalog;
    },
  });
  await app.ready;
  assert.equal(app.state().page, "home");
  assert.match(app.html, /Could not load clinics and hospitals/);
  await app.click("retry-catalog");
  assert.equal(app.state().page, "home");
  await app.click("retry-catalog");
  assert.equal(app.state().page, "schedule");
  assert.equal(app.state().selected.facility, "clinic-a");
  assert.deepEqual(app.calls.sessions, ["doctor-a2"]);
});

test("A delayed catalog Retry does not override navigation to another screen", async () => {
  const reload = deferred();
  const app = createApp({
    search: "?listing=clinic-a",
    getCatalog: attempt => {
      if (attempt === 1) throw new Error("Temporary catalog outage");
      return reload.promise;
    },
  });
  await app.ready;
  const retry = app.click("retry-catalog");
  await app.click("nav:account");
  reload.resolve(catalog);
  await retry;
  assert.equal(app.state().page, "account");
  assert.deepEqual(app.state().selected, {});
  assert.deepEqual(app.calls.sessions, []);
});
