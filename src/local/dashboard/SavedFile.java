package local.dashboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

/** Says where a file was saved, and offers to send it. */
final class SavedFile {
    private SavedFile() { }

    static void offer(Activity activity,String title,Uri file,String type) {
        String name=nameOf(activity,file);
        Intent send=new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM,file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newUri(activity.getContentResolver(),name,file));
        Popup.show(activity,title,Popup.text(activity,name+"\nIt is in Downloads/"+App.NAME+" on this phone.",Type.TITLE,Md.ON_SURFACE),640,
            Popup.close("Close"),Popup.run("Send",Popup.FILLED,()->activity.startActivity(Intent.createChooser(send,"Send "+name))));
    }

    /** The name the phone gave it, which differs from the one asked for when that was taken. */
    private static String nameOf(Context context,Uri file) {
        try(Cursor row=context.getContentResolver().query(file,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(row!=null && row.moveToFirst() && row.getString(0)!=null) return row.getString(0);
        }
        return App.NAME+" file";
    }
}
