export const pages = [
  ["dashboard", "./", "Dashboard & Analytics"],
  ["patient", "./#patient", "Patient App Content"],
  ["provider", "./#provider", "Provider Portal Content"],
  ["staff", "./#staff", "Clinic Staff Access"],
  ["requests", "onboarding.html#requests", "Provider Requests"],
  ["directory", "onboarding.html#directory", "Clinics & Hospitals"],
  ["doctors", "operations.html#doctors", "Doctor Management"],
  ["patients", "operations.html#patients", "Patient Management"],
  ["appointments", "operations.html#appointments", "Appointments"],
  ["opd", "operations.html#opd", "Live OPD & Tokens"],
  ["plans", "onboarding.html#plans", "Plans & Subscriptions"],
  ["templates", "onboarding.html#templates", "Notification Templates"],
  ["support", "onboarding.html#support", "Support & Complaints"],
  ["settings", "operations.html#settings", "Platform Settings"],
  ["audit", "onboarding.html#audit", "Admin Activity Logs"],
];

const layout = typeof document !== "undefined" ? document.querySelector(".admin-shell") : null;
const sidebar = typeof document !== "undefined" ? document.querySelector(".admin-nav") : null;
const heading = typeof document !== "undefined" ? document.querySelector("#page-title") : null;

export function currentSection(allowed, fallback) {
  const section = location.hash.slice(1);
  return allowed.includes(section) ? section : fallback;
}

export function showAdminSection(section) {
  if (!layout || !sidebar || !heading) return;
  layout.dataset.ready = "";
  const match = pages.find(page => page[0] === section);
  heading.textContent = match ? match[2] : "BANR Super Admin";
  sidebar.innerHTML = '<nav aria-label="Super Admin features">' + pages.map(([key, href, name]) =>
    '<a href="' + href + '"' + (key === section ? ' aria-current="page"' : '') + '>' + name + '</a>'
  ).join("") + '</nav>';
}

export function hideAdminNavigation() {
  if (!layout || !sidebar || !heading) return;
  delete layout.dataset.ready;
  sidebar.replaceChildren();
  heading.textContent = "BANR Super Admin";
}
