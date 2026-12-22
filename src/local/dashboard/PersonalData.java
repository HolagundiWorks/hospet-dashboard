package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class PersonalData {
    static final ZoneId HOSPET=ZoneId.of("Asia/Kolkata");
    private final SharedPreferences data;

    PersonalData(Context context) {
        data=context.getSharedPreferences("personal-dashboard",Context.MODE_PRIVATE);
    }

    static final class Entry {
        final String id,text;
        final long time;
        Entry(String id,String text,long time) { this.id=id; this.text=text; this.time=time; }
    }

    private List<Entry> entries(String key) {
        List<Entry> result=new ArrayList<>();
        try {
            JSONArray array=new JSONArray(data.getString(key,"[]"));
            for(int i=0;i<array.length();i++) {
                JSONObject item=array.getJSONObject(i);
                result.add(new Entry(item.getString("id"),item.getString("text"),item.getLong("time")));
            }
        } catch(Exception ignored) { }
        return result;
    }

    private synchronized void save(String key,String id,String text,long time) {
        List<Entry> entries=entries(key);
        if(id!=null) entries.removeIf(entry->entry.id.equals(id));
        if(text!=null) entries.add(new Entry(id==null?UUID.randomUUID().toString():id,text,time));
        JSONArray array=new JSONArray();
        for(Entry entry:entries) try {
            array.put(new JSONObject().put("id",entry.id).put("text",entry.text).put("time",entry.time));
        } catch(Exception ignored) { }
        data.edit().putString(key,array.toString()).apply();
    }

    List<Entry> appointments() {
        List<Entry> entries=entries("agenda");
        entries.sort(Comparator.comparingLong(entry->entry.time));
        return entries;
    }

    void appointment(String id,String title,long time) { save("agenda",id,title,time); }
    void removeAppointment(String id) { save("agenda",id,null,0); }

    /** Open items first, then finished ones, each in the order they were added. */
    private List<Entry> checklist(String key) {
        List<Entry> entries=entries(key);
        entries.sort(Comparator.comparing((Entry entry)->done(entry.id)).thenComparingLong(entry->entry.time));
        return entries;
    }
    List<Entry> tasks() { return checklist("tasks"); }
    /** Follow-ups use the store that held quick notes, so those carry over. */
    List<Entry> followUps() { return checklist("notes"); }
    void task(String id,String text) { item("tasks",id,text); }
    void followUp(String id,String text) { item("notes",id,text); }
    void removeTask(String id) { remove("tasks",id); }
    void removeFollowUp(String id) { remove("notes",id); }

    private void item(String key,String id,String text) {
        long added=System.currentTimeMillis();
        for(Entry entry:entries(key)) if(entry.id.equals(id)) added=entry.time;
        save(key,id,text,added);
    }
    private void remove(String key,String id) { save(key,id,null,0); data.edit().remove("done-"+id).apply(); }
    boolean done(String id) { return data.getBoolean("done-"+id,false); }
    void done(String id,boolean done) { data.edit().putBoolean("done-"+id,done).apply(); }
    int bearing() { return data.getInt("bearing",0); }
    void bearing(int degrees) { data.edit().putInt("bearing",degrees).apply(); }
    String conversion() { return data.getString("conversion",""); }
    void conversion(String value) { data.edit().putString("conversion",value).apply(); }
}
