package local.dashboard;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Landscape architect's calculator: the answer, the entry below it and a receipt-style tape on the left, and one even key grid on the
 * right with digits, then paired units, brackets and operators, then clear, delete and equals.
 */
final class CalculatorView extends LinearLayout {
    private static final int BLACK=0xff000000, WHITE=0xfff4f4f4, SECONDARY=0xffc1c7cd, MUTED=0xffa2a9b0;
    private static final int PANEL=0xff161616, DIGIT=0xff262626, FUNCTION=0xff393939, BORDER=0xff4d5358;
    private static final int LINK=0xff4589ff, OPERATOR_TEXT=0xff78a9ff, UNIT=0xff002d9c, EQUALS=0xff0f62fe;
    private static final int CLEAR_TEXT=0xffff8389;
    private static final int TAPE_LINES=12;
    private static final String OPERATORS="÷×−+";
    private final Typeface regular,medium,semibold,mono;
    private final SharedPreferences data;
    private final TextView kind,entry,metricResult,imperialResult,clearTape;
    /** The result in the unit that was typed; this is what the tape keeps. */
    private String answer="";
    private final LinearLayout tape;
    private final ScrollView tapeScroll;
    private final StringBuilder expression=new StringBuilder();

    CalculatorView(Context context) {
        super(context);
        regular=face(400); medium=face(500); semibold=face(600);
        mono=Typeface.createFromAsset(context.getAssets(),"IBMPlexMono-Regular.ttf");
        data=context.getSharedPreferences("calculator",Context.MODE_PRIVATE);
        setBackgroundColor(BLACK); setPadding(dp(9),dp(9),dp(9),dp(9));

        LinearLayout display=column(); display.setPadding(dp(13),dp(5),dp(13),dp(3));
        display.setBackground(rounded(PANEL));
        LinearLayout heading=new LinearLayout(context);
        heading.addView(label("ARCHI CALC",Type.HEADER,WHITE,semibold),new LayoutParams(0,-1,1));
        clearTape=label("Clear tape",Type.BODY,LINK,medium);
        android.graphics.drawable.Drawable trash=context.getDrawable(getResources().getIdentifier("ic_trash","drawable",context.getPackageName())).mutate();
        trash.setTint(LINK); trash.setBounds(0,0,dp(15),dp(15));
        clearTape.setCompoundDrawablesRelative(trash,null,null,null); clearTape.setCompoundDrawablePadding(dp(6));
        clearTape.setOnClickListener(v->confirmClear());
        heading.addView(clearTape,new LayoutParams(-2,-1));
        display.addView(heading,new LayoutParams(-1,dp(29)));
        display.addView(rule(),new LayoutParams(-1,dp(1)));
        // The answer sits on top, what is being typed directly below it, then the tape.
        kind=label("",Type.CAPTION,MUTED,semibold); kind.setGravity(Gravity.BOTTOM);
        display.addView(kind,new LayoutParams(-1,dp(22)));
        metricResult=label("",Type.HEADLINE,WHITE,semibold); imperialResult=label("",Type.HEADLINE,WHITE,semibold);
        for(TextView result:new TextView[]{metricResult,imperialResult}) {
            result.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL); fit(result,(int)Type.HEADLINE);
            result.setOnClickListener(v->copy(result));
        }
        display.addView(metricResult,new LayoutParams(-1,dp(42)));
        display.addView(rule(),new LayoutParams(-1,dp(1)));
        display.addView(imperialResult,new LayoutParams(-1,dp(42)));
        display.addView(rule(),new LayoutParams(-1,dp(1)));
        entry=right("",Type.HEADLINE,SECONDARY,mono); entry.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        // A long expression wraps and shrinks inside a fixed height instead of pushing the tape down.
        entry.setMaxLines(3); shrink(entry,(int)Type.HEADLINE);
        display.addView(entry,new LayoutParams(-1,dp(42)));
        display.addView(rule(),new LayoutParams(-1,dp(1)));
        tape=column();
        tapeScroll=new ScrollView(context); tapeScroll.setVerticalScrollBarEnabled(false); tapeScroll.setFillViewport(true);
        tapeScroll.addView(tape);
        display.addView(tapeScroll,new LayoutParams(-1,0,1));
        addView(display,new LayoutParams(0,-1,11));

        LinearLayout digits=column();
        for(String[] keys:new String[][]{{"7","8","9"},{"4","5","6"},{"1","2","3"},{"0","."}}) {
            LinearLayout row=new LinearLayout(context);
            for(String name:keys) row.addView(key(name),new LayoutParams(0,-1,name.equals("0")?2:1));
            digits.addView(row,new LayoutParams(-1,0,1));
        }
        LayoutParams digitSize=new LayoutParams(0,-1,9); digitSize.setMargins(dp(6),0,0,0);
        addView(digits,digitSize);
        LinearLayout pairs=column();
        for(String[] pair:new String[][]{{"ft","in"},{"(",")"},{"÷","×"},{"−","+"}}) {
            LinearLayout row=new LinearLayout(context);
            for(String name:pair) row.addView(key(name),new LayoutParams(0,-1,1));
            pairs.addView(row,new LayoutParams(-1,0,1));
        }
        addView(pairs,new LayoutParams(0,-1,6));
        LinearLayout actions=column();
        actions.addView(key("C"),new LayoutParams(-1,0,1));
        actions.addView(key("⌫"),new LayoutParams(-1,0,1));
        actions.addView(key("="),new LayoutParams(-1,0,2));
        addView(actions,new LayoutParams(0,-1,3));
        show();
    }

    /** Styled like the other screens' dialogs, and keeps the system bars hidden afterwards. */
    private void confirmClear() {
        AlertDialog dialog=new AlertDialog.Builder(getContext()).setTitle("Clear the tape?")
            .setMessage("All saved lines are removed.").setNegativeButton("Keep",null)
            .setPositiveButton("Clear",(closed,which)->{data.edit().remove("history").apply();show();}).create();
        dialog.show();
        if(dialog.getWindow()!=null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(DIGIT));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(SECONDARY);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(CLEAR_TEXT);
        dialog.setOnDismissListener(closed->getRootView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY));
    }
    private LinearLayout column() { LinearLayout view=new LinearLayout(getContext()); view.setOrientation(VERTICAL); return view; }
    private View rule() { View view=new View(getContext()); view.setBackgroundColor(BORDER); return view; }
    private Typeface face(int weight) {
        return new Typeface.Builder(getContext().getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' "+weight).build();
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color) {
        GradientDrawable shape=new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(4));
        return shape;
    }
    private TextView label(String value,float size,int color,Typeface font) {
        TextView text=new TextView(getContext()); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(font); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false);
        return text;
    }
    private TextView right(String value,float size,int color,Typeface font) {
        TextView text=label(value,size,color,font); text.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        return text;
    }
    private void fit(TextView text,int size) {
        text.setMaxLines(1);
        shrink(text,size);
    }
    /** Lowers the text size, never raising it above the given one, until the text fits its box. */
    private void shrink(TextView text,int size) {
        text.setAutoSizeTextTypeUniformWithConfiguration(6,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    private View key(String name) {
        boolean unit=name.equals("ft") || name.equals("in");
        boolean operator=OPERATORS.contains(name);
        boolean number=name.matches("[0-9.]");
        String face=name.equals("ft")?"′ ft":name.equals("in")?"″ in":name;
        int text=operator?OPERATOR_TEXT:name.equals("C")?CLEAR_TEXT:WHITE;
        int color=name.equals("=")?EQUALS:unit?UNIT:number?DIGIT:FUNCTION;
        TextView key=label(face,Type.HEADLINE,text,number?regular:medium);
        key.setGravity(Gravity.CENTER);
        key.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),rounded(color),null),dp(2)));
        key.setContentDescription(name.equals("ft")?"Feet":name.equals("in")?"Inches":name.equals("⌫")?"Delete":name.equals("C")?"Clear":name.equals("=")?"Equals":name);
        key.setOnClickListener(view->{ view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); press(name); });
        return key;
    }

    private void press(String key) {
        boolean unit=key.equals("ft") || key.equals("in");
        if(key.equals("C")) expression.setLength(0);
        else if(key.equals("⌫")) { if(expression.length()>0) expression.setLength(expression.length()-1); }
        else if(key.equals("=")) { remember(); return; }
        else if(unit && !followsNumber()) return;
        // A figure straight after ″ would be glued onto the converted length and give a wrong answer.
        else if(key.matches("[0-9.]") && expression.toString().endsWith("″")) return;
        else {
            // A second operator replaces the first; a minus may still follow × or ÷ to make a negative number.
            int last=expression.length()-1;
            if(last>=0 && OPERATORS.contains(key) && OPERATORS.indexOf(expression.charAt(last))>=0
                && !(key.equals("−") && "×÷".indexOf(expression.charAt(last))>=0)) expression.setLength(last);
            if(expression.length()<80) expression.append(key.equals("ft")?"′":key.equals("in")?"″":key);
        }
        show();
    }

    /** A unit mark only means something straight after a number. */
    private boolean followsNumber() {
        if(expression.length()==0) return false;
        char last=expression.charAt(expression.length()-1);
        return Character.isDigit(last) || last=='.';
    }

    private void copy(TextView result) {
        if(result.getText().length()==0 || expression.length()==0) return;
        ClipboardManager clipboard=(ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Archi Calc",result.getText()));
        Toast.makeText(getContext(),"Copied "+result.getText(),Toast.LENGTH_SHORT).show();
    }

    private void show() {
        showTape();
        entry.setText(expression.length()==0?"0":expression);
        kind.setTextColor(MUTED);
        answer=""; metricResult.setText(""); imperialResult.setText("");
        if(expression.length()==0) { kind.setText("READY · BARE NUMBERS ARE METRES"); return; }
        try {
            ArchiCalc.Measure result=ArchiCalc.measure(expression.toString());
            String metric=ArchiCalc.number(result.metric)+" "+result.metricUnit();
            String imperial=result.dimensions==1?ArchiCalc.feetAndInches(result.feet()):ArchiCalc.number(result.feet())+" "+result.feetUnit();
            kind.setText(result.dimensions==1?"LENGTH":result.dimensions==2?"AREA":"VOLUME");
            // Metric stays on top and imperial below it; the one matching what was typed is brighter.
            answer=result.imperial?imperial:metric;
            metricResult.setText(metric); imperialResult.setText(imperial);
            metricResult.setTextColor(result.imperial?SECONDARY:WHITE);
            imperialResult.setTextColor(result.imperial?WHITE:SECONDARY);
        } catch(IllegalArgumentException | ArithmeticException incomplete) {
            // Keep typing: no result until the expression is complete again.
            kind.setText("…");
        }
    }

    /** Past lines, newest first, each as its dimensions over its result; tapping one brings it back. */
    private void showTape() {
        tape.removeAllViews();
        for(String line:data.getString("history","").split("\n")) {
            if(line.isEmpty()) continue;
            String[] parts=line.split("  =  ",2);
            LinearLayout item=column(); item.setPadding(0,dp(5),0,dp(5));
            TextView line0=right(parts[0],Type.HEADLINE,MUTED,regular); fit(line0,(int)Type.HEADLINE); line0.setMaxLines(2);
            item.addView(line0,new LayoutParams(-1,dp(30)));
            if(parts.length>1) {
                TextView line1=right(parts[1],Type.HEADLINE,WHITE,medium); fit(line1,(int)Type.HEADLINE);
                item.addView(line1,new LayoutParams(-1,dp(30)));
            }
            item.setOnClickListener(v->{ expression.setLength(0); expression.append(parts[0]); show(); });
            tape.addView(item,0,new LayoutParams(-1,-2));
        }
        clearTape.setVisibility(tape.getChildCount()>0?View.VISIBLE:View.GONE);
        tapeScroll.post(()->tapeScroll.scrollTo(0,0));
    }

    /** Stores the finished line, keeping the most recent ones. An unfinished expression says so. */
    private void remember() {
        if(expression.length()==0) return;
        if(answer.isEmpty()) {
            kind.setText("CHECK THE EXPRESSION"); kind.setTextColor(CLEAR_TEXT);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            return;
        }
        // A dangling × adds nothing to the result, so it is not kept on the tape.
        String line=expression.toString().replaceAll("×+$","")+"  =  "+answer;
        String[] old=data.getString("history","").split("\n");
        StringBuilder kept=new StringBuilder();
        for(int i=Math.max(0,old.length-TAPE_LINES+1);i<old.length;i++) if(!old[i].isEmpty()) kept.append(old[i]).append('\n');
        data.edit().putString("history",kept.append(line).toString()).apply();
        expression.setLength(0); show();
    }
}
