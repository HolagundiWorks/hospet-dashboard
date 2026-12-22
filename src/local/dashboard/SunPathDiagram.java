package local.dashboard;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PointF;
import android.graphics.Typeface;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** An isometric massing study with a solar trajectory and direction-dependent shadows. */
final class SunPathDiagram {
    private static final int GROUND=0xfff4f4f4, OUTLINE=0xff8d8d8d, GRID=0xffc6c6c6;
    private static final int ROOF=0xffffffff, EAST_WALL=0xffc6c6c6, NORTH_WALL=0xffe0e0e0;
    private static final int SUN=0xfff1c21b;
    private static final float ORIGIN_X=318, ORIGIN_Y=565, SUN_RADIUS=6, GROUND_RADIUS=4.8f;
    private static final double SIN=.5, COS=Math.sqrt(3)/2;
    private static final Box[] BUILDINGS={
        new Box(-3.5,-1.05,-2.3,-1.45,0,1.1),
        new Box(-2.8,2.65,-1.45,1.35,0,1.8),
        new Box(-.95,2.65,1.35,2.3,0,1.1),
        new Box(.65,2.25,-1.05,.35,1.8,2.55)
    };
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dotted=new DashPathEffect(new float[]{3,5},0);
    private final Path trajectory=new Path();
    private final Path ground=groundCircle();
    private final Path[] windPaths={new Path(),new Path(),new Path()};
    private final PathMeasure[] windMeasures={new PathMeasure(),new PathMeasure(),new PathMeasure()};
    private final Path windSegment=new Path(),windHead=new Path();
    private final float[] windPosition=new float[2],windTangent=new float[2];
    private double windBearing=Double.NaN;
    private LocalDate date;
    private int sunrise, sunset;
    private boolean night;
    private PointF[] pathPoints=new PointF[0];
    private SkyProjection.Horizontal[] sunDirections=new SkyProjection.Horizontal[0];

    SunPathDiagram(Typeface font) { paint.setTypeface(font); }

    private static final class Box {
        final double e0,e1,n0,n1,bottom,top;
        Box(double e0,double e1,double n0,double n1,double bottom,double top) {
            this.e0=e0; this.e1=e1; this.n0=n0; this.n1=n1; this.bottom=bottom; this.top=top;
        }
    }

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

    void draw(Canvas canvas,int minute,double windFromDegrees,double windSpeed,double temperature,long elapsedMillis) {
        int index=minute-sunrise;
        boolean daylight=index>=0 && index<sunDirections.length && minute<sunset;
        night=!daylight;
        SkyProjection.Horizontal sun=daylight?sunDirections[index]:null;
        canvas.save(); canvas.clipRect(32,395,608,634);

        paint.setStyle(Paint.Style.STROKE); paint.setColor(night?0xff525252:0xffb28600); paint.setStrokeWidth(1.8f);
        paint.setPathEffect(dotted); canvas.drawPath(trajectory,paint); paint.setPathEffect(null);
        surface(canvas,ground,night?0xff21272a:GROUND,night?0xff697077:OUTLINE);
        canvas.save(); canvas.clipPath(ground);
        line(canvas,-GROUND_RADIUS,0,0,GROUND_RADIUS,0,0,night?0xff343a3f:GRID,0.9f);
        line(canvas,0,-GROUND_RADIUS,0,0,GROUND_RADIUS,0,night?0xff343a3f:GRID,0.9f);
        if(sun!=null && sun.up>0.015) for(Box box:BUILDINGS) shadow(canvas,box,sun);
        if(Double.isFinite(windFromDegrees) && Double.isFinite(windSpeed) && windSpeed>0)
            windArrows(canvas,windFromDegrees,windSpeed,temperature,elapsedMillis);
        canvas.restore();

        block(canvas,BUILDINGS[0]);
        block(canvas,BUILDINGS[1]);
        roofDetail(canvas);
        block(canvas,BUILDINGS[2]);
        windows(canvas);
        block(canvas,BUILDINGS[3]);
        for(double e=.8;e<2.2;e+=.27) line(canvas,e,-.95,2.56,e,.25,2.56,night?0xff697077:0xffc6c6c6,0.8f);
        cardinal(canvas,"N",0,1);
        cardinal(canvas,"E",1,0);
        cardinal(canvas,"S",0,-1);
        cardinal(canvas,"W",-1,0);

        if(daylight) {
            PointF position=pathPoints[index];
            paint.setStyle(Paint.Style.FILL); paint.setColor(0x44f1c21b); canvas.drawCircle(position.x,position.y,17,paint);
            paint.setColor(SUN); canvas.drawCircle(position.x,position.y,12,paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.2f); paint.setColor(0xfffddc69);
            canvas.drawCircle(position.x,position.y,12,paint); paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
    }

    private void prepareWindPaths(double fromDegrees) {
        if(windBearing==fromDegrees) return;
        windBearing=fromDegrees;
        double radians=Math.toRadians(fromDegrees);
        // Meteorological direction is the source bearing. Flow points in the opposite direction.
        double east=-Math.sin(radians), north=-Math.cos(radians);
        double crossEast=-north, crossNorth=east;
        for(int stream=0;stream<windPaths.length;stream++) {
            double offset=(stream-1)*3.1;
            double reach=Math.sqrt(GROUND_RADIUS*GROUND_RADIUS-offset*offset)-.32;
            Path path=windPaths[stream]; path.reset();
            for(int step=0;step<=24;step++) {
                double fraction=step/24.0;
                double along=reach*(fraction*2-1);
                double bend=stream==1?.52*Math.sin(fraction*Math.PI*2):
                    Math.signum(offset)*.63*Math.sin(fraction*Math.PI);
                double lateral=offset+bend;
                PointF point=project(east*along+crossEast*lateral,north*along+crossNorth*lateral,.035);
                if(step==0) path.moveTo(point.x,point.y); else path.lineTo(point.x,point.y);
            }
            windMeasures[stream].setPath(path,false);
        }
    }

    private void windArrows(Canvas canvas,double fromDegrees,double speed,double temperature,long elapsedMillis) {
        prepareWindPaths(fromDegrees);
        int color=!Double.isFinite(temperature)?(night?0xfff4f4f4:0xff161616)
            :temperature>=25?(night?0xffff8389:0xffda1e28):(night?0xff78a9ff:0xff0f62fe);
        float spacing=53f, velocity=18f+(float)Math.min(speed,60)*2.6f;
        for(int stream=0;stream<windPaths.length;stream++) {
            PathMeasure measure=windMeasures[stream];
            paint.setColor((color&0x00ffffff)|0x40000000);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.4f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(windPaths[stream],paint);
            float phase=(float)((elapsedMillis/1000.0*velocity+stream*17.0)%spacing);
            for(float distance=phase;distance<measure.getLength();distance+=spacing) {
                if(distance<9 || !measure.getPosTan(distance,windPosition,windTangent)) continue;
                windSegment.reset();
                measure.getSegment(Math.max(0,distance-24),distance,windSegment,true);
                paint.setColor(color); paint.setStrokeWidth(2.5f); paint.setStyle(Paint.Style.STROKE);
                canvas.drawPath(windSegment,paint);
                float x=windPosition[0],y=windPosition[1],dx=windTangent[0],dy=windTangent[1];
                windHead.reset(); windHead.moveTo(x,y);
                windHead.lineTo(x-dx*9-dy*4.5f,y-dy*9+dx*4.5f);
                windHead.lineTo(x-dx*9+dy*4.5f,y-dy*9-dx*4.5f);
                windHead.close();
                paint.setStyle(Paint.Style.FILL); canvas.drawPath(windHead,paint);
            }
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
        paint.setColor(0xffc6c6c6); paint.setTextSize(15); paint.setStyle(Paint.Style.FILL);
        paint.setShadowLayer(2.5f,0,0,0xff000000);
        paint.setTextAlign(Paint.Align.CENTER); canvas.drawText(label,x,y+5,paint); paint.setTextAlign(Paint.Align.LEFT);
        paint.clearShadowLayer();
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
        int outline=night?0xff697077:OUTLINE;
        surface(canvas,face(box.e1,box.n0,box.bottom,box.e1,box.n1,box.bottom,
            box.e1,box.n1,box.top,box.e1,box.n0,box.top),night?0xff21272a:EAST_WALL,outline);
        surface(canvas,face(box.e0,box.n1,box.bottom,box.e1,box.n1,box.bottom,
            box.e1,box.n1,box.top,box.e0,box.n1,box.top),night?0xff343a3f:NORTH_WALL,outline);
        surface(canvas,face(box.e0,box.n0,box.top,box.e1,box.n0,box.top,
            box.e1,box.n1,box.top,box.e0,box.n1,box.top),night?0xff4d5358:ROOF,outline);
    }

    private void shadow(Canvas canvas,Box box,SkyProjection.Horizontal sun) {
        double de=-sun.east*box.top/sun.up,dn=-sun.north*box.top/sun.up;
        double[][] corners={{box.e0,box.n0},{box.e1,box.n0},{box.e1,box.n1},{box.e0,box.n1}};
        paint.setColor(0xffa8a8a8); paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<4;i++) {
            double[] a=corners[i],b=corners[(i+1)%4];
            canvas.drawPath(face(a[0],a[1],0,b[0],b[1],0,b[0]+de,b[1]+dn,0,a[0]+de,a[1]+dn,0),paint);
        }
        canvas.drawPath(face(box.e0+de,box.n0+dn,0,box.e1+de,box.n0+dn,0,
            box.e1+de,box.n1+dn,0,box.e0+de,box.n1+dn,0),paint);
    }

    private void roofDetail(Canvas canvas) {
        int grid=night?0xff697077:0xffc6c6c6;
        surface(canvas,face(-2.55,-1.2,1.81,.28,-1.2,1.81,.28,.94,1.81,-2.55,.94,1.81),night?0xff343a3f:0xffe0e0e0,night?0xff697077:0xffa8a8a8);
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
            paint.setStrokeWidth(10); paint.setColor(0x20f1c21b); canvas.drawPath(pane,paint);
            paint.setStrokeWidth(6); paint.setColor(0x36f1c21b); canvas.drawPath(pane,paint);
            paint.setStrokeWidth(3); paint.setColor(0x66fddc69); canvas.drawPath(pane,paint);
            paint.setStrokeJoin(Paint.Join.MITER);
        }
        surface(canvas,pane,night?0xfffddc69:0xffa8a8a8,night?0xfffcf4d6:0xff8d8d8d);
    }
}
