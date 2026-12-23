package local.dashboard;

public final class AmbientSynthTest {
    public static void main(String[] args) {
        for(AmbientSynth.Mode mode:AmbientSynth.Mode.values()) {
            if(mode.file!=null) { check(new java.io.File("assets/"+mode.file).length()>0,mode+" recording is missing"); continue; }
            AmbientSynth synth=new AmbientSynth(mode,1);
            short[] second=new short[AmbientSynth.RATE];
            synth.fill(second);
            check(second[0]==0,mode+" should start from silence");
            int peak=0,clipped=0,previous=second[second.length-1],jump=0;
            double power=0; long count=0;
            for(int s=0;s<40;s++) {
                synth.fill(second);
                for(short value:second) {
                    int level=Math.abs((int)value);
                    peak=Math.max(peak,level); if(level>=Short.MAX_VALUE) clipped++;
                    jump=Math.max(jump,Math.abs(value-previous)); previous=value;
                    power+=(double)value*value; count++;
                }
            }
            double loudness=Math.sqrt(power/count)/Short.MAX_VALUE;
            check(clipped==0,mode+" clips");
            check(loudness>.05 && loudness<.4,mode+" loudness out of range: "+loudness);
            check(jump<Short.MAX_VALUE/2,mode+" has a click: "+jump);
            System.out.printf("%s rms %.3f peak %.2f%n",mode,loudness,peak/(double)Short.MAX_VALUE);
        }
        System.out.println("Ambient sound levels and joins passed.");
    }

    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
}
