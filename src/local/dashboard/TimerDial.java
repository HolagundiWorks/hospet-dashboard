package local.dashboard;

final class TimerDial {
    static final int MAX_MINUTES=60;
    static final long MINUTE_MS=60_000L, MAX_DURATION=MAX_MINUTES*MINUTE_MS;

    static int clampMinutes(int minutes) { return Math.max(0,Math.min(MAX_MINUTES,minutes)); }

    /** A clockwise, one-minute dial whose seam can represent either zero or sixty. */
    static int minuteAt(double dx, double dy, int previousMinute) {
        if(dx*dx+dy*dy<1) return clampMinutes(previousMinute);
        double angle=(Math.toDegrees(Math.atan2(dy,dx))+90+360)%360;
        int minute=(int)Math.round(angle/6);
        if(minute==0 && previousMinute>=55) return 60;
        if(minute==60 && previousMinute>=0 && previousMinute<=5) return 0;
        return clampMinutes(minute);
    }

    static float sweepDegrees(long remaining) {
        return 360f*Math.max(0,Math.min(MAX_DURATION,remaining))/MAX_DURATION;
    }
}
