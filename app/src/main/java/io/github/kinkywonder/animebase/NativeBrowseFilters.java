package io.github.kinkywonder.animebase;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static io.github.kinkywonder.animebase.NativeUi.MUTED;
import static io.github.kinkywonder.animebase.NativeUi.TEXT;

final class NativeBrowseFilters {
    final Set<String> includeGenres=new LinkedHashSet<>(), excludeGenres=new LinkedHashSet<>();
    final Set<String> includeKinds=new LinkedHashSet<>(), excludeKinds=new LinkedHashSet<>();
    int fromYear,toYear;
    String status="";
    interface Destination {void apply();}

    static AlertDialog.Builder themed(MainActivity a){
        return new AlertDialog.Builder(a,"light".equals(a.repo.theme)?android.R.style.Theme_Material_Light_Dialog_Alert:
            android.R.style.Theme_Material_Dialog_Alert);
    }

    void restore(SharedPreferences preferences,String key){
        includeGenres.addAll(preferences.getStringSet(key+".genre.include",java.util.Collections.emptySet()));
        excludeGenres.addAll(preferences.getStringSet(key+".genre.exclude",java.util.Collections.emptySet()));
        includeKinds.addAll(preferences.getStringSet(key+".kind.include",java.util.Collections.emptySet()));
        excludeKinds.addAll(preferences.getStringSet(key+".kind.exclude",java.util.Collections.emptySet()));
        fromYear=preferences.getInt(key+".from",0);toYear=preferences.getInt(key+".to",0);
        status=preferences.getString(key+".status","");
    }

    void persist(SharedPreferences preferences,String key){
        preferences.edit().putStringSet(key+".genre.include",new LinkedHashSet<>(includeGenres))
            .putStringSet(key+".genre.exclude",new LinkedHashSet<>(excludeGenres))
            .putStringSet(key+".kind.include",new LinkedHashSet<>(includeKinds))
            .putStringSet(key+".kind.exclude",new LinkedHashSet<>(excludeKinds))
            .putInt(key+".from",fromYear).putInt(key+".to",toYear).putString(key+".status",status).apply();
    }

    String yearsLabel(){
        if(fromYear==0&&toYear==0)return "Годы";
        if(fromYear>0&&toYear==0)return "От "+fromYear;
        if(fromYear==0)return "До "+toYear;
        return fromYear==toYear?Integer.toString(fromYear):fromYear+"–"+toYear;
    }

    static String label(String name, Set<String> include, Set<String> exclude){
        return name+(include.isEmpty()?"":" +"+include.size())+(exclude.isEmpty()?"":" −"+exclude.size());
    }

    static void choices(MainActivity a,String title,Map<String,String> labels,Set<String> include,Set<String> exclude,Destination done){
        LinkedHashSet<String> yes=new LinkedHashSet<>(include), no=new LinkedHashSet<>(exclude);
        LinearLayout wrapper=a.ui.column();
        wrapper.setPadding(a.ui.dp(16),a.ui.dp(8),a.ui.dp(16),a.ui.dp(5));
        TextView hint=a.ui.text("«+» включить  ·  «−» исключить. Повторное нажатие снимает выбор.",13,MUTED);
        wrapper.addView(hint,a.ui.size(-1,-2));a.ui.gap(wrapper,8);
        ScrollView scroll=new ScrollView(a);LinearLayout rows=a.ui.column();
        scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        int max=Math.round(a.getResources().getDisplayMetrics().heightPixels*.53f);
        wrapper.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(max,a.ui.dp(52*Math.max(1,labels.size())))));
        if(labels.isEmpty()){
            TextView empty=a.ui.text("Список жанров пока недоступен. Попробуй позже.",13,MUTED);
            rows.addView(empty,a.ui.size(-1,-2));
        }
        ArrayList<Runnable> repaint=new ArrayList<>();
        for(Map.Entry<String,String> option:labels.entrySet()){
            String key=option.getKey(), name=option.getValue();
            LinearLayout row=a.ui.row();row.setGravity(Gravity.CENTER_VERTICAL);
            TextView value=a.ui.text(name,14,TEXT);
            row.addView(value,new LinearLayout.LayoutParams(0,-2,1));
            TextView plus=a.ui.action("+",()->{}), minus=a.ui.action("−",()->{});
            plus.setContentDescription("Включить: "+name);minus.setContentDescription("Исключить: "+name);
            row.addView(plus,a.ui.size(44,44));
            LinearLayout.LayoutParams mp=a.ui.size(44,44);mp.leftMargin=a.ui.dp(6);row.addView(minus,mp);
            rows.addView(row,a.ui.size(-1,52));
            Runnable paint=()->{
                plus.setText(yes.contains(key)?"✓ +":"+");minus.setText(no.contains(key)?"✓ −":"−");
                plus.setSelected(yes.contains(key));minus.setSelected(no.contains(key));
            };
            repaint.add(paint);
            a.ui.on(plus,()->{if(!yes.remove(key)){yes.add(key);no.remove(key);}paint.run();});
            a.ui.on(minus,()->{if(!no.remove(key)){no.add(key);yes.remove(key);}paint.run();});
            paint.run();
        }
        AlertDialog dialog=themed(a).setTitle(title).setView(wrapper).setNegativeButton("Отмена",null)
            .setNeutralButton("Сбросить",null).setPositiveButton("Применить",(d,w)->{
                include.clear();include.addAll(yes);exclude.clear();exclude.addAll(no);done.apply();
            }).create();
        dialog.setOnShowListener(d->dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{
            yes.clear();no.clear();for(Runnable reset:repaint)reset.run();
        }));
        dialog.show();
    }

    void years(MainActivity a,Destination done){
        LinearLayout body=a.ui.column();body.setPadding(a.ui.dp(16),a.ui.dp(10),a.ui.dp(16),0);
        int current=Calendar.getInstance().get(Calendar.YEAR);
        EditText first=yearInput(a,"От",fromYear), last=yearInput(a,"До",toYear);
        LinearLayout bounds=a.ui.row();
        bounds.addView(first,new LinearLayout.LayoutParams(0,-2,1));bounds.addView(last,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(bounds,a.ui.size(-1,-2));a.ui.gap(body,8);
        LinearLayout presets=a.ui.row();
        for(int distance:new int[]{0,1,5,10}){
            String name=distance==0?"Все":distance==1?"Этот год":distance+" лет";
            TextView chip=a.ui.action(name,()->{
                first.setText(distance==0?"":Integer.toString(current-distance+1));
                last.setText(distance==0?"":Integer.toString(current));
            });
            chip.setTextSize(11);chip.setPadding(a.ui.dp(3),0,a.ui.dp(3),0);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,a.ui.dp(39),1);p.setMargins(a.ui.dp(2),0,a.ui.dp(2),0);presets.addView(chip,p);
        }
        body.addView(presets,a.ui.size(-1,-2));a.ui.gap(body,9);
        body.addView(a.ui.text("Границы включаются. Пустое поле оставляет год без ограничения.",12,MUTED),a.ui.size(-1,-2));
        AlertDialog dialog=themed(a).setTitle("Диапазон лет").setView(body)
            .setNegativeButton("Отмена",null).setPositiveButton("Применить",null).create();
        dialog.setOnShowListener(d->dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            int lo=readYear(first,current),hi=readYear(last,current);
            if(lo<0||hi<0)return;
            if(lo>0&&hi>0&&lo>hi){last.setError("Год «До» должен быть не раньше «От»");return;}
            fromYear=lo;toYear=hi;dialog.dismiss();done.apply();
        }));
        dialog.show();
    }

    private static EditText yearInput(MainActivity a,String hint,int year){
        EditText field=new EditText(a);field.setSingleLine(true);field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);field.setTextSize(16);field.setTextColor(a.ui.ink(TEXT));
        field.setHintTextColor(a.ui.ink(MUTED));field.setContentDescription(hint);
        if(year>0)field.setText(Integer.toString(year));return field;
    }

    private static int readYear(EditText field,int current){
        String value=field.getText().toString().trim();if(value.isEmpty())return 0;
        try{
            int year=Integer.parseInt(value);
            if(year>=1907&&year<=current+4)return year;
        }catch(NumberFormatException ignored){}
        field.setError("Год от 1907 до "+(current+4));return -1;
    }
}
