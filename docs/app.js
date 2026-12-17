
let role='USER', lat='', lon='';

function el(id){return document.getElementById(id)}
function msg(t){el('message').textContent=t}

function setRole(r){
  role=r;
  el('authTitle').textContent=r==='ADMIN'?'Admin Login':'User Login';
  el('loginFields').classList.remove('hidden');
  el('registerFields').classList.add('hidden');
  msg('');
}

function showRegister(){
  role='USER';
  el('authTitle').textContent='User Sign Up';
  el('loginFields').classList.add('hidden');
  el('registerFields').classList.remove('hidden');
  msg('');
}

async function login(){
  try{
    let r=await fetch('/api/login',{
      method:'POST',
      headers:{'Content-Type':'application/json'},
      body:JSON.stringify({
        email:el('email').value,
        password:el('password').value,
        role
      })
    });
    let d=await r.json();
    if(!r.ok)throw Error(d.message||'Login failed');
    el('auth').classList.add('hidden');
    if(d.role==='ADMIN'){
      el('adminPanel').classList.remove('hidden');
      el('adminWelcome').textContent='Welcome, '+d.name;
      loadAdminComplaints();
    }else{
      el('userPanel').classList.remove('hidden');
      el('welcome').textContent='Welcome, '+d.name;
      showUserPage('report');
    }
  }catch(e){
    msg(e.message);
  }
}

async function registerUser(){
  try{
    let r=await fetch('/api/register',{
      method:'POST',
      headers:{'Content-Type':'application/json'},
      body:JSON.stringify({
        fullName:el('regName').value,
        phone:el('regPhone').value,
        email:el('regEmail').value,
        password:el('regPassword').value
      })
    });
    let d=await r.json();
    if(!r.ok)throw Error(d.message||'Registration failed');
    showMessage(d.message);
    setRole('USER');
  }catch(e){
    msg(e.message);
  }
}

function showMessage(t){msg(t)}

function showUserPage(p){
  el('reportPage').classList.toggle('hidden',p!=='report');
  el('minePage').classList.toggle('hidden',p!=='mine');
  if(p==='mine')loadMyComplaints();
}

function toggleGps(){
  let gps=el('locationMethod').value==='gps';
  el('gpsLocation').classList.toggle('hidden',!gps);
  el('manualLocation').classList.toggle('hidden',gps);
}

function getLocation(){
  if(!navigator.geolocation){
    el('gpsStatus').textContent='GPS is not supported by this browser.';
    return;
  }
  el('gpsStatus').textContent='Getting location...';
  navigator.geolocation.getCurrentPosition(p=>{
    lat=p.coords.latitude;
    lon=p.coords.longitude;
    el('gpsStatus').textContent='Location captured: '+lat+', '+lon+' (please verify before submitting)';
  },()=>{
    el('gpsStatus').textContent='Could not get location. Allow location permission or enter address manually.';
  });
}

async function submitComplaint(){
  try{
    let method=el('locationMethod').value;
    let locationText=method==='manual'?el('locationText').value:(lat&&lon?`GPS location: ${lat}, ${lon}`:'');
    if(!locationText)throw Error('Enter an address or capture GPS location.');
    let f=el('problemPhoto').files[0];
    if(!f)throw Error('Please choose a problem photo.');
    let fd=new FormData();
    fd.append('category',el('category').value);
    fd.append('description',el('description').value);
    fd.append('locationText',locationText);
    if(lat)fd.append('latitude',lat);
    if(lon)fd.append('longitude',lon);
    fd.append('problemPhoto',f);
    let r=await fetch('/api/complaints',{method:'POST',body:fd});
    let d=await r.json();
    if(!r.ok)throw Error(d.message||'Could not submit');
    alert('Complaint submitted. ID: '+d.complaintId);
    el('description').value='';
    el('locationText').value='';
    el('problemPhoto').value='';
    lat='';
    lon='';
  }catch(e){
    alert(e.message);
  }
}

async function loadMyComplaints(){
  let r=await fetch('/api/complaints/mine');
  let d=await r.json();
  if(!r.ok){
    el('myComplaints').textContent=d.message||'Unable to load complaints';
    return;
  }
  el('myComplaints').innerHTML=d.map(c=>card(c,false)).join('')||'No complaints submitted yet.';
}

async function loadAdminComplaints(){
  let r=await fetch('/api/admin/complaints');
  let d=await r.json();
  if(!r.ok){
    el('adminComplaints').textContent=d.message||'Unable to load complaints';
    return;
  }
  el('adminComplaints').innerHTML=d.map(c=>card(c,true)).join('')||'No complaints yet.';
}

function card(c,admin){
  let html=`<article class="item"><b>Complaint #${c.id} — ${esc(c.category)}</b><p>${esc(c.description)}</p><p class="muted">Location: ${esc(c.location_text)} | User: ${esc(c.full_name||'')}</p><p>Status: <b>${esc(c.status)}</b></p><img src="${esc(c.problem_photo_path||'')}" alt="Problem photo">`;
  if(c.resolution_photo_path)html+=`<p>Resolution photo:</p><img src="${esc(c.resolution_photo_path)}" alt="Resolution photo">`;
  if(admin)html+=`<label>Update status<select id="status${c.id}"><option value="PENDING">Pending</option><option value="IN_PROGRESS">In progress</option><option value="RESOLVED">Resolved</option></select></label><label>Resolution note<textarea id="note${c.id}"></textarea></label><label>Resolution photo (required to mark resolved)<input id="photo${c.id}" type="file" accept="image/*"></label><button onclick="updateComplaint(${c.id})">Save update</button>`;
  return html+'</article>';
}

async function updateComplaint(id){
  try{
    let fd=new FormData();
    fd.append('status',el('status'+id).value);
    fd.append('note',el('note'+id).value);
    let f=el('photo'+id).files[0];
    if(f)fd.append('resolutionPhoto',f);
    let r=await fetch(`/api/admin/complaints/${id}/update`,{method:'POST',body:fd});
    let d=await r.json();
    if(!r.ok)throw Error(d.message||'Update failed');
    await loadAdminComplaints();
    alert('Complaint updated.');
  }catch(e){
    alert(e.message);
  }
}

async function logout(){
  await fetch('/api/logout',{method:'POST'});
  location.reload();
}

function esc(v){
  return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}
