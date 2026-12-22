package local.dashboard;

import java.util.List;

public final class BuildingWindFlowTest {
    public static void main(String[] args) {
        BuildingWindFlow.Box[] boxes=BuildingWindFlow.MODEL;
        int checked=0,roofPasses=0,wakeSamples=0;
        for(int bearing=0;bearing<360;bearing+=5) {
            BuildingWindFlow flow=new BuildingWindFlow(boxes,bearing);
            for(double[] seed:new double[][]{{-3.1,.35},{3.1,.35},{-.7,1.85},{.7,1.85}}) {
                List<BuildingWindFlow.Sample> samples=flow.trace(seed[0],seed[1]);
                if(samples.size()<10) throw new AssertionError("Short streamline at "+bearing+" degrees");
                BuildingWindFlow.Sample last=samples.get(samples.size()-1);
                if(Math.hypot(last.east,last.north)<4.7)
                    throw new AssertionError("Streamline failed to reach outlet at "+bearing+" degrees");
                boolean roofPass=false;
                BuildingWindFlow.Sample previous=null;
                for(BuildingWindFlow.Sample point:samples) {
                    for(BuildingWindFlow.Box box:boxes) {
                        if(box.contains(point.east,point.north,point.up,0))
                            throw new AssertionError("Streamline enters a solid at "+bearing+" degrees");
                        if(previous!=null && box.contains((point.east+previous.east)/2,
                            (point.north+previous.north)/2,(point.up+previous.up)/2,0))
                            throw new AssertionError("Streamline segment intersects a solid at "+bearing+" degrees");
                        if(point.east>=box.e0 && point.east<=box.e1 && point.north>=box.n0 &&
                            point.north<=box.n1 && point.up>box.top) roofPass=true;
                    }
                    previous=point;
                }
                if(seed[1]>1 && !roofPass) throw new AssertionError("High streamline misses roof at "+bearing+" degrees");
                if(roofPass) roofPasses++;
                checked++;
            }
            BuildingWindFlow.Wake wake=new BuildingWindFlow.Wake(boxes,bearing);
            boolean visibleWake=false;
            for(double time=1;time<8;time+=.25) {
                for(BuildingWindFlow.Wake.Vortex vortex:wake.vortices(time)) {
                    for(BuildingWindFlow.Sample point:vortex.points) {
                        if(point==null) continue;
                        for(BuildingWindFlow.Box box:boxes)
                            if(box.contains(point.east,point.north,point.up,0))
                                throw new AssertionError("Wake enters a solid at "+bearing+" degrees");
                        if(!BuildingWindFlow.occluded(point,boxes,.5,Math.sqrt(3)/2,13.0/24)) visibleWake=true;
                        wakeSamples++;
                    }
                }
            }
            if(!visibleWake) throw new AssertionError("No visible wake at "+bearing+" degrees");
        }
        System.out.println("Checked "+checked+" streamlines in 72 bearings, "+roofPasses+" over roofs; no solid intersections.");
        System.out.println("Checked "+wakeSamples+" wake samples with visible, solid-free eddies in every bearing.");
    }
}
