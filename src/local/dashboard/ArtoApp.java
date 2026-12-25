package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import java.util.Map;

/** ARTO, which has the notes, plans and site measurements that ARLU held before it became only a launcher. */
final class ArtoApp {
    static final String PACKAGE="local.arto";
    private static final Uri TAKE=Uri.parse("content://local.arto.handover");
    private static final String DONE="handed-to-arto";

    private ArtoApp() { }

    static boolean installed(Context context) { return context.getPackageManager().getLaunchIntentForPackage(PACKAGE)!=null; }

    /** Gives ARTO a copy, once. What ARLU holds stays as it is and goes into its backups. Tried again next time if any of it did not arrive. */
    static void handOver(Context context) {
        SharedPreferences settings=DashboardSettings.store(context);
        if(settings.getBoolean(DONE,false) || !installed(context)) return;
        try {
            for(String name:new String[]{"notes","site","personal-dashboard"}) for(Map.Entry<String,?> one:Vault.open(context,name).getAll().entrySet()) {
                Bundle value=new Bundle();
                if(one.getValue() instanceof String) value.putString("value",(String)one.getValue()); else if(one.getValue() instanceof Boolean) value.putBoolean("value",(Boolean)one.getValue()); else continue;
                Bundle answer=context.getContentResolver().call(TAKE,name,one.getKey(),value);
                if(answer==null || !answer.getBoolean("done")) { android.util.Log.w("ARLU","ARTO did not take "+name); return; }
            }
            settings.edit().putBoolean(DONE,true).apply();
        } catch(RuntimeException error) { android.util.Log.w("ARLU","Could not hand over to ARTO",error); }
    }
}
