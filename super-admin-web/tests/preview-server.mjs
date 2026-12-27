// Local-only fixture transport. Never loaded by the production app/build.
import { createServer } from 'vite';
import { fileURLToPath } from 'node:url';
import { patientDefaults, providerDefaults } from '../managed-content.js';
const root = fileURLToPath(new URL('../', import.meta.url));
const port = Number(process.env.BANR_PREVIEW_PORT || 4173);
const origin = `http://127.0.0.1:${port}`;
const clone = value => structuredClone(value);
const stamp = '2026-12-18T04:00:00Z';
const facility = (id, name, more = {}) => ({id,name,type:'Clinic',area:'Bandra West',address:'14 Example Road, Mumbai',hours:'09:00–21:00',contact:'+91 90000 00000',website:'',photo_url:'',latitude:19.06,longitude:72.83,booking_enabled:true,is_suspended:false,assigned:true,...more});
const facilities = [facility('f1','Crescent Care Clinic'),facility('f2','Apex Metro Hospital',{type:'Hospital'}),facility('f3','Nirmala Heart & Diagnostics',{booking_enabled:false,assigned:false}),facility('f4','Cityline Polyclinic',{is_suspended:true,suspension_reason:'Sample renewal pending'})];
const doctors = [{id:'d1',name:'Dr. Meera Krishnan',specialty:'Cardiology',facility_id:'f1',facility_name:facilities[0].name,facility_type:'Clinic',fee:650,consultation_minutes:15,available_for_booking:true,upcoming_sessions:4},{id:'d2',name:'Dr. Arjun Malhotra',specialty:'Orthopedics',facility_id:'f2',facility_name:facilities[1].name,facility_type:'Hospital',fee:800,consultation_minutes:12,available_for_booking:false,upcoming_sessions:2}];
const patients = ['active','suspended','blocked'].map((account_status,i)=>({user_id:'p'+i,name:['Aarav Deshmukh','Priya Nair','Rohan Verma'][i],age:34+i,sex:i===1?'Female':'Male',email:`patient${i}@example.test`,mobile:'+91 90000 00000',email_verified:i!==1,total_bookings:6,active_bookings:1,account_status,status_reason:i?'Sample account review':''}));
const appointments = ['waiting','serving','completed','no_show','cancelled'].map((status,i)=>({id:'a'+i,token:14-i,patient_name:patients[i%3].name,contact:'+91 90000 00000',facility_name:facilities[0].name,facility_id:'f1',doctor_name:doctors[0].name,session_name:'Morning Cardiology OPD',starts_at:stamp,source:i%2?'walkin':'online',status}));
const sessions = ['open','paused','late','scheduled','closed'].map((status,i)=>({id:'s'+i,facility_id:'f1',facility_name:facilities[0].name,facility_type:'Clinic',doctor_name:doctors[0].name,specialty:'Cardiology',session_name:'Morning Cardiology OPD',starts_at:stamp,revised_start_at:i===2?'2026-12-18T05:00:00Z':null,status,current_token:11,waiting_count:9,booked_count:24,capacity:30}));
const requests = ['Pending Approval','Link Sent','Requested','Correction Required','Approved','Rejected'].map((status,i)=>({id:'r'+i,facility_name:facilities[i%4].name,contact_name:'Sample Provider '+i,phone:'+91 90000 00000',email:`provider${i}@example.test`,mode:i===1?'assisted':'self',created_at:stamp,status,stuck:i===0,claim_facility_id:i===0?'f3':null,claim_external_id:null,contacted_at:null,notes:[{text:'Sample follow-up recorded',at:stamp}]}));
const plan = {id:'plan1',active:true,details:{name:'Growth Clinic',price:1499,currency:'INR',cycle:'monthly',billing_unit:'provider_id',features:['Live OPD queues','Staff access'],terms:['Sample subscription terms'],limits:{doctors:10}}};
const templates = ['registration','approval','rejection','correction','reminder'].map(key=>({key,subject:'BANR · {{facility}}',body:'Hello {{contact}}, visit {{link}} for {{facility}}.',sms_body:'BANR: {{facility}} — {{link}}'}));
const support = ['Open','In Progress','Resolved'].map((status,i)=>({id:'t'+i,subject:['Duplicate token charge on UPI payment','Clinic hours outdated on directory','Booking receipt requested'][i],category:'general',user_email:'patient@example.test',created_at:stamp,status,message:'This is a synthetic sample ticket for local presentation testing.',admin_response:''}));
const audit = [{at:stamp,actor:'sample_admin',module:'onboarding',action:'approve',subject:'Crescent Care Clinic',details:{plan:'Growth Clinic'}}];
let state, controls, calls;
function reset(){state={facilities:clone(facilities),doctors:clone(doctors),patients:clone(patients),appointments:clone(appointments),sessions:clone(sessions),requests:clone(requests),plans:[clone(plan)],templates:clone(templates),support:clone(support),audit:clone(audit),staff:[{email:'staff@example.test',facility:facilities[0].name}],patient:clone(patientDefaults),provider:clone(providerDefaults),settings:{pause_new_bookings:false,pause_provider_onboarding:false,maintenance_notice:'',default_advance_days:7,default_consultation_minutes:10,support_phone:'+91 90000 00000'}};controls={empty:false,page:false,fail:'',delay:0,denied:false};calls=[];}
reset();
function listing(rows,p={},limit=50){if(controls.empty||p.search==='no-match')return [];let data=rows;if(p.status)data=data.filter(r=>(r.status??r.account_status??(r.available_for_booking?'available':'paused'))===p.status);if(p.facility_id)data=data.filter(r=>r.facility_id===p.facility_id);if(controls.page)data=Array.from({length:limit+1},(_,i)=>({...rows[i%rows.length],id:'page'+i,user_id:'page'+i}));return data.slice(p.offset||0,(p.offset||0)+limit);}
function rpc(name,b){const a=b.p_action,p=b.p_data||{};calls.push({rpc:name,action:a,data:p});if(controls.denied)throw {code:'42501',message:'Sample session expired.'};if(controls.fail===a||controls.fail===name){controls.fail='';throw {code:'MOCK_ERROR',message:'Sample API failure. Try again.'};}
 if(name==='banr_admin_credentials')return b.p_password==='wrong-password'?null:'local-sample-session';
 if(name==='banr_admin_email_session')return 'local-sample-session';
 if(name==='banr_app_content')return state.patient;
 if(name==='banr_admin_session'){
  if(a==='load')return {facilities:state.facilities,staff:state.staff};
  if(a==='content')return state[p.key];
  if(a==='save_content'){state[p.key]=p.value;return true;}
  if(a==='grant_staff'){state.staff.push({email:p.email,facility:state.facilities.find(f=>f.id===p.facility)?.name});return true;}
  if(a==='revoke_staff'){state.staff=state.staff.filter(s=>s.email!==p.email);return true;}
  if(a==='signout')return true;
 }
 if(name==='banr_admin_ops'){
  if(a==='analytics')return {facilities:{active_booking:42,total:48,suspended:2},onboarding:{pending_approval:7,stuck_48h:2,approved:34},doctors:{bookable:118,total:134},patients:{total:4820,suspended:3},today_appointments:{total:312,online:248,walkin:64},live_opd:{open:14,paused:2,late:1,scheduled_today:19},support:{open:5,in_progress:3,resolved:89}};
  if(a==='doctors_list')return {items:listing(state.doctors,p),facilities:state.facilities};
  if(a==='patients_list')return {items:listing(state.patients,p)};
  if(a==='appointments_list')return {items:listing(state.appointments,p),facilities:state.facilities};
  if(a==='opd_monitor')return {items:listing(state.sessions,p,100)};
  if(a==='directory_page')return {items:listing(state.facilities,p,40)};
  if(a==='audit_list')return {items:listing(state.audit,p)};
  if(a==='support_list')return {items:listing(state.support,p)};
  if(a==='subscriptions_list')return {items:controls.empty?[]:state.facilities.slice(0,2).map(f=>({facility_id:f.id,facility_name:f.name,type:f.type,booking_enabled:f.booking_enabled,status:'active',plan_id:'plan1',current_period_end:'2027-01-18',billing_reference:'SAMPLE-001',notes:''})),plans:state.plans.map(p=>({id:p.id,...p.details,active:p.active}))};
  if(a==='platform_settings_get')return state.settings;
  if(a==='platform_settings_save'){state.settings=p;return true;}
  if(a==='doctor_save'){if(!p.name||!p.specialty)throw {message:'Complete the doctor details.'};const old=state.doctors.find(d=>d.id===p.id);if(old)Object.assign(old,p);else state.doctors.push({...doctors[0],...p,id:'d-new'});return true;}
  if(a==='doctor_delete'){state.doctors=state.doctors.filter(d=>d.id!==p.id);return true;}
  if(a==='patient_status'){Object.assign(state.patients.find(r=>r.user_id===p.user_id),{account_status:p.account_status,status_reason:p.reason||''});return true;}
  if(a==='appointment_cancel'){state.appointments.find(r=>r.id===p.id).status='cancelled';return true;}
  if(a==='opd_set_status'){state.sessions.find(r=>r.id===p.session_id).status=p.status;return true;}
  if(a==='facility_suspend'||a==='facility_unsuspend'){Object.assign(state.facilities.find(r=>r.id===p.facility_id),{is_suspended:a==='facility_suspend',suspension_reason:p.reason||''});return true;}
  if(a==='support_update'){Object.assign(state.support.find(r=>r.id===p.id),p);return true;}
  if(a==='subscription_save')return true;
 }
 if(name==='banr_onboarding_admin'){
  if(a==='dashboard')return {requests:listing(state.requests,p,100),directory:state.facilities,plans:state.plans,templates:state.templates,support:state.support,audit:state.audit};
  if(a==='request'){const r=state.requests.find(r=>r.id===p.id);return {phone:r.phone,phoneVerified:!!controls.phoneVerified,profile:{type:'Clinic',address:'14 Example Road',area:'Bandra West',license:'SAMPLE-001',specialties:'Cardiology',hours:'09:00–21:00',latitude:19.06,longitude:72.83,doctors:[{name:doctors[0].name,specialty:'Cardiology'}],documents:['sample/license.pdf'],photos:[]},plan:plan.details,history:[{status:r?.status||'Pending Approval',at:stamp}],messages:[{channel:'email',template:'registration',sentAt:stamp,attempts:1}]};}
  if(a==='approve'||a==='correction'||a==='reject'){if(a==='approve'&&!controls.phoneVerified&&(!p.contact_reviewed||p.contact_review_note?.trim().length<10))throw {message:'Manual review required'};if(a!=='approve'&&!p.reason?.trim())throw {message:'Enter a reason for correction or rejection.'};state.requests.find(r=>r.id===p.id).status={approve:'Approved',correction:'Correction Required',reject:'Rejected'}[a];return true;}
  if(a==='note'){state.requests.find(r=>r.id===p.id).notes.push({text:p.note,at:stamp});return true;}
  if(a==='contact'){state.requests.find(r=>r.id===p.id).contacted_at=stamp;return true;}
  if(a==='directory_save'){const f=state.facilities.find(f=>f.id===p.facility);if(f)Object.assign(f,p);else state.facilities.push(facility('f-new',p.name,p));return true;}
  if(a==='service_on'||a==='service_off'){state.facilities.find(f=>f.id===p.facility).booking_enabled=a==='service_on';return true;}
  if(a==='directory_merge'){state.facilities=state.facilities.filter(f=>f.id!==p.facility);return true;}
  if(a==='plan_save'){const existing=state.plans.find(r=>r.id===p.id);if(existing)Object.assign(existing,p);else state.plans.push({...p,id:'plan-new'});return true;}
  if(a==='plan_delete'){state.plans=state.plans.filter(r=>r.id!==p.id);return true;}
  if(a==='template_save'){Object.assign(state.templates.find(r=>r.key===p.key),p);return true;}
  if(['link_claim','resend','convert','support_resolve'].includes(a))return true;
 }
 throw {message:`Unmocked call: ${name}/${a}`,code:'UNMOCKED'};
}
const user={id:'11111111-1111-4111-8111-111111111111',aud:'authenticated',role:'authenticated',email:'banr07a@gmail.com',email_confirmed_at:stamp,app_metadata:{provider:'email'},user_metadata:{},created_at:stamp};
const jwt = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.'+Buffer.from(JSON.stringify({sub:user.id,exp:4102444800,aud:'authenticated'})).toString('base64url')+'.fixture';
const server=await createServer({root,configFile:false,envDir:false,define:{'import.meta.env.VITE_SUPABASE_URL':JSON.stringify(origin+'/fixture-api'),'import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY':JSON.stringify('local-fixture-public-key')},server:{host:'127.0.0.1',port,strictPort:true},plugins:[{name:'local-fixture-only',transformIndexHtml(){return [{tag:'script',attrs:{type:'module'},children:"if ('serviceWorker' in navigator) navigator.serviceWorker.register('/__fixture-worker.js');",injectTo:'head'}]},configureServer(s){s.middlewares.use(async(req,res,next)=>{
 const url=new URL(req.url,origin);
 if(url.pathname==='/__fixture-worker.js'){
  res.setHeader('Content-Type','application/javascript');res.setHeader('Service-Worker-Allowed','/');
  res.end(`self.addEventListener('install',()=>self.skipWaiting());self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));self.addEventListener('fetch',e=>{if(e.request.url==='https://fixture.invalid/banner.svg')e.respondWith(Promise.resolve(new Response('<svg xmlns="http://www.w3.org/2000/svg" width="1280" height="720"><rect width="1280" height="720" fill="#781F00"/><text x="100" y="370" fill="white" font-size="60">BANR · Sample banner</text></svg>',{headers:{'Content-Type':'image/svg+xml'}})));});`);return;
 }
 if(!url.pathname.startsWith('/fixture-api')&&!url.pathname.startsWith('/__fixture'))return next();
 let raw='';for await(const chunk of req)raw+=chunk;let b={};try{b=JSON.parse(raw||'{}')}catch{};
 const send=(data,code=200)=>{res.statusCode=code;res.setHeader('Content-Type','application/json');res.end(JSON.stringify(data));};
 if(url.pathname==='/__fixture'){if(req.method==='POST'){if(b.reset)reset();Object.assign(controls,b);}return send({controls,calls});}
 if(controls.delay)await new Promise(r=>setTimeout(r,controls.delay));
 try{
 if(url.pathname.includes('/rest/v1/rpc/'))return send(rpc(url.pathname.split('/').at(-1),b));
 if(url.pathname.includes('/auth/v1/')){calls.push({auth:url.pathname,method:req.method});if(controls.fail==='auth'){controls.fail='';return send({msg:'Sample authentication error',message:'Sample authentication error'},400)}if(url.pathname.endsWith('/token'))return send({access_token:jwt,refresh_token:'fixture-refresh',expires_in:3600,token_type:'bearer',user});if(url.pathname.endsWith('/user'))return send(user);return send({});}
 if(url.pathname.includes('/functions/v1/')){calls.push({edge:url.pathname,action:b.action});if(controls.fail==='upload'){controls.fail='';return send({error:'Sample upload failure'},400)}return send({url:b.action==='document'?origin+'/__fixture-document.pdf':'https://fixture.invalid/banner.svg',ok:true});}
 return send({error:'Unknown fixture endpoint'},404);
 }catch(e){return send({message:e.message||String(e),code:e.code||'MOCK_ERROR'},400)}
 });}}]});
await server.listen();console.log(`BANR fixture preview: ${origin}/admin/ (sample credentials: sample_admin / SamplePassword123!)`);
