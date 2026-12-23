package local.dashboard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.MediaStore;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Everything the user has entered, as one JSON file in Downloads. Needs Android 10 to write, not to read. */
final class Backup {
    /** Weather, flights, the running timer and today's water are left out: they are fetched again or soon out of date. */
    private static final String[] STORES={"notes","personal-dashboard","calculator","dashboard-settings","wellness-reminders","dials"};
    private static final int FORMAT=1, LARGEST=20*1024*1024;

    /** A file that was read and checked in full, ready to replace what is on the phone. */
    static final class Contents {
        final long saved;
        private final Map<String,Map<String,Object>> stores=new LinkedHashMap<>();
        private Contents(long saved) { this.saved=saved; }
    }

    private Backup() { }

    static Uri export(Context context,String label) throws IOException {
        ContentResolver files=context.getContentResolver();
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name(label));
        values.put(MediaStore.MediaColumns.MIME_TYPE,"application/json");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/ARLU");
        byte[] bytes;
        try { bytes=write(context).toString(1).getBytes(StandardCharsets.UTF_8); }
        catch(JSONException error) { throw new IOException(error); }
        Uri uri=files.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null) throw new IOException("Downloads refused the file");
        try(OutputStream out=files.openOutputStream(uri)) { out.write(bytes); }
        catch(IOException | RuntimeException error) { files.delete(uri,null,null); throw error; }
        return uri;
    }

    static String name(String label) {
        return label+" "+DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss",Locale.ENGLISH).format(ZonedDateTime.now(PersonalData.HOSPET))+".json";
    }

    private static JSONObject write(Context context) throws JSONException, IOException {
        JSONObject stores=new JSONObject();
        for(String name:STORES) {
            JSONObject store=new JSONObject();
            for(Map.Entry<String,?> entry:context.getSharedPreferences(name,Context.MODE_PRIVATE).getAll().entrySet()) {
                Object value=entry.getValue();
                if(value==null) continue;
                String type=value instanceof Set?"Set":value.getClass().getSimpleName();
                Object kept=value instanceof Set?new JSONArray((Set<?>)value):value instanceof Float?((Float)value).doubleValue():value;
                // The type goes along, since JSON has one kind of number and Android has three.
                store.put(entry.getKey(),new JSONObject().put("type",type).put("value",kept));
            }
            // The tape is with the calculator, which is an app of its own.
            if(name.equals("calculator")) store.put("history",new JSONObject().put("type","String").put("value",ArchiCalcApp.tape(context)));
            stores.put(name,store);
        }
        return new JSONObject().put("app","ARLU").put("format",FORMAT).put("saved",System.currentTimeMillis()).put("stores",stores);
    }

    /** Changes nothing on the phone; throws if any part of the file cannot be used. */
    static Contents read(Context context,Uri uri) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            if(in==null) throw new IOException("The file cannot be opened");
            byte[] part=new byte[16384];
            for(int count;(count=in.read(part))>0;) {
                bytes.write(part,0,count);
                if(bytes.size()>LARGEST) throw new IOException("The file is too large");
            }
        }
        try {
            JSONObject root=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            if(!"ARLU".equals(root.getString("app")) || root.getInt("format")!=FORMAT) throw new IOException("Not an ARLU backup");
            Contents contents=new Contents(root.getLong("saved"));
            JSONObject stores=root.getJSONObject("stores");
            for(String name:STORES) {
                if(!stores.has(name)) continue;
                JSONObject store=stores.getJSONObject(name);
                Map<String,Object> values=new LinkedHashMap<>();
                for(java.util.Iterator<String> keys=store.keys();keys.hasNext();) {
                    String key=keys.next();
                    values.put(key,value(store.getJSONObject(key)));
                }
                contents.stores.put(name,values);
            }
            if(contents.stores.isEmpty()) throw new IOException("The backup is empty");
            return contents;
        } catch(JSONException error) { throw new IOException("Not an ARLU backup",error); }
    }

    private static Object value(JSONObject item) throws JSONException, IOException {
        switch(item.getString("type")) {
            case "String": return item.getString("value");
            case "Boolean": return item.getBoolean("value");
            case "Integer": return item.getInt("value");
            case "Long": return item.getLong("value");
            case "Float": return (float)item.getDouble("value");
            case "Set":
                Set<String> set=new HashSet<>();
                JSONArray array=item.getJSONArray("value");
                for(int i=0;i<array.length();i++) set.add(array.getString(i));
                return set;
            default: throw new IOException("Unknown value in the backup");
        }
    }

    /** Replaces each store that the backup holds. False if the phone could not write one. */
    @SuppressWarnings("unchecked")
    static boolean restore(Context context,Contents contents) {
        boolean done=true;
        for(Map.Entry<String,Map<String,Object>> store:contents.stores.entrySet()) {
            SharedPreferences.Editor edit=context.getSharedPreferences(store.getKey(),Context.MODE_PRIVATE).edit().clear();
            for(Map.Entry<String,Object> entry:store.getValue().entrySet()) {
                String key=entry.getKey(); Object value=entry.getValue();
                if(value instanceof String) edit.putString(key,(String)value);
                else if(value instanceof Boolean) edit.putBoolean(key,(Boolean)value);
                else if(value instanceof Integer) edit.putInt(key,(Integer)value);
                else if(value instanceof Long) edit.putLong(key,(Long)value);
                else if(value instanceof Float) edit.putFloat(key,(Float)value);
                else edit.putStringSet(key,(Set<String>)value);
            }
            done&=edit.commit();
        }
        if(contents.stores.containsKey("calculator")) done&=ArchiCalcApp.replace(context);
        return done;
    }
}
