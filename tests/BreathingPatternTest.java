package local.dashboard;

public final class BreathingPatternTest {
    public static void main(String[] args) {
        expect(16000,BreathingPattern.FOCUS.cycleMillis());
        expect(11000,BreathingPattern.CALM.cycleMillis());
        expect(10000,BreathingPattern.EVERYDAY.cycleMillis());
        expect(240000,BreathingPattern.FOCUS.sessionMillis());
        expect(308000,BreathingPattern.CALM.sessionMillis());
        expect(300000,BreathingPattern.EVERYDAY.sessionMillis());

        BreathingPattern.Moment start=BreathingPattern.FOCUS.at(0);
        expect(0,start.phase);
        expect(4,start.secondsLeft);
        expect(0,Math.round(start.level*100));
        expect(1,BreathingPattern.FOCUS.at(4000).phase);
        expect(100,Math.round(BreathingPattern.FOCUS.at(6000).level*100));
        expect(50,Math.round(BreathingPattern.FOCUS.at(10000).level*100));
        expect(0,BreathingPattern.FOCUS.at(16000).phase);
        expect(75,Math.round(BreathingPattern.CALM.at(3000).level*100));
        expect(2,BreathingPattern.CALM.at(4000).phase);
        expect(1,BreathingPattern.EVERYDAY.at(9999).secondsLeft);
        System.out.println("Breathing cycle lengths, phases and levels passed.");
    }

    private static void expect(long expected,long actual) {
        if(expected!=actual) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
