package local.dashboard;

import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;

/** The app's own keyboard, offered to the phone so that other apps can be typed in with it. It stores nothing. */
public final class KeyboardService extends InputMethodService implements TextKeyboard.Keys {
    /** How tall the keys stand, in dp, when the phone is upright. */
    private static final int UPRIGHT=208;
    private FrameLayout frame;
    private Context themed;

    @Override public View onCreateInputView() {
        Md.init(this);
        themed=new android.view.ContextThemeWrapper(this,R.style.AppTheme);
        frame=new FrameLayout(this);
        frame.setBackgroundColor(Md.SURFACE);
        return frame;
    }

    /** Never covers the app with a full-screen typing box, which landscape would otherwise do. */
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onStartInputView(EditorInfo info,boolean restarting) {
        super.onStartInputView(info,restarting);
        if(frame==null) return;
        int kind=info.inputType&InputType.TYPE_MASK_CLASS;
        TextKeyboard keyboard=new TextKeyboard(themed,this,enterName(info),this::enter,
            kind==InputType.TYPE_CLASS_NUMBER || kind==InputType.TYPE_CLASS_PHONE || kind==InputType.TYPE_CLASS_DATETIME);
        int padding=Math.round(4*getResources().getDisplayMetrics().density);
        keyboard.setPadding(padding,padding,padding,padding);
        frame.removeAllViews();
        // Upright there is height to spare and the keys are narrow, so they stand taller to be as easy to hit.
        boolean upright=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT;
        float height=(upright?UPRIGHT:TextKeyboard.HEIGHT)*getResources().getDisplayMetrics().density;
        frame.addView(keyboard,new FrameLayout.LayoutParams(-1,Math.round(height)+2*padding));
    }

    private static boolean hasAction(EditorInfo info) {
        int action=info.imeOptions&EditorInfo.IME_MASK_ACTION;
        return (info.imeOptions&EditorInfo.IME_FLAG_NO_ENTER_ACTION)==0 &&
            action!=EditorInfo.IME_ACTION_NONE && action!=EditorInfo.IME_ACTION_UNSPECIFIED;
    }

    private static String enterName(EditorInfo info) {
        if(!hasAction(info)) return "Return";
        switch(info.imeOptions&EditorInfo.IME_MASK_ACTION) {
            case EditorInfo.IME_ACTION_GO: return "Go";
            case EditorInfo.IME_ACTION_SEARCH: return "Search";
            case EditorInfo.IME_ACTION_SEND: return "Send";
            case EditorInfo.IME_ACTION_NEXT: return "Next";
            default: return "Done";
        }
    }

    private void enter() {
        EditorInfo info=getCurrentInputEditorInfo();
        InputConnection input=getCurrentInputConnection();
        if(input==null) return;
        if(info!=null && hasAction(info)) input.performEditorAction(info.imeOptions&EditorInfo.IME_MASK_ACTION);
        else sendKeyChar('\n');
    }

    @Override public void type(String text) {
        InputConnection input=getCurrentInputConnection();
        if(input!=null) input.commitText(text,1);
    }

    @Override public void delete() { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); }

    /** Capitals are offered only where the field asks for sentences or words, so never in passwords or addresses. */
    @Override public String before() {
        InputConnection input=getCurrentInputConnection();
        EditorInfo info=getCurrentInputEditorInfo();
        int capitals=InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_CAP_WORDS|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
        if(input==null || info==null || (info.inputType&capitals)==0) return "x";
        CharSequence text=input.getTextBeforeCursor(2,0);
        return text==null?"":text.toString();
    }
}
