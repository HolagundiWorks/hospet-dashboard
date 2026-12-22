package local.dashboard;

import java.util.ArrayList;
import java.util.List;

/** Small three-dimensional, inviscid potential-flow solver for the illustrative model. */
final class BuildingWindFlow {
    private static final int XY=37, Z=19, PLANE=XY*XY;
    private static final double STEP=.32, EDGE=(XY-1)*STEP/2, CLEARANCE=.09;
    private static final double TRACE_RADIUS=4.65, TRACE_STEP=.10;

    static final Box[] MODEL={
        new Box(-3.5,-1.05,-2.3,-1.45,0,1.1),
        new Box(-2.8,2.65,-1.45,1.35,0,1.8),
        new Box(-.95,2.65,1.35,2.3,0,1.1),
        new Box(.65,2.25,-1.05,.35,1.8,2.55)
    };

    static final class Box {
        final double e0,e1,n0,n1,bottom,top;
        Box(double e0,double e1,double n0,double n1,double bottom,double top) {
            this.e0=e0; this.e1=e1; this.n0=n0; this.n1=n1; this.bottom=bottom; this.top=top;
        }
        boolean contains(double east,double north,double up,double margin) {
            return east>=e0-margin && east<=e1+margin && north>=n0-margin && north<=n1+margin
                && up>=bottom-margin && up<=top+margin;
        }
    }

    static final class Sample {
        final double east,north,up,time;
        Sample(double east,double north,double up,double time) {
            this.east=east; this.north=north; this.up=up; this.time=time;
        }
    }

    /** Reduced-order unsteady wake: alternating eddies shed from the lee side and advect downwind. */
    static final class Wake {
        private static final double PERIOD=1.05, LIFETIME=3.55;
        private final Box[] boxes;
        private final double eastward,northward,crossEast,crossNorth,centerCross,halfWidth,outerLee;

        Wake(Box[] boxes,double fromDegrees) {
            this.boxes=boxes;
            double radians=Math.toRadians(fromDegrees);
            eastward=-Math.sin(radians); northward=-Math.cos(radians);
            crossEast=-northward; crossNorth=eastward;
            double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY,lee=Double.NEGATIVE_INFINITY;
            for(Box box:boxes) for(double e:new double[]{box.e0,box.e1}) for(double n:new double[]{box.n0,box.n1}) {
                double cross=e*crossEast+n*crossNorth;
                low=Math.min(low,cross); high=Math.max(high,cross);
                lee=Math.max(lee,e*eastward+n*northward);
            }
            centerCross=(low+high)/2;
            halfWidth=Math.min(1.35,Math.max(.65,(high-low)*.23));
            outerLee=lee;
        }

        static final class Vortex {
            final List<Sample> points=new ArrayList<>();
            final double strength;
            Vortex(double strength) { this.strength=strength; }
        }

        private double leeAt(double cross,double up) {
            double furthest=Double.NEGATIVE_INFINITY;
            for(Box box:boxes) {
                if(up<box.bottom || up>box.top) continue;
                double start=Double.NEGATIVE_INFINITY,end=Double.POSITIVE_INFINITY;
                double[] direction={eastward,northward},origin={crossEast*cross,crossNorth*cross};
                double[] min={box.e0,box.n0},max={box.e1,box.n1};
                for(int axis=0;axis<2;axis++) {
                    if(Math.abs(direction[axis])<.00001) {
                        if(origin[axis]<min[axis] || origin[axis]>max[axis]) { start=1; end=0; break; }
                        continue;
                    }
                    double a=(min[axis]-origin[axis])/direction[axis],b=(max[axis]-origin[axis])/direction[axis];
                    start=Math.max(start,Math.min(a,b)); end=Math.min(end,Math.max(a,b));
                }
                if(start<=end) furthest=Math.max(furthest,end);
            }
            return Double.isFinite(furthest)?furthest:outerLee;
        }

        List<Vortex> vortices(double time) {
            List<Vortex> vortices=new ArrayList<>();
            long latest=(long)Math.floor(time/PERIOD);
            for(long number=latest;number>=Math.max(0,latest-3);number--) {
                double age=time-number*PERIOD;
                if(age<0 || age>LIFETIME) continue;
                double side=(number&1)==0?1:-1;
                double height=.58+.15*Math.sin(age*2.1+number);
                double lateral=centerCross+side*halfWidth*(.53+.12*age);
                double radius=.43+.145*age;
                double along=leeAt(lateral,height)+radius+.23+.52*age;
                double fade=Math.min(1,age/.22)*Math.max(0,Math.min(1,(LIFETIME-age)/1.15));
                Vortex vortex=new Vortex(fade);
                // A particle trail follows the circulation of the convecting, expanding eddy.
                double angle=side*(age*3.8+number*.72);
                for(int i=0;i<=30;i++) {
                    double fraction=i/30.0;
                    double phase=angle-side*(1-fraction)*Math.PI*1.8;
                    double r=radius*(.55+.45*fraction);
                    double s=along+r*Math.cos(phase),c=lateral+r*Math.sin(phase);
                    double e=eastward*s+crossEast*c,n=northward*s+crossNorth*c;
                    double z=height+.14*Math.sin(phase);
                    if(Math.hypot(e,n)>6.35) {
                        vortex.points.add(null);
                        continue;
                    }
                    boolean inside=false;
                    for(Box box:boxes) if(box.contains(e,n,z,.04)) { inside=true; break; }
                    vortex.points.add(inside?null:new Sample(e,n,z,age));
                }
                if(vortex.points.size()>3) vortices.add(vortex);
            }
            return vortices;
        }
    }

    private final Box[] boxes;
    private final double eastward,northward;
    private final boolean[] solid=new boolean[PLANE*Z];
    private final double[] potential=new double[PLANE*Z];
    private final float[] ve=new float[PLANE*Z],vn=new float[PLANE*Z],vz=new float[PLANE*Z];

    BuildingWindFlow(Box[] boxes,double fromDegrees) {
        this.boxes=boxes;
        double radians=Math.toRadians(fromDegrees);
        eastward=-Math.sin(radians); northward=-Math.cos(radians);
        solve();
    }

    private static int index(int x,int y,int z) { return z*PLANE+y*XY+x; }
    private static double horizontal(int x) { return x*STEP-EDGE; }

    private boolean blocked(double east,double north,double up,double margin) {
        for(Box box:boxes) if(box.contains(east,north,up,margin)) return true;
        return false;
    }

    private void solve() {
        for(int z=0;z<Z;z++) for(int y=0;y<XY;y++) for(int x=0;x<XY;x++) {
            int i=index(x,y,z);
            double east=horizontal(x),north=horizontal(y),up=z*STEP;
            solid[i]=blocked(east,north,up,CLEARANCE);
            potential[i]=east*eastward+north*northward;
        }
        // Laplace's equation with uniform-flow outer boundaries. Omitting solid neighbours
        // enforces zero normal flux at the facades, roof and ground.
        for(int iteration=0;iteration<132;iteration++) {
            double greatestChange=0;
            for(int z=0;z<Z-1;z++) for(int y=1;y<XY-1;y++) for(int x=1;x<XY-1;x++) {
                int i=index(x,y,z);
                if(solid[i]) continue;
                double sum=0; int count=0;
                int left=i-1,right=i+1,down=i-XY,up=i+XY,above=i+PLANE;
                if(!solid[left]) { sum+=potential[left]; count++; }
                if(!solid[right]) { sum+=potential[right]; count++; }
                if(!solid[down]) { sum+=potential[down]; count++; }
                if(!solid[up]) { sum+=potential[up]; count++; }
                if(!solid[above]) { sum+=potential[above]; count++; }
                if(z>0 && !solid[i-PLANE]) { sum+=potential[i-PLANE]; count++; }
                if(count==0) continue;
                double change=1.55*(sum/count-potential[i]);
                potential[i]+=change;
                greatestChange=Math.max(greatestChange,Math.abs(change));
            }
            if(greatestChange<.00012) break;
        }
        for(int z=0;z<Z;z++) for(int y=0;y<XY;y++) for(int x=0;x<XY;x++) {
            int i=index(x,y,z);
            if(solid[i]) continue;
            if(x==0 || x==XY-1 || y==0 || y==XY-1 || z==Z-1) {
                ve[i]=(float)eastward; vn[i]=(float)northward; continue;
            }
            ve[i]=(float)((neighbor(i,i+1)-neighbor(i,i-1))/(2*STEP));
            vn[i]=(float)((neighbor(i,i+XY)-neighbor(i,i-XY))/(2*STEP));
            if(z>0) vz[i]=(float)((neighbor(i,i+PLANE)-neighbor(i,i-PLANE))/(2*STEP));
        }
    }

    private double neighbor(int center,int neighbor) {
        return solid[neighbor]?potential[center]:potential[neighbor];
    }

    private double[] velocity(double east,double north,double up) {
        double gx=(east+EDGE)/STEP,gy=(north+EDGE)/STEP,gz=up/STEP;
        int x=(int)Math.floor(gx),y=(int)Math.floor(gy),z=(int)Math.floor(gz);
        if(x<0 || x>=XY-1 || y<0 || y>=XY-1 || z<0 || z>=Z-1)
            return new double[]{eastward,northward,0};
        double fx=gx-x,fy=gy-y,fz=gz-z,weight=0,e=0,n=0,h=0;
        for(int dz=0;dz<2;dz++) for(int dy=0;dy<2;dy++) for(int dx=0;dx<2;dx++) {
            int i=index(x+dx,y+dy,z+dz);
            if(solid[i]) continue;
            double w=(dx==0?1-fx:fx)*(dy==0?1-fy:fy)*(dz==0?1-fz:fz);
            e+=w*ve[i]; n+=w*vn[i]; h+=w*vz[i]; weight+=w;
        }
        return weight>.00001?new double[]{e/weight,n/weight,h/weight}:new double[]{0,0,0};
    }

    List<Sample> trace(double offset,double initialHeight) {
        double reach=Math.sqrt(TRACE_RADIUS*TRACE_RADIUS-offset*offset);
        double east=-eastward*reach-northward*offset,north=-northward*reach+eastward*offset;
        double up=initialHeight,time=0;
        List<Sample> samples=new ArrayList<>();
        for(int step=0;step<225;step++) {
            if(blocked(east,north,up,.025)) break;
            samples.add(new Sample(east,north,up,time));
            if(step>4 && Math.hypot(east,north)>TRACE_RADIUS+.12 &&
                east*eastward+north*northward>0) break;
            double[] velocity=velocity(east,north,up);
            double speed=Math.sqrt(velocity[0]*velocity[0]+velocity[1]*velocity[1]+velocity[2]*velocity[2]);
            if(speed<.035) break;
            double duration=TRACE_STEP/speed;
            double[] midpoint=velocity(east+velocity[0]*duration*.5,north+velocity[1]*duration*.5,
                Math.max(.10,up+velocity[2]*duration*.5));
            double nextEast=east+midpoint[0]*duration,nextNorth=north+midpoint[1]*duration;
            double nextUp=Math.max(.10,up+midpoint[2]*duration);
            // Smaller integration steps near a solid ensure the visible paths never enter a wall.
            for(int retry=0;retry<5 && blocked(nextEast,nextNorth,nextUp,.025);retry++) {
                duration*=.5;
                nextEast=east+midpoint[0]*duration; nextNorth=north+midpoint[1]*duration;
                nextUp=Math.max(.10,up+midpoint[2]*duration);
            }
            if(blocked(nextEast,nextNorth,nextUp,.025) || duration<.001 || nextUp>=5.1) break;
            east=nextEast; north=nextNorth; up=nextUp; time+=duration;
        }
        return samples;
    }

    /** True when a point is obscured by a solid in the fixed isometric camera. */
    static boolean occluded(Sample point,Box[] boxes,double cameraEast,double cameraNorth,double cameraUp) {
        double[] origin={point.east,point.north,point.up},direction={cameraEast,cameraNorth,cameraUp};
        for(Box box:boxes) {
            double[] min={box.e0,box.n0,box.bottom},max={box.e1,box.n1,box.top};
            double t0=.015,t1=Double.POSITIVE_INFINITY;
            for(int axis=0;axis<3;axis++) {
                double first=(min[axis]-origin[axis])/direction[axis];
                double second=(max[axis]-origin[axis])/direction[axis];
                t0=Math.max(t0,Math.min(first,second));
                t1=Math.min(t1,Math.max(first,second));
            }
            if(t1>=t0) return true;
        }
        return false;
    }
}
