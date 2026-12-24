package local.dashboard;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** COBIT, the billing tool, which is an app of its own (apps/cobit). ARLU keeps its bills and item lists in the backups. */
final class CobitApp {
    static final String PACKAGE="local.cobit";
    private static final Uri BILLS=Uri.parse("content://"+PACKAGE+".bills");

    private CobitApp() { }

    static boolean installed(Context context) { return context.getPackageManager().getLaunchIntentForPackage(PACKAGE)!=null; }

    /** Every bill and item list as COBIT stores it, by its name there. Null if COBIT is not on the phone. */
    static JSONObject documents(Context context) throws IOException {
        if(!installed(context)) return null;
        ParcelFileDescriptor file=call(context,"read",null).getParcelable("file");
        if(file==null) throw new IOException("COBIT did not give its bills");
        try { return new JSONObject(SharedFile.read(file)); }
        catch(JSONException error) { throw new IOException(error); }
    }

    /** Puts these in place of what COBIT has: all of them, or none. */
    static boolean replace(Context context,JSONObject documents) {
        File file=null;
        try {
            file=File.createTempFile("bills",null,context.getCacheDir());
            Files.write(file.toPath(),documents.toString().getBytes(StandardCharsets.UTF_8));
            Bundle extras=new Bundle();
            try(ParcelFileDescriptor open=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)) {
                extras.putParcelable("file",open);
                return call(context,"replace",extras).getBoolean("done");
            }
        } catch(IOException error) { android.util.Log.w("ARLU","Could not pass on the bills",error); return false; }
        finally { if(file!=null) file.delete(); }
    }

    private static Bundle call(Context context,String method,Bundle extras) throws IOException {
        try {
            Bundle answer=context.getContentResolver().call(BILLS,method,null,extras);
            if(answer!=null) return answer;
        } catch(RuntimeException error) { throw new IOException(error); }
        throw new IOException("COBIT did not answer");
    }
}
