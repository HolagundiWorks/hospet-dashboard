package local.dashboard;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/**
 * Talking to ARLU: press its button, then say a command. The microphone
 * is only on while the panel is open.
 */
final class Voice implements VoiceEngine.Listener {
    private final Activity activity;
    private final VoiceService.Client engine;
    private final Consumer<VoiceCommand> perform;
    private final Runnable askPermission;
    /** What to do once the microphone may be used. */
    private Runnable waiting;
    private Dialog panel;
    private TextView words,hint;


    /**
     * @param perform       carries out a command
     * @param askPermission asks for the microphone and then calls `permitted`
     */
    Voice(Activity activity,Consumer<VoiceCommand> perform,Runnable askPermission) {
        this.activity=activity; this.perform=perform; this.askPermission=askPermission;
        engine=new VoiceService.Client(activity,this);
    }

    private boolean allowed() { return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED; }

    /** Told when the app comes on screen and when it leaves. */
    void started(boolean on) {
        if(on) { if(allowed()) engine.prepare(); return; }
        if(panel!=null) panel.dismiss();
        engine.close();
    }

    void close() { engine.close(); }

    /** The ARLU button. */
    void command() { withMicrophone(()->{ open("Listening",App.EXAMPLES); engine.listen(VoiceEngine.Mode.COMMAND); }); }


    private void withMicrophone(Runnable task) {
        if(allowed()) { task.run(); return; }
        waiting=task; askPermission.run();
    }

    void permitted(boolean yes) {
        Runnable task=waiting; waiting=null;
        if(yes && task!=null) task.run();
        else if(!yes) Md.toast(activity.findViewById(android.R.id.content),App.NAME+" cannot hear you without the microphone. Allow it in the phone's settings.");
    }

    private void open(String title,String below) {
        if(panel!=null) panel.dismiss();
        LinearLayout body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        words=Popup.text(activity,"Getting ready…",Type.HEADLINE,Md.OUTLINE);
        words.setMinLines(2); words.setMaxLines(3); words.setGravity(Gravity.BOTTOM);
        body.addView(words,new LinearLayout.LayoutParams(-1,-2));
        hint=Popup.text(activity,below,Type.BODY,Md.ON_SURFACE_VARIANT); hint.setPadding(0,dp(12),0,0);
        body.addView(hint,new LinearLayout.LayoutParams(-1,-2));

        AmbientPlayer.quiet(true);
        show(title,body,Popup.close("Cancel"));
    }

    private void show(String title,View body,Popup.Action... actions) {
        Dialog shown=Popup.show(activity,title,body,640,actions);
        panel=shown;
        shown.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        shown.setOnDismissListener(closed->{
            if(panel!=shown) return;
            panel=null; words=null;
            AmbientPlayer.quiet(false);
            engine.listen(VoiceEngine.Mode.OFF);
        });
    }

    @Override public void listening() { if(words!=null) words.setText("Speak now"); }
    @Override public void hearing(String said) {
        if(words==null) return;
        words.setText(said); words.setTextColor(Md.ON_SURFACE);
    }
    @Override public void heard(String said,VoiceCommand command) {
        if(panel==null) return;
        panel.dismiss();
        if(command!=null) { if(command.act!=VoiceCommand.Act.CANCEL) perform.accept(command); return; }
        if(said.isEmpty()) { nothing(); return; }
        LinearLayout body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        body.addView(Popup.text(activity,"“"+VoiceCommand.sentence(said)+"”",Type.HEADLINE,Md.ON_SURFACE));
        TextView help=Popup.text(activity,"That is not a command "+App.NAME+" knows. Try:  "+App.EXAMPLES,Type.BODY,Md.ON_SURFACE_VARIANT);
        help.setPadding(0,dp(12),0,0); body.addView(help);
        show("Heard",body,Popup.close("Close"),

            Popup.run("Try again",Popup.FILLED,()->activity.getWindow().getDecorView().post(this::command)));
    }
    @Override public void failed(String reason) {
        if(panel==null) return;
        panel.dismiss(); Md.toast(activity.findViewById(android.R.id.content),reason);
    }
    private void nothing() { Md.toast(activity.findViewById(android.R.id.content),"Nothing heard"); }

    private int dp(float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
