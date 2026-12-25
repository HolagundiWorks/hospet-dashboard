package local.dashboard;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.os.Build;

import java.time.Instant;

/** The night-sky theme: the parts of Home between hairlines, over the live sky. */
final class GlassDashboardTheme {
    private static final int WIDTH=1440, HEIGHT=746;
    static final float RADIUS=15;  // Md.CORNER
    /** Hairlines in the middle of what lies between the parts, which have no fill or edge of their own. */
    private static final float[] LINES={
        22,101,1425,101, 22,382.5f,920,382.5f, 318.5f,117,318.5f,367, 623,117,623,367, 623,398,623,716, 927.5f,117,927.5f,716
    };
    // The title bar lies over the top, down to 94.
    // Md's grid in this canvas's units: 22 from the edge, 15 between cards, three equal columns beside the Panchanga.
    static final RectF[] CARDS={
        new RectF(22,109,311,375), new RectF(326,109,615,375),
        new RectF(631,109,920,375),
        new RectF(22,390,615,724), new RectF(631,390,920,724),
        new RectF(935,109,1425,724)
    };
    private final int DIM=Tokens.faint(Md.SURFACE,0xc0);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private RenderNode skyLayer;
    private long cachedMinute=Long.MIN_VALUE;
    private boolean cachedConstellations;

    void invalidateSky() {
        cachedMinute=Long.MIN_VALUE;
    }

    void draw(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        if(Build.VERSION.SDK_INT>=31 && canvas.isHardwareAccelerated()) drawCachedSky(canvas,sky,now,constellations);
        else drawSky(canvas,sky,now,constellations);
        // The stars, where they show, are dimmed evenly so that everything reads over them.
        paint.setStyle(Paint.Style.FILL); if(constellations) { paint.setColor(DIM); canvas.drawRect(0,0,WIDTH,HEIGHT,paint); }
        paint.setColor(Md.OUTLINE_VARIANT); paint.setStrokeWidth(1.8f); canvas.drawLines(LINES,paint);
    }

    private void drawSky(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(Md.SURFACE);
        canvas.drawRect(0,0,WIDTH,HEIGHT,paint);
        if(constellations) sky.draw(canvas,now,WIDTH,HEIGHT,true);
    }

    private void drawCachedSky(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        long minute=now.getEpochSecond()/60;
        if(skyLayer==null) {
            skyLayer=new RenderNode("Night sky");
            skyLayer.setPosition(0,0,WIDTH,HEIGHT);
        }
        if(cachedMinute!=minute || cachedConstellations!=constellations ||
            !skyLayer.hasDisplayList()) {
            Canvas recording=skyLayer.beginRecording(WIDTH,HEIGHT);
            drawSky(recording,sky,now,constellations);
            skyLayer.endRecording();
            cachedMinute=minute;
            cachedConstellations=constellations;
        }
        canvas.drawRenderNode(skyLayer);
    }
}
