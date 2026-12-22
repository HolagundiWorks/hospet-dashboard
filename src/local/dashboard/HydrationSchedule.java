package local.dashboard;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Half-hour reminders across the inclusive 08:00–20:00 window in Hospet. */
final class HydrationSchedule {
    private static final ZoneId HOSPET=ZoneId.of("Asia/Kolkata");
    private static final LocalTime FIRST=LocalTime.of(8,0), LAST=LocalTime.of(20,0);
    private static final long DELIVERY_GRACE_MS=5*60_000L;

    static String dayKey(long millis) {
        return Instant.ofEpochMilli(millis).atZone(HOSPET).toLocalDate().toString();
    }

    static long nextAfter(long nowMillis) {
        ZonedDateTime now=Instant.ofEpochMilli(nowMillis).atZone(HOSPET);
        ZonedDateTime first=now.toLocalDate().atTime(FIRST).atZone(HOSPET);
        ZonedDateTime last=now.toLocalDate().atTime(LAST).atZone(HOSPET);
        if(now.isBefore(first)) return first.toInstant().toEpochMilli();
        if(!now.isBefore(last)) return first.plusDays(1).toInstant().toEpochMilli();
        ZonedDateTime next=now.withMinute(now.getMinute()<30?0:30).withSecond(0).withNano(0).plusMinutes(30);
        return next.toInstant().toEpochMilli();
    }

    static boolean isDue(long slotMillis,long nowMillis) {
        if(slotMillis<=0 || nowMillis<slotMillis || nowMillis-slotMillis>DELIVERY_GRACE_MS) return false;
        ZonedDateTime slot=Instant.ofEpochMilli(slotMillis).atZone(HOSPET);
        ZonedDateTime now=Instant.ofEpochMilli(nowMillis).atZone(HOSPET);
        LocalTime scheduled=slot.toLocalTime();
        return slot.toLocalDate().equals(now.toLocalDate()) && !scheduled.isBefore(FIRST) &&
            !scheduled.isAfter(LAST) && slot.getMinute()%30==0 && slot.getSecond()==0 && slot.getNano()==0 &&
            !now.toLocalTime().withSecond(0).withNano(0).isAfter(LAST);
    }
}
