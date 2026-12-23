package local.dashboard;

import android.app.Activity;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.View;
import android.view.MotionEvent;
import android.view.GestureDetector;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.WindowManager;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DashboardActivity extends AppCompatActivity {
    private static final ZoneId HOSPET = ZoneId.of("Asia/Kolkata");
    private static final String WEATHER_URL = "https://api.open-meteo.com/v1/forecast?latitude=15.26954&longitude=76.38710&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min&hourly=wind_direction_10m,precipitation_probability&past_days=1&timezone=Asia%2FKolkata&forecast_days=2";
    private static final String AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=15.26954&longitude=76.38710&current=us_aqi,pm2_5&timezone=Asia%2FKolkata";
    private static final String MATHA_URL = "https://srsmatha.org/panchanga.php?pdate=";
    private static final String EVENTS_URL = "https://srsmatha.org/panchangadays.php";
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH);
    private static final DateTimeFormatter CLOCK_WITH_PERIOD = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter MERIDIEM = DateTimeFormatter.ofPattern("a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale.ENGLISH);
    private static final long REFRESH_MS = 15 * 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DashboardView dashboard;
    private PersonalDashboardView planScreen,healthScreen;
    private NotesView notesScreen;
    private LauncherPanel launcherPanel;
    private MoonDisplay moon;
    private ConstellationSky sky;
    private FlightTracker flights;
    private SharedPreferences cache, settings;
    private TithiTransition.Result transition;
    private String transitionDate="";
    private long brightnessMinute=Long.MIN_VALUE;
    private JSONObject weather;
    private JSONObject air;
    private String[] panchanga;
    private String panchangaDate = "";
    private PanchangaEvents events;
    private String eventsDate = "";
    private int battery = -1;
    private String charging = "Unknown";
    private long lastRefresh = 0;
    private boolean refreshing;
    private boolean online;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            battery = level < 0 || scale <= 0 ? -1 : Math.round(100f * level / scale);
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            charging = status == BatteryManager.BATTERY_STATUS_FULL ? "Full" :
                status == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" :
                plugged != 0 ? "Plugged in" : "On battery";
            if (dashboard != null) dashboard.invalidate();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            dashboard.invalidate();
            if(launcherPanel!=null) launcherPanel.tick();
            updateBrightness(false);
            if (System.currentTimeMillis() - lastRefresh >= REFRESH_MS) refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Md.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        cache = getSharedPreferences("dashboard-data", MODE_PRIVATE);
        settings = DashboardSettings.store(this);
        transitionDate=cache.getString("transition-date","");
        transition=new TithiTransition.Result(cache.getInt("transition-number",0),cache.getLong("transition-end",0));
        if(transitionDate.isEmpty()) try {
            JSONObject seed=new JSONObject(asset("tithi-transition.json"));
            transitionDate=seed.getString("date");
            transition=new TithiTransition.Result(seed.getInt("number"),seed.getLong("endMillis"));
        } catch(Exception ignored) { }
        weather = loadJson("weather", "weather.json");
        air = loadJson("air", "air.json");
        String cachedPage = cache.getString("panchanga", asset("panchanga.html"));
        String cachedDate = extractPanchangaDate(cachedPage);
        panchanga = parsePanchanga(cachedPage, cachedDate);
        panchangaDate = panchanga == null ? "" : cachedDate;
        events = new PanchangaEvents(cache.getString("festival-page", asset("panchangadays.html")));
        eventsDate = cache.getString("festival-date", "");
        moon = new MoonDisplay(this);
        sky = new ConstellationSky(this);
        dashboard = new DashboardView(this);
        planScreen=new PersonalDashboardView(this,PersonalDashboardView.Page.PLAN);
        healthScreen=new PersonalDashboardView(this,PersonalDashboardView.Page.HEALTH);
        flights = new FlightTracker(this, dashboard::invalidate);
        notesScreen=new NotesView(this);
        launcherPanel = new LauncherPanel(this,dashboard,planScreen,healthScreen,new CalculatorView(this),notesScreen,this::showDashboardSettings);
        setContentView(launcherPanel);
        immersive();
    }

    @Override protected void onResume() {
        super.onResume();
        if(launcherPanel!=null) launcherPanel.refreshApps();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(launcherPanel!=null) launcherPanel.showHome();
    }

    @Override public void onBackPressed() {
        if(launcherPanel!=null && !(notesScreen.isShown() && notesScreen.back())) launcherPanel.showHome();
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (System.currentTimeMillis() - lastRefresh >= REFRESH_MS) refresh();
        if(settings.getBoolean(DashboardSettings.AIRCRAFT,true)) flights.start();
        HydrationReminder.schedule(this);
        WellnessReminder.schedule(this);
        updateBrightness(true);
        handler.post(tick);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(tick);
        flights.stop();
        unregisterReceiver(batteryReceiver);
        super.onStop();
    }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        flights.close();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) immersive();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN |
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void updateBrightness(boolean force) {
        updateBrightness(force,ZonedDateTime.now(HOSPET));
    }

    private void updateBrightness(boolean force,ZonedDateTime now) {
        long minute=now.toEpochSecond()/60;
        if(!force && minute==brightnessMinute) return;
        brightnessMinute=minute;
        int[] solar=solarMinutes(now.toLocalDate());
        int localMinute=now.getHour()*60+now.getMinute();
        boolean night=localMinute<solar[0] || localMinute>=solar[1];
        float brightness=-1f;
        if(night && settings.getBoolean(DashboardSettings.NIGHT_DIM,true)) {
            float systemBrightness=android.provider.Settings.System.getInt(getContentResolver(),
                android.provider.Settings.System.SCREEN_BRIGHTNESS,255)/255f;
            brightness=Math.min(DashboardSettings.nightBrightness(settings)/100f,systemBrightness);
        }
        WindowManager.LayoutParams attrs=getWindow().getAttributes();
        if(attrs.screenBrightness!=brightness) {
            attrs.screenBrightness=brightness;
            getWindow().setAttributes(attrs);
        }
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }

    private void addToggle(android.widget.LinearLayout panel,String label,String key,Runnable changed) {
        MaterialSwitch control=new MaterialSwitch(this); Md.style(control);
        control.setText(label);
        control.setTextColor(Md.ON_SURFACE);
        control.setTextSize(Type.BODY); control.setTypeface(Md.font(400));
        control.setPadding(0,dp(9),0,dp(9));
        control.setChecked(settings.getBoolean(key,true));
        control.setOnCheckedChangeListener((button,checked)->{
            settings.edit().putBoolean(key,checked).apply();
            changed.run();
        });
        panel.addView(control,new android.widget.LinearLayout.LayoutParams(-1,-2));
    }

    /** A slider keeps room at its ends for the handle's halo; this lines its track up with the text around it. */
    private android.widget.LinearLayout.LayoutParams across() {
        android.widget.LinearLayout.LayoutParams size=new android.widget.LinearLayout.LayoutParams(-1,dp(40));
        size.setMargins(-dp(9),0,-dp(9),0);
        return size;
    }

    private Slider slider(int from,int to,int value,java.util.function.IntConsumer changed) {
        Slider slider=new Slider(this);
        slider.setValueFrom(from); slider.setValueTo(to); slider.setStepSize(1);
        slider.setValue(Math.max(from,Math.min(to,value)));
        slider.setLabelBehavior(com.google.android.material.slider.LabelFormatter.LABEL_GONE);
        slider.setTickVisible(false);
        Md.style(slider);
        slider.addOnChangeListener((bar,at,fromUser)->changed.accept(Math.round(at)));
        return slider;
    }

    private void showDashboardSettings() {
        android.widget.LinearLayout panel=new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout more=new android.widget.LinearLayout(this);
        more.setOrientation(android.widget.LinearLayout.VERTICAL);
        addToggle(panel,"Automatic night dim",DashboardSettings.NIGHT_DIM,()->updateBrightness(true));
        android.widget.TextView brightness=new android.widget.TextView(this);
        brightness.setTextColor(Md.ON_SURFACE_VARIANT);
        brightness.setTextSize(Type.BODY); brightness.setTypeface(Md.font(400));
        brightness.setText("Night brightness · "+DashboardSettings.nightBrightness(settings)+"%");
        panel.addView(brightness);
        Slider slider=slider(10,60,DashboardSettings.nightBrightness(settings),value->{
            settings.edit().putInt(DashboardSettings.NIGHT_BRIGHTNESS,value).apply();
            brightness.setText("Night brightness · "+value+"%");
            updateBrightness(true);
        });
        panel.addView(slider,across());
        addToggle(panel,"Night sky glass theme",DashboardSettings.GLASS_THEME,()->{
            launcherPanel.applyTheme();
            dashboard.glass.invalidateSky();
            dashboard.invalidate();
        });
        addToggle(panel,"Completion chime",DashboardSettings.CHIME,()->{});
        addToggle(more,"Hydration · 30 min, 8 AM–8 PM",DashboardSettings.HYDRATION,()->{
            HydrationReminder.schedule(this);
            dashboard.invalidate();
        });
        android.widget.TextView hydrationGoal=new android.widget.TextView(this);
        hydrationGoal.setTextColor(Md.ON_SURFACE_VARIANT);
        hydrationGoal.setTextSize(Type.BODY); hydrationGoal.setTypeface(Md.font(400));
        hydrationGoal.setText("Hydration goal · "+DashboardSettings.hydrationGoal(settings)+" glasses");
        more.addView(hydrationGoal);
        Slider goalSlider=slider(1,20,DashboardSettings.hydrationGoal(settings),value->{
            settings.edit().putInt(DashboardSettings.HYDRATION_GOAL,value).apply();
            hydrationGoal.setText("Hydration goal · "+value+" glasses");
            dashboard.invalidate();
        });
        more.addView(goalSlider,across());
        addToggle(more,"Constellation background",DashboardSettings.SKY,dashboard::invalidate);
        addToggle(more,"Live aircraft",DashboardSettings.AIRCRAFT,()->{
            if(settings.getBoolean(DashboardSettings.AIRCRAFT,true)) flights.start(); else flights.stop();
            dashboard.invalidate();
        });
        Popup.show(this,"Dashboard settings",Popup.columns(this,panel,more),720,Popup.run("Backup",Popup.TONAL,this::showBackup),Popup.run("About",Popup.TONAL,this::showAbout),Popup.run("Done",Popup.FILLED,()->{}));
    }

    /** The phone's own file picker, for a backup that may have come from another phone. */
    private final androidx.activity.result.ActivityResultLauncher<String[]> backupPicker=registerForActivityResult(
        new androidx.activity.result.contract.ActivityResultContracts.OpenDocument() {
            @Override public android.content.Intent createIntent(android.content.Context context,String[] types) {
                // Opens where the backups are saved; a phone without that folder opens its usual place.
                return super.createIntent(context,types).putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Download/ARLU"));
            }
        },uri->{ if(uri!=null) askRestore(uri); });

    private void showBackup() {
        android.widget.TextView text=Popup.text(this,"Export all saves your notes, tasks, follow-ups, site visits, calculator tape and settings as one file in Downloads/ARLU, "
            +"and can send it on. Keep a copy off this phone.\n\nRestore replaces what is here with a file you pick.",Type.TITLE,Md.ON_SURFACE);
        Popup.show(this,"Backup",text,640,Popup.close("Close"),Popup.run("Restore",Popup.TONAL,()->{
            try { backupPicker.launch(new String[]{"*/*"}); }
            catch(android.content.ActivityNotFoundException missing) { Md.toast(launcherPanel,"This phone has no file picker"); }
        }),Popup.run("Export all",Popup.FILLED,this::exportBackup));
    }

    private void exportBackup() {
        if(android.os.Build.VERSION.SDK_INT<29) { Md.toast(launcherPanel,"Export needs Android 10"); return; }
        try {
            android.net.Uri file=Backup.export(this,"ARLU backup");
            android.content.Intent send=new android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/json")
                .putExtra(android.content.Intent.EXTRA_STREAM,file).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newUri(getContentResolver(),"ARLU backup",file));
            // Asked first: with one app that takes files, Android opens it at once instead of a list.
            Popup.show(this,"Backup saved",Popup.text(this,"It is in Downloads/ARLU on this phone. Keep a copy elsewhere too.",Type.TITLE,Md.ON_SURFACE),560,
                Popup.run("Send",Popup.TONAL,()->startActivity(android.content.Intent.createChooser(send,"Send the backup"))),Popup.run("Done",Popup.FILLED,()->{}));
        } catch(java.io.IOException | RuntimeException error) {
            android.util.Log.w("ARLU","Could not export",error);
            Md.toast(launcherPanel,"Could not save the backup");
        }
    }

    private void askRestore(android.net.Uri uri) {
        Backup.Contents contents;
        try { contents=Backup.read(this,uri); }
        catch(java.io.IOException | RuntimeException error) {
            android.util.Log.w("ARLU","Could not read the backup",error);
            Md.toast(launcherPanel,"That file is not an ARLU backup");
            return;
        }
        String saved=DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a",Locale.ENGLISH)
            .format(java.time.Instant.ofEpochMilli(contents.saved).atZone(PersonalData.HOSPET));
        Popup.confirm(this,"Restore this backup?","Saved "+saved+". It replaces the notes, tasks and settings on this phone. A copy of what is here now goes to Downloads/ARLU first.",
            "Cancel","Restore",()->restore(contents));
    }

    private void restore(Backup.Contents contents) {
        if(android.os.Build.VERSION.SDK_INT>=29) try { Backup.export(this,"ARLU before restore"); }
        catch(java.io.IOException | RuntimeException error) {
            android.util.Log.w("ARLU","Could not keep a copy",error);
            Md.toast(launcherPanel,"Nothing restored: could not save a copy first");
            return;
        }
        if(!Backup.restore(this,contents)) { Md.toast(launcherPanel,"Some of the backup could not be written"); return; }
        // Every screen reads its data again.
        recreate();
    }

    private void showAbout() {
        String version="";
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch(android.content.pm.PackageManager.NameNotFoundException unlikely) { }
        android.widget.LinearLayout body=new android.widget.LinearLayout(this);
        body.setOrientation(android.widget.LinearLayout.VERTICAL);
        body.addView(Popup.text(this,"The Architect's Launcher",Type.HEADLINE,Md.PRIMARY));
        body.addView(Popup.text(this,"Version "+version,Type.BODY,Md.ON_SURFACE_VARIANT));
        body.addView(Popup.text(this,"\nDeveloped by HolagundiWorks\ngithub.com/HolagundiWorks",Type.TITLE,Md.ON_SURFACE));
        Popup.show(this,"ARLU",body,480,Popup.close("Close"));
    }

    private String asset(String name) {
        try (InputStream in = getAssets().open(name)) { return read(in); }
        catch (Exception e) { return ""; }
    }

    private JSONObject loadJson(String key, String file) {
        try { return new JSONObject(cache.getString(key, asset(file))); }
        catch (Exception e) { return null; }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] bytes = new byte[8192];
        int count;
        while ((count = in.read(bytes)) != -1) buffer.write(bytes, 0, count);
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String fetch(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", "ARLU/1.0");
        try (InputStream stream = connection.getInputStream()) { return read(stream); }
        finally { connection.disconnect(); }
    }

    private static String extractPanchangaDate(String html) {
        Matcher date = Pattern.compile("(?i)<input[^>]*name=[\"']pdate[\"'][^>]*value=[\"'](\\d{4}-\\d{2}-\\d{2})[\"']").matcher(html);
        return date.find() ? date.group(1) : "";
    }

    private static String[] parsePanchanga(String html, String expectedDate) {
        if (expectedDate.isEmpty() || !expectedDate.equals(extractPanchangaDate(html))) return null;
        Matcher paragraphs = Pattern.compile("(?is)<p(?:\\s[^>]*)?>(.*?)</p>").matcher(html);
        while (paragraphs.find()) {
            String body = paragraphs.group(1);
            if (!body.contains("Tithou") || !body.contains("Nakshatre")) continue;
            String[] lines = body.split("(?i)<br\\s*/?>");
            if (lines.length < 6) continue;
            for (int i = 0; i < lines.length; i++) {
                lines[i] = Html.fromHtml(lines[i], Html.FROM_HTML_MODE_LEGACY).toString().trim();
            }
            return lines;
        }
        return null;
    }

    private void refresh() {
        if (refreshing || executor.isShutdown()) return;
        refreshing = true;
        lastRefresh = System.currentTimeMillis();
        String today = LocalDate.now(HOSPET).toString();
        boolean refreshEvents = !today.equals(eventsDate);
        boolean refreshTransition=!today.equals(transitionDate);
        int rise=solarMinutes(LocalDate.parse(today))[0];
        executor.execute(() -> {
            JSONObject freshWeather = null, freshAir = null;
            String[] freshPanchanga = null;
            String page = null;
            String eventPage = null;
            PanchangaEvents freshEvents = null;
            try { freshWeather = new JSONObject(fetch(WEATHER_URL)); } catch (Exception ignored) { }
            try { freshAir = new JSONObject(fetch(AIR_URL)); } catch (Exception ignored) { }
            try {
                page = fetch(MATHA_URL + today);
                freshPanchanga = parsePanchanga(page, today);
            } catch (Exception ignored) { }
            if (refreshEvents) try {
                eventPage = fetch(EVENTS_URL);
                freshEvents = new PanchangaEvents(eventPage);
            } catch (Exception ignored) { }
            final JSONObject weatherResult = freshWeather, airResult = freshAir;
            final String[] panchangaResult = freshPanchanga;
            final String resultPage = page;
            final PanchangaEvents eventResult = freshEvents;
            final String resultEventPage = eventPage;
            handler.post(() -> {
                SharedPreferences.Editor edit = cache.edit();
                if (weatherResult != null && weatherResult.has("current")) {
                    weather = weatherResult;
                    edit.putString("weather", weather.toString());
                }
                if (airResult != null && airResult.has("current")) {
                    air = airResult;
                    edit.putString("air", air.toString());
                }
                if (panchangaResult != null) {
                    panchanga = panchangaResult;
                    panchangaDate = today;
                    edit.putString("panchanga", resultPage);
                }
                if (eventResult != null && eventResult.available()) {
                    events = eventResult;
                    eventsDate = today;
                    edit.putString("festival-page", resultEventPage).putString("festival-date", today);
                }
                edit.apply();
                online = weatherResult != null && airResult != null;
                refreshing = false;
                dashboard.invalidate();
            });
            if(refreshTransition) try {
                LocalDate day=LocalDate.parse(today);
                String lunar=new JSONObject(fetch(TithiTransition.url(day,301))).getString("result");
                String solar=new JSONObject(fetch(TithiTransition.url(day,10))).getString("result");
                TithiTransition.Result calculated=TithiTransition.calculate(lunar,solar,day,rise);
                if(calculated!=null) handler.post(() -> {
                    transition=calculated; transitionDate=today;
                    cache.edit().putString("transition-date",today).putInt("transition-number",calculated.number)
                        .putLong("transition-end",calculated.endMillis).apply();
                    dashboard.invalidate();
                });
            } catch(Exception failure) { android.util.Log.w("ARLU","Tithi ephemeris refresh failed",failure); }
            moon.refresh(Instant.now());
            handler.post(() -> dashboard.invalidate());
        });
    }

    private static JSONObject current(JSONObject data) {
        return data == null ? new JSONObject() : data.optJSONObject("current") == null ? new JSONObject() : data.optJSONObject("current");
    }

    private static boolean recent(JSONObject current, ZonedDateTime now, long maximumMinutes) {
        try {
            long age = java.time.Duration.between(LocalDateTime.parse(current.getString("time")).atZone(HOSPET), now).toMinutes();
            return age >= -60 && age <= maximumMinutes;
        } catch (Exception e) { return false; }
    }

    private static String weatherDescription(int code) {
        if (code == 0) return "Clear";
        if (code == 1) return "Mainly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 86) return "Showers";
        if (code >= 95) return "Thunderstorm";
        return "Unavailable";
    }

    private static String direction(double degrees) {
        String[] compass = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return compass[(int)Math.round(degrees / 45) % 8];
    }

    private static String quality(int aqi) {
        if (aqi <= 50) return "Good";
        if (aqi <= 100) return "Moderate";
        if (aqi <= 150) return "Unhealthy for sensitive groups";
        if (aqi <= 200) return "Unhealthy";
        if (aqi <= 300) return "Very unhealthy";
        return "Hazardous";
    }

    private int[] solarMinutes(LocalDate date) {
        try {
            JSONObject daily = weather.getJSONObject("daily");
            for (int i = 0; i < daily.getJSONArray("time").length(); i++) {
                if (!date.toString().equals(daily.getJSONArray("time").getString(i))) continue;
                LocalDateTime rise = LocalDateTime.parse(daily.getJSONArray("sunrise").getString(i));
                LocalDateTime set = LocalDateTime.parse(daily.getJSONArray("sunset").getString(i));
                return new int[]{rise.getHour() * 60 + rise.getMinute(), set.getHour() * 60 + set.getMinute()};
            }
        } catch (Exception ignored) { }
        // NOAA fractional-year approximation for Hospet, used when today's forecast is unavailable.
        double gamma = 2 * Math.PI / (date.isLeapYear() ? 366 : 365) * (date.getDayOfYear() - 1);
        double eq = 229.18 * (0.000075 + 0.001868 * Math.cos(gamma) - 0.032077 * Math.sin(gamma)
            - 0.014615 * Math.cos(2 * gamma) - 0.040849 * Math.sin(2 * gamma));
        double dec = 0.006918 - 0.399912 * Math.cos(gamma) + 0.070257 * Math.sin(gamma)
            - 0.006758 * Math.cos(2 * gamma) + 0.000907 * Math.sin(2 * gamma)
            - 0.002697 * Math.cos(3 * gamma) + 0.00148 * Math.sin(3 * gamma);
        double lat = Math.toRadians(15.26954);
        double hourAngle = Math.toDegrees(Math.acos(Math.cos(Math.toRadians(90.833)) / (Math.cos(lat) * Math.cos(dec)) - Math.tan(lat) * Math.tan(dec)));
        double noon = 720 - 4 * 76.38710 - eq + 330;
        return new int[]{(int)Math.round(noon - 4 * hourAngle), (int)Math.round(noon + 4 * hourAngle)};
    }

    private static String hhmm(int minutes) {
        return CLOCK_WITH_PERIOD.format(java.time.LocalTime.of(minutes/60,minutes%60));
    }

    private final class DashboardView extends View {
        private static final int BACKGROUND = Md.SURFACE;
        private static final int WHITE = Md.ON_SURFACE;
        private static final int SECONDARY = Md.ON_SURFACE_VARIANT; // Cool gray 30
        private static final int MUTED = Md.OUTLINE; // Cool gray 40
        private static final int BORDER = Md.OUTLINE_VARIANT; // Cool gray 70
        private static final int TRACK = Md.CONTAINER_HIGHEST; // Cool gray 80
        private static final int LAYER = Md.CONTAINER_HIGH;
        private static final int PRIMARY = Md.PRIMARY; // Purple 30
        private static final int PRIMARY_PRESSED = Md.PRIMARY; // Purple 40
        private static final int PURPLE_DARK = Md.PRIMARY_CONTAINER; // Purple 70
        private static final int INFO = Md.PRIMARY;
        private static final int HYDRATION_ACCENT = Md.PRIMARY; // Carbon cyan 40
        private static final int SUCCESS = Md.SUCCESS; // Green 30
        private static final int WEATHER_ACCENT = Md.WARNING; // Yellow 20
        private static final int WARNING = Md.WARNING;
        private static final int CAUTION = Md.CAUTION;
        private static final int ERROR = Md.ERROR; // Red 40
        private static final int APP_CONTROL = 1, ALERT_CONTROL = 2, TODAY_CONTROL = 3, SOLAR_CONTROL = 4, EVENT_CONTROL = 5, WIND_CONTROL = 6, HYDRATION_CONTROL = 7, HYDRATION_LOG_CONTROL = 8, WELLNESS_CONTROL = 9;
        private static final float WIDTH = 1440f, HEIGHT = 746f;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint skyMask = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect textBounds = new Rect();
        private boolean skyVisible;
        private boolean glassTheme;
        private int animationDelay;
        // Everything that holds still is kept as one GPU layer, so animation frames only draw what moves.
        private RenderNode still;
        private boolean stillDirty=true;
        private Runnable sunLayer;
        private Canvas frame;
        private final Runnable nextFrame=() -> super.invalidate();
        private final GlassDashboardTheme glass=new GlassDashboardTheme();
        private final Paint moonPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Typeface regular = plex(400);
        private final Typeface medium = plex(500);
        private final Typeface semibold = plex(600);
        private final Typeface bold = plex(700);
        private final Typeface mono = Md.font(400);
        private final Map<String, Drawable> icons = new HashMap<>();
        private final RectF appHit = new RectF(22, 22, 197, 94);
        private final RectF alertHit = new RectF(326, 109, 615, 375);
        private final RectF todayHit = new RectF(631, 390, 920, 724);
        private final PersonalData personal = new PersonalData(DashboardActivity.this);
        private final RectF solarHit = new RectF(22, 390, 615, 724);
        private final RectF eventHit = new RectF(935, 578, 1425, 724);
        private final RectF windHit = new RectF(22, 440, 290, 476);
        private final SunPathDiagram sunDiagram=new SunPathDiagram(regular);
        private float touchStartY;
        private int pressedControl;
        private int accessibilityFocus = View.NO_ID;
        private boolean solarScrubbing;
        private int solarPreviewMinute=-1, previousSolarPreview=-1;
        private LocalDate solarPreviewDate;

        DashboardView(Context context) {
            super(context);
            setBackgroundColor(BACKGROUND);
            ColorMatrix grayscale = new ColorMatrix(); grayscale.setSaturation(0);
            moonPaint.setColorFilter(new ColorMatrixColorFilter(grayscale));
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
        }

        private Typeface plex(int weight) {
            return Md.font(weight);
        }

        /** A Type size in this canvas's units, so it matches the same size on the other screens. */
        private float sp(float size) {
            return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,size,getResources().getDisplayMetrics())/scale();
        }
        private float scale() { return Math.min(getWidth()/WIDTH, getHeight()/HEIGHT); }
        private float offsetX() { return (getWidth()-WIDTH*scale())/2; }
        private float offsetY() { return (getHeight()-HEIGHT*scale())/2; }

        private RectF controlBounds(int id) {
            switch (id) {
                case APP_CONTROL: return appHit;
                case ALERT_CONTROL: return alertHit;
                case TODAY_CONTROL: return todayHit;
                case SOLAR_CONTROL: return solarHit;
                case EVENT_CONTROL: return eventHit;
                case WIND_CONTROL: return windHit;
                case HYDRATION_CONTROL:
                    if(!HydrationReminder.promptActive(getContext())) return new RectF();
                    float center=471;
                    return new RectF(center-145,22,center+145,94);
                case WELLNESS_CONTROL:
                    if(HydrationReminder.promptActive(getContext()) || WellnessReminder.prompt(getContext()).isEmpty()) return new RectF();
                    float wellnessCenter=471;
                    return new RectF(wellnessCenter-145,22,wellnessCenter+145,94);
                default: return new RectF();
            }
        }

        private int controlAt(float x, float y) {
            if(windHit.contains(x,y)) return WIND_CONTROL;
            for (int id=APP_CONTROL; id<=WELLNESS_CONTROL; id++) {
                if (controlBounds(id).contains(x,y)) return id;
            }
            return 0;
        }

        private void openLauncher() {
            launcherPanel.showApps();
        }

        private void showAlerts() {
            JSONObject aq = current(air);
            ZonedDateTime now = ZonedDateTime.now(HOSPET);
            String message = recent(aq, now, 180) && !aq.isNull("us_aqi") && aq.has("us_aqi")
                ? "US AQI " + aq.optInt("us_aqi") + " — " + quality(aq.optInt("us_aqi"))
                : "Air quality is unavailable.";
            message += "\n\nBattery: " + (battery >= 0 ? battery + "%" : "Unknown") + " · " + charging;
            String sources = "Weather and air quality: Open-Meteo / CAMS";
            sources += "\nPanchānga: Sri Raghavendra Swamy Matha\nMoon imagery: NASA SVS";
            sources += "\nConstellation lines: D3-Celestial / Olaf Frohn";
            sources += "\nAircraft: adsb.lol (ODbL 1.0) · " + flights.status();
            showMessage("Air quality and battery", message, sources);
        }

        private void showMessage(String title, String message, String sources) {
            Popup.show(DashboardActivity.this,title,Popup.columns(DashboardActivity.this,
                Popup.text(DashboardActivity.this,message,Type.TITLE,WHITE),
                Popup.text(DashboardActivity.this,sources,Type.BODY,SECONDARY)),660,Popup.close("Close"));
        }

        private void activate(int id) {
            switch (id) {
                case APP_CONTROL: openLauncher(); break;
                case ALERT_CONTROL: showAlerts(); break;
                case TODAY_CONTROL: launcherPanel.show(1); break;
                case SOLAR_CONTROL:
                    solarPreviewMinute=-1;
                    break;
                case EVENT_CONTROL:
                    LocalDate today = LocalDate.now(HOSPET);
                    String festival = events.today(today);
                    showMessage("Panchānga events", (festival == null ? "No festival listed today" : festival) + "\n\nNext: " + String.join("\n",events.upcoming(today,5)) , "Sri Raghavendra Swamy Matha\nTithi ending: estimated from NASA/JPL Horizons");
                    break;
                case WIND_CONTROL: showWindDetails(); break;
                case HYDRATION_CONTROL:
                    HydrationReminder.logGlass(getContext(),true);
                    if(accessibilityFocus==HYDRATION_CONTROL) accessibilityFocus=View.NO_ID;
                    break;
                case WELLNESS_CONTROL:
                    WellnessReminder.dismiss(getContext());
                    if(accessibilityFocus==WELLNESS_CONTROL) accessibilityFocus=View.NO_ID;
                    break;
                default: return;
            }
            invalidate();
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        }

        private void setSolarMinute(int minute) {
            LocalDate today=LocalDate.now(HOSPET);
            int[] solar=solarMinutes(today);
            solarPreviewMinute=Math.max(solar[0],Math.min(solar[1],minute));
            solarPreviewDate=today;
            invalidate();
        }

        private void updateSolarPreview(float x,float y) {
            int minute=sunDiagram.nearestMinute(x,y);
            if(minute>=0) setSolarMinute(minute);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float s = scale();
            if (s <= 0) return false;
            float x = (event.getX()-offsetX())/s, y = (event.getY()-offsetY())/s;
            int id = controlAt(x,y);
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN && id==SOLAR_CONTROL && y>400 && y<634) {
                solarScrubbing=true; previousSolarPreview=solarPreviewMinute;
                updateSolarPreview(x,y); return true;
            }
            if(solarScrubbing) {
                if(event.getActionMasked()==MotionEvent.ACTION_MOVE) updateSolarPreview(x,y);
                if(event.getActionMasked()==MotionEvent.ACTION_UP || event.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                    if(event.getActionMasked()==MotionEvent.ACTION_UP) updateSolarPreview(x,y);
                    else solarPreviewMinute=previousSolarPreview;
                    solarScrubbing=false; invalidate();
                    sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
                }
                return true;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchStartY = event.getY(); pressedControl = id; invalidate(); return true;
                case MotionEvent.ACTION_UP:
                    int previous = pressedControl; pressedControl = 0;
                    if (touchStartY-event.getY() > getHeight()*.17f) openLauncher();
                    else if (previous != 0 && previous == id) { activate(id); performClick(); }
                    invalidate(); return true;
                case MotionEvent.ACTION_CANCEL:
                    pressedControl = 0; invalidate(); return true;
                default: return true;
            }
        }

        @Override public boolean performClick() { super.performClick(); return true; }

        private String controlLabel(int id) {
            if (id == TODAY_CONTROL) return todayLabel();
            if (id == SOLAR_CONTROL) return solarPreviewMinute>=0?"Sun path preview at "+hhmm(solarPreviewMinute)+", tap to return to live":"Live sun path, adjust time to preview shadows";
            if (id == EVENT_CONTROL) return "Show Panchanga festival details";
            if (id == WIND_CONTROL) return "Show wind direction and 24-hour wind rose";
            if (id == HYDRATION_CONTROL) return "Drink water, tap to log one glass and dismiss the reminder";
            if (id == WELLNESS_CONTROL) return WellnessReminder.prompt(getContext())+", tap to dismiss reminder";
            return id == APP_CONTROL ? "Open launcher" : "Show dashboard alerts";
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.view.ViewGroup");
            ZonedDateTime now = ZonedDateTime.now(HOSPET);
            JSONObject weatherNow = current(weather), airNow = current(air);
            String summary = "Hospet, " + DAY.format(now) + ", " + CLOCK_WITH_PERIOD.format(now) + ", battery " + battery + " percent, " + charging;
            if (recent(weatherNow,now,120)) summary += ", " + Math.round(weatherNow.optDouble("temperature_2m")) + " degrees Celsius, " + weatherDescription(weatherNow.optInt("weather_code",-1));
            if (recent(airNow,now,180) && airNow.has("us_aqi") && !airNow.isNull("us_aqi")) summary += ", US AQI " + airNow.optInt("us_aqi");
            if (panchanga != null && panchangaDate.equals(now.toLocalDate().toString())) summary += ", Panchanga " + String.join(", ",panchanga);
            MoonDisplay.Snapshot lunar = moon.snapshot(now.toInstant());
            int[] solar = solarMinutes(now.toLocalDate());
            summary += ", sunrise " + hhmm(solar[0]) + ", sunset " + hhmm(solar[1]) + ", " + lunar.phase + ", " + lunar.illumination + " percent illuminated";
            info.setContentDescription(summary);
            for (int id=APP_CONTROL; id<=WIND_CONTROL; id++) info.addChild(this,id);
            if(HydrationReminder.promptActive(getContext())) info.addChild(this,HYDRATION_CONTROL);
            if(!controlBounds(WELLNESS_CONTROL).isEmpty()) info.addChild(this,WELLNESS_CONTROL);
        }

        @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            return new AccessibilityNodeProvider() {
                @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
                    if (id == View.NO_ID) {
                        AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(DashboardView.this);
                        onInitializeAccessibilityNodeInfo(host); return host;
                    }
                    if (id < APP_CONTROL || id > WELLNESS_CONTROL || controlBounds(id).isEmpty()) return null;
                    AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain();
                    info.setSource(DashboardView.this,id); info.setParent(DashboardView.this);
                    info.setPackageName(getPackageName()); info.setClassName("android.widget.Button");
                    info.setContentDescription(controlLabel(id)); info.setEnabled(true); info.setVisibleToUser(true);
                    info.setClickable(true); info.setFocusable(true); info.setAccessibilityFocused(accessibilityFocus == id);
                    info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
                    if(id==SOLAR_CONTROL) {
                        ZonedDateTime now=ZonedDateTime.now(HOSPET);
                        int[] solar=solarMinutes(now.toLocalDate());
                        int minute=solarPreviewMinute>=0?solarPreviewMinute:now.getHour()*60+now.getMinute();
                        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                            solar[0],solar[1],Math.max(solar[0],Math.min(solar[1],minute))));
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
                        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                    }
                    info.addAction(accessibilityFocus == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
                    RectF bounds = controlBounds(id); float s = scale();
                    Rect local = new Rect(Math.round(offsetX()+bounds.left*s),Math.round(offsetY()+bounds.top*s),Math.round(offsetX()+bounds.right*s),Math.round(offsetY()+bounds.bottom*s));
                    info.setBoundsInParent(local);
                    int[] location = new int[2]; getLocationOnScreen(location); local.offset(location[0],location[1]); info.setBoundsInScreen(local);
                    return info;
                }
                @Override public boolean performAction(int id, int action, Bundle arguments) {
                    if (id < APP_CONTROL || id > WELLNESS_CONTROL || controlBounds(id).isEmpty()) return false;
                    if (action == AccessibilityNodeInfo.ACTION_CLICK) { activate(id); return true; }
                    if(id==SOLAR_CONTROL && action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && arguments!=null) {
                        setSolarMinute(Math.round(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE))); return true;
                    }
                    if(id==SOLAR_CONTROL && (action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                        ZonedDateTime now=ZonedDateTime.now(HOSPET);
                        int minute=solarPreviewMinute>=0?solarPreviewMinute:now.getHour()*60+now.getMinute();
                        setSolarMinute(minute+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?15:-15)); return true;
                    }
                    if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS || action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
                        accessibilityFocus = action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS ? id : View.NO_ID;
                        invalidate(); return true;
                    }
                    return false;
                }
            };
        }

        private void text(Canvas c, String value, float x, float baseline, float size, int color, Typeface font) {
            paint.setTypeface(font); paint.setTextSize(size); paint.setColor(color); paint.setStyle(Paint.Style.FILL);
            if(skyVisible && !value.isEmpty()) {
                paint.getTextBounds(value,0,value.length(),textBounds);
                // Clear the full label, including the spaces and a small margin between the sky and glyphs.
                float left=x+Math.min(0,textBounds.left), top=baseline+textBounds.top;
                float right=x+Math.max(paint.measureText(value),textBounds.right), bottom=baseline+textBounds.bottom;
                clearSky(c,left,top,right,bottom);
            }
            c.drawText(value,x,baseline,paint);
        }

        private void clearSky(Canvas c,float left,float top,float right,float bottom) {
            if(!skyVisible) return;
            skyMask.setColor(BACKGROUND);
            c.drawRect(left-5,top-4,right+5,bottom+4,skyMask);
        }

        private void fit(Canvas c, String value, float x, float baseline, float size, float width, int color, Typeface font) {
            paint.setTypeface(font); paint.setTextSize(size);
            float measured = paint.measureText(value);
            if (measured > width) size *= width/measured;
            text(c,value,x,baseline,size,color,font);
        }

        private void centered(Canvas c, String value, float center, float baseline, float size, int color, Typeface font) {
            paint.setTypeface(font); paint.setTextSize(size);
            text(c,value,center-paint.measureText(value)/2,baseline,size,color,font);
        }

        private void centeredFit(Canvas c, String value, float center, float baseline, float size, float width, int color, Typeface font) {
            paint.setTypeface(font); paint.setTextSize(size);
            float measured = paint.measureText(value);
            if (measured > width) size *= width / measured;
            centered(c,value,center,baseline,size,color,font);
        }

        private void line(Canvas c, float x1, float y1, float x2, float y2, int color) {
            paint.setColor(color); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.4f);
            c.drawLine(x1,y1,x2,y2,paint); paint.setStyle(Paint.Style.FILL);
        }

        private void fill(Canvas c, float left, float top, float right, float bottom, int color) {
            paint.setColor(color); paint.setStyle(Paint.Style.FILL); c.drawRect(left,top,right,bottom,paint);
        }

        private void icon(Canvas c, String name, float x, float y, float size, int color) {
            Drawable drawable = icons.get(name);
            if (drawable == null) {
                int id = getResources().getIdentifier("carbon_"+name.replace('-','_'),"drawable",getPackageName());
                if (id == 0) return;
                drawable = getDrawable(id).mutate(); icons.put(name,drawable);
            }
            drawable.setTint(color);
            drawable.setBounds(Math.round(x),Math.round(y),Math.round(x+size),Math.round(y+size));
            drawable.draw(c);
        }

        /** A section title with its icon in front of it. */
        private void heading(Canvas c,String mark,String title,float x,float baseline) {
            icon(c,mark,x,baseline-23,26,INFO);
            text(c,title,x+35,baseline,sp(Type.TITLE),WHITE,semibold);
        }

        private int batteryColor() {
            if (charging.equals("Charging") || charging.equals("Full")) return SUCCESS;
            if (battery >= 0 && battery < 15) return ERROR;
            if (battery >= 0 && battery < 30) return WARNING;
            return WHITE;
        }

        private int aqiColor(int aqi) {
            if (aqi <= 50) return SUCCESS;
            if (aqi <= 100) return WARNING;
            if (aqi <= 150) return CAUTION;
            return ERROR;
        }


        private void header(Canvas c) {
            float baseline=67;
            text(c,"HOSPET / IST",47,baseline,sp(Type.HEADER),WHITE,semibold);
            String level=battery<0?"--":battery+"%";
            paint.setTypeface(medium); paint.setTextSize(sp(Type.HEADER));
            text(c,level,895-paint.measureText(level),baseline,sp(Type.HEADER),batteryColor(),medium);
            if(HydrationReminder.promptActive(getContext()))
                centered(c,"Drink water · +1 glass",471,baseline,sp(Type.HEADER),HYDRATION_ACCENT,semibold);
            else if(!WellnessReminder.prompt(getContext()).isEmpty())
                centered(c,WellnessReminder.prompt(getContext()),471,baseline,sp(Type.HEADER),SUCCESS,semibold);
        }

        private void moonHeader(Canvas c, MoonDisplay.Snapshot lunar) {
            float size=110, right=1400, top=42;
            clearSky(c,right-size,top,right,top+size);
            if(lunar.image!=null) {
                c.save();
                Path disk=new Path();
                disk.addCircle(right-size/2,top+size/2,size*.485f,Path.Direction.CW);
                c.clipPath(disk);
                c.drawBitmap(lunar.image,null,new RectF(right-size,top,right,top+size),moonPaint);
                c.restore();
            }
            else icon(c,"moon",right-size+22,top+22,size-44,MUTED);
            fit(c,lunar.phase,960,91,sp(Type.TITLE),310,WHITE,semibold);
            fit(c,(lunar.estimated?"~":"")+lunar.illumination+"% illuminated",960,122,sp(Type.BODY),310,SECONDARY,regular);
        }

        private void clockPanel(Canvas c, ZonedDateTime now) {
            text(c,now.format(DateTimeFormatter.ofPattern("EEEE",Locale.ENGLISH)),47,153,sp(Type.TITLE),WHITE,semibold);
            String half=MERIDIEM.format(now);
            paint.setTypeface(medium); paint.setTextSize(sp(Type.BODY));
            text(c,half,286-paint.measureText(half),153,sp(Type.BODY),SECONDARY,medium);
            // A digit's own side space would set the time in from the text above and below it.
            fit(c,CLOCK.format(now),42,276,105,244,WHITE,mono);
            fit(c,now.format(DateTimeFormatter.ofPattern("dd MMMM yyyy",Locale.ENGLISH)),47,350,sp(Type.BODY),239,WHITE,medium);
        }

        /** The next upcoming appointment, or null. */
        private PersonalData.Entry nextAppointment() {
            long now=System.currentTimeMillis();
            for(PersonalData.Entry entry:personal.appointments()) if(entry.time>=now) return entry;
            return null;
        }

        private String appointmentTime(PersonalData.Entry entry) {
            return DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH)
                .format(java.time.Instant.ofEpochMilli(entry.time).atZone(HOSPET));
        }

        /** A running timer shows its time left, otherwise today's finished sessions; then water. */
        private String progressLine() {
            PomodoroTimer.State state=PomodoroTimer.state(getContext());
            long seconds=(state.remaining+999)/1000;
            String focus=state.running
                ?(state.focus?"Focus ":"Break ")+String.format(Locale.ENGLISH,"%02d:%02d",seconds/60,seconds%60)
                :PomodoroTimer.completedToday(getContext())+" / 8 focus";
            return focus+" · "+HydrationReminder.glassesToday(getContext())+" / "+DashboardSettings.hydrationGoal(settings)+" water";
        }

        private String todayLabel() {
            PersonalData.Entry next=nextAppointment();
            int open=0;
            for(PersonalData.Entry task:personal.tasks()) if(!personal.done(task.id)) open++;
            return "Today: "+(next==null?"nothing scheduled":next.text+", "+appointmentTime(next))
                +", "+open+" open tasks, "+progressLine()+". Open Plan";
        }

        /** One line, cut with an ellipsis instead of shrinking. */
        private void clipped(Canvas c,String value,float x,float baseline,float size,float width,int color,Typeface font) {
            paint.setTypeface(font); paint.setTextSize(size);
            if(paint.measureText(value)>width)
                value=value.substring(0,paint.breakText(value,true,width-paint.measureText("…"),null))+"…";
            text(c,value,x,baseline,size,color,font);
        }

        private void todayPanel(Canvas c,ZonedDateTime now) {
            heading(c,"calendar","Today",656,434);
            PersonalData.Entry next=nextAppointment();
            if(next==null) clipped(c,"Nothing scheduled",656,480,sp(Type.BODY),239,MUTED,regular);
            else {
                clipped(c,next.text,656,480,sp(Type.BODY),239,WHITE,semibold);
                fit(c,appointmentTime(next),656,510,sp(Type.CAPTION),239,SECONDARY,regular);
            }
            text(c,"Tasks",656,556,sp(Type.CAPTION),MUTED,regular);
            float baseline=590;
            for(PersonalData.Entry task:personal.tasks()) {
                if(personal.done(task.id) || baseline>660) break;
                paint.setColor(SECONDARY); paint.setStrokeWidth(2); paint.setStyle(Paint.Style.STROKE);
                c.drawCircle(663,baseline-7,6,paint); paint.setStyle(Paint.Style.FILL);
                clipped(c,task.text,681,baseline,sp(Type.BODY),214,WHITE,medium);
                baseline+=32;
            }
            if(baseline==590) text(c,"Nothing open",656,baseline,sp(Type.BODY),MUTED,regular);
            fit(c,progressLine(),656,699,sp(Type.CAPTION),239,SECONDARY,medium);
        }

        private void weatherPanel(Canvas c, JSONObject current, ZonedDateTime now, boolean recent) {
            heading(c,"partly-cloudy","Weather",656,153);
            fit(c,dailyTemperatureRange(now.toLocalDate()),656,350,sp(Type.CAPTION),239,SECONDARY,regular);
            if(recent && current.has("temperature_2m") && !current.isNull("temperature_2m")) {
                fit(c,Math.round(current.optDouble("temperature_2m"))+"°C",656,228,sp(Type.DISPLAY),239,WHITE,semibold);
                fit(c,weatherDescription(current.optInt("weather_code",-1)),656,264,sp(Type.BODY),239,WHITE,regular);
                String humidity=current.isNull("relative_humidity_2m")?"--":Math.round(current.optDouble("relative_humidity_2m"))+"%";
                fit(c,"Humidity "+humidity+" · Rain "+rainChance(now),656,320,sp(Type.CAPTION),239,SECONDARY,regular);
            } else fit(c,"Weather unavailable",656,228,sp(Type.BODY),239,MUTED,regular);
        }

        private String dailyTemperatureRange(LocalDate date) {
            try {
                JSONObject daily=weather.getJSONObject("daily");
                JSONArray dates=daily.getJSONArray("time"), highs=daily.getJSONArray("temperature_2m_max"), lows=daily.getJSONArray("temperature_2m_min");
                for(int i=0;i<dates.length();i++) if(date.toString().equals(dates.getString(i))) {
                    if(highs.isNull(i) || lows.isNull(i)) break;
                    return "High "+Math.round(highs.getDouble(i))+"° · Low "+Math.round(lows.getDouble(i))+"°";
                }
            } catch(Exception ignored) { }
            return "High -- · Low --";
        }

        private String rainChance(ZonedDateTime now) {
            try {
                JSONObject hourly=weather.getJSONObject("hourly");
                JSONArray times=hourly.getJSONArray("time"), chances=hourly.getJSONArray("precipitation_probability");
                String hour=now.toLocalDateTime().withMinute(0).withSecond(0).withNano(0).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
                for(int i=0;i<times.length();i++) if(hour.equals(times.getString(i)) && !chances.isNull(i)) return chances.getInt(i)+"%";
            } catch(Exception ignored) { }
            return "--";
        }

        @Override public void invalidate() {
            stillDirty=true;
            super.invalidate();
        }

        private void solarPath(Canvas c, ZonedDateTime now,JSONObject currentWeather,boolean weatherRecent) {
            clearSky(c,22,438,615,682);
            int[] solar=solarMinutes(now.toLocalDate());
            if(!now.toLocalDate().equals(solarPreviewDate)) solarPreviewMinute=-1;
            int minute=solarPreviewMinute>=0?solarPreviewMinute:now.getHour()*60+now.getMinute();
            sunDiagram.prepare(now.toLocalDate(),solar[0],solar[1]);
            heading(c,"sun","Sun path · Wind",47,434);
            String time=(solarPreviewMinute>=0?"Preview · ":"Live · ")+hhmm(minute);
            paint.setTypeface(medium); paint.setTextSize(sp(Type.CAPTION));
            text(c,time,590-paint.measureText(time),434,sp(Type.CAPTION),solarPreviewMinute>=0?WARNING:SECONDARY,medium);
            double windDirection=windDirection(currentWeather,weatherRecent);
            double windSpeed=weatherRecent?currentWeather.optDouble("wind_speed_10m"):Double.NaN;
            double windTemperature=weatherRecent?currentWeather.optDouble("temperature_2m"):Double.NaN;
            // Only the airflow and what sits above it are drawn each frame, on top of the still layer.
            boolean windy=Double.isFinite(windDirection)&&Double.isFinite(windSpeed)&&windSpeed>0;
            int shownMinute=minute;
            sunDiagram.drawScene(c,minute);
            sunLayer=() -> {
                sunDiagram.drawMoving(frame,shownMinute,windDirection,windSpeed,windTemperature,android.os.SystemClock.elapsedRealtime());
                if(windy) animationDelay=60;
            };
            String wind=Double.isFinite(windDirection)&&Double.isFinite(windSpeed)
                ? (windSpeed==0?"Calm":String.format(Locale.ENGLISH,"From %s · %.0f km/h",direction(windDirection),windSpeed))
                : "Wind unavailable";
            fit(c,wind,47,464,sp(Type.CAPTION),245,Double.isFinite(windDirection)?WHITE:MUTED,medium);
            if(solarPreviewMinute>=0) centeredFit(c,sunDiagram.readout(minute),318,699,sp(Type.CAPTION),240,WARNING,medium);
            icon(c,"sunrise",47,682,20,MUTED);
            text(c,hhmm(solar[0]),73,699,sp(Type.CAPTION),WHITE,medium);
            String sunset=hhmm(solar[1]);
            paint.setTypeface(medium); paint.setTextSize(sp(Type.CAPTION));
            float sunsetX=590-paint.measureText(sunset);
            icon(c,"sunset",sunsetX-26,682,20,MUTED);
            text(c,sunset,sunsetX,699,sp(Type.CAPTION),WHITE,medium);
        }

        private double windDirection(JSONObject current,boolean recent) {
            double degrees=recent?current.optDouble("wind_direction_10m"):Double.NaN;
            return Double.isFinite(degrees) && degrees>=0 && degrees<=360?degrees%360:Double.NaN;
        }

        private void showWindDetails() {
            ZonedDateTime now=ZonedDateTime.now(HOSPET);
            JSONObject data=current(weather);
            boolean available=recent(data,now,120);
            double degrees=windDirection(data,available), speed=available?data.optDouble("wind_speed_10m"):Double.NaN;
            String label=Double.isFinite(degrees)&&Double.isFinite(speed)
                ?String.format(Locale.ENGLISH,"Wind from %s · %.0f km/h",direction(degrees),speed)
                :"Current wind unavailable";
            android.widget.TextView description=Popup.text(DashboardActivity.this,label+"\n\nA 3D potential-flow model guides the arrows around walls and roofs. Alternating wake eddies show turbulence downwind. Blue is below 25°C and red is 25°C or warmer, based on local air temperature.",Type.TITLE,WHITE);
            View rose=new View(DashboardActivity.this) {
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    windRose(canvas,now,degrees,getWidth()/2f,getHeight()/2f,Math.min(getWidth(),getHeight())*.36f);
                }
            };
            android.widget.LinearLayout panel=Popup.columns(DashboardActivity.this,description,rose);
            rose.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,dp(220),1));
            Popup.show(DashboardActivity.this,"Wind direction",panel,660,Popup.close("Close"));
        }

        private void windRose(Canvas c, ZonedDateTime now, double degrees,float cx,float cy,float r) {
            int[] frequency=new int[8];
            try {
                JSONObject hourly=weather.getJSONObject("hourly");
                JSONArray times=hourly.getJSONArray("time"), directions=hourly.getJSONArray("wind_direction_10m");
                for(int i=0;i<times.length();i++) {
                    ZonedDateTime hour=LocalDateTime.parse(times.getString(i)).atZone(HOSPET);
                    if(!hour.isAfter(now) && !hour.isBefore(now.minusHours(24)) && !directions.isNull(i)) frequency[(int)Math.round(directions.getDouble(i)/45)%8]++;
                }
            } catch(Exception ignored) { }
            int max=0; for(int count:frequency) max=Math.max(max,count);
            paint.setColor(BORDER); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.3f); c.drawCircle(cx,cy,r,paint);
            paint.setColor(TRACK); c.drawCircle(cx,cy,r/3,paint); c.drawCircle(cx,cy,2*r/3,paint);
            for(int i=0;i<8;i++) {
                double a=Math.toRadians(i*45-90);
                line(c,cx,cy,cx+r*(float)Math.cos(a),cy+r*(float)Math.sin(a),TRACK);
            }
            if(max>0) {
                paint.setColor(glassTheme?0xffa8a8a8:INFO);
                for(int i=0;i<8;i++) if(frequency[i]>0) {
                    float length=r*frequency[i]/max;
                    c.drawArc(cx-length,cy-length,cx+length,cy+length,i*45-110,40,true,paint);
                }
            }
            if (Double.isFinite(degrees)) {
                double angle=Math.toRadians(degrees-90);
                float dx=(float)Math.cos(angle),dy=(float)Math.sin(angle);
                Path arrow=new Path(); arrow.moveTo(cx+(r-2)*dx,cy+(r-2)*dy);
                arrow.lineTo(cx-8*dx-8*dy,cy-8*dy+8*dx);
                arrow.lineTo(cx+2*dx,cy+2*dy);
                arrow.lineTo(cx-8*dx+8*dy,cy-8*dy-8*dx); arrow.close();
                paint.setColor(WHITE); paint.setStyle(Paint.Style.FILL); c.drawPath(arrow,paint);
            }
            paint.setColor(MUTED); paint.setTypeface(medium); paint.setTextSize(sp(Type.CAPTION));
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText("W",cx-r-18,cy+7,paint); c.drawText("E",cx+r+18,cy+7,paint);
            c.drawText("N",cx,cy-r-9,paint); c.drawText("S",cx,cy+r+23,paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void aqiPanel(Canvas c, JSONObject aq, boolean airRecent) {
            heading(c,"windy","US AQI",351,153);
            if(airRecent && aq.has("us_aqi") && !aq.isNull("us_aqi")) {
                int number=(int)Math.round(aq.optDouble("us_aqi"));
                int color=aqiColor(number);
                text(c,String.valueOf(number),351,228,sp(Type.DISPLAY),color,semibold);
                if(number>100 && number<=150) {
                    text(c,"Unhealthy for",351,264,sp(Type.BODY),color,regular);
                    text(c,"sensitive groups",351,295,sp(Type.BODY),color,regular);
                } else fit(c,quality(number),351,264,sp(Type.BODY),239,color,regular);
            } else text(c,"Unavailable",351,228,sp(Type.BODY),MUTED,regular);
        }

        private String clean(String value) { return value.trim().replaceAll("[,\\s]+$", ""); }
        private String reform(String value) {
            return clean(value).replace("Parabhavasamvatsare","Parabhava Samvatsara")
                .replace("HemantaRutu","Hemanta Rutu").replace("MargashiraMase","Margashira Masa")
                .replaceAll("(?i)Shukla\\s*Pakshe?","Shukla Paksha").replaceAll("(?i)Krishna\\s*Pakshe?","Krishna Paksha");
        }

        private void panchangaCell(Canvas c, float x, float baseline, String label, String value) {
            text(c,label,x,baseline,sp(Type.CAPTION),MUTED,regular);
            fit(c,value,x,baseline+28,sp(Type.TITLE),210,WHITE,medium);
        }

        private int tithiNumber(String name) {
            switch(name.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z]", "")) {
                case "pratipada": case "prathipada": case "prathama": case "pratama": case "padyami": return 1;
                case "dwitiya": case "dwiteeya": case "dvitiya": case "dwithiya": case "vidiya": return 2;
                case "tritiya": case "trithiya": case "trutiya": case "truteeya": case "tadiya": return 3;
                case "chaturthi": case "chathurthi": case "chavithi": return 4;
                case "panchami": return 5;
                case "shashthi": case "shashti": case "shasti": case "sashti": return 6;
                case "saptami": case "sapthami": return 7;
                case "ashtami": case "astami": return 8;
                case "navami": return 9;
                case "dashami": case "dasami": return 10;
                case "ekadashi": case "ekadasi": return 11;
                case "dwadashi": case "dwadasi": case "dvadashi": return 12;
                case "trayodashi": case "trayodasi": return 13;
                case "chaturdashi": case "chaturdasi": case "chathurdashi": return 14;
                case "purnima": case "poornima": case "pournami": case "pournima": case "hunnime": case "amavasya": case "amavasye": return 15;
                default: return 0;
            }
        }

        private void panchangaPanel(Canvas c, ZonedDateTime now) {
            LocalDate today=now.toLocalDate();
            if(panchanga!=null && panchangaDate.equals(now.toLocalDate().toString())) {
                String tithi=clean(panchanga[3].replace(" Shubha Tithou","")), paksha=reform(panchanga[2]);
                int number=tithiNumber(tithi);
                String[] yearAndAyana=panchanga[0].split(",",2);
                String year=reform(yearAndAyana[0]).replaceAll("(?i)\\s*Samvatsar(?:e|a)\\b","");
                String ayana=yearAndAyana.length>1?reform(yearAndAyana[1]):"—";
                String[] season=panchanga[1].split(",",2);
                String masa=season.length>1?reform(season[1]).replaceAll("(?i)\\s*Mas(?:e|a)\\b",""):"—";
                String[] nakshatra=panchanga[4].split(",",2), yogakarana=panchanga[5].split(",",2);
                String nak=clean(nakshatra[nakshatra.length-1].replace(" Nakshatre",""));
                String yoga=clean(yogakarana[0].replace(" Yoge",""));
                String karana=yogakarana.length>1?clean(yogakarana[1].replace(" Karana","")):"—";
                String rutu=clean(season[0].replaceAll("(?i)\\s*Rutu",""));
                fit(c,tithi,960,238,sp(Type.HEADLINE),440,WHITE,semibold);
                fit(c,paksha+(number>0?" · "+number:""),960,270,sp(Type.BODY),250,SECONDARY,medium);
                int absolute=number+(paksha.toLowerCase(Locale.ENGLISH).contains("krishna")?15:0);
                if(number>0 && transitionDate.equals(today.toString()) && transition.number==absolute && transition.endMillis>0) {
                    String ending=(transition.endMillis>now.toInstant().toEpochMilli()?"Ends ~":"Ended ~")+CLOCK_WITH_PERIOD.format(Instant.ofEpochMilli(transition.endMillis).atZone(HOSPET));
                    paint.setTypeface(regular); paint.setTextSize(sp(Type.CAPTION)); text(c,ending,1400-paint.measureText(ending),270,sp(Type.CAPTION),SECONDARY,regular);
                }
                line(c,960,292,1400,292,BORDER);
                panchangaCell(c,960,322,"Nakshatra",nak);
                panchangaCell(c,1190,322,"Yoga",yoga);
                panchangaCell(c,960,390,"Karana",karana);
                panchangaCell(c,1190,390,"Rutu",rutu);
                fit(c,masa+" Masa · "+ayana,960,530,sp(Type.CAPTION),440,SECONDARY,regular);
                fit(c,year+" Samvatsara",960,557,sp(Type.CAPTION),440,MUTED,regular);
            } else {
                fit(c,"Today's Panchānga unavailable",960,238,sp(Type.TITLE),440,WHITE,medium);
            }
            paint.setStyle(Paint.Style.FILL); paint.setColor((WARNING&0x00ffffff)|0x24000000);
            c.drawRoundRect(960,442,1400,496,GlassDashboardTheme.RADIUS,GlassDashboardTheme.RADIUS,paint);
            text(c,"Rahu Kala",974,477,sp(Type.BODY),WARNING,medium);
            String rahu=rahuKala(today);
            paint.setTypeface(semibold); paint.setTextSize(sp(Type.TITLE));
            text(c,rahu,1386-paint.measureText(rahu),477,sp(Type.TITLE),WARNING,semibold);
            line(c,960,578,1400,578,BORDER);
            String festival=events.today(today);
            float line=614;
            if(festival!=null) { fit(c,festival,960,line,sp(Type.BODY),440,WHITE,semibold); line+=34; }
            int row=0; for(String upcoming:events.upcoming(today,festival!=null?2:3)) {
                fit(c,upcoming,960,line,sp(Type.BODY),440,row==0 && festival==null?WHITE:SECONDARY,regular); line+=34; row++;
            }
            if(row==0 && festival==null) fit(c,events.available()?"No festivals coming up":"Festival list unavailable",960,line,sp(Type.BODY),440,SECONDARY,regular);
        }

        private String rahuKala(LocalDate date) {
            int[] solar=solarMinutes(date);
            int[] periods={1,6,4,5,3,2,7};
            int period=periods[date.getDayOfWeek().getValue()-1];
            float length=(solar[1]-solar[0])/8f;
            return hhmm(Math.round(solar[0]+length*period))+" – "+hhmm(Math.round(solar[0]+length*(period+1)));
        }

        private void aircraftOverlay(Canvas c) {
            if(flights==null || !settings.getBoolean(DashboardSettings.AIRCRAFT,true)) return;
            long now=android.os.SystemClock.elapsedRealtime();
            boolean animated=false, visible=false;
            float unitsPerMile=HEIGHT/30f;
            for(FlightTracker.Track flight:flights.tracks()) {
                FlightMotion.Position position=flight.motion.positionAt(now);
                if(position==null) continue;
                animated=true;
                float x=WIDTH/2+(float)position.eastNm*unitsPerMile;
                float y=HEIGHT/2-(float)position.northNm*unitsPerMile;
                if(x<20 || x>WIDTH-20 || y<20 || y>HEIGHT-20) continue;
                visible=true;
                paint.setColor(BACKGROUND); paint.setStyle(Paint.Style.FILL); c.drawRoundRect(x-20,y-20,x+20,y+20,GlassDashboardTheme.RADIUS,GlassDashboardTheme.RADIUS,paint);
                paint.setColor(INFO); paint.setStrokeWidth(1.3f); paint.setStyle(Paint.Style.STROKE); c.drawRoundRect(x-20,y-20,x+20,y+20,GlassDashboardTheme.RADIUS,GlassDashboardTheme.RADIUS,paint);
                paint.setStyle(Paint.Style.FILL);
                c.save(); c.translate(x,y); c.rotate((float)flight.motion.trackDegrees);
                icon(c,"plane",-14,-14,28,INFO);
                c.restore();
                if(!flight.callsign.isEmpty() || !flight.details.isEmpty()) {
                    paint.setTypeface(medium); paint.setTextSize(sp(Type.CAPTION));
                    float width=paint.measureText(flight.callsign)+12;
                    paint.setTextSize(sp(Type.CAPTION)); width=Math.max(width,paint.measureText(flight.details)+12);
                    float labelX=Math.min(Math.max(x-width/2,3),WIDTH-width-3);
                    float labelY=y+65>HEIGHT?y-47:y+39;
                    fill(c,labelX,labelY-19,labelX+width,labelY+22,BACKGROUND);
                    centered(c,flight.callsign,labelX+width/2,labelY,sp(Type.CAPTION),INFO,medium);
                    centered(c,flight.details,labelX+width/2,labelY+22,sp(Type.CAPTION),SECONDARY,regular);
                }
            }
            if(visible) {
                boolean reminder=HydrationReminder.promptActive(getContext()) || !WellnessReminder.prompt(getContext()).isEmpty();
                float center=reminder?720:480;
                centered(c,"ADS-B · adsb.lol",center,46,sp(Type.CAPTION),MUTED,regular);
            }
            if(animated) animationDelay=40;
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            animationDelay=0;
            if(Build.VERSION.SDK_INT>=29 && c.isHardwareAccelerated()) {
                if(still==null) {
                    still=new RenderNode("Dashboard");
                    still.setUseCompositingLayer(true,null);
                }
                if(stillDirty || !still.hasDisplayList() || still.getWidth()!=getWidth() || still.getHeight()!=getHeight()) {
                    still.setPosition(0,0,getWidth(),getHeight());
                    Canvas recording=still.beginRecording();
                    drawStill(recording);
                    still.endRecording();
                    stillDirty=false;
                }
                c.drawRenderNode(still);
            } else drawStill(c);
            drawMoving(c);
            removeCallbacks(nextFrame);
            if(animationDelay>0 && isShown() && ((android.os.PowerManager)getSystemService(POWER_SERVICE)).isInteractive())
                postDelayed(nextFrame,animationDelay);
        }

        private void drawStill(Canvas c) {
            c.save(); c.translate(offsetX(),offsetY()); c.scale(scale(),scale());
            ZonedDateTime now=ZonedDateTime.now(HOSPET);
            JSONObject weatherNow=current(weather), aq=current(air);
            boolean weatherRecent=recent(weatherNow,now,120), airRecent=recent(aq,now,180);
            MoonDisplay.Snapshot lunar=moon.snapshot(now.toInstant());
            glassTheme=settings.getBoolean(DashboardSettings.GLASS_THEME,true);
            boolean constellations=settings.getBoolean(DashboardSettings.SKY,true);
            // Cards cover the sky, so no label needs the sky cleared from behind it.
            skyVisible=false;
            if(glassTheme) glass.draw(c,sky,now.toInstant(),constellations);
            else {
                if(constellations) sky.draw(c,now.toInstant(),WIDTH,HEIGHT);
                paint.setStyle(Paint.Style.FILL); paint.setColor(Md.CONTAINER);
                for(RectF card:GlassDashboardTheme.CARDS) c.drawRoundRect(card,GlassDashboardTheme.RADIUS,GlassDashboardTheme.RADIUS,paint);
            }
            header(c);
            moonHeader(c,lunar);
            clockPanel(c,now);
            aqiPanel(c,aq,airRecent);
            weatherPanel(c,weatherNow,now,weatherRecent);
            solarPath(c,now,weatherNow,weatherRecent);
            todayPanel(c,now);
            panchangaPanel(c,now);
            c.restore();
        }

        private void drawMoving(Canvas c) {
            c.save(); c.translate(offsetX(),offsetY()); c.scale(scale(),scale());
            if(sunLayer!=null) { frame=c; sunLayer.run(); }
            aircraftOverlay(c);
            if((accessibilityFocus==HYDRATION_CONTROL || accessibilityFocus==WELLNESS_CONTROL) &&
                controlBounds(accessibilityFocus).isEmpty()) accessibilityFocus=View.NO_ID;
            if(accessibilityFocus!=View.NO_ID) {
                paint.setColor(WHITE); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3);
                c.drawRoundRect(controlBounds(accessibilityFocus),GlassDashboardTheme.RADIUS,GlassDashboardTheme.RADIUS,paint); paint.setStyle(Paint.Style.FILL);
            }
            c.restore();
        }

    }
}
