package local.dashboard;

import android.graphics.Bitmap;

import org.json.JSONException;
import org.json.JSONObject;

/** The open app, as the page for the PC needs it. All of these on the main thread. */
interface Host {
    /** Everything the home screen shows. */
    JSONObject day() throws JSONException;
    Bitmap moon();
    /** Whether the PC may change this note: not while it is being typed in on the phone. */
    boolean free(String note);
    void noteChanged(String note);
    void planChanged();
}
