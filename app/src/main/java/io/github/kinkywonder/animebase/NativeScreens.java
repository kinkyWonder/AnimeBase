package io.github.kinkywonder.animebase;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.Switch;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;

import io.github.kinkywonder.animebase.NativeLibrary.Entry;

final class NativeScreens {
    private static final String[] DEFAULT_LABELS={"Просмотрено","В планах","Отложено","Брошено"};
    private NativeScreens() {}

    private static int dp(MainActivity a,float n){return a.ui.dp(n);}
    private static int textColor(MainActivity a){return "light".equals(a.repo.theme)?0xff1d1b19:0xfff0efed;}
    private static int muted(MainActivity a){return "light".equals(a.repo.theme)?0xff625d58:0xffbbb8b4;}
    private static int panel(MainActivity a){return "light".equals(a.repo.theme)?0xfffbf7f0:0xff202022;}
    private static int line(MainActivity a){return "light".equals(a.repo.theme)?0xffe6dfd6:0xff303033;}
    private static int bg(MainActivity a){return "light".equals(a.repo.theme)?0xfffffbf4:0xff111112;}
    private static int accent(MainActivity a){return "light".equals(a.repo.theme)?0xff4a4741:0xffe1dfdb;}
    private static float size(MainActivity a,float sp){return sp*("large".equals(a.repo.size)?1.12f:"small".equals(a.repo.size)?.9f:1f);}
    private static TextView txt(MainActivity a,String s,float sp,int color){return a.ui.text(s,size(a,sp),color);}
    private static TextView title(MainActivity a,String s,float sp){
        TextView t=a.ui.heading(s,size(a,sp));t.setTextColor(textColor(a));
        return t;
    }
    private static LinearLayout col(MainActivity a){return a.ui.column();}
    private static LinearLayout row(MainActivity a){LinearLayout l=a.ui.row();l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private static LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private static void pad(MainActivity a,View v,int horizontal,int vertical){v.setPadding(dp(a,horizontal),dp(a,vertical),dp(a,horizontal),dp(a,vertical));}
    private static void add(LinearLayout l,View v){l.addView(v,lp(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));}
    private static void spacer(MainActivity a,LinearLayout l,int n){l.addView(new View(a),lp(1,dp(a,n)));}
    private static void rule(MainActivity a,LinearLayout l){
        View v=new View(a);v.setBackgroundColor(line(a));LinearLayout.LayoutParams sep=lp(-1,dp(a,1));sep.setMargins(dp(a,8),0,dp(a,8),0);l.addView(v,sep);
    }
    private static AlertDialog.Builder dialog(MainActivity a){
        return new AlertDialog.Builder(a,"light".equals(a.repo.theme)?android.R.style.Theme_Material_Light_Dialog_Alert:android.R.style.Theme_Material_Dialog_Alert);
    }
    private static void present(MainActivity a,AlertDialog d){
        d.show();
        if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new InsetDrawable(a.ui.shape(panel(a),30,0),dp(a,17)));
        if(d.getListView()!=null)d.getListView().setSelector(a.ui.press(Color.TRANSPARENT,13,Color.TRANSPARENT));
        for(int key:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            TextView b=d.getButton(key);if(b==null)continue;b.setTextColor(textColor(a));b.setTypeface(a.ui.strong());b.setAllCaps(false);
            touch(a,b,Color.TRANSPARENT,13,Color.TRANSPARENT);
        }
    }
    private static LinearLayout surface(MainActivity a,LinearLayout parent){
        LinearLayout l=col(a);pad(a,l,7,3);l.setBackground(a.ui.gradient(
            "light".equals(a.repo.theme)?0xfffffcf7:0xff232325,panel(a),30,0));add(parent,l);return l;
    }
    private static void lastSeparatorOff(LinearLayout l){
        if(l.getChildCount()==0)return;
        View v=l.getChildAt(l.getChildCount()-1);
        if(v.getClass()==View.class)l.removeView(v);
    }
    private static String safe(String s){return s==null?"":s;}
    private static String label(MainActivity a,int i){return i>=0&&i<a.repo.labels.length?a.repo.labels[i]:"Не в списке";}
    private static boolean canRate(Entry i){return i.list==0||i.list==3;}
    private static int scale(MainActivity a,Entry i){return i.score>=1&&i.scale==5?5:i.score>=1&&i.scale==10?10:a.repo.scale==5?5:10;}
    private static String kind(String s){
        switch(safe(s)){case "tv":return "ТВ";case "movie":return "Фильм";case "ova":return "OVA";case "ona":return "ONA";case "special":case "tv_special":return "Спецвыпуск";case "music":return "Клип";default:return safe(s);}
    }
    private static String status(String s){
        switch(safe(s)){case "ongoing":return "Онгоинг";case "anons":return "Анонс";case "released":return "Вышло";default:return safe(s);}
    }
    private static String facts(String ... bits){
        List<String> nonEmpty=new ArrayList<>();for(String b:bits)if(b!=null&&!b.trim().isEmpty())nonEmpty.add(b.trim());
        return TextUtils.join(", ",nonEmpty);
    }
    private static void touch(MainActivity a, View v, int color, float r, int stroke){
        v.setBackground(a.ui.press(color,r,stroke));
    }
    private static TextView action(MainActivity a,String s,Runnable run){
        TextView v=txt(a,s,14,textColor(a));v.setGravity(Gravity.CENTER);v.setMinHeight(dp(a,44));pad(a,v,10,7);
        v.setTypeface(a.ui.strong());touch(a,v,panel(a),99,0);a.ui.on(v,run);return v;
    }
    private static void backTitle(MainActivity a,String text){
        TextView b=action(a,"← Назад",a::back);LinearLayout.LayoutParams p=lp(-2,-2);a.body.addView(b,p);
        spacer(a,a.body,12);add(a.body,title(a,text,36));spacer(a,a.body,10);
    }
    private static void section(MainActivity a,LinearLayout into,String text){
        spacer(a,into,15);add(into,title(a,text,25));spacer(a,into,6);
    }
    private static void cell(MainActivity a,LinearLayout into,String name,String value,Runnable run){
        LinearLayout l=row(a);l.setMinimumHeight(dp(a,48));pad(a,l,8,7);
        l.addView(txt(a,name,14,textColor(a)),new LinearLayout.LayoutParams(0,-2,1));
        TextView end=txt(a,value==null?"":value,12,muted(a));end.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);end.setMaxWidth(dp(a,160));end.setMaxLines(2);end.setEllipsize(TextUtils.TruncateAt.END);l.addView(end,lp(-2,-2));
        if(run!=null){touch(a,l,Color.TRANSPARENT,14,Color.TRANSPARENT);a.ui.on(l,run);}
        add(into,l);rule(a,into);
    }
    private interface Accept {void run(String text);}
    private static void edit(MainActivity a,String header,String existing,String hint,Accept okay){
        LinearLayout layer=col(a);pad(a,layer,20,5);EditText field=new EditText(a);
        field.setTextColor(textColor(a));field.setHintTextColor(muted(a));field.setTextSize(size(a,15));field.setTypeface(a.ui.font());
        field.setSingleLine(true);field.setHint(hint);field.setText(safe(existing));field.selectAll();add(layer,field);
        present(a,dialog(a).setTitle(header).setView(layer).setNegativeButton("Отмена",null)
            .setPositiveButton("Сохранить",(d,w)->okay.run(field.getText().toString().trim())).create());
    }
    private static void choose(MainActivity a,String header,String[] labels,int current,java.util.function.IntConsumer onSelect){
        AlertDialog dialog=dialog(a).setTitle(header).setSingleChoiceItems(labels,current,(d,k)->{d.dismiss();onSelect.accept(k);})
            .setNegativeButton("Отмена",null).create();present(a,dialog);
    }

    static void detail(MainActivity a){
        Entry i=a.current;if(i==null)return;
        FrameLayout hero=new FrameLayout(a);
        hero.setBackground(a.ui.shape(panel(a),30,0));hero.setClipToOutline(true);
        if(!safe(i.poster).isEmpty()){
            ImageView backdrop=a.poster(i,350,245);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
            backdrop.setAlpha(.31f);backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if(Build.VERSION.SDK_INT>=31)backdrop.setRenderEffect(RenderEffect.createBlurEffect(dp(a,22),dp(a,22),Shader.TileMode.CLAMP));
            hero.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        }
        View fade=new View(a);GradientDrawable fadeGradient=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.TRANSPARENT,Color.TRANSPARENT,bg(a)});fade.setBackground(fadeGradient);
        hero.addView(fade,new FrameLayout.LayoutParams(-1,-1));
        ImageView poster=a.poster(i,142,201);
        FrameLayout.LayoutParams posterParams=new FrameLayout.LayoutParams(dp(a,142),dp(a,201),Gravity.CENTER);
        hero.addView(poster,posterParams);
        TextView back=action(a,"← Назад",a::back);
        FrameLayout.LayoutParams backParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);
        backParams.setMargins(dp(a,8),dp(a,8),0,0);hero.addView(back,backParams);
        a.body.addView(hero,lp(-1,dp(a,244)));a.ui.enter(hero,3,0);spacer(a,a.body,14);
        add(a.body,title(a,i.name(),33));
        if(!safe(i.original).isEmpty()&&!i.name().equals(i.original)){
            spacer(a,a.body,3);add(a.body,txt(a,i.original,12,muted(a)));
        }
        spacer(a,a.body,11);LinearLayout record=surface(a,a.body);
        cell(a,record,"Мой список",label(a,i.list)+"  ›",()->{
            String[] options=Arrays.copyOf(a.repo.labels,5);options[4]="Не в списке";
            choose(a,"Мой список",options,i.list<0?4:i.list,k->{i.list=k==4?-1:k;a.repo.save(i);a.refresh();});
        });
        if(canRate(i)){
            spacer(a,record,6);TextView scoreTitle=txt(a,"Моя оценка",13,muted(a));pad(a,scoreTitle,8,1);add(record,scoreTitle);add(record,stars(a,i));
            if(a.repo.review)cell(a,record,"Мой отзыв",hasReview(i)?"Редактировать  ›":"Добавить  ›",()->review(a,i));
        }
        lastSeparatorOff(record);spacer(a,a.body,11);
        String facts=facts(i.year,kind(i.kind),status(i.status),i.episodes>0?i.episodes+" эп.":"",i.duration>0?i.duration+" мин.":"");
        if(!facts.isEmpty())add(a.body,txt(a,facts,13,muted(a)));
        if(!i.genres.isEmpty()){spacer(a,a.body,5);add(a.body,txt(a,TextUtils.join(", ",i.genres),13,textColor(a)));}
        if(!safe(i.description).isEmpty()){section(a,a.body,"Описание");add(a.body,txt(a,i.description,14,textColor(a)));}
        section(a,a.body,"Моя запись");
        LinearLayout notes=surface(a,a.body);
        cell(a,notes,"Моё название",safe(i.alias).isEmpty()?"Не задано  ›":i.alias+"  ›",()->{
            edit(a,"Моё название",i.alias,"Необязательно",v->{i.alias=v;a.repo.save(i);a.refresh();});
        });
        if(i.list==0)cell(a,notes,"Дата просмотра",safe(i.watched).isEmpty()?"Не задана  ›":i.watched+"  ›",()->date(a,i));
        cell(a,notes,"Личные жанры",i.personal.isEmpty()?"Добавить  ›":TextUtils.join(", ",i.personal)+"  ›",()->personal(a,i));
        if(i.list>=0)cell(a,notes,"Коллекции",i.collections.isEmpty()?"Добавить  ›":TextUtils.join(", ",i.collections)+"  ›",()->collections(a,i));
        lastSeparatorOff(notes);List<Entry> related=new ArrayList<>();
        for(Entry item:i.related)if(!item.key.equals(i.key)&&a.repo.isVisible(item))related.add(item);
        if(!related.isEmpty()){
            section(a,a.body,"Связанные релизы");LinearLayout companions=surface(a,a.body);
            for(Entry item:related){
                LinearLayout r=row(a);pad(a,r,4,5);r.setMinimumHeight(dp(a,61));
                r.addView(a.poster(item,35,49),lp(dp(a,35),dp(a,49)));
                LinearLayout c=col(a);c.setPadding(dp(a,10),0,dp(a,6),0);
                add(c,txt(a,item.name(),15,textColor(a)));add(c,txt(a,facts(item.year,kind(item.kind)),12,muted(a)));
                r.addView(c,new LinearLayout.LayoutParams(0,-2,1));r.addView(txt(a,"›",20,muted(a)));
                touch(a,r,Color.TRANSPARENT,14,Color.TRANSPARENT);a.ui.on(r,()->a.openDetail(item));
                add(companions,r);rule(a,companions);
            }
            lastSeparatorOff(companions);
        }
        spacer(a,a.body,18);
    }
    private static boolean hasReview(Entry i){return !safe(i.liked).isEmpty()||!safe(i.disliked).isEmpty();}
    private static LinearLayout stars(MainActivity a,Entry i){
        final int max=scale(a,i);LinearLayout shell=col(a);TextView value=txt(a,i.score<1?"Без оценки":i.score+" / "+max,12,muted(a));
        value.setGravity(Gravity.END);value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(shell,value);
        ArrayList<TextView> buttons=new ArrayList<>();
        Runnable paint=()->{
            value.setText(i.score<1?"Без оценки":i.score+" / "+max);
            for(int j=0;j<buttons.size();j++){
                boolean on=i.score>=j+1, selected=i.score==j+1;
                TextView button=buttons.get(j);
                android.text.SpannableString text=new android.text.SpannableString((on?"★":"☆")+"\n"+(j+1));
                text.setSpan(new android.text.style.RelativeSizeSpan(2f),0,1,0);button.setText(text);
                button.setTextColor(on?textColor(a):muted(a));button.setSelected(selected);
                touch(a,button,selected?("light".equals(a.repo.theme)?0xffe8dfd3:0xff333336):Color.TRANSPARENT,14,selected?line(a):Color.TRANSPARENT);
            }
        };
        for(int start=1;start<=max;start+=5){
            LinearLayout strip=row(a);
            for(int n=start;n<=Math.min(max,start+4);n++){
                final int picked=n;
                TextView v=txt(a,"",12,textColor(a));
                v.setContentDescription(n+" из "+max);v.setGravity(Gravity.CENTER);v.setMinWidth(dp(a,44));v.setMinHeight(dp(a,48));v.setFocusable(true);
                v.setOnClickListener(w->{
                    i.score=picked;i.scale=max;
                    if(a.repo.review){if(i.liked==null)i.liked="";if(i.disliked==null)i.disliked="";}
                    a.repo.save(i);paint.run();
                    if(a.ui.motion()){
                        w.animate().cancel();w.setScaleX(.94f);w.setScaleY(.94f);
                        w.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                    }
                });
                buttons.add(v);strip.addView(v,new LinearLayout.LayoutParams(0,dp(a,48),1));
            }
            add(shell,strip);
        }
        paint.run();
        return shell;
    }
    private static void review(MainActivity a,Entry i){
        LinearLayout c=col(a);pad(a,c,15,8);
        add(c,txt(a,"Не понравилось",14,textColor(a)));EditText disliked=note(a,i.disliked);add(c,disliked);
        spacer(a,c,6);add(c,txt(a,"Понравилось",14,textColor(a)));EditText liked=note(a,i.liked);add(c,liked);
        present(a,dialog(a).setTitle("Мой отзыв").setView(c).setNegativeButton("Отмена",null)
            .setPositiveButton("Сохранить",(d,w)->{i.disliked=disliked.getText().toString().trim();i.liked=liked.getText().toString().trim();a.repo.save(i);a.refresh();}).create());
    }
    private static EditText note(MainActivity a,String text){
        EditText e=new EditText(a);e.setTextColor(textColor(a));e.setHintTextColor(muted(a));e.setTextSize(size(a,14));
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setMinLines(2);e.setMaxLines(4);e.setHint("Воздержался от ответа");e.setText(safe(text));return e;
    }
    private static void date(MainActivity a,Entry i){
        if(!safe(i.watched).isEmpty()){
            present(a,dialog(a).setTitle("Дата просмотра").setItems(new String[]{"Изменить","Убрать дату"},(d,w)->{
                if(w==0)pickDate(a,i);else{i.watched="";a.repo.save(i);a.refresh();}
            }).setNegativeButton("Отмена",null).create());
        }else pickDate(a,i);
    }
    private static void pickDate(MainActivity a,Entry i){
        Calendar today=Calendar.getInstance();int year=today.get(Calendar.YEAR),month=today.get(Calendar.MONTH),day=today.get(Calendar.DAY_OF_MONTH);
        try{if(!safe(i.watched).isEmpty()){String[] parts=i.watched.split("-");year=Integer.parseInt(parts[0]);month=Integer.parseInt(parts[1])-1;day=Integer.parseInt(parts[2]);}}catch(RuntimeException ignored){}
        DatePickerDialog dialog=new DatePickerDialog(a,(v,y,m,d)->{
            i.watched=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d);a.repo.save(i);a.refresh();
        },year,month,day);
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());present(a,dialog);
    }
    private static void personal(MainActivity a,Entry i){
        List<String> known=new ArrayList<>(a.repo.personalNames());known.sort(String.CASE_INSENSITIVE_ORDER);
        if(known.isEmpty()){newTag(a,i);return;}
        EditText query=new EditText(a);query.setSingleLine(true);query.setHint("Поиск по личным жанрам");
        LinearLayout outer=col(a);pad(a,outer,12,6);add(outer,query);
        android.widget.ScrollView scroll=new android.widget.ScrollView(a);LinearLayout options=col(a);scroll.addView(options);outer.addView(scroll,lp(-1,dp(a,210)));
        HashSet<String> selected=new HashSet<>(i.personal);
        Runnable rebuild=()->{options.removeAllViews();String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
            for(String label:known){if(!label.toLowerCase(Locale.ROOT).contains(q))continue;CheckBox c=check(a,label,selected.contains(label));c.setOnCheckedChangeListener((b,on)->{if(on)selected.add(label);else selected.remove(label);});add(options,c);}
        };
        query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int af){} public void onTextChanged(CharSequence s,int st,int b,int c){rebuild.run();}public void afterTextChanged(android.text.Editable e){}});
        Runnable apply=()->{i.personal.clear();for(String label:known)if(selected.contains(label))i.personal.add(label);a.repo.save(i);};
        rebuild.run();present(a,dialog(a).setTitle("Личные жанры").setView(outer)
            .setNeutralButton("Создать",(d,w)->{apply.run();newTag(a,i);})
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{apply.run();a.refresh();}).create());
    }
    private static void newTag(MainActivity a,Entry i){
        edit(a,"Новый личный жанр","","Название",v->{
            if(v.isEmpty()){a.message("Укажи название жанра");return;}
            if(v.length()>60){a.message("Название должно быть короче");return;}
            if(!i.personal.contains(v))i.personal.add(v);a.repo.save(i);a.refresh();
        });
    }
    private static void collections(MainActivity a,Entry i){
        String[] names=a.repo.collectionNames().toArray(new String[0]);boolean[] checked=new boolean[names.length];
        for(int n=0;n<names.length;n++)checked[n]=i.collections.contains(names[n]);
        AlertDialog.Builder dialog=dialog(a).setTitle("Коллекции");
        if(names.length==0)dialog.setMessage("Коллекций пока нет.");
        else dialog.setMultiChoiceItems(names,checked,(d,n,on)->checked[n]=on).setPositiveButton("Сохранить",(d,w)->{
            i.collections.clear();for(int n=0;n<names.length;n++)if(checked[n])i.collections.add(names[n]);a.repo.save(i);a.refresh();
        });
        present(a,dialog.setNeutralButton("Создать",(d,w)->edit(a,"Новая коллекция","","Название",v->{
            if(v.isEmpty()||v.length()>80){a.message("Укажи короткое название");return;}
            a.repo.addCollection(v);if(!i.collections.contains(v))i.collections.add(v);a.repo.save(i);a.refresh();
        })).setNegativeButton("Отмена",null).create());
    }

    static void quick(MainActivity a){
        backTitle(a,"Быстрая оценка");add(a.body,txt(a,"Коснись нужной звезды. Оценка сохранится сразу.",13,muted(a)));spacer(a,a.body,9);
        boolean any=false;
        for(Entry item:a.repo.entries()){
            if(item.list!=0||item.score>=1||!a.repo.isVisible(item))continue;any=true;
            LinearLayout card=surface(a,a.body);pad(a,card,11,9);
            LinearLayout heading=row(a);heading.addView(a.poster(item,58,81),lp(dp(a,58),dp(a,81)));
            TextView n=title(a,item.name(),22);n.setPadding(dp(a,12),0,0,0);heading.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            heading.setOnClickListener(v->a.openDetail(item));heading.setFocusable(true);add(card,heading);add(card,stars(a,item));
            a.ui.enter(card,3,0);spacer(a,a.body,10);
        }
        if(!any)add(a.body,txt(a,"Нет просмотренных тайтлов без оценки.",14,muted(a)));
    }

    private static boolean exportVisible(MainActivity a,Entry i){return !i.hidden&&!a.repo.isHidden(i.key)&&(!i.adult||a.repo.adultEnabled);}
    static void hidden(MainActivity a){
        backTitle(a,"Скрытые тайтлы");add(a.body,txt(a,"Скрытие не удаляет оценку, заметки и список.",13,muted(a)));spacer(a,a.body,10);
        boolean any=false;
        for(Entry item:a.repo.entries()){
            if(!item.hidden&&!a.repo.isHidden(item.key))continue;if(item.adult&&!a.repo.adultEnabled)continue;any=true;
            LinearLayout r=row(a);pad(a,r,2,6);r.addView(a.poster(item,35,49),lp(dp(a,35),dp(a,49)));
            TextView n=txt(a,item.name(),15,textColor(a));n.setPadding(dp(a,9),0,dp(a,5),0);r.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(action(a,"Вернуть",()->{a.repo.setHidden(item,false);a.refresh();}));add(a.body,r);rule(a,a.body);
        }
        if(!any)add(a.body,txt(a,"Скрытых тайтлов нет.",14,muted(a)));
    }

    static void settings(MainActivity a){
        add(a.body,title(a,"Настройки",36));
        section(a,a.body,"Внешний вид");LinearLayout look=surface(a,a.body);
        cell(a,look,"Тема","light".equals(a.repo.theme)?"Светлая  ›":"Тёмная  ›",()->
            choose(a,"Тема",new String[]{"Тёмная","Светлая"},"light".equals(a.repo.theme)?1:0,n->{a.repo.theme=n==1?"light":"dark";a.repo.saveSettings();a.refresh();}));
        String[] scaleNames={"Мелкий","Обычный","Крупный"};String[] scales={"small","normal","large"};
        int sizeIndex=Math.max(0,Arrays.asList(scales).indexOf(a.repo.size));
        cell(a,look,"Размер текста",scaleNames[sizeIndex]+"  ›",()->
            choose(a,"Размер текста",scaleNames,sizeIndex,n->{a.repo.size=scales[n];a.repo.saveSettings();a.refresh();}));
        cell(a,look,"Обложка в списке",a.repo.coverRight?"Справа  ›":"Слева  ›",()->
            choose(a,"Обложка в списке",new String[]{"Слева","Справа"},a.repo.coverRight?1:0,n->{a.repo.coverRight=n==1;a.repo.saveSettings();a.refresh();}));
        lastSeparatorOff(look);section(a,a.body,"Списки и оценки");LinearLayout lists=surface(a,a.body);
        for(int idx=0;idx<a.repo.labels.length;idx++){
            final int i=idx;
            cell(a,lists,DEFAULT_LABELS[i],a.repo.labels[i]+"  ›",()->
                edit(a,"Название закладки",a.repo.labels[i],DEFAULT_LABELS[i],text->{
                    if(text.length()>40){a.message("Название должно быть короче");return;}
                    String value=text.isEmpty()?DEFAULT_LABELS[i]:text;
                    for(int j=0;j<a.repo.labels.length;j++)if(j!=i&&a.repo.labels[j].equalsIgnoreCase(value)){a.message("Такая подпись уже используется");return;}
                    a.repo.labels[i]=value;a.repo.saveSettings();a.refresh();
                }));
        }
        cell(a,lists,"Максимальная оценка",a.repo.scale+"  ›",()->
            choose(a,"Максимальная оценка",new String[]{"До 10","До 5"},a.repo.scale==5?1:0,n->{a.repo.scale=n==1?5:10;a.repo.saveSettings();a.refresh();}));
        Switch review=switcher(a,"Детальное ревью",a.repo.review);
        review.setOnCheckedChangeListener((w,on)->{a.repo.review=on;a.repo.saveSettings();});add(lists,review);
        section(a,a.body,"Локальная библиотека");LinearLayout library=surface(a,a.body);
        cell(a,library,"Экспорт списков","›",()->a.go("export"));
        cell(a,library,"Скрытые тайтлы","›",()->a.go("hidden"));
        cell(a,library,"Коллекции","›",()->a.go("collections"));
        lastSeparatorOff(library);section(a,a.body,"Каталог");LinearLayout catalog=surface(a,a.body);
        cell(a,catalog,"Адрес API",a.repo.host+"  ›",()->{
            String[] options={"shikimori.io","shikimori.one"};
            choose(a,"Адрес API",options,Arrays.asList(options).indexOf(a.repo.host),n->{a.repo.host=options[n];a.repo.saveSettings();a.invalidateCatalog();a.refresh();});
        });
        cell(a,catalog,"Проверить подключение","›",()->testHost(a));
        Switch ona=switcher(a,"Не показывать ONA",a.repo.hideOna);
        ona.setOnCheckedChangeListener((w,on)->{a.repo.hideOna=on;a.repo.saveSettings();a.invalidateCatalog();});
        add(catalog,ona);rule(a,catalog);
        Switch adults=switcher(a,"Включить 18+ произведения",a.repo.adultEnabled);
        adults.setOnCheckedChangeListener((w,on)->{a.repo.adultEnabled=on;a.repo.saveSettings();a.invalidateCatalog();});add(catalog,adults);
        TextView adultHint=txt(a,"Только явно сексуальные тайтлы, не обычные аниме с возрастным рейтингом 18+.",12,muted(a));
        pad(a,adultHint,8,7);add(catalog,adultHint);
        spacer(a,a.body,16);
    }

    private static void testHost(MainActivity a){
        final String host=a.repo.host;
        a.message("Проверяю "+host+"…");
        new Thread(()->{
            boolean ok=false;
            try{ok=a.repo.testHost(host);}catch(java.io.IOException|RuntimeException ignored){}
            if(!a.isDestroyed()&&host.equals(a.repo.host))a.message(ok?"Каталог отвечает":"Не удалось подключиться к каталогу");
        },"catalog-address-check").start();
    }
    private static Switch switcher(MainActivity a,String label,boolean checked){
        Switch v=new Switch(a);v.setText(label);v.setTextSize(size(a,14));v.setTextColor(textColor(a));
        v.setMinHeight(dp(a,48));pad(a,v,8,7);v.setChecked(checked);
        int[][] states={{android.R.attr.state_checked},{}};
        boolean light="light".equals(a.repo.theme);
        v.setThumbTintList(new ColorStateList(states,new int[]{light?0xff4a4741:0xffe6e3df,light?0xff96908a:0xff9a9793}));
        v.setTrackTintList(new ColorStateList(states,new int[]{light?0xffb5ada4:0xff615b55,light?0xffd5cec5:0xff454347}));
        v.setBackground(a.ui.press(Color.TRANSPARENT,13,Color.TRANSPARENT));return v;
    }
    private static CheckBox check(MainActivity a,String label,boolean checked){
        CheckBox v=new CheckBox(a);v.setText(label);v.setTextColor(textColor(a));v.setTextSize(size(a,14));
        v.setButtonTintList(ColorStateList.valueOf(accent(a)));v.setMinHeight(dp(a,44));v.setChecked(checked);return v;
    }
    private static RadioGroup radios(MainActivity a,String[] labels){
        RadioGroup g=new RadioGroup(a);g.setOrientation(LinearLayout.HORIZONTAL);
        for(String label:labels){
            RadioButton v=new RadioButton(a);v.setId(View.generateViewId());v.setText(label);v.setTextSize(size(a,14));v.setTextColor(textColor(a));
            v.setButtonTintList(ColorStateList.valueOf(accent(a)));v.setMinHeight(dp(a,44));
            g.addView(v,new RadioGroup.LayoutParams(0,-2,1));
        }
        if(g.getChildCount()>0)g.check(g.getChildAt(0).getId());return g;
    }
    static void export(MainActivity a){
        backTitle(a,"Экспорт списков");
        add(a.body,txt(a,"По умолчанию в файле будут только названия и списки.",13,muted(a)));
        NativeLibrary.ExportOptions o=new NativeLibrary.ExportOptions();
        TextView count=txt(a,"",13,muted(a));count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        List<TextView> resultActions=new ArrayList<>();
        Runnable recount=()->{
            int n=0,fallback=0;for(Entry i:a.repo.entries()){
                if(i.list<0||i.list>=o.lists.length||!o.lists[i.list]||!exportVisible(a,i)||(i.adult&&!o.includeAdult))continue;
                n++;if(!o.original&&safe(i.title).isEmpty())fallback++;
            }
            count.setText(n==0?"С выбранными настройками нет тайтлов.": "Тайтлов в файле: "+n+
                (fallback>0?"\nНет русского названия: "+fallback+". Используем оригинал.":""));
            for(TextView v:resultActions){v.setEnabled(n!=0);v.setAlpha(n==0?.45f:1f);}
        };
        section(a,a.body,"Формат");
        RadioGroup format=radios(a,new String[]{"JSONL","CSV"});add(surface(a,a.body),format);
        format.setOnCheckedChangeListener((g,id)->o.csv=id==g.getChildAt(1).getId());
        section(a,a.body,"Язык названий");
        RadioGroup lang=radios(a,new String[]{"Русский","Оригинал"});add(surface(a,a.body),lang);
        lang.setOnCheckedChangeListener((g,id)->{o.original=id==g.getChildAt(1).getId();recount.run();});
        section(a,a.body,"Списки");LinearLayout exportLists=surface(a,a.body);
        for(int j=0;j<a.repo.labels.length;j++){
            final int n=j;CheckBox c=check(a,a.repo.labels[j],true);
            c.setOnCheckedChangeListener((v,on)->{o.lists[n]=on;recount.run();});add(exportLists,c);
        }
        section(a,a.body,"Дополнительные поля");LinearLayout details=surface(a,a.body);
        String[] fields={"Оценка","Комментарии","Дата просмотра","Коллекции"};
        for(int j=0;j<fields.length;j++){
            final int n=j;CheckBox c=check(a,fields[j],false);
            c.setOnCheckedChangeListener((v,on)->{switch(n){case 0:o.rating=on;break;case 1:o.comments=on;break;case 2:o.date=on;break;case 3:o.collections=on;break;default:break;}});
            add(details,c);
        }
        if(a.repo.adultEnabled){CheckBox extra=check(a,"Добавить также мои 18+ аниме",false);
            extra.setOnCheckedChangeListener((v,on)->{o.includeAdult=on;recount.run();});add(details,extra);}
        spacer(a,a.body,12);add(a.body,count);spacer(a,a.body,8);
        TextView save=action(a,"Сохранить файл",()->a.saveExport(a.repo.export(o),o.csv?"csv":"jsonl"));
        TextView share=action(a,"Поделиться",()->a.shareExport(a.repo.export(o),o.csv?"csv":"jsonl"));
        resultActions.add(save);resultActions.add(share);
        touch(a,save,"light".equals(a.repo.theme)?0xffe8e0d5:0xff333033,17,line(a));
        add(a.body,save);spacer(a,a.body,7);add(a.body,share);
        recount.run();spacer(a,a.body,16);
    }
}
