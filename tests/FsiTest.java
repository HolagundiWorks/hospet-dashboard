package local.dashboard;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/** Compares every city with the answers of BYLO Calc's own code, kept in fsi-cases.csv. */
public final class FsiTest {
    private static void near(String what,double got,String expected) {
        boolean none=expected.equals("-");
        if(none?!Double.isNaN(got):!(Math.abs(got-Double.parseDouble(expected))<1e-5)) throw new AssertionError(what+": expected "+expected+" but got "+got);
    }
    public static void main(String[] args) throws Exception {
        List<String> lines=Files.readAllLines(Paths.get(args.length>0?args[0]:"tests/fsi-cases.csv"));
        int refused=0;
        for(String line:lines.subList(1,lines.size())) {
            String[] part=line.split(",");
            double[] road=new double[4];
            for(int i=0;i<4;i++) road[i]=Double.parseDouble(part[3+i]);
            Fsi.Result result;
            try { result=Fsi.calculate(Fsi.City.valueOf(part[0]),Double.parseDouble(part[1]),Double.parseDouble(part[2]),road); }
            catch(IllegalArgumentException refusal) {
                if(!part[7].equals("refused")) throw new AssertionError(line+": refused with "+refusal.getMessage());
                refused++; continue;
            }
            if(part[7].equals("refused")) throw new AssertionError(line+": BYLO refuses this plot");
            near(line+" FAR",result.far,part[7]); near(line+" cover",result.coverage,part[8]);
            for(int i=0;i<4;i++) near(line+" "+Fsi.SIDES[i],result.setback[i],part[9+i]);
        }
        // A 60 ft road is an 18 m road, whose building line in Hospet is 11 m from its centre: 2 m inside the plot.
        if(Fsi.roadFromFeet(60)!=18 || Fsi.roadFromFeet(25)!=7.5 || Fsi.roadFromFeet(100)!=30) throw new AssertionError("Road widths in feet");
        Fsi.Result plot=Fsi.calculate(Fsi.City.HOSPET,9,12,new double[]{18,0,0,0});
        if(plot.line[0]!=11 || plot.inside[0]!=2 || plot.setback[0]!=2 || plot.floorArea()!=162 || plot.footprint()!=63) throw new AssertionError("Hospet plot");
        // Elsewhere a side road changes no figure, but is marked.
        Fsi.Result corner=Fsi.calculate(Fsi.City.MYSURU,12,18,new double[]{9,9,0,0});
        if(!corner.confirm[Fsi.LEFT] || corner.confirm[Fsi.REAR] || corner.notes.isEmpty()) throw new AssertionError("Side road not marked");
        System.out.println("FsiTest passed: "+(lines.size()-1)+" plots match BYLO, "+refused+" of them refused by both.");
    }
}
