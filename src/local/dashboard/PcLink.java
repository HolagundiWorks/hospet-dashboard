package local.dashboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

/** What the phone shows of ARLU's page for a PC: its address and code, and that a saved file can be fetched there. */
final class PcLink {
    private PcLink() { }

    /** Tells that a file was saved, and offers the PC's browser or any other app. */
    static void offer(Activity activity,String title,Uri file,String type) {
        String name=nameOf(activity,file);
        Intent send=new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM,file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newUri(activity.getContentResolver(),name,file));
        Popup.show(activity,title,Popup.text(activity,name+"\nIt is in Downloads/"+App.NAME+" on this phone, and under Files in "+App.NAME+" on the PC.",Type.TITLE,Md.ON_SURFACE),640,
            Popup.close("Done"),
            Popup.run("Other apps",Popup.TONAL,()->activity.startActivity(Intent.createChooser(send,"Send "+name))),
            Popup.run("Use on PC",Popup.FILLED,()->show(activity)));
    }

    /** The name the phone gave it, which differs from the one asked for when that was taken. */
    private static String nameOf(Context context,Uri file) {
        try(Cursor row=context.getContentResolver().query(file,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(row!=null && row.moveToFirst() && row.getString(0)!=null) return row.getString(0);
        }
        return App.NAME+" file";
    }

    /** Starts and stops the page, and shows where it is. */
    static void show(Activity activity) {
        LinearLayout body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout steps=new LinearLayout(activity); if(Md.upright(activity)) steps.setOrientation(LinearLayout.VERTICAL); body.addView(steps,new LinearLayout.LayoutParams(-1,-2));
        TextView note=Popup.text(activity,"",Type.BODY,Md.ON_SURFACE_VARIANT); note.setPadding(0,dp(activity,Md.GAP),0,dp(activity,Md.PAD)); body.addView(note);
        MaterialButton turn=Popup.button(activity,"Start",Popup.FILLED,()->{
            if(ArluService.running()!=null) ArluService.stop(activity);
            else if(ArluWeb.address()==null) Md.toast(body,"This phone is not on Wi-Fi");
            else ArluService.start(activity);
        });
        body.addView(turn,new LinearLayout.LayoutParams(-2,dp(activity,44)));
        Runnable news=()->{
            ArluWeb web=ArluService.running(); steps.removeAllViews();
            if(web==null) steps.addView(Popup.text(activity,"See this dashboard, your notes and Archi Calc in the browser of a PC on the same Wi-Fi, and fetch the files saved here. Everything stays on this phone.",Type.TITLE,Md.ON_SURFACE));
            else {
                String address=ArluWeb.address(); String[][] all={{"Open on the PC",address==null?"No Wi-Fi":"https://"+address+":"+web.port()},{"Enter this code",web.code().substring(0,3)+" "+web.code().substring(3)}};
                for(String[] step:all) {
                    LinearLayout one=new LinearLayout(activity); one.setOrientation(LinearLayout.VERTICAL);
                    one.addView(Popup.text(activity,step[0],Type.CAPTION,Md.ON_SURFACE_VARIANT)); one.addView(Popup.text(activity,step[1],Type.HEADLINE,Md.ON_SURFACE));
                    steps.addView(one,Md.upright(activity)?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1)); one.setPadding(0,0,0,dp(activity,Md.GAP));
                }
            }
            note.setText(web==null?"The page is encrypted (HTTPS), and opens only with the code shown here.":(web.paired()?"A PC is connected.":"The first time, the browser warns that it does not know this phone. Choose Advanced and go on: the connection is encrypted.")+" Stops after two hours without use.\n\nTo be sure it is this phone, compare the SHA-256 fingerprint of the certificate in the browser:\n"+web.fingerprint());
            note.setTextColor(web!=null && web.paired()?Md.SUCCESS:Md.ON_SURFACE_VARIANT);
            turn.setText(web==null?"Start":"Stop"); Popup.paint(turn,web==null?Popup.FILLED:Popup.DANGER);
        };
        news.run(); ArluService.watcher=news;
        body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) { if(ArluService.watcher==news) ArluService.watcher=()->{}; }
        });
        Popup.show(activity,"Use on PC",body,640,Popup.close("Close"));
    }
    private static int dp(Activity activity,float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
