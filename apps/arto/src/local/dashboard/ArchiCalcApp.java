package local.dashboard;

import android.content.Context;

/** The calculator is one of ARTO's own screens, and so its tape is one of its own stores. */
final class ArchiCalcApp {
    private ArchiCalcApp() { }

    static String tape(Context context) { return TapeProvider.store(context).getString("history",""); }
    static boolean replace(Context context) { return true; }
}
