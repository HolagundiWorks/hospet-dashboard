package local.dashboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import java.io.IOException;

/** The calculator, which is an app of its own (apps/calculator). ARLU opens it and keeps its tape in the backups. */
final class ArchiCalcApp {
    static final String PACKAGE="local.archicalc";
    private static final Uri TAPE=Uri.parse("content://local.archicalc.tape");

    private ArchiCalcApp() { }

    static boolean installed(Context context) { return context.getPackageManager().getLaunchIntentForPackage(PACKAGE)!=null; }

    /** False if it is not on the phone. */
    static boolean open(Activity activity) {
        Intent intent=activity.getPackageManager().getLaunchIntentForPackage(PACKAGE);
        if(intent==null) return false;
        activity.startActivity(intent.putExtra("brightness",activity.getWindow().getAttributes().screenBrightness));
        return true;
    }

    /** The tape as it is now; until the calculator is installed, the one ARLU still holds. */
    static String tape(Context context) throws IOException {
        if(!installed(context)) return own(context).getString("history","");
        String tape=call(context,"read",null).getString("tape");
        if(tape==null) throw new IOException("Archi Calc did not give its tape");
        return tape;
    }

    /** Hands over the tape from when the calculator was a part of ARLU, once. */
    static void handOver(Context context) { pass(context,"add"); }
    /** Hands over a tape that was just restored, in place of the one there. */
    static boolean replace(Context context) { return pass(context,"replace"); }

    private static boolean pass(Context context,String method) {
        SharedPreferences own=own(context);
        if(!own.contains("history") || !installed(context)) return true;
        try {
            if(!call(context,method,own.getString("history","")).getBoolean("done")) return false;
            // Only now that the calculator has stored it.
            return own.edit().clear().commit();
        } catch(IOException error) { android.util.Log.w("ARLU","Could not pass on the tape",error); return false; }
    }

    private static SharedPreferences own(Context context) { return context.getSharedPreferences("calculator",Context.MODE_PRIVATE); }

    private static Bundle call(Context context,String method,String tape) throws IOException {
        try {
            Bundle answer=context.getContentResolver().call(TAPE,method,tape,null);
            if(answer!=null) return answer;
        } catch(RuntimeException error) { throw new IOException(error); }
        throw new IOException("Archi Calc did not answer");
    }
}
