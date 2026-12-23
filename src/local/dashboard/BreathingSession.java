package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Locale;

/** The full-screen animated guide for one breathing exercise. */
final class BreathingSession extends View {
    private static final int WHITE=Md.ON_SURFACE, SECONDARY=Md.ON_SURFACE_VARIANT, MUTED=Md.OUTLINE, BORDER=Md.OUTLINE_VARIANT;
    private static final long LEAD_IN=10_000;

    private final BreathingPattern pattern;
    private final int accent;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface regular,semibold;
    private long banked,startedAt;
    private boolean running;
    private int announced=-1;

    static void show(Activity activity,BreathingPattern pattern) {
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout screen=new FrameLayout(activity);
        screen.setBackgroundColor(Md.SURFACE);
        BreathingSession guide=new BreathingSession(activity,pattern);
        screen.addView(guide,new FrameLayout.LayoutParams(-1,-1));
        float density=activity.getResources().getDisplayMetrics().density;
        TextView close=Md.button(activity,Md.SECONDARY_CONTAINER,Md.ON_SECONDARY_CONTAINER);
        close.setText("Close"); close.setTextSize(Type.HEADER);
        close.setTypeface(Md.font(500));
        close.setOnClickListener(v->dialog.dismiss());
        int edge=Math.round(Md.MARGIN*density);
        FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(Math.round(76*density),Math.round(40*density),Gravity.TOP|Gravity.RIGHT);
        corner.setMargins(0,edge,edge,0);
        screen.addView(close,corner);
        dialog.setContentView(screen,new ViewGroup.LayoutParams(-1,-1));
        dialog.show();
        screen.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        dialog.setOnDismissListener(closed->activity.getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY));
        guide.resume();
    }

    private BreathingSession(Activity activity,BreathingPattern pattern) {
        super(activity);
        this.pattern=pattern;
        accent=pattern==BreathingPattern.FOCUS?Md.PRIMARY:pattern==BreathingPattern.CALM?Md.SUCCESS:Md.PRIMARY;
        regular=face(400); semibold=face(600);
        setContentDescription(pattern.title+" breathing. "+String.join(" ",pattern.steps())+" Starts in ten seconds; tap to start now, then tap to pause or resume.");
        setOnClickListener(v->{
            if(running && elapsed()<LEAD_IN) { banked=LEAD_IN; startedAt=SystemClock.elapsedRealtime(); invalidate(); }
            else if(running) pause();
            else {
                if(elapsed()>=pattern.sessionMillis()+LEAD_IN) { banked=0; announced=-1; }
                resume();
            }
        });
    }

    private Typeface face(int weight) {
        return Md.font(weight);
    }
    private float dp(float value) { return value*getResources().getDisplayMetrics().density; }
    private long elapsed() { return banked+(running?SystemClock.elapsedRealtime()-startedAt:0); }

    private void resume() {
        startedAt=SystemClock.elapsedRealtime(); running=true;
        setKeepScreenOn(true); invalidate();
    }
    private void pause() {
        if(!running) return;
        banked=elapsed(); running=false;
        setKeepScreenOn(false); invalidate();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(!focused) pause();
    }

    private void text(Canvas canvas,String value,float x,float y,float size,int color,Typeface font) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(color); paint.setTypeface(font); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,size,getResources().getDisplayMetrics()));
        canvas.drawText(value,x,y,paint);
    }

    private void circle(Canvas canvas,float x,float y,float radius,int color,int alpha,boolean filled) {
        paint.setStyle(filled?Paint.Style.FILL:Paint.Style.STROKE); paint.setStrokeWidth(dp(2));
        paint.setColor(color); paint.setAlpha(alpha);
        canvas.drawCircle(x,y,radius,paint);
        paint.setAlpha(255);
    }

    @Override protected void onDraw(Canvas canvas) {
        float x=getWidth()/2f,y=getHeight()/2f-dp(6);
        float largest=Math.min(getWidth(),getHeight())*.31f,smallest=largest*.45f;
        long time=elapsed()-LEAD_IN,length=pattern.sessionMillis();
        boolean done=time>=length;
        if(done && running) { banked=length+LEAD_IN; running=false; setKeepScreenOn(false); }
        BreathingPattern.Moment now=pattern.at(done?0:time);
        float level=done?0:now.level;
        float radius=smallest+(largest-smallest)*level;

        if(time<0) { instructions(canvas,x,time); return; }
        circle(canvas,x,y,largest,BORDER,255,false);
        circle(canvas,x,y,smallest,BORDER,255,false);
        // Soft rings trail the breath so that the direction of travel can be seen.
        for(int ring=3;ring>0;ring--) circle(canvas,x,y,radius+dp(7)*ring*level,accent,22,true);
        circle(canvas,x,y,radius,accent,70,true);
        circle(canvas,x,y,radius,accent,255,false);
        if(pattern==BreathingPattern.FOCUS) box(canvas,x,y,largest+dp(20),done?null:now);

        String label=done?"Well done":pattern.phases[now.phase].label;
        String count=done?"":String.valueOf(now.secondsLeft);
        text(canvas,label,x,y-dp(2),Type.TITLE,WHITE,semibold);
        text(canvas,count,x,y+dp(28),Type.HEADLINE,WHITE,regular);

        float left=dp(110);
        text(canvas,pattern.title,left,dp(34),Type.HEADLINE,WHITE,semibold);
        long remaining=Math.max(0,length-Math.max(0,time));
        String status=done?"Tap to go again":String.format(Locale.ENGLISH,"%d:%02d left · tap to %s",
            (remaining+999)/60000,(remaining+999)/1000%60,running?"pause":"resume");
        text(canvas,status,x,getHeight()-dp(30),Type.BODY,SECONDARY,regular);
        text(canvas,"Breathe gently. Stop if you feel dizzy, and never practise while driving.",x,getHeight()-dp(10),Type.CAPTION,MUTED,regular);

        if(running) {
            int key=(int)(time/pattern.cycleMillis())*pattern.phases.length+now.phase;
            if(key!=announced) {
                announced=key;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                announceForAccessibility(label);
            }
            postInvalidateOnAnimation();
        }
    }

    /** Shown during the lead-in: what to do, and how long until it starts. */
    private void instructions(Canvas canvas,float x,long time) {
        float y=getHeight()*.22f;
        text(canvas,pattern.title+" · "+pattern.minutes+" min",x,y,Type.HEADLINE,accent,semibold);
        String[] steps=pattern.steps();
        for(int i=0;i<steps.length;i++) text(canvas,steps[i],x,y+dp(48)+i*dp(36),Type.TITLE,WHITE,regular);
        text(canvas,running?"Starting in "+(-time+999)/1000+" · tap to start now":"Paused · tap to continue",
            x,y+dp(176),Type.BODY,SECONDARY,semibold);
        text(canvas,"Breathe gently. Stop if you feel dizzy, and never practise while driving.",x,getHeight()-dp(10),Type.CAPTION,MUTED,regular);
        if(running) postInvalidateOnAnimation();
    }

    /** Box breathing: a dot walks one side of the square for each four-second phase. */
    private void box(Canvas canvas,float x,float y,float half,BreathingPattern.Moment now) {
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2)); paint.setColor(BORDER);
        canvas.drawRect(x-half,y-half,x+half,y+half,paint);
        if(now==null) return;
        // Up the left side to breathe in, across the top to hold, down to breathe out, back along the bottom.
        float along=now.progress*half*2,dotX,dotY;
        if(now.phase==0) { dotX=x-half; dotY=y+half-along; }
        else if(now.phase==1) { dotX=x-half+along; dotY=y-half; }
        else if(now.phase==2) { dotX=x+half; dotY=y-half+along; }
        else { dotX=x+half-along; dotY=y+half; }
        circle(canvas,dotX,dotY,dp(8),accent,255,true);
    }
}
