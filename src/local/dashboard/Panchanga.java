package local.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The five limbs of the day, worked out on the phone for any place in India. Method: the positions of the sun and the moon
 * after Meeus, Astronomical Algorithms (chapters 25 and 47), and the zodiac of the Indian national calendar, which is
 * Lahiri's (Chitrapaksha): 23° 15′ from the equinox on 21 March 1956. Times agree with NASA's within about two minutes.
 */
final class Panchanga {
    static final String[] TITHIS={"Pratipada","Dwitiya","Tritiya","Chaturthi","Panchami","Shashthi","Saptami","Ashtami","Navami","Dashami","Ekadashi","Dwadashi","Trayodashi","Chaturdashi","Purnima"};
    static final String[] NAKSHATRAS={"Ashwini","Bharani","Krittika","Rohini","Mrigashira","Ardra","Punarvasu","Pushya","Ashlesha","Magha","Purva Phalguni","Uttara Phalguni","Hasta","Chitra","Swati","Vishakha","Anuradha","Jyeshtha","Mula","Purva Ashadha","Uttara Ashadha","Shravana","Dhanishtha","Shatabhisha","Purva Bhadrapada","Uttara Bhadrapada","Revati"};
    static final String[] YOGAS={"Vishkambha","Priti","Ayushman","Saubhagya","Shobhana","Atiganda","Sukarma","Dhriti","Shula","Ganda","Vriddhi","Dhruva","Vyaghata","Harshana","Vajra","Siddhi","Vyatipata","Variyana","Parigha","Shiva","Siddha","Sadhya","Shubha","Shukla","Brahma","Indra","Vaidhriti"};
    static final String[] KARANAS={"Bava","Balava","Kaulava","Taitila","Gara","Vanija","Vishti"};
    static final String[] MONTHS={"Chaitra","Vaishakha","Jyeshtha","Ashadha","Shravana","Bhadrapada","Ashwina","Kartika","Margashira","Pausha","Magha","Phalguna"};
    static final String[] SEASONS={"Vasanta","Grishma","Varsha","Sharad","Hemanta","Shishira"};
    static final String[] SIGNS={"Mesha","Vrishabha","Mithuna","Karka","Simha","Kanya","Tula","Vrishchika","Dhanu","Makara","Kumbha","Meena"};
    private static final String[] YEARS={"Prabhava","Vibhava","Shukla","Pramoda","Prajapati","Angirasa","Shrimukha","Bhava","Yuva","Dhatri","Ishvara","Bahudhanya","Pramathi","Vikrama","Vrisha","Chitrabhanu","Subhanu","Tarana","Parthiva","Vyaya","Sarvajit","Sarvadhari","Virodhi","Vikriti","Khara","Nandana","Vijaya","Jaya","Manmatha","Durmukhi","Hevilambi","Vilambi","Vikari","Sharvari","Plava","Shubhakrit","Shobhakrit","Krodhi","Vishvavasu","Parabhava","Plavanga","Kilaka","Saumya","Sadharana","Virodhikrit","Paridhavi","Pramadi","Ananda","Rakshasa","Nala","Pingala","Kalayukti","Siddharthi","Raudra","Durmati","Dundubhi","Rudhirodgari","Raktakshi","Krodhana","Akshaya"};
    private static final double TITHI=12, STAR=360/27.0, DAY=86400000.0;

    /** At sunrise, which is what the day goes by; the ends are in milliseconds. */
    static final class Day {
        /** 1 to 30, counted from the new moon. */
        int tithi; long tithiEnds;
        int nakshatra,yoga,karana; long nakshatraEnds,yogaEnds,karanaEnds;
        /** Of the month as it is counted from new moon to new moon, and whether it is an extra one. */
        int month; boolean extra;
        /** The Shaka year that began with this Chaitra. */
        int shaka;
        /** The sign of the zodiac the sun is in. */
        int sign;

        String tithiName() { return tithi==30?"Amavasya":TITHIS[(tithi-1)%15]; }
        String nextTithi() { int next=tithi%30+1; return next==30?"Amavasya":TITHIS[(next-1)%15]; }
        String paksha() { return tithi<=15?"Shukla Paksha":"Krishna Paksha"; }
        int number() { return tithi==30?15:(tithi-1)%15+1; }
        String karanaName() { return karana==0?"Kimstughna":karana<57?KARANAS[(karana-1)%7]:new String[]{"Shakuni","Chatushpada","Naga"}[karana-57]; }
        /** Where months end at the full moon, the dark half already belongs to the next one. An extra month is the same everywhere. */
        String monthName(boolean fullMoon) { return (extra?"Adhika ":"")+MONTHS[(month+(fullMoon && !extra && tithi>15?1:0))%12]; }
        String season() { return SEASONS[month/2]; }
        /** The sun goes north from Makara to the end of Mithuna. */
        String course() { return sign>=9 || sign<3?"Uttarayana":"Dakshinayana"; }
        String yearName() { return YEARS[Math.floorMod(shaka+11,60)]; }
        int vikram() { return shaka+135; }
    }

    private Panchanga() { }

    static Day day(long sunrise) {
        Day day=new Day(); double apart=apart(sunrise); int half=(int)(apart/6);
        day.tithi=(int)(apart/TITHI)+1; day.tithiEnds=reach(sunrise,0,day.tithi*TITHI);
        day.karana=half; day.karanaEnds=reach(sunrise,0,(half+1)*6);
        day.nakshatra=(int)(star(sunrise)/STAR); day.nakshatraEnds=reach(sunrise,1,(day.nakshatra+1)*STAR);
        day.yoga=(int)(both(sunrise)/STAR); day.yogaEnds=reach(sunrise,2,(day.yoga+1)*STAR);
        day.sign=(int)(zodiac(sunrise)/30);
        // The month is named by the sign the sun enters in it; one in which it enters none is an extra month.
        long begun=newMoon(sunrise,apart),next=reach(begun+(long)(2*DAY),0,360);
        int then=(int)(zodiac(begun)/30),after=(int)(zodiac(next)/30);
        day.month=(then+1)%12; day.extra=then==after;
        // About when Chaitra of this year began, which is in March or April.
        LocalDate first=Instant.ofEpochMilli(begun-(long)(day.month*29.530589*DAY)+(long)(8*DAY)).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
        day.shaka=first.getYear()-78;
        return day;
    }

    /** What is coming in the next days, each as its first moment and its name: new and full moons, the sun entering a sign, and Ekadashi by the tithi at sunrise. */
    static List<Object[]> coming(LocalDate from,int days,java.util.function.ToLongFunction<LocalDate> sunrise) {
        List<Object[]> all=new ArrayList<>(); LocalDate at=from; long rise=sunrise.applyAsLong(at); int now=(int)(apart(rise)/TITHI)+1;
        long begin=from.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(),end=begin+(long)(days*DAY);
        for(int i=0;i<days;i++) {
            LocalDate tomorrow=at.plusDays(1); long later=sunrise.applyAsLong(tomorrow); int then=(int)(apart(later)/TITHI)+1;
            // One that begins after one sunrise and ends before the next is kept on the day it falls in; one that lasts over two, on the first.
            for(int eleventh:new int[]{11,26}) if(now==eleventh && !(i==0 && (int)(apart(sunrise.applyAsLong(at.minusDays(1)))/TITHI)+1==eleventh) && !said(all,"Ekadashi",at) || now==eleventh-1 && then==eleventh+1)
                all.add(new Object[]{rise,"Ekadashi, "+(eleventh==11?"Shukla":"Krishna")});
            at=tomorrow; rise=later; now=then;
        }
        for(long moment=begin;moment<end;) { long full=reach(moment,0,180); if(full>=end) break; all.add(new Object[]{full,"Full moon"}); moment=full+(long)(DAY); }
        for(long moment=begin;moment<end;) { long dark=reach(moment,0,360); if(dark>=end) break; all.add(new Object[]{dark,"New moon"}); moment=dark+(long)(DAY); }
        for(long moment=begin;moment<end;) { int next=((int)(zodiac(moment)/30)+1)%12; long enters=reach(moment,3,next*30); if(enters>=end) break; all.add(new Object[]{enters,SIGNS[next]+" Sankranti"}); moment=enters+(long)(DAY); }
        all.sort((a,b)->Long.compare((Long)a[0],(Long)b[0]));
        return all;
    }
    private static boolean said(List<Object[]> all,String what,LocalDate day) {
        for(Object[] one:all) if(((String)one[1]).startsWith(what) && Instant.ofEpochMilli((Long)one[0]).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().equals(day.minusDays(1))) return true;
        return false;
    }

    /** The official calendar of India: day, month and Shaka year. */
    static String national(LocalDate date) {
        boolean leap=date.isLeapYear(); LocalDate first=LocalDate.of(date.getYear(),3,leap?21:22); int year=date.getYear()-78;
        if(date.isBefore(first)) { year--; int before=date.getYear()-1; leap=java.time.Year.isLeap(before); first=LocalDate.of(before,3,leap?21:22); }
        int left=(int)java.time.temporal.ChronoUnit.DAYS.between(first,date);
        for(int month=0;;month++) { int length=month==0?leap?31:30:month<6?31:30; if(left<length) return (left+1)+" "+(month==8?"Agrahayana":MONTHS[month])+" "+year; left-=length; }
    }

    // When

    /** The next time after `from` at which this angle comes to `target`: 0 the moon from the sun, 1 the moon in the zodiac, 2 the sum of both, 3 the sun in the zodiac. */
    static long reach(long from,int which,double target) {
        double speed=which==0?12.19:which==1?13.18:which==2?14.16:.9856; double time=from,left=turn(target-angle(from,which));
        // The first step may fall short of a whole turn or pass it by a little; what is left after it is small either way.
        time+=left/speed*DAY;
        for(int i=0;i<12;i++) { double off=turn(target-angle((long)time,which)+180)-180; time+=off/speed*DAY; if(Math.abs(off)<1e-6) break; }
        return Math.round(time/1000)*1000;
    }
    private static long newMoon(long before,double apart) {
        double time=before-apart/12.19*DAY;
        for(int i=0;i<12;i++) { double off=turn(-apart((long)time)+180)-180; time+=off/12.19*DAY; if(Math.abs(off)<1e-6) break; }
        return (long)time;
    }
    private static double angle(long time,int which) { return which==0?apart(time):which==1?star(time):which==2?both(time):zodiac(time); }

    // Where

    static double apart(long time) { double t=centuries(time); return turn(moon(t)-sun(t)); }
    static double star(long time) { double t=centuries(time); return turn(moon(t)-offset(t)); }
    static double zodiac(long time) { double t=centuries(time); return turn(sun(t)-offset(t)); }
    private static double both(long time) { double t=centuries(time); return turn(moon(t)+sun(t)-2*offset(t)); }
    private static double turn(double degrees) { double left=degrees%360; return left<0?left+360:left; }

    /** Julian centuries from 2000 in the even time of the planets, which is ahead of the clock by a little over a minute. */
    static double centuries(long time) {
        double days=time/DAY+2440587.5-2451545, year=2000+days/365.25, t=year-2000;
        double ahead=year<2005?63.86+.3345*t:year<2050?62.92+.32217*t+.005589*t*t:-20+32*Math.pow((year-1820)/100,2)-.5628*(2150-year);
        // Measured since; the formula, made in 2006, is some seconds too fast by now.
        if(year>=2016 && year<2036) ahead=69.2;
        return (days+ahead/86400)/36525;
    }
    /** How far the zodiac's first point is from the equinox. */
    static double offset(double t) { return 23.857092+(5028.796195*t+1.1054348*t*t)/3600; }

    static double sun(double t) {
        double m=Math.toRadians(357.52911+35999.05029*t-.0001537*t*t);
        return 280.46646+36000.76983*t+.0003032*t*t+(1.914602-.004817*t-.000014*t*t)*Math.sin(m)+(.019993-.000101*t)*Math.sin(2*m)+.000289*Math.sin(3*m)-.00569;
    }

    // Multiples of the moon's elongation, the sun's anomaly, the moon's anomaly and its distance from the node; then millionths of a degree.
    private static final int[] TERMS={
        0,0,1,0,6288774, 2,0,-1,0,1274027, 2,0,0,0,658314, 0,0,2,0,213618, 0,1,0,0,-185116, 0,0,0,2,-114332, 2,0,-2,0,58793, 2,-1,-1,0,57066,
        2,0,1,0,53322, 2,-1,0,0,45758, 0,1,-1,0,-40923, 1,0,0,0,-34720, 0,1,1,0,-30383, 2,0,0,-2,15327, 0,0,1,2,-12528, 0,0,1,-2,10980,
        4,0,-1,0,10675, 0,0,3,0,10034, 4,0,-2,0,8548, 2,1,-1,0,-7888, 2,1,0,0,-6766, 1,0,-1,0,-5163, 1,1,0,0,4987, 2,-1,1,0,4036,
        2,0,2,0,3994, 4,0,0,0,3861, 2,0,-3,0,3665, 0,1,-2,0,-2689, 2,0,-1,2,-2602, 2,-1,-2,0,2390, 1,0,1,0,-2348, 2,-2,0,0,2236,
        0,1,2,0,-2120, 0,2,0,0,-2069, 2,-2,-1,0,2048, 2,0,1,-2,-1773, 2,0,0,2,-1595, 4,-1,-1,0,1215, 0,0,2,2,-1110, 3,0,-1,0,-892,
        2,1,1,0,-810, 4,-1,-2,0,759, 0,2,-1,0,-713, 2,2,-1,0,-700, 2,1,-2,0,691, 2,-1,0,-2,596, 4,0,1,0,549, 0,0,4,0,537,
        4,-1,0,0,520, 1,0,-2,0,-487, 2,1,0,-2,-399, 0,0,2,-2,-381, 1,1,1,0,351, 3,0,-2,0,-340, 4,0,-3,0,330, 2,-1,2,0,327,
        0,2,1,0,-323, 1,1,-1,0,299, 2,0,3,0,294};

    static double moon(double t) {
        double mean=218.3164477+481267.88123421*t-.0015786*t*t+t*t*t/538841;
        double d=Math.toRadians(297.8501921+445267.1114034*t-.0018819*t*t+t*t*t/545868),m=Math.toRadians(357.5291092+35999.0502909*t-.0001536*t*t);
        double a=Math.toRadians(134.9633964+477198.8675055*t+.0087414*t*t+t*t*t/69699),f=Math.toRadians(93.2720950+483202.0175233*t-.0036539*t*t),e=1-.002516*t-.0000074*t*t,sum=0;
        for(int i=0;i<TERMS.length;i+=5) {
            double part=TERMS[i+4]*Math.sin(TERMS[i]*d+TERMS[i+1]*m+TERMS[i+2]*a+TERMS[i+3]*f);
            for(int k=Math.abs(TERMS[i+1]);k>0;k--) part*=e;
            sum+=part;
        }
        sum+=3958*Math.sin(Math.toRadians(119.75+131.849*t))+1962*Math.sin(Math.toRadians(mean)-f)+318*Math.sin(Math.toRadians(53.09+479264.290*t));
        return mean+sum/1e6;
    }

    /** Sunrise and sunset in minutes after midnight, Indian time: the upper edge of the sun on a level horizon. */
    static int[] sun(LocalDate date,double latitude,double longitude) {
        long midnight=date.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); int[] found=new int[2]; double lat=Math.toRadians(latitude);
        for(int i=0;i<2;i++) {
            double minutes=i==0?360:1080;
            for(int go=0;go<4;go++) {
                long time=midnight+(long)(minutes*60000); double t=centuries(time),lon=Math.toRadians(sun(t)),tilt=Math.toRadians(23.43929-.0130042*t);
                double ra=Math.toDegrees(Math.atan2(Math.cos(tilt)*Math.sin(lon),Math.cos(lon))),dec=Math.asin(Math.sin(tilt)*Math.sin(lon));
                double days=time/DAY+2440587.5-2451545,over=turn(280.46061837+360.98564736629*days+longitude-ra+180)-180;
                double half=Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,(Math.sin(Math.toRadians(-.833))-Math.sin(lat)*Math.sin(dec))/(Math.cos(lat)*Math.cos(dec))))));
                minutes+=((i==0?-half:half)-over)*4;
            }
            found[i]=(int)Math.round(minutes);
        }
        return found;
    }
}
