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
    private static final String[] DEFAULT_HABITS={"Walk","Read","Reflect"};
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

    List<Entry> notes() {
        List<Entry> entries=entries("notes");
        entries.sort(Comparator.comparingLong((Entry entry)->entry.time).reversed());
        return entries;
    }

    void note(String id,String text) { save("notes",id,text,System.currentTimeMillis()); }
    void removeNote(String id) { save("notes",id,null,0); }

    String priority(LocalDate date,int index) { return data.getString("priority-"+date+"-"+index,""); }
    boolean priorityDone(LocalDate day,int index) { return data.getBoolean("priority-done-"+day+"-"+index,false); }
    void priority(LocalDate date,int index,String text) {
        SharedPreferences.Editor edit=data.edit().putString("priority-"+date+"-"+index,text);
        if(!priority(date,index).equals(text)) edit.putBoolean("priority-done-"+date+"-"+index,false);
        edit.apply();
    }
    void priorityDone(LocalDate day,int index,boolean done) {
        data.edit().putBoolean("priority-done-"+day+"-"+index,done).apply();
    }

    String habit(int index) { return data.getString("habit-"+index,DEFAULT_HABITS[index]); }
    void habit(int index,String name) { data.edit().putString("habit-"+index,name).apply(); }
    boolean habitDone(LocalDate day,int index) { return data.getBoolean("habit-done-"+day+"-"+index,false); }
    void habitDone(LocalDate day,int index,boolean done) {
        data.edit().putBoolean("habit-done-"+day+"-"+index,done).apply();
    }
    int streak(LocalDate today,int index) {
        LocalDate day=habitDone(today,index)?today:today.minusDays(1);
        int count=0;
        while(habitDone(day,index) && count<3660) { count++; day=day.minusDays(1); }
        return count;
    }

    int bearing() { return data.getInt("bearing",0); }
    void bearing(int degrees) { data.edit().putInt("bearing",degrees).apply(); }
    String conversion() { return data.getString("conversion",""); }
    void conversion(String value) { data.edit().putString("conversion",value).apply(); }
}
