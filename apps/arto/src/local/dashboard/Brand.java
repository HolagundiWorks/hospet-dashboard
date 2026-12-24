package local.dashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

/** The ARTO logo, drawn to the measurements of ARLU's: four letters and the corner mark. The app icon has the same A and corner. */
final class Brand {
    static final String CORNER="M441.6 0H501.6V52.5H489.2V12.5H441.6Z";
    static final String LETTERS="M0 127L47.6 38H51L98.8 127H82L49.3 66L16.2 127Z"
        +"M129.6 40.5H185.9A28.2 28.2 0 0 1 187.6 96.8L216 127H196.4L168.6 96.9H143.4V127H129.6V82.5H185.9A14 14 0 0 0 185.9 54.5H129.6Z"
        +"M240 40.5H324V54.5H289V127H275V54.5H240Z"
        +"M395.25 40.5H412.75A43.25 43.25 0 0 1 412.75 127H395.25A43.25 43.25 0 0 1 395.25 40.5ZM395.25 54.5A29.25 29.25 0 0 0 395.25 113H412.75A29.25 29.25 0 0 0 412.75 54.5Z";
    private static final Logo LOGO=new Logo(501.6f,PathParser.createPathFromPathData(CORNER),PathParser.createPathFromPathData(LETTERS));

    private Brand() { }

    static float width(float height) { return LOGO.width(height); }
    static void draw(Canvas canvas,float x,float baseline,float height,int letters) { LOGO.draw(canvas,x,baseline,height,letters,Md.TERTIARY); }
    static void title(TextView title) { LOGO.title(title,Md.TERTIARY); }
    static Drawable logo(Context context,float dp) { return LOGO.drawable(dp*context.getResources().getDisplayMetrics().density,Md.TERTIARY); }
}
