package local.dashboard;

public final class TimerDialTest {
    public static void main(String[] args) {
        expect(0,TimerDial.minuteAt(0,-100,1));
        expect(15,TimerDial.minuteAt(100,0,14));
        expect(30,TimerDial.minuteAt(0,100,29));
        expect(45,TimerDial.minuteAt(-100,0,44));
        expect(60,TimerDial.minuteAt(0,-100,59));
        expect(1,TimerDial.minuteAt(10,-100,0));
        expect(59,TimerDial.minuteAt(-10,-100,58));
        expect(60,TimerDial.clampMinutes(62));
        expect(0,TimerDial.clampMinutes(-1));
        expect(150,(int)TimerDial.sweepDegrees(25*TimerDial.MINUTE_MS));
        expect(360,(int)TimerDial.sweepDegrees(TimerDial.MAX_DURATION));
        expect(0,(int)TimerDial.sweepDegrees(0));
        System.out.println("Timer dial positions, seam and range passed.");
    }

    private static void expect(int expected,int actual) {
        if(expected!=actual) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
