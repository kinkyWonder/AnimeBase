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
    private static int panel(MainActivity a){return a.ui.palette(0xfffbf7f0,0xff202022,Color.BLACK);}
    private static int line(MainActivity a){return a.ui.palette(0xffe6dfd6,0xff303033,0xff29313b);}
    private static int bg(MainActivity a){return a.ui.palette(0xfffffbf4,0xff111112,Color.BLACK);}
    private static int accent(MainActivity a){return a.ui.palette(0xff4a4741,0xffe1dfdb,0xffa4caff);}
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
        if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new InsetDrawable(a.ui.shape(panel(a),30,a.ui.amoled?line(a):0),dp(a,17)));
        if(d.getListView()!=null)d.getListView().setSelector(a.ui.press(Color.TRANSPARENT,13,Color.TRANSPARENT));
        for(int key:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            TextView b=d.getButton(key);if(b==null)continue;b.setTextColor(textColor(a));b.setTypeface(a.ui.strong());b.setAllCaps(false);
            touch(a,b,Color.TRANSPARENT,13,Color.TRANSPARENT);
        }
    }
    private static LinearLayout surface(MainActivity a,LinearLayout parent){
        LinearLayout l=col(a);pad(a,l,7,3);l.setBackground(a.ui.gradient(
            a.ui.palette(0xfffffcf7,0xff232325,Color.BLACK),panel(a),30,a.ui.amoled?line(a):0));add(parent,l);return l;
    }
    private static void lastSeparatorOff(LinearLayout l){
        if(l.getChildCount()==0)return;
        View v=l.getChildAt(l.getChildCount()-1);
        if(v.getClass()==View.class)l.removeView(v);
    }
    private static String safe(String s){return s==null?"":s;}
    private static String label(MainActivity a,int i){return i>=0&&i<a.repo.labels.length?a.repo.labels[i]:"Не в списке";}
    private static boolean canRate(Entry i){return i.list==0||i.list==3;}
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
        v.setTypeface(a.ui.strong());touch(a,v,panel(a),99,a.ui.amoled?line(a):0);a.ui.on(v,run);return v;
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
        int available=Math.round(a.body.getResources().getDisplayMetrics().widthPixels
            /a.body.getResources().getDisplayMetrics().density)-32;
        int posterWidth=Math.min(250,Math.max(128,Math.round(available*.59f)));
        int posterHeight=Math.round(posterWidth*1.48f);
        FrameLayout hero=new FrameLayout(a);
        hero.setBackground(a.ui.shape(bg(a),28,0));hero.setClipToOutline(true);
        ImageView backdrop=a.poster(i,Math.max(240,available),posterHeight+24);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);backdrop.setAlpha(.32f);
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(Build.VERSION.SDK_INT>=31)backdrop.setRenderEffect(RenderEffect.createBlurEffect(dp(a,19),dp(a,19),Shader.TileMode.CLAMP));
        hero.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View fade=new View(a);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x15000000,Color.TRANSPARENT,bg(a)}));hero.addView(fade,new FrameLayout.LayoutParams(-1,-1));
        ImageView poster=a.poster(i,posterWidth,posterHeight);
        FrameLayout.LayoutParams posterParams=new FrameLayout.LayoutParams(dp(a,posterWidth),dp(a,posterHeight),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        posterParams.topMargin=dp(a,6);hero.addView(poster,posterParams);
        TextView back=detailButton(a,"‹","Назад",a::back);back.setTextSize(25);
        FrameLayout.LayoutParams backParams=new FrameLayout.LayoutParams(dp(a,44),dp(a,44),Gravity.TOP|Gravity.START);
        backParams.setMargins(dp(a,5),dp(a,5),0,0);hero.addView(back,backParams);
        a.body.addView(hero,lp(-1,dp(a,posterHeight+22)));
        TextView title=txt(a,i.name(),i.name().length()>75?24:29,textColor(a));
        title.setTypeface(a.ui.strong());title.setLineSpacing(dp(a,3),1f);add(a.body,title);
        String secondary=!safe(i.original).isEmpty()&&!i.name().equals(i.original)?i.original:"";
        if(i.adult)secondary=secondary.isEmpty()?"18+":secondary+"  ·  18+";
        if(!secondary.isEmpty()){spacer(a,a.body,6);add(a.body,txt(a,secondary,13,muted(a)));}
        spacer(a,a.body,15);

        LinearLayout tools=row(a);
        TextView list=detailButton(a,"⌄  "+label(a,i.list),"Список: "+label(a,i.list),()->{
            String[] options=Arrays.copyOf(a.repo.labels,5);options[4]="Не в списке";
            choose(a,"Мой список",options,i.list<0?4:i.list,k->{i.list=k==4?-1:k;a.repo.save(i);a.invalidateCatalog();a.refresh();});
        });
        list.setMinHeight(dp(a,48));
        tools.addView(list,new LinearLayout.LayoutParams(0,-2,1.35f));
        if(canRate(i)){
            double score=a.repo.overall(i);
            TextView rating=detailButton(a,score<0?"Оценить":a.repo.ratingLabel(i),"Изменить оценку",()->{
                if(a.repo.review||RatingMath.complete(i.aspects,i.aspectScale))detailedRating(a,i);
                else present(a,dialog(a).setTitle("Моя оценка").setView(quickStars(a,i))
                    .setPositiveButton("Готово",(d,w)->a.refresh()).setOnDismissListener(d->a.refresh()).create());
            });
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1f);params.setMarginStart(dp(a,7));
            tools.addView(rating,params);
        }
        TextView more=detailButton(a,"⋮","Дополнительные действия",()->{});more.setTextSize(23);
        LinearLayout.LayoutParams moreParams=lp(dp(a,46),dp(a,48));moreParams.setMarginStart(dp(a,7));tools.addView(more,moreParams);
        a.ui.on(more,()->detailMenu(a,i,more));
        add(a.body,tools);spacer(a,a.body,19);

        detailFact(a,"◷",facts(i.year,kind(i.kind),status(i.status)));
        detailFact(a,"▤",facts(i.episodes>0?i.episodes+" эп.":"",i.duration>0?"≈ "+i.duration+" мин.":""));
        if(!i.genres.isEmpty())detailFact(a,"◇",TextUtils.join("  ·  ",i.genres));
        if(!safe(i.description).isEmpty()){
            section(a,a.body,"Описание");
            TextView about=txt(a,i.description,15,textColor(a));about.setLineSpacing(dp(a,4),1f);add(a.body,about);
        }
        List<Entry> related=new ArrayList<>();
        for(Entry item:i.related)if(!item.key.equals(i.key)&&a.repo.libraryVisible(item))related.add(item);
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

    private static TextView detailButton(MainActivity a,String title,String description,Runnable run){
        TextView v=action(a,title,run);v.setContentDescription(description);v.setMinHeight(dp(a,48));
        v.setMaxLines(2);v.setEllipsize(TextUtils.TruncateAt.END);
        touch(a,v,panel(a),23,a.ui.palette(0xffc2b9ae,0xff555056,0xff354355));
        return v;
    }

    private static void detailFact(MainActivity a,String symbol,String text){
        if(text.isEmpty())return;
        LinearLayout line=row(a);pad(a,line,1,6);
        TextView tag=txt(a,symbol,17,muted(a));tag.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(tag,lp(dp(a,30),-2));line.addView(txt(a,text,15,textColor(a)),new LinearLayout.LayoutParams(0,-2,1));
        add(a.body,line);
    }

    private static void detailMenu(MainActivity a,Entry item,View anchor){
        android.widget.PopupMenu menu=new android.widget.PopupMenu(a,anchor);
        if(item.list==0)menu.getMenu().add(0,1,0,"Дата просмотра");
        menu.getMenu().add(0,2,1,"Моё название");
        menu.getMenu().add(0,3,2,"Личные жанры");
        menu.getMenu().add(0,4,3,"Коллекции");
        if(hasReview(item))menu.getMenu().add(0,5,4,"Старые заметки");
        menu.getMenu().add(0,6,5,a.repo.isHidden(item.key)?"Вернуть в каталог":"Скрыть из каталога");
        menu.setOnMenuItemClickListener(m->{
            switch(m.getItemId()){
                case 1: date(a,item);break;
                case 2: edit(a,"Моё название",item.alias,"Необязательно",value->{
                    if(value.length()>200){a.message("Название должно быть не длиннее 200 символов");return;}
                    item.alias=value;a.repo.save(item);a.refresh();
                });break;
                case 3: personal(a,item);break;
                case 4: collections(a,item);break;
                case 5: review(a,item);break;
                case 6:
                    boolean hidden=!a.repo.isHidden(item.key);
                    a.repo.setHidden(item,hidden);a.invalidateCatalog();a.refresh();
                    a.message(hidden?"Скрыто из каталога. Закладки на месте.":"Снова видно в каталоге.");break;
                default:return false;
            }
            return true;
        });menu.show();
    }
    private static boolean hasReview(Entry i){return !safe(i.liked).isEmpty()||!safe(i.disliked).isEmpty();}
    private static LinearLayout quickStars(MainActivity a,Entry item){
        if(a.repo.review||RatingMath.complete(item.aspects,item.aspectScale)){
            LinearLayout holder=col(a);
            add(holder,action(a,"Оценить по 4 критериям",()->detailedRating(a,item)));
            return holder;
        }
        int max=a.repo.scale;
        return RatingControls.rating(a,"Моя оценка",max,RatingMath.convert(item.score,item.scale,max),
            size(a,15),null,value->{
                item.score=value;item.scale=max;a.repo.save(item);
            });
    }

    private static void detailedRating(MainActivity a,Entry item){
        int max=a.repo.scale;
        int[] values=RatingMath.empty();
        for(int i=0;i<values.length;i++)values[i]=RatingMath.convert(item.aspects[i],item.aspectScale,max);
        LinearLayout content=col(a);pad(a,content,14,7);
        TextView summary=txt(a,"",15,accent(a));add(content,summary);
        Runnable update=()->{
            double points=RatingMath.weighted(values,max,a.repo.priorities);
            summary.setText(points<0?"Поставь все четыре оценки":"Итог: "+RatingMath.label(points,max));
        };
        for(int i=0;i<values.length;i++){
            int axis=i;spacer(a,content,9);
            add(content,RatingControls.rating(a,RatingMath.LABELS[i],max,values[i],size(a,15),
                n->{values[axis]=n;update.run();},null));
        }
        update.run();
        android.widget.ScrollView scroll=new android.widget.ScrollView(a);scroll.addView(content);
        AlertDialog.Builder b=dialog(a).setTitle("Детальная оценка").setView(scroll).setPositiveButton("Сохранить",null)
            .setNegativeButton("Отмена",null);
        if(RatingMath.complete(item.aspects,item.aspectScale))
            b.setNeutralButton("Сбросить",(d,n)->{
                item.aspects=RatingMath.empty();a.repo.save(item);a.refresh();
            });
        AlertDialog d=b.create();present(a,d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!RatingMath.complete(values,max)){a.message("Оцени все четыре пункта");return;}
            item.aspects=values.clone();item.aspectScale=max;a.repo.save(item);d.dismiss();a.refresh();
        });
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
        present(a,dialog.setNeutralButton("Создать",(d,w)->CollectionEditor.open(a,"",i,()->{
            Entry updated=a.repo.find(i.key);
            if(updated!=null)a.current=updated;
            a.refresh();
        })).setNegativeButton("Отмена",null).create());
    }

    static void quick(MainActivity a){
        backTitle(a,"Быстрая оценка");add(a.body,txt(a,"Передвинь ползунок. Быстрая оценка сохранится при отпускании.",13,muted(a)));spacer(a,a.body,9);
        List<Entry> pending=new ArrayList<>();
        for(Entry item:a.repo.entries())if(item.list==0&&a.repo.overall(item)<0&&a.repo.libraryVisible(item))pending.add(item);
        a.showLibraryRows("quick",pending,item->{
            LinearLayout card=surface(a,a.body);pad(a,card,11,9);
            LinearLayout heading=row(a);heading.addView(a.poster(item,58,81),lp(dp(a,58),dp(a,81)));
            TextView n=title(a,item.name(),22);n.setPadding(dp(a,12),0,0,0);heading.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            heading.setOnClickListener(v->a.openDetail(item));heading.setFocusable(true);add(card,heading);add(card,quickStars(a,item));
            a.ui.enter(card,3,0);spacer(a,a.body,10);
        });
        if(pending.isEmpty())add(a.body,txt(a,"Нет просмотренных тайтлов без оценки.",14,muted(a)));
    }

    static void hidden(MainActivity a){
        backTitle(a,"Скрытые тайтлы");add(a.body,txt(a,"Скрытие не удаляет оценку, заметки и список.",13,muted(a)));spacer(a,a.body,10);
        List<Entry> hidden=new ArrayList<>();
        for(Entry item:a.repo.entries())if(item.hidden&&a.repo.libraryVisible(item))hidden.add(item);
        a.showLibraryRows("hidden",hidden,item->{
            LinearLayout r=row(a);pad(a,r,2,6);r.addView(a.poster(item,35,49),lp(dp(a,35),dp(a,49)));
            TextView n=txt(a,item.name(),15,textColor(a));n.setPadding(dp(a,9),0,dp(a,5),0);r.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(action(a,"Вернуть",()->{a.repo.setHidden(item,false);a.invalidateCatalog();a.refresh();}));add(a.body,r);rule(a,a.body);
        });
        if(hidden.isEmpty())add(a.body,txt(a,"Скрытых тайтлов нет.",14,muted(a)));
    }

    static void settings(MainActivity a){
        add(a.body,title(a,"Настройки",36));
        section(a,a.body,"Предпочтения");LinearLayout display=surface(a,a.body);
        cell(a,display,"Внешний вид","›",()->a.go("appearance"));
        cell(a,display,"Оценивание","›",()->a.go("rating-settings"));
        lastSeparatorOff(display);
        section(a,a.body,"Каталог и данные");LinearLayout storage=surface(a,a.body);
        cell(a,storage,"Каталог","›",()->a.go("catalog-settings"));
        cell(a,storage,"Списки и данные","›",()->a.go("library-settings"));
        lastSeparatorOff(storage);
    }

    static void settingsCategory(MainActivity a,String category){
        switch(category){
            case "appearance": appearanceSettings(a);break;
            case "rating-settings": ratingSettings(a);break;
            case "library-settings": librarySettings(a);break;
            default: catalogSettings(a);break;
        }
        spacer(a,a.body,16);
    }

    private static void appearanceSettings(MainActivity a){
        backTitle(a,"Внешний вид");
        LinearLayout look=surface(a,a.body);
        String[] themes={"dark","light","amoled"},names={"Тёмная","Светлая","AMOLED"};
        int selected=Math.max(0,Arrays.asList(themes).indexOf(a.repo.theme));
        cell(a,look,"Тема",names[selected]+"  ›",()->
            choose(a,"Тема",names,selected,n->{a.repo.theme=themes[n];a.repo.saveSettings();a.refresh();}));
        String[] scaleNames={"Мелкий","Обычный","Крупный"};String[] scales={"small","normal","large"};
        int sizeIndex=Math.max(0,Arrays.asList(scales).indexOf(a.repo.size));
        cell(a,look,"Размер текста",scaleNames[sizeIndex]+"  ›",()->
            choose(a,"Размер текста",scaleNames,sizeIndex,n->{a.repo.size=scales[n];a.repo.saveSettings();a.refresh();}));
        cell(a,look,"Обложка в списке",a.repo.coverRight?"Справа  ›":"Слева  ›",()->
            choose(a,"Обложка в списке",new String[]{"Слева","Справа"},a.repo.coverRight?1:0,n->{a.repo.coverRight=n==1;a.repo.saveSettings();a.refresh();}));
        lastSeparatorOff(look);
    }

    private static void ratingSettings(MainActivity a){
        backTitle(a,"Оценивание");
        LinearLayout lists=surface(a,a.body);
        cell(a,lists,"Шкала оценок","0–"+a.repo.scale+"  ›",()->
            choose(a,"Шкала оценок",new String[]{"0–10","0–5"},a.repo.scale==5?1:0,n->{a.repo.scale=n==1?5:10;a.repo.saveSettings();a.refresh();}));
        Switch review=switcher(a,"Детальная оценка",a.repo.review);
        review.setOnCheckedChangeListener((w,on)->{a.repo.review=on;a.repo.saveSettings();});
        add(lists,review);
        section(a,a.body,"Приоритет аспектов");
        add(a.body,txt(a,"Потяни за ручку и поменяй порядок. Сверху вниз: 40%, 30%, 20%, 10%. Можно также нажать на аспект, чтобы выбрать его позицию.",14,muted(a)));
        spacer(a,a.body,10);
        LinearLayout priority=surface(a,a.body);
        add(priority,RatingControls.priorities(a,a.repo.priorities,size(a,14),next->{
            a.repo.priorities=next;a.repo.saveSettings();
        },(order,from,select)->{
            String[] positions=new String[order.length];
            for(int j=0;j<order.length;j++)positions[j]=(j+1)+". "+RatingMath.LABELS[order[j]];
            choose(a,"Переместить: "+RatingMath.LABELS[order[from]],positions,from,select::accept);
        }));
    }

    private static void librarySettings(MainActivity a){
        backTitle(a,"Списки и данные");
        section(a,a.body,"Названия списков");LinearLayout lists=surface(a,a.body);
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
        lastSeparatorOff(lists);
        section(a,a.body,"Локальная библиотека");LinearLayout library=surface(a,a.body);
        cell(a,library,"Импорт закладок Anixart","›",()->a.go("import"));
        cell(a,library,"Экспорт списков","›",()->a.go("export"));
        cell(a,library,"Скрытые тайтлы","›",()->a.go("hidden"));
        cell(a,library,"Коллекции","›",()->a.go("collections"));
        lastSeparatorOff(library);
    }

    private static void catalogSettings(MainActivity a){
        backTitle(a,"Каталог");
        LinearLayout catalog=surface(a,a.body);
        cell(a,catalog,"Адрес API",a.repo.host+"  ›",()->{
            String[] options={"shikimori.io","shikimori.one"};
            choose(a,"Адрес API",options,Arrays.asList(options).indexOf(a.repo.host),n->{a.repo.host=options[n];a.repo.saveSettings();a.invalidateCatalog();a.refresh();});
        });
        cell(a,catalog,"Проверить подключение","›",()->testHost(a));
        cell(a,catalog,"Источники обложек",a.repo.coverFallback?"Шикимори + MAL  ›":"Шикимори  ›",()->
            choose(a,"Источники обложек",new String[]{"Шикимори + запасной MyAnimeList","Только Шикимори"},
                a.repo.coverFallback?0:1,n->{a.repo.coverFallback=n==0;a.repo.saveSettings();a.clearPosterMisses();a.refresh();}));
        Switch ona=switcher(a,"Скрывать все ONA",a.repo.hideOna);
        ona.setOnCheckedChangeListener((w,on)->{a.repo.hideOna=on;a.repo.saveSettings();a.invalidateCatalog();});
        add(catalog,ona);rule(a,catalog);
        cell(a,catalog,"Скрывать вышедшее до года",a.repo.minYear==0?"Выкл.  ›":a.repo.minYear+"  ›",()->yearFloor(a));
        Switch adults=switcher(a,"Разрешить поиск RX (18+)",a.repo.adultEnabled);
        adults.setOnCheckedChangeListener((w,on)->{
            a.repo.adultEnabled=on;a.repo.saveSettings();a.invalidateCatalog();
        });add(catalog,adults);
        TextView adultHint=txt(a,"В фильтрах появится переключатель «Поиск по 18+ аниме». Без него тайтлы RX не показываются в каталоге.",12,muted(a));
        pad(a,adultHint,8,7);add(catalog,adultHint);rule(a,catalog);
        int hiddenCount=Integer.bitCount(a.repo.suppressedListsMask);
        cell(a,catalog,"Скрывать статусы в лентах",hiddenCount==0?"Нет  ›":hiddenCount+"  ›",()->{
            String[] labels=a.repo.labels.clone();
            boolean[] checked=new boolean[labels.length];
            for(int i=0;i<checked.length;i++)checked[i]=(a.repo.suppressedListsMask&(1<<i))!=0;
            AlertDialog picker=dialog(a).setTitle("Скрывать из лент")
                .setMultiChoiceItems(labels,checked,(d,n,on)->checked[n]=on)
                .setPositiveButton("Применить",(d,w)->{
                    int mask=0;for(int i=0;i<checked.length;i++)if(checked[i])mask|=1<<i;
                    a.repo.suppressedListsMask=mask;a.repo.saveSettings();a.invalidateCatalog();a.refresh();
                }).setNegativeButton("Отмена",null).create();
            present(a,picker);
        });
        TextView feedHint=txt(a,"Действует на «Главную», «Онгоинги» и «Анонсы». Списки и поиск по названию не меняются.",12,muted(a));
        pad(a,feedHint,8,7);add(catalog,feedHint);
    }

    private static void yearFloor(MainActivity a){
        EditText input=new EditText(a);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setSingleLine(true);input.setHint("Например, 2010");
        if(a.repo.minYear>0)input.setText(Integer.toString(a.repo.minYear));
        LinearLayout wrap=col(a);pad(a,wrap,18,4);
        add(wrap,txt(a,"Указанный год включается. Тайтлы без даты остаются видимыми, а закладки не удаляются.",14,muted(a)));
        add(wrap,input);
        AlertDialog d=dialog(a).setTitle("Минимальный год выпуска").setView(wrap)
            .setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null)
            .setNeutralButton("Выключить",(ignored,n)->saveYear(a,0)).create();
        present(a,d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int year=CatalogFilters.year(input.getText().toString().trim());
            if(year==0){input.setError("Введи год от 1907 до 2199");return;}
            d.dismiss();saveYear(a,year);
        });
    }
    private static void saveYear(MainActivity a,int year){
        a.repo.minYear=year;a.repo.saveSettings();a.invalidateCatalog();a.refresh();
    }

    static void bookmarkImport(MainActivity a){
        backTitle(a,"Импорт закладок");
        add(a.body,txt(a,"Выбери CSV из Anixart. Для поиска совпадений названия отправляются в Шикимори. Существующие статусы, оценки и заметки не перезаписываются.",14,muted(a)));
        spacer(a,a.body,12);
        if(a.importing){
            TextView p=txt(a,"",16,textColor(a));add(a.body,p);a.bindImportProgress(p);
            spacer(a,a.body,10);add(a.body,action(a,"Отменить",a::cancelBookmarkImport));return;
        }
        add(a.body,action(a,"Выбрать CSV",a::chooseBookmarkFile));
        if(!a.importNote.isEmpty()){spacer(a,a.body,12);add(a.body,txt(a,a.importNote,15,textColor(a)));}
        if(a.bookmarkRows==null)return;
        List<BookmarkImport.Row> unresolved=new ArrayList<>(), matched=new ArrayList<>();
        int unsupported=0,errors=0;
        for(BookmarkImport.Row row:a.bookmarkRows){
            if(row.chosen!=null)matched.add(row);
            else if(row.bookmark.list<0)unsupported++;
            else unresolved.add(row);
            if(row.networkError)errors++;
        }
        section(a,a.body,"Предпросмотр");
        add(a.body,txt(a,"Совпало: "+matched.size()+". На проверку: "+unresolved.size()+". Неизвестный статус: "+unsupported+".",14,textColor(a)));
        if(errors>0)add(a.body,txt(a,"Шикимори не ответил на часть запросов. Можно искать вручную или повторить импорт позже.",14,muted(a)));
        spacer(a,a.body,12);
        if(!unresolved.isEmpty()){
            add(a.body,action(a,"Проверить несовпадения ("+unresolved.size()+")",()->reviewRows(a,unresolved)));
            spacer(a,a.body,8);
        }
        if(!matched.isEmpty()){
            add(a.body,action(a,"Просмотреть совпадения",()->reviewRows(a,matched)));
            spacer(a,a.body,8);
            add(a.body,action(a,"Импортировать совпавшие ("+matched.size()+")",a::applyBookmarkImport));
        }
    }

    private static void reviewRows(MainActivity a,List<BookmarkImport.Row> rows){
        String[] names=new String[rows.size()];
        for(int i=0;i<rows.size();i++){
            BookmarkImport.Row row=rows.get(i);
            names[i]=row.bookmark.title()+(row.chosen==null?"":"\n→ "+row.chosen.title+" · "+row.chosen.year);
        }
        present(a,dialog(a).setTitle(rows.get(0).chosen==null?"Несовпавшие закладки":"Найденные совпадения")
            .setItems(names,(d,n)->{
                BookmarkImport.Row row=rows.get(n);
                if(row.chosen!=null)present(a,dialog(a).setTitle(row.bookmark.title())
                    .setMessage(row.chosen.title+"\n"+facts(row.chosen.year,kind(row.chosen.kind),row.chosen.original))
                    .setPositiveButton("Другой тайтл",(ignored,v)->{
                        if(row.options.isEmpty())searchBookmark(a,row);
                        else chooseBookmark(a,row,row.options);
                    }).setNeutralButton("Не импортировать",(ignored,v)->{row.chosen=null;a.refresh();})
                    .setNegativeButton("Назад",null).create());
                else if(row.options.isEmpty())searchBookmark(a,row);
                else chooseBookmark(a,row,row.options);
            }).setNegativeButton("Закрыть",null).create());
    }
    private static void chooseBookmark(MainActivity a,BookmarkImport.Row row,List<Entry> results){
        String[] names=new String[results.size()];
        for(int i=0;i<results.size();i++){
            Entry e=results.get(i);names[i]=e.title+"\n"+facts(e.year,kind(e.kind),e.original);
        }
        present(a,dialog(a).setTitle(row.bookmark.title()).setItems(names,(d,n)->{
            row.chosen=results.get(n);row.networkError=false;a.refresh();
        }).setPositiveButton("Другой запрос",(d,n)->searchBookmark(a,row)).setNegativeButton("Пропустить",null).create());
    }
    private static void searchBookmark(MainActivity a,BookmarkImport.Row row){
        EditText input=new EditText(a);input.setSingleLine(true);input.setText(row.bookmark.title());
        LinearLayout outer=col(a);pad(a,outer,18,4);add(outer,input);
        TextView hint=txt(a,"Можно ввести оригинальное название или другой перевод.",13,muted(a));add(outer,hint);
        AlertDialog d=dialog(a).setTitle("Найти тайтл").setView(outer).setPositiveButton("Найти",null)
            .setNegativeButton("Отмена",null).create();
        present(a,d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String term=input.getText().toString().trim();
            if(term.isEmpty()){input.setError("Введи название");return;}
            v.setEnabled(false);hint.setText("Ищу в Шикимори…");
            a.manualBookmarkSearch(term,found->{
                if(!d.isShowing())return;
                v.setEnabled(true);
                if(found==null){hint.setText("Нет связи с каталогом. Попробуй ещё раз.");return;}
                if(found.isEmpty()){hint.setText("Ничего не найдено. Попробуй другое название.");return;}
                d.dismiss();chooseBookmark(a,row,found);
            });
        });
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
                if(!a.repo.exportEligible(i,o))continue;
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
        String[] fields={"Итоговая оценка","Старые заметки","Дата просмотра","Коллекции"};
        for(int j=0;j<fields.length;j++){
            final int n=j;CheckBox c=check(a,fields[j],false);
            c.setOnCheckedChangeListener((v,on)->{switch(n){case 0:o.rating=on;break;case 1:o.comments=on;break;case 2:o.date=on;break;case 3:o.collections=on;break;default:break;}});
            add(details,c);
        }
        section(a,a.body,"Отдельные критерии");
        LinearLayout axes=surface(a,a.body);
        for(int i=0;i<RatingMath.COUNT;i++){
            int axis=i;CheckBox c=check(a,RatingMath.LABELS[i],false);
            c.setOnCheckedChangeListener((v,on)->o.axes[axis]=on);add(axes,c);
        }
        if(a.repo.adultEnabled){CheckBox extra=check(a,"Добавить также мои 18+ аниме",false);
            extra.setOnCheckedChangeListener((v,on)->{o.includeAdult=on;recount.run();});add(axes,extra);}
        spacer(a,a.body,12);add(a.body,count);spacer(a,a.body,8);
        TextView save=action(a,"Сохранить файл",()->a.exportFile(o,false));
        TextView share=action(a,"Поделиться",()->a.exportFile(o,true));
        resultActions.add(save);resultActions.add(share);
        touch(a,save,a.ui.palette(0xffe8e0d5,0xff333033,0xff142032),17,line(a));
        add(a.body,save);spacer(a,a.body,7);add(a.body,share);
        recount.run();spacer(a,a.body,16);
    }
}
