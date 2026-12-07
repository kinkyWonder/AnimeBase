"""Generate the production WebView UI from the checked-in visual prototype."""
from pathlib import Path
import re
r=Path(__file__).resolve().parent
proto=r.parents[1]/'docs/prototype/index.html'
s=proto.read_text()
def replace(a,b):
 global s
 assert a in s,a
 s=s.replace(a,b,1)
s=re.sub(r'^const covers=.*;$','const covers={};',s,count=1,flags=re.M)
s=re.sub(r'^const seed=\[.*?^\];','const seed=[];',s,count=1,flags=re.M|re.S)
replace("localStorage.setItem(k,JSON.stringify(v))","localStorage.setItem(k,JSON.stringify(k===keyItems?persistRecords(v):v))")
replace("'animebase-v5-items', keySettings='animebase-v5-settings', keyHidden='animebase-v5-hidden'","'library-items-v1', keySettings='library-settings-v1', keyHidden='library-hidden-v1'")
replace("function switchPage(p){state.page=p;render();window.scrollTo(0,0)}","function switchPage(p){state.page=p;if(p==='detail')detailDirty=false;render();window.scrollTo(0,0)}")
replace("quick:'lists',export:","quick:'lists',collection:'lists',export:")
replace("hidden:hiddenPage,quick:quickPage","hidden:hiddenPage,quick:quickPage,collection:collectionPage")
replace("root.innerHTML=pages[state.page]();if(state.page==='home'){","root.innerHTML=pages[state.page]();if(state.page==='detail')refreshDetail();if(state.page==='home'){fillGenres();")
replace("const selected=vis().filter(i=>i.list===state.tab).sort((a,b)=>state.sort==='title'?shown(a).localeCompare(shown(b),'ru'):state.sort==='year'?b.year-a.year:(b.score==null?-1:b.score/b.max)-(a.score==null?-1:a.score/a.max));","""const sorts={title:(a,b)=>shown(a).localeCompare(shown(b),'ru'),year:(a,b)=>(Number(b.year)||0)-(Number(a.year)||0),added:(a,b)=>(b.addedAt||0)-(a.addedAt||0),watched:(a,b)=>(b.watched||'').localeCompare(a.watched||''),score:(a,b)=>(b.score==null?-1:b.score/b.max)-(a.score==null?-1:a.score/a.max)};
const selected=vis().filter(i=>i.list===state.tab&&libraryFilter(i)).sort((a,b)=>{
 const [sort,dir]=state.sort.split('_');
 if(sort==='score'||sort==='watched'){
  const field=sort==='score'?'score':'watched';if((a[field]==null||a[field]==='')!==(b[field]==null||b[field]===''))return a[field]==null||a[field]===''?1:-1
 }
 return (sorts[sort]||sorts.score)(a,b)*(dir==='asc'?-1:1)
});""")
replace("+'</span><select id=\"sort\" aria-label=\"Сортировка\">", "+'</span><div class=\"listControls\">'+filterSelector()+'<select id=\"sort\" aria-label=\"Сортировка\">")
replace("'>По году</option></select></div><div class=\"list\">'+(selected.map(row).join('')||empty)","'>По году</option>'+[['score_asc','Оценка ↑'],['title_asc','Название Я–А'],['year_asc','Год ↑'],['added','Недавно добавленные'],['added_asc','Сначала старые записи'],...(state.tab===0?[['watched','Недавно просмотренные'],['watched_asc','Дата просмотра ↑']]:[])].map(([key,l])=>'<option value=\"'+key+'\" '+(state.sort===key?'selected':'')+'>'+l+'</option>').join('')+'</select></div></div><button class=\"paperButton\" type=\"button\" data-page=\"collection\">Коллекции</button><div class=\"list\">'+(selected.map(row).join('')||empty)")
replace('<option>Онгоинг</option><option>Анонс</option>', '<option value="ongoing">Онгоинг</option><option value="anons">Анонс</option><option value="released">Вышло</option>')
replace('<option>TV</option><option>OVA</option><option>Фильм</option>', '<option value="tv">TV</option><option value="ova">OVA</option><option value="movie">Фильм</option><option value="ona">ONA</option><option value="special">Спецвыпуск</option>')
a=s.index('function find(){')
b=s.index('const starPath=',a)
s=s[:a]+'function find(){findLive()}\n'+s[b:]
replace("""'<span class="poster p'+i.a+'" aria-hidden="true"></span>'""","""'<span class="poster placeholderCover" aria-hidden="true">▤</span>'""")
replace("<span class=\"plannedLabel\">В планах</span>", "<span class=\"plannedLabel\">'+esc(labels[1])+'</span>")
s=s.replace("'+l+'</button>", "'+esc(l)+'</button>").replace("'+l+' <input", "'+esc(l)+' <input")
replace("${esc([i.year,i.kind,i.status].join(', '))}", "${esc([i.year,i.kind,i.status,i.episodes?i.episodes+' эп.':null,i.duration?i.duration+' мин.':null].filter(Boolean).join(', '))}")
replace("${genres}</ul></section>","${genres}</ul>${(i.personal||[]).length?'<p class=\"muted\">Личные жанры: '+esc(i.personal.join(', '))+'</p>':''}</section>")
replace("${esc(i.desc)}</p></section>","${esc(i.desc||'Описание пока недоступно.')}</p></section>")
replace("${date}</div>${reviews}","${date}</div>${groupedEditor(i)}${reviews}")
replace("<p class=\"muted\">Это локальный макет с демоданными. API, коллекции и расширенные настройки пока не подключены.</p>", "'+nativeOptions()+'<p class=\"muted\">Оценки, списки и заметки хранятся на устройстве.</p>")
replace("i.list=+b.dataset.list;put(keyItems,items)", "i.list=+b.dataset.list;if(!i.addedAt)i.addedAt=Date.now();put(keyItems,items)")
replace("put(keyHidden,[...hiddenIds]);render();notify('Скрыто.", "put(keyHidden,[...hiddenIds]);put(keyItems,items);render();notify('Скрыто.")
replace("put(keyHidden,[...hiddenIds]);render();notify('Тайтл возвращён", "put(keyHidden,[...hiddenIds]);put(keyItems,items);render();notify('Тайтл возвращён")
replace("if(b.dataset.page)switchPage(b.dataset.page);", "if(b.dataset.page){if(b.dataset.page==='collection')openCollection='';switchPage(b.dataset.page)}")
replace("state.tab=+b.dataset.tab;render()", "state.tab=+b.dataset.tab;listFilter='';state.sort=get('list-sort-'+state.tab,'score');render()")
replace("state.sort=e.target.value;render()", "state.sort=e.target.value;put('list-sort-'+state.tab,state.sort);render()")
replace("const [body,ext,mime]=result,u=URL.createObjectURL(new Blob([body],{type:mime+';charset=utf-8'}));const a=document.createElement('a');a.href=u;a.download='anime-library.'+ext;a.click();setTimeout(()=>URL.revokeObjectURL(u),3000);feedback.textContent='Файл подготовлен.';", "const [body,ext]=result;if(body.length>4_000_000){feedback.textContent='Файл слишком большой. Экспортируй списки по отдельности.';return}if(!window.LocalFiles){feedback.textContent='Сохранение доступно в приложении.';return}window.LocalFiles.save(body,ext);feedback.textContent='Выбери папку для сохранения.';")
replace("i.list=f.get('list')===''?null:+f.get('list');i.alias=", "i.list=f.get('list')===''?null:+f.get('list');if(i.list!=null&&!i.addedAt)i.addedAt=Date.now();updateLabels(f,i);i.alias=")
replace("const quote=x=>'\"'+String(x??'').replace(/\"/g,'\"\"')+'\"';", """const quote=x=>{let v=String(x??'');if(/^[\\s]*[=+@-]|^[\\t\\r\\n]/.test(v))v="'"+v;return '"'+v.replace(/"/g,'""')+'"'};""")
a=s.rindex("render();")
s=s[:a]+(r/'native.js').read_text()+"\ninitNative();\nrender();"+s[a+len("render();"):]
replace('</style>',(r/'native.css').read_text()+'</style>')
(r.parent/'src/main/assets/index.html').write_text(s)
