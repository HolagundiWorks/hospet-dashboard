package local.dashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

/**
 * The ARLU logo: four letters and the corner mark. Drawn as shapes, so it is as sharp in a printed PDF as on screen.
 * The app icon in res/drawable/ic_launcher_foreground.xml has the same A and corner.
 */
final class Brand {
    /** The logo's own units: its size, and the height of the letters below the corner mark. */
    private static final float WIDTH=473, HEIGHT=127, LETTERS=86.5f;
    private static final Path WORD=word(), CORNER=corner();

    private Brand() { }

    static float width(float height) { return height*WIDTH/HEIGHT; }

    /** The logo's height when its letters are as tall as the capitals of text this size. */
    static float beside(float textSize) { return textSize*.74f*HEIGHT/LETTERS; }

    /** Draws the logo with its left end at `x` and its letters standing on `baseline`. */
    static void draw(Canvas canvas,float x,float baseline,float height,int letters) {
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.save();
        canvas.translate(x,baseline-height); canvas.scale(height/HEIGHT,height/HEIGHT);
        paint.setColor(letters); canvas.drawPath(WORD,paint);
        paint.setColor(Md.WARNING); canvas.drawPath(CORNER,paint);
        canvas.restore();
    }

    /** Puts the logo and a thin divider in front of a screen's title. */
    static void title(TextView title) {
        float density=title.getResources().getDisplayMetrics().density, tall=beside(title.getTextSize());
        int gap=Math.round(12*density);
        title.setCompoundDrawablesWithIntrinsicBounds(new Mark(tall,gap,density),null,null,null);
        title.setCompoundDrawablePadding(gap);
    }

    /** The logo by itself, `dp` tall. */
    static Drawable logo(Context context,float dp) { return new Mark(dp*context.getResources().getDisplayMetrics().density,0,0); }

    private static Path word() {
        Path path=new Path(); path.setFillType(Path.FillType.EVEN_ODD);
        // A
        path.moveTo(0,127); path.lineTo(47.6f,38); path.lineTo(51,38); path.lineTo(98.8f,127); path.lineTo(82,127);
        path.lineTo(49.3f,66); path.lineTo(16.2f,127); path.close();
        // R
        path.moveTo(129.6f,40.5f); path.lineTo(185.9f,40.5f); path.arcTo(157.7f,40.5f,214.1f,96.9f,-90,176.5f,false);
        path.lineTo(216,127); path.lineTo(196.4f,127); path.lineTo(168.6f,96.9f); path.lineTo(143.4f,96.9f);
        path.lineTo(143.4f,127); path.lineTo(129.6f,127); path.lineTo(129.6f,82.5f); path.lineTo(185.9f,82.5f);
        path.arcTo(171.9f,54.5f,199.9f,82.5f,90,-180,false); path.lineTo(129.6f,54.5f); path.close();
        // L
        path.moveTo(249.6f,40.5f); path.lineTo(264.1f,40.5f); path.lineTo(264.1f,113); path.lineTo(320.1f,113);
        path.lineTo(320.1f,127); path.lineTo(249.6f,127); path.close();
        // U
        path.moveTo(340.6f,40.5f); path.lineTo(354.4f,40.5f); path.lineTo(354.4f,83.6f); path.arcTo(354.4f,54,413.6f,113.2f,180,-180,false);
        path.lineTo(413.6f,40.5f); path.lineTo(427.4f,40.5f); path.lineTo(427.4f,83.6f); path.arcTo(340.6f,40.2f,427.4f,127,0,180,false);
        path.close();
        return path;
    }

    private static Path corner() {
        Path path=new Path();
        path.moveTo(413,0); path.lineTo(473,0); path.lineTo(473,52.5f); path.lineTo(460.6f,52.5f);
        path.lineTo(460.6f,12.5f); path.lineTo(413,12.5f); path.close();
        return path;
    }

    /** The logo as a drawable; with a gap, a divider follows it and the letters are centred rather than the whole. */
    private static final class Mark extends Drawable {
        private final float tall,line; private final int gap;
        Mark(float tall,int gap,float line) { this.tall=tall; this.gap=gap; this.line=line; }
        /** Room below the letters equal to the corner mark's above them, so centring this centres the letters. */
        private float below() { return gap==0?0:tall*(HEIGHT-LETTERS)/HEIGHT; }
        @Override public int getIntrinsicWidth() { return (int)Math.ceil(width(tall)+gap+line); }
        @Override public int getIntrinsicHeight() { return (int)Math.ceil(tall+below()); }
        @Override public void draw(Canvas canvas) {
            float left=getBounds().left, baseline=getBounds().top+tall;
            Brand.draw(canvas,left,baseline,tall,Md.ON_SURFACE);
            if(gap==0) return;
            Paint paint=new Paint(); paint.setColor(Md.OUTLINE_VARIANT);
            float x=left+width(tall)+gap, middle=baseline-tall*LETTERS/HEIGHT/2, half=tall*.6f;
            canvas.drawRect(x,middle-half,x+line,middle+half,paint);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
