# BANR Super Admin — Terracotta & Stone

Reference: owner's private [BANR Admin Visual Redesign](https://stitch.google.com/projects/13457771470315169219), inspected read-only on 18 December 2026 (India time), including its design-system card and all 13 frame bodies. No generation, sharing, export, service connection, or changes were made to the design.

## Implementation boundary

The approved visual layer comes from baseline `1eb6dc5`. This version combines it with integration release `ef22ae1`. The shared stylesheet, local fonts and three entry pages preserve the existing sidebar anchors and mobile navigation disclosure. The latest email and contact review requirements, form hooks, authorization and API contracts are retained. The December 19 Home media files preserve the 15:4 Home artwork preview, facility photo upload and patient card preview. Service availability notices and the conditional contact review remain in place.

## Approved tokens

| Role | Value |
| --- | --- |
| Canvas | `#FBF9F7` |
| Primary / hover | `#781F00` / `#9A3412` |
| Secondary / keyboard focus | `#1D4ED8` |
| Tertiary | `#004172` |
| Panels | `#FFFFFF` |
| Sidebar / nested panels | `#F5F3F1` |
| Table headers / inset surfaces | `#EFEDEC` |
| Main text / secondary text | `#1B1C1B` / `#57423C` |
| Hairline borders | `#DEC0B7` |
| Success | `#D8F3E5` / `#09422E` |
| Warning | `#FFF0D6` / `#5C3600` |
| Error | `#FFDAD6` / `#93000A` |

Space Grotesk headings (28/34 desktop, 22/28 mobile; card headings 20/26), Instrument Sans controls/body (14/21 and 13/19), Space Mono audit/identifier text. Fonts and OFL licenses are local. No external font request or dependency was added.

Desktop: 256px sidebar, 32px main padding, 24–32px section rhythm, three metric columns, two form-card columns. Cards use 16px corners, fields/tables 12px, actions/navigation/badges full pills. Flat tonal surfaces replace the original gradients and raised shadows. Focus remains cobalt, semantic actions retain their original confirmations, and reduced-motion preferences are respected.

## Frame-to-route map

| Stitch frame | Original entry route(s) |
| --- | --- |
| Sign In | `/admin/` when signed out; username, verified email, setup and recovery states |
| Dashboard & Analytics | `/admin/`, `/admin/#patient`, `/admin/#provider`, `/admin/#staff` |
| Provider Requests | `/admin/onboarding.html#requests` |
| Clinics & Hospitals | `/admin/onboarding.html#directory` |
| Doctor Management | `/admin/operations.html#doctors` |
| Patient Management | `/admin/operations.html#patients` |
| Appointments | `/admin/operations.html#appointments` |
| Live OPD & Tokens | `/admin/operations.html#opd` |
| Plans & Subscriptions | `/admin/onboarding.html#plans` |
| Notification Templates | `/admin/onboarding.html#templates` |
| Support & Complaints | `/admin/onboarding.html#support` |
| Platform Settings | `/admin/operations.html#settings` |
| Admin Activity Logs | `/admin/onboarding.html#audit` |

## Deliberate differences and verification limits

This is a reference-based redesign, not a claim of pixel-for-pixel identity. Stitch's dashboard frame shows the patient, provider and staff sections together; the original application exposes them through separate hash routes and keeps platform shortcuts on its overview. That behavior is preserved. Extra original fields and nested panels (including claims, stage/message history, private-file links, billing notes, policy entries, and Expert Q&A) remain present even where the mockups omit them. No decorative metric or operational-health claim has been invented.

The 13 inspected frames are desktop designs. Mobile follows their published responsive rules and was tested at 390px; no separate mobile Stitch frame was available for a direct image comparison. The native mobile menu uses a disclosure row below the top bar. Wide operational tables scroll within their container to preserve all columns and controls. Native confirm/prompt dialogs retain browser styling and their exact original behavior.

Browser checks use synthetic records. Separate integration tests run the release SQL in an isolated database.
