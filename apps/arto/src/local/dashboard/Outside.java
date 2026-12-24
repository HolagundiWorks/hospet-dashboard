package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** What ARTO fetches for the chosen place: weather and air from Open-Meteo, the moon's picture, and the Matha's Panchanga if that is chosen. */
final class Outside {
    private static final long EVERY=15*60000L, AGAIN=60000L;
    private final Context context; private final SharedPreferences cache; private final Runnable changed;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(); private final Handler handler=new Handler(Looper.getMainLooper());
    final MoonDisplay moon;
    private JSONObject weather,air; private String[] matha; private String mathaDate=""; private PanchangaEvents events; private long next; private int round;

    Outside(Context context,Runnable changed) {
        this.context=context; this.changed=changed; cache=context.getSharedPreferences("dashboard-data",Context.MODE_PRIVATE); moon=new MoonDisplay(context);
        // Kept with the place it was fetched for.
        if(cache.getString("place","").equals(place())) { weather=json("weather"); air=json("air"); }
        String page=cache.getString("panchanga",""); mathaDate=Matha.date(page); matha=Matha.read(page,mathaDate); events=new PanchangaEvents(cache.getString("festival-page",""));
    }
    private static String place() { return String.format(Locale.US,"%.4f,%.4f",Place.latitude,Place.longitude); }
    private JSONObject json(String key) { try { return new JSONObject(cache.getString(key,"")); } catch(JSONException none) { return null; } }

    /** After another city or another Panchanga was chosen. */
    void again() { if(!cache.getString("place","").equals(place())) { weather=null; air=null; } next=0; changed.run(); refresh(); }
    void close() { worker.shutdownNow(); }

    void refresh() {
        long time=System.currentTimeMillis(); if(time<next || worker.isShutdown()) return;
        next=time+EVERY; int mine=++round; String place=place(),at="latitude="+place.replace(",","&longitude="),today=LocalDate.now(PersonalData.HOSPET).toString();
        boolean read=Almanac.on(context) && Almanac.matha(context);
        worker.execute(()->{
            JSONObject sky=null,breath=null; String page=null,days=null;
            try { sky=new JSONObject(fetch("https://api.open-meteo.com/v1/forecast?"+at+"&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m&daily=temperature_2m_max,temperature_2m_min&hourly=precipitation_probability,wind_direction_10m&past_days=1&forecast_days=3&timezone=Asia%2FKolkata")); } catch(Exception offline) { /* The last one stays while it is recent. */ }
            try { breath=new JSONObject(fetch("https://air-quality-api.open-meteo.com/v1/air-quality?"+at+"&current=us_aqi,pm2_5&timezone=Asia%2FKolkata")); } catch(Exception offline) { /* As above. */ }
            if(read) {
                try { page=fetch(Matha.PAGE+today); } catch(Exception offline) { /* The calculated one is shown instead. */ }
                if(!today.equals(cache.getString("festival-date",""))) try { days=fetch(Matha.EVENTS); } catch(Exception offline) { /* The last list stays. */ }
            }
            JSONObject newSky=sky,newBreath=breath; String newPage=page,newDays=days;
            handler.post(()->{
                // Another city may have been chosen while this one was on its way.
                if(mine!=round) return;
                SharedPreferences.Editor edit=cache.edit(); if(!cache.getString("place","").equals(place)) edit.remove("weather").remove("air").putString("place",place);
                if(newSky!=null && newSky.has("current")) { weather=newSky; edit.putString("weather",newSky.toString()); }
                if(newBreath!=null && newBreath.has("current")) { air=newBreath; edit.putString("air",newBreath.toString()); }
                if(newPage!=null) { String[] lines=Matha.read(newPage,today); if(lines!=null) { matha=lines; mathaDate=today; edit.putString("panchanga",newPage); } }
                if(newDays!=null) { PanchangaEvents list=new PanchangaEvents(newDays); if(list.available()) { events=list; edit.putString("festival-page",newDays).putString("festival-date",today); } }
                edit.apply(); if(newSky==null || newBreath==null) next=System.currentTimeMillis()+AGAIN;
                changed.run();
            });
            moon.refresh(Instant.now()); handler.post(changed);
        });
    }

    static String fetch(String address) throws Exception {
        HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection(); connection.setConnectTimeout(10000); connection.setReadTimeout(10000); connection.setRequestProperty("User-Agent",App.NAME+"/1.0");
        try(InputStream in=connection.getInputStream()) {
            ByteArrayOutputStream all=new ByteArrayOutputStream(); byte[] bytes=new byte[8192];
            for(int count;(count=in.read(bytes))!=-1;) { all.write(bytes,0,count); if(all.size()>4000000) throw new java.io.IOException("Too much"); }
            return new String(all.toByteArray(),StandardCharsets.UTF_8);
        } finally { connection.disconnect(); }
    }

    // What is known now; each is null, or not a number, when it is not

    private static JSONObject current(JSONObject data,int minutes) {
        JSONObject now=data==null?null:data.optJSONObject("current"); if(now==null) return null;
        try { long age=Duration.between(LocalDateTime.parse(now.getString("time")).atZone(PersonalData.HOSPET),ZonedDateTime.now(PersonalData.HOSPET)).toMinutes(); return age>=-60 && age<=minutes?now:null; } catch(JSONException | java.time.DateTimeException damaged) { return null; }
    }
    private static double figure(JSONObject now,String name) { return now==null || now.isNull(name)?Double.NaN:now.optDouble(name); }
    double temperature() { return figure(current(weather,120),"temperature_2m"); }
    String sky() { JSONObject now=current(weather,120); return now==null?"Unavailable":WeatherWords.sky(now.optInt("weather_code",-1)); }
    String humidity() { double at=figure(current(weather,120),"relative_humidity_2m"); return Double.isNaN(at)?"--":Math.round(at)+"%"; }
    double windSpeed() { return figure(current(weather,120),"wind_speed_10m"); }
    double windFrom() { double from=figure(current(weather,120),"wind_direction_10m"); return from>=0 && from<=360?from%360:Double.NaN; }
    String wind() { double from=windFrom(),speed=windSpeed(); return Double.isNaN(from) || Double.isNaN(speed)?"--":speed==0?"Calm":String.format(Locale.ENGLISH,"%s, %.0f km/h",WeatherWords.direction(from),speed); }
    double aqi() { return figure(current(air,180),"us_aqi"); }
    String dust() { double at=figure(current(air,180),"pm2_5"); return Double.isNaN(at)?"--":Math.round(at)+" µg/m³"; }
    String range() {
        try {
            JSONObject daily=weather.getJSONObject("daily"); JSONArray days=daily.getJSONArray("time"),high=daily.getJSONArray("temperature_2m_max"),low=daily.getJSONArray("temperature_2m_min"); String today=LocalDate.now(PersonalData.HOSPET).toString();
            for(int i=0;i<days.length();i++) if(days.getString(i).equals(today) && !high.isNull(i) && !low.isNull(i)) return "High "+Math.round(high.getDouble(i))+"° · Low "+Math.round(low.getDouble(i))+"°";
        } catch(JSONException | NullPointerException none) { /* As below. */ }
        return "High -- · Low --";
    }
    String rain() {
        try {
            JSONObject hourly=weather.getJSONObject("hourly"); JSONArray hours=hourly.getJSONArray("time"),chance=hourly.getJSONArray("precipitation_probability"); String now=ZonedDateTime.now(PersonalData.HOSPET).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:'00'"));
            for(int i=0;i<hours.length();i++) if(hours.getString(i).equals(now) && !chance.isNull(i)) return chance.getInt(i)+"%";
        } catch(JSONException | NullPointerException none) { /* As below. */ }
        return "--";
    }
    /** In how many of the last 24 hours the wind came from each of the eight directions. */
    int[] winds() {
        int[] hoursFrom=new int[8]; ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET);
        try {
            JSONObject hourly=weather.getJSONObject("hourly"); JSONArray hours=hourly.getJSONArray("time"),from=hourly.getJSONArray("wind_direction_10m");
            for(int i=0;i<hours.length();i++) { ZonedDateTime hour=LocalDateTime.parse(hours.getString(i)).atZone(PersonalData.HOSPET); if(!hour.isAfter(now) && !hour.isBefore(now.minusHours(24)) && !from.isNull(i)) hoursFrom[(int)Math.round(from.getDouble(i)/45)%8]++; }
        } catch(JSONException | NullPointerException | java.time.DateTimeException none) { /* None counted. */ }
        return hoursFrom;
    }

    /** The Matha's lines for this day, or null. */
    String[] matha(LocalDate day) { return mathaDate.equals(day.toString())?matha:null; }
    PanchangaEvents events() { return events; }
}
