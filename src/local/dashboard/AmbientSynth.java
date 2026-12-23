package local.dashboard;

import java.util.Random;

/** The ambient sounds: some made here as they play, others recordings in assets. */
final class AmbientSynth {
    enum Mode {
        // In pairs: meditation, work, relaxing. Each pair is a generated sound and a recording.
        MEDITATE("Meditate · Chord",null), STREAM("Meditate · Stream","sound-stream.ogg"),
        WORK("Work · Deep noise",null), RAIN("Work · Rain","sound-rain.ogg"),
        RELAX("Relax · Waves",null), FIRE("Relax · Fire","sound-fireplace.ogg");
        final String title,file;
        Mode(String title,String file) { this.title=title; this.file=file; }
    }

    static final int RATE=22050;
    private static final double FADE_SECONDS=1.5;
    // A soft open chord, high enough for a phone speaker. Each note has a slightly detuned twin and its own slow swell.
    private static final double[] NOTES={220,329.63,440,554.37},VOLUME={.34,.24,.16,.08},SWELL={1/17.0,1/23.0,1/13.0,1/29.0};

    private final Mode mode;
    private final Random random;
    private final double[] phase=new double[NOTES.length*2];
    private long sample;
    private double brown,low;

    AmbientSynth(Mode mode,long seed) { this.mode=mode; random=new Random(seed); }

    /** Writes the next stretch of sound, fading in from silence at the very start. */
    void fill(short[] out) {
        for(int i=0;i<out.length;i++,sample++) {
            double time=sample/(double)RATE,value=mode==Mode.MEDITATE?drone(time):mode==Mode.WORK?brown():waves(time);
            value*=Math.min(1,time/FADE_SECONDS);
            out[i]=(short)Math.round(Math.max(-1,Math.min(1,value))*Short.MAX_VALUE);
        }
    }

    private double drone(double time) {
        double sum=0;
        for(int n=0;n<NOTES.length;n++) {
            double swell=.6+.4*Math.sin(2*Math.PI*SWELL[n]*time+n);
            for(int twin=0;twin<2;twin++) {
                int k=n*2+twin;
                phase[k]=(phase[k]+2*Math.PI*(NOTES[n]+twin*.4)/RATE)%(2*Math.PI);
                sum+=VOLUME[n]*.5*swell*Math.sin(phase[k]);
            }
        }
        return sum*.6;
    }

    /** Brown noise: white noise summed with a leak, which leaves a deep, even rush. */
    private double brown() {
        brown=(brown+.02*(random.nextDouble()*2-1))/1.02;
        return brown*2.2;
    }

    /** Softened noise that rises and falls like surf every nine seconds. */
    private double waves(double time) {
        low+=.18*(random.nextDouble()*2-1-low);
        double swell=Math.sin(Math.PI*time/9);
        return low*(.2+1.1*swell*swell*swell*swell);
    }
}
