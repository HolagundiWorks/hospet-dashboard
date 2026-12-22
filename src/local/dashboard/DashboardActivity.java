package local.dashboard;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.graphics.PathMeasure;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.View;
import android.view.MotionEvent;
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

public final class DashboardActivity extends Activity {
    private static final ZoneId HOSPET = ZoneId.of("Asia/Kolkata");
    private static final String WEATHER_URL = "https://api.open-meteo.com/v1/forecast?latitude=15.26954&longitude=76.38710&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m&daily=sunrise,sunset&hourly=wind_direction_10m,precipitation_probability&past_days=1&timezone=Asia%2FKolkata&forecast_days=2";
    private static final String AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=15.26954&longitude=76.38710&current=us_aqi,pm2_5&timezone=Asia%2FKolkata";
    private static final String MATHA_URL = "https://srsmatha.org/panchanga.php?pdate=";
    private static final String EVENTS_URL = "https://srsmatha.org/panchangadays.php";
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale.ENGLISH);
    private static final long REFRESH_MS = 15 * 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DashboardView dashboard;
    private LauncherPanel launcherPanel;
    private MoonDisplay moon;
    private FlightTracker flights;
    private SharedPreferences cache;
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
            if (System.currentTimeMillis() - lastRefresh >= REFRESH_MS) refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        cache = getSharedPreferences("dashboard-data", MODE_PRIVATE);
        weather = loadJson("weather", "weather.json");
        air = loadJson("air", "air.json");
        String cachedPage = cache.getString("panchanga", asset("panchanga.html"));
        String cachedDate = extractPanchangaDate(cachedPage);
        panchanga = parsePanchanga(cachedPage, cachedDate);
        panchangaDate = panchanga == null ? "" : cachedDate;
        events = new PanchangaEvents(cache.getString("festival-page", asset("panchangadays.html")));
        eventsDate = cache.getString("festival-date", "");
        moon = new MoonDisplay(this);
        dashboard = new DashboardView(this);
        flights = new FlightTracker(this, dashboard::invalidate);
        launcherPanel = new LauncherPanel(this,dashboard);
        setContentView(launcherPanel);
        immersive();
    }

    @Override protected void onResume() {
        super.onResume();
        if(launcherPanel!=null) launcherPanel.refreshApps();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(launcherPanel!=null) launcherPanel.closeDrawer();
    }

    @Override public void onBackPressed() {
        if(launcherPanel!=null) launcherPanel.closeDrawer();
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (System.currentTimeMillis() - lastRefresh >= REFRESH_MS) refresh();
        flights.start();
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
        connection.setRequestProperty("User-Agent", "Hospet Dashboard/1.0");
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
        return String.format(Locale.ENGLISH, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private final class DashboardView extends View {
        private static final int BACKGROUND = Color.BLACK;
        private static final int WHITE = 0xfff4f4f4;
        private static final int SECONDARY = 0xffc1c7cd; // Cool gray 30
        private static final int MUTED = 0xffa2a9b0; // Cool gray 40
        private static final int BORDER = 0xff4d5358; // Cool gray 70
        private static final int TRACK = 0xff343a3f; // Cool gray 80
        private static final int LAYER = 0xff262626;
        private static final int PRIMARY = 0xffd4bbff; // Purple 30
        private static final int PRIMARY_PRESSED = 0xffbe95ff; // Purple 40
        private static final int PURPLE_DARK = 0xff6929c4; // Purple 70
        private static final int INFO = 0xff4589ff;
        private static final int SUCCESS = 0xff6fdc8c; // Green 30
        private static final int WEATHER_ACCENT = 0xfffddc69; // Yellow 20
        private static final int WARNING = 0xfff1c21b;
        private static final int CAUTION = 0xffff832b;
        private static final int ERROR = 0xffff8389; // Red 40
        private static final int APP_CONTROL = 1, ALERT_CONTROL = 2, TIMER_CONTROL = 3, RESET_CONTROL = 4, SOLAR_CONTROL = 5, MOON_CONTROL = 6, EVENT_CONTROL = 7, WIND_CONTROL = 8;
        private static final float WIDTH = 1440f, HEIGHT = 680f;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint moonPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Typeface regular = plex(400);
        private final Typeface medium = plex(500);
        private final Typeface semibold = plex(600);
        private final Typeface bold = plex(700);
        private final Typeface mono = Typeface.createFromAsset(getAssets(), "IBMPlexMono-Regular.ttf");
        private final Map<String, Drawable> icons = new HashMap<>();
        private final RectF appHit = new RectF(20, 0, 197, 93);
        private final RectF alertHit = new RectF(1050, 100, 1400, 222);
        private final RectF timerHit = new RectF(266, 296, 440, 345);
        private final RectF resetHit = new RectF(190, 113, 515, 165);
        private final RectF solarHit = new RectF(704, 239, 1038, 363);
        private final RectF moonHit = new RectF(990, 376, 1408, 561);
        private final RectF eventHit = new RectF(504, 560, 975, 675);
        private final RectF windHit = new RectF(1050, 223, 1408, 363);
        private float touchStartY;
        private int pressedControl;
        private int accessibilityFocus = View.NO_ID;

        DashboardView(Context context) {
            super(context);
            setBackgroundColor(BACKGROUND);
            ColorMatrix grayscale = new ColorMatrix(); grayscale.setSaturation(0);
            moonPaint.setColorFilter(new ColorMatrixColorFilter(grayscale));
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
        }

        private Typeface plex(int weight) {
            return new Typeface.Builder(getAssets(), "IBMPlexSans.ttf")
                .setFontVariationSettings("'wdth' 100, 'wght' " + weight).build();
        }

        private float scale() { return Math.min(getWidth()/WIDTH, getHeight()/HEIGHT); }
        private float offsetX() { return (getWidth()-WIDTH*scale())/2; }
        private float offsetY() { return (getHeight()-HEIGHT*scale())/2; }

        private RectF controlBounds(int id) {
            switch (id) {
                case APP_CONTROL: return appHit;
                case ALERT_CONTROL: return alertHit;
                case TIMER_CONTROL: return timerHit;
                case RESET_CONTROL: return resetHit;
                case SOLAR_CONTROL: return solarHit;
                case MOON_CONTROL: return moonHit;
                case EVENT_CONTROL: return eventHit;
                case WIND_CONTROL: return windHit;
                default: return new RectF();
            }
        }

        private int controlAt(float x, float y) {
            for (int id=APP_CONTROL; id<=WIND_CONTROL; id++) {
                if (controlBounds(id).contains(x,y)) return id;
            }
            return 0;
        }

        private void openLauncher() {
            launcherPanel.openDrawer();
        }

        private void showAlerts() {
            JSONObject aq = current(air);
            ZonedDateTime now = ZonedDateTime.now(HOSPET);
            String message = recent(aq, now, 180) && !aq.isNull("us_aqi") && aq.has("us_aqi")
                ? "US AQI " + aq.optInt("us_aqi") + " — " + quality(aq.optInt("us_aqi"))
                : "Air quality is unavailable.";
            message += "\n\nBattery: " + (battery >= 0 ? battery + "%" : "Unknown") + " · " + charging;
            message += "\n\nWeather and air quality: Open-Meteo / CAMS";
            message += "\nPanchānga: Sri Raghavendra Swamy Matha\nMoon imagery: NASA SVS";
            message += "\nAircraft: adsb.lol (ODbL 1.0) · " + flights.status();
            showMessage("Air quality and battery", message);
        }

        private void showMessage(String title, String message) {
            AlertDialog dialog = new AlertDialog.Builder(DashboardActivity.this).setTitle(title).setMessage(message)
                .setPositiveButton("Close", (closed, which) -> immersive()).create();
            dialog.show();
            if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(LAYER));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(PRIMARY);
            android.widget.TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) messageView.setTextColor(WHITE);
        }

        private void showMoon(MoonDisplay.Snapshot lunar) {
            if (lunar.image == null) {
                showMessage("Moon", lunar.phase + "\n" + lunar.illumination + "% illuminated\n" + lunar.source);
                return;
            }
            android.widget.ImageView image = new android.widget.ImageView(DashboardActivity.this);
            image.setImageBitmap(lunar.image);
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            image.setMaxHeight((int)(getHeight()*.36f)); image.setAdjustViewBounds(true);
            ColorMatrix grayscale = new ColorMatrix(); grayscale.setSaturation(0);
            image.setColorFilter(new ColorMatrixColorFilter(grayscale));
            AlertDialog dialog = new AlertDialog.Builder(DashboardActivity.this)
                .setTitle(lunar.phase + " · " + lunar.illumination + "%")
                .setView(image).setMessage(lunar.source)
                .setPositiveButton("Close", (closed, which) -> immersive()).create();
            dialog.show();
            if(dialog.getWindow()!=null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(LAYER));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(INFO);
        }

        private void activate(int id) {
            switch (id) {
                case APP_CONTROL: openLauncher(); break;
                case ALERT_CONTROL: showAlerts(); break;
                case TIMER_CONTROL: PomodoroTimer.toggle(getContext()); break;
                case RESET_CONTROL: PomodoroTimer.reset(getContext()); break;
                case SOLAR_CONTROL:
                    int[] solar=solarMinutes(LocalDate.now(HOSPET));
                    showMessage("Sun path", "Sunrise  " + hhmm(solar[0]) + "\nSunset  " + hhmm(solar[1]) + "\nHospet / IST");
                    break;
                case MOON_CONTROL:
                    MoonDisplay.Snapshot lunar=moon.snapshot(Instant.now());
                    showMoon(lunar);
                    break;
                case EVENT_CONTROL:
                    LocalDate today = LocalDate.now(HOSPET);
                    String festival = events.today(today);
                    showMessage("Panchānga events", (festival == null ? "No festival listed today" : festival) + "\n\nNext: " + events.next(today) + "\n\nSri Raghavendra Swamy Matha");
                    break;
                case WIND_CONTROL:
                    JSONObject currentWeather=current(weather);
                    String wind=recent(currentWeather,ZonedDateTime.now(HOSPET),120) && !currentWeather.isNull("wind_direction_10m") && !currentWeather.isNull("wind_speed_10m")
                        ? String.format(Locale.ENGLISH,"%s · %.0f km/h",direction(currentWeather.optDouble("wind_direction_10m")),currentWeather.optDouble("wind_speed_10m")) : "Current wind unavailable";
                    showMessage("Wind rose",wind+"\n\nBlue sectors show the relative frequency of wind from each direction over the past 24 hours. The white marker indicates the current direction.\n\nOpen-Meteo");
                    break;
                default: return;
            }
            invalidate();
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float s = scale();
            if (s <= 0) return false;
            float x = (event.getX()-offsetX())/s, y = (event.getY()-offsetY())/s;
            int id = controlAt(x,y);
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
            if (id == TIMER_CONTROL) return PomodoroTimer.state(getContext()).running ? "Pause Pomodoro" : "Start Pomodoro";
            if (id == RESET_CONTROL) return "Reset Pomodoro";
            if (id == SOLAR_CONTROL) return "Show sunrise and sunset";
            if (id == MOON_CONTROL) return "Show Moon phase and illumination";
            if (id == EVENT_CONTROL) return "Show Panchanga festival details";
            if (id == WIND_CONTROL) return "Show wind rose details";
            return id == APP_CONTROL ? "Open launcher" : "Show dashboard alerts";
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.view.ViewGroup");
            ZonedDateTime now = ZonedDateTime.now(HOSPET);
            JSONObject weatherNow = current(weather), airNow = current(air);
            String summary = "Hospet, " + DAY.format(now) + ", " + CLOCK.format(now) + ", battery " + battery + " percent, " + charging;
            if (recent(weatherNow,now,120)) summary += ", " + Math.round(weatherNow.optDouble("temperature_2m")) + " degrees Celsius, " + weatherDescription(weatherNow.optInt("weather_code",-1));
            if (recent(airNow,now,180) && airNow.has("us_aqi") && !airNow.isNull("us_aqi")) summary += ", US AQI " + airNow.optInt("us_aqi");
            if (panchanga != null && panchangaDate.equals(now.toLocalDate().toString())) summary += ", Panchanga " + String.join(", ",panchanga);
            MoonDisplay.Snapshot lunar = moon.snapshot(now.toInstant());
            int[] solar = solarMinutes(now.toLocalDate());
            summary += ", sunrise " + hhmm(solar[0]) + ", sunset " + hhmm(solar[1]) + ", " + lunar.phase + ", " + lunar.illumination + " percent illuminated";
            summary += ", Daily focus " + PomodoroTimer.completedToday(getContext()) + " of 8 sessions";
            info.setContentDescription(summary);
            for (int id=APP_CONTROL; id<=WIND_CONTROL; id++) info.addChild(this,id);
        }

        @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            return new AccessibilityNodeProvider() {
                @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
                    if (id == View.NO_ID) {
                        AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(DashboardView.this);
                        onInitializeAccessibilityNodeInfo(host); return host;
                    }
                    if (id < APP_CONTROL || id > WIND_CONTROL) return null;
                    AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain();
                    info.setSource(DashboardView.this,id); info.setParent(DashboardView.this);
                    info.setPackageName(getPackageName()); info.setClassName("android.widget.Button");
                    info.setContentDescription(controlLabel(id)); info.setEnabled(true); info.setVisibleToUser(true);
                    info.setClickable(true); info.setFocusable(true); info.setAccessibilityFocused(accessibilityFocus == id);
                    info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
                    info.addAction(accessibilityFocus == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
                    RectF bounds = controlBounds(id); float s = scale();
                    Rect local = new Rect(Math.round(offsetX()+bounds.left*s),Math.round(offsetY()+bounds.top*s),Math.round(offsetX()+bounds.right*s),Math.round(offsetY()+bounds.bottom*s));
                    info.setBoundsInParent(local);
                    int[] location = new int[2]; getLocationOnScreen(location); local.offset(location[0],location[1]); info.setBoundsInScreen(local);
                    return info;
                }
                @Override public boolean performAction(int id, int action, Bundle arguments) {
                    if (id < APP_CONTROL || id > WIND_CONTROL) return false;
                    if (action == AccessibilityNodeInfo.ACTION_CLICK) { activate(id); return true; }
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
            c.drawText(value,x,baseline,paint);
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
            text(c,"HOSPET / IST",32,39,23,WHITE,semibold);
            String level=battery<0?"--":battery+"%";
            paint.setTypeface(medium); paint.setTextSize(23);
            text(c,level,1408-paint.measureText(level),39,23,batteryColor(),medium);
            line(c,32,64,1408,64,BORDER);
        }

        private void focusClock(Canvas c, ZonedDateTime now, PomodoroTimer.State state) {
            float left=45, top=91, right=665, bottom=351, radius=(bottom-top)/2;
            RectF capsule=new RectF(left,top,right,bottom);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(6); paint.setColor(LAYER);
            c.drawRoundRect(capsule,radius,radius,paint);
            Path outline=new Path();
            outline.moveTo((left+right)/2,top);
            outline.lineTo(right-radius,top);
            outline.arcTo(right-2*radius,top,right,bottom,-90,180,false);
            outline.lineTo(left+radius,bottom);
            outline.arcTo(left,top,left+2*radius,bottom,90,180,false);
            outline.lineTo((left+right)/2,top);
            PathMeasure measure=new PathMeasure(outline,false);
            long duration=state.focus?PomodoroTimer.FOCUS:PomodoroTimer.BREAK;
            float progress=Math.min(1f,state.remaining/(float)duration);
            Path segment=new Path();
            measure.getSegment(0,measure.getLength()*progress,segment,true);
            paint.setColor(INFO); c.drawPath(segment,paint); paint.setStyle(Paint.Style.FILL);
            long seconds=(state.remaining+999)/1000;
            String timer=String.format(Locale.ENGLISH,"%s · %02d:%02d",state.focus?"FOCUS":"BREAK",seconds/60,seconds%60);
            centered(c,timer,355,150,23,MUTED,mono);
            centered(c,CLOCK.format(now),355,245,113,WHITE,mono);
            centered(c,now.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy",Locale.ENGLISH)).toUpperCase(Locale.ENGLISH),355,287,22,WHITE,medium);
            icon(c,state.running?"pause--filled":"play--filled--alt",340,303,32,INFO);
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

        private void solarPath(Canvas c, ZonedDateTime now) {
            int[] solar=solarMinutes(now.toLocalDate());
            float left=724, right=1016, bottom=312, height=50;
            text(c,"Sun path",724,248,19,SECONDARY,regular);
            Path curve=new Path(); curve.moveTo(left,bottom);
            for(int i=1;i<=40;i++) {
                float t=i/40f;
                curve.lineTo(left+(right-left)*t,bottom-height*(float)Math.sin(Math.PI*t));
            }
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2); paint.setColor(INFO);
            c.drawPath(curve,paint); paint.setStyle(Paint.Style.FILL);
            line(c,left,bottom,right,bottom,TRACK);
            int minute=now.getHour()*60+now.getMinute();
            if(minute>=solar[0] && minute<=solar[1]) {
                float t=(minute-solar[0])/(float)(solar[1]-solar[0]);
                paint.setColor(WARNING); c.drawCircle(left+(right-left)*t,bottom-height*(float)Math.sin(Math.PI*t),5,paint);
            }
            icon(c,"sunrise",left,325,18,MUTED);
            text(c,hhmm(solar[0]),left+24,341,19,WHITE,mono);
            icon(c,"sunset",right-83,325,18,MUTED);
            text(c,hhmm(solar[1]),right-59,341,19,WHITE,mono);
        }

        private void weatherPanel(Canvas c, JSONObject current, ZonedDateTime now, boolean recent) {
            line(c,700,108,700,348,BORDER);
            if(recent && current.has("temperature_2m") && !current.isNull("temperature_2m")) {
                text(c,Math.round(current.optDouble("temperature_2m"))+"°C",724,157,52,WHITE,semibold);
                fit(c,weatherDescription(current.optInt("weather_code",-1)),724,188,22,306,WHITE,regular);
                String humidity=current.isNull("relative_humidity_2m")?"--":Math.round(current.optDouble("relative_humidity_2m"))+"%";
                fit(c,"Humidity "+humidity+" · Rain "+rainChance(now),724,216,20,304,WHITE,regular);
            } else text(c,"Weather unavailable",724,157,25,MUTED,regular);
            line(c,724,230,1016,230,BORDER);
            solarPath(c,now);
        }

        private void windRose(Canvas c, ZonedDateTime now, double degrees) {
            float cx=1320,cy=284,r=45;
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
            for(int i=0;i<8;i++) {
                double a=Math.toRadians(i*45-90);
                line(c,cx,cy,cx+r*(float)Math.cos(a),cy+r*(float)Math.sin(a),TRACK);
            }
            if(max>0) {
                paint.setColor(INFO);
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
            text(c,"W",cx-r-24,cy+6,15,MUTED,medium); text(c,"E",cx+r+12,cy+6,15,MUTED,medium);
            centered(c,"N",cx,cy-r-9,15,MUTED,medium); centered(c,"S",cx,cy+r+19,15,MUTED,medium);
        }

        private void aqiPanel(Canvas c, JSONObject aq, JSONObject current, ZonedDateTime now, boolean airRecent, boolean weatherRecent) {
            line(c,1040,108,1040,348,BORDER);
            text(c,"US AQI",1065,128,22,WHITE,regular);
            if(airRecent && aq.has("us_aqi") && !aq.isNull("us_aqi")) {
                int number=(int)Math.round(aq.optDouble("us_aqi"));
                int color=aqiColor(number);
                text(c,String.valueOf(number),1065,172,43,color,semibold);
                fit(c,quality(number),1065,201,21,328,color,regular);
            } else text(c,"Unavailable",1065,172,25,MUTED,regular);
            text(c,"Wind",1065,257,22,SECONDARY,regular);
            if(weatherRecent && current.has("wind_direction_10m") && !current.isNull("wind_direction_10m") && !current.isNull("wind_speed_10m")) {
                double degrees=current.optDouble("wind_direction_10m");
                fit(c,String.format(Locale.ENGLISH,"%s %.0f km/h",direction(degrees),current.optDouble("wind_speed_10m")),1065,287,26,172,WHITE,medium);
                windRose(c,now,degrees);
            } else {
                text(c,"Unavailable",1065,286,22,MUTED,regular);
                windRose(c,now,Double.NaN);
            }
        }

        private String clean(String value) { return value.trim().replaceAll("[,\\s]+$", ""); }
        private String reform(String value) {
            return clean(value).replace("Parabhavasamvatsare","Parabhava Samvatsara")
                .replace("HemantaRutu","Hemanta Rutu").replace("MargashiraMase","Margashira Masa")
                .replaceAll("(?i)Shukla\\s*Pakshe?","Shukla Paksha").replaceAll("(?i)Krishna\\s*Pakshe?","Krishna Paksha");
        }

        private void panchangaField(Canvas c, float x, String label, String value) {
            text(c,label,x,489,22,WHITE,regular);
            fit(c,value,x,518,24,215,WHITE,semibold);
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

        private void panchangaPanel(Canvas c, ZonedDateTime now, MoonDisplay.Snapshot lunar) {
            if(lunar.image!=null) c.drawBitmap(lunar.image,null,new RectF(1004,398,1144,538),moonPaint);
            else icon(c,"moon",1026,420,96,MUTED);
            String moonTitle="Paksha unavailable";
            if(panchanga!=null && panchangaDate.equals(now.toLocalDate().toString())) {
                String tithi=clean(panchanga[3].replace(" Shubha Tithou","")), paksha=reform(panchanga[2]);
                int number=tithiNumber(tithi);
                moonTitle=paksha+(number>0?" · "+number:"");
                fit(c,tithi,32,419,36,286,WHITE,semibold);
                String yearAndAyana=reform(panchanga[0]).replaceAll("(?i)\\s*Samvatsare\\b"," Samvatsara")
                    .replaceAll("\\s*,\\s*"," · ");
                String[] season=panchanga[1].split(",",2);
                String masa=season.length>1?reform(season[1]).replaceAll("(?i)\\s*Mase\\b"," Masa"):"";
                String calendar=yearAndAyana+(masa.isEmpty()?"":" · "+masa);
                fit(c,calendar,32,452,22,938,SECONDARY,regular);
                String[] nakshatra=panchanga[4].split(",",2), yogakarana=panchanga[5].split(",",2);
                String nak=clean(nakshatra[nakshatra.length-1].replace(" Nakshatre",""));
                String yoga=clean(yogakarana[0].replace(" Yoge",""));
                String karana=yogakarana.length>1?clean(yogakarana[1].replace(" Karana","")):"—";
                String rutu=clean(season[0].replaceAll("(?i)\\s*Rutu",""));
                panchangaField(c,32,"Nakshatra",nak);
                panchangaField(c,266,"Yoga",yoga);
                panchangaField(c,500,"Karana",karana);
                panchangaField(c,734,"Rutu",rutu);
            } else {
                text(c,"Today's Panchānga unavailable",32,435,32,WHITE,medium);
            }
            fit(c,moonTitle,1162,448,24,246,WHITE,semibold);
            fit(c,lunar.phase,1162,479,21,246,SECONDARY,regular);
            fit(c,(lunar.estimated?"~":"")+lunar.illumination+"% illuminated",1162,506,20,246,SECONDARY,regular);
        }

        private String rahuKala(LocalDate date) {
            int[] solar=solarMinutes(date);
            int[] periods={1,6,4,5,3,2,7};
            int period=periods[date.getDayOfWeek().getValue()-1];
            float length=(solar[1]-solar[0])/8f;
            return hhmm(Math.round(solar[0]+length*period))+" – "+hhmm(Math.round(solar[0]+length*(period+1)));
        }

        private void dailySummary(Canvas c, ZonedDateTime now) {
            LocalDate today=now.toLocalDate();
            text(c,"Rahu Kala",32,598,22,WHITE,regular);
            text(c,rahuKala(today),32,628,24,WARNING,medium);
            String festival=events.today(today);
            if(festival!=null) fit(c,festival,506,614,24,450,WHITE,medium);
            else {
                text(c,events.available()?"No festival listed today":"Festival list unavailable",506,598,20,MUTED,regular);
                if(events.available()) fit(c,"Next: "+events.next(today),506,628,21,450,WHITE,medium);
            }
            int completed=PomodoroTimer.completedToday(getContext());
            text(c,"Daily focus",1000,598,22,WHITE,regular);
            text(c,completed+" / 8 sessions",1000,628,24,WHITE,medium);
            for(int i=0;i<8;i++) fill(c,1000+i*51,647,1046+i*51,653,i<completed?INFO:LAYER);
        }

        private void aircraftOverlay(Canvas c) {
            if(flights==null) return;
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
                paint.setColor(BACKGROUND); paint.setStyle(Paint.Style.FILL); c.drawCircle(x,y,20,paint);
                paint.setColor(INFO); paint.setStrokeWidth(1.3f); paint.setStyle(Paint.Style.STROKE); c.drawCircle(x,y,20,paint);
                paint.setStyle(Paint.Style.FILL);
                c.save(); c.translate(x,y); c.rotate((float)flight.motion.trackDegrees);
                icon(c,"plane",-14,-14,28,INFO);
                c.restore();
                if(!flight.callsign.isEmpty()) {
                    paint.setTypeface(medium); paint.setTextSize(16);
                    float width=paint.measureText(flight.callsign)+12;
                    float labelX=Math.min(Math.max(x-width/2,3),WIDTH-width-3);
                    float labelY=y+42>HEIGHT?y-28:y+40;
                    fill(c,labelX,labelY-19,labelX+width,labelY+3,BACKGROUND);
                    centered(c,flight.callsign,labelX+width/2,labelY,16,INFO,medium);
                }
            }
            if(visible) centered(c,"ADS-B · adsb.lol",720,39,16,MUTED,regular);
            if(animated && isShown() && ((android.os.PowerManager)getSystemService(POWER_SERVICE)).isInteractive()) postInvalidateDelayed(40);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            c.save(); c.translate(offsetX(),offsetY()); c.scale(scale(),scale());
            ZonedDateTime now=ZonedDateTime.now(HOSPET);
            JSONObject weatherNow=current(weather), aq=current(air);
            boolean weatherRecent=recent(weatherNow,now,120), airRecent=recent(aq,now,180);
            MoonDisplay.Snapshot lunar=moon.snapshot(now.toInstant());
            PomodoroTimer.State state=PomodoroTimer.state(getContext());
            header(c);
            focusClock(c,now,state);
            weatherPanel(c,weatherNow,now,weatherRecent);
            aqiPanel(c,aq,weatherNow,now,airRecent,weatherRecent);
            line(c,32,374,1408,374,BORDER);
            panchangaPanel(c,now,lunar);
            line(c,32,563,1408,563,BORDER);
            dailySummary(c,now);
            aircraftOverlay(c);
            if(accessibilityFocus!=View.NO_ID) {
                paint.setColor(WHITE); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3);
                c.drawRect(controlBounds(accessibilityFocus),paint); paint.setStyle(Paint.Style.FILL);
            }
            c.restore();
        }

    }
}
