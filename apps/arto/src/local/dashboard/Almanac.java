package local.dashboard;

import android.content.Context;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The day's Panchanga in words, from the source and in the way chosen in Settings. */
final class Almanac {
    static final String ON="panchanga", MATHA="panchanga-matha", FULL_MOON="panchanga-purnimanta";
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH), DAY=DateTimeFormatter.ofPattern("d MMM",Locale.ENGLISH), WHOLE=DateTimeFormatter.ofPattern("EEE, d MMM",Locale.ENGLISH);
    /** Tithi, paksha with its number, when the tithi ends, nakshatra, yoga, karana, rutu, masa with ayana, and year: what the page for the PC shows too. */
    String[] parts; String nakshatraEnds="",yogaEnds="",karanaEnds="",national,source,rahu,today="";
    final List<String> coming=new ArrayList<>();

    static boolean on(Context context) { return DashboardSettings.store(context).getBoolean(ON,true); }
    static boolean matha(Context context) { return DashboardSettings.store(context).getBoolean(MATHA,false); }
    static boolean fullMoon(Context context) { return DashboardSettings.store(context).getBoolean(FULL_MOON,false); }

    static int[] sun(LocalDate day) { return Panchanga.sun(day,Place.latitude,Place.longitude); }
    private static long sunrise(LocalDate day) { return day.atStartOfDay(PersonalData.HOSPET).toInstant().toEpochMilli()+sun(day)[0]*60000L; }
    static String clock(int minutes) { return CLOCK.format(LocalTime.of(minutes/60,minutes%60)); }

    static Almanac of(Context context,Outside outside,LocalDate date) {
        Almanac made=new Almanac(); Panchanga.Day day=Panchanga.day(sunrise(date)); made.national=Panchanga.national(date); made.rahu=rahu(date);
        String[] lines=matha(context)?outside.matha(date):null;
        if(lines!=null) {
            made.source="Sri Raghavendra Swamy Matha";
            made.parts=Matha.almanac(lines,number->number==day.tithi?until(day.tithiEnds,date):"");
            PanchangaEvents events=outside.events(); String festival=events.today(date); if(festival!=null) made.today=festival; made.coming.addAll(events.upcoming(date,3));
        } else {
            boolean fullMoon=fullMoon(context);
            made.source=(matha(context)?"The Matha’s page is not available. ":"")+"Calculated for "+Place.name+" at sunrise, Lahiri ayanamsa";
            made.parts=new String[]{day.tithiName(),day.paksha()+" · "+day.number(),until(day.tithiEnds,date)+", then "+day.nextTithi(),Panchanga.NAKSHATRAS[day.nakshatra],Panchanga.YOGAS[day.yoga],day.karanaName(),day.season(),
                day.monthName(fullMoon)+" Masa · "+day.course(),fullMoon?"Vikram Samvat "+day.vikram()+" · Shaka "+day.shaka:day.yearName()+" Samvatsara · Shaka "+day.shaka};
            made.nakshatraEnds=until(day.nakshatraEnds,date); made.yogaEnds=until(day.yogaEnds,date); made.karanaEnds=until(day.karanaEnds,date);
        }
        if(made.coming.isEmpty()) for(Object[] one:Panchanga.coming(date,32,Almanac::sunrise)) {
            ZonedDateTime at=Instant.ofEpochMilli((Long)one[0]).atZone(PersonalData.HOSPET); String name=(String)one[1];
            if(at.toLocalDate().equals(date)) made.today+=(made.today.isEmpty()?"":" · ")+name; else if(made.coming.size()<4) made.coming.add(at.format(WHOLE)+" · "+name);
        }
        return made;
    }
    private static String until(long end,LocalDate day) { ZonedDateTime at=Instant.ofEpochMilli(end).atZone(PersonalData.HOSPET); return "till "+at.format(CLOCK)+(at.toLocalDate().equals(day)?"":", "+at.format(DAY)); }

    /** One of the eight parts between sunrise and sunset, a different one each weekday. */
    static String rahu(LocalDate date) {
        int[] sun=sun(date); int part=new int[]{1,6,4,5,3,2,7}[date.getDayOfWeek().getValue()-1]; float length=(sun[1]-sun[0])/8f;
        return clock(Math.round(sun[0]+length*part))+" – "+clock(Math.round(sun[0]+length*(part+1)));
    }
}
