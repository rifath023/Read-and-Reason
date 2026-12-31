/* My Vocabulary: select a word to save or look it up; list, details and practice. Stored in this browser. */
(()=>{
const KEY='rr_words', $=document.getElementById('main');
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const all=()=>{try{return JSON.parse(localStorage.getItem(KEY)||'[]')}catch{return[]}};
const write=list=>{try{localStorage.setItem(KEY,JSON.stringify(list));return true}catch{toast('This browser is not allowing words to be saved.');return false}};
const find=w=>all().find(x=>x.word===w);
const patch=(w,change)=>write(all().map(x=>x.word===w?{...x,...change}:x));
const clean=s=>{const w=String(s||'').trim().replace(/^[^A-Za-z]+|[^A-Za-z]+$/g,'').replace(/’/g,"'");return /^[A-Za-z][A-Za-z'-]{0,39}$/.test(w)?w.toLowerCase():''};
const shuffle=a=>{a=[...a];for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]]}return a};
const re=w=>new RegExp('\\b'+w.replace(/[.*+?^${}()|[\]\\]/g,'\\$&')+'\\b','i');

async function getJson(url){const c=new AbortController(),t=setTimeout(()=>c.abort(),9000);try{const r=await fetch(url,{signal:c.signal});return r.ok?await r.json():null}catch{return null}finally{clearTimeout(t)}}
/* article word list first, then a free dictionary (English) and MyMemory (Bengali) */
async function lookup(word,ctx){
  const known=(ctx.vocabulary||[]).find(v=>String(v.word).toLowerCase()===word)||{};
  const d={word,meaning:known.meaning||'',bengali:known.bengali||'',pronunciation:known.pronunciation||'',pos:'',example:ctx.sentence||known.original||known.example||''};
  const stems=[word,word.replace(/ies$/,'y'),word.replace(/s$/,''),word.replace(/ed$/,''),word.replace(/d$/,''),word.replace(/ing$/,'')];
  for(const s of [...new Set(stems)]){
    const r=await getJson('https://api.dictionaryapi.dev/api/v2/entries/en/'+encodeURIComponent(s));
    const e=Array.isArray(r)&&r[0];if(!e)continue;
    const m=e.meanings?.[0]||{},def=m.definitions?.[0]||{};
    d.meaning||=def.definition||'';d.pos=m.partOfSpeech||'';
    d.pronunciation||=e.phonetic||e.phonetics?.find(p=>p.text)?.text||'';
    d.example||=(e.meanings||[]).flatMap(x=>x.definitions||[]).find(x=>x.example)?.example||'';
    break;
  }
  if(!d.bengali){const r=await getJson('https://api.mymemory.translated.net/get?langpair=en|bn&q='+encodeURIComponent(word));
    const t=r?.responseData?.translatedText;if(r&&+r.responseStatus===200&&/[\u0980-\u09FF]/.test(t))d.bengali=t}
  return d;
}
function save(d,ctx){
  const old=find(d.word),entry={...d,title:ctx.title||'',source:ctx.source||'',saved:old?.saved||new Date().toISOString(),learned:old?.learned||false};
  return write([entry,...all().filter(x=>x.word!==d.word)]);
}
async function saveWord(word,ctx){
  if(find(word))return toast(`"${word}" is already in My Vocabulary.`);
  const bare={word,meaning:'',bengali:'',pronunciation:'',pos:'',example:ctx.sentence||''};
  if(!save(bare,ctx))return;           // saved at once, details follow
  toast(`Saved "${word}".`);
  const d=await lookup(word,ctx),now=find(word);
  if(now){patch(word,Object.fromEntries(Object.entries(d).filter(([k,v])=>v&&(!now[k]||k==='example'))));if(location.hash==='#/vocab')list()}
}

/* ---------- selection popup ---------- */
const pop=document.createElement('div');pop.className='wordpop';pop.hidden=true;
pop.innerHTML='<button data-a="save">＋ Save Word</button><button data-a="mean">Meaning</button>';
const sheet=document.createElement('div');sheet.className='sheet';sheet.hidden=true;
const note=document.createElement('div');note.className='toast';note.hidden=true;note.setAttribute('role','status');
document.body.append(pop,sheet,note);
let picked='',ctx={},timer,noteTimer;
function toast(t){note.textContent=t;note.hidden=false;clearTimeout(noteTimer);noteTimer=setTimeout(()=>note.hidden=true,2500)}
function sentenceAround(sel,word){
  const block=sel.anchorNode.parentElement.closest('p,h1,h3,li,blockquote,legend,label,div');
  const s=(block?.textContent||'').split(/(?<=[.!?])\s+/).find(x=>re(word).test(x))||'';
  return s.trim().slice(0,300);
}
document.addEventListener('selectionchange',()=>{clearTimeout(timer);timer=setTimeout(()=>{
  const sel=getSelection(),word=sel.rangeCount&&!sel.isCollapsed?clean(sel.toString()):'';
  if(!word||!$.contains(sel.anchorNode)||document.activeElement?.matches('input,select,textarea')){pop.hidden=true;return}
  picked=word;const a=window.rrArticle||{};
  ctx={title:a.title,source:a.source,vocabulary:a.vocabulary,sentence:sentenceAround(sel,word)};
  const r=sel.getRangeAt(0).getBoundingClientRect();pop.hidden=false;
  pop.style.left=Math.max(8,Math.min(r.left+r.width/2-pop.offsetWidth/2,innerWidth-pop.offsetWidth-8))+'px';
  pop.style.top=Math.min(r.bottom+12,innerHeight-pop.offsetHeight-90)+'px';   // below the phone's own copy menu
},250)});
addEventListener('scroll',()=>pop.hidden=true,{passive:true});
pop.addEventListener('pointerdown',e=>e.preventDefault());                    // keep the selection
pop.onclick=async e=>{
  const act=e.target.dataset.a;if(!act)return;const word=picked,c=ctx;pop.hidden=true;getSelection().removeAllRanges();
  if(act==='save')return saveWord(word,c);
  show(`<h3>${esc(word)}</h3><p>Looking up…</p>`);
  const d=find(word)||await lookup(word,c);
  if(sheet.hidden)return;
  show(`${details(d)}<button class="primary wide" id="keep">${find(word)?'Already saved':'＋ Save Word'}</button>`);
  const k=sheet.querySelector('#keep');k.disabled=!!find(word);
  k.onclick=()=>{if(save(d,c)){k.disabled=true;k.textContent='Saved'}};
};
function show(html){sheet.innerHTML=`<div class="card" role="dialog" aria-modal="true"><button class="x" aria-label="Close">✕</button>${html}</div>`;sheet.hidden=false;sheet.querySelector('.x').onclick=()=>sheet.hidden=true}
sheet.onclick=e=>{if(e.target===sheet)sheet.hidden=true};
addEventListener('hashchange',()=>{sheet.hidden=pop.hidden=true});

const details=d=>`<h3>${esc(d.word)} <span class="meta">${esc(d.pronunciation)} ${d.pos?'· '+esc(d.pos):''}</span></h3>
<p>${esc(d.meaning)||'<span class="meta">No English meaning found.</span>'}</p>${d.bengali?`<p lang="bn">${esc(d.bengali)}</p>`:''}
${d.example?`<blockquote>${esc(d.example)}</blockquote>`:''}
${d.title?`<p class="meta">From: ${esc(d.title)} — ${esc(d.source)}</p>`:''}${d.saved?`<p class="meta">Saved ${esc(new Date(d.saved).toLocaleDateString('en-GB'))}</p>`:''}`;

/* ---------- My Vocabulary page ---------- */
let query='',filter='all';
function list(){
  $.innerHTML=`<div class="card"><h1>🔤 My Vocabulary</h1><span class="meta">Saved only in this browser. Select a word anywhere in the app to add it.</span>
  <form class="row2" id="add"><input id="new" placeholder="Or type a word to add" autocomplete="off" aria-label="Word to add"><button class="primary">Add</button></form>
  <p><a class="btn primary" href="#/wordquiz">🎯 Practise my words</a> <a class="btn" href="#/articlewords">Article words</a></p></div>
  <div class="filters"><input id="q" type="search" placeholder="Search words" aria-label="Search words" value="${esc(query)}">
  <select id="f" aria-label="Filter">${[['all','All'],['learning','Learning'],['learned','Learned']].map(([v,t])=>`<option value="${v}" ${v===filter?'selected':''}>${t}</option>`).join('')}</select></div><div id="words"></div>`;
  const box=$.querySelector('#words');
  const draw=()=>{const q=query.trim().toLowerCase();
    const shown=all().filter(w=>(filter==='all'||(filter==='learned')===w.learned)&&(!q||(w.word+' '+w.meaning+' '+w.bengali).toLowerCase().includes(q)));
    box.innerHTML=shown.map(w=>`<details class="card" data-w="${esc(w.word)}"><summary>${w.learned?'✅ ':''}${esc(w.word)} <span class="meta">${esc(w.meaning.slice(0,60))}</span></summary>${details(w)}
      <button data-a="learn">${w.learned?'Mark as not learned':'Mark as learned'}</button> <button data-a="edit">Edit meaning</button> <button data-a="del">Delete</button></details>`).join('')
      ||`<div class="card">${all().length?'No words match.':'No saved words yet.'}</div>`};
  box.onclick=e=>{const a=e.target.dataset.a;if(!a)return;const w=e.target.closest('[data-w]').dataset.w,d=find(w);
    if(a==='learn')patch(w,{learned:!d.learned});
    if(a==='del'){if(!confirm(`Delete "${w}"?`))return;write(all().filter(x=>x.word!==w))}
    if(a==='edit'){const m=prompt('English meaning',d.meaning);if(m===null)return;const b=prompt('Bengali meaning',d.bengali);patch(w,{meaning:m.trim(),bengali:(b??d.bengali).trim()})}
    draw()};
  $.querySelector('#q').oninput=e=>{query=e.target.value;draw()};
  $.querySelector('#f').onchange=e=>{filter=e.target.value;draw()};
  $.querySelector('#add').onsubmit=e=>{e.preventDefault();const w=clean($.querySelector('#new').value);if(!w)return toast('Type one English word.');$.querySelector('#new').value='';saveWord(w,{}).then(draw);draw()};
  draw();
}

/* ---------- practice ---------- */
function practice(){
  const words=all(),withMeaning=words.filter(w=>w.meaning),withBlank=words.filter(w=>w.example&&re(w.word).test(w.example));
  const enough=new Set(withMeaning.map(w=>w.meaning)).size>=4;
  $.innerHTML=`<div class="card"><h1>🎯 Practise my words</h1>
  <button class="wide" data-m="mcq" ${enough?'':'disabled'}>Multiple choice</button><p></p>
  <button class="wide" data-m="match" ${enough?'':'disabled'}>Meaning matching</button><p></p>
  <button class="wide" data-m="blank" ${words.length>=4&&withBlank.length?'':'disabled'}>Fill in the blanks</button>
  <p class="meta">Multiple choice and matching need 4 saved words with meanings. Fill in the blanks needs 4 words, and uses those with an example sentence.</p>
  <a href="#/vocab">← My Vocabulary</a></div>`;
  $.querySelectorAll('[data-m]').forEach(b=>b.onclick=()=>run(b.dataset.m));
  function run(mode){
    let items,answers,choices;
    if(mode==='match'){items=[];const seen=new Set();for(const w of shuffle(withMeaning))if(!seen.has(w.meaning)&&items.length<5){seen.add(w.meaning);items.push(w)}
      const m=shuffle(items.map(w=>w.meaning));answers=items.map(w=>w.meaning);choices=items.map(()=>m)}
    else{items=shuffle(mode==='mcq'?withMeaning:withBlank).slice(0,10);const key=mode==='mcq'?'meaning':'word';
      answers=items.map(w=>w[key]);choices=items.map(w=>shuffle([w[key],...shuffle([...new Set((mode==='mcq'?withMeaning:words).map(x=>x[key]))].filter(x=>x!==w[key])).slice(0,3)]))}
    $.innerHTML=`<form>${items.map((w,i)=>`<div class="card"><b>${i+1}. ${mode==='blank'?esc(w.example.replace(re(w.word),'_____')):mode==='mcq'?`What does “${esc(w.word)}” mean?`:esc(w.word)}</b>
      ${mode==='match'?`<select name="q${i}" required><option value="">Choose the meaning</option>${choices[i].map((c,j)=>`<option value="${j}">${esc(c)}</option>`).join('')}</select>`
      :choices[i].map((c,j)=>`<label><input type="radio" name="q${i}" value="${j}" required><span>${esc(c)}</span></label>`).join('')}<div class="why"></div></div>`).join('')}
      <button class="primary wide">Check answers</button></form><p><button class="wide" id="back">Back to practice</button></p>`;
    const f=$.querySelector('form');scrollTo(0,0);
    $.querySelector('#back').onclick=practice;
    f.onsubmit=e=>{e.preventDefault();let score=0;items.forEach((w,i)=>{const ok=choices[i][+new FormData(f).get('q'+i)]===answers[i];score+=ok;
      f.children[i].classList.add(ok?'good':'bad');f.children[i].querySelector('.why').innerHTML=ok?'<b>Correct.</b>':`<b>Not correct.</b> Answer: ${esc(answers[i])}`});
      f.querySelector('button').outerHTML=`<div class="card score"><h2>Score: ${score} / ${items.length}</h2></div>`;f.querySelectorAll('input,select').forEach(x=>x.disabled=true);f.lastElementChild.scrollIntoView()};
  }
}
window.Vocab={list,practice};
})();
