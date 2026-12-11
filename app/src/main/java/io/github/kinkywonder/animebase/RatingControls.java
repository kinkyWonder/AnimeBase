package io.github.kinkywonder.animebase;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Rating inputs and priority reorder, shared by quick ratings, detailed ratings and settings. */
final class RatingControls {
    private RatingControls() {}

    static LinearLayout rating(MainActivity a,String label,int max,int initial,float labelSize,
            IntConsumer preview,IntConsumer commit){
        LinearLayout shell=a.ui.column();
        TextView heading=a.ui.text(label,labelSize,NativeUi.TEXT);
        heading.setTypeface(a.ui.strong());
        shell.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout controls=a.ui.row();
        controls.setGravity(Gravity.CENTER_VERTICAL);
        TextView amount=a.ui.text("",labelSize,NativeUi.MUTED);
        amount.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        amount.setTypeface(a.ui.strong());
        amount.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Scrubber track=new Scrubber(a,amount,label,max,initial,preview,commit);
        controls.addView(track,new LinearLayout.LayoutParams(0,a.ui.dp(44),1));
        LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(-2,-2);
        badge.setMarginStart(a.ui.dp(10));
        amount.setMinWidth(a.ui.dp(52));
        controls.addView(amount,badge);
        shell.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        return shell;
    }

    private static final class Scrubber extends SeekBar implements SeekBar.OnSeekBarChangeListener {
        private final MainActivity a;
        private final TextView amount;
        private final String label;
        private final IntConsumer preview,commit;
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int chosen,before;
        private boolean tracking,cancelled;
        Scrubber(MainActivity a,TextView amount,String label,int max,int initial,
                IntConsumer preview,IntConsumer commit){
            super(a);
            this.a=a;this.amount=amount;this.label=label;this.preview=preview;this.commit=commit;
            chosen=Math.max(-1,Math.min(max,initial));
            int pad=a.ui.dp(9);
            setPadding(pad,0,pad,0);
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setMax(max);
            setProgress(Math.max(0,chosen));
            setFocusable(true);
            setKeyProgressIncrement(1);
            setBackground(null);
            setOnSeekBarChangeListener(this);
            showValue();
        }
        private void showValue(){
            amount.setText((chosen<0?"—":Integer.toString(chosen))+" / "+getMax());
            amount.setTextColor(chosen<0?a.ui.ink(NativeUi.MUTED):a.ui.palette(0xff244d76,0xffd5e6ff,0xffa4caff));
            setContentDescription(Build.VERSION.SDK_INT<30&&chosen<0?label+", без оценки":label);
            if(Build.VERSION.SDK_INT>=30)setStateDescription(chosen<0?"Без оценки":chosen+" из "+getMax());
            invalidate();
        }
        private void change(int value){
            if(chosen==value)return;
            chosen=value;showValue();
            if(preview!=null)preview.accept(chosen);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            cancelled=event.getActionMasked()==MotionEvent.ACTION_CANCEL;
            return super.onTouchEvent(event);
        }
        @Override public void onStartTrackingTouch(SeekBar bar){tracking=true;before=chosen;invalidate();}
        @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
            if(!user)return;
            int previous=chosen;change(progress);
            if(!tracking&&commit!=null&&chosen!=previous)commit.accept(chosen);
        }
        @Override public void onStopTrackingTouch(SeekBar bar){
            tracking=false;
            if(cancelled){
                setProgress(Math.max(0,before));change(before);
            }else{
                change(getProgress()); // A tap on zero must also set a previously unscored row.
                if(commit!=null&&chosen!=before)commit.accept(chosen);
            }
            invalidate();
        }
        @Override public boolean performAccessibilityAction(int action,android.os.Bundle args){
            if(chosen<0&&action==android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()
                    &&args!=null&&args.containsKey(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)
                    &&args.getFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)==0f){
                change(0);if(commit!=null)commit.accept(0);return true;
            }
            return super.performAccessibilityAction(action,args);
        }
        @Override protected synchronized void onDraw(Canvas c){
            float left=getPaddingLeft(),right=getWidth()-getPaddingRight();
            if(right<=left)return;
            float y=getHeight()/2f,r=a.ui.dp(7);
            brush.setColor(a.ui.palette(0xffded8d2,0xff494643,0xff26303b));
            c.drawRoundRect(left,y-r,right,y+r,r,r,brush);
            if(chosen>=0){
                float x=left+(right-left)*chosen/getMax();
                int fill=a.ui.palette(0xff3d6287,0xffc7dcff,0xffa4caff);
                brush.setColor(fill);
                if(x>left)c.drawRoundRect(left,y-r,x,y+r,r,r,brush);
                if(isFocused()||tracking){
                    brush.setColor(a.ui.palette(0xff819cb8,0xff7b8fa8,0xff4976a9));
                    c.drawCircle(x,y,a.ui.dp(9),brush);
                    brush.setColor(fill);
                }
                c.drawCircle(x,y,a.ui.dp(6),brush);
            }else if(isFocused()){
                brush.setStyle(Paint.Style.STROKE);
                brush.setStrokeWidth(a.ui.dp(2));
                brush.setColor(a.ui.palette(0xff3d6287,0xffc7dcff,0xffa4caff));
                c.drawRoundRect(left,y-r,right,y+r,r,r,brush);
                brush.setStyle(Paint.Style.FILL);
            }
        }
    }

    interface PositionPicker {
        void show(int[] order,int from,IntConsumer select);
    }

    static LinearLayout priorities(MainActivity a,int[] initial,float size,
            Consumer<int[]> commit,PositionPicker picker){
        return new Priorities(a,initial,size,commit,picker);
    }

    private static final class Priorities extends LinearLayout {
        private final MainActivity a;
        private final Consumer<int[]> commit;
        private final PositionPicker picker;
        private final float textSize;
        private final TextView[] weights=new TextView[RatingMath.COUNT];
        private int[] order;
        private int from=-1,target=-1;
        private float start;
        private boolean dragged;
        private int pointer=-1;

        Priorities(MainActivity a,int[] initial,float size,Consumer<int[]> commit,PositionPicker picker){
            super(a);this.a=a;this.textSize=size;this.commit=commit;this.picker=picker;
            setOrientation(VERTICAL);
            order=RatingMath.validOrder(initial)?initial.clone():RatingMath.defaults();
            populate();
        }

        private void populate(){
            removeAllViews();
            for(int i=0;i<order.length;i++){
                final int index=i;
                LinearLayout row=a.ui.row();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(a.ui.dp(52));
                row.setPaddingRelative(a.ui.dp(11),a.ui.dp(2),a.ui.dp(3),a.ui.dp(2));
                row.setBackground(a.ui.press(a.ui.palette(0xfffbf7f0,0xff202022,Color.BLACK),11,0));
                a.ui.on(row,()->pick(index));

                TextView name=a.ui.text(RatingMath.LABELS[order[i]],textSize,NativeUi.TEXT);
                name.setTypeface(a.ui.strong());
                row.addView(name,new LayoutParams(0,-2,1));
                TextView weight=a.ui.text("",textSize,NativeUi.MUTED);
                weights[i]=weight;showWeight(i,i);
                weight.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
                row.addView(weight,new LayoutParams(-2,-2));

                Grip grip=new Grip(a);
                grip.setContentDescription("Приоритет: "+RatingMath.LABELS[order[i]]);
                grip.setOnClickListener(v->pick(index));
                grip.setOnTouchListener((v,event)->handle(v,index,event));
                LayoutParams handle=new LayoutParams(a.ui.dp(48),a.ui.dp(48));
                handle.setMarginStart(a.ui.dp(5));
                row.addView(grip,handle);
                addView(row,new LayoutParams(-1,-2));
            }
        }

        private void showWeight(int row,int slot){weights[row].setText((40-slot*10)+"%");}
        private void pick(int index){picker.show(order.clone(),index,to->reorder(index,to));}

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        private boolean handle(View grip,int index,MotionEvent event){
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(from!=-1)return false;
                    from=index;target=index;start=event.getRawY();dragged=false;pointer=event.getPointerId(0);
                    intercept(false);
                    grip.setPressed(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if(from!=index||event.findPointerIndex(pointer)!=0)return true;
                    float travel=event.getRawY()-start;
                    if(!dragged&&Math.abs(travel)<ViewConfiguration.get(getContext()).getScaledTouchSlop())return true;
                    if(!dragged){dragged=true;getChildAt(from).setTranslationZ(a.ui.dp(8));}
                    displace(travel);
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if(from==index&&event.getPointerId(event.getActionIndex())==pointer)end(grip,false);
                    return true;
                case MotionEvent.ACTION_UP:
                    if(from==index)end(grip,true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if(from==index)end(grip,false);
                    return true;
                default:return true;
            }
        }

        private void intercept(boolean allow){
            ViewParent parent=getParent();
            if(parent!=null)parent.requestDisallowInterceptTouchEvent(!allow);
        }
        private void displace(float travel){
            View current=getChildAt(from);
            float origin=current.getTop(), lowest=getChildAt(getChildCount()-1).getTop();
            float y=Math.max(getChildAt(0).getTop(),Math.min(lowest,origin+travel));
            int next=0;
            while(next+1<getChildCount()&&y>(getChildAt(next).getTop()+getChildAt(next+1).getTop())/2f)next++;
            if(next!=target){
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                target=next;
            }
            for(int i=0;i<getChildCount();i++){
                View row=getChildAt(i);
                int slot=i==from?target:i<from&&i>=target?i+1:i>from&&i<=target?i-1:i;
                showWeight(i,slot);
                row.setTranslationY(i==from?y-origin:getChildAt(slot).getTop()-row.getTop());
            }
        }
        private void end(View grip,boolean apply){
            int source=from,dest=target;
            boolean tap=!dragged;
            from=-1;target=-1;pointer=-1;dragged=false;
            grip.setPressed(false);intercept(true);
            for(int i=0;i<getChildCount();i++){
                View row=getChildAt(i);row.setTranslationY(0);row.setTranslationZ(0);showWeight(i,i);
            }
            if(apply&&tap)grip.performClick();
            else if(apply)reorder(source,dest);
        }
        private void reorder(int source,int dest){
            if(source==dest||dest<0||dest>=order.length)return;
            int axis=order[source];
            if(source<dest)System.arraycopy(order,source+1,order,source,dest-source);
            else System.arraycopy(order,dest,order,dest+1,source-dest);
            order[dest]=axis;
            commit.accept(order.clone());
            populate();
        }
    }

    private static final class Grip extends View {
        private final MainActivity a;
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        Grip(MainActivity a){
            super(a);this.a=a;
            setFocusable(true);
            setBackground(a.ui.press(Color.TRANSPARENT,12,0));
        }
        @Override protected void onDraw(Canvas c){
            brush.setColor(a.ui.ink(NativeUi.MUTED));brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setStrokeWidth(a.ui.dp(2));
            float x=getWidth()/2f,y=getHeight()/2f,w=a.ui.dp(7);
            for(int i=-1;i<=1;i++)c.drawLine(x-w,y+i*a.ui.dp(5),x+w,y+i*a.ui.dp(5),brush);
        }
    }
}
