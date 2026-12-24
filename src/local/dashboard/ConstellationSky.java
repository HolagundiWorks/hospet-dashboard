package local.dashboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Faint constellation stick figures, positioned for the sky over the chosen place. */
final class ConstellationSky {
    private static final int STAR_COLOR = 0xfff4f4f4;
    private static final int SKY_OPACITY = 26; // 10% of the 8-bit alpha range.
    private static final double MIN_UP = Math.sin(Math.toRadians(5));
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<double[]> stars=new ArrayList<>();
    private final List<int[]> segments=new ArrayList<>();
    private float[] x, y;
    private boolean[] visible;
    private long frameMinute=Long.MIN_VALUE;
    private boolean dark;
    private String frameOf="";

    ConstellationSky(Context context) {
        try (InputStream input=context.getAssets().open("constellations.lines.json");
             ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[4096]; int count;
            while((count=input.read(buffer))!=-1) bytes.write(buffer,0,count);
            load(new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8)));
        } catch(Exception e) { Log.w("ConstellationSky","Unable to load constellation lines",e); }
        x=new float[stars.size()]; y=new float[stars.size()]; visible=new boolean[stars.size()];
        paint.setColor(STAR_COLOR); paint.setStrokeWidth(1.2f); paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void load(JSONObject catalog) throws Exception {
        Map<String,Integer> starIndex=new HashMap<>();
        Set<Long> edges=new HashSet<>();
        JSONArray features=catalog.getJSONArray("features");
        for(int i=0;i<features.length();i++) {
            JSONArray lines=features.getJSONObject(i).getJSONObject("geometry").getJSONArray("coordinates");
            for(int j=0;j<lines.length();j++) {
                JSONArray line=lines.getJSONArray(j);
                int previous=-1;
                for(int k=0;k<line.length();k++) {
                    JSONArray coordinate=line.getJSONArray(k);
                    double ra=coordinate.getDouble(0), dec=coordinate.getDouble(1);
                    String key=ra+":"+dec;
                    Integer index=starIndex.get(key);
                    if(index==null) {
                        index=stars.size(); starIndex.put(key,index); stars.add(new double[]{ra,dec});
                    }
                    if(previous>=0 && previous!=index) {
                        long edge=((long)Math.min(previous,index)<<32)|Math.max(previous,index);
                        if(edges.add(edge)) segments.add(new int[]{previous,index});
                    }
                    previous=index;
                }
            }
        }
    }

    private void project(Instant instant, float width, float height) {
        frameMinute=instant.getEpochSecond()/60;
        SkyProjection.SkyTime time=new SkyProjection.SkyTime(instant);
        dark=time.dark();
        if(!dark) return;
        // A conformal, north-up stereographic view. The very low horizon is clipped by the display.
        float radius=Math.min(width*.46f,height*.90f);
        for(int i=0;i<stars.size();i++) {
            double[] star=stars.get(i);
            SkyProjection.Horizontal h=time.star(star[0],star[1]);
            visible[i]=h.up>=MIN_UP;
            if(visible[i]) {
                x[i]=width/2+(float)(radius*h.east/(1+h.up));
                y[i]=height/2-(float)(radius*h.north/(1+h.up));
            }
        }
    }

    boolean draw(Canvas canvas, Instant instant, float width, float height) {
        return draw(canvas,instant,width,height,false);
    }

    boolean draw(Canvas canvas, Instant instant, float width, float height,boolean highlighted) {
        String of=width+"/"+height+"/"+Place.latitude+"/"+Place.longitude;
        if(frameMinute!=instant.getEpochSecond()/60 || !frameOf.equals(of)) { frameOf=of; project(instant,width,height); }
        if(!dark) return false;
        // Apply opacity once to the entire background so intersecting lines and stars stay faint.
        canvas.saveLayerAlpha(0,0,width,height,highlighted?160:SKY_OPACITY);
        canvas.clipRect(0,0,width,height);
        paint.setColor(STAR_COLOR);
        paint.setStrokeWidth(highlighted?1.7f:1.2f);
        for(int[] edge:segments) if(visible[edge[0]] && visible[edge[1]]) {
            canvas.drawLine(x[edge[0]],y[edge[0]],x[edge[1]],y[edge[1]],paint);
        }
        for(int i=0;i<stars.size();i++) if(visible[i]) {
            if(highlighted) {
                paint.setColor(0x40ffffff);
                canvas.drawCircle(x[i],y[i],5.4f,paint);
                paint.setColor(0xffffffff);
            }
            canvas.drawCircle(x[i],y[i],highlighted?2.5f:2.1f,paint);
        }
        canvas.restore();
        return true;
    }
}
