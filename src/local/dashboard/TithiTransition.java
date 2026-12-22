package local.dashboard;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.net.URLEncoder;

/** Interpolated geocentric lunar elongation from Horizons ecliptic longitude samples. */
final class TithiTransition {
    private static final ZoneId HOSPET=ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter ROW=DateTimeFormatter.ofPattern("uuuu-MMM-dd HH:mm",Locale.ENGLISH);
    private static final DateTimeFormatter REQUEST=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm",Locale.ENGLISH);

    static final class Result {
        final int number;
        final long endMillis;
        Result(int number,long endMillis) { this.number=number; this.endMillis=endMillis; }
    }

    static String url(LocalDate date,int body) throws Exception {
        String start=REQUEST.format(date.atStartOfDay(HOSPET).withZoneSameInstant(ZoneOffset.UTC));
        String end=REQUEST.format(date.plusDays(2).atStartOfDay(HOSPET).withZoneSameInstant(ZoneOffset.UTC));
        return "https://ssd.jpl.nasa.gov/api/horizons.api?format=json&COMMAND=%27"+body
            +"%27&EPHEM_TYPE=OBSERVER&CENTER=%27500%40399%27&START_TIME="
            +URLEncoder.encode("'"+start+"'","UTF-8")+"&STOP_TIME="+URLEncoder.encode("'"+end+"'","UTF-8")
            +"&STEP_SIZE=%2730m%27&QUANTITIES=%2731%27&CSV_FORMAT=YES";
    }

    private static TreeMap<Long,Double> parse(String output) {
        TreeMap<Long,Double> values=new TreeMap<>();
        int start=output.indexOf("$$SOE"), end=output.indexOf("$$EOE");
        if(start<0 || end<=start) return values;
        for(String line:output.substring(start+5,end).split("\\r?\\n")) {
            String[] fields=line.split(",");
            if(fields.length<4) continue;
            try {
                long time=LocalDateTime.parse(fields[0].trim(),ROW).toInstant(ZoneOffset.UTC).toEpochMilli();
                double longitude=Double.parseDouble(fields[3].trim());
                if(Double.isFinite(longitude)) values.put(time,longitude);
            } catch(Exception ignored) { }
        }
        return values;
    }

    static Result calculate(String lunar,String solar,LocalDate day,int sunriseMinutes) {
        TreeMap<Long,Double> moon=parse(lunar), sun=parse(solar);
        long sunrise=day.atStartOfDay(HOSPET).plusMinutes(sunriseMinutes).toInstant().toEpochMilli();
        double previous=Double.NaN, target=Double.NaN;
        long previousTime=0;
        int number=0;
        for(Map.Entry<Long,Double> sample:moon.entrySet()) {
            long time=sample.getKey();
            if(!sun.containsKey(time)) continue;
            double angle=(sample.getValue()-sun.get(time)+360)%360;
            if(Double.isFinite(previous)) {
                while(angle<previous-180) angle+=360;
                while(angle>previous+180) angle-=360;
                if(time-previousTime>60*60_000L) return null;
                if(previousTime<=sunrise && sunrise<time) {
                    double atRise=previous+(angle-previous)*(sunrise-previousTime)/(double)(time-previousTime);
                    long sector=(long)Math.floor(atRise/12);
                    number=(int)Math.floorMod(sector,30)+1;
                    target=(sector+1)*12;
                }
                if(number>0 && previous<target && angle>=target) {
                    long crossing=previousTime+Math.round((time-previousTime)*(target-previous)/(angle-previous));
                    return new Result(number,Math.round(crossing/60000.0)*60000);
                }
            }
            previous=angle; previousTime=time;
        }
        return null;
    }
}
