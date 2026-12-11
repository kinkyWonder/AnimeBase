package io.github.kinkywonder.animebase;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.PathInterpolator;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.util.TypedValue;

final class NativeUi {
    static final int TEXT=0xfff0ebe6,MUTED=0xffc2b9b0,BG=0xff1a1918,PANEL=0xff282624,
      LINE=0xff45403c,BLUE=0xffb7d1ff,PRESS=0x21ffffff;
    private static final PathInterpolator SOFT=new PathInterpolator(.2f,.75f,.2f,1f);
    final Context context;
    boolean light,amoled;
    private long checkedMotionAt=-999;
    private boolean settingsAllowMotion=true;
    private final Typeface sans,strong,serif;
    NativeUi(Context context){
        this.context=context;
        sans=asset("nunito-regular.ttf",Typeface.DEFAULT);
        strong=asset("nunito-semibold.ttf",Typeface.DEFAULT_BOLD);
        serif=asset("cormorant.ttf",Typeface.SERIF);
    }
    private Typeface asset(String file,Typeface fallback){
        try{return Typeface.createFromAsset(context.getAssets(),"fonts/"+file);}
        catch(RuntimeException e){return fallback;}
    }
    int dp(float x){return Math.round(x*context.getResources().getDisplayMetrics().density);}
    int palette(int lightColor,int darkColor,int amoledColor){return light?lightColor:amoled?amoledColor:darkColor;}
    int ink(int color){
        return color==TEXT?palette(0xff1d1b19,TEXT,0xfff1f5fb)
            :color==MUTED?palette(0xff625d58,MUTED,0xffadb7c5):color;
    }
    TextView text(String value,float size,int color){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        t.setTextColor(ink(color));t.setTypeface(sans);t.setIncludeFontPadding(false);return t;
    }
    TextView heading(String value,float size){
        TextView t=text(value,size,TEXT);t.setTypeface(serif);return t;
    }
    Typeface font(){return sans;}
    Typeface strong(){return strong;}
    TextView action(String label,Runnable action){
        TextView t=text(label,13,TEXT);t.setTypeface(strong);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(44));t.setPadding(dp(9),0,dp(9),0);
        t.setBackground(press(palette(0xffeee6dc,0xff302c29,Color.BLACK),99,amoled?0xff29313b:0));on(t,action);return t;
    }
    // Non-consuming touch listener: Android View owns performClick, keyboard and accessibility.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void on(View v,Runnable run){
        v.setOnClickListener(x->run.run());v.setFocusable(true);
        v.setOnTouchListener((target,e)->{
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                if(motion()){
                    target.animate().cancel();target.setAlpha(1f);target.setTranslationY(0f);
                    target.animate().scaleX(.982f).scaleY(.982f).setStartDelay(0).setDuration(86).setInterpolator(SOFT).start();
                }
            }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                if(motion())target.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(125).setInterpolator(SOFT).start();
                else{target.setScaleX(1f);target.setScaleY(1f);}
            }
            return false; // Let the platform perform click, scrolling, focus and accessibility.
        });
    }
    boolean motion(){
        try{
            if(Build.VERSION.SDK_INT>=26&&!ValueAnimator.areAnimatorsEnabled())return false;
            long now=SystemClock.uptimeMillis();
            if(now-checkedMotionAt>250L){
                settingsAllowMotion=Settings.Global.getFloat(context.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
                   && Settings.Global.getFloat(context.getContentResolver(),Settings.Global.TRANSITION_ANIMATION_SCALE,1f)>0f;
                checkedMotionAt=now;
            }
            return settingsAllowMotion;
        }catch(RuntimeException ignored){return true;}
    }
    void enter(View view,float dyDp,long delayMs){
        if(!motion())return;
        view.animate().cancel();view.setAlpha(.73f);view.setTranslationY(dp(dyDp));
        view.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(200).setInterpolator(SOFT).start();
    }
    void settle(View view){
        view.animate().cancel();view.setAlpha(1f);view.setTranslationY(0f);view.setScaleX(1f);view.setScaleY(1f);
    }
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
    android.graphics.drawable.Drawable press(int color,float radiusDp,int stroke){
        if(!motion()){
            android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
            states.addState(new int[]{android.R.attr.state_pressed},shape(palette(0xffdfd7ce,0xff45403c,0xff202a36),radiusDp,stroke));
            states.addState(new int[0],shape(color,radiusDp,stroke));
            return states;
        }
        return new RippleDrawable(ColorStateList.valueOf(light?0x20000000:PRESS),shape(color,radiusDp,stroke),shape(Color.WHITE,radiusDp,0));
    }
    void ripple(View v,float radiusDp){
        v.setForeground(motion()?new RippleDrawable(ColorStateList.valueOf(light?0x20000000:PRESS),null,shape(Color.WHITE,radiusDp,0)):press(Color.TRANSPARENT,radiusDp,0));
    }
    void gap(LinearLayout box,int dp){View v=new View(context);box.addView(v,new LinearLayout.LayoutParams(1,this.dp(dp)));}
    LinearLayout.LayoutParams size(int width,int height){return new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height));}
    void heading(LinearLayout parent,String text,float points,int bottomMargin){
        LinearLayout.LayoutParams lp=size(-1,-2);lp.bottomMargin=dp(bottomMargin);parent.addView(heading(text,points),lp);
    }
}
