package local.dashboard;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PointF;
import android.graphics.Typeface;

import local.dashboard.BuildingWindFlow.Box;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** An isometric massing study with a solar trajectory and direction-dependent shadows. */
final class SunPathDiagram {
    private static final int GROUND=Tokens.GRAY_10, OUTLINE=Tokens.GRAY_50, GRID=Tokens.GRAY_30;
    private static final int ROOF=Tokens.WHITE, EAST_WALL=Tokens.GRAY_30, NORTH_WALL=Tokens.GRAY_20;
    private static final int SUN=Tokens.YELLOW_30;
    private static final float ORIGIN_X=318, ORIGIN_Y=609, SUN_RADIUS=6, GROUND_RADIUS=4.8f;
    private static final double SIN=.5, COS=Math.sqrt(3)/2;
    private static final Box[] BUILDINGS=BuildingWindFlow.MODEL;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dotted=new DashPathEffect(new float[]{3,5},0);
    private final Path trajectory=new Path();
    private final Path ground=groundCircle();
    private final List<WindTrace> windTraces=new ArrayList<>();
    private final Path windSegment=new Path(),windHead=new Path(),wakePath=new Path();
    private final float[] windPosition=new float[2],windTangent=new float[2];
    private double windBearing=Double.NaN;
    private BuildingWindFlow.Wake wake;
    private long lastWindFrame;
    private double windTime;
    private LocalDate date;
    private int sunrise, sunset;
    private boolean night;
    private PointF[] pathPoints=new PointF[0];
    private SkyProjection.Horizontal[] sunDirections=new SkyProjection.Horizontal[0];

    SunPathDiagram(Typeface font) { paint.setTypeface(font); }

    void prepare(LocalDate day,int rise,int set) {
        if(day.equals(date) && sunrise==rise && sunset==set) return;
        date=day; sunrise=rise; sunset=set;
        int length=Math.max(0,set-rise+1);
        pathPoints=new PointF[length]; sunDirections=new SkyProjection.Horizontal[length];
        trajectory.reset();
        ZonedDateTime midnight=day.atStartOfDay(ZoneId.of("Asia/Kolkata"));
        for(int i=0;i<length;i++) {
            SkyProjection.Horizontal sun=new SkyProjection.SkyTime(midnight.plusMinutes(rise+i).toInstant()).sun();
            sunDirections[i]=sun;
            PointF point=project(SUN_RADIUS*sun.east,SUN_RADIUS*sun.north,SUN_RADIUS*Math.max(0,sun.up));
            pathPoints[i]=point;
            if(i==0) trajectory.moveTo(point.x,point.y); else trajectory.lineTo(point.x,point.y);
        }
    }

    int nearestMinute(float x,float y) {
        int nearest=-1; float distance=Float.MAX_VALUE;
        for(int i=0;i<pathPoints.length;i++) {
            PointF point=pathPoints[i]; float dx=point.x-x,dy=point.y-y;
            float squared=dx*dx+dy*dy;
            if(squared<distance) { nearest=sunrise+i; distance=squared; }
        }
        return nearest;
    }

    String readout(int minute) {
        int index=minute-sunrise;
        if(index<0 || index>=sunDirections.length) return "";
        SkyProjection.Horizontal sun=sunDirections[index];
        double azimuth=(Math.toDegrees(Math.atan2(sun.east,sun.north))+360)%360;
        return String.format(java.util.Locale.ENGLISH,"Az %d° · El %d°",Math.round(azimuth)%360,Math.round(sun.altitude()));
    }

    /** The parts that hold still: trajectory, ground, shadows and building. Draw this first, then drawMoving. */
    void drawScene(Canvas canvas,int minute) {
        int index=minute-sunrise;
        boolean daylight=index>=0 && index<sunDirections.length && minute<sunset;
        night=!daylight;
        SkyProjection.Horizontal sun=daylight?sunDirections[index]:null;
        canvas.save(); canvas.clipRect(22,438,615,682);

        paint.setStyle(Paint.Style.STROKE); paint.setColor(night?Tokens.GRAY_70:Tokens.YELLOW_50); paint.setStrokeWidth(1.8f);
        paint.setPathEffect(dotted); canvas.drawPath(trajectory,paint); paint.setPathEffect(null);
        surface(canvas,ground,night?Tokens.COOL_90:GROUND,night?Tokens.COOL_60:OUTLINE);
        canvas.save(); canvas.clipPath(ground);
        line(canvas,-GROUND_RADIUS,0,0,GROUND_RADIUS,0,0,night?Tokens.COOL_80:GRID,0.9f);
        line(canvas,0,-GROUND_RADIUS,0,0,GROUND_RADIUS,0,night?Tokens.COOL_80:GRID,0.9f);
        if(sun!=null && sun.up>0.015) for(Box box:BUILDINGS) shadow(canvas,box,sun);
        canvas.restore();

        block(canvas,BUILDINGS[0]);
        block(canvas,BUILDINGS[1]);
        roofDetail(canvas);
        block(canvas,BUILDINGS[2]);
        windows(canvas);
        block(canvas,BUILDINGS[3]);
        for(double e=.8;e<2.2;e+=.27) line(canvas,e,-.95,2.56,e,.25,2.56,night?Tokens.COOL_60:Tokens.GRAY_30,0.8f);
        canvas.restore();
    }

    /** The airflow, and the compass letters and sun that sit above it. */
    void drawMoving(Canvas canvas,int minute,double windFromDegrees,double windSpeed,double temperature,long elapsedMillis) {
        int index=minute-sunrise;
        boolean daylight=index>=0 && index<sunDirections.length && minute<sunset;
        night=!daylight;
        canvas.save(); canvas.clipRect(22,438,615,682);
        if(Double.isFinite(windFromDegrees) && Double.isFinite(windSpeed) && windSpeed>0) {
            // Composite the entire airflow layer at 50% opacity, including intersections and heads.
            canvas.saveLayerAlpha(22,438,615,682,128);
            windArrows(canvas,windFromDegrees,windSpeed,temperature,elapsedMillis);
            canvas.restore();
        } else lastWindFrame=0;
        cardinal(canvas,"N",0,1);
        cardinal(canvas,"E",1,0);
        cardinal(canvas,"S",0,-1);
        cardinal(canvas,"W",-1,0);

        if(daylight) {
            PointF position=pathPoints[index];
            paint.setStyle(Paint.Style.FILL); paint.setColor(Tokens.faint(Tokens.YELLOW_30,0x44)); canvas.drawCircle(position.x,position.y,17,paint);
            paint.setColor(SUN); canvas.drawCircle(position.x,position.y,12,paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.2f); paint.setColor(Tokens.YELLOW_20);
            canvas.drawCircle(position.x,position.y,12,paint); paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
    }

    private void prepareWindPaths(double fromDegrees) {
        if(windBearing==fromDegrees) return;
        windBearing=fromDegrees;
        BuildingWindFlow flow=new BuildingWindFlow(BUILDINGS,fromDegrees);
        wake=new BuildingWindFlow.Wake(BUILDINGS,fromDegrees);
        windTraces.clear();
        // Two streamlines enter near ground level and two enter just below the tallest roof.
        for(double[] seed:new double[][]{{-3.1,.35},{3.1,.35},{-.7,1.85},{.7,1.85}}) {
            List<BuildingWindFlow.Sample> samples=flow.trace(seed[0],seed[1]);
            if(samples.size()>3) windTraces.add(new WindTrace(samples));
        }
    }

    private static final class WindTrace {
        final Path visiblePath=new Path();
        final PathMeasure measure;
        final double[] times;
        final float[] distances;
        final List<float[]> visibleSpans=new ArrayList<>();

        WindTrace(List<BuildingWindFlow.Sample> samples) {
            times=new double[samples.size()];
            distances=new float[samples.size()];
            Path path=new Path();
            PointF previous=null;
            float start=-1;
            for(int i=0;i<samples.size();i++) {
                BuildingWindFlow.Sample sample=samples.get(i);
                PointF screen=project(sample.east,sample.north,sample.up);
                times[i]=sample.time;
                if(previous==null) path.moveTo(screen.x,screen.y);
                else {
                    path.lineTo(screen.x,screen.y);
                    distances[i]=distances[i-1]+(float)Math.hypot(screen.x-previous.x,screen.y-previous.y);
                }
                boolean visible=!BuildingWindFlow.occluded(sample,BUILDINGS,SIN,COS,13.0/24);
                if(visible && start<0) start=distances[i];
                if(!visible && start>=0) {
                    if(distances[i-1]>start) visibleSpans.add(new float[]{start,distances[i-1]});
                    start=-1;
                }
                previous=screen;
            }
            float end=distances[distances.length-1];
            if(start>=0 && end>start) visibleSpans.add(new float[]{start,end});
            measure=new PathMeasure(path,false);
            for(float[] span:visibleSpans) measure.getSegment(span[0],span[1],visiblePath,true);
        }

        float distanceAt(double time) {
            int right=java.util.Arrays.binarySearch(times,time);
            if(right>=0) return distances[right];
            right=-right-1;
            if(right>=times.length) return distances[distances.length-1];
            if(right==0) return 0;
            int left=right-1;
            double amount=(time-times[left])/(times[right]-times[left]);
            return distances[left]+(float)((distances[right]-distances[left])*amount);
        }
    }

    private void windArrows(Canvas canvas,double fromDegrees,double speed,double temperature,long elapsedMillis) {
        prepareWindPaths(fromDegrees);
        int color=!Double.isFinite(temperature)?(night?Tokens.GRAY_10:Tokens.GRAY_100)
            :temperature>=25?(night?Tokens.RED_40:Tokens.RED_60):(night?Tokens.BLUE_40:Tokens.BLUE_60);
        double spacing=2.35,velocity=.3+Math.min(speed,60)*.105;
        if(lastWindFrame>0) windTime+=Math.min(250,Math.max(0,elapsedMillis-lastWindFrame))*.001*velocity;
        lastWindFrame=elapsedMillis;
        for(int stream=0;stream<windTraces.size();stream++) {
            WindTrace trace=windTraces.get(stream);
            paint.setColor(Tokens.faint(color,0x40));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(trace.visiblePath,paint);
            double phase=(windTime+stream*.71)%spacing;
            for(double time=phase;time<trace.times[trace.times.length-1];time+=spacing) {
                float distance=trace.distanceAt(time);
                for(float[] span:trace.visibleSpans) {
                    if(distance<span[0]+15 || distance>span[1]) continue;
                    if(!trace.measure.getPosTan(distance,windPosition,windTangent)) continue;
                    windSegment.reset();
                    trace.measure.getSegment(Math.max(span[0],distance-42),distance,windSegment,true);
                    paint.setColor(color); paint.setStrokeWidth(3.8f); paint.setStyle(Paint.Style.STROKE);
                    canvas.drawPath(windSegment,paint);
                    float x=windPosition[0],y=windPosition[1],dx=windTangent[0],dy=windTangent[1];
                    windHead.reset(); windHead.moveTo(x,y);
                    windHead.lineTo(x-dx*15-dy*7,y-dy*15+dx*7);
                    windHead.lineTo(x-dx*15+dy*7,y-dy*15-dx*7);
                    windHead.close();
                    paint.setStyle(Paint.Style.FILL); canvas.drawPath(windHead,paint);
                    break;
                }
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
        drawWake(canvas,color);
    }

    private void drawWake(Canvas canvas,int color) {
        if(wake==null) return;
        for(BuildingWindFlow.Wake.Vortex vortex:wake.vortices(windTime)) {
            wakePath.reset();
            PointF previous=null,lastVisible=null,previousVisible=null;
            for(BuildingWindFlow.Sample sample:vortex.points) {
                if(sample==null || BuildingWindFlow.occluded(sample,BUILDINGS,SIN,COS,13.0/24)) {
                    previous=null; previousVisible=null; lastVisible=null;
                    continue;
                }
                PointF point=project(sample.east,sample.north,sample.up);
                if(previous==null) wakePath.moveTo(point.x,point.y);
                else wakePath.lineTo(point.x,point.y);
                previousVisible=lastVisible; lastVisible=point; previous=point;
            }
            int opacity=(int)Math.round(255*vortex.strength);
            if(opacity<8) continue;
            paint.setColor(Tokens.faint(color,opacity));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3.8f);
            paint.setStrokeCap(Paint.Cap.ROUND); canvas.drawPath(wakePath,paint);
            if(previousVisible==null || lastVisible==null) continue;
            float dx=lastVisible.x-previousVisible.x,dy=lastVisible.y-previousVisible.y;
            float length=(float)Math.hypot(dx,dy);
            if(length<.01f) continue;
            dx/=length; dy/=length;
            float x=lastVisible.x,y=lastVisible.y;
            windHead.reset(); windHead.moveTo(x,y);
            windHead.lineTo(x-dx*13-dy*6.5f,y-dy*13+dx*6.5f);
            windHead.lineTo(x-dx*13+dy*6.5f,y-dy*13-dx*6.5f);
            windHead.close();
            paint.setStyle(Paint.Style.FILL); canvas.drawPath(windHead,paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
    }

    private static PointF project(double east,double north,double height) {
        return new PointF(ORIGIN_X+(float)(37*(-COS*east+SIN*north)),
            ORIGIN_Y+(float)(13*(SIN*east+COS*north)-24*height));
    }

    private static Path groundCircle() {
        Path path=new Path();
        path.addOval(ORIGIN_X-37*GROUND_RADIUS,ORIGIN_Y-13*GROUND_RADIUS,
            ORIGIN_X+37*GROUND_RADIUS,ORIGIN_Y+13*GROUND_RADIUS,Path.Direction.CW);
        return path;
    }

    private void cardinal(Canvas canvas,String label,double east,double north) {
        PointF edge=project(east*GROUND_RADIUS,north*GROUND_RADIUS,0);
        float dx=edge.x-ORIGIN_X,dy=edge.y-ORIGIN_Y;
        float length=(float)Math.hypot(dx,dy);
        float x=edge.x+13*dx/length,y=edge.y+13*dy/length;
        paint.setColor(Md.ON_SURFACE_VARIANT); paint.setTextSize(Type.BODY); paint.setTypeface(Md.font(500)); paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER); canvas.drawText(label,x,y+5,paint); paint.setTextAlign(Paint.Align.LEFT);
    }

    private static Path face(double... coordinates) {
        Path path=new Path();
        for(int i=0;i<coordinates.length;i+=3) {
            PointF point=project(coordinates[i],coordinates[i+1],coordinates[i+2]);
            if(i==0) path.moveTo(point.x,point.y); else path.lineTo(point.x,point.y);
        }
        path.close(); return path;
    }

    private void surface(Canvas canvas,Path path,int fill,int edge) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(fill); canvas.drawPath(path,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setColor(edge); paint.setStrokeWidth(1.1f); canvas.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void line(Canvas canvas,double e0,double n0,double z0,double e1,double n1,double z1,int color,float width) {
        PointF a=project(e0,n0,z0),b=project(e1,n1,z1);
        paint.setColor(color); paint.setStrokeWidth(width); paint.setStyle(Paint.Style.STROKE);
        canvas.drawLine(a.x,a.y,b.x,b.y,paint); paint.setStyle(Paint.Style.FILL);
    }

    private void block(Canvas canvas,Box box) {
        int outline=night?Tokens.COOL_60:OUTLINE;
        surface(canvas,face(box.e1,box.n0,box.bottom,box.e1,box.n1,box.bottom,
            box.e1,box.n1,box.top,box.e1,box.n0,box.top),night?Tokens.COOL_90:EAST_WALL,outline);
        surface(canvas,face(box.e0,box.n1,box.bottom,box.e1,box.n1,box.bottom,
            box.e1,box.n1,box.top,box.e0,box.n1,box.top),night?Tokens.COOL_80:NORTH_WALL,outline);
        surface(canvas,face(box.e0,box.n0,box.top,box.e1,box.n0,box.top,
            box.e1,box.n1,box.top,box.e0,box.n1,box.top),night?Tokens.COOL_70:ROOF,outline);
    }

    private void shadow(Canvas canvas,Box box,SkyProjection.Horizontal sun) {
        double de=-sun.east*box.top/sun.up,dn=-sun.north*box.top/sun.up;
        double[][] corners={{box.e0,box.n0},{box.e1,box.n0},{box.e1,box.n1},{box.e0,box.n1}};
        paint.setColor(Tokens.GRAY_40); paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<4;i++) {
            double[] a=corners[i],b=corners[(i+1)%4];
            canvas.drawPath(face(a[0],a[1],0,b[0],b[1],0,b[0]+de,b[1]+dn,0,a[0]+de,a[1]+dn,0),paint);
        }
        canvas.drawPath(face(box.e0+de,box.n0+dn,0,box.e1+de,box.n0+dn,0,
            box.e1+de,box.n1+dn,0,box.e0+de,box.n1+dn,0),paint);
    }

    private void roofDetail(Canvas canvas) {
        int grid=night?Tokens.COOL_60:Tokens.GRAY_30;
        surface(canvas,face(-2.55,-1.2,1.81,.28,-1.2,1.81,.28,.94,1.81,-2.55,.94,1.81),night?Tokens.COOL_80:Tokens.GRAY_20,night?Tokens.COOL_60:Tokens.GRAY_40);
        for(double e=-2.25;e<.25;e+=.35) line(canvas,e,-1.2,1.82,e,.94,1.82,grid,0.7f);
        for(double n=-.8;n<.94;n+=.38) line(canvas,-2.55,n,1.82,.28,n,1.82,grid,0.7f);
    }

    private void windows(Canvas canvas) {
        for(double e=-2.45;e<-.95;e+=.52) {
            window(canvas,face(e,1.353,.43,e+.32,1.353,.43,e+.32,1.353,1.22,e,1.353,1.22));
        }
        for(double n=-1.12;n<.95;n+=.61) {
            window(canvas,face(2.653,n,.43,2.653,n+.37,.43,2.653,n+.37,1.25,2.653,n,1.25));
        }
        for(double e=-.65;e<2.2;e+=.64) {
            window(canvas,face(e,2.303,.3,e+.38,2.303,.3,e+.38,2.303,.78,e,2.303,.78));
        }
    }

    private void window(Canvas canvas,Path pane) {
        if(night) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(10); paint.setColor(Tokens.faint(Tokens.YELLOW_30,0x20)); canvas.drawPath(pane,paint);
            paint.setStrokeWidth(6); paint.setColor(Tokens.faint(Tokens.YELLOW_30,0x36)); canvas.drawPath(pane,paint);
            paint.setStrokeWidth(3); paint.setColor(Tokens.faint(Tokens.YELLOW_20,0x66)); canvas.drawPath(pane,paint);
            paint.setStrokeJoin(Paint.Join.MITER);
        }
        surface(canvas,pane,night?Tokens.YELLOW_20:Tokens.GRAY_40,night?Tokens.YELLOW_10:Tokens.GRAY_50);
    }
}
