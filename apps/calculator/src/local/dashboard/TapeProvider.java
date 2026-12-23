package local.dashboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/** Lets ARLU put the calculator's tape in its backups. Only apps signed with the same key are answered. */
public final class TapeProvider extends ContentProvider {
    static final int LINES=12;

    static SharedPreferences store(Context context) { return context.getSharedPreferences("calculator",Context.MODE_PRIVATE); }

    /** The most recent lines of `older` followed by `newer`. */
    static String join(String older,String newer) {
        String[] lines=(older+"\n"+newer).split("\n");
        java.util.ArrayDeque<String> kept=new java.util.ArrayDeque<>();
        for(int i=lines.length-1;i>=0 && kept.size()<LINES;i--) if(!lines[i].isEmpty()) kept.addFirst(lines[i]);
        return String.join("\n",kept);
    }

    /** `read` returns the tape; `add` puts older lines before it; `replace` puts others in its place. */
    @Override public Bundle call(String method,String tape,Bundle extras) {
        Context context=getContext();
        if(context.getPackageManager().checkSignatures(Binder.getCallingUid(),Process.myUid())!=PackageManager.SIGNATURE_MATCH)
            throw new SecurityException("Not ARLU");
        SharedPreferences store=store(context);
        String now=store.getString("history","");
        Bundle answer=new Bundle();
        if(method.equals("read")) answer.putString("tape",now);
        else if(tape!=null && (method.equals("add") || method.equals("replace")))
            answer.putBoolean("done",store.edit().putString("history",join(tape,method.equals("add")?now:"")).commit());
        return answer;
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri,String[] columns,String where,String[] values,String order) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri,ContentValues values) { return null; }
    @Override public int delete(Uri uri,String where,String[] values) { return 0; }
    @Override public int update(Uri uri,ContentValues values,String where,String[] args) { return 0; }
}
