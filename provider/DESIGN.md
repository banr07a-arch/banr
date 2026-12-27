# BANR Provider design proposal

## Visual theme
Use the approved Admin Terracotta & Stone system for quick, repeated staff actions. The saved 13-frame Admin inventory includes Provider Requests for administrators. It does not document a staff portal design. This proposal adapts that system to the existing Provider screens.

## Color
Stone #FBF9F7 on the page, #F5F3F1 in navigation and white on forms. Terracotta #781F00 highlights the selected view, main action and current token. Use #1B1C1B for headings, #57423C for labels, #DEC0B7 borders and #1D4ED8 for focus. Reserve green for active or successful states and red for destructive actions and alerts.

## Type
Reuse the licensed Admin fonts locally. Space Grotesk 24–30px headings and 20px panel titles, Instrument Sans 14px labels and 16px form controls, Space Mono 36–56px token numbers.

## Components
Group facility, doctor and session above the queue. Use 16px cards, 12px fields and pill buttons. Show action availability with disabled controls and text. Keep native pickers, dialogs and QR generation.

## Layout
Stack controls on small screens. Use two work columns from 760px and a fixed 240px navigation rail from 1080px. Keep the current token and waiting count together. Keep profile and registration controls in document order.

## Interaction
Preserve the queue timer and polling cadence. Allow 150ms hover transitions when reduced motion is off. Preserve focus outlines and status announcements.

## Boundaries
No changes to portal.js, authorization, data calls, routes, shared patient styles, QR destination or Admin packaging. The registration-review.css overlay belongs solely to the separate local onboarding comparison. No new booking controls or independent appointment page.
