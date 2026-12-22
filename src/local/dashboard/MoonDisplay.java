package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Locale;

final class MoonDisplay {
    private static final String CDN = "https://assets.science.nasa.gov/content/dam/science/cds/svs/a000000/";
    private static final String[] NAMES = {"New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent"};
    private static final double SYNODIC_DAYS = 29.530588853;
    private final Context app;
    private final SharedPreferences preferences;
    private final File cachedImage;
    private final byte[] metadata2026, metadata2027;
    private final Bitmap[] representative = new Bitmap[8];
    private volatile Frame live;

    private static final class Frame {
        final long hour;
        final Bitmap bitmap;
        Frame(long hour, Bitmap bitmap) { this.hour = hour; this.bitmap = bitmap; }
    }

    static final class Snapshot {
        final Bitmap image;
        final String phase, source;
        final int illumination;
        final boolean estimated;
        Snapshot(Bitmap image, String phase, String source, int illumination, boolean estimated) {
            this.image = image; this.phase = phase; this.source = source;
            this.illumination = illumination; this.estimated = estimated;
        }
    }

    MoonDisplay(Context context) {
        app = context.getApplicationContext();
        preferences = app.getSharedPreferences("moon-display", Context.MODE_PRIVATE);
        cachedImage = new File(app.getFilesDir(), "moon-hour.jpg");
        metadata2026 = assetBytes("moon-metadata-2026.bin");
        metadata2027 = assetBytes("moon-metadata-2027.bin");
        long savedHour = preferences.getLong("hour", -1);
        if (savedHour >= 0 && cachedImage.isFile()) {
            Bitmap image = BitmapFactory.decodeFile(cachedImage.getAbsolutePath(), imageOptions());
            if (image != null) live = new Frame(savedHour, image);
        }
        if (live == null) {
            try {
                JSONObject seed = new JSONObject(new String(assetBytes("moon-current.json"), StandardCharsets.UTF_8));
                long hour = OffsetDateTime.parse(seed.getString("hour")).toEpochSecond()/3600;
                Bitmap image = assetImage("moon-current.jpg");
                if (image != null) live = new Frame(hour, image);
            } catch (Exception ignored) { }
        }
    }

    private static BitmapFactory.Options imageOptions() {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 2;
        return options;
    }

    private byte[] assetBytes(String file) {
        try (InputStream in = app.getAssets().open(file)) { return read(in); }
        catch (Exception e) { return new byte[0]; }
    }

    private Bitmap assetImage(String file) {
        try (InputStream in = app.getAssets().open(file)) { return BitmapFactory.decodeStream(in, null, imageOptions()); }
        catch (Exception e) { return null; }
    }

    private static byte[] read(InputStream in) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int size;
        while ((size = in.read(buffer)) != -1) {
            output.write(buffer,0,size);
            if (output.size() > 2_000_000) throw new IllegalStateException("Moon resource too large");
        }
        return output.toByteArray();
    }

    private static int index(ZonedDateTime utc) {
        return (utc.getDayOfYear()-1)*24+utc.getHour();
    }

    private static double approximatePhase(Instant now) {
        double days = (now.toEpochMilli()-Instant.parse("2000-01-06T18:14:00Z").toEpochMilli())/86_400_000.0;
        double cycles = days/SYNODIC_DAYS;
        return cycles-Math.floor(cycles);
    }

    Snapshot snapshot(Instant now) {
        ZonedDateTime utc = now.atZone(ZoneOffset.UTC);
        byte[] metadata = utc.getYear() == 2026 ? metadata2026 : utc.getYear() == 2027 ? metadata2027 : null;
        int offset = index(utc)*4;
        boolean estimated = metadata == null || offset+4 > metadata.length;
        double phase = approximatePhase(now);
        int illumination = (int)Math.round((1-Math.cos(2*Math.PI*phase))*50);
        if (!estimated) {
            ByteBuffer entry = ByteBuffer.wrap(metadata,offset,4).order(ByteOrder.LITTLE_ENDIAN);
            illumination = (int)Math.round(Short.toUnsignedInt(entry.getShort())/100.0);
            phase = Short.toUnsignedInt(entry.getShort())/100.0/SYNODIC_DAYS;
        }
        phase -= Math.floor(phase);
        boolean waxing = phase < 0.5;
        int stage;
        if (illumination <= 1) stage = 0;
        else if (illumination >= 99) stage = 4;
        else if (illumination >= 48 && illumination <= 52) stage = waxing ? 2 : 6;
        else if (illumination < 50) stage = waxing ? 1 : 7;
        else stage = waxing ? 3 : 5;
        Frame current = live;
        long hour = now.getEpochSecond()/3600;
        if (current != null && Math.abs(hour-current.hour) <= 6) {
            return new Snapshot(current.bitmap, NAMES[stage], current.hour == hour ? "NASA SVS" : "NASA SVS · cached", illumination, estimated);
        }
        int imageStage = (int)Math.floor(phase*8+.5)%8;
        if (representative[imageStage] == null) representative[imageStage] = assetImage("moon-phase-"+imageStage+".jpg");
        return new Snapshot(representative[imageStage], NAMES[stage], "NASA SVS · representative", illumination, estimated);
    }

    void refresh(Instant now) {
        ZonedDateTime utc = now.atZone(ZoneOffset.UTC);
        String catalog = utc.getYear() == 2026 ? "a005500/a005587" : utc.getYear() == 2027 ? "a005600/a005691" : null;
        long hour = now.getEpochSecond()/3600;
        if (catalog == null || (live != null && live.hour == hour)) return;
        String filename = String.format(Locale.ROOT,"moon.%04d.jpg",index(utc)+1);
        String address = CDN+catalog+"/frames/730x730_1x1_30p.jpg/_jcr_content/items/"+filename;
        try {
            HttpURLConnection connection = (HttpURLConnection)new URL(address).openConnection();
            connection.setConnectTimeout(8000); connection.setReadTimeout(8000);
            byte[] bytes;
            try (InputStream input = connection.getInputStream()) { bytes = read(input); }
            finally { connection.disconnect(); }
            Bitmap image = BitmapFactory.decodeByteArray(bytes,0,bytes.length,imageOptions());
            if (image == null) return;
            try (FileOutputStream output = new FileOutputStream(cachedImage)) { output.write(bytes); }
            preferences.edit().putLong("hour",hour).apply();
            live = new Frame(hour,image);
        } catch (Exception ignored) { }
    }
}
