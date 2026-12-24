package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class FlightTracker {
    private static final long IDLE_MS = 240_000, ACTIVE_MS = 30_000, DAY_MS = 86_400_000;
    private static final int DAILY_REQUEST_LIMIT = 460;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final SharedPreferences preferences;
    private final PowerManager power;
    private final Runnable changed;
    private final Runnable pollTask = this::poll;
    private List<Track> tracks = Collections.emptyList();
    private String status = "Waiting for live positions";
    private boolean running, pending;

    static final class Track {
        final String callsign;
        final FlightMotion motion;
        final String details;
        Track(String callsign, FlightMotion motion,String details) { this.callsign=callsign; this.motion=motion; this.details=details; }
    }

    FlightTracker(Context context, Runnable changed) {
        preferences=context.getSharedPreferences("aircraft-feed", Context.MODE_PRIVATE);
        power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
        this.changed=changed;
    }

    /** After the place was changed: what was seen over the old one does not count here. */
    void moved() { tracks=Collections.emptyList(); status="Waiting for live positions"; preferences.edit().remove("next").apply(); if(running) schedule(0); }

    List<Track> tracks() { return tracks; }
    String status() { return status; }

    void start() { if(!running) { running=true; schedule(0); } }
    void stop() { running=false; handler.removeCallbacks(pollTask); }
    void close() { stop(); worker.shutdownNow(); }

    private void schedule(long delay) {
        handler.removeCallbacks(pollTask);
        if(running) handler.postDelayed(pollTask, Math.max(0,delay));
    }

    private void poll() {
        if(!running || pending || worker.isShutdown()) return;
        if(!power.isInteractive()) { schedule(30_000); return; }
        long now=System.currentTimeMillis(), day=now/DAY_MS;
        long next=preferences.getLong("next",0);
        if(next>now) { schedule(next-now); return; }
        int count=preferences.getLong("day",-1)==day?preferences.getInt("requests",0):0;
        if(count>=DAILY_REQUEST_LIMIT) {
            status="Daily request limit reached";
            schedule((day+1)*DAY_MS-now);
            changed.run();
            return;
        }
        preferences.edit().putLong("day",day).putInt("requests",count+1).putLong("next",now+ACTIVE_MS).apply();
        pending=true;
        worker.execute(() -> {
            List<Track> fresh=null;
            long delay=IDLE_MS;
            String resultStatus="Aircraft feed unavailable";
            HttpURLConnection connection=null;
            try {
                connection=(HttpURLConnection)new URL(String.format(java.util.Locale.US,"https://api.adsb.lol/v2/point/%.5f/%.5f/36",Place.latitude,Place.longitude)).openConnection();
                connection.setConnectTimeout(8000); connection.setReadTimeout(8000);
                connection.setRequestProperty("User-Agent",App.NAME+"/1.0");
                int response=connection.getResponseCode();
                if(response==200) {
                    try(InputStream input=connection.getInputStream(); ByteArrayOutputStream buffer=new ByteArrayOutputStream()) {
                        byte[] chunk=new byte[4096]; int length;
                        while((length=input.read(chunk))!=-1) buffer.write(chunk,0,length);
                        JSONObject json=new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
                        fresh=parse(json,SystemClock.elapsedRealtime(),System.currentTimeMillis());
                    }
                    resultStatus=fresh.isEmpty()?"No recent aircraft in range":fresh.size()+" recent aircraft in range";
                    delay=fresh.isEmpty()?IDLE_MS:ACTIVE_MS;
                } else if(response==429) {
                    delay=retryDelay(connection.getHeaderField("Retry-After"));
                    resultStatus="Aircraft feed rate limited";
                }
            } catch(Exception ignored) { }
            finally { if(connection!=null) connection.disconnect(); }
            final List<Track> result=fresh;
            final long nextDelay=delay;
            final String message=resultStatus;
            handler.post(() -> {
                pending=false;
                if(worker.isShutdown()) return;
                if(result!=null) tracks=result;
                status=message;
                preferences.edit().putLong("next",System.currentTimeMillis()+nextDelay).apply();
                changed.run();
                schedule(nextDelay);
            });
        });
    }

    private static long retryDelay(String header) {
        if(header!=null) try {
            return Math.max(IDLE_MS,Long.parseLong(header.trim())*1000);
        } catch(NumberFormatException ignored) { }
        if(header!=null) try {
            long deadline=java.time.ZonedDateTime.parse(header,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
            return Math.max(IDLE_MS,deadline-System.currentTimeMillis());
        } catch(Exception ignored) { }
        return 3_600_000;
    }

    static List<Track> parse(JSONObject response, long elapsedNow, long wallNow) {
        List<Track> result=new ArrayList<>();
        JSONArray aircraft=response.optJSONArray("ac");
        if(aircraft==null) return result;
        double sourceTime=response.optDouble("now",wallNow);
        if(sourceTime>0 && sourceTime<100_000_000_000L) sourceTime*=1000;
        double cacheAge=Math.max(0,(wallNow-sourceTime)/1000);
        for(int i=0;i<aircraft.length();i++) {
            JSONObject plane=aircraft.optJSONObject(i);
            if(plane==null || "ground".equalsIgnoreCase(plane.optString("alt_baro"))) continue;
            double latitude=plane.optDouble("lat"), longitude=plane.optDouble("lon");
            double track=plane.optDouble("track"), speed=plane.optDouble("gs");
            double age=plane.optDouble("seen_pos",Double.POSITIVE_INFINITY)+cacheAge;
            if(!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude)>90 || Math.abs(longitude)>180
                || !Double.isFinite(track) || track<0 || track>=360 || !Double.isFinite(speed) || speed<=0 || speed>800
                || !Double.isFinite(age) || age<0 || age>45) continue;
            String callsign=plane.optString("flight", "").trim().replaceAll("[^A-Za-z0-9-]", "");
            if(callsign.length()>12) callsign=callsign.substring(0,12);
            double altitude=plane.optDouble("alt_baro",plane.optDouble("alt_geom"));
            double heading=plane.optDouble("true_heading");
            boolean hasHeading=Double.isFinite(heading) && heading>=0 && heading<360;
            String details=(Double.isFinite(altitude)?String.format(java.util.Locale.ENGLISH,"%,d ft · ",Math.round(altitude)):"")
                +String.format(java.util.Locale.ENGLISH,"%03d° %s",Math.round(hasHeading?heading:track)%360,hasHeading?"HDG":"TRK");
            result.add(new Track(callsign,new FlightMotion(latitude,longitude,track,speed,elapsedNow-Math.round(age*1000)),details));
        }
        return result;
    }
}
