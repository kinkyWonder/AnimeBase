package io.github.kinkywonder.animebase;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.Switch;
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
import java.util.LinkedHashSet;

import static io.github.kinkywonder.animebase.NativeUi.*;

public final class MainActivity extends Activity {
    private static final String[] TAB_NAMES={"Главная","Онгоинги","Анонсы"};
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
    private final LruCache<String,Long> missingPosters=new LruCache<>(280);
    // Only attached, nearby views request and retain decoded posters. The disk cache
    // remains canonical per anime and two on-screen copies share the same job.
    private final LinkedHashSet<PosterView> posterViews=new LinkedHashSet<>();
    private final Map<String,PosterLoad> pendingPosters=new HashMap<>();
    private final int[] coordinates=new int[2];
    private boolean posterCheckScheduled;
    private static final class PosterLoad {
        final ArrayList<PosterView> views=new ArrayList<>();
        volatile boolean needed=true;
    }
    private final ArrayDeque<Route> history=new ArrayDeque<>();
    private final Map<String,Integer> scrolls=new HashMap<>();
    private final LruCache<String,Integer> libraryWindows=new LruCache<>(12);
    private static final int LIBRARY_CHUNK=40;
    private final ArrayList<NativeLibrary.Entry> result=new ArrayList<>();
    private Map<String,String> knownGenres=new LinkedHashMap<>(), rxGenres=new LinkedHashMap<>();
    private final NativeBrowseFilters browseFilters=new NativeBrowseFilters(), searchFilters=new NativeBrowseFilters(),
        adultFilters=new NativeBrowseFilters();
    private SharedPreferences browsePreferences;
    private NativeBrowseFilters appliedFilters(){return adultOnly()?adultFilters:searchTab()?searchFilters:browseFilters;}
    private String query="";
    private boolean rxSearch;
    private Runnable pendingCatalog;
    private int catalogTab=0,listTab=0,catalogPage=0;
    private volatile int requestRound;
    private final int[] sorts={0,0,0,0};
    private final String[] listFilters={"","","",""};
    private String page="home", collection="";
    private boolean showFilters=true, catalogWorking, catalogMore, catalogOffline, updatingSearch;
    private String catalogKey="";
    private int enterDirection, nextReveal=-1;
    private ValueAnimator filterHeight;
    // A document-provider write must finish even if Android replaces this Activity.
    private static final ExecutorService EXPORT_IO=Executors.newSingleThreadExecutor();
    private static final String EXPORT_STATE="pending-export-id";
    private PendingExport exportDrafts;
    private String pendingExportId;
    private boolean exportBusy;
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
        exportDrafts=new PendingExport(getNoBackupFilesDir());
        if(saved!=null){
            pendingExportId=saved.getString(EXPORT_STATE);
            if(pendingExportId!=null)page="export";
        }
        final String restoredDraft=pendingExportId;
        EXPORT_IO.execute(()->exportDrafts.prune(restoredDraft));
        browsePreferences=getSharedPreferences("catalog-filters-v1",MODE_PRIVATE);
        browseFilters.restore(browsePreferences,"browse");
        searchFilters.restore(browsePreferences,"search");
        adultFilters.restore(browsePreferences,"rx");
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
        current=repo.withPersonal(entry);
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
    private void normalizeFormat(){if(!repo.adultEnabled)rxSearch=false;}
    private boolean adultOnly(){return rxSearch&&repo.adultEnabled;}
    private boolean searchTab(){return adultOnly()||!query.trim().isEmpty();}
    private CatalogQuery buildQuery(){
        CatalogQuery.Feed feed=searchTab()?CatalogQuery.Feed.SEARCH:catalogTab==1?CatalogQuery.Feed.ONGOING:
            catalogTab==2?CatalogQuery.Feed.ANNOUNCEMENTS:CatalogQuery.Feed.TRENDING;
        NativeBrowseFilters f=appliedFilters();
        return new CatalogQuery(feed,query.trim(),f.fromYear,f.toYear,f.includeKinds,f.excludeKinds,
            f.includeGenres,f.excludeGenres,adultOnly(),f.status);
    }
    private int panel(){return ui.palette(0xfff3ece4,0xff302c29,Color.BLACK);}
    private void redraw(int y){
        // A related-title route or a dialog can outlive a network result or a local edit.
        if("detail".equals(page)&&current!=null)current=repo.withPersonal(current);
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
        scroll.setOnScrollChangeListener((v,x,pos,oldX,oldY)->schedulePosterCheck());
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->schedulePosterCheck());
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
        filters=ui.column();LinearLayout.LayoutParams fl=ui.size(-1,-2);fl.topMargin=ui.dp(8);header.addView(filters,fl);
        homeTabs=ui.row();LinearLayout.LayoutParams tabSize=ui.size(-1,44);tabSize.topMargin=ui.dp(8);header.addView(homeTabs,tabSize);
        ui.on(tile,this::toggleFilters);
        searchBox.setOnEditorActionListener((v,a,event)->{closeKeyboard();return true;});
        searchBox.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                if(updatingSearch)return;
                boolean beforeSearch=searchTab();
                query=s.toString();
                if(beforeSearch!=searchTab())paintHomeNav();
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
        if(searchBox!=null)searchBox.setHint(adultOnly()?"Поиск RX 18+":"Поиск аниме");
        drawTabs(homeTabs,TAB_NAMES,searchTab()?-1:catalogTab,index->{
            query="";rxSearch=false;updatingSearch=true;searchBox.setText("");updatingSearch=false;
            searchBox.clearFocus();closeKeyboard();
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
        final int width=owner.getWidth()>0?owner.getWidth():Math.max(ui.dp(160),getResources().getDisplayMetrics().widthPixels-ui.dp(32));
        if(showFilters)owner.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        final int toHeight=showFilters?owner.getMeasuredHeight():0,toGap=showFilters?ui.dp(8):0;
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
        if(repo.adultEnabled){
            Switch mode=new Switch(this);
            mode.setText("Поиск по 18+ аниме");mode.setTextSize(13);mode.setTypeface(ui.strong());
            mode.setTextColor(ui.ink(TEXT));mode.setPadding(ui.dp(4),0,ui.dp(3),0);
            mode.setChecked(adultOnly());mode.setContentDescription("Поиск только по тайтлам рейтинга RX");
            filters.addView(mode,ui.size(-1,43));
            mode.setOnCheckedChangeListener((w,on)->{
                rxSearch=on;
                paintHomeNav();loadCatalog(false,false);
            });
        }
        final NativeBrowseFilters f=appliedFilters();
        final Map<String,String> genres=adultOnly()?rxGenres:knownGenres;
        Map<String,String> formatNames=new LinkedHashMap<>(KINDS);
        formatNames.put("cm","Реклама");formatNames.put("pv","Проморолик");
        LinearLayout row=ui.row();
        filters.addView(row,ui.size(-1,38));
        addFilter(row,NativeBrowseFilters.label("Жанры",f.includeGenres,f.excludeGenres),()->{
            closeKeyboard();
            NativeBrowseFilters.choices(this,"Жанры",genres,f.includeGenres,f.excludeGenres,this::catalogChanged);
        });
        addFilter(row,NativeBrowseFilters.label("Форматы",f.includeKinds,f.excludeKinds),()->{
            closeKeyboard();
            NativeBrowseFilters.choices(this,"Форматы",formatNames,f.includeKinds,f.excludeKinds,this::catalogChanged);
        });
        addFilter(row,f.yearsLabel(),()->{closeKeyboard();f.years(this,this::catalogChanged);});
        if(searchTab())addFilter(row,ListChoice.status().getOrDefault(f.status,"Статус"),()->{
            closeKeyboard();choose("Статус",f.status,ListChoice.status(),v->{f.status=v;catalogChanged();});
        });
    }
    private void catalogChanged(){
        NativeBrowseFilters settings=appliedFilters();
        settings.persist(browsePreferences,adultOnly()?"rx":searchTab()?"search":"browse");
        paintFilters();loadCatalog(false,false);
    }
    private void addFilter(LinearLayout row,String label,Runnable action){
        TextView button=ui.action(label+"  ▾",action);
        button.setSingleLine(true);button.setEllipsize(TextUtils.TruncateAt.END);button.setTextSize(11);
        button.setPadding(ui.dp(5),0,ui.dp(5),0);button.setMinHeight(ui.dp(38));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ui.dp(38),1);
        if(row.getChildCount()>0)p.leftMargin=ui.dp(5);
        row.addView(button,p);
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
        final String expectedHost=repo.host;
        for(boolean adult:new boolean[]{false,true}){
            if(adult&&!repo.adultEnabled)continue;
            work.execute(()->{try{
                Map<String,String> data=repo.genres(adult);
                if(data!=null&&!data.isEmpty())runOnUiThread(()->{
                    if(isFinishing()||!expectedHost.equals(repo.host)||adult&&!repo.adultEnabled)return;
                    if(adult)rxGenres=new LinkedHashMap<>(data);else knownGenres=new LinkedHashMap<>(data);
                    if("home".equals(page)&&adult==adultOnly())paintFilters();
                });
            }catch(Exception ignored){}});
        }
    }
    private void loadCatalog(boolean append,boolean force){
        if(!"home".equals(page)||results==null)return;
        normalizeFormat();
        final CatalogQuery requestQuery=buildQuery();
        NativeBrowseFilters f=appliedFilters();
        String key=repo.host+"\n"+repo.adultEnabled+"\n"+repo.minYear+"\n"+repo.hideOna+"\n"+repo.suppressedListsMask+
            "\n"+catalogTab+"\n"+searchTab()+"\n"+adultOnly()+"\n"+query.trim()+"\n"+f.fromYear+"\n"+f.toYear+
            "\n"+f.status+"\n"+f.includeKinds+"\n"+f.excludeKinds+"\n"+f.includeGenres+"\n"+f.excludeGenres;
        if(!append&&!force&&key.equals(catalogKey)){paintCatalog();return;}
        if(append&&(!catalogMore||catalogWorking))return;
        if(!append){
            result.clear();catalogPage=0;catalogMore=false;catalogKey=key;nextReveal=-1;
        }
        catalogOffline=false;catalogWorking=true;
        paintCatalog();
        final int request=++requestRound,cursor=catalogPage;
        if(pendingCatalog!=null)handler.removeCallbacks(pendingCatalog);
        pendingCatalog=()->work.execute(()->{
            CatalogPager.Result<NativeLibrary.Entry> loaded=CatalogPager.load(cursor,PAGE_SIZE,n->{
                if(requestRound!=request)throw new IOException("Superseded search");
                List<NativeLibrary.Entry> visible=repo.search(requestQuery,n);
                return new CatalogPager.Batch<>(visible,repo.currentPageRawCount());
            });
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||requestRound!=request)return;
                catalogWorking=false;catalogOffline=loaded.failed;
                nextReveal=append?result.size():0;
                LinkedHashSet<String> seen=new LinkedHashSet<>();
                for(NativeLibrary.Entry item:result)seen.add(item.key);
                for(NativeLibrary.Entry item:loaded.visible)if(seen.add(item.key))result.add(item);
                catalogPage=loaded.lastPage;catalogMore=loaded.hasMore;
                if("home".equals(page))paintCatalog();
            });
        });
        handler.postDelayed(pendingCatalog,append||query.trim().isEmpty()?15:260);
    }
    private boolean matchesSaved(NativeLibrary.Entry i,CatalogQuery requestQuery){
        if(!repo.isCatalogVisible(i,requestQuery))return false;
        if(!searchTab()&&catalogTab==0)return false; // saved entries have no trustworthy trend rank
        String q=query.toLowerCase(Locale.ROOT).trim();
        return !searchTab()||q.isEmpty()||(i.name()+" "+i.title+" "+i.original).toLowerCase(Locale.ROOT).contains(q);
    }
    private boolean visible(NativeLibrary.Entry entry){return repo.visible(entry);}
    private void paintCatalog(){
        if(results==null||!"home".equals(page))return;
        LinkedHashMap<String,NativeLibrary.Entry> display=new LinkedHashMap<>();
        CatalogQuery activeQuery=buildQuery();
        for(NativeLibrary.Entry raw:result){
            if(!repo.isCatalogVisible(raw,activeQuery))continue;
            // Keep the latest remote metadata; personal attributes may have changed on detail.
            NativeLibrary.Entry entry=repo.withPersonal(raw);display.putIfAbsent(entry.key,entry);
        }
        if(catalogOffline||searchTab()&&!query.trim().isEmpty())
            for(NativeLibrary.Entry entry:repo.entries())
                if(matchesSaved(entry,activeQuery))display.putIfAbsent(entry.key,entry);
        if(catalogWorking&&!catalogOffline&&display.isEmpty()&&results.getChildCount()==1
                &&"catalog-loading".equals(results.getChildAt(0).getTag()))return;
        results.removeAllViews();
        if(catalogOffline){
            addMessage(results,catalogPage>0?"Следующая страница не загрузилась. Предыдущие результаты сохранены.":
                "Каталог недоступен. Ниже сохранённые результаты, если они есть.");
            results.addView(ui.action("Повторить",()->loadCatalog(true,false)),ui.size(-1,43));
            ui.gap(results,8);
        }
        if(!searchTab()&&catalogTab==0&&!catalogWorking&&!catalogOffline){
            addMessage(results,"Популярные релизы за 90 дней");
            ui.gap(results,6);
        }
        final int revealFrom=nextReveal;nextReveal=-1;
        int order=0;
        for(NativeLibrary.Entry i:display.values()){
            View tile=addCard(results,i,false);
            if(revealFrom>=0&&order>=revealFrom&&order<revealFrom+5)ui.enter(tile,5,(order-revealFrom)*25L);
            order++;
        }
        if(catalogWorking)addLoading(results);
        else if(display.isEmpty()&&!catalogOffline)addMessage(results,catalogMore?
            "На просмотренных страницах совпадений пока нет. Можно проверить ещё.":"Ничего не найдено");
        if(catalogMore&&!catalogWorking&&!catalogOffline)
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
            if(!repo.libraryVisible(i)||i.list!=listTab)continue;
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
        showLibraryRows("list:"+listTab+":"+sorts[listTab]+":"+listFilters[listTab],list,i->addCard(body,i,true));
        if(list.isEmpty())addMessage(body,"Здесь пока нет тайтлов");
    }
    // Mount a large imported library in chunks; filtering, sorting and counts
    // always use every record. Keep the loaded length when returning from detail.
    void showLibraryRows(String key,List<NativeLibrary.Entry> items,java.util.function.Consumer<NativeLibrary.Entry> draw){
        Integer restored=libraryWindows.get(key);
        addLibraryChunk(key,items,draw,0,restored==null?LIBRARY_CHUNK:restored);
    }
    private void addLibraryChunk(String key,List<NativeLibrary.Entry> items,java.util.function.Consumer<NativeLibrary.Entry> draw,int start,int requested){
        int end=Math.min(requested,items.size());
        for(int i=start;i<end;i++)draw.accept(items.get(i));
        if(end>=items.size())return;
        LinearLayout owner=body;
        TextView more=ui.action("Показать ещё · "+end+" из "+items.size(),()->{});
        ui.on(more,()->{
            if(body!=owner||more.getParent()!=owner)return;
            owner.removeView(more);
            int next=Math.min(end+LIBRARY_CHUNK,items.size());
            libraryWindows.put(key,next);
            addLibraryChunk(key,items,draw,end,next);
        });
        owner.addView(more,ui.size(-1,46));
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
            if(i.list!=listTab||!repo.libraryVisible(i))continue;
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
        FrameLayout surface=new FrameLayout(this);
        surface.setBackground(ui.gradient(ui.palette(0xfffffbf4,0xff342f2b,Color.BLACK),ui.palette(0xffefe8de,0xff2a2724,Color.BLACK),25,ui.amoled?border():0));
        surface.setClipToOutline(true);ui.ripple(surface,25);
        LinearLayout shell=ui.column(), line=ui.row();
        line.setGravity(Gravity.TOP);line.setPadding(ui.dp(10),ui.dp(10),ui.dp(10),ui.dp(10));
        View image=poster(item,78,109,17,true);LinearLayout.LayoutParams pp=ui.size(78,109);
        LinearLayout content=ui.column();content.setPadding(repo.coverRight?0:ui.dp(11),0,repo.coverRight?ui.dp(11):0,0);
        if(repo.coverRight){line.addView(content,new LinearLayout.LayoutParams(0,-2,1));line.addView(image,pp);}
        else{line.addView(image,pp);line.addView(content,new LinearLayout.LayoutParams(0,-2,1));}
        LinearLayout header=ui.row();header.setGravity(Gravity.TOP);
        int titleSize="large".equals(repo.size)?22:"small".equals(repo.size)?17:19;
        TextView title=ui.text(item.name(),titleSize,TEXT);title.setTypeface(ui.strong());
        title.setMaxLines(item.name().length()>78?4:3);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(0,ui.dp(3),0,ui.dp(2));header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout menu=new FrameLayout(this);menu.addView(new Symbol("more",ui.ink(MUTED)),
            new FrameLayout.LayoutParams(ui.dp(18),ui.dp(18),Gravity.CENTER));
        menu.setBackground(ui.press(Color.TRANSPARENT,99,0));menu.setContentDescription("Действия: "+item.name());
        header.addView(menu,ui.size(37,44));ui.on(menu,()->cardMenu(menu,item));content.addView(header,ui.size(-1,-2));
        String metadata=format(item,!inList&&searchTab());
        if(!metadata.isEmpty()){
            TextView meta=ui.text(metadata,"large".equals(repo.size)?14:12,MUTED);meta.setMaxLines(2);content.addView(meta,ui.size(-1,-2));
        }
        if(!item.genres.isEmpty()){
            TextView genres=ui.text(String.join(", ",item.genres),12,MUTED);genres.setMaxLines(2);
            genres.setEllipsize(TextUtils.TruncateAt.END);genres.setPadding(0,ui.dp(4),0,0);content.addView(genres,ui.size(-1,-2));
        }
        boolean rating=inList&&repo.overall(item)>=0;
        if(rating||item.list>=0&&item.list<repo.labels.length&&(!inList||item.list==1)){
            TextView badge=ui.text(rating?repo.ratingLabel(item):repo.labels[item.list],rating?14:11,TEXT);
            badge.setTypeface(ui.strong());badge.setPadding(ui.dp(9),ui.dp(5),ui.dp(9),ui.dp(5));
            badge.setBackground(ui.shape(ui.palette(0xffeee3d7,0xff36312d,0xff172335),99,0));
            LinearLayout.LayoutParams badgeSize=ui.size(-2,-2);badgeSize.topMargin=ui.dp(7);content.addView(badge,badgeSize);
        }
        shell.addView(line,ui.size(-1,-2));surface.addView(shell,new FrameLayout.LayoutParams(-1,-2));
        ui.on(surface,()->openDetail(item));return surface;
    }
    private View addCard(LinearLayout parent,NativeLibrary.Entry item,boolean inList){
        LinearLayout.LayoutParams p=ui.size(-1,-2);p.bottomMargin=ui.dp(10);
        FrameLayout tile=card(item,inList);parent.addView(tile,p);
        return tile;
    }
    private void cardMenu(View anchor,NativeLibrary.Entry item){
        PopupMenu m=new PopupMenu(this,anchor);
        for(int i=0;i<repo.labels.length;i++){
            android.view.MenuItem action=m.getMenu().add(1,i,i,repo.labels[i]);
            if(i==item.list)action.setCheckable(true).setChecked(true);
        }
        m.getMenu().add(2,20,20,repo.isHidden(item.key)?"Вернуть в каталог":"Скрыть из каталога");
        m.setOnMenuItemClickListener(it->{
            if(it.getItemId()==20){boolean hidden=!repo.isHidden(item.key);repo.setHidden(item,hidden);invalidateCatalog();message(hidden?"Скрыто из каталога. Закладки на месте.":"Снова видно в каталоге.");}
            else{
                item.list=it.getItemId();if(item.addedAt<=0)item.addedAt=System.currentTimeMillis();
                repo.save(item);invalidateCatalog();message("Список: "+repo.labels[item.list]);
            }
            refresh();return true;
        });m.show();
    }

    private void renderCollections(){
        ui.heading(body,collection.isEmpty()?"Коллекции":collection,38,10);
        if(collection.isEmpty()){
            body.addView(ui.action("Новая коллекция",()->CollectionEditor.open(this,"",null,this::refresh)),ui.size(-1,46));
            ui.gap(body,9);
            for(String name:repo.collectionNames()){
                String chosen=name;
                TextView t=ui.action(name,()->{collection=chosen;redraw(0);});t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
                t.setPadding(ui.dp(14),ui.dp(9),ui.dp(14),ui.dp(9));
                LinearLayout.LayoutParams p=ui.size(-1,-2);p.bottomMargin=ui.dp(5);body.addView(t,p);
            }
            return;
        }
        String chosen=collection;
        LinearLayout actions=ui.row();
        actions.addView(ui.action("‹ Коллекции",()->{collection="";redraw(0);}),new LinearLayout.LayoutParams(0,ui.dp(44),1));
        TextView edit=ui.action("Изменить состав",()->CollectionEditor.open(this,chosen,null,this::refresh));
        LinearLayout.LayoutParams editPos=new LinearLayout.LayoutParams(0,ui.dp(44),1.2f);editPos.setMarginStart(ui.dp(5));
        actions.addView(edit,editPos);
        TextView menu=ui.action("⋮",()->{});menu.setContentDescription("Действия с коллекцией");
        actions.addView(menu,ui.size(42,44));ui.on(menu,()->{
            PopupMenu popup=new PopupMenu(this,menu);
            popup.getMenu().add(0,1,0,"Переименовать");
            popup.getMenu().add(0,2,1,"Удалить коллекцию");
            popup.setOnMenuItemClickListener(it->{if(it.getItemId()==1)renameCollection(chosen);else removeCollection(chosen);return true;});
            popup.show();
        });
        body.addView(actions,ui.size(-1,-2));ui.gap(body,10);
        ArrayList<NativeLibrary.Entry> members=new ArrayList<>();
        for(NativeLibrary.Entry entry:repo.entries())if(repo.libraryVisible(entry)&&entry.collections.contains(chosen))members.add(entry);
        showLibraryRows("collection:"+chosen,members,entry->addCard(body,entry,true));
        if(members.isEmpty())addMessage(body,"В коллекции пока нет тайтлов");
    }
    private void renameCollection(String old){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(old);input.selectAll();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Переименовать коллекцию").setView(input)
            .setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=input.getText().toString().trim();
            if(name.isEmpty()||name.length()>80){input.setError("От 1 до 80 символов");return;}
            for(String e:repo.collectionNames())if(!e.equals(old)&&e.equalsIgnoreCase(name)){input.setError("Такая коллекция уже есть");return;}
            repo.renameCollection(old,name);collection=name;dialog.dismiss();refresh();
        });
    }
    private void removeCollection(String name){
        new AlertDialog.Builder(this).setTitle("Удалить коллекцию?").setMessage("Тайтлы и оценки останутся в списках.")
            .setPositiveButton("Удалить",(d,w)->{repo.deleteCollection(name);collection="";refresh();})
            .setNegativeButton("Отмена",null).show();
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
    void clearPosterMisses(){missingPosters.evictAll();}
    ImageView poster(NativeLibrary.Entry entry,int widthDp,int heightDp){
        return poster(entry,widthDp,heightDp,18,false);
    }
    private ImageView poster(NativeLibrary.Entry entry,int widthDp,int heightDp,int radius,boolean crop){
        PosterView v=new PosterView(entry,radius);
        v.setAdjustViewBounds(false);v.setScaleType(crop?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(ui.size(widthDp,heightDp));
        v.setBackground(ui.shape(ui.palette(0xffe7ded2,0xff322e2b,0xff10161e),radius,0));
        return v;
    }
    private final class PosterView extends ImageView {
        final NativeLibrary.Entry entry;
        final String cacheKey,missingKey;
        final int radius;
        final Path mask=new Path();
        boolean active;
        PosterView(NativeLibrary.Entry entry,int radius){
            super(MainActivity.this);this.entry=entry;this.radius=radius;
            cacheKey=repo.posterCacheKey(entry);
            missingKey=cacheKey+'|'+entry.poster+'|'+entry.posterAlt+'|'+entry.malId;
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            super.onSizeChanged(w,h,oldW,oldH);
            mask.reset();float r=ui.dp(radius);mask.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);
            schedulePosterCheck();
        }
        @Override protected void onDraw(Canvas canvas){
            int save=canvas.save();canvas.clipPath(mask);super.onDraw(canvas);canvas.restoreToCount(save);
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if(!cacheKey.isEmpty()){posterViews.add(this);schedulePosterCheck();}
        }
        @Override protected void onDetachedFromWindow(){
            posterViews.remove(this);setActive(false);super.onDetachedFromWindow();
        }
        void setActive(boolean on){
            if(active==on)return;
            active=on;
            if(on){requestPoster(this);return;}
            setImageDrawable(null); // ScrollView keeps off-screen Views, not their Bitmaps.
            PosterLoad job=pendingPosters.get(cacheKey);
            if(job!=null&&job.views.remove(this)&&job.views.isEmpty()){
                job.needed=false;pendingPosters.remove(cacheKey);
            }
        }
    }
    private void schedulePosterCheck(){
        if(posterCheckScheduled||isFinishing()||isDestroyed())return;
        posterCheckScheduled=true;
        handler.postDelayed(()->{
            posterCheckScheduled=false;
            if(scroll==null||!scroll.isAttachedToWindow()||isFinishing()||isDestroyed())return;
            scroll.getLocationInWindow(coordinates);int top=coordinates[1],height=scroll.getHeight();
            int margin=Math.min(height/2,ui.dp(180));
            for(PosterView view:posterViews){
                view.getLocationInWindow(coordinates);
                view.setActive(PosterWindow.contains(coordinates[1]-top,view.getHeight(),height,margin));
            }
        },24);
    }
    private void requestPoster(PosterView view){
        NativeLibrary.Entry entry=view.entry;
        String key=view.cacheKey;
        if(!repo.canLoadPoster(entry)||images.isShutdown())return;
        Bitmap cached=bitmaps.get(key);
        if(cached!=null){view.setImageBitmap(cached);return;}
        Long failedAt=missingPosters.get(view.missingKey);
        if(failedAt!=null&&android.os.SystemClock.elapsedRealtime()-failedAt<90_000L)return;
        PosterLoad existing=pendingPosters.get(key);
        if(existing!=null){existing.views.add(view);return;}
        PosterLoad job=new PosterLoad();job.views.add(view);pendingPosters.put(key,job);
        final String missingKey=view.missingKey;
        images.execute(()->{
            if(!job.needed)return;
            Bitmap bitmap=repo.poster(entry);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||pendingPosters.get(key)!=job)return;
                pendingPosters.remove(key);
                if(bitmap==null){missingPosters.put(missingKey,android.os.SystemClock.elapsedRealtime());return;}
                bitmaps.put(key,bitmap);
                for(PosterView target:job.views)if(target.active&&repo.canLoadPoster(target.entry)){
                    target.setImageBitmap(bitmap);if(target.isAttachedToWindow())ui.enter(target,2,0);
                }
            });
        });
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

    void exportFile(NativeLibrary.ExportOptions selected,boolean share){
        if(exportBusy||pendingExportId!=null){message("Экспорт уже готовится");return;}
        exportBusy=true;
        final NativeLibrary.ExportOptions options=selected.snapshot();
        final String format=options.csv?"csv":"jsonl";
        EXPORT_IO.execute(()->{
            try{
                String body=repo.export(options);
                if(body.isEmpty())throw new IOException("Нет записей для экспорта");
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                if(bytes.length>PendingExport.MAX_BYTES){
                    runOnUiThread(()->{exportBusy=false;message("Файл слишком большой. Экспортируй списки отдельно.");});return;
                }
                if(share){
                    Uri uri=ExportShareProvider.prepare(getApplicationContext(),bytes,format);
                    runOnUiThread(()->{
                        exportBusy=false;if(!canPresentExport())return;
                        Intent send=new Intent(Intent.ACTION_SEND).setType(mime(format)).putExtra(Intent.EXTRA_STREAM,uri);
                        send.setClipData(ClipData.newRawUri("Экспорт библиотеки",uri));
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try{startActivity(Intent.createChooser(send,"Поделиться файлом"));}
                        catch(RuntimeException e){message("Не удалось открыть список приложений");}
                    });
                }else{
                    String id=exportDrafts.prepare(bytes);
                    runOnUiThread(()->openExportPicker(id,format));
                }
            }catch(IOException|RuntimeException e){
                runOnUiThread(()->{exportBusy=false;if(canPresentExport())message("Не удалось подготовить файл");});
            }
        });
    }
    private boolean canPresentExport(){return !isFinishing()&&!isDestroyed()&&"export".equals(page);}
    private void openExportPicker(String id,String format){
        exportBusy=false;
        if(!canPresentExport()){EXPORT_IO.execute(()->exportDrafts.discard(id));return;}
        pendingExportId=id;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime(format));intent.putExtra(Intent.EXTRA_TITLE,"anibase-library."+format);
        try{startActivityForResult(intent,EXPORT_CODE);}
        catch(RuntimeException e){pendingExportId=null;EXPORT_IO.execute(()->exportDrafts.discard(id));message("Не удалось открыть сохранение файла");}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(pendingExportId!=null)state.putString(EXPORT_STATE,pendingExportId);
    }
    private static String mime(String format){return "csv".equals(format)?"text/csv":"application/x-ndjson";}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==IMPORT_CODE){
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null)runBookmarkImport(data.getData());
            return;
        }
        if(requestCode!=EXPORT_CODE)return;
        String id=pendingExportId;pendingExportId=null;
        if(resultCode!=RESULT_OK||data==null||data.getData()==null){EXPORT_IO.execute(()->exportDrafts.discard(id));return;}
        Uri uri=data.getData();
        final android.content.Context app=getApplicationContext();
        EXPORT_IO.execute(()->{
            boolean ok=false;
            try{
                if(!exportDrafts.exists(id))throw new IOException("Missing export");
                try(OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")){
                    exportDrafts.copyTo(id,out);
                }
                ok=true;
            }catch(IOException|RuntimeException ignored){/* Never report a partially written document as saved. */}
            finally{exportDrafts.discard(id);}
            final String result=ok?"Файл сохранён":"Не удалось записать файл. Повтори экспорт.";
            new Handler(Looper.getMainLooper()).post(()->Toast.makeText(app,result,Toast.LENGTH_SHORT).show());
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
