# Coverage and review results

The dedicated Home media test checks image-only artwork, upload before publication, clearing artwork, facility photo persistence, hours and the distance placeholder. It checks the request contains no calculated patient distance.

The combined release exercises the sign-in page, all three Super Admin HTML entry points and all 15 navigation targets. Run the local suite described in `LOCAL-REVIEW.md` to generate the scenario results, external request log and browser errors in `tests/artifacts/browser-results.json`.

| Area / Stitch mapping | Verified with local fixtures | Remaining limits |
| --- | --- | --- |
| Sign In | Username validation, setup navigation and submission, username API error/success, verified-email error/success, sign-out, entry guards, expired session | Real authentication and authorization unverified |
| Reset / Sign In visual system | Owner-email validation, reset request error/success, same-browser PKCE callback, password mismatch, save, expired-link error | Real email delivery and recovery-service enforcement unverified |
| Dashboard | 6 metrics, all original tool-link destinations, 15-item navigation, analytics-unavailable fallback | Metric correctness against live data unverified |
| Patient App Content / Dashboard frame | All 8 nested groups; text/policy/FAQ/Q&A fields; add, move, remove; reviewer validation; publish and readback; banner format rejection, decode error observed, upload API error/success, draft removal, publish API error/success | Public app/Android rendering, real storage, every file-size/dimension edge case unverified |
| Provider Portal Content / Dashboard frame | Subtitle/notice, publish, API error; existing portal link retained | External provider portal outcome unverified |
| Clinic Staff Access / Dashboard frame | Facility/email controls; grant/revoke success and API errors; assignment rendering | Actual account provisioning and permissions unverified |
| Provider Requests | Search/status/mode filters; pagination; review details; stage/message history; notes; private-file link; claim linking; contact; resend; assisted conversion; approve/correction/reject success/error; approval cancellation, verified phone path, missing authority check, short review note, trimmed audit payload | Real email/SMS delivery, private file download and source-listing destinations unverified |
| Clinics & Hospitals | Filters, pagination, create/edit fields, service on/off, suspend/restore, merge selection validation/cancel/success/error, legacy fallback | Live directory publication and actual duplicate redirection unverified |
| Doctor Management | Filters, pagination, create/edit fields, availability, delete confirm/cancel/success/error, empty/permission state | Backend refusal for doctors with existing OPDs unverified; simulated API failure covered |
| Patient Management | Filters, pagination, active/suspended/blocked badges, restore/suspend/block success/error, reason cancel/blank handling, empty/permission state | Real account restrictions unverified |
| Appointments | Search, facility/status/source/date, pagination, waiting-token cancellation reason/confirm/cancel/error, all sample statuses | Real slot release/queue effects unverified |
| Live OPD & Tokens | Metrics, filters, refresh, 10-second auto-refresh and stop, pause/close success/error, close cancel, loading/empty/permission states | Live realtime traffic and downstream appointment cancellation unverified |
| Plans & Subscriptions | Add/edit all original plan fields, invalid limits, delete confirm/cancel/error, subscription fields/save/error, empty/fallback state | Billing, invoices and payment effects unverified |
| Notification Templates | Email and SMS editors, placeholder expansion, nested sample previews, save/error; non-SMS template rendered | Actual message rendering and delivery unverified |
| Support & Complaints | Filters/pagination; response, in-progress/resolved/reopen; API error; legacy fallback action; empty/permission state | Patient visibility of real responses unverified |
| Platform Settings | Both toggles, notice, numeric defaults, phone, save/error | Live platform effects unverified |
| Admin Activity Logs | Search/module filters, pagination, audit detail rendering, empty/permission and legacy fallback states | Live audit completeness/immutability unverified |

## Visual review

Desktop checked at **1440 × 1000** and mobile at **390 × 844**. All 15 routes passed document-overflow checks. Mobile tables deliberately retain horizontal scrolling inside their table container. Navigation opens/closes without custom JavaScript. Nested banner and provider review panels were inspected. Field backgrounds were checked on every route after removing inherited patient-theme styling.

The reference tokens, font names/weights, spacing, sidebar, pills, cards, tables and semantic colors were inspected on the private Stitch canvas. See `DESIGN.md` for explicit differences: the original dashboard section behavior and shortcuts, extra original fields, native dialogs, and the mobile disclosure layout. No separate mobile reference frame was available, so mobile was compared with the published responsive design rules.

Representative screenshots:

- `tests/artifacts/dashboard-desktop.png`
- `tests/artifacts/doctors-desktop.png`
- `tests/artifacts/patient-expanded-desktop.png`
- `tests/artifacts/provider-review-desktop.png`
- `tests/artifacts/sign-in-mobile.png`
- `tests/artifacts/patients-mobile.png`
- `tests/artifacts/provider-review-mobile.png`

The complete control inventory is in `CONTROL-INVENTORY.md` and the raw DOM metadata in `tests/artifacts/control-inventory.json`. The fixture server and browser checks are reproducible using `LOCAL-REVIEW.md`.

The tests use local fixtures. They make no live database changes, deliver no messages and do not log in to real accounts.
