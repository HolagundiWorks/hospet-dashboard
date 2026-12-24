package local.dashboard;

import android.content.Context;

import org.json.JSONObject;

/** COBIT keeps its bills in backups of its own; ARTO's do not hold them. */
final class CobitApp {
    private CobitApp() { }

    static boolean installed(Context context) { return false; }
    static JSONObject documents(Context context) { return null; }
    static boolean replace(Context context,JSONObject bills) { return true; }
}
