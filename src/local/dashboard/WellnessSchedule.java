package local.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Modest, distinct reminder slots within the desk's daytime hours. */
final class WellnessSchedule {
    private static final ZoneId ZONE=ZoneId.of("Asia/Kolkata");
    static final String[] LABELS={"Stretch","Walk","Screen break"};
    static final String[] ROUTINES={"10:15 · 14:15 · 18:15","12:15 · 17:15","Every 2h · 9:20–19:20"};
    private static final int[][] TIMES={
        {615,855,1095},{735,1035},{560,680,800,920,1040,1160}
    };
    static final class Slot {
        final int kind;
        final long time;
        Slot(int kind,long time) { this.kind=kind; this.time=time; }
    }
    static Slot next(long now,boolean[] enabled) {
        LocalDate today=Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate();
        Slot next=null;
        for(int day=0;day<2;day++) {
            LocalDate date=today.plusDays(day);
            for(int kind=0;kind<TIMES.length;kind++) if(enabled[kind]) for(int minute:TIMES[kind]) {
                long time=date.atStartOfDay(ZONE).plusMinutes(minute).toInstant().toEpochMilli();
                if(time>now && (next==null || time<next.time)) next=new Slot(kind,time);
            }
            if(next!=null) return next;
        }
        return null;
    }
    static boolean due(int kind,long slot,long now) {
        if(kind<0 || kind>=TIMES.length || now<slot || now-slot>5*60_000L) return false;
        ZonedDateTime local=Instant.ofEpochMilli(slot).atZone(ZONE);
        if(local.getSecond()!=0 || local.getNano()!=0) return false;
        int minute=local.getHour()*60+local.getMinute();
        for(int allowed:TIMES[kind]) if(minute==allowed) return true;
        return false;
    }
}
