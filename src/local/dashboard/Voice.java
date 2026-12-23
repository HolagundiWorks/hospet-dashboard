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
 * Talking to ARLU: press its button, then say a command. Any tool can also ask for words with `dictate`. The microphone
 * is only on while the panel is open.
 */
final class Voice implements VoiceEngine.Listener {
    private static final String EXAMPLES="Open Plan  ·  Add task call the plumber  ·  New note  ·  Start focus  ·  Play jazz";
    private final Activity activity;
    private final VoiceService.Client engine;
    private final Consumer<VoiceCommand> perform;
    private final Runnable askPermission;
    /** What to do once the microphone may be used. */
    private Runnable waiting;
    private Dialog panel;
    private TextView words,hint;
    private Consumer<String> dictated;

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
    void command() { withMicrophone(()->{ dictated=null; open("Listening",EXAMPLES,false); engine.listen(VoiceEngine.Mode.COMMAND); }); }

    /** Any number of sentences, handed over when the user taps Done. */
    void dictate(Consumer<String> into) {
        withMicrophone(()->{
            dictated=into;
            open("Dictate","Speak in short sentences and tap Done at the end. You can correct the words afterwards.",true);
            engine.listen(VoiceEngine.Mode.DICTATION);
        });
    }

    /** One sentence. */
    void sentence(String title,Consumer<String> into) {
        withMicrophone(()->{ dictated=into; open(title,"Say it in one sentence.",false); engine.listen(VoiceEngine.Mode.SENTENCE); });
    }

    private void withMicrophone(Runnable task) {
        if(allowed()) { task.run(); return; }
        waiting=task; askPermission.run();
    }

    void permitted(boolean yes) {
        Runnable task=waiting; waiting=null;
        if(yes && task!=null) task.run();
        else if(!yes) Md.toast(activity.findViewById(android.R.id.content),"ARLU cannot hear you without the microphone. Allow it in the phone's settings.");
    }

    private void open(String title,String below,boolean dictation) {
        if(panel!=null) panel.dismiss();
        LinearLayout body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        words=Popup.text(activity,"Getting ready…",Type.HEADLINE,Md.OUTLINE);
        words.setMinLines(dictation?4:2); words.setMaxLines(dictation?6:3); words.setGravity(Gravity.BOTTOM);
        body.addView(words,new LinearLayout.LayoutParams(-1,-2));
        hint=Popup.text(activity,below,Type.BODY,Md.ON_SURFACE_VARIANT); hint.setPadding(0,dp(12),0,0);
        body.addView(hint,new LinearLayout.LayoutParams(-1,-2));
        Popup.Action cancel=Popup.close("Cancel");
        Popup.Action done=new Popup.Action("Done",Popup.FILLED,()->{ engine.finish(); return false; });
        AmbientPlayer.quiet(true);
        show(title,body,dictation?new Popup.Action[]{cancel,done}:new Popup.Action[]{cancel});
    }

    private void show(String title,View body,Popup.Action... actions) {
        Dialog shown=Popup.show(activity,title,body,640,actions);
        panel=shown;
        shown.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        shown.setOnDismissListener(closed->{
            if(panel!=shown) return;
            panel=null; words=null; dictated=null;
            AmbientPlayer.quiet(false);
            engine.listen(VoiceEngine.Mode.OFF);
        });
    }

    @Override public void listening() { if(words!=null) words.setText("Speak now"); }
    @Override public void hearing(String said) {
        if(words==null) return;
        // The end of a long dictation is the part to watch.
        words.setText(said.length()>280?"…"+said.substring(said.length()-280):said); words.setTextColor(Md.ON_SURFACE);
    }
    @Override public void heard(String said,VoiceCommand command) {
        if(panel==null) return;
        Consumer<String> into=dictated;
        panel.dismiss();
        if(into!=null) { if(!said.isEmpty()) into.accept(said); else nothing(); return; }
        if(command!=null) { if(command.act!=VoiceCommand.Act.CANCEL) perform.accept(command); return; }
        if(said.isEmpty()) { nothing(); return; }
        LinearLayout body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        body.addView(Popup.text(activity,"“"+VoiceCommand.sentence(said)+"”",Type.HEADLINE,Md.ON_SURFACE));
        TextView help=Popup.text(activity,"That is not a command ARLU knows. Try:  "+EXAMPLES,Type.BODY,Md.ON_SURFACE_VARIANT);
        help.setPadding(0,dp(12),0,0); body.addView(help);
        show("Heard",body,Popup.close("Close"),
            Popup.run("Save as note",Popup.TONAL,()->perform.accept(VoiceCommand.parse("new note "+said))),
            Popup.run("Try again",Popup.FILLED,()->activity.getWindow().getDecorView().post(this::command)));
    }
    @Override public void failed(String reason) {
        if(panel==null) return;
        panel.dismiss(); Md.toast(activity.findViewById(android.R.id.content),reason);
    }
    private void nothing() { Md.toast(activity.findViewById(android.R.id.content),"Nothing heard"); }

    private int dp(float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
