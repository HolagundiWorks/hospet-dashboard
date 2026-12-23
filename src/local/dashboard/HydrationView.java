package local.dashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Today's water: a glass inside a ring with one arc per glass of the goal. Tap to add one. */
final class HydrationView extends View {
    private static final int TRACK=Md.CONTAINER_HIGH, CYAN=Md.PRIMARY;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable glass;
    private int glasses,goal=1;

    HydrationView(Context context) {
        super(context);
        glass=context.getDrawable(getResources().getIdentifier("ic_glass","drawable",context.getPackageName())).mutate();
        glass.setTint(CYAN);
        setClickable(true); setFocusable(true);
    }

    void show(int glasses,int goal) {
        this.glasses=glasses; this.goal=Math.max(1,goal);
        setContentDescription(glasses+" of "+goal+" glasses today. Tap to add one.");
        invalidate();
    }

    @Override public boolean performClick() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        return super.performClick();
    }

    @Override protected void onDraw(Canvas canvas) {
        float density=getResources().getDisplayMetrics().density;
        float x=getWidth()/2f,y=getHeight()/2f,radius=Math.min(x,y)-6*density;
        // Arcs run clockwise from the top with a gap between them, as on the daily focus dial.
        float part=360f/goal,gap=Math.min(7,part*.3f);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2.5f*density);
        for(int i=0;i<goal;i++) {
            paint.setColor(i<glasses?CYAN:TRACK);
            canvas.drawArc(x-radius,y-radius,x+radius,y+radius,-90+i*part+gap/2,part-gap,false,paint);
        }
        int half=Math.round(radius*.5f);
        glass.setBounds(Math.round(x)-half,Math.round(y)-half,Math.round(x)+half,Math.round(y)+half);
        glass.draw(canvas);
    }
}
