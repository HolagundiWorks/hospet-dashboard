package local.dashboard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Supplier;

/** A letter keyboard in the calculator's style, for typing into the app's own fields without the phone's keyboard. */
final class TextKeyboard extends LinearLayout {
    private static final int WHITE=0xfff4f4f4, DIGIT=0xff262626, FUNCTION=0xff393939, ENTER=0xff0f62fe;
    private static final String[][] LETTERS={{"q","w","e","r","t","y","u","i","o","p"},{"a","s","d","f","g","h","j","k","l"},
        {"⇧","z","x","c","v","b","n","m","⌫"}};
    private static final String[][] SYMBOLS={{"1","2","3","4","5","6","7","8","9","0"},{"-","/","(",")","&","@","'","\"",":"},
        {"#","+","×","=",",",";","?","!","⌫"}};

    private final Supplier<EditText> target;
    private final Runnable enter;
    private final String enterName;
    private final Typeface regular,medium;
    private boolean symbols,capital;

    TextKeyboard(Context context,Supplier<EditText> target,String enterName,Runnable enter) {
        super(context);
        this.target=target; this.enterName=enterName; this.enter=enter;
        regular=face(400); medium=face(500);
        setOrientation(VERTICAL);
        follow();
    }

    /** A field in the same style that takes a cursor but never raises the phone's keyboard. */
    static EditText field(Context context,String value,String hint) {
        EditText edit=new EditText(context);
        edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setShowSoftInputOnFocus(false);
        edit.setText(value); edit.setSelection(edit.length()); edit.setHint(hint); edit.setSingleLine(true);
        edit.setTextColor(WHITE); edit.setHintTextColor(0xffa2a9b0); edit.setTextSize(Type.TITLE);
        edit.setTypeface(new Typeface.Builder(context.getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' 500").build());
        float density=context.getResources().getDisplayMetrics().density;
        edit.setPadding(Math.round(10*density),0,Math.round(10*density),0);
        frame(edit,false);
        edit.setOnFocusChangeListener((view,focused)->frame(edit,focused));
        return edit;
    }

    /** The same box as a keypad field: outlined in blue while being typed in. */
    private static void frame(EditText edit,boolean focused) {
        float density=edit.getResources().getDisplayMetrics().density;
        GradientDrawable shape=new GradientDrawable(); shape.setColor(DIGIT); shape.setCornerRadius(4*density);
        if(focused) shape.setStroke(Math.round(2*density),0xff4589ff);
        edit.setBackground(shape);
    }

    /** Offers a capital at the start of the text and of each sentence. Call when the field changes. */
    void follow() {
        EditText edit=target.get();
        String before=edit==null?"":edit.getText().toString().substring(0,Math.max(0,edit.getSelectionStart()));
        capital=before.isEmpty() || before.endsWith(". ") || before.endsWith("\n");
        build();
    }

    private void build() {
        removeAllViews();
        String[][] rows=symbols?SYMBOLS:LETTERS;
        for(int i=0;i<rows.length;i++) {
            LinearLayout line=new LinearLayout(getContext());
            if(i==1) line.setPadding(dp(18),0,dp(18),0);
            for(String name:rows[i]) line.addView(key(name),new LayoutParams(0,-1,name.equals("⇧") || name.equals("⌫") && !symbols?1.5f:1));
            addView(line,new LayoutParams(-1,0,1));
        }
        LinearLayout bottom=new LinearLayout(getContext());
        bottom.addView(key(symbols?"abc":"123"),new LayoutParams(0,-1,1.5f));
        bottom.addView(key(","),new LayoutParams(0,-1,1));
        bottom.addView(key("space"),new LayoutParams(0,-1,4.5f));
        bottom.addView(key("."),new LayoutParams(0,-1,1));
        bottom.addView(key(enterName),new LayoutParams(0,-1,2));
        addView(bottom,new LayoutParams(-1,0,1));
    }

    private TextView key(String name) {
        boolean letter=name.length()==1 && name.charAt(0)>='a' && name.charAt(0)<='z';
        boolean plain=letter || name.equals("space") || name.length()==1 && !name.equals("⇧") && !name.equals("⌫");
        TextView key=new TextView(getContext());
        key.setText(letter && capital?name.toUpperCase(java.util.Locale.ENGLISH):name);
        key.setTextSize(name.length()==1?Type.HEADLINE:Type.TITLE);
        key.setTextColor(WHITE); key.setTypeface(plain?regular:medium); key.setGravity(Gravity.CENTER); key.setIncludeFontPadding(false);
        GradientDrawable shape=new GradientDrawable(); shape.setCornerRadius(dp(4));
        shape.setColor(name.equals(enterName)?ENTER:name.equals("⇧") && capital?0xff525252:plain?DIGIT:FUNCTION);
        key.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),shape,null),dp(2)));
        key.setContentDescription(name.equals("⇧")?"Shift":name.equals("⌫")?"Delete":name);
        key.setOnClickListener(v->{ v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); press(name); });
        return key;
    }

    private void press(String name) {
        if(name.equals(enterName)) { enter.run(); return; }
        if(name.equals("⇧")) { capital=!capital; build(); return; }
        if(name.equals("123") || name.equals("abc")) { symbols=!symbols; build(); return; }
        EditText edit=target.get();
        if(edit==null) return;
        Editable text=edit.getText();
        int from=Math.max(0,Math.min(edit.getSelectionStart(),edit.getSelectionEnd()));
        int to=Math.max(0,Math.max(edit.getSelectionStart(),edit.getSelectionEnd()));
        if(name.equals("⌫")) {
            if(from==to && from>0) from--;
            text.delete(from,to);
        } else {
            String typed=name.equals("space")?" ":capital && name.length()==1?name.toUpperCase(java.util.Locale.ENGLISH):name;
            text.replace(from,to,typed);
        }
        follow();
    }

    private Typeface face(int weight) {
        return new Typeface.Builder(getContext().getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' "+weight).build();
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
