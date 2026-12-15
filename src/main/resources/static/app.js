'use strict';
const $=s=>document.querySelector(s);
const cats={FOOD:'식비',CAFE:'카페',TRANSPORT:'교통',SHOPPING:'쇼핑',HOUSING:'주거',HEALTH:'건강',LEISURE:'여가',SALARY:'급여',OTHER:'기타'};
const kinds={EXPENSE:'지출',INCOME:'수입',TRANSFER:'이체',REFUND:'환불',REMIT_IN:'송금 받음',REMIT_OUT:'송금 보냄',SAVING:'저축',SAVING_IN:'저축 인출',INVESTMENT:'투자',INVESTMENT_IN:'투자 회수',OWN_IN:'본인 이체 입금',OWN_OUT:'본인 이체 출금'};
const state={csrf:null,user:null,page:'overview',index:0,totalPages:0,register:false,eventId:null,goals:[],request:0};
const won=v=>new Intl.NumberFormat('ko-KR',{maximumFractionDigits:0}).format(Number(v||0))+'원';
const monthNow=()=>new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Seoul',year:'numeric',month:'2-digit'}).format(new Date());
const dateNow=()=>new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Seoul'}).format(new Date());
const localTime=iso=>{let d=new Date(iso);return new Date(d-d.getTimezoneOffset()*60000).toISOString().slice(0,16);};
function element(tag,text,className){const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(className)n.className=className;return n;}
function button(text,action,cls='secondary'){const b=element('button',text,cls);b.type='button';b.addEventListener('click',()=>Promise.resolve(action()).catch(notifyError));return b;}
function empty(target,title,detail=''){target.replaceChildren();const box=element('div',undefined,'empty');box.append(element('strong',title),element('span',detail));target.append(box);}
let toastTimer;
function toast(text){$('#toast').textContent=text;$('#toast').hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('#toast').hidden=true,4000);}
function notifyError(error){toast(error.message||'요청을 처리하지 못했습니다.');}
async function csrf(){const r=await fetch('/api/auth/csrf',{cache:'no-store'});if(!r.ok)throw new Error('서버에 연결하지 못했습니다.');state.csrf=await r.json();}
async function api(path,options={}){
  const method=options.method||'GET',headers={...(options.headers||{})};
  if(method!=='GET'){if(!state.csrf)await csrf();headers[state.csrf.headerName]=state.csrf.token;}
  if(options.body && !(options.body instanceof URLSearchParams) && !(options.body instanceof Blob) && !(options.body instanceof FormData)){headers['Content-Type']='application/json';options.body=JSON.stringify(options.body);}
  let response;try{response=await fetch('/api'+path,{...options,method,headers,cache:'no-store'});}catch(e){throw new Error('서버에 연결할 수 없습니다. 인터넷 연결과 PC 서버를 확인해주세요.');}
  const data=response.status===204?null:await response.json().catch(()=>null);
  if(!response.ok){if(response.status===401 && path!=='/auth/login'){showAuth();throw new Error('로그인이 필요합니다.');}throw new Error(data?.message || (response.status===403?'인증 시간이 지났습니다. 새로고침 후 다시 시도해주세요.':'요청을 처리하지 못했습니다.'));}
  return data;
}
function showAuth(){state.user=null;state.register=false;state.page='overview';state.index=0;state.goals=[];state.request++;$('#app-screen').hidden=true;$('#auth-screen').hidden=false;document.querySelectorAll('dialog[open]').forEach(d=>d.close());resetStatement();$('#name-label').hidden=true;$('#auth-form').elements.name.required=false;$('#auth-title').textContent='다시 만나 반가워요';$('#auth-subtitle').textContent='로그인하고 오늘의 기록을 이어가세요.';$('#auth-submit').textContent='로그인';$('#auth-toggle').textContent='처음 오셨나요? 회원가입';$('#auth-form').elements.password.autocomplete='current-password';for(const selector of ['#entry-list','#recent-list','#goals-list','#recurring-list','#coaching-list','#category-chart'])$(selector).replaceChildren();for(const selector of ['#expense-total','#income-total','#balance-total'])$(selector).textContent='0원';$('#pending-total').textContent='0건';$('#ai-text').textContent='';}
async function showApp(){state.user=await api('/auth/me');$('#user-name').textContent=state.user.name+' 님';$('#auth-screen').hidden=true;$('#app-screen').hidden=false;await csrf();const aiStatus=await api('/coaching/ai/status');$('#ai-explain').hidden=!aiStatus.available;document.getElementById("weekly-ai").hidden=!aiStatus.available;await navigate(state.page);}
async function busy(form,action,errorId){const b=form.querySelector('button[type=submit],button.primary');b.disabled=true;if(errorId)$(errorId).textContent='';try{await action();}catch(e){if(errorId)$(errorId).textContent=e.message;else notifyError(e);}finally{b.disabled=false;}}
$('#auth-toggle').addEventListener('click',()=>{state.register=!state.register;$('#name-label').hidden=!state.register;$('#auth-form').elements.name.required=state.register;$('#auth-title').textContent=state.register?'나의 기록을 시작해요':'다시 만나 반가워요';$('#auth-subtitle').textContent=state.register?'이메일과 10자 이상의 비밀번호로 가입하세요.':'로그인하고 오늘의 기록을 이어가세요.';$('#auth-submit').textContent=state.register?'가입하고 시작':'로그인';$('#auth-toggle').textContent=state.register?'이미 계정이 있나요? 로그인':'처음 오셨나요? 회원가입';$('#auth-form').elements.password.autocomplete=state.register?'new-password':'current-password';$('#auth-error').textContent='';});
$('#auth-form').addEventListener('submit',e=>{e.preventDefault();const f=e.target;busy(f,async()=>{await csrf();const email=f.elements.email.value,password=f.elements.password.value;if(state.register)await api('/auth/register',{method:'POST',body:{email,password,name:f.elements.name.value}});await api('/auth/login',{method:'POST',body:new URLSearchParams({username:email,password})});f.elements.password.value='';await showApp();},'#auth-error');});
async function logout(){await api('/auth/logout',{method:'POST'});state.csrf=null;showAuth();await csrf();}
$('#logout').addEventListener('click',()=>logout().catch(notifyError));
const mobileAccount=element('div',undefined,'mobile-account');mobileAccount.append(element('span','계정 관리'),button('로그아웃',logout,'link-button'));$('#statements').append(mobileAccount);
$('#month').value=monthNow();$('#today-label').textContent=new Intl.DateTimeFormat('ko-KR',{year:'numeric',month:'long',day:'numeric',weekday:'long'}).format(new Date());
for(const [code,name] of Object.entries(cats)){for(const selector of ['#category-filter','#entry-category','#recurring-category']){const option=element('option',name);option.value=code;$(selector).append(option);}}
async function navigate(page){state.page=page;document.querySelectorAll('.page-section').forEach(n=>n.hidden=n.id!==page);document.querySelectorAll('[data-page]').forEach(n=>n.classList.toggle('active',n.dataset.page===page));$('#page-title').textContent={overview:'한눈에 보기',ledger:'거래 내역',plans:'예산과 목표',statements:'거래내역서'}[page];await refresh();}
document.querySelectorAll('[data-page]').forEach(b=>b.addEventListener('click',()=>navigate(b.dataset.page).catch(notifyError)));
document.querySelectorAll('[data-go]').forEach(b=>b.addEventListener('click',()=>navigate(b.dataset.go).catch(notifyError)));
$('#month').addEventListener('change',()=>{state.index=0;refresh().catch(notifyError);});
$('#category-filter').addEventListener('change',()=>{state.index=0;loadLedger().catch(notifyError);});
$('#pending-filter').addEventListener('change',()=>{state.index=0;loadLedger().catch(notifyError);});
$('#previous').addEventListener('click',()=>{state.index=Math.max(0,state.index-1);loadLedger().catch(notifyError);});
$('#next').addEventListener('click',()=>{state.index++;loadLedger().catch(notifyError);});
async function refresh(){if(!state.user)return;document.getElementById('app-notice').hidden=true;if(state.page==='overview')await loadOverview();if(state.page==='ledger')await loadLedger();if(state.page==='plans')await loadPlans();if(state.page==='statements')await loadStatement();}
async function loadOverview(){await loadSettlement();const month=$('#month').value;const [summary,coach,recent]=await Promise.all([api('/summary?month='+month),api('/coaching?month='+month),api('/transactions?month='+month+'&size=5')]);$('#expense-total').textContent=won(summary.expense);$('#income-total').textContent=won(summary.income);$('#balance-total').textContent=won(summary.balance);$('#pending-total').textContent=summary.unsettled+'건';$('#budget-message').textContent=summary.budget===null?'나에게 맞는 한 달 예산을 정해보세요.':summary.remainingBudget<0?'예산보다 '+won(-summary.remainingBudget)+' 더 사용했어요.':'예산 '+won(summary.budget)+' 중 '+won(summary.remainingBudget)+' 남았어요.';const chart=$('#category-chart');chart.replaceChildren();const values=Object.entries(summary.categories).filter(([,v])=>v>0).sort((a,b)=>b[1]-a[1]);if(!values.length)empty(chart,'아직 지출 기록이 없어요','첫 기록을 추가하면 소비 구성을 볼 수 있어요.');for(const [code,value]of values){const row=element('div',undefined,'category-item'),head=element('div'),bar=document.createElement('progress');head.append(element('span',cats[code]||code),element('b',won(value)));bar.max=values.reduce((s,[,v])=>s+Number(v),0);bar.value=value;bar.setAttribute('aria-label',(cats[code]||code)+' 지출 비중');row.append(head,bar);chart.append(row);}$('#coaching-list').replaceChildren(...coach.messages.map(m=>element('li',m)));renderEntries($('#recent-list'),recent.items,false);}
function renderEntries(target,entries,editable){target.replaceChildren();if(!entries.length){empty(target,'아직 기록이 없어요','오른쪽 위 ‘내역 추가’로 첫 기록을 남겨보세요.');return;}for(const entry of entries){const row=element('div',undefined,'entry-row'),icon=element('div',entry.kind==='REFUND'?'↩':incoming(entry.kind)?'+':entry.kind==='TRANSFER'?'↔':'−','entry-icon'),copy=element('div',undefined,'entry-copy'),right=element('div',undefined,'row-right');copy.append(element('div',entry.merchant,'entry-name'),element('div',new Intl.DateTimeFormat('ko-KR',{month:'short',day:'numeric',hour:'2-digit',minute:'2-digit',timeZone:'Asia/Seoul'}).format(new Date(entry.occurredAt))+' · '+kinds[entry.kind]+' · '+(entry.institution?entry.institution+' · ':'')+cats[entry.category]+' · '+(entry.settled?'정산 완료':'미정산'),'entry-meta'));if(entry.duplicateSuspected)copy.append(element('div','중복 의심 · 기록 #'+entry.duplicateOfId+'와 비교해주세요','entry-meta'));if(entry.note)copy.append(element('div',entry.note,'entry-meta'));right.append(element('div',(incoming(entry.kind)?'+':'')+won(entry.amount),'entry-amount'+(incoming(entry.kind)?' income':'')));if(editable){const actions=element('div',undefined,'entry-actions');actions.append(button(entry.settled?'정산 취소':'정산',async()=>{await api('/transactions/'+entry.id+'/settlement',{method:'PATCH',body:{settled:!entry.settled}});await refresh();}),button('수정',()=>openEntry(entry)),button('삭제',async()=>{if(!confirm('이 내역을 삭제할까요?'))return;await api('/transactions/'+entry.id,{method:'DELETE'});await refresh();toast('삭제했습니다.');}));right.append(actions);}row.append(icon,copy,right);target.append(row);}}
async function loadLedger(){const id=++state.request;const query=new URLSearchParams({page:state.index,size:15});if($('#pending-filter').checked)query.set('unsettled','true');else query.set('month',$('#month').value);if($('#category-filter').value)query.set('category',$('#category-filter').value);const data=await api('/transactions?'+query);if(id!==state.request)return;state.totalPages=data.totalPages;if(!data.items.length&&state.index>0){state.index=Math.max(0,data.totalPages-1);return loadLedger();}renderEntries($('#entry-list'),data.items,true);$('#ledger-count').textContent='전체 '+data.totalElements+'건';$('#page-info').textContent=(data.totalPages?state.index+1:0)+' / '+data.totalPages;$('#previous').disabled=state.index===0;$('#next').disabled=state.index+1>=data.totalPages;}
function newEvent(){if(crypto.randomUUID)return crypto.randomUUID();return Array.from(crypto.getRandomValues(new Uint8Array(16)),b=>b.toString(16).padStart(2,'0')).join('');}
function openEntry(entry){const f=$('#entry-form');f.reset();$('#entry-error').textContent='';f.elements.id.value=entry?.id||'';f.elements.version.value=entry?.version??0;f.elements.kind.value=entry?.kind||'EXPENSE';f.elements.category.value=entry?.category||'OTHER';f.elements.amount.value=entry?.amount||'';f.elements.merchant.value=entry?.merchant||'';f.elements.note.value=entry?.note||'';f.elements.occurredAt.value=localTime(entry?.occurredAt||new Date());state.eventId=newEvent();$('#entry-title').textContent=entry?'기록 수정':'새 기록';$('#entry-dialog').showModal();}
$('#add-entry').addEventListener('click',()=>openEntry());
$('#entry-form').addEventListener('submit',e=>{e.preventDefault();const f=e.target;busy(f,async()=>{const body=Object.fromEntries(new FormData(f));body.amount=Number(body.amount);body.version=Number(body.version);body.occurredAt=new Date(body.occurredAt).toISOString();const id=body.id;delete body.id;if(!id){body.source='MANUAL';body.eventId=state.eventId;}await api('/transactions'+(id?'/'+id:''),{method:id?'PUT':'POST',body});$('#entry-dialog').close();await refresh();toast('기록을 저장했습니다.');},'#entry-error');});
document.querySelectorAll('[data-close]').forEach(b=>b.addEventListener('click',()=>document.getElementById(b.dataset.close).close()));
async function loadPlans(){const preferences=await api('/preferences');document.getElementById('settlement-form').elements.settlementTime.value=preferences.settlementTime;const [summary,goals,rules]=await Promise.all([api('/summary?month='+$('#month').value),api('/goals'),api('/recurring')]);$('#budget-form').elements.amount.value=summary.budget??'';state.goals=goals;const list=$('#goals-list');list.replaceChildren();if(!goals.length)empty(list,'작은 목표부터 시작해요','목표 금액과 날짜를 정해보세요.');for(const goal of goals){const card=element('div',undefined,'goal-card');const bar=document.createElement('progress');bar.max=Number(goal.targetAmount);bar.value=Math.min(Number(goal.savedAmount),bar.max);bar.setAttribute('aria-label',goal.title+' 달성도');card.append(element('h3',goal.title),element('p',won(goal.savedAmount)+' / '+won(goal.targetAmount)),bar,element('p',goal.targetDate+'까지'),element('strong',goal.completed?'목표 금액을 달성했어요!':'월 '+won(goal.monthlyRequired)+'씩 준비'));const actions=element('div',undefined,'button-row');actions.append(button('수정',()=>openGoal(goal)),button('삭제',async()=>{if(!confirm('이 목표를 삭제할까요?'))return;await api('/goals/'+goal.id,{method:'DELETE'});await loadPlans();}));card.append(actions);list.append(card);}const ruleList=$('#recurring-list');ruleList.replaceChildren();if(!rules.length)empty(ruleList,'등록된 고정 내역이 없어요','월세, 구독료, 월급처럼 반복되는 내역을 등록하세요.');for(const rule of rules){const card=element('div',undefined,'rule-card');card.append(element('h3',rule.merchant),element('p','매월 '+rule.dayOfMonth+'일 · '+kinds[rule.kind]+' '+won(rule.amount)+' · '+cats[rule.category]),button('중지',async()=>{if(!confirm('이 고정 내역을 중지할까요?'))return;await api('/recurring/'+rule.id,{method:'DELETE'});await loadPlans();}));ruleList.append(card);}}
$('#budget-form').addEventListener('submit',e=>{e.preventDefault();busy(e.target,async()=>{await api('/budgets/'+$('#month').value,{method:'PUT',body:{amount:Number(e.target.elements.amount.value)}});toast('예산을 저장했습니다.');});});
function openGoal(goal){const f=$('#goal-form');f.reset();$('#goal-error').textContent='';f.elements.id.value=goal?.id||'';f.elements.title.value=goal?.title||'';f.elements.targetAmount.value=goal?.targetAmount||'';f.elements.savedAmount.value=goal?.savedAmount||0;f.elements.targetDate.min=dateNow();f.elements.targetDate.value=goal?.targetDate||dateNow();$('#goal-dialog').showModal();}
$('#add-goal').addEventListener('click',()=>openGoal());
$('#goal-form').addEventListener('submit',e=>{e.preventDefault();const f=e.target;busy(f,async()=>{const body=Object.fromEntries(new FormData(f)),id=body.id;delete body.id;body.targetAmount=Number(body.targetAmount);body.savedAmount=Number(body.savedAmount);await api('/goals'+(id?'/'+id:''),{method:id?'PUT':'POST',body});$('#goal-dialog').close();await loadPlans();toast('목표를 저장했습니다.');},'#goal-error');});
$('#add-recurring').addEventListener('click',()=>{$('#recurring-form').reset();$('#recurring-form').elements.startsOn.value=dateNow();$('#recurring-error').textContent='';$('#recurring-dialog').showModal();});
$('#recurring-form').addEventListener('submit',e=>{e.preventDefault();const f=e.target;busy(f,async()=>{const body=Object.fromEntries(new FormData(f));body.amount=Number(body.amount);body.dayOfMonth=Number(body.dayOfMonth);await api('/recurring',{method:'POST',body});$('#recurring-dialog').close();await loadPlans();toast('고정 내역을 등록했습니다.');},'#recurring-error');});
$('#apply-recurring').addEventListener('click',async e=>{e.target.disabled=true;try{const result=await api('/recurring/apply?month='+$('#month').value,{method:'POST'});toast(result.added+'건을 반영했습니다.');await loadPlans();}catch(ex){notifyError(ex);}finally{e.target.disabled=false;}});
(async()=>{try{await csrf();await showApp();}catch(e){if(!e.message.includes('로그인'))$('#auth-error').textContent=e.message;showAuth();}})();
if('serviceWorker' in navigator && window.isSecureContext)navigator.serviceWorker.register('/sw.js').catch(()=>{});
$('#ai-explain').addEventListener('click',async e=>{if(!confirm('월 예산 상태, 수지 상태, 가장 큰 지출 항목과 기한 지난 미정산 여부를 이 서버의 로컬 AI로 해석할까요? 금액과 개별 거래는 전달하지 않습니다.'))return;e.target.disabled=true;try{const result=await api('/coaching/ai',{method:'POST',body:{consent:true,month:$('#month').value}});$('#ai-text').textContent=result.text;}catch(ex){notifyError(ex);}finally{e.target.disabled=false;}});
async function loadSettlement(){const info=await api('/settlement/status');const notice=$('#app-notice');notice.hidden=!info.due;notice.replaceChildren();if(info.due){notice.append(element('span','정산할 시간이에요. 이전 날짜 '+info.overdue+'건, 오늘 '+info.today+'건을 확인해주세요. '),button('미정산 보기',async()=>{$('#pending-filter').checked=true;state.index=0;await navigate('ledger');},'link-button'));}}
$('#settlement-form').addEventListener('submit',e=>{e.preventDefault();busy(e.target,async()=>{await api('/preferences',{method:'PUT',body:{settlementTime:e.target.elements.settlementTime.value}});toast('정산 시간을 저장했습니다.');});});setInterval(()=>{if(state.user&&state.page==='overview'&&document.visibilityState==='visible')loadSettlement().catch(()=>{});},60000);

function incoming(kind){return ['INCOME','REFUND','REMIT_IN','OWN_IN','SAVING_IN','INVESTMENT_IN'].includes(kind);}
for(const [code,label] of Object.entries(kinds)){
  const select=$('#entry-form').elements.kind;
  if(!Array.from(select.options).some(o=>o.value===code))select.add(new Option(label,code));
}
let previewDraft=null,weekRequest=0,uploadRequest=0;
const fileBox=$('#statement-file'),review=$('#review'),weekDate=$('#week-date'),goalSelect=$('#week-goal');
weekDate.value=weekDate.max=dateNow();
function resetStatement(){xlsxAlias.value="생활비";
  uploadRequest++;weekRequest++;previewDraft=null;review.hidden=true;fileBox.value='';resetExcel();
  for(const id of ['#statement-rows','#weekly-results','#weekly-feedback','#week-goal','#import-info'])$(id).replaceChildren();
  $('#weekly-ai').disabled=true;
}
function clearDraft(){
  uploadRequest++;previewDraft=null;review.hidden=true;$('#statement-rows').replaceChildren();$('#import-info').textContent='';
}
const unlock=$('#xlsx-unlock'),xlsxAlias=$('#xlsx-alias'),xlsxFields=$('#xlsx-fields');
function resetExcel(){unlock.value='';xlsxFields.hidden=true;}
fileBox.onchange=()=>{
  clearDraft();resetExcel();
  xlsxFields.hidden=!fileBox.files[0]?.name.toLowerCase().endsWith('.xlsx');
};
xlsxAlias.oninput=clearDraft;
$('#discard').onclick=()=>{clearDraft();fileBox.value='';resetExcel();};
function field(parent,title,value,type,choices){
  const label=element('label',title),input=element(choices?'select':'input');
  if(choices)for(const [key,text] of Object.entries(choices))input.add(new Option(text,key));
  else input.type=type;
  input.value=value;input.required=true;label.append(input);parent.append(label);return input;
}
function reviewRow(row,duplicate){
  const card=element('div',undefined,'statement-row'),toggle=element('input');
  toggle.type='checkbox';toggle.checked=!duplicate;toggle.disabled=duplicate;
  const label=element('label',row.line+'행 · '+row.institution+' · '+(row.direction==='REVIEW'?'입출금 확인 필요':row.direction==='IN'?'입금':'출금')+(duplicate?' · 중복 제외':''));
  label.prepend(toggle);card.append(label);
  const time=field(card,'거래 일시 (한국)',row.time,'datetime-local');time.step=1;
  const merchant=field(card,'거래처',row.merchant,'text');merchant.maxLength=100;
  const amount=field(card,'금액 (원)',row.amount,'number');amount.min=1;amount.max=999999999999;
  const unknown=row.direction==='REVIEW';
  const options=Object.fromEntries(Object.entries(kinds).filter(([k])=>k!=='TRANSFER'&&(unknown||incoming(k)===(row.direction==='IN'))));
  if(unknown)options['']='유형을 선택하세요';
  const kind=field(card,'거래 유형',row.kind,null,options),category=field(card,'분류',row.category,null,cats);
  toggle.onchange=()=>{for(const f of [time,merchant,amount,kind,category])f.disabled=!toggle.checked;};
  toggle.onchange();$('#statement-rows').append(card);
  return ()=>toggle.checked?{...row,direction:incoming(kind.value)?"IN":"OUT",time:time.value,merchant:merchant.value,amount:amount.value,kind:kind.value,category:category.value}:null;
}
$('#preview').onclick=async e=>{
  clearDraft();const id=uploadRequest,file=fileBox.files[0],b=e.currentTarget;
  const excel=file?.name.toLowerCase().endsWith('.xlsx');
  if(!file||(!excel&&!file.name.toLowerCase().endsWith('.csv'))||!file.size||file.size>(excel?2097152:524288))return toast('토스 XLSX 2 MiB 이하 또는 CSV 512 KiB 이하를 선택하세요.');
  if(excel&&!xlsxAlias.value.trim())return toast('계좌 별칭을 입력하세요.');
  b.disabled=true;
  try{
    let options={method:'POST',headers:{'Content-Type':'text/csv'},body:file};
    if(excel){
      const body=new FormData();
      body.append('unlock',new Blob([unlock.value],{type:'application/octet-stream'}),'unlock');
      unlock.value='';
      $('#import-info').textContent='엑셀 파일을 읽고 있어요…';
      const bytes=await file.arrayBuffer().catch(()=>null);
      if(id!==uploadRequest)return;
      if(!bytes||bytes.byteLength!==file.size)throw new Error('파일을 읽지 못했어요. 파일 앱의 ‘나의 iPhone’에 저장한 뒤 다시 선택하세요.');
      body.append('file',new Blob([bytes],{type:'application/octet-stream'}),'statement.xlsx');
      body.append('alias',new Blob([xlsxAlias.value.trim()],{type:'text/plain;charset=UTF-8'}),'alias');
      options={method:'POST',body};
      $('#import-info').textContent='거래내역을 확인하고 있어요…';
    }
    const data=await api('/statements/preview',options);
    if(id!==uploadRequest)return;
    const rows=data.rows.map(row=>reviewRow(row,data.duplicates.includes(row.line)));
    previewDraft={id:data.id,rows};
    $('#import-info').textContent='총 '+rows.length+'건 · 중복 '+data.duplicates.length+'건 제외 · 저장 전 분류를 확인하세요. 미리보기는 15분간 유효합니다.';
    review.hidden=false;review.querySelector('[type=submit]').disabled=rows.length===data.duplicates.length;
  }catch(err){$('#import-info').textContent=err.message;}finally{b.disabled=false;}
};
review.onsubmit=async e=>{
  e.preventDefault();if(!previewDraft)return;
  const rows=previewDraft.rows.map(read=>read()).filter(Boolean),id=uploadRequest;
  if(!rows.length)return toast('저장할 거래를 선택하세요.');
  if(!confirm(rows.length+'건을 저장할까요?'))return;
  const b=review.querySelector('[type=submit]');b.disabled=true;
  try{
    const result=await api('/statements/confirm',{method:'POST',body:{id:previewDraft.id,confirmed:true,rows}});
    if(id!==uploadRequest)return;
    clearDraft();fileBox.value='';resetExcel();weekDate.value=rows.map(r=>r.time.slice(0,10)).sort().pop();
    $('#import-info').textContent=result.added+'건 저장 · 추가 중복 '+result.duplicates+'건 제외';
    await loadWeek();
  }catch(err){notifyError(err);}finally{b.disabled=false;}
};
async function loadStatement(){
  const owner=state.user,goals=await api('/goals'),old=goalSelect.value;
  if(owner!==state.user)return;
  goalSelect.replaceChildren(new Option('목표 없이 조회',''));
  for(const g of goals)goalSelect.add(new Option(g.title+' · '+won(g.savedAmount)+' / '+won(g.targetAmount),g.id));
  goalSelect.value=goals.some(g=>String(g.id)===old)?old:(goals[0]?.id||'');
  await loadWeek();
}
async function loadWeek(){
  const id=++weekRequest,out=$('#weekly-results');
  $('#weekly-feedback').textContent='';$('#weekly-ai').disabled=true;out.replaceChildren();
  if(!weekDate.value)return;
  const query=new URLSearchParams({date:weekDate.value});if(goalSelect.value)query.set('goalId',goalSelect.value);
  const r=await api('/weekly?'+query);if(id!==weekRequest)return;
  const line=text=>out.append(element('p',text));
  line(r.start+' ~ '+r.end+' · '+r.records+'건');
  const grid=element('div',undefined,'week-summary');
  for(const [key,value] of [['총수입',r.income],['순지출',r.expense],['순자산 변화 추정',r.net]]){
    const card=element('div',key);card.append(element('strong',won(value)));grid.append(card);
  }
  out.append(grid);
  line(r.change===null?'전주 비교 자료가 없습니다.':'전주 같은 기간 대비 순지출 변화 '+(r.change>0?'+':'')+won(r.change));
  if(r.records){
    line(Object.entries(r.categories).map(([k,v])=>cats[k]+' '+won(v)).join(' · '));
    line('반복 결제처 '+r.repeatedMerchants+'곳 · 선택 지출 점검 후보 '+(r.review.map(k=>cats[k]).join(', ')||'없음'));
  }
  const p=r.plan;
  if(p){
    line(p.status+' · 목표까지 '+won(p.remaining)+' · 남은 기간 '+p.weeks+'주');
    if(p.required!=null){
      line('주간 필요 저축 '+won(p.required)+' · 부족액 '+won(p.shortfall)+' · 다음 주 권장 소비 한도 '+won(p.limit));
      line('매주 순지출을 10% 줄이면 주 '+won(p.potentialCut)+' 절감 · 기한 내 예상 부족액 '+won(p.projectedGap)+' → '+won(p.reducedGap));
      $('#weekly-ai').disabled=false;
    }
  }
  line(r.advice);
}
for(const control of [weekDate,goalSelect])control.onchange=()=>loadWeek().catch(notifyError);
$('#weekly-ai').onclick=async e=>{
  if(!confirm('거래처와 금액을 제외한 목표 진행 상태와 소비 경향을 로컬 AI로 해석할까요?'))return;
  const id=weekRequest,b=e.currentTarget;b.disabled=true;
  try{
    const r=await api('/weekly/coach',{method:'POST',body:{date:weekDate.value,goalId:goalSelect.value,consent:true}});
    if(id===weekRequest)$('#weekly-feedback').textContent=(r.mode==='LOCAL_AI'?'로컬 AI · ':'기록 기반 · ')+r.text;
  }catch(err){notifyError(err);}finally{if(id===weekRequest)b.disabled=false;}
};
