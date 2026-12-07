package io.github.kinkywonder.animebase;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.util.TypedValue;

final class NativeUi {
    static final int TEXT=0xffefeeeb,MUTED=0xffb9b8b6,BG=0xff111112,PANEL=0xff1d1d1f,
      LINE=0xff3d3d40,BLUE=0xffb7d1ff,PRESS=0x36ffffff;
    final Context context;
    boolean light;
    private final Typeface sans,serif;
    NativeUi(Context context){
        this.context=context;
        Typeface a,b;
        try{a=Typeface.createFromAsset(context.getAssets(),"fonts/onest.ttf");}catch(RuntimeException e){a=Typeface.DEFAULT;}
        try{b=Typeface.createFromAsset(context.getAssets(),"fonts/cormorant.ttf");}catch(RuntimeException e){b=Typeface.SERIF;}
        sans=a;serif=b;
    }
    int dp(float x){return Math.round(x*context.getResources().getDisplayMetrics().density);}
    int ink(int color){return !light?color:color==TEXT?0xff1d1b19:color==MUTED?0xff625d58:color;}
    TextView text(String value,float size,int color){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        t.setTextColor(ink(color));t.setTypeface(sans);t.setIncludeFontPadding(false);return t;
    }
    TextView heading(String value,float size){
        TextView t=text(value,size,TEXT);t.setTypeface(Typeface.create(serif,Typeface.BOLD));return t;
    }
    Typeface font(){return sans;}
    TextView action(String label,Runnable action){
        TextView t=text(label,13,TEXT);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(44));t.setPadding(dp(9),0,dp(9),0);
        t.setBackground(press(light?0xffeee6dc:0xff242426,10,light?0xffd2ccc3:LINE));on(t,action);return t;
    }
    void on(View v,Runnable run){v.setOnClickListener(x->run.run());v.setFocusable(true);}
    LinearLayout column(){LinearLayout box=new LinearLayout(context);box.setOrientation(LinearLayout.VERTICAL);return box;}
    LinearLayout row(){LinearLayout box=new LinearLayout(context);box.setOrientation(LinearLayout.HORIZONTAL);return box;}
    GradientDrawable shape(int color,float radiusDp,int stroke){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radiusDp));
        if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    GradientDrawable gradient(int start,int end,float radiusDp,int stroke){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});
        g.setCornerRadius(dp(radiusDp));if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    RippleDrawable press(int color,float radiusDp,int stroke){
        return new RippleDrawable(ColorStateList.valueOf(light?0x26000000:PRESS),shape(color,radiusDp,stroke),shape(Color.WHITE,radiusDp,0));
    }
    void ripple(View v,float radiusDp){
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(light?0x26000000:PRESS),null,shape(Color.WHITE,radiusDp,0)));
    }
    void gap(LinearLayout box,int dp){View v=new View(context);box.addView(v,new LinearLayout.LayoutParams(1,this.dp(dp)));}
    LinearLayout.LayoutParams size(int width,int height){return new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height));}
    void heading(LinearLayout parent,String text,float points,int bottomMargin){
        LinearLayout.LayoutParams lp=size(-1,-2);lp.bottomMargin=dp(bottomMargin);parent.addView(heading(text,points),lp);
    }
}
