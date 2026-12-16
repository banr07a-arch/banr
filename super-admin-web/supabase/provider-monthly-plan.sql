begin;
update banr_private.onboarding_plans
set active=false
where id in ('adb5152b-8a98-4053-b6a5-73c1d77b6156','697bd088-f877-489d-a7dd-c77c2209774b','9c0e3321-a7dd-4769-8461-5a062a7cb5c3');

insert into banr_private.onboarding_plans(id,active,details)
values ('7980d416-5b7f-4c53-8cac-f002d675877c',true,
  '{"name":"BANR Provider Monthly","price":499,"currency":"INR","cycle":"monthly",
    "billing_unit":"provider_id","limits":{},
    "features":["Clinic and hospital access","Online appointments and walk-ins","Doctor-wise OPD queues and live tokens","No BANR patient or booking quota"],
    "terms":[
      "One monthly subscription applies to each active doctor Provider ID. Multiple OPD sessions under the same ID do not create a second subscription.",
      "The facility is billed for the active Provider IDs it subscribes to. Two active IDs are ₹998 per month.",
      "Automatic monthly renewal and debit begin only after the facility adds a payment method and authorises a recurring mandate.",
      "Registration does not collect bank details, start a mandate, or trigger a payment. Consultation fees are separate.",
      "Before authorising recurring billing, the facility will see the amount, billing date and how to manage or cancel renewal."
    ]}'::jsonb)
on conflict (id) do update set active=excluded.active,details=excluded.details;
commit;
