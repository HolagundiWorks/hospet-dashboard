package local.dashboard;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class HydrationScheduleTest {
    private static long instant(String localTime) {
        return LocalDateTime.parse(localTime).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    private static void next(String now,String expected) {
        if(HydrationSchedule.nextAfter(instant(now))!=instant(expected))
            throw new AssertionError("Incorrect next reminder after "+now);
    }

    public static void main(String[] args) {
        next("2026-12-22T07:59:59","2026-12-22T08:00:00");
        next("2026-12-22T08:00:00","2026-12-22T08:30:00");
        next("2026-12-22T08:29:59","2026-12-22T08:30:00");
        next("2026-12-22T19:59:59","2026-12-22T20:00:00");
        next("2026-12-22T20:00:00","2026-12-23T08:00:00");
        next("2026-12-31T23:59:59","2027-01-01T08:00:00");
        long slot=instant("2026-12-22T08:00:00");
        int count=0;
        while(slot<=instant("2026-12-22T20:00:00")) {
            if(!HydrationSchedule.isDue(slot,slot)) throw new AssertionError("In-window slot rejected");
            slot=HydrationSchedule.nextAfter(slot);
            count++;
        }
        if(count!=25) throw new AssertionError("Expected 25 daily reminders, got "+count);
        if(!HydrationSchedule.dayKey(instant("2026-12-22T23:59:59")).equals("2026-12-22") ||
            !HydrationSchedule.dayKey(instant("2026-12-23T00:00:00")).equals("2026-12-23"))
            throw new AssertionError("Daily hydration key did not roll over at midnight IST");
        if(HydrationSchedule.isDue(instant("2026-12-22T07:30:00"),instant("2026-12-22T07:30:00")) ||
            HydrationSchedule.isDue(instant("2026-12-22T20:30:00"),instant("2026-12-22T20:30:00")) ||
            HydrationSchedule.isDue(instant("2026-12-22T08:00:00"),instant("2026-12-22T08:10:00")) ||
            HydrationSchedule.isDue(instant("2026-12-22T20:00:00"),instant("2026-12-22T20:01:00")))
            throw new AssertionError("Out-of-window or stale reminder accepted");
        System.out.println("Verified 25 daily half-hour reminders, midnight/year rollover and stale delivery rejection.");
    }
}
