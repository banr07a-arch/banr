# Original control inventory

The original inventory uses synthetic records. This revision includes the conditional fields added in `ef22ae1`. The browser checks generate raw control metadata in `tests/artifacts/control-inventory.json`.

## signin

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| login | Username | — | button |
| login | Verified Email | — | button |
| login | Username | username | input |
| login | Password | password | password |
| login | Sign In | — | submit |
| login | First-time setup | — | button |

## setup

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| login | Username | — | button |
| login | Verified Email | — | button |
| login | Username | username | input |
| login | Password | password | password |
| login | Setup code | setup | input |
| login | Set Password | — | submit |
| login | Back to sign in | — | button |

## email

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| login | Username | — | button |
| login | Verified Email | — | button |
| login | Super Admin Email | email | email |
| login | Password | password | password |
| login | Sign In with Email | — | submit |
| login | Forgot BANR Password? | — | button |

## recovery

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| recovery | New password | password | password |
| recovery | Confirm password | confirm | password |
| recovery | Save New Password | — | submit |

## dashboard

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| screen | Clinics & Hospitals42 active48 total · 2 suspended | — | onboarding.html#directory |
| screen | Provider Requests7 pending2 waiting 48h+ · 34 approved | — | onboarding.html#requests |
| screen | Doctors & Patients118 / 4820134 doctors · 3 suspended patients | — | operations.html#doctors |
| screen | Today's Appointments312248 online · 64 walk-in | — | operations.html#appointments |
| screen | Live OPD Sessions14 open2 paused · 1 late · 19 scheduled | — | operations.html#opd |
| screen | Support Tickets5 open3 in progress · 89 resolved | — | onboarding.html#support |
| screen | Patient App Content & BannersUpload and reorder Home slides, provider artwork, FAQs, policies, and Expert Q&A.› | — | ./#patient |
| screen | Provider Portal ContentUpdate the portal subtitle and signed-in staff notice.› | — | ./#provider |
| screen | Provider Onboarding & DirectoryReview registrations, approve/reject/request corrections, manage directory & subscriptions.› | — | onboarding.html#requests |
| screen | Doctors & PatientsManage doctor consultation settings, booking availability, and patient account statuses.› | — | operations.html#doctors |
| screen | Appointments & Live OPDMonitor live clinic/hospital queues, tokens, delays, and cancel waiting appointments.› | — | operations.html#opd |
| screen | Platform Settings & Audit LogsConfigure global booking pauses, maintenance notices, and inspect admin activity logs.› | — | operations.html#settings |

## patient-expanded

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| screen | Clinics & Hospitals42 active48 total · 2 suspended | — | onboarding.html#directory |
| screen | Provider Requests7 pending2 waiting 48h+ · 34 approved | — | onboarding.html#requests |
| screen | Doctors & Patients118 / 4820134 doctors · 3 suspended patients | — | operations.html#doctors |
| screen | Today's Appointments312248 online · 64 walk-in | — | operations.html#appointments |
| screen | Live OPD Sessions14 open2 paused · 1 late · 19 scheduled | — | operations.html#opd |
| screen | Support Tickets5 open3 in progress · 89 resolved | — | onboarding.html#support |
| screen | Patient App Content & BannersUpload and reorder Home slides, provider artwork, FAQs, policies, and Expert Q&A.› | — | ./#patient |
| screen | Provider Portal ContentUpdate the portal subtitle and signed-in staff notice.› | — | ./#provider |
| screen | Provider Onboarding & DirectoryReview registrations, approve/reject/request corrections, manage directory & subscriptions.› | — | onboarding.html#requests |
| screen | Doctors & PatientsManage doctor consultation settings, booking availability, and patient account statuses.› | — | operations.html#doctors |
| screen | Appointments & Live OPDMonitor live clinic/hospital queues, tokens, delays, and cancel waiting appointments.› | — | operations.html#opd |
| screen | Platform Settings & Audit LogsConfigure global booking pauses, maintenance notices, and inspect admin activity logs.› | — | operations.html#settings |
| patient | Header subtitle | subtitle | text |
| patient | Support email | supportEmail | email |
| hero | Home banner · Slide 1 | — | summary |
| hero | Add custom Slide 1 | — | button |
| hero | Custom slide label, description and presentation | title, description, presentation | text, hidden, hidden |
| hero | Upload artwork, confirm, remove and view | data-banner-file, data-confirm-banner, data-clear-banner, data-view-banner | file, submit, button, link |
| promotions | Home banners · Slides 2 & 3 | — | summary |
| promotions | Slide label (not shown on artwork) | title | text |
| promotions | Existing description | description | hidden |
| promotions | Artwork presentation | presentation | hidden |
| promotions | Upload banner image from device | — | file |
| promotions | input | imageUrl | hidden |
| promotions | input | imageLayout | hidden |
| promotions | Button link (HTTPS) | link | url |
| promotions | input | sponsored | checkbox |
| promotions | Confirm & publish | — | submit |
| promotions | Remove image | — | button |
| promotions | View in Patient App | — | ../ |
| promotions | Move up | — | button |
| promotions | Move down | — | button |
| promotions | Remove | — | button |
| promotions | Add another slide | — | button |
| providerBanner | Join as a Provider card | — | summary |
| providerBanner | input | title | hidden |
| providerBanner | input | description | hidden |
| providerBanner | input | link | hidden |
| providerBanner | input | sponsored | checkbox |
| providerBanner | Upload banner image from device | — | file |
| providerBanner | input | imageUrl | hidden |
| providerBanner | input | imageLayout | hidden |
| providerBanner | Confirm & publish | — | submit |
| providerBanner | Remove image | — | button |
| providerBanner | View in Patient App | — | ../ |
| helpFAQs | Help Center | — | summary |
| helpFAQs | Heading or question | heading | text |
| helpFAQs | Text | body | textarea |
| helpFAQs | Move up | — | button |
| helpFAQs | Move down | — | button |
| helpFAQs | Remove | — | button |
| helpFAQs | Add entry | — | button |
| privacySections | Privacy Policy | — | summary |
| privacySections | Heading or question | heading | text |
| privacySections | Text | body | textarea |
| privacySections | Move up | — | button |
| privacySections | Move down | — | button |
| privacySections | Remove | — | button |
| privacySections | Add entry | — | button |
| refundTerms | Refund Policy | — | summary |
| refundTerms | Add entry | — | button |
| about | About BANR | — | summary |
| about | Text | body | textarea |
| about | Move up | — | button |
| about | Move down | — | button |
| about | Remove | — | button |
| about | Add entry | — | button |
| expertAnswers | Expert Q&A | — | summary |
| expertAnswers | Add entry | — | button |
| patient | Publish Patient Content | — | submit |
| provider | Header subtitle | subtitle | text |
| provider | Notice for signed-in staff | notice | textarea |
| provider | Publish Provider Content | — | submit |
| provider | Open Provider Portal | — | ../provider/ |
| staff | Staff email | email | email |
| staff | Clinic or hospital | facility | select |
| staff | Grant Access | — | button |
| staff | Remove Access | — | button |

## provider

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| screen | Clinics & Hospitals42 active48 total · 2 suspended | — | onboarding.html#directory |
| screen | Provider Requests7 pending2 waiting 48h+ · 34 approved | — | onboarding.html#requests |
| screen | Doctors & Patients118 / 4820134 doctors · 3 suspended patients | — | operations.html#doctors |
| screen | Today's Appointments312248 online · 64 walk-in | — | operations.html#appointments |
| screen | Live OPD Sessions14 open2 paused · 1 late · 19 scheduled | — | operations.html#opd |
| screen | Support Tickets5 open3 in progress · 89 resolved | — | onboarding.html#support |
| screen | Patient App Content & BannersUpload and reorder Home slides, provider artwork, FAQs, policies, and Expert Q&A.› | — | ./#patient |
| screen | Provider Portal ContentUpdate the portal subtitle and signed-in staff notice.› | — | ./#provider |
| screen | Provider Onboarding & DirectoryReview registrations, approve/reject/request corrections, manage directory & subscriptions.› | — | onboarding.html#requests |
| screen | Doctors & PatientsManage doctor consultation settings, booking availability, and patient account statuses.› | — | operations.html#doctors |
| screen | Appointments & Live OPDMonitor live clinic/hospital queues, tokens, delays, and cancel waiting appointments.› | — | operations.html#opd |
| screen | Platform Settings & Audit LogsConfigure global booking pauses, maintenance notices, and inspect admin activity logs.› | — | operations.html#settings |
| provider | Header subtitle | subtitle | text |
| provider | Notice for signed-in staff | notice | textarea |
| provider | Publish Provider Content | — | submit |
| provider | Open Provider Portal | — | ../provider/ |

## staff

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| screen | Clinics & Hospitals42 active48 total · 2 suspended | — | onboarding.html#directory |
| screen | Provider Requests7 pending2 waiting 48h+ · 34 approved | — | onboarding.html#requests |
| screen | Doctors & Patients118 / 4820134 doctors · 3 suspended patients | — | operations.html#doctors |
| screen | Today's Appointments312248 online · 64 walk-in | — | operations.html#appointments |
| screen | Live OPD Sessions14 open2 paused · 1 late · 19 scheduled | — | operations.html#opd |
| screen | Support Tickets5 open3 in progress · 89 resolved | — | onboarding.html#support |
| screen | Patient App Content & BannersUpload and reorder Home slides, provider artwork, FAQs, policies, and Expert Q&A.› | — | ./#patient |
| screen | Provider Portal ContentUpdate the portal subtitle and signed-in staff notice.› | — | ./#provider |
| screen | Provider Onboarding & DirectoryReview registrations, approve/reject/request corrections, manage directory & subscriptions.› | — | onboarding.html#requests |
| screen | Doctors & PatientsManage doctor consultation settings, booking availability, and patient account statuses.› | — | operations.html#doctors |
| screen | Appointments & Live OPDMonitor live clinic/hospital queues, tokens, delays, and cancel waiting appointments.› | — | operations.html#opd |
| screen | Platform Settings & Audit LogsConfigure global booking pauses, maintenance notices, and inspect admin activity logs.› | — | operations.html#settings |
| staff | Staff email | email | email |
| staff | Clinic or hospital | facility | select |
| staff | Grant Access | — | button |
| staff | Remove Access | — | button |

## provider-review

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| filters | Search by name, phone or email | search | search |
| filters | Status | status | select |
| filters | Mode | mode | select |
| filters | Apply Filters | — | submit |
| screen | Review | review | button |
| screen | Mark contacted | contact | button |
| screen | Follow-up notes | — | summary |
| note | Add note | note | textarea |
| note | Save Note | — | submit |
| screen | license.pdf | document | button |
| claim-link | Match an existing directory facility | facility | select |
| claim-link | Link Claim | — | submit |
| decision | Reason (required for corrections or rejection) | reason | textarea |
| decision | Independent contact and authority review when phone is unverified | contact_reviewed | checkbox |
| decision | Review note for approval when phone is unverified | contact_review_note | textarea |
| decision | Approve | — | submit |
| decision | Request correction | — | submit |
| decision | Reject | — | submit |
| screen | Start registration | convert | button |
| screen | Resend link | resend | button |

## directory

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| dir-filters | Search name, area, address or ID | search | search |
| dir-filters | Type | type | select |
| dir-filters | Status | status | select |
| dir-filters | Filter Directory | — | submit |
| directory | Name | name | input |
| directory | Facility type | type | select |
| directory | Area | area | input |
| directory | Address | address | textarea |
| directory | Operating hours (patient-facing) | hours | input |
| directory | Public phone | contact | tel |
| directory | Website (HTTPS) | website | url |
| directory | Public photo URL (HTTPS) | photo_url | url |
| directory | Upload public facility photo | data-facility-photo | file |
| directory | Patient Home card and distance placeholder | admin-nearby-preview | display only |
| directory | Latitude | latitude | number |
| directory | Longitude | longitude | number |
| directory | Save Directory Details | — | submit |
| directory | Deactivate Appointment Service | service_off | button |
| directory | Suspend Facility | facility_suspend | button |
| directory | Activate Appointment Service | service_on | button |
| directory | Merge duplicate listing | — | summary |
| directory | Keep this listing | canonical | select |
| directory | Merge into original | directory_merge | button |
| directory | Restore Facility | facility_unsuspend | button |

## doctors

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| doc-filters | Search doctor, specialty or facility | search | search |
| doc-filters | Facility | facility_id | select |
| doc-filters | Booking Status | status | select |
| doc-filters | Filter Doctors | — | submit |
| doctor | Clinic or Hospital | facility_id | select |
| doctor | Doctor name | name | input |
| doctor | Specialty | specialty | input |
| doctor | Consultation fee (INR) | fee | number |
| doctor | Minutes per patient | consultation_minutes | number |
| doctor | Booking Availability | available_for_booking | select |
| doctor | Add Doctor | — | submit |
| doctor | input | facility_id | hidden |
| doctor | Fee (INR) | fee | number |
| doctor | Minutes | consultation_minutes | number |
| doctor | Save Doctor | — | submit |
| doctor | Delete Doctor | doctor_delete | button |

## patients

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| pat-filters | Search name, email or mobile | search | search |
| pat-filters | Account Status | status | select |
| pat-filters | Filter Patients | — | submit |
| screen | Suspend | patient_suspend | button |
| screen | Block | patient_block | button |
| screen | Restore Active | patient_active | button |

## appointments

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| appt-filters | Search #token, patient, phone, doctor | search | search |
| appt-filters | Facility | facility_id | select |
| appt-filters | Status | status | select |
| appt-filters | Source | source | select |
| appt-filters | IST Date | day | date |
| appt-filters | Filter Appointments | — | submit |
| screen | Cancel | appt_cancel | button |

## opd

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| opd-filters | Facility | facility_id | select |
| opd-filters | Session Status | status | select |
| opd-filters | Apply | — | submit |
| opd-filters | Refresh Now | opd_refresh | button |
| opd-filters | input | — | checkbox |
| screen | Pause OPD | opd_pause | button |
| screen | Close OPD | opd_close | button |

## plans

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| plan | Name | name | input |
| plan | Price | price | number |
| plan | Currency | currency | input |
| plan | Billing cycle | cycle | input |
| plan | Billing unit | billing_unit | select |
| plan | Features, one per line | features | textarea |
| plan | Subscription terms, one per line | terms | textarea |
| plan | Limits, one per line (name=value) | limits | textarea |
| plan | Visibility | active | select |
| plan | Add Plan | — | submit |
| plan | Save Plan | — | submit |
| plan | Delete Plan | delete-plan | button |
| subscription | Plan | plan_id | select |
| subscription | Status | status | select |
| subscription | Period end date | current_period_end | date |
| subscription | Billing / invoice reference | billing_reference | input |
| subscription | Billing notes | notes | textarea |
| subscription | Save Subscription | — | submit |

## template-preview

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| template | Email subject | subject | input |
| template | Email message | body | textarea |
| template | SMS text (optional; blank uses email message · max 480 chars) | sms_body | textarea |
| template | Rendered sample preview | — | summary |
| template | Save Template | — | submit |

## support

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| support-filters | Search subject, message or email | search | search |
| support-filters | Status | status | select |
| support-filters | Filter Tickets | — | submit |
| support-ticket | Admin response (visible to patient) | admin_response | textarea |
| support-ticket | Save & Mark In Progress | — | submit |
| support-ticket | Save & Mark Resolved | — | submit |
| support-ticket | Reopen | — | submit |

## settings

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| settings | input | pause_new_bookings | checkbox |
| settings | input | pause_provider_onboarding | checkbox |
| settings | Platform maintenance banner notice | maintenance_notice | input |
| settings | Default advance booking days (0-90) | default_advance_days | number |
| settings | Default consultation minutes (1-180) | default_consultation_minutes | number |
| settings | Platform support phone | support_phone | tel |
| settings | Save Platform Settings | — | submit |

## audit

| Form / group | Control | Name / action | Type or destination |
| --- | --- | --- | --- |
| audit-filters | Search actor, action or target | search | search |
| audit-filters | Module | module | select |
| audit-filters | Filter Logs | — | submit |

## Confirmations and outcome contracts

| Action | Original confirmation / validation | Outcome |
| --- | --- | --- |
| Delete doctor | Confirm; may be refused by backend when OPDs exist | Doctor deleted / API error / cancelled without request |
| Patient suspend/block | Nonblank reason prompt; dismiss or blank cancels | Account status updated / API error |
| Restore patient | Immediate action | Restored / API error |
| Cancel appointment | Optional reason prompt, then confirm | Cancelled / API error / confirmation dismissed |
| Pause OPD | Optional reason prompt; dismiss means empty reason | Paused / API error |
| Close OPD | Confirm, then optional reason | Closed / API error / confirm dismissed |
| Approve provider | Confirm publish | Saved; local delivery stub / API error / cancelled |
| Correction/rejection | Reason required by backend fixture | Saved; local delivery stub / reason error / API error |
| Facility suspend | Reason at least 3 characters; dismiss cancels | Suspended / API error |
| Directory merge | Choose canonical listing, then confirm | Saved / validation/API error / cancelled |
| Delete plan | Confirm | Saved / API error / cancelled |
| Banner upload | PNG/JPEG/WebP, size limit, image decoding; pending upload blocks publish | Uploaded/preview, upload error, clear draft |
| Publish content | Validate content; public-content readback verifies banners | Published/verified, API or validation error |
| Password reset | Owner email; same-browser PKCE; matching >=12-character passwords | Request status / recovery form / saved / invalid or expired-link error |

Native prompt/confirm behavior is unchanged. In particular, cancelling the optional reason prompt alone does not cancel OPD pause or appointment cancellation; the original confirmation rules above are preserved.
