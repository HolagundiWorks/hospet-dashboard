package local.dashboard;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class WellnessScheduleTest {
    private static long instant(String time) {
        return LocalDateTime.parse(time).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }
    private static void require(boolean value,String message) { if(!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        boolean[] enabled={true,true,true};
        long time=instant("2026-12-22T08:00:00"),end=instant("2026-12-22T20:00:00");
        int count=0;
        while(true) {
            WellnessSchedule.Slot next=WellnessSchedule.next(time,enabled);
            if(next.time>end) break;
            require(next.time>time,"Duplicate reminder slot");
            require(WellnessSchedule.due(next.kind,next.time,next.time),"Valid reminder rejected");
            require(!HydrationSchedule.isDue(next.time,next.time),"Wellness overlaps hydration");
            time=next.time; count++;
        }
        require(count==11,"Expected 11 wellness slots");
        require(WellnessSchedule.next(end,enabled).time==instant("2026-12-23T09:20:00"),"Wrong overnight rollover");
        require(WellnessSchedule.next(time,new boolean[]{false,false,false})==null,"Disabled reminder scheduled");
        require(WellnessSchedule.next(instant("2026-12-22T08:00:00"),new boolean[]{false,true,false}).time==instant("2026-12-22T12:15:00"),"Walk-only schedule incorrect");
        System.out.println("Verified wellness schedule, overnight rollover, independent toggles and no hydration overlaps.");
    }
}
