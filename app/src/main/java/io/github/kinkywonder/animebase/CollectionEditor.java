package io.github.kinkywonder.animebase;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

import io.github.kinkywonder.animebase.NativeLibrary.Entry;

/** One draft selection survives text changes, pages, and switching between saved and global results. */
final class CollectionEditor {
    private final MainActivity a;
    private final String existing;
    private final Runnable saved;
    private final List<Entry> library=new ArrayList<>();
    private final LinkedHashMap<String,Entry> selected=new LinkedHashMap<>();
    private final LinkedHashMap<String,Entry> remote=new LinkedHashMap<>();
    private final List<Entry> displayed=new ArrayList<>();
    private AlertDialog dialog;
    private EditText name,query;
    private TextView status,count,loadMore,localTab,globalTab,chosenTab;
    private Switch adult;
    private boolean global,onlyChosen,loading,hasMore,failed;
    private int page,round;
    private final Rows rows=new Rows();

    private CollectionEditor(MainActivity a,String collection,Entry seed,Runnable saved) {
        this.a=a;existing=collection;this.saved=saved;
        for(Entry item:a.repo.entries()){
            if(!a.repo.libraryVisible(item))continue;
            if(item.list>=0||(!existing.isEmpty()&&item.collections.contains(existing)))library.add(item);
            if(!existing.isEmpty()&&item.collections.contains(existing))selected.put(item.key,item);
        }
        library.sort((x,y)->x.name().compareToIgnoreCase(y.name()));
        if(seed!=null){selected.put(seed.key,seed);if(library.stream().noneMatch(x->x.key.equals(seed.key)))library.add(0,seed);}
    }

    static void open(MainActivity a,String collection,Entry seed,Runnable saved){
        new CollectionEditor(a,collection,seed,saved).show();
    }

    private void show(){
        LinearLayout outer=a.ui.column();
        outer.setPadding(a.ui.dp(14),0,a.ui.dp(14),a.ui.dp(6));
        if(existing.isEmpty()){
            name=field("Название коллекции");outer.addView(name,a.ui.size(-1,-2));
        }
        LinearLayout modes=a.ui.row();
        localTab=a.ui.action("Закладки",()->scope(false,false));
        globalTab=a.ui.action("Каталог",()->scope(true,false));
        chosenTab=a.ui.action("Выбрано",()->scope(false,true));
        for(TextView tab:new TextView[]{localTab,globalTab,chosenTab}){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,a.ui.dp(42),1);
            if(tab!=localTab)p.setMarginStart(a.ui.dp(5));
            modes.addView(tab,p);
        }
        outer.addView(modes,a.ui.size(-1,-2));
        adult=new Switch(a);adult.setText("Поиск по 18+ аниме");adult.setTextColor(a.ui.ink(NativeUi.TEXT));
        adult.setVisibility(View.GONE);adult.setMinHeight(a.ui.dp(44));outer.addView(adult,a.ui.size(-1,-2));
        adult.setOnCheckedChangeListener((w,on)->{
            if(global){resetRemote();if(!query.getText().toString().trim().isEmpty())search(false);}
        });
        query=field("Найти в закладках");
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v,action,event)->{
            if(!global)return false;
            ((android.view.inputmethod.InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(query.getWindowToken(),0);
            search(false);return true;
        });
        LinearLayout search=a.ui.row();search.setGravity(Gravity.CENTER_VERTICAL);
        search.addView(query,new LinearLayout.LayoutParams(0,-2,1));
        search.addView(a.ui.action("Найти",()->{if(global)search(false);else refresh();}),a.ui.size(60,42));outer.addView(search);
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){resetRemote();}
            @Override public void afterTextChanged(Editable s){}
        });
        status=a.ui.text("",13,NativeUi.MUTED);outer.addView(status,a.ui.size(-1,-2));
        ListView list=new ListView(a);list.setAdapter(rows);list.setDividerHeight(a.ui.dp(1));list.setCacheColorHint(0);
        int height=Math.max(140,Math.min(290,a.getResources().getConfiguration().screenHeightDp-310));
        outer.addView(list,a.ui.size(-1,height));
        loadMore=a.ui.action("Показать ещё",()->search(true));outer.addView(loadMore,a.ui.size(-1,40));
        count=a.ui.text("",14,NativeUi.TEXT);count.setGravity(Gravity.CENTER_VERTICAL);count.setMinHeight(a.ui.dp(34));
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);outer.addView(count,a.ui.size(-1,-2));
        dialog=new AlertDialog.Builder(a,a.ui.light?android.R.style.Theme_Material_Light_Dialog_Alert:
            android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(existing.isEmpty()?"Новая коллекция":"Тайтлы коллекции").setView(outer)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.show();
        if(dialog.getWindow()!=null){dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->apply());
        refresh();
    }
    private EditText field(String hint){
        EditText f=new EditText(a);f.setSingleLine(true);f.setHint(hint);f.setTextColor(a.ui.ink(NativeUi.TEXT));
        f.setHintTextColor(a.ui.ink(NativeUi.MUTED));f.setTypeface(a.ui.font());return f;
    }
    private void scope(boolean global,boolean onlyChosen){
        if(this.global==global&&this.onlyChosen==onlyChosen)return;
        this.global=global;this.onlyChosen=onlyChosen;adult.setVisibility(global&&a.repo.adultEnabled?View.VISIBLE:View.GONE);
        query.setHint(global?"Название в каталоге":onlyChosen?"Найти среди выбранных":"Найти в закладках");
        resetRemote();
    }
    private void resetRemote(){
        round++;loading=false;remote.clear();hasMore=false;failed=false;page=0;refresh();
    }
    private void search(boolean more){
        String term=query.getText().toString().trim();
        if(!global||term.isEmpty()||loading||more&&!hasMore)return;
        if(!more){remote.clear();page=0;hasMore=false;}
        loading=true;failed=false;refresh();
        int request=++round,next=page+1;boolean rx=a.repo.adultEnabled&&adult.isChecked();
        a.work.execute(()->{
            List<Entry> result=null;boolean nextPage=false;
            try{
                CatalogQuery q=new CatalogQuery(CatalogQuery.Feed.SEARCH,term,0,0,
                    Collections.emptySet(),Collections.emptySet(),Collections.emptySet(),Collections.emptySet(),rx);
                result=a.repo.search(q,next);
                nextPage=a.repo.currentPageRawCount()>=NativeLibrary.PAGE_SIZE;
            }catch(java.io.IOException|RuntimeException ignored){}
            final List<Entry> found=result;
            final boolean moreAvailable=nextPage;
            a.runOnUiThread(()->{
                if(a.isDestroyed()||!dialog.isShowing()||request!=round)return;
                loading=false;failed=found==null;
                if(found!=null){
                    for(Entry item:found)remote.putIfAbsent(item.key,item);
                    page=next;hasMore=moreAvailable&&next<250;
                }
                refresh();
            });
        });
    }
    private void refresh(){
        if(status==null||count==null)return;
        displayed.clear();
        for(TextView tab:new TextView[]{localTab,globalTab,chosenTab}){
            boolean active=tab==(global?globalTab:onlyChosen?chosenTab:localTab);
            tab.setSelected(active);tab.setAlpha(active?1f:.68f);
        }
        if(global)displayed.addAll(remote.values());
        else{
            String term=TitleMatch.normalize(query.getText().toString());
            for(Entry item:onlyChosen?selected.values():library)if(term.isEmpty()||TitleMatch.normalize(item.name()).contains(term)
                ||TitleMatch.normalize(item.original).contains(term)||TitleMatch.normalize(item.title).contains(term))displayed.add(item);
        }
        status.setText(loading?"Поиск…":failed?"Каталог не ответил. Нажми «Найти» ещё раз.":
            global&&page==0?"Введи название и нажми «Найти»":displayed.isEmpty()?"Нет совпадений":
            global?"Весь каталог":onlyChosen?"Выбранные тайтлы":"Мои закладки");
        loadMore.setVisibility(global&&hasMore&&!loading?View.VISIBLE:View.GONE);
        count.setText("Выбрано: "+selected.size());rows.notifyDataSetChanged();
    }
    private void apply(){
        String n=existing.isEmpty()?name.getText().toString().trim():existing;
        if(n.isEmpty()||n.length()>80){name.setError("От 1 до 80 символов");return;}
        if(existing.isEmpty())for(String label:a.repo.collectionNames())if(label.equalsIgnoreCase(n)){
            name.setError("Такая коллекция уже есть");return;
        }
        a.repo.setCollectionTitles(n,new ArrayList<>(selected.values()));
        dialog.dismiss();saved.run();
    }
    private final class Rows extends BaseAdapter {
        @Override public int getCount(){return displayed.size();}
        @Override public Entry getItem(int position){return displayed.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View convert,ViewGroup parent){
            CheckBox box=convert instanceof CheckBox?(CheckBox)convert:new CheckBox(a);
            Entry item=getItem(position);
            box.setOnCheckedChangeListener(null);box.setChecked(selected.containsKey(item.key));
            String meta=MainActivity.format(item,false);
            box.setText(item.name()+(meta.isEmpty()?"":"\n"+meta));
            box.setTextColor(a.ui.ink(NativeUi.TEXT));box.setButtonTintList(ColorStateList.valueOf(a.ui.ink(NativeUi.TEXT)));
            box.setTypeface(a.ui.font());box.setMaxLines(4);box.setEllipsize(TextUtils.TruncateAt.END);
            box.setMinHeight(a.ui.dp(49));box.setPadding(0,a.ui.dp(5),a.ui.dp(8),a.ui.dp(5));
            box.setOnCheckedChangeListener((button,checked)->{
                if(checked)selected.put(item.key,item);else selected.remove(item.key);
                if(onlyChosen&&!checked)refresh();else count.setText("Выбрано: "+selected.size());
            });return box;
        }
    }
}
