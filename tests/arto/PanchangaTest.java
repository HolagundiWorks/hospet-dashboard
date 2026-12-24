package local.dashboard;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Against positions from NASA JPL Horizons (quantity 31, apparent ecliptic longitude), kept in tests/arto. */
public final class PanchangaTest {
    static final ZoneId INDIA=ZoneId.of("Asia/Kolkata"); static int wrong;
    static void is(Object want,Object got) { if(!String.valueOf(want).equals(String.valueOf(got))) { wrong++; System.out.println("WANT "+want+" GOT "+got); } }
    static Map<Long,Double> read(String file) throws Exception {
        Map<Long,Double> all=new TreeMap<>(); boolean in=false; DateTimeFormatter row=DateTimeFormatter.ofPattern("uuuu-MMM-dd HH:mm",Locale.ENGLISH);
        for(String line:Files.readAllLines(Paths.get(file),StandardCharsets.UTF_8)) {
            if(line.contains("$$SOE")) { in=true; continue; } if(line.contains("$$EOE")) break;
            if(in) { String[] f=line.split(","); all.put(LocalDateTime.parse(f[0].trim(),row).toInstant(ZoneOffset.UTC).toEpochMilli(),Double.parseDouble(f[3].trim())); }
        }
        return all;
    }
    static double off(double a,double b) { double d=(a-b)%360; return d>180?d-360:d<-180?d+360:d; }
    static long rise(LocalDate date) { return date.atStartOfDay(INDIA).toInstant().toEpochMilli()+Panchanga.sun(date,15.26954,76.38710)[0]*60000L; }
    public static void main(String[] folder) throws Exception {
        Map<Long,Double> moon=read(folder[0]+"/jpl-moon.txt"),sun=read(folder[0]+"/jpl-sun.txt"); double most=0,mostSun=0,mostMoon=0;
        for(long time:moon.keySet()) {
            most=Math.max(most,Math.abs(off(Panchanga.apart(time),moon.get(time)-sun.get(time)))); double t=Panchanga.centuries(time);
            mostSun=Math.max(mostSun,Math.abs(off(Panchanga.sun(t),sun.get(time)))); mostMoon=Math.max(mostMoon,Math.abs(off(Panchanga.moon(t),moon.get(time))));
        }
        System.out.printf("%d positions; elongation off by at most %.4f° = %.1f min; sun %.4f°, moon %.4f°%n",moon.size(),most,most/12.19*1440,mostSun,mostMoon);
        if(most>.02 || mostSun>.02 || mostMoon>.02) { wrong++; System.out.println("TOO FAR"); }
        // The definition: 23° 15′ 0.658″ true on 21 March 1956, that is with that day's nutation of about 17″.
        long then=Instant.parse("1956-03-21T00:00:00Z").toEpochMilli(); double mean=Panchanga.offset(Panchanga.centuries(then));
        if(Math.abs(mean+16.8/3600-23.250183)>.0006) { wrong++; System.out.println("OFFSET "+mean); }
        is("3 Pausha 1948",Panchanga.national(LocalDate.of(2026,12,24))); is("1 Chaitra 1948",Panchanga.national(LocalDate.of(2026,3,22))); is("30 Phalguna 1947",Panchanga.national(LocalDate.of(2026,3,21)));
        is("1 Chaitra 1946",Panchanga.national(LocalDate.of(2024,3,21))); is("11 Pausha 1948",Panchanga.national(LocalDate.of(2027,1,1))); is("24 Shravana 1948",Panchanga.national(LocalDate.of(2026,8,15)));
        int last=0,shaka=0; Set<String> extra=new TreeSet<>(),starts=new TreeSet<>();
        for(LocalDate at=LocalDate.of(2023,1,1);at.isBefore(LocalDate.of(2030,1,1));at=at.plusDays(1)) {
            Panchanga.Day day=Panchanga.day(rise(at)); long now=rise(at);
            if(last>0) { int step=Math.floorMod(day.tithi-last,30); if(step>2) { wrong++; System.out.println("JUMP "+at+" "+last+" "+day.tithi); } }
            last=day.tithi;
            for(long end:new long[]{day.tithiEnds,day.nakshatraEnds,day.yogaEnds,day.karanaEnds}) if(end<=now || end>now+28*3600000L) { wrong++; System.out.println("END "+at+" "+(end-now)/3600000.0); }
            if(day.extra) extra.add(day.monthName(false)+" "+day.shaka);
            if(day.shaka!=shaka && shaka!=0) starts.add(at+" "+day.shaka+" "+day.yearName()+" "+day.monthName(false)); shaka=day.shaka;
        }
        // Known extra months, and the days of Ugadi.
        is("[Adhika Chaitra 1951, Adhika Jyeshtha 1948, Adhika Shravana 1945]",extra);
        System.out.println(starts);
        LocalDate today=LocalDate.of(2026,12,24); Panchanga.Day day=Panchanga.day(rise(today)); DateTimeFormatter f=DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(INDIA);
        System.out.println(day.tithiName()+" "+day.paksha()+" till "+f.format(Instant.ofEpochMilli(day.tithiEnds))+", "+Panchanga.NAKSHATRAS[day.nakshatra]+" till "+f.format(Instant.ofEpochMilli(day.nakshatraEnds))+", "+Panchanga.YOGAS[day.yoga]+", "+day.karanaName()+", "+day.season()+", "+day.monthName(false)+"/"+day.monthName(true)+", "+day.course()+", "+day.yearName()+" "+day.shaka+", "+day.vikram()+", rise "+Arrays.toString(Panchanga.sun(today,15.26954,76.38710)));
        for(Object[] one:Panchanga.coming(today,32,PanchangaTest::rise)) System.out.println("  "+f.format(Instant.ofEpochMilli((Long)one[0]))+" "+one[1]);
        System.out.println(wrong==0?"PanchangaTest: all right":"PanchangaTest: "+wrong+" WRONG"); if(wrong>0) System.exit(1);
    }
}
