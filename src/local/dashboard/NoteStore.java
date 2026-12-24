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

    NoteStore(Context context) { data=Vault.open(context,"notes"); }

    /** A new note, not stored until saved. It starts in the unit last chosen. */
    Note create(Kind kind) {
        Note note=new Note(UUID.randomUUID().toString(),kind,System.currentTimeMillis());
        note.imperial=data.getBoolean("imperial",false);
        return note;
    }

    /** The notes as stored. Text that cannot be read at all is set aside rather than written over. */
    private JSONArray stored() {
        String text=data.getString("notes","[]");
        try { return new JSONArray(text); }
        catch(JSONException error) {
            Log.w("NoteStore","Could not read notes",error);
            data.edit().putString("notes-damaged",text).remove("notes").apply();
            return new JSONArray();
        }
    }

    List<Note> all() {
        List<Note> notes=new ArrayList<>();
        JSONArray array=stored();
        // One damaged note is passed over; it stays in the store and hides no other.
        for(int i=0;i<array.length();i++) try { notes.add(read(array.getJSONObject(i))); }
        catch(JSONException | IllegalArgumentException | ArithmeticException error) { Log.w("NoteStore","Could not read a note",error); }
        return notes;
    }

    /** The note as it is stored now, or null. */
    Note find(String id) { for(Note note:all()) if(note.id.equals(id)) return note; return null; }

    private static Note read(JSONObject item) throws JSONException {
        Note note=new Note(item.getString("id"),Kind.valueOf(item.getString("kind")),item.getLong("created"));
        note.title=item.getString("title"); note.text=item.getString("text"); note.imperial=item.getBoolean("imperial");
        JSONArray rows=item.getJSONArray("rows");
        for(int r=0;r<rows.length();r++) {
            String[] row=new String[note.kind.columns];
            for(int c=0;c<row.length;c++) row[c]=rows.getJSONArray(r).optString(c);
            // Throws if a figure is not one.
            if(note.kind==Kind.MEASURE) NotesView.total(row,note.imperial);
            note.rows.add(row);
        }
        return note;
    }

    /** Stores the note where it was, or first if it is new. An empty note is not kept. */
    void save(Note note) { replace(note,!note.empty()); }

    void delete(Note note) { replace(note,false); }

    void rememberUnit(boolean imperial) { data.edit().putBoolean("imperial",imperial).apply(); }

    private void replace(Note note,boolean keep) {
        JSONArray old=stored(),kept=new JSONArray();
        try {
            JSONObject written=keep?write(note):null;
            int at=-1;
            for(int i=0;i<old.length();i++) if(old.opt(i) instanceof JSONObject && note.id.equals(old.optJSONObject(i).optString("id"))) at=i;
            if(written!=null && at<0) kept.put(written);
            for(int i=0;i<old.length();i++) {
                if(i!=at) kept.put(old.get(i));
                else if(written!=null) kept.put(written);
            }
        } catch(JSONException error) {
            Log.w("NoteStore","Could not save notes",error);
            return;
        }
        data.edit().putString("notes",kept.toString()).apply();
    }

    private static JSONObject write(Note note) throws JSONException {
        JSONArray rows=new JSONArray();
        for(String[] row:note.rows) {
            JSONArray cells=new JSONArray();
            for(String cell:row) cells.put(cell);
            rows.put(cells);
        }
        return new JSONObject().put("id",note.id).put("kind",note.kind.name()).put("created",note.created)
            .put("title",note.title).put("text",note.text).put("imperial",note.imperial).put("rows",rows);
    }
}
