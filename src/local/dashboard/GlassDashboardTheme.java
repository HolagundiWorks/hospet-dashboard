package local.dashboard;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;

import java.time.Instant;

/** The night-sky theme uses frosted, translucent Carbon surfaces over the live sky. */
final class GlassDashboardTheme {
    private static final int WIDTH=1440, HEIGHT=680;
    private static final float RADIUS=8f;
    private static final RectF[] CARDS={
        new RectF(16,8,912,72), new RectF(934,8,1424,152),
        new RectF(16,82,330,345), new RectF(346,82,624,222),
        new RectF(632,82,912,222), new RectF(346,232,912,345),
        new RectF(16,362,612,667), new RectF(628,362,912,667),
        new RectF(934,162,1424,667)
    };
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cardMask=new Path();
    private final Shader nightGradient=new LinearGradient(0,0,WIDTH,HEIGHT,
        new int[]{0xff000000,0xff161616,0xff000000},new float[]{0,.55f,1},Shader.TileMode.CLAMP);
    private final Shader silverHaze=new RadialGradient(1140,95,760,
        new int[]{0x22525252,0x00525252},null,Shader.TileMode.CLAMP);
    private final Shader[] cardTints=new Shader[CARDS.length];
    private final Shader[] cardSheens=new Shader[CARDS.length];
    private RenderNode skyLayer, frostedLayer;
    private long cachedMinute=Long.MIN_VALUE;
    private boolean cachedConstellations;

    GlassDashboardTheme() {
        for(int i=0;i<CARDS.length;i++) {
            RectF card=CARDS[i];
            cardMask.addRoundRect(card,RADIUS,RADIUS,Path.Direction.CW);
            cardTints[i]=new LinearGradient(card.left,card.top,card.right,card.bottom,
                new int[]{0x50393939,0x60161616},null,Shader.TileMode.CLAMP);
            cardSheens[i]=new LinearGradient(card.left,card.top,card.left,card.bottom,
                new int[]{0x20ffffff,0x04ffffff,0x00ffffff},new float[]{0,.36f,1},Shader.TileMode.CLAMP);
        }
    }

    void invalidateSky() {
        cachedMinute=Long.MIN_VALUE;
    }

    void draw(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        if(Build.VERSION.SDK_INT>=31 && canvas.isHardwareAccelerated()) {
            drawFrostedSky(canvas,sky,now,constellations);
        } else {
            drawSky(canvas,sky,now,constellations);
        }
        for(int i=0;i<CARDS.length;i++) {
            RectF card=CARDS[i];
            drawCardSurface(canvas,card,i);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawCardSurface(Canvas canvas,RectF card,int index) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xffffffff);
        paint.setShader(cardTints[index]); canvas.drawRoundRect(card,RADIUS,RADIUS,paint);
        paint.setShader(cardSheens[index]); canvas.drawRoundRect(card,RADIUS,RADIUS,paint);
        paint.setShader(null);
    }

    private void drawSky(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xffffffff);
        paint.setShader(nightGradient); canvas.drawRect(0,0,WIDTH,HEIGHT,paint);
        paint.setShader(silverHaze); canvas.drawRect(0,0,WIDTH,HEIGHT,paint);
        paint.setShader(null);
        if(constellations) sky.draw(canvas,now,WIDTH,HEIGHT,true);
    }

    private void drawFrostedSky(Canvas canvas,ConstellationSky sky,Instant now,boolean constellations) {
        long minute=now.getEpochSecond()/60;
        if(skyLayer==null) {
            skyLayer=new RenderNode("Night sky");
            skyLayer.setPosition(0,0,WIDTH,HEIGHT);
            frostedLayer=new RenderNode("Frosted night sky");
            frostedLayer.setPosition(0,0,WIDTH,HEIGHT);
            frostedLayer.setRenderEffect(RenderEffect.createBlurEffect(1.6f,1.6f,Shader.TileMode.CLAMP));
        }
        if(cachedMinute!=minute || cachedConstellations!=constellations ||
            !skyLayer.hasDisplayList() || !frostedLayer.hasDisplayList()) {
            Canvas recording=skyLayer.beginRecording(WIDTH,HEIGHT);
            drawSky(recording,sky,now,constellations);
            skyLayer.endRecording();
            frostedLayer.beginRecording(WIDTH,HEIGHT).drawRenderNode(skyLayer);
            frostedLayer.endRecording();
            cachedMinute=minute;
            cachedConstellations=constellations;
        }
        canvas.drawRenderNode(skyLayer);
        canvas.save();
        canvas.clipPath(cardMask);
        canvas.drawRenderNode(frostedLayer);
        canvas.restore();
    }
}
