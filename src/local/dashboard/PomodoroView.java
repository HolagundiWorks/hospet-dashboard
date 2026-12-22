package local.dashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

/** Daily focus: the Pomodoro dial (drag to set, tap to start or pause, double-tap to reset) with a ring of the day's sessions inside it. */
final class PomodoroView extends View {
    private static final int WHITE=0xfff4f4f4, SECONDARY=0xffc1c7cd, TRACK=0xff262626, INFO=0xff4589ff, SUCCESS=0xff6fdc8c;

    private static final int DAILY_SESSIONS=8;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface mono,regular;
    private final GestureDetector taps;
    private final Runnable changed;
    private boolean dragging;
    private int previewMinutes=-1;

    /** `changed` runs after the timer is started, paused, reset or set. */
    PomodoroView(Context context,Runnable changed) {
        super(context);
        this.changed=changed;
        mono=Typeface.createFromAsset(context.getAssets(),"IBMPlexMono-Regular.ttf");
        regular=new Typeface.Builder(context.getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' 400").build();
        setClickable(true); setFocusable(true);
        taps=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent event) { performClick(); return true; }
            @Override public boolean onDoubleTap(MotionEvent event) { reset(); return true; }
        });
    }

    private float density() { return getResources().getDisplayMetrics().density; }
    private float radius() { return Math.min(getWidth(),getHeight())/2f-9*density(); }
    private float focusRadius() { return radius()-12*density(); }

    /** Redraws and refreshes the spoken label; called once a second while the screen shows. */
    void update() {
        PomodoroTimer.State state=PomodoroTimer.state(getContext());
        long seconds=(state.remaining+999)/1000;
        setContentDescription((state.running?"Pause ":"Start ")+(state.focus?"focus":"break")
            +String.format(Locale.ENGLISH," timer, %02d:%02d remaining",seconds/60,seconds%60)
            +". Daily focus, "+PomodoroTimer.completedToday(getContext())+" of "+DAILY_SESSIONS+" sessions");
        invalidate();
    }

    private void notifyChanged() {
        update(); changed.run();
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }
    private void reset() { PomodoroTimer.reset(getContext()); notifyChanged(); }
    private void setMinutes(int minutes) { PomodoroTimer.setDuration(getContext(),minutes); notifyChanged(); }
    private int minutes() { return (int)Math.ceil(PomodoroTimer.state(getContext()).remaining/(double)TimerDial.MINUTE_MS); }

    @Override public boolean performClick() {
        super.performClick();
        PomodoroTimer.toggle(getContext()); notifyChanged();
        return true;
    }

    private void drag(float dx,float dy) {
        float dead=radius()*.14f;
        if(dx*dx+dy*dy<dead*dead) return;
        previewMinutes=TimerDial.minuteAt(dx,dy,previewMinutes);
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float dx=event.getX()-getWidth()/2f, dy=event.getY()-getHeight()/2f;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            // Touches outside the dial are not meant for it.
            float reach=radius()+14*density();
            if(dx*dx+dy*dy>reach*reach) return false;
            // The outer band sets the duration; the middle starts, pauses and resets.
            float inner=radius()-6*density();
            dragging=dx*dx+dy*dy>=inner*inner;
            if(dragging) {
                getParent().requestDisallowInterceptTouchEvent(true);
                previewMinutes=(int)Math.round(PomodoroTimer.state(getContext()).remaining/(double)TimerDial.MINUTE_MS);
                drag(dx,dy);
                return true;
            }
        }
        if(!dragging) { taps.onTouchEvent(event); return true; }
        if(action==MotionEvent.ACTION_MOVE) drag(dx,dy);
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            if(action==MotionEvent.ACTION_UP) drag(dx,dy);
            int selected=previewMinutes;
            dragging=false; previewMinutes=-1;
            if(action==MotionEvent.ACTION_UP && selected>=0) setMinutes(selected); else invalidate();
        }
        return true;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0,TimerDial.MAX_MINUTES,minutes()));
        info.setLongClickable(true);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK,"Reset Pomodoro"));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action,Bundle arguments) {
        if(action==AccessibilityNodeInfo.ACTION_LONG_CLICK) { reset(); return true; }
        if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && arguments!=null) {
            setMinutes(Math.round(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE))); return true;
        }
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            setMinutes(minutes()+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1)); return true;
        }
        return super.performAccessibilityAction(action,arguments);
    }

    @Override protected void onDraw(Canvas canvas) {
        PomodoroTimer.State state=PomodoroTimer.state(getContext());
        float cx=getWidth()/2f, cy=getHeight()/2f, radius=radius();
        float unit=focusRadius()/112f; // Text and strokes scale with the space inside both rings.
        long remaining=previewMinutes>=0?previewMinutes*TimerDial.MINUTE_MS:state.remaining;
        float sweep=TimerDial.sweepDegrees(remaining);
        int color=state.focus?INFO:SUCCESS;
        int sessions=PomodoroTimer.completedToday(getContext());
        // One arc per session of the day, clockwise from the top, with a gap between them.
        float inside=focusRadius(), part=360f/DAILY_SESSIONS, gap=7;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2.5f*density());
        for(int i=0;i<DAILY_SESSIONS;i++) {
            paint.setColor(i<sessions?INFO:TRACK);
            canvas.drawArc(cx-inside,cy-inside,cx+inside,cy+inside,-90+i*part+gap/2,part-gap,false,paint);
        }
        paint.setStrokeWidth(6*unit); paint.setColor(TRACK);
        canvas.drawCircle(cx,cy,radius,paint);
        paint.setColor(color); paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,-90,sweep,false,paint);
        paint.setStrokeCap(Paint.Cap.BUTT); paint.setStyle(Paint.Style.FILL);
        double handle=Math.toRadians(sweep-90);
        float x=cx+radius*(float)Math.cos(handle), y=cy+radius*(float)Math.sin(handle);
        canvas.drawCircle(x,y,8*unit,paint);
        paint.setColor(WHITE); canvas.drawCircle(x,y,4*unit,paint);
        long seconds=(remaining+999)/1000;
        paint.setTypeface(mono); paint.setTextSize(62*unit); paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.format(Locale.ENGLISH,"%02d:%02d",seconds/60,seconds%60),cx,cy+8*unit,paint);
        paint.setColor(SECONDARY); paint.setTypeface(regular);
        paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,Type.BODY,getResources().getDisplayMetrics()));
        canvas.drawText(sessions+" / "+DAILY_SESSIONS+" focus",cx,cy+50*unit,paint);
    }
}
