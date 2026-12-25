package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * An icon inside concentric rings from the outside in, with the selected choice named below. Choices are shared
 * equally between the rings, and the ring holding the selection is lit.
 * Swipe to change the selection; tap to act on it.
 */
final class ModeDial extends View {
    private final int WHITE=Md.ON_SURFACE;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface semibold;
    private final SharedPreferences data;
    private final String key;
    private final int[] accents;
    private final float[][] arcs;
    private final IntFunction<String> caption,icon;
    private final IntConsumer changed,tapped;
    private final int count;
    private int selected;
    private float downX,downY;

    /**
     * @param key      remembers the selection
     * @param count    how many choices there are, a multiple of the number of rings
     * @param arcs     for each ring, the relative lengths of its arcs
     * @param caption  the line under the dial for a selection
     * @param icon     the drawable in the middle for a selection
     */
    ModeDial(Context context,String key,int count,int[] accents,float[][] arcs,IntFunction<String> caption,IntFunction<String> icon,
            IntConsumer changed,IntConsumer tapped) {
        super(context);
        this.key=key; this.count=count; this.accents=accents; this.arcs=arcs; this.caption=caption; this.icon=icon;
        this.changed=changed; this.tapped=tapped;
        semibold=Md.font(600);
        data=context.getSharedPreferences("dials",Context.MODE_PRIVATE);
        setClickable(true); setFocusable(true);
        selected=Math.floorMod(data.getInt(key,0),count);
        refresh();
    }

    int selected() { return selected; }

    /** Redraws after something outside the dial changed what it shows. */
    void refresh() {
        setContentDescription(caption.apply(selected)+". Tap to start or stop, swipe to change.");
        invalidate();
    }

    /** Shows a choice that was made elsewhere, without acting on it. */
    void choose(int index) { selected=Math.floorMod(index,count); data.edit().putInt(key,selected).apply(); refresh(); }

    private void select(int index) {
        selected=Math.floorMod(index,count);
        data.edit().putInt(key,selected).apply();
        changed.accept(selected);
        refresh();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
            downX=event.getX(); downY=event.getY();
        } else if(event.getActionMasked()==MotionEvent.ACTION_MOVE) {
            // Sideways it turns the dial; up or down it moves the page.
            if(Math.abs(event.getX()-downX)>ViewConfiguration.get(getContext()).getScaledTouchSlop()) getParent().requestDisallowInterceptTouchEvent(true);
        } else if(event.getActionMasked()==MotionEvent.ACTION_UP) {
            float along=event.getX()-downX;
            if(Math.abs(along)>ViewConfiguration.get(getContext()).getScaledTouchSlop()*2) {
                select(selected+(along<0?1:-1));
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            } else performClick();
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        tapped.accept(selected);
        refresh();
        return true;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action,Bundle arguments) {
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { select(selected+1); return true; }
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { select(selected-1); return true; }
        return super.performAccessibilityAction(action,arguments);
    }

    @Override protected void onDraw(Canvas canvas) {
        float density=getResources().getDisplayMetrics().density;
        float x=getWidth()/2f,y=getHeight()/2f-8*density,outer=75*density;
        paint.setStyle(Paint.Style.STROKE);
        int lit=selected*arcs.length/count;
        for(int i=0;i<arcs.length;i++) {
            float radius=outer-i*14*density,total=0,start=-90,gap=7;
            for(float length:arcs[i]) total+=length;
            paint.setStrokeWidth((i==lit?5:2.5f)*density);
            paint.setColor(accents[i]); paint.setAlpha(i==lit?255:70);
            for(float length:arcs[i]) {
                float part=360*length/total;
                canvas.drawArc(x-radius,y-radius,x+radius,y+radius,start+gap/2,part-gap,false,paint);
                start+=part;
            }
        }
        paint.setAlpha(255);
        int half=Math.round(21*density);
        Drawable mark=getContext().getDrawable(getResources().getIdentifier(icon.apply(selected),"drawable",getContext().getPackageName())).mutate();
        mark.setTint(accents[lit]);
        mark.setBounds(Math.round(x)-half,Math.round(y)-half,Math.round(x)+half,Math.round(y)+half);
        mark.draw(canvas);
        paint.setStyle(Paint.Style.FILL); paint.setColor(WHITE); paint.setTypeface(semibold); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,Type.BODY,getResources().getDisplayMetrics()));
        canvas.drawText(caption.apply(selected),x,y+outer+26*density,paint);
    }
}
