package local.dashboard;

import java.time.Instant;

public final class SkyProjectionTest {
    public static void main(String[] args) {
        SkyProjection.SkyTime daytime=new SkyProjection.SkyTime(Instant.parse("2026-12-22T08:00:00Z"));
        SkyProjection.SkyTime nighttime=new SkyProjection.SkyTime(Instant.parse("2026-12-22T16:30:00Z"));
        if(daytime.dark() || daytime.sunAltitude()<20) throw new AssertionError("Daytime sky must be clear");
        if(!nighttime.dark() || nighttime.sunAltitude()>-12) throw new AssertionError("Nighttime sky should show constellations");
        SkyProjection.Horizontal morning=new SkyProjection.SkyTime(Instant.parse("2026-12-22T02:00:00Z")).sun();
        SkyProjection.Horizontal evening=new SkyProjection.SkyTime(Instant.parse("2026-12-22T11:30:00Z")).sun();
        if(morning.east<=0 || evening.east>=0 || morning.up<=0 || evening.up<=0) throw new AssertionError("Sun direction must move east to west in daylight");
        // Orion's belt is above Hospet's horizon on a December evening.
        SkyProjection.Horizontal orion=nighttime.star(84.05,-1.20);
        if(orion.altitude()<20 || orion.altitude()>90) throw new AssertionError("Orion altitude: "+orion.altitude());
        double length=orion.east*orion.east+orion.north*orion.north+orion.up*orion.up;
        if(Math.abs(length-1)>1e-9) throw new AssertionError("Invalid horizontal vector");
        System.out.println("Day/night visibility and Orion projection passed.");
    }
}
