/* Production data seam. The browser design demo is never a user database. */
const listDefaults=['Просмотрено','В планах','Отложено','Брошено'];
const providerNames=['shikimori.io','shikimori.one'];
const statuses={ongoing:'Онгоинг',anons:'Анонс',released:'Вышло'};
const kindNames={tv:'TV',ova:'OVA',movie:'Фильм',ona:'ONA',special:'Спецвыпуск',tv_special:'TV-спецвыпуск',music:'Клип',cm:'Реклама',pv:'Промо'};
const filterIds=['air','genre','kind','year'];
let genreLookUp=[],live={key:'',ids:[],page:1,more:false,working:false,error:false,round:0}, searchDelay;
let detailRound=0, detailDirty=false, listFilter='', openCollection='';
const detailLoaded=new Set();
function providers(){return providerNames.includes(settings.host)?settings.host:providerNames[0]}
function persistRecords(list) {
 const base=list.filter(i=>i.list!=null||hiddenIds.has(i.id)||i.alias||i.score!=null||(i.personal||[]).length||(i.collections||[]).length);
 const keep=new Set(base.flatMap(i=>[i.id,...(i.related||[])]));
 return list.filter(i=>keep.has(i.id));
}
function textLimit(value,n=300){return typeof value==='string'?value.trim().slice(0,n):''}
function titleFrom(input) {
 if(!input||!/^[1-9]\d{0,8}$/.test(String(input.id))||input.rating==='rx')return null;
 const id='s'+input.id, previous=items.find(r=>r.id===id);
 const orig=textLimit(input.japanese)||textLimit(input.name);
 const title=textLimit(input.russian)||orig;
 if(!title)return null;
 const year=Number(input.airedOn?.year);
 const j={
   ...(previous||{}),id,title,original:orig||title,romaji:textLimit(input.name),
   year:Number.isInteger(year)&&year>1907&&year<2200?year:'—',
   kind:kindNames[input.kind]||'Другое',providerKind:textLimit(input.kind,30),
   status:statuses[input.status]||'Статус неизвестен',apiStatus:textLimit(input.status,30),
   tags:(Array.isArray(input.genres)?input.genres:[]).slice(0,20).map(g=>textLimit(g.russian||g.name,55)).filter(Boolean),
   tagIds:(Array.isArray(input.genres)?input.genres:[]).map(g=>String(g.id)),
   cover:textLimit(input.poster?.originalUrl,390),list:previous?.list??null,
   collections:previous?.collections||[],personal:previous?.personal||[],a:0,
   desc:previous?.desc||''
 };
 if(typeof input.description==='string')j.desc=textLimit(input.description.replace(/\[\/?[^\]\n]{1,140}\]/g,''),10000);
 if (input.episodes)j.episodes=+input.episodes;
 if (input.duration)j.duration=+input.duration;
 if(Array.isArray(input.related))j.related=input.related.slice(0,40).map(x=>titleFrom(x.anime)?.id).filter(x=>x&&x!==id);
 setCover(j);
 if(previous)Object.assign(previous,j);
 else items.push(j);
 return previous||j;
}
function setCover(i){
 if(!i.cover)return;
 try {
   const url=new URL(i.cover);
   if(url.protocol!=='https:'||url.password||url.username)return;
   covers[i.id]='/poster?src='+encodeURIComponent(url.href).replace(/[!'()*]/g,c=>'%'+c.charCodeAt(0).toString(16).toUpperCase());
 } catch {}
}
async function providerData(path,args={},signal) {
 const q=new URLSearchParams({...args,host:providers()});
 const res=await fetch(path+'?'+q,{cache:'no-store',signal});
 if(!res.ok)throw new Error('offline');
 const data=await res.json();
 if(data.errors?.length)throw new Error('query');
 return data;
}
function catalogArgs(){
 const f=state.filters;
 return {status:state.cat==='ongoing'?'ongoing':state.cat==='announced'?'anons':f.air,
   genre:f.genre,kind:f.kind,year:f.year,q:state.cat==='search'?state.query.trim().slice(0,120):''};
}
function localMatch(i,a){
 return (!a.status||i.apiStatus===a.status)&&(!a.genre||i.tagIds?.includes(a.genre))&&
   (!a.kind||i.providerKind===a.kind)&&(!a.year||String(i.year)===a.year)&&(!a.q||
   [i.title,i.original,i.romaji,shown(i)].some(t=>t?.toLowerCase().includes(a.q.toLowerCase())));
}
function paintCatalog(){
 const results=document.querySelector('#results');if(!results)return;
 const rows=live.error?vis().filter(i=>localMatch(i,catalogArgs())):live.ids.map(id=>items.find(i=>i.id===id)).filter(i=>i&&!hiddenIds.has(i.id));
 const msg=live.error?'<p class="empty">Каталог недоступен. Ниже сохранённые результаты, если они есть. <button class="paperButton" type="button" data-retry="true">Повторить</button></p>':'';
 results.innerHTML=msg+(rows.map(row).join('')||(!live.working&&!live.error?empty:''))+
   (live.working?'<p class="empty" role="status">Загружаем…</p>':live.more?'<button class="paperButton wide" type="button" data-more-catalog="true">Показать ещё</button>':'');
}
function findLive(force=false){
 if(state.page!=='home')return;
 document.querySelector('.searchArea').dataset.catalog=state.cat;
 for(const b of document.querySelectorAll('[data-catalog-tab]'))b.setAttribute('aria-pressed',String(b.dataset.catalogTab===state.cat));
 const key=JSON.stringify([providers(),state.cat,catalogArgs()]);
 if(!force&&live.key===key){paintCatalog();return}
 clearTimeout(searchDelay);
 live={key,ids:[],page:1,more:false,working:true,error:false,round:live.round+1};
 paintCatalog();
 const round=live.round;
 searchDelay=setTimeout(()=>loadPage(1,round),state.cat==='search'?300:25);
}
async function loadPage(page,round=live.round){
 if(round!==live.round)return;
 const args={...catalogArgs(),page:String(page)};
 live.working=true;
 paintCatalog();
 try{
   const json=await providerData('/catalog',args);
   if(round!==live.round)return;
   const source=json.data?.animes;
   if(!Array.isArray(source))throw new Error('schema');
   const found=source.map(titleFrom).filter(Boolean);
   // A local rename remains searchable even though it is not sent to the provider.
   if(page===1&&args.q)found.unshift(...vis().filter(i=>i.alias&&localMatch(i,args)));
   live.ids=[...new Set((page===1?[]:live.ids).concat(found.map(i=>i.id)))];
   live.page=page;live.more=source.length===18;
 }catch(error){if(round===live.round)live.error=true}
 finally {if(round===live.round){live.working=false;if(state.page==='home')paintCatalog()}}
}
async function loadGenres(force=false){
 if(genreLookUp.length&&!force)return;
 try{
  const result=await providerData('/genres');
  if(!Array.isArray(result))return;
  genreLookUp=result.filter(g=>String(g.entry_type).toLowerCase()==='anime'&&/^[1-9]\d{0,3}$/.test(String(g.id)))
  .map(g=>({id:String(g.id),name:textLimit(g.russian||g.name,55)})).filter(g=>g.name).sort((a,b)=>a.name.localeCompare(b.name,'ru'));
  put('catalog-genres',genreLookUp);
  fillGenres();
 }catch {}
}
function fillGenres(){
 const g=document.querySelector('#genre');if(!g)return;
 const results=genreLookUp.length?genreLookUp:[{id:'4',name:'Комедия'},{id:'8',name:'Драма'},{id:'10',name:'Фэнтези'},{id:'24',name:'Фантастика'},{id:'22',name:'Романтика'}];
 g.innerHTML='<option value="">Жанры</option>'+results.map(x=>'<option value="'+esc(x.id)+'">'+esc(x.name)+'</option>').join('');
 g.value=state.filters.genre;
 const year=document.querySelector('#year');if(year){
  const latest=new Date().getFullYear()+3;
  year.innerHTML='<option value="">Год</option>'+Array.from({length:latest-1907+1},(_,i)=>latest-i).map(n=>'<option>'+n+'</option>').join('');
  year.value=state.filters.year;
 }
}
async function refreshDetail(){
 if(state.page!=='detail'||detailLoaded.has(state.id))return;
 const id=state.id, round=++detailRound;
 if(!/^s[1-9]\d{0,8}$/.test(id))return;
 try {
  const d=await providerData('/details',{id:id.slice(1)});
  if(d.data?.animes?.[0])titleFrom(d.data.animes[0]);
  detailLoaded.add(id);
  put(keyItems,items);
  if(round===detailRound&&state.page==='detail'&&state.id===id&&!detailDirty){
   const scroll=window.scrollY, wasOpen=root.querySelector('details')?.open;
   root.innerHTML=detail();
   if(wasOpen&&root.querySelector('details'))root.querySelector('details').open=true;
   scrollTo(0,scroll);
  }
 }catch {}
}
function nativeOptions(){
 return '<button class="setting" data-page="collection"><span>Коллекции</span><span>↗</span></button>'+
 '<label class="setting">Источник каталога <select id="apiHost">'+providerNames.map(h=>'<option '+(providers()===h?'selected':'')+'>'+h+'</option>').join('')+'</select></label>'+
 '<button class="setting" type="button" data-connection="true"><span>Проверить подключение</span><span>↗</span></button>'+
 '<label class="setting">Тема <select id="theme"><option value="dark" '+(settings.theme!=='contrast'?'selected':'')+'>Графит</option><option value="contrast" '+(settings.theme==='contrast'?'selected':'')+'>Чёрная</option></select></label>'+
 '<label class="setting">Размер текста <select id="size"><option value="normal" '+(settings.size!=='large'?'selected':'')+'>Обычный</option><option value="large" '+(settings.size==='large'?'selected':'')+'>Крупный</option></select></label>'+
 '<label class="setting">Обложки <select id="layout"><option value="left" '+(settings.layout!=='right'?'selected':'')+'>Слева</option><option value="right" '+(settings.layout==='right'?'selected':'')+'>Справа</option></select></label>'+
 '<details class="recordExtra"><summary>Названия списков</summary>'+listDefaults.map((n,j)=>'<label class="setting">'+n+' <input maxlength="24" data-list-label="'+j+'" placeholder="'+n+'" value="'+esc(labels[j])+'"></label>').join('')+'</details>';
}
function applyStyle(){
 document.documentElement.dataset.theme=settings.theme||'dark';
 document.documentElement.dataset.size=settings.size||'normal';
 document.documentElement.dataset.layout=settings.layout||'left';
}
const named=(k)=>Array.isArray(settings[k])?settings[k]:[];
function storeSettings(){put(keySettings,settings)}
function libraryFilter(item){
 if(!listFilter)return true;
 const key=listFilter.slice(2);
 return listFilter.startsWith('c:')?(item.collections||[]).includes(key):
 listFilter.startsWith('g:')?(item.personal||[]).includes(key):(item.tags||[]).includes(key);
}
function filterSelector(){
 const groups=[['Жанры', [...new Set(vis().filter(i=>i.list===state.tab).flatMap(i=>i.tags||[]))].map(x=>'t:'+x)],
 ['Личные жанры',named('personal').map(x=>'g:'+x)],['Коллекции',named('collections').map(x=>'c:'+x)]];
 return '<select aria-label="Фильтр списка" id="listFilter"><option value="">Все тайтлы</option>'+groups.map(([label,rows])=>'<optgroup label="'+label+'">'+rows.map(x=>'<option value="'+esc(x)+'" '+(listFilter===x?'selected':'')+'>'+esc(x.slice(2))+'</option>').join('')+'</optgroup>').join('')+'</select>';
}
function groupedEditor(i){
 return [['collections','Коллекции'],['personal','Личные жанры']].map(([key,title])=>'<fieldset class="personalFields"><legend>'+title+'</legend>'
 +(key==='personal'?'<input id="personalSearch" type="search" aria-label="Поиск личного жанра" placeholder="Найти жанр">':'')
 +named(key).map(n=>'<label class="personalChoice" data-genre-entry="'+esc(n.toLowerCase())+'"><input type="checkbox" name="'+key+'" value="'+esc(n)+'" '+((i[key]||[]).includes(n)?'checked':'')+'> '+esc(n)+'</label>').join('')
 +'<label class="field">'+(key==='personal'?'Новый жанр':'Новая коллекция')+' <input type="text" name="new_'+key+'" maxlength="44" placeholder="Название"></label></fieldset>').join('');
}
function updateLabels(form,i){
 for(const key of ['collections','personal']){
  if(!form.has('new_'+key))continue;
  const chosen=form.getAll(key).map(String).filter(x=>named(key).includes(x));
  const typed=textLimit(form.get('new_'+key),44);
  if(typed){
   const existing=named(key).find(n=>n.toLowerCase()===typed.toLowerCase());
   if(!existing){settings[key]=named(key).concat(typed);chosen.push(typed)}
   else if(!chosen.includes(existing))chosen.push(existing);
  }
  i[key]=chosen;
 }
 storeSettings();
}
function collectionPage(){
 const list=named('collections');
 const title=openCollection||'Коллекции';
 return '<button class="back" data-page="'+(openCollection?'collection':'lists')+'">← Назад</button><h1 class="title">'+esc(title)+'</h1>'+
 (openCollection ?
 '<form id="collection-manage" class="nativeStack"><label>Переименовать <input name="name" maxlength="44" value="'+esc(openCollection)+'" required></label><button class="paperButton" type="submit">Сохранить</button><button class="paperButton" type="button" data-remove-collection="yes">Удалить коллекцию</button></form><div class="list">'+
 (vis().filter(i=>(i.collections||[]).includes(openCollection)).map(row).join('')||empty)+'</div>':
 '<form id="collection-manage" class="nativeStack"><label>Новая коллекция <input name="name" maxlength="44" required></label><button class="paperButton" type="submit">Создать</button></form>'+
 (list.map(n=>'<button class="setting" data-collection-name="'+esc(n)+'"><span>'+esc(n)+'</span><span>↗</span></button>').join('')||'<p class="empty">Коллекций пока нет.</p>'));
}
document.addEventListener('submit',e=>{
 if(e.target.id!=='collection-manage')return;e.preventDefault();
 const name=textLimit(new FormData(e.target).get('name'),44);
 if(!name||named('collections').some(x=>x!==openCollection&&x.toLowerCase()===name.toLowerCase()))return notify('Выбери другое название');
 if(openCollection){
   settings.collections=named('collections').map(x=>x===openCollection?name:x);
   for(const i of items)i.collections=(i.collections||[]).map(x=>x===openCollection?name:x);
   openCollection=name;put(keyItems,items);
 }else settings.collections=named('collections').concat(name);
 storeSettings();render();
});
document.addEventListener('click',async e=>{
 const b=e.target.closest('button');
 if(!b)return;
 if(b.dataset.retry)findLive(true);
 if(b.dataset.moreCatalog&&!live.working&&live.more)loadPage(live.page+1);
 if(b.dataset.connection){
   try {await providerData('/genres');notify('Каталог доступен')}catch {notify('Каталог недоступен')}
 }
 if(b.dataset.collectionName){openCollection=b.dataset.collectionName;switchPage('collection')}
 if(b.dataset.removeCollection&&openCollection){
   const n=openCollection;
   if(!confirm('Удалить коллекцию «'+n+'»? Тайтлы останутся в списках.'))return;
   settings.collections=named('collections').filter(x=>x!==n);
   for(const i of items)i.collections=(i.collections||[]).filter(x=>x!==n);
   storeSettings();put(keyItems,items);openCollection='';render();
 }
});
document.addEventListener('change',e=>{
 const el=e.target;
 if(el.id==='apiHost'){
   settings.host=providerNames.includes(el.value)?el.value:providerNames[0];
   live.key='';detailLoaded.clear();storeSettings();loadGenres(true);
 }
 if(['theme','size','layout'].includes(el.id)){settings[el.id]=el.value;storeSettings();applyStyle()}
 if(el.id==='listFilter'){listFilter=el.value;render()}
 if(el.dataset.listLabel!=null){const j=+el.dataset.listLabel;labels[j]=textLimit(el.value,24)||listDefaults[j];settings.labels=[...labels];storeSettings();render()}
});
document.addEventListener('input',e=>{
 if(e.target.id==='personalSearch'){const q=e.target.value.toLowerCase().trim();for(const line of root.querySelectorAll('[data-genre-entry]'))line.hidden=!!q&&!line.dataset.genreEntry.includes(q);return}
 if(e.target.form?.id==='edit')detailDirty=true;
});
window.appBack=()=>{
 const menu=root.querySelector('.rowMore[aria-expanded="true"]');
 if(menu){closeAll(true);return true}
 if(state.page==='detail'){
  if(detailTrail.length){state.id=detailTrail.pop();detailDirty=false;switchPage('detail')}
  else switchPage(state.back);
  return true;
 }
 if(state.page==='quick'||state.page==='collection'){switchPage('lists');return true}
 if(state.page==='export'||state.page==='hidden'){switchPage('settings');return true}
 if(state.page!=='home'){switchPage('home');return true}
 return false;
};
function initNative(){
 genreLookUp=get('catalog-genres',[]);
 for(const i of items)setCover(i);
 if(Array.isArray(settings.labels))for(let j=0;j<labels.length;j++)labels[j]=textLimit(settings.labels[j],24)||listDefaults[j];
 applyStyle();loadGenres();
}
