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
    /** Of these, what the user has written, which is encrypted on the phone. The first three are from before they went to ARTO. */
    private static final java.util.List<String> SEALED=java.util.Arrays.asList("notes","site","personal-dashboard","calculator");
    /** Weather, flights, the running timer and today's water are left out: they are fetched again or soon out of date. */
    private static final String[] STORES={"notes","site","personal-dashboard","calculator","dashboard-settings","wellness-reminders","dials"};
    private static final int FORMAT=1;

    /** A file that was read and checked in full, ready to replace what is on the phone. */
    static final class Contents {
        final long saved;
        private final Map<String,Map<String,Object>> stores=new LinkedHashMap<>();
        /** Null if the backup was made without COBIT. */
        private JSONObject bills;
        private Contents(long saved) { this.saved=saved; }
        boolean hasBills() { return bills!=null; }
    }

    private Backup() { }

    private static SharedPreferences store(Context context,String name) { return SEALED.contains(name)?Vault.open(context,name):context.getSharedPreferences(name,Context.MODE_PRIVATE); }

    static Uri export(Context context,String label) throws IOException {
        return save(context,name(label),BackupPassword.wrap(context,text(context)));
    }

    static String text(Context context) throws IOException {
        try { return write(context).toString(1); } catch(JSONException error) { throw new IOException(error); }
    }
    /** The same for as long as nothing that goes into a backup changes. */
    static String mark(Context context) throws IOException {
        java.util.TreeMap<String,Object> all=new java.util.TreeMap<>();
        for(String name:STORES) all.put(name,new java.util.TreeMap<>(store(context,name).getAll()));
        all.put("tape",ArchiCalcApp.tape(context)); JSONObject bills=CobitApp.documents(context);
        if(bills!=null) { java.util.TreeMap<String,Object> sorted=new java.util.TreeMap<>(); for(java.util.Iterator<String> keys=bills.keys();keys.hasNext();) { String key=keys.next(); sorted.put(key,bills.opt(key)); } all.put("cobit",sorted); }
        try { return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(all.toString().getBytes(StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP); }
        catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    /** Puts a file of this name in the app's folder in Downloads. */
    static Uri save(Context context,String name,String text) throws IOException {
        ContentResolver files=context.getContentResolver();
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,"application/json");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/"+App.NAME);
        Uri uri=files.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null) throw new IOException("Downloads refused the file");
        try(OutputStream out=files.openOutputStream(uri)) { out.write(text.getBytes(StandardCharsets.UTF_8)); }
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
            for(Map.Entry<String,?> entry:store(context,name).getAll().entrySet()) {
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
        // So are the bills. A null leaves the entry out.
        return new JSONObject().put("app",App.NAME).put("format",FORMAT).put("saved",System.currentTimeMillis()).put("stores",stores).put("cobit",CobitApp.documents(context));
    }

    /** The file as it is; one under a password still has to be opened with it. */
    static String file(Context context,Uri uri) throws IOException {
        InputStream in=context.getContentResolver().openInputStream(uri);
        if(in==null) throw new IOException("The file cannot be opened");
        return SharedFile.read(in);
    }

    /** Changes nothing on the phone; throws if any part of the file cannot be used. ARLU and ARTO take each other's. */
    static Contents read(String text) throws IOException {
        try {
            JSONObject root=new JSONObject(text);
            if(!root.getString("app").matches("ARLU|ARTO") || root.getInt("format")!=FORMAT) throw new IOException("Not a backup");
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
            if(root.has("cobit")) {
                contents.bills=root.getJSONObject("cobit");
                for(java.util.Iterator<String> keys=contents.bills.keys();keys.hasNext();)
                    if(!(contents.bills.get(keys.next()) instanceof String)) throw new IOException("Unknown value in the backup");
            }
            if(contents.stores.isEmpty()) throw new IOException("The backup is empty");
            return contents;
        } catch(JSONException error) { throw new IOException("Not a backup",error); }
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

    /** Replaces what the backup holds; bills only if COBIT is there to take them. False if the phone could not write a part. */
    @SuppressWarnings("unchecked")
    static boolean restore(Context context,Contents contents) {
        boolean done=contents.bills==null || !CobitApp.installed(context) || CobitApp.replace(context,contents.bills);
        for(Map.Entry<String,Map<String,Object>> store:contents.stores.entrySet()) {
            SharedPreferences.Editor edit=store(context,store.getKey()).edit().clear();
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
