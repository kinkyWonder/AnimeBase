package io.github.kinkywonder.animebase;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.Objects;

import static io.github.kinkywonder.animebase.NativeUi.*;

public final class MainActivity extends Activity {
    private static final String[] TAB_NAMES={"Онгоинги","Анонсы","Поиск"};
    private static final String[] ROOT_NAMES={"Главная","Списки","Настройки"};
    private static final String[] ROOT_PAGES={"home","lists","settings"};
    private static final int IMPORT_CODE=28, EXPORT_CODE=27, PAGE_SIZE=NativeLibrary.PAGE_SIZE;
    private static final Map<String,String> KINDS=new LinkedHashMap<>();
    static {
        KINDS.put("tv","TV");KINDS.put("movie","Фильм");KINDS.put("ova","OVA");KINDS.put("ona","ONA");
        KINDS.put("special","Спецвыпуск");KINDS.put("tv_special","TV-спецвыпуск");KINDS.put("music","Клип");
    }

    NativeLibrary repo;
    NativeUi ui;
    LinearLayout body;
    NativeLibrary.Entry current;
    final ExecutorService work=Executors.newFixedThreadPool(3);
    private final ExecutorService images=Executors.newFixedThreadPool(3);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LruCache<String,Bitmap> bitmaps=new LruCache<String,Bitmap>(15*1024*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    private final ArrayDeque<Route> history=new ArrayDeque<>();
    private final Map<String,Integer> scrolls=new HashMap<>();
    private final ArrayList<NativeLibrary.Entry> result=new ArrayList<>();
    private Map<String,String> knownGenres=new LinkedHashMap<>();
    private String genre="", kind="", year="", status="", query="";
    private int catalogTab=0,lastBrowse=0,listTab=0,catalogPage=1,requestRound;
    private final int[] sorts={0,0,0,0};
    private final String[] listFilters={"","","",""};
    private String page="home", collection="";
    private boolean showFilters=true, catalogWorking, catalogMore, catalogOffline, updatingSearch;
    private String catalogKey="";
    private int enterDirection, nextReveal=-1;
    private ValueAnimator filterHeight;
    private byte[] pendingExport;
    private Future<?> bookmarkTask;
    private int importRound;
    boolean importing;
    int importChecked,importTotal;
    String importNote="";
    List<BookmarkImport.Row> bookmarkRows;
    private TextView importProgress;
    private EditText searchBox;
    private LinearLayout results, homeTabs, filters, nav;
    private ScrollView scroll;

    private static final class Route {
        final String page, collection;
        final NativeLibrary.Entry entry;
        final int y;
        Route(String p, NativeLibrary.Entry entry, String c,int y){page=p;this.entry=entry;collection=c;this.y=y;}
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        repo=new NativeLibrary(this);
        ui=new NativeUi(this);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        refresh();
        fetchGenres();
    }

    private boolean rootPage(String p){return "home".equals(p)||"lists".equals(p)||"settings".equals(p);}
    private int scrollY(){return scroll==null?0:scroll.getScrollY();}
    void go(String next){
        if(!next.equals(page)){
            enterDirection=1;
            scrolls.put(page,scrollY());
            if(rootPage(next))history.clear();else history.push(new Route(page,current,collection,scrollY()));
            page=next;
            if("collections".equals(next))collection="";
        }
        closeKeyboard();
        redraw(rootPage(page)?scrolls.getOrDefault(page,0):0);
    }
    void openDetail(NativeLibrary.Entry entry){
        closeKeyboard();
        history.push(new Route(page,current,collection,scrollY()));
        current=entry;
        page="detail";
        enterDirection=1;
        redraw(0);
        final String expected=entry.key;
        work.execute(()->{
            try{
                NativeLibrary.Entry updated=repo.details(entry);
                if(updated!=null)runOnUiThread(()->{
                    if(!isFinishing()&&"detail".equals(page)&&current!=null&&expected.equals(current.key)){
                        current=updated;refresh();
                    }
                });
            }catch(Exception ignored){/* Saved metadata remains visible when offline. */}
        });
    }
    void back(){
        closeKeyboard();
        if(!history.isEmpty()){
            Route r=history.pop();page=r.page;current=r.entry;collection=r.collection;enterDirection=-1;redraw(r.y);return;
        }
        if(!"home".equals(page)){go("home");return;}
        finish();
    }
    @Override public void onBackPressed(){back();}
    void refresh(){redraw(scrollY());}
    void invalidateCatalog(){
        normalizeFormat();
        catalogKey="";
        if("home".equals(page))loadCatalog(false,true);
        fetchGenres();
    }

    private boolean light(){return "light".equals(repo.theme);}
    private int bg(){return ui.palette(0xfffffbf4,BG,Color.BLACK);}
    private int border(){return ui.palette(0xffded7cf,LINE,0xff29313b);}
    private void normalizeFormat(){
        if(repo.hideOna&&"ona".equals(kind))kind="";
        if(CatalogFilters.older(year,repo.minYear))year="";
        if(!repo.adultEnabled){
            if(catalogTab==3)catalogTab=0;
        }
    }
    private boolean searchTab(){return catalogTab>=2;}
    private int panel(){return ui.palette(0xfff3ece4,0xff302c29,Color.BLACK);}
    private void redraw(int y){
        cancelFilterHeight();
        ui.light=light();ui.amoled="amoled".equals(repo.theme);
        final int direction=enterDirection;enterDirection=0;
        getWindow().setStatusBarColor(bg());
        getWindow().setNavigationBarColor(bg());
        getWindow().getDecorView().setSystemUiVisibility(light()?(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0)):0);
        LinearLayout app=ui.column();
        app.setBackground(ui.gradient(ui.palette(0xfff8f2ea,0xff242220,Color.BLACK),bg(),0,0));
        if("home".equals(page)){
            app.addView(makeHomeHeader(),ui.size(-1,-2));
        }else{
            results=null;homeTabs=null;filters=null;searchBox=null;
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        body=ui.column();
        body.setPadding(ui.dp(16),ui.dp("home".equals(page)?3:14),ui.dp(16),ui.dp(12));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        app.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        app.addView(makeNav(),ui.size(-1,-2));
        setContentView(app);
        switch(page){
            case "home":results=body;loadCatalog(false,false);break;
            case "lists":renderLists();break;
            case "detail":NativeScreens.detail(this);break;
            case "settings":NativeScreens.settings(this);break;
            case "appearance":case "rating-settings":case "library-settings":case "catalog-settings":
                NativeScreens.settingsCategory(this,page);break;
            case "hidden":NativeScreens.hidden(this);break;
            case "quick":NativeScreens.quick(this);break;
            case "export":NativeScreens.export(this);break;
            case "import":NativeScreens.bookmarkImport(this);break;
            case "collections":renderCollections();break;
            default:page="home";redraw(0);return;
        }
        final ScrollView owner=scroll;
        if(y>0)owner.post(()->{if(scroll==owner)owner.scrollTo(0,y);});
        if(direction!=0){
            ui.enter(owner,7*direction,0);
            if(nav!=null)for(int i=0;i<nav.getChildCount();i++){
                View activeTab=nav.getChildAt(i);
                if(activeTab.isSelected()){ui.enter(activeTab,3,20);break;}
            }
        }
    }
    private LinearLayout makeHomeHeader(){
        LinearLayout header=ui.column();header.setPadding(ui.dp(16),ui.dp(13),ui.dp(16),ui.dp(10));
        LinearLayout searchRow=ui.row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchBox=new EditText(this);
        searchBox.setSingleLine(true);searchBox.setTextColor(ui.ink(TEXT));searchBox.setHintTextColor(ui.ink(MUTED));
        searchBox.setTypeface(ui.font());searchBox.setTextSize(15);searchBox.setHint("Поиск аниме");searchBox.setText(query);
        searchBox.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBox.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        searchBox.setPadding(ui.dp(43),0,ui.dp(15),0);
        searchBox.setBackground(ui.gradient(ui.palette(0xfff0e9df,0xff342f2b,Color.BLACK),ui.palette(0xfffffaf2,0xff292623,Color.BLACK),99,ui.amoled?border():0));
        FrameLayout searchField=new FrameLayout(this);
        searchField.addView(searchBox,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams lens=new FrameLayout.LayoutParams(ui.dp(18),ui.dp(18),Gravity.CENTER_VERTICAL|Gravity.START);
        lens.setMarginStart(ui.dp(16));
        searchField.addView(new Symbol("search",ui.ink(MUTED)),lens);
        searchRow.addView(searchField,new LinearLayout.LayoutParams(0,ui.dp(51),1));
        FrameLayout tile=new FrameLayout(this);
        tile.setBackground(ui.gradient(ui.palette(0xffefe8de,0xff474039,Color.BLACK),ui.palette(0xfff6f0e9,0xff312c28,Color.BLACK),99,ui.amoled?border():0));ui.ripple(tile,99);
        tile.setContentDescription("Показать или скрыть фильтры");
        FrameLayout.LayoutParams graphic=new FrameLayout.LayoutParams(ui.dp(29),ui.dp(28),Gravity.CENTER);
        tile.addView(new Symbol("layers",TEXT),graphic);
        LinearLayout.LayoutParams tileSize=ui.size(52,51);tileSize.leftMargin=ui.dp(8);
        searchRow.addView(tile,tileSize);
        header.addView(searchRow,ui.size(-1,-2));
        filters=ui.row();LinearLayout.LayoutParams fl=ui.size(-1,-2);fl.topMargin=ui.dp(8);header.addView(filters,fl);
        homeTabs=ui.row();LinearLayout.LayoutParams tabSize=ui.size(-1,44);tabSize.topMargin=ui.dp(8);header.addView(homeTabs,tabSize);
        ui.on(tile,this::toggleFilters);
        searchBox.setOnEditorActionListener((v,a,event)->{closeKeyboard();return true;});
        searchBox.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                if(updatingSearch)return;query=s.toString();int next=catalogTab==3?3:query.trim().isEmpty()?lastBrowse:2;
                if(next!=catalogTab){catalogTab=next;paintHomeNav();}
                loadCatalog(false,false);
            }
            @Override public void afterTextChanged(Editable s){}
        });
        paintHomeNav();
        header.setFocusableInTouchMode(true);
        return header;
    }
    private void paintHomeNav(){
        if(homeTabs==null)return;
        normalizeFormat();
        drawTabs(homeTabs,repo.adultEnabled?new String[]{"Онгоинги","Анонсы","Поиск","18+"}:TAB_NAMES,catalogTab,index->{
            if(index!=2){
                if(index<2)lastBrowse=index;query="";updatingSearch=true;searchBox.setText("");updatingSearch=false;
                searchBox.clearFocus();closeKeyboard();
            }
            catalogTab=index;
            paintHomeNav();loadCatalog(false,false);
        });
        paintFilters();
    }
    private void cancelFilterHeight(){
        if(filterHeight==null)return;
        ValueAnimator old=filterHeight;filterHeight=null;old.cancel();
    }
    private void toggleFilters(){
        showFilters=!showFilters;
        if(filters==null)return;
        final LinearLayout owner=filters;
        if(!ui.motion()){paintFilters();return;}
        final LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)owner.getLayoutParams();
        final int fromHeight=owner.getVisibility()==View.VISIBLE?
            (lp.height>=0?lp.height:owner.getHeight()):0;
        final int fromGap=owner.getVisibility()==View.VISIBLE?lp.topMargin:0;
        final float fromAlpha=owner.getVisibility()==View.VISIBLE?owner.getAlpha():.15f;
        cancelFilterHeight();
        if(showFilters){paintFilters();owner.setVisibility(View.VISIBLE);}
        final int toHeight=showFilters?ui.dp(35):0,toGap=showFilters?ui.dp(8):0;
        final float toAlpha=showFilters?1f:.15f;
        ValueAnimator animation=ValueAnimator.ofFloat(0f,1f);
        filterHeight=animation;
        animation.setDuration(150);
        animation.setInterpolator(new android.view.animation.PathInterpolator(.22f,.75f,.25f,1f));
        animation.addUpdateListener(t->{
            if(filterHeight!=t||filters!=owner)return;
            float f=(float)t.getAnimatedValue();
            lp.height=Math.round(fromHeight+(toHeight-fromHeight)*f);
            lp.topMargin=Math.round(fromGap+(toGap-fromGap)*f);
            owner.setLayoutParams(lp);
            owner.setAlpha(fromAlpha+(toAlpha-fromAlpha)*f);
        });
        animation.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator ended){
                if(filterHeight!=ended||filters!=owner)return;
                filterHeight=null;paintFilters();
            }
        });
        lp.height=fromHeight;lp.topMargin=fromGap;owner.setLayoutParams(lp);owner.setAlpha(fromAlpha);
        animation.start();
    }
    private void paintFilters(){
        if(filters==null)return;
        cancelFilterHeight();
        normalizeFormat();
        ui.settle(filters);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)filters.getLayoutParams();
        lp.height=LinearLayout.LayoutParams.WRAP_CONTENT;lp.topMargin=ui.dp(8);filters.setLayoutParams(lp);
        filters.removeAllViews();
        filters.setVisibility(showFilters?View.VISIBLE:View.GONE);
        if(!showFilters)return;
        if(searchTab())addFilter("Статус",status,ListChoice.status(),v->{status=v;catalogChanged();});
        Map<String,String> g=new LinkedHashMap<>();
        if(knownGenres.isEmpty()){g.put("4","Комедия");g.put("8","Драма");g.put("10","Фэнтези");g.put("24","Фантастика");}
        else g.putAll(knownGenres);
        addFilter("Жанры",genre,g,v->{genre=v;catalogChanged();});
        Map<String,String> formats=new LinkedHashMap<>(KINDS);
        if(repo.hideOna)formats.remove("ona");
        addFilter("Формат",kind,formats,v->{kind=v;catalogChanged();});
        Map<String,String> years=new LinkedHashMap<>();
        int first=java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)+4;
        for(int i=first;i>=Math.max(1907,repo.minYear);i--)years.put(String.valueOf(i),String.valueOf(i));
        addFilter("Год",year,years,v->{year=v;catalogChanged();});
    }
    private void catalogChanged(){paintFilters();loadCatalog(false,false);}
    private void addFilter(String caption,String value,Map<String,String> options,Value picked){
        final String label=options.getOrDefault(value,caption);
        TextView button=ui.action(label+"  ▾",()->choose(caption,value,options,picked));
        button.setSingleLine(true);button.setEllipsize(TextUtils.TruncateAt.END);button.setTextSize(11);
        button.setPadding(ui.dp(5),0,ui.dp(5),0);button.setMinHeight(ui.dp(35));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ui.dp(35),1);
        if(filters.getChildCount()>0)p.leftMargin=ui.dp(5);
        filters.addView(button,p);
    }
    private interface Value{void set(String value);}
    private interface Index{void set(int value);}
    private void choose(String caption,String value,Map<String,String> options,Value picked){
        ArrayList<String> keys=new ArrayList<>();keys.add("");keys.addAll(options.keySet());
        ArrayList<String> names=new ArrayList<>();names.add("Все");names.addAll(options.values());
        new AlertDialog.Builder(this).setTitle(caption)
          .setSingleChoiceItems(names.toArray(new String[0]),Math.max(0,keys.indexOf(value)),(d,n)->{
              d.dismiss();picked.set(keys.get(n));
          }).setNegativeButton("Отмена",null).show();
    }
    private static final class ListChoice {
        static Map<String,String> status(){
            Map<String,String> m=new LinkedHashMap<>();m.put("ongoing","Онгоинг");m.put("anons","Анонс");
            m.put("released","Вышло");return m;
        }
    }
    private void drawTabs(LinearLayout tabs,String[] labels,int active,Index picked){
        Object previous=tabs.getTag();tabs.setTag(active);
        tabs.removeAllViews();
        for(int i=0;i<labels.length;i++){
            int index=i;
            boolean selected=i==active;
            FrameLayout chip=new FrameLayout(this);
            chip.setSelected(selected);
            chip.setBackground(ui.press(Color.TRANSPARENT,22,0));
            chip.setContentDescription(labels[i]);
            TextView b=ui.text(labels[i],labels.length>3?12:13,selected?TEXT:MUTED);
            if(selected)b.setTypeface(ui.strong());
            b.setSingleLine(true);b.setEllipsize(TextUtils.TruncateAt.END);b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(2),0,ui.dp(2),ui.dp(5));
            b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(b,new FrameLayout.LayoutParams(-1,-1));
            if(selected){
                View dash=new View(this);
                dash.setBackground(ui.shape(ui.ink(MUTED),5,0));
                FrameLayout.LayoutParams marker=new FrameLayout.LayoutParams(ui.dp(22),ui.dp(3),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
                marker.bottomMargin=ui.dp(3);
                chip.addView(dash,marker);
            }
            ui.on(chip,()->picked.set(index));
            tabs.addView(chip,new LinearLayout.LayoutParams(0,-1,1));
            if(selected&&previous instanceof Integer&&(int)previous!=active)ui.enter(chip,3,0);
        }
    }
    private void fetchGenres(){
        work.execute(()->{try{
            Map<String,String> data=repo.genres();
            if(data!=null&&!data.isEmpty())runOnUiThread(()->{
                if(!isFinishing()){knownGenres=new LinkedHashMap<>(data);if("home".equals(page))paintFilters();}
            });
        }catch(Exception ignored){}});
    }
    private void loadCatalog(boolean append,boolean force){
        if(!"home".equals(page)||results==null)return;
        normalizeFormat();
        String s=catalogTab==0?"ongoing":catalogTab==1?"anons":status;
        String q=searchTab()?query.trim():"";
        boolean adultOnly=catalogTab==3;
        String y=year,k=kind,g=genre;
        String key=repo.host+"\n"+repo.adultEnabled+"\n"+repo.minYear+"\n"+repo.hideOna+"\n"+catalogTab+"\n"+s+"\n"+q+"\n"+y+"\n"+k+"\n"+g;
        if(!append&&!force&&key.equals(catalogKey)){paintCatalog();return;}
        if(append&&(!catalogMore||catalogWorking))return;
        if(!append){
            result.clear();catalogPage=1;catalogMore=false;catalogOffline=false;catalogKey=key;nextReveal=-1;
        }
        catalogWorking=true;
        paintCatalog();
        int request=++requestRound, requested=append?catalogPage+1:1;
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(()->work.execute(()->{
            List<NativeLibrary.Entry> found=null;int raw=0;
            try {found=repo.search(s,q,y,k,g,requested,adultOnly);raw=repo.currentPageRawCount();}
            catch(Exception ignored){}
            final List<NativeLibrary.Entry> values=found;final int rawCount=raw;
            runOnUiThread(()->{
                if(isFinishing()||requestRound!=request)return;
                catalogWorking=false;catalogOffline=values==null;
                nextReveal=append?result.size():0;
                if(values!=null){
                    for(NativeLibrary.Entry item:values){
                        if(result.stream().noneMatch(r->r.key.equals(item.key)))result.add(item);
                    }
                    catalogPage=requested;catalogMore=rawCount>=PAGE_SIZE;
                }else{catalogMore=false;}
                if("home".equals(page))paintCatalog();
            });
        }),append||q.isEmpty()?15:260);
    }
    private boolean matchesSaved(NativeLibrary.Entry i){
        if(i.adult!=(catalogTab==3))return false;
        if(catalogTab==0&&!"ongoing".equals(i.status))return false;
        if(catalogTab==1&&!"anons".equals(i.status))return false;
        if(searchTab()&&!status.isEmpty()&&!status.equals(i.status))return false;
        if(!year.isEmpty()&&!year.equals(i.year)||!kind.isEmpty()&&!kind.equals(i.kind))return false;
        String genreLabel=knownGenres.get(genre);
        if(genreLabel!=null&&!i.genres.contains(genreLabel))return false;
        String q=query.toLowerCase(Locale.ROOT);
        return !searchTab()||q.isEmpty()||(i.name()+" "+i.title+" "+i.original).toLowerCase(Locale.ROOT).contains(q);
    }
    private boolean visible(NativeLibrary.Entry entry){return repo.visible(entry);}
    private NativeLibrary.Entry freshest(NativeLibrary.Entry e){
        NativeLibrary.Entry saved=repo.find(e.key);return saved==null?e:saved;
    }
    private void paintCatalog(){
        if(results==null||!"home".equals(page))return;
        LinkedHashMap<String,NativeLibrary.Entry> display=new LinkedHashMap<>();
        if(catalogOffline||searchTab()&&!query.trim().isEmpty())
            for(NativeLibrary.Entry i:repo.entries())if(matchesSaved(i)&&visible(i))display.put(i.key,i);
        for(NativeLibrary.Entry raw:result){
            NativeLibrary.Entry i=freshest(raw);
            if(visible(i))display.putIfAbsent(i.key,i);
        }
        if(catalogWorking&&!catalogOffline&&display.isEmpty()&&results.getChildCount()==1
                &&"catalog-loading".equals(results.getChildAt(0).getTag()))return;
        results.removeAllViews();
        if(catalogOffline){
            addMessage(results,"Каталог недоступен. Ниже сохранённые результаты, если они есть.");
            results.addView(ui.action("Повторить",()->loadCatalog(false,true)),ui.size(-1,43));
            ui.gap(results,8);
        }
        final int revealFrom=nextReveal;nextReveal=-1;
        int order=0;
        for(NativeLibrary.Entry i:display.values()){
            View tile=addCard(results,i,false);
            if(revealFrom>=0&&order>=revealFrom&&order<revealFrom+5)ui.enter(tile,5,(order-revealFrom)*25L);
            order++;
        }
        if(catalogWorking)addLoading(results);
        else if(display.isEmpty()&&!catalogOffline)addMessage(results,"Ничего не найдено");
        if(catalogMore&&!catalogWorking)
            results.addView(ui.action("Показать ещё",()->loadCatalog(true,false)),ui.size(-1,44));
    }
    private void renderLists(){
        ui.heading(body,"Списки",43,9);
        LinearLayout tabs=ui.row();
        drawTabs(tabs,repo.labels,listTab,n->{if(listTab!=n){enterDirection=n>listTab?1:-1;listTab=n;redraw(0);}});
        body.addView(tabs,ui.size(-1,46));ui.gap(body,8);
        ArrayList<NativeLibrary.Entry> list=new ArrayList<>();
        int pending=0;
        for(NativeLibrary.Entry i:repo.entries()){
            if(!visible(i)||i.list!=listTab)continue;
            if(listTab==0&&repo.overall(i)<0)pending++;
            if(matchList(i,listFilters[listTab]))list.add(i);
        }
        if(pending>0){
            LinearLayout panel=ui.row();panel.setGravity(Gravity.CENTER_VERTICAL);
            panel.setPadding(ui.dp(15),ui.dp(5),ui.dp(5),ui.dp(5));panel.setBackground(ui.shape(panel(),99,0));
            panel.addView(ui.text("Просмотрено без оценки: "+pending,12,MUTED),new LinearLayout.LayoutParams(0,-2,1));
            panel.addView(ui.action("Оценить",()->go("quick")),ui.size(-2,38));body.addView(panel,ui.size(-1,-2));ui.gap(body,7);
        }
        LinearLayout top=ui.row();top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ui.text("Всего: "+list.size(),12,MUTED),new LinearLayout.LayoutParams(0,-2,1));
        TextView filter=ui.action("Фильтр",this::listFilter);
        TextView sort=ui.action("Сортировка",this::sortList);
        top.addView(filter,ui.size(-2,37));
        LinearLayout.LayoutParams sortParam=ui.size(-2,37);sortParam.leftMargin=ui.dp(5);top.addView(sort,sortParam);
        body.addView(top,ui.size(-1,39));
        TextView collections=ui.action("Коллекции",()->go("collections"));
        LinearLayout.LayoutParams collectionParam=ui.size(-2,38);
        collectionParam.topMargin=ui.dp(5);collectionParam.bottomMargin=ui.dp(8);
        body.addView(collections,collectionParam);
        sortEntries(list,sorts[listTab]);
        for(NativeLibrary.Entry i:list)addCard(body,i,true);
        if(list.isEmpty())addMessage(body,"Здесь пока нет тайтлов");
    }
    private void addLoading(LinearLayout into){
        LinearLayout loading=ui.row();loading.setTag("catalog-loading");
        loading.setPadding(ui.dp(10),ui.dp(11),ui.dp(10),ui.dp(11));
        loading.setGravity(Gravity.CENTER_VERTICAL);
        if(ui.motion()){
            ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
            p.setIndeterminateTintList(ColorStateList.valueOf(ui.ink(MUTED)));
            LinearLayout.LayoutParams lp=ui.size(19,19);lp.rightMargin=ui.dp(9);loading.addView(p,lp);
        }
        TextView label=ui.text("Загружаем…",13,MUTED);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        loading.addView(label,ui.size(-1,-2));into.addView(loading,ui.size(-1,-2));
    }
    private void addMessage(LinearLayout view,String wording){
        TextView text=ui.text(wording,13,MUTED);text.setPadding(ui.dp(10),ui.dp(14),ui.dp(10),ui.dp(14));
        view.addView(text,ui.size(-1,-2));
    }
    private boolean matchList(NativeLibrary.Entry i,String f){
        if(f.isEmpty()||f.length()<2)return true;
        String t=f.substring(2);
        return f.startsWith("c:")?i.collections.contains(t):f.startsWith("p:")?i.personal.contains(t):i.genres.contains(t);
    }
    private void listFilter(){
        Map<String,String> opts=new LinkedHashMap<>();
        for(NativeLibrary.Entry i:repo.entries()){
            if(i.list!=listTab||!visible(i))continue;
            for(String s:i.genres)opts.put("g:"+s,s);
            for(String s:i.personal)opts.put("p:"+s,"Личный жанр: "+s);
            for(String s:i.collections)opts.put("c:"+s,"Коллекция: "+s);
        }
        choose("Фильтр списка",listFilters[listTab],opts,v->{listFilters[listTab]=v;refresh();});
    }
    private void sortList(){
        String[] params={"Оценка: выше сначала","Оценка: ниже сначала","Название: А–Я","Название: Я–А",
           "Год: новые сначала","Год: старые сначала","Дата добавления: новые сначала","Дата добавления: старые сначала",
           "Дата просмотра: новые сначала","Дата просмотра: старые сначала"};
        if(listTab!=0)params=java.util.Arrays.copyOf(params,8);
        new AlertDialog.Builder(this).setTitle("Сортировка")
          .setSingleChoiceItems(params,sorts[listTab],(d,i)->{d.dismiss();sorts[listTab]=i;refresh();})
          .setNegativeButton("Отмена",null).show();
    }
    private void sortEntries(List<NativeLibrary.Entry> all,int sort){
        Comparator<NativeLibrary.Entry> names=Comparator.comparing(NativeLibrary.Entry::name,
            java.text.Collator.getInstance(new Locale("ru")));
        all.sort((a,b)->{
            int compared=0;
            switch(sort){
                case 0:case 1:
                    double sa=repo.overall(a),sb=repo.overall(b);
                    if((sa<0)!=(sb<0))return sa<0?1:-1;
                    compared=Double.compare(sb/repo.ratingScale(b),sa/repo.ratingScale(a));break;
                case 2:case 3:compared=names.compare(a,b);break;
                case 4:case 5:
                    if(a.year.isEmpty()!=b.year.isEmpty())return a.year.isEmpty()?1:-1;
                    compared=b.year.compareTo(a.year);break;
                case 6:case 7:
                    if((a.addedAt==0)!=(b.addedAt==0))return a.addedAt==0?1:-1;
                    compared=Long.compare(b.addedAt,a.addedAt);break;
                case 8:case 9:
                    if(a.watched.isEmpty()!=b.watched.isEmpty())return a.watched.isEmpty()?1:-1;
                    compared=b.watched.compareTo(a.watched);break;
            }
            return compared==0?names.compare(a,b):sort%2==0?compared:-compared;
        });
    }
    private FrameLayout card(NativeLibrary.Entry item,boolean inList){
        FrameLayout surface=new FrameLayout(this){
            private final Path mask=new Path();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                super.onSizeChanged(w,h,oldW,oldH);
                mask.reset();float r=ui.dp(30);mask.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);
            }
            @Override protected void dispatchDraw(Canvas canvas){
                int save=canvas.save();canvas.clipPath(mask);super.dispatchDraw(canvas);canvas.restoreToCount(save);
            }
        };
        boolean planned=item.list==1;
        surface.setBackground(ui.gradient(ui.palette(0xfffffbf4,0xff342f2b,Color.BLACK),ui.palette(0xffefe8de,0xff2a2724,Color.BLACK),30,ui.amoled?border():0));
        ui.ripple(surface,30);
        LinearLayout line=ui.row();
        line.setGravity(Gravity.TOP);
        line.setPadding(ui.dp(10),ui.dp(9),ui.dp(42),ui.dp(9));
        View poster=poster(item,84,118,20,true);
        LinearLayout.LayoutParams pp=ui.size(84,118);
        LinearLayout content=ui.column();
        content.setPadding(repo.coverRight?0:ui.dp(14),ui.dp(4),repo.coverRight?ui.dp(14):0,0);
        if(repo.coverRight){
            line.addView(content,new LinearLayout.LayoutParams(0,-2,1));
            line.addView(poster,pp);
        }else{
            line.addView(poster,pp);
            line.addView(content,new LinearLayout.LayoutParams(0,-2,1));
        }
        int titleSize="large".equals(repo.size)?22:"small".equals(repo.size)?17:20;
        TextView title=ui.text(item.name(),titleSize,TEXT);title.setTypeface(ui.strong());title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(title,ui.size(-1,-2));
        LinearLayout.LayoutParams metaParams=ui.size(-1,-2);metaParams.topMargin=ui.dp(4);
        String meta=format(item,!inList&&searchTab());
        TextView metadata=ui.text(meta,"large".equals(repo.size)?14:12,MUTED);
        metadata.setSingleLine(true);metadata.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(metadata,metaParams);
        TextView genreLine=ui.text(String.join(", ",item.genres),"large".equals(repo.size)?14:12,MUTED);
        genreLine.setSingleLine(true);genreLine.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams gp=ui.size(-1,-2);gp.topMargin=ui.dp(3);content.addView(genreLine,gp);
        FrameLayout.LayoutParams lineParam=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        if(planned)lineParam.bottomMargin=ui.dp(20);
        surface.addView(line,lineParam);
        ui.on(surface,()->openDetail(item));
        surface.setContentDescription(item.name()+(item.list>=0&&item.list<repo.labels.length?", "+repo.labels[item.list]:""));
        if(planned) {
            TextView band=ui.text(repo.labels[1],11,0xffdce9ff);
            band.setGravity(Gravity.CENTER);
            band.setBackgroundColor(0x90314f85);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,ui.dp(20),Gravity.BOTTOM);
            surface.addView(band,lp);
        }
        boolean rating=inList&&repo.overall(item)>=0;
        if(rating||!inList&&!planned&&item.list>=0&&item.list<repo.labels.length){
            String label=rating?repo.ratingLabel(item):repo.labels[item.list];
            TextView badge=ui.text(label,rating?20:11,TEXT);
            badge.setTypeface(ui.strong());
            badge.setPadding(ui.dp(7),ui.dp(3),ui.dp(7),ui.dp(3));
            badge.setGravity(Gravity.CENTER);badge.setBackground(ui.shape(ui.palette(0xffeee3d7,0xff36312d,0xff172335),99,0));
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);
            pos.rightMargin=ui.dp(repo.coverRight?37:11);pos.bottomMargin=ui.dp(planned?28:9);
            surface.addView(badge,pos);
        }
        FrameLayout menu=new FrameLayout(this);
        menu.addView(new Symbol("more",ui.ink(MUTED)),
            new FrameLayout.LayoutParams(ui.dp(20),ui.dp(20),Gravity.CENTER));
        menu.setBackground(ui.press(Color.TRANSPARENT,99,0));
        menu.setContentDescription("Действия: "+item.name());
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(ui.dp(44),ui.dp(44),Gravity.TOP|Gravity.RIGHT);
        mp.rightMargin=ui.dp(2);mp.topMargin=ui.dp(1);surface.addView(menu,mp);
        ui.on(menu,()->cardMenu(menu,item));
        return surface;
    }
    private View addCard(LinearLayout parent,NativeLibrary.Entry item,boolean inList){
        int height=item.list==1?158:138;
        LinearLayout.LayoutParams p=ui.size(-1,height);p.bottomMargin=ui.dp(11);
        FrameLayout tile=card(item,inList);parent.addView(tile,p);
        return tile;
    }
    private void cardMenu(View anchor,NativeLibrary.Entry item){
        PopupMenu m=new PopupMenu(this,anchor);
        for(int i=0;i<repo.labels.length;i++){
            android.view.MenuItem action=m.getMenu().add(1,i,i,repo.labels[i]);
            if(i==item.list)action.setCheckable(true).setChecked(true);
        }
        m.getMenu().add(2,20,20,"Не показывать никогда");
        m.setOnMenuItemClickListener(it->{
            if(it.getItemId()==20){repo.setHidden(item,true);message("Скрыто. Вернуть можно в настройках.");}
            else{
                item.list=it.getItemId();if(item.addedAt<=0)item.addedAt=System.currentTimeMillis();
                repo.save(item);message("Список: "+repo.labels[item.list]);
            }
            refresh();return true;
        });m.show();
    }

    private void renderCollections(){
        ui.heading(body,collection.isEmpty()?"Коллекции":collection,38,10);
        if(collection.isEmpty()){
            body.addView(ui.action("Новая коллекция",()->editCollection("")),ui.size(-1,44));
            ui.gap(body,9);
            for(String name:repo.collectionNames()){
                String chosen=name;
                TextView t=ui.action(name,()->{collection=chosen;redraw(0);});t.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
                LinearLayout.LayoutParams p=ui.size(-1,47);p.bottomMargin=ui.dp(5);body.addView(t,p);
            }
            return;
        }
        String chosen=collection;
        LinearLayout actions=ui.row();
        actions.addView(ui.action("← Коллекции",()->{collection="";redraw(0);}),new LinearLayout.LayoutParams(0,ui.dp(42),1));
        actions.addView(ui.action("Переименовать",()->editCollection(chosen)),new LinearLayout.LayoutParams(0,ui.dp(42),1));
        actions.addView(ui.action("Удалить",()->removeCollection(chosen)),new LinearLayout.LayoutParams(0,ui.dp(42),1));
        body.addView(actions,ui.size(-1,43));ui.gap(body,10);
        boolean found=false;
        for(NativeLibrary.Entry entry:repo.entries())if(visible(entry)&&entry.collections.contains(chosen)){
            addCard(body,entry,true);found=true;
        }
        if(!found)addMessage(body,"В коллекции пока нет тайтлов");
    }
    private void editCollection(String old){
        EditText text=new EditText(this);text.setSingleLine(true);text.setTextColor(ui.ink(TEXT));text.setTypeface(ui.font());text.setText(old);text.setSelection(old.length());
        new AlertDialog.Builder(this).setTitle(old.isEmpty()?"Новая коллекция":"Переименовать коллекцию").setView(text)
            .setPositiveButton("Сохранить",(d,w)->{
                String n=text.getText().toString().trim();if(n.isEmpty()||n.length()>44){message("Название должно содержать от 1 до 44 символов");return;}
                for(String e:repo.collectionNames())if(!e.equals(old)&&e.equalsIgnoreCase(n)){message("Коллекция уже существует");return;}
                if(!old.isEmpty()){
                    repo.collectionNames.remove(old);
                    for(NativeLibrary.Entry i:repo.entries())if(i.collections.remove(old)){i.collections.add(n);repo.save(i);}
                    collection=n;
                }
                if(!repo.collectionNames.contains(n))repo.collectionNames.add(n);
                repo.saveSettings();refresh();
            }).setNegativeButton("Отмена",null).show();
    }
    private void removeCollection(String name){
        new AlertDialog.Builder(this).setTitle("Удалить коллекцию?").setMessage("Тайтлы и оценки останутся в списках.")
            .setPositiveButton("Удалить",(d,w)->{
                repo.collectionNames.remove(name);
                for(NativeLibrary.Entry i:repo.entries())if(i.collections.remove(name))repo.save(i);
                repo.saveSettings();collection="";refresh();
            }).setNegativeButton("Отмена",null).show();
    }
    static String format(NativeLibrary.Entry i,boolean detailed){
        String kind=KINDS.getOrDefault(i.kind,"");
        String status=ListChoice.status().getOrDefault(i.status,"");
        ArrayList<String> line=new ArrayList<>();
        if(!i.year.isEmpty())line.add(i.year);
        if(!kind.isEmpty())line.add(kind);
        if(detailed&&!status.isEmpty())line.add(status);
        return String.join(", ",line);
    }
    ImageView poster(NativeLibrary.Entry entry,int widthDp,int heightDp){
        return poster(entry,widthDp,heightDp,18,false);
    }
    private ImageView poster(NativeLibrary.Entry entry,int widthDp,int heightDp,int radius,boolean crop){
        ImageView v=new ImageView(this){
            private final Path mask=new Path();
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                super.onSizeChanged(w,h,oldW,oldH);
                mask.reset();float r=ui.dp(radius);mask.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);
            }
            @Override protected void onDraw(Canvas canvas){
                int save=canvas.save();canvas.clipPath(mask);super.onDraw(canvas);canvas.restoreToCount(save);
            }
        };
        v.setAdjustViewBounds(false);v.setScaleType(crop?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(ui.size(widthDp,heightDp));
        v.setBackground(ui.shape(ui.palette(0xffe7ded2,0xff322e2b,0xff10161e),radius,0));
        if(entry.poster==null||entry.poster.isEmpty())return v;
        String key=entry.poster;
        Bitmap cached=bitmaps.get(key);
        if(cached!=null){v.setImageBitmap(cached);return v;}
        v.setTag(key);
        images.execute(()->{
            try {
                Bitmap b=repo.poster(entry);
                if(b!=null){
                    bitmaps.put(key,b);
                    runOnUiThread(()->{
                        if(!isFinishing()&&key.equals(v.getTag())){
                            v.setImageBitmap(b);
                            if(v.isAttachedToWindow())ui.enter(v,2,0);
                        }
                    });
                }
            }catch(Exception ignored){}
        });
        return v;
    }

    private LinearLayout makeNav(){
        LinearLayout outer=ui.column();outer.setPadding(ui.dp(12),ui.dp(2),ui.dp(12),ui.dp(8));
        outer.setBackgroundColor(bg());
        nav=ui.row();
        nav.setPadding(ui.dp(3),ui.dp(5),ui.dp(3),ui.dp(2));
        nav.setBackground(ui.shape(ui.palette(0xfff4eee6,0xff282522,Color.BLACK),30,ui.amoled?border():0));
        String active=page;
        if(!rootPage(active)){
            active="detail".equals(page)? history.stream().map(r->r.page).filter(this::rootPage).findFirst().orElse("lists"):
              ("quick".equals(page)||"collections".equals(page))?"lists":"settings";
        }
        for(int j=0;j<ROOT_PAGES.length;j++){
            final String next=ROOT_PAGES[j];
            boolean currentTab=next.equals(active);
            LinearLayout tile=ui.column();tile.setGravity(Gravity.CENTER);
            tile.setBackground(ui.press(Color.TRANSPARENT,25,0));
            tile.setSelected(currentTab);tile.setContentDescription(ROOT_NAMES[j]);
            FrameLayout icon=new FrameLayout(this);
            if(currentTab)icon.setBackground(ui.shape(ui.palette(0xffe6d9cd,0xff4b433d,0xff172a43),99,0));
            icon.addView(new Symbol(next,ui.ink(currentTab?TEXT:MUTED)),
                new FrameLayout.LayoutParams(ui.dp(17),ui.dp(17),Gravity.CENTER));
            tile.addView(icon,ui.size(48,26));
            ui.gap(tile,3);
            TextView label=ui.text(ROOT_NAMES[j],11,currentTab?TEXT:MUTED);label.setGravity(Gravity.CENTER);
            if(currentTab)label.setTypeface(ui.strong());
            tile.addView(label,ui.size(-1,-2));ui.on(tile,()->go(next));
            nav.addView(tile,new LinearLayout.LayoutParams(0,ui.dp(48),1));
        }
        outer.addView(nav,ui.size(-1,-2));
        return outer;
    }
    private class Symbol extends View{
        final String mode;final int color;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path p=new Path();
        Symbol(String mode,int color){super(MainActivity.this);this.mode=mode;this.color=color;}
        @Override public void onDraw(Canvas c){
            super.onDraw(c);c.save();c.scale(getWidth()/20f,getHeight()/20f);
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.45f);
            paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            p.reset();
            switch (mode) {
                case "search":
                    c.drawCircle(8.5f,8.5f,4.7f,paint);c.drawLine(12,12,16,16,paint);break;
                case "more":
                    paint.setStyle(Paint.Style.FILL);
                    for(int j=0;j<3;j++)c.drawCircle(4.5f+j*5.5f,10f,1.35f,paint);
                    break;
                case "home":
                    p.moveTo(2,9);p.lineTo(10,3);p.lineTo(18,9);p.lineTo(18,17);p.lineTo(2,17);p.close();
                    p.moveTo(8,17);p.lineTo(8,12);p.lineTo(12,12);p.lineTo(12,17);c.drawPath(p,paint);break;
                case "lists":
                    c.drawRoundRect(4,3,16,17,1.3f,1.3f,paint);
                    c.drawLine(7,7,13,7,paint);c.drawLine(7,10,13,10,paint);c.drawLine(7,13,11,13,paint);break;
                case "layers":
                    c.translate(0.5f,-1);c.rotate(-15,10,10);
                    paint.setStyle(Paint.Style.FILL);paint.setColor(0xff818185);c.drawRoundRect(4,8,17,18,2,2,paint);
                    paint.setColor(0xffb3b3b8);c.drawRoundRect(3,5,16,15,2,2,paint);
                    paint.setColor(0xff737378);paint.setStyle(Paint.Style.STROKE);
                    c.drawLine(6,8,13,8,paint);c.drawLine(6,10,13,10,paint);c.drawLine(6,12,10,12,paint);break;
                default:
                    c.drawCircle(10,10,3,paint);
                    for(int i=0;i<8;i++){c.drawLine(10,2,10,4,paint);c.rotate(45,10,10);}break;
            }
            c.restore();
        }
    }

    void chooseBookmarkFile(){
        if(importing)return;
        // Some file managers advertise CSV as octet-stream instead of text/csv.
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try{startActivityForResult(intent,IMPORT_CODE);}
        catch(RuntimeException e){message("Не удалось открыть список файлов");}
    }

    private void runBookmarkImport(Uri document){
        if(importing)return;
        final BookmarkImport session=new BookmarkImport(repo);
        int run=++importRound;
        importing=true;bookmarkRows=null;importChecked=0;importTotal=0;importNote="";
        if(!"import".equals(page))go("import");else refresh();
        bookmarkTask=work.submit(()->{
            try(InputStream in=getContentResolver().openInputStream(document)){
                if(in==null)throw new IOException("Не удалось открыть CSV");
                try(Reader reader=new InputStreamReader(in,StandardCharsets.UTF_8.newDecoder())){
                    List<AnixartCsv.Bookmark> rows=AnixartCsv.read(reader);
                    runOnUiThread(()->updateImport(run,0,rows.size()));
                    List<BookmarkImport.Row> found=session.match(rows,(checked,total)->runOnUiThread(()->updateImport(run,checked,total)));
                    runOnUiThread(()->{
                        if(!isImportCurrent(run))return;
                        importing=false;bookmarkRows=found;
                        if("import".equals(page))refresh();
                    });
                }
            }catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            catch(IOException|RuntimeException invalid){
                runOnUiThread(()->{
                    if(!isImportCurrent(run))return;
                    importing=false;importNote="Не удалось прочитать CSV. Выбери экспорт закладок Anixart в UTF-8.";
                    if("import".equals(page))refresh();
                });
            }
        });
    }

    private boolean isImportCurrent(int run){return run==importRound&&!isFinishing()&&!isDestroyed();}
    void bindImportProgress(TextView text){importProgress=text;paintImportProgress();}
    private void updateImport(int run,int checked,int total){
        if(!isImportCurrent(run))return;
        importChecked=checked;importTotal=total;
        if("import".equals(page))paintImportProgress();
    }
    private void paintImportProgress(){
        if(importProgress!=null)importProgress.setText(importTotal>0
            ?"Сопоставляю закладки: "+importChecked+" / "+importTotal:"Читаю CSV…");
    }
    void cancelBookmarkImport(){
        importRound++;
        if(bookmarkTask!=null)bookmarkTask.cancel(true);
        importing=false;importNote="Импорт отменён. Списки не изменились.";refresh();
    }
    void manualBookmarkSearch(String title,java.util.function.Consumer<List<NativeLibrary.Entry>> done){
        int run=importRound;
        BookmarkImport search=new BookmarkImport(repo);
        work.execute(()->{
            List<NativeLibrary.Entry> result=null;
            try{result=search.search(title);}
            catch(IOException|RuntimeException ignored){}
            catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            List<NativeLibrary.Entry> found=result;
            runOnUiThread(()->{
                if(!isImportCurrent(run)||!"import".equals(page))return;
                done.accept(found);
            });
        });
    }
    void applyBookmarkImport(){
        if(bookmarkRows==null||importing)return;
        int[] counts=repo.importBookmarks(bookmarkRows);
        bookmarkRows=null;importRound++;
        importNote="Добавлено: "+counts[0]+". Уже в библиотеке: "+counts[1]+". Пропущено: "+counts[2]+".";
        refresh();
    }

    void saveExport(String body,String format){
        byte[] bytes=exportBytes(body,format);if(bytes==null||pendingExport!=null)return;
        pendingExport=bytes;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime(format));intent.putExtra(Intent.EXTRA_TITLE,"anibase-library."+format);
        try{startActivityForResult(intent,EXPORT_CODE);}
        catch(RuntimeException e){pendingExport=null;message("Не удалось открыть сохранение файла");}
    }
    void shareExport(String body,String format){
        byte[] bytes=exportBytes(body,format);if(bytes==null)return;
        work.execute(()->{
            try{
                Uri uri=ExportShareProvider.prepare(this,bytes,format);
                runOnUiThread(()->{
                    if(isFinishing())return;
                    Intent send=new Intent(Intent.ACTION_SEND).setType(mime(format)).putExtra(Intent.EXTRA_STREAM,uri);
                    send.setClipData(ClipData.newRawUri("Экспорт библиотеки",uri));
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send,"Поделиться файлом"));
                });
            }catch(IOException|RuntimeException e){message("Не удалось подготовить файл");}
        });
    }
    private byte[] exportBytes(String body,String ext){
        if(body==null||body.isEmpty()||!"csv".equals(ext)&&!"jsonl".equals(ext))return null;
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>8_000_000){message("Файл слишком большой. Экспортируй списки отдельно.");return null;}
        return bytes;
    }
    private static String mime(String format){return "csv".equals(format)?"text/csv":"application/x-ndjson";}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==IMPORT_CODE){
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null)runBookmarkImport(data.getData());
            return;
        }
        if(requestCode!=EXPORT_CODE)return;
        byte[] bytes=pendingExport;pendingExport=null;
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||bytes==null)return;
        Uri uri=data.getData();
        work.execute(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException("No output");out.write(bytes);
            }catch(IOException|RuntimeException e){message("Не удалось сохранить файл");return;}
            message("Файл сохранён");
        });
    }
    void message(String text){runOnUiThread(()->{if(!isFinishing())Toast.makeText(this,text,Toast.LENGTH_SHORT).show();});}
    private void closeKeyboard(){
        View focus=getCurrentFocus();if(focus!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(),0);
    }
    @Override protected void onDestroy(){
        handler.removeCallbacksAndMessages(null);cancelFilterHeight();requestRound++;importRound++;work.shutdownNow();images.shutdownNow();bitmaps.evictAll();super.onDestroy();
    }
}
