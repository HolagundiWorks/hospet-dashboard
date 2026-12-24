package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Contractors' rate lists and the measurements taken by them, each as the file it came in or will be sent as. */
final class SiteStore {
    /** Its name, for the backup too. */
    static final String NAME="site";
    private static final String LIST="list-", SHEET="sheet-";
    private final SharedPreferences data;

    SiteStore(Context context) { data=Vault.open(context,NAME); }

    /** Newest first. One that is damaged is passed over, kept, and hides no other. */
    List<SiteFile> lists() { return all(LIST); }
    List<SiteFile> sheets() { return all(SHEET); }
    private List<SiteFile> all(String kind) {
        List<SiteFile> files=new ArrayList<>();
        for(java.util.Map.Entry<String,?> one:data.getAll().entrySet()) if(one.getKey().startsWith(kind)) try { files.add(SiteFile.read((String)one.getValue())); }
        catch(IOException error) { Log.w("ARLU","Could not read "+one.getKey(),error); }
        files.sort((a,b)->Long.compare(b.made,a.made));
        return files;
    }

    /** Measurements by this rate list, not stored until saved. They hold a copy of it, so they need the list no more. */
    SiteFile start(SiteFile list,String code) {
        try {
            SiteFile sheet=SiteFile.read(list.text()); sheet.sheet=UUID.randomUUID().toString(); sheet.code=SiteFile.plain(code); sheet.made=System.currentTimeMillis(); sheet.imperial=data.getBoolean("imperial",true);
            return sheet;
        } catch(IOException impossible) { throw new IllegalStateException(impossible); }
    }
    void rememberUnit(boolean imperial) { data.edit().putBoolean("imperial",imperial).apply(); }

    private static String key(SiteFile file) { return file.measured()?SHEET+file.sheet:LIST+file.get("contract"); }
    void save(SiteFile file) { data.edit().putString(key(file),file.text()).apply(); }
    void delete(SiteFile file) { data.edit().remove(key(file)).apply(); }
}
