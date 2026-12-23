package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Notes kept on the phone, newest first. */
final class NoteStore {
    enum Kind {
        BLANK("Blank note",0),
        /** Rows of description, nos, length, breadth, height; lengths in metres. */
        MEASURE("Site measurement",5),
        /** Rows of description, selected item, area or quantity. */
        SELECTION("Selection list",3);
        final String title;
        final int columns;
        Kind(String title,int columns) { this.title=title; this.columns=columns; }
    }

    static final class Note {
        final String id;
        final Kind kind;
        final long created;
        String title="",text="";
        boolean imperial;
        final List<String[]> rows=new ArrayList<>();
        Note(String id,Kind kind,long created) { this.id=id; this.kind=kind; this.created=created; }
        boolean empty() { return title.trim().isEmpty() && text.trim().isEmpty() && rows.isEmpty(); }
    }

    private final SharedPreferences data;

    NoteStore(Context context) { data=context.getSharedPreferences("notes",Context.MODE_PRIVATE); }

    /** A new note, not stored until saved. It starts in the unit last chosen. */
    Note create(Kind kind) {
        Note note=new Note(UUID.randomUUID().toString(),kind,System.currentTimeMillis());
        note.imperial=data.getBoolean("imperial",false);
        return note;
    }

    List<Note> all() {
        List<Note> notes=new ArrayList<>();
        try {
            JSONArray array=new JSONArray(data.getString("notes","[]"));
            for(int i=0;i<array.length();i++) {
                JSONObject item=array.getJSONObject(i);
                Note note=new Note(item.getString("id"),Kind.valueOf(item.getString("kind")),item.getLong("created"));
                note.title=item.getString("title"); note.text=item.getString("text"); note.imperial=item.getBoolean("imperial");
                JSONArray rows=item.getJSONArray("rows");
                for(int r=0;r<rows.length();r++) {
                    String[] row=new String[note.kind.columns];
                    for(int c=0;c<row.length;c++) row[c]=rows.getJSONArray(r).optString(c);
                    note.rows.add(row);
                }
                notes.add(note);
            }
        } catch(JSONException | IllegalArgumentException error) {
            Log.w("NoteStore","Could not read notes",error);
        }
        return notes;
    }

    /** Stores the note where it was, or first if it is new. An empty note is not kept. */
    void save(Note note) { replace(note,!note.empty()); }

    void delete(Note note) { replace(note,false); }

    void rememberUnit(boolean imperial) { data.edit().putBoolean("imperial",imperial).apply(); }

    private void replace(Note note,boolean keep) {
        List<Note> notes=all();
        int at=0;
        for(int i=notes.size()-1;i>=0;i--) if(notes.get(i).id.equals(note.id)) { notes.remove(i); at=i; }
        if(keep) notes.add(at,note);
        JSONArray array=new JSONArray();
        try {
            for(Note each:notes) {
                JSONArray rows=new JSONArray();
                for(String[] row:each.rows) {
                    JSONArray cells=new JSONArray();
                    for(String cell:row) cells.put(cell);
                    rows.put(cells);
                }
                array.put(new JSONObject().put("id",each.id).put("kind",each.kind.name()).put("created",each.created)
                    .put("title",each.title).put("text",each.text).put("imperial",each.imperial).put("rows",rows));
            }
        } catch(JSONException error) {
            Log.w("NoteStore","Could not save notes",error);
            return;
        }
        data.edit().putString("notes",array.toString()).apply();
    }
}
