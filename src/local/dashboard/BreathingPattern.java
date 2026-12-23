package local.dashboard;

/**
 * The paced breathing exercises and their timing; see docs/breathing-case-study.md for why these three.
 * Levels run from 0 (lungs at rest) to 1 (full) and drive the animation.
 */
enum BreathingPattern {
    FOCUS("Focus","Box · 4 in, 4 hold, 4 out, 4 hold",4,
        new Phase("Breathe in",4,0,1),new Phase("Hold",4,1,1),new Phase("Breathe out",4,1,0),new Phase("Hold",4,0,0)),
    CALM("Calm down","Sigh · 2 breaths in, long out",5,
        new Phase("Breathe in",3,0,.75f),new Phase("Sip more in",1,.75f,1),new Phase("Breathe out",6,1,0),new Phase("Rest",1,0,0)),
    EVERYDAY("Everyday","Even · 5 in, 5 out",5,
        new Phase("Breathe in",5,0,1),new Phase("Breathe out",5,1,0));

    static final class Phase {
        final String label;
        final int seconds;
        final float from,to;
        Phase(String label,int seconds,float from,float to) { this.label=label; this.seconds=seconds; this.from=from; this.to=to; }
    }

    /** Where a session stands: which phase, how far through it, and what to show. */
    static final class Moment {
        final int phase,secondsLeft;
        final float progress,level;
        Moment(int phase,float progress,float level,int secondsLeft) {
            this.phase=phase; this.progress=progress; this.level=level; this.secondsLeft=secondsLeft;
        }
    }

    final String title,summary;
    final int minutes;
    final Phase[] phases;

    BreathingPattern(String title,String summary,int minutes,Phase... phases) {
        this.title=title; this.summary=summary; this.minutes=minutes; this.phases=phases;
    }

    /** How to do it, shown before the exercise starts. */
    String[] steps() {
        if(this==FOCUS) return new String[]{"Sit upright and let your shoulders drop.",
            "Breathe in through your nose for 4, then hold for 4.","Breathe out for 4, then hold for 4. Follow the dot."};
        if(this==CALM) return new String[]{"Sit or lie comfortably.",
            "Breathe in through your nose, then sip in a little more.","Let it all out slowly through your mouth."};
        return new String[]{"Sit comfortably and keep your jaw loose.",
            "Breathe in through your nose for 5.","Breathe out gently for 5. Follow the circle."};
    }

    long cycleMillis() {
        long total=0;
        for(Phase phase:phases) total+=phase.seconds*1000L;
        return total;
    }

    /** The session length, rounded up so that it never stops in the middle of a breath. */
    long sessionMillis() {
        long cycle=cycleMillis();
        return (minutes*60_000L+cycle-1)/cycle*cycle;
    }

    Moment at(long elapsed) {
        long into=Math.max(0,elapsed)%cycleMillis();
        int index=0;
        while(into>=phases[index].seconds*1000L) into-=phases[index++].seconds*1000L;
        Phase phase=phases[index];
        float progress=into/(phase.seconds*1000f);
        float eased=(float)(1-Math.cos(Math.PI*progress))/2;
        return new Moment(index,progress,phase.from+(phase.to-phase.from)*eased,(int)((phase.seconds*1000L-into+999)/1000));
    }
}
