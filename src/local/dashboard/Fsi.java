package local.dashboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Setbacks, building lines, ground cover and FAR for a house on a rectangular plot. The tables are BYLO Calc's
 * (HolagundiWorks/BYLO, Bylo.Core), cut down to one house up to 10 m high; tests/fsi-cases.csv holds BYLO's own answers.
 */
final class Fsi {
    enum City {
        HOSPET("Hospet","Master Plan (Revision 1), Tables 1, 3 and 18"),
        BENGALURU("Bengaluru","RMP 2015 as amended January 2026, Tables 8 and 10 · Residential (Main)"),
        HUBBALLI("Hubballi-Dharwad","Master Plan 2031 Rev. II, Tables 10-1, 11-1 and 11-3 · Zone A"),
        BELAGAVI("Belagavi","Master Plan 2021 Rev. II, Tables 2 and 4 · base density"),
        MYSURU("Mysuru","Master Plan 2031, Tables 5-1 and 6-1"),
        BALLARI("Ballari","Zonal regulations, Tables 2 to 4"),
        KALABURAGI("Kalaburagi","Draft Master Plan 2041, Tables 2(a) and 4(a) · not yet final"),
        MANGALURU("Mangaluru","Zonal regulations, Tables 1, 3 and 4"),
        TUMAKURU("Tumakuru","Master Plan Rev. II, Tables 2 and 4"),
        BIDAR("Bidar","Master Plan 2021, Tables 1 and 3"),
        KARWAR("Karwar","Master Plan 2021 Rev. I, Tables II and IV(a)"),
        GADAG("Gadag-Betageri","Zoning book, Tables 3 to 6"),
        VIJAYAPURA("Vijayapura","Master Plan 2031 Rev. II, Tables 2 and 4.1 · intensely developed area");
        final String title,source;
        City(String title,String source) { this.title=title; this.source=source; }
        /** Whether its rules say what a second or third road does. */
        boolean corners() { return this==HOSPET || this==KALABURAGI; }
    }

    // The sides of the plot, clockwise from the front; left and right are as seen from the front road, looking in.
    static final int FRONT=0, LEFT=1, REAR=2, RIGHT=3;
    static final String[] SIDES={"Front","Left","Rear","Right"};
    /** The building height assumed, in metres. */
    static final double HEIGHT=10;

    static final class Result {
        double area,width,depth;
        /** The greatest building height these figures hold for. */
        double height=HEIGHT;
        /** NaN where the regulation gives no figure. */
        double far=Double.NaN,coverage=Double.NaN;
        /** By side: the distance to keep clear, with any building line counted in. */
        final double[] setback=new double[4];
        /** By side: the building line from the middle of the road, or NaN; and the same from the plot's edge. */
        final double[] line={Double.NaN,Double.NaN,Double.NaN,Double.NaN},inside={Double.NaN,Double.NaN,Double.NaN,Double.NaN};
        /** By side: a road whose effect the city's rules leave to the authority. */
        final boolean[] confirm=new boolean[4];
        final List<String> notes=new ArrayList<>();
        double floorArea() { return area*far; }
        /** What the setbacks leave. */
        double envelope() { return Math.max(0,depth-setback[FRONT]-setback[REAR])*Math.max(0,width-setback[LEFT]-setback[RIGHT]); }
        /** The largest ground floor: the smaller of the permitted cover and what the setbacks leave. */
        double footprint() { return Double.isNaN(coverage)?envelope():Math.min(area*coverage/100,envelope()); }
        private void set(double front,double rear,double left,double right) { setback[FRONT]=front; setback[REAR]=rear; setback[LEFT]=left; setback[RIGHT]=right; }
    }

    private Fsi() { }

    /** An Indian road named in feet is planned in round metres: 30 ft is 9 m, 40 ft is 12 m and 60 ft is 18 m. */
    static double roadFromFeet(double feet) { return Math.round(feet*30)/100.0; }

    /**
     * @param road by side, the road's width in metres, or 0 for none; there is always one in front
     * @throws IllegalArgumentException with a sentence for the user when the rules do not cover the plot
     */
    static Result calculate(City city,double width,double depth,double[] road) {
        if(!(width>0 && depth>0 && road[FRONT]>0)) throw new IllegalArgumentException("Enter the front road, site width and site depth.");
        Result result=new Result(); result.width=width; result.depth=depth;
        // Rounded, so that 7.5 × 32 is the 240 of the tables.
        double area=Math.round(width*depth*1e6)/1e6, front=road[FRONT];
        result.area=area;
        switch(city) {
            case HOSPET: hospet(result,road); break;
            case KALABURAGI: kalaburagi(result,road); break;
            case BENGALURU: bengaluru(result,front); break;
            case HUBBALLI: hubballi(result,front); break;
            case BELAGAVI: belagavi(result,front); break;
            case MYSURU:
                limit(area,4000);
                result.far=new double[]{1.5,1.75,2.25,2.5}[Math.min(band(area,360,1000,2000),band(front,12,18,24))];
                result.coverage=new double[]{75,65,60,55}[band(area,360,1000,2000)];
                double side=width<=9?1:Math.max(1,width*.08);
                result.set(depth<=9?1:Math.max(1,depth*.12),depth<=6?0:depth<=9?1:Math.max(1,depth*.08),width<=6?0:side,side);
                break;
            case BALLARI:
                limit(area,10000);
                int plot=band(area,240,500,750,1000,4000);
                result.far=new double[]{1.5,1.6,1.7,1.8,1.9,2}[Math.min(plot,front<=6?0:front<=9?1:front<=12?2:front<=18?4:5)];
                result.coverage=new double[]{70,65,60,55,55,50}[plot];
                side=width<=9?.5:width*.08;
                result.set(depth<=9?1:depth*.12,depth<=6?0:depth<=9?.75:depth*.08,width<=6?0:side,side);
                break;
            case TUMAKURU:
                limit(area,5000);
                result.far=new double[]{1.5,2,2.5}[Math.min(band(area,250,1000),band(front,9,12))];
                result.coverage=new double[]{70,65,55}[band(area,250,1000)];
                side=width<=9?.5:width*.08;
                result.set(depth<=9?1:depth*.12,depth<=6?0:depth<=9?.5:depth*.08,width<=6?0:side,side);
                break;
            case BIDAR:
                plot=band(area,240,500,750,1000);
                result.far=new double[]{1.25,1.5,1.75,1.75,2}[Math.min(plot,band(front,9,12,18,24))];
                result.coverage=new double[]{70,60,50,50,45}[plot];
                double[] d=new double[][]{{1,0},{1,1},{1,1},{1.5,1},{2,1.5},{2.5,2}}[band(depth,6,9,12,18,24)];
                double[] w=new double[][]{{0,1},{1,1},{1,1},{1.5,2},{2,3},{2.5,3}}[band(width,6,9,12,18,24)];
                result.set(d[0],d[1],w[0],w[1]);
                break;
            case KARWAR:
                limit(area,4000);
                plot=band(area,240,500,750,1000);
                result.far=new double[]{1.55,2,2.25,2.5,3}[Math.min(plot,front<=6?0:front<9?2:front<12?3:4)];
                result.coverage=new double[]{70,65,55,50,50}[plot];
                side=width<=6?.5:width<=9?1:width*.08;
                result.set(depth<=9?1:depth*.12,depth<=6?.5:depth<=9?1:depth*.08,side,side);
                break;
            case GADAG: gadag(result,front); break;
            case VIJAYAPURA:
                limit(area,4000);
                result.far=new double[]{1.75,2.5,2.75,3}[Math.min(band(area,250,500,750),front<9?0:front<12?1:front<=15?2:3)];
                side=width<=9?1:Math.max(1,width*.08);
                result.set(depth<=9?1:Math.max(1,depth*.12),depth<=6?0:depth<=9?1:Math.max(1,depth*.08),width<=6?0:side,side);
                break;
            case MANGALURU: mangaluru(result,front); break;
        }
        if(!city.corners()) {
            boolean corner=false;
            for(int i=LEFT;i<=RIGHT;i++) if(road[i]>0) corner=result.confirm[i]=true;
            if(corner) result.notes.add("These rules are written for one road. Sides facing another road show the ordinary setback: confirm them with the authority.");
        }
        if(Double.isNaN(result.coverage)) result.notes.add("The regulation gives no fixed ground cover here, so the ground floor is what the setbacks leave. Confirm it with the authority.");
        if(result.envelope()<=0) result.notes.add("The setbacks leave no room to build on this plot.");
        return result;
    }

    /** The widest road is the front to these rules; between equals the entered front comes first, then left, rear, right. */
    private static int[] widestFirst(double[] road) {
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<4;i++) if(road[i]>0) order.add(i);
        order.sort((a,b)->Double.compare(road[b],road[a]));
        int[] sides=new int[order.size()];
        for(int i=0;i<sides.length;i++) sides[i]=order.get(i);
        return sides;
    }
    /** The plot's size measured inward from this side, and along it. */
    private static double inward(Result plot,int side) { return side%2==0?plot.depth:plot.width; }
    private static double along(Result plot,int side) { return side%2==0?plot.width:plot.depth; }

    private static void turned(Result result,int main) {
        if(main!=FRONT) result.notes.add("The "+SIDES[main].toLowerCase()+" road is wider, so the rules treat that side as the front.");
    }

    private static void hospet(Result result,double[] road) {
        double[][] depths={{1,0},{1,1},{1,1},{1.5,1},{2,1.5},{2.5,2}},widths={{0,1},{1,1},{1,1},{1.5,2},{2,3},{2.5,3}};
        int main=widestFirst(road)[0];
        double[] d=depths[band(inward(result,main),6,9,12,18,24)],w=widths[band(along(result,main),6,9,12,18,24)];
        result.setback[main]=d[0]; result.setback[(main+2)%4]=d[1];
        result.setback[(main+1)%4]=w[0]; result.setback[(main+3)%4]=w[1];
        for(int i=0;i<4;i++) {
            if(road[i]<=0) continue;
            double keep=depths[band(inward(result,i),6,9,12,18,24)][0];
            double line=road[i]==18?11:road[i]==20?13:road[i]==24?15:road[i]==30?21:Double.NaN;
            if(!Double.isNaN(line)) { result.line[i]=line; result.inside[i]=line-road[i]/2; keep=Math.max(keep,result.inside[i]); }
            result.setback[i]=keep;
            if(road[i]==21 || road[i]==40) result.notes.add("If the "+SIDES[i].toLowerCase()+" road is a national or state highway, its building line is "+metres(road[i])+" from the road's centre.");
            if(road[i]==13 || road[i]==25) result.notes.add("If the "+SIDES[i].toLowerCase()+" road is a major district road, its building line is "+metres(road[i])+" from the road's centre.");
        }
        int plot=band(result.area,240,500,750,1000);
        double wide=road[main];
        result.far=new double[]{1.5,1.75,2,2.25,2.5}[Math.min(plot,wide<=6?0:wide<=9?1:wide<12?2:wide<18?3:4)];
        result.coverage=new double[]{70,70,65,60,60}[plot];
        if(result.area>750) result.notes.add("A plot this size also needs a bell-mouth entrance.");
        turned(result,main);
    }

    private static void kalaburagi(Result result,double[] road) {
        int[] order=widestFirst(road); int main=order[0];
        if(order.length>2 && road[order[1]]==road[order[2]]) throw new IllegalArgumentException("Two side roads are equally wide. Ask the authority which one counts as the second front.");
        double inward=inward(result,main),side=Math.max(1,along(result,main)*.08);
        result.setback[(main+2)%4]=inward<=9?.75:Math.min(4,inward*.08);
        result.setback[(main+1)%4]=result.setback[(main+3)%4]=side;
        for(int i=0;i<Math.min(2,order.length);i++) { double deep=inward(result,order[i]); result.setback[order[i]]=deep<=9?1:Math.min(6,deep*.12); }
        if(result.area>5000) result.notes.add("FAR above 5,000 m² needs a development plan and a separate review.");
        else result.far=2+.5*Math.min(band(result.area,250,1000),band(road[main],9,12));
        if(order.length>2) result.notes.add("Only the two widest roads count as fronts here.");
        turned(result,main);
        result.notes.add("Some roads have their own building line in draft Table 17. Check the list before fixing the front.");
    }

    private static void bengaluru(Result result,double road) {
        double area=result.area; limit(area,4000);
        result.far=new double[]{1.75,2.25,2.5,3,3.25}[Math.min(band(road,12,18,24,30),band(area,360,1000,2000))];
        if(area<=60) result.set(.75,0,0,.6);
        else if(area<=150) result.set(.9,.7,0,.7);
        else if(area<=250) result.set(1,.8,.8,.8);
        else result.set(result.depth*.12,result.depth*.08,result.width*.08,result.width*.08);
        if(area<=150) result.notes.add("One side setback is enough at this size. It is shown on the right and may be on the left instead.");
    }

    private static void hubballi(Result result,double road) {
        limit(result.area,4000);
        if(road<9) throw new IllegalArgumentException("Houses on roads under 9 m need a separate review in Hubballi-Dharwad.");
        int plot=band(result.area,250,500),access=road<12?1:2;
        double depth=result.depth,width=result.width;
        result.far=new double[]{1.75,2,2.5}[Math.min(plot,access)];
        result.coverage=new double[]{75,65,55}[plot];
        double right=width<=10?.75:Math.max(1,width*.08);
        result.set(depth<=10?1:depth*.12,depth<=7?0:depth<=10?.5:Math.max(1,depth*.08),width<=7?0:right,right);
        if(plot==2 && access==2) result.notes.add("A premium FAR of 0.25 can be bought on top.");
    }

    private static void belagavi(Result result,double road) {
        double[][] far={{1,1.25,1.5,1.5,1.5},{1.25,1.5,1.75,1.75,1.75},{1.5,1.75,2,2.25,2.5},{1.5,2,2.25,2.5,2.75},{1.5,2,2.5,2.75,3}};
        double[][] table={{1,0,0,1},{1,1,1,1},{1.5,1,1,1.5},{2,1.5,1.25,2.5},{2.5,2,2,3},{3.5,2.5,2.5,3.5}};
        int access=road<6?0:road<9?1:road<12?2:road<15?3:4;
        result.far=far[access][access<2?band(result.area,150,300):band(result.area,150,300,450,750)];
        result.coverage=75;
        double[] d=table[band(result.depth,7,10,13,19,25)],w=table[band(result.width,7,10,13,19,25)];
        result.set(d[0],d[1],w[2],w[3]);
    }

    private static void gadag(Result result,double road) {
        int plot=band(result.area,120,240,500,750,1000);
        double least=new double[]{6,9,12,12,15,15}[plot];
        if(road<=least) throw new IllegalArgumentException("This plot size needs a road wider than "+metres(least)+" in Gadag-Betageri. Confirm the access with the authority.");
        double[] d=new double[][]{{1,1},{1.5,1},{1.75,1.25},{2,1.5},{2.5,1.75},{3.5,2},{4,2.25},{5,2.75},{5.75,3.5},{7.5,4},{9,4.5}}[band(result.depth,10,13,16,19,22,25,28,31,37,45)];
        double[] w=new double[][]{{0,1},{1,1},{1,1.5},{1.25,2.5},{1.5,3},{2,3},{2.5,3.5},{3,4},{3.75,5},{4.5,6}}[band(result.width,7,10,13,16,19,22,25,28,31)];
        result.far=new double[]{1.25,1.25,1.25,1.5,1.5,1.75}[plot];
        result.coverage=new double[]{80,75,70,65,65,60}[plot];
        result.set(d[0],d[1],w[0],w[1]);
        if(plot<=1) result.height=7;
        result.notes.add(plot<=1?"At this size the house may be up to 7 m high, ground and first floor.":"At this size the house may have "+(plot<=3?"ground and two floors.":"ground and three floors."));
    }

    private static void mangaluru(Result result,double road) {
        double[][] roads={{6,1.5,4.5},{7.5,2,5.75},{9,2,6.5},{12,3.5,9.5},{18,3.5,12.5},{24,3.5,15.5},{30,4,19},{45,6,28.5},{60,6,36}};
        double[] row=null;
        for(double[] each:roads) if(each[0]==road) row=each;
        if(row==null) throw new IllegalArgumentException("Mangaluru lists roads of 6, 7.5, 9, 12, 18, 24, 30, 45 and 60 m. Enter the one that applies.");
        double area=result.area;
        if(road<(area<=2000?6:area<=3000?9:area<=4000?9:12)) throw new IllegalArgumentException("The road is narrower than Mangaluru asks for at this plot size. Confirm a reduced FAR with the authority.");
        result.far=road>=12?2.1:road>=9?1.6:1.4;
        result.coverage=70;
        result.set(Math.max(3,row[1]),2.5,area<125 && result.width<7?result.width*.1:2.5,area<125 && result.width<7?result.width*.1:2.5);
        result.line[FRONT]=row[2]; result.inside[FRONT]=row[2]-road/2;
        result.setback[FRONT]=Math.max(result.setback[FRONT],result.inside[FRONT]);
    }

    private static void limit(double area,double most) {
        if(area>most) throw new IllegalArgumentException("These rules cover plots up to "+String.format(java.util.Locale.ENGLISH,"%,.0f",most)+" m². A larger one needs a separate review.");
    }
    private static int band(double value,double... limits) { int at=0; while(at<limits.length && value>limits[at]) at++; return at; }
    static String metres(double value) { return new java.math.BigDecimal(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+" m"; }
}
