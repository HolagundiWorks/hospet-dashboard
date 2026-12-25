package local.dashboard;

import com.google.android.material.button.MaterialButton;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Landscape architect's calculator. Upright, the result, the entry, the tape and the keys stand one under the other. Wide, the result over a receipt-style tape on the left, and the entry over one even key grid on the
 * right with digits, then paired units, brackets and operators, then clear, delete and equals.
 */
final class CalculatorView extends LinearLayout {
    /** The result and the input panels are equally tall, so the tape and the keys start level. */
    private static final int TOP=108;
    private final int BLACK=Md.SURFACE, WHITE=Md.ON_SURFACE, SECONDARY=Md.ON_SURFACE_VARIANT, MUTED=Md.OUTLINE;
    private final int PANEL=Md.CONTAINER, DIGIT=Md.CONTAINER_HIGH, FUNCTION=Md.KEY, BORDER=Md.OUTLINE_VARIANT;
    private final int LINK=Md.PRIMARY, OPERATOR_TEXT=Md.ON_SURFACE, UNIT=Md.TERTIARY_CONTAINER, EQUALS=Md.action;
    private final int CLEAR_TEXT=Md.ERROR;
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
        boolean upright=Md.upright(context);
        regular=face(400); medium=face(500); semibold=face(600);
        mono=Md.font(400);
        data=TapeProvider.store(context);
        setBackgroundColor(BLACK); setPadding(dp(Md.MARGIN),dp(Md.GAP-2),dp(Md.MARGIN-2),dp(Md.below>0?Md.below:Md.MARGIN-2));

        // Left: the result over the tape. Right: what is being typed over the keys.
        LinearLayout left=column(),right=column();
        LinearLayout result=column(); result.setPadding(dp(Md.PAD),dp(8),dp(Md.PAD),dp(8));
        kind=label("",Type.CAPTION,MUTED,semibold);
        result.addView(kind,new LayoutParams(-1,dp(20)));
        metricResult=label("",Type.HEADLINE,WHITE,Md.font(600,Type.HEADLINE)); imperialResult=label("",Type.HEADLINE,WHITE,Md.font(600,Type.HEADLINE));
        for(TextView line:new TextView[]{metricResult,imperialResult}) {
            line.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL); fit(line,(int)Type.HEADLINE);
            line.setOnClickListener(v->copy(line));
        }
        result.addView(metricResult,new LayoutParams(-1,0,1));
        result.addView(rule(),new LayoutParams(-1,dp(1)));
        result.addView(imperialResult,new LayoutParams(-1,0,1));
        left.addView(result,new LayoutParams(-1,dp(TOP)));

        LinearLayout record=column(); record.setPadding(dp(Md.PAD),dp(4),dp(Md.PAD),dp(4));
        LinearLayout heading=new LinearLayout(context);
        heading.addView(label("Tape",Type.TITLE,WHITE,semibold),new LayoutParams(0,-1,1));
        MaterialButton clear=Md.button(context,0,LINK); clearTape=clear;
        clear.setContentDescription("Clear the tape"); clear.setTooltipText("Clear the tape"); clear.setTextSize(Type.BODY); clear.setTypeface(medium); clear.setPadding(0,0,0,0);
        android.graphics.drawable.Drawable trash=context.getDrawable(getResources().getIdentifier("ic_trash","drawable",context.getPackageName())).mutate();
        clear.setIcon(trash); clear.setIconTint(ColorStateList.valueOf(LINK)); clear.setIconSize(dp(Md.ICON)); clear.setIconPadding(0);
        clear.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        clearTape.setOnClickListener(v->confirmClear());
        LayoutParams clearSize=new LayoutParams(dp(Md.TOUCH),-1); clearSize.setMargins(0,0,-dp(Md.EDGE),0);
        heading.addView(clearTape,clearSize);
        record.addView(heading,new LayoutParams(-1,dp(32)));
        tape=column();
        tapeScroll=new ScrollView(context); tapeScroll.setVerticalScrollBarEnabled(false); tapeScroll.setFillViewport(true);
        tapeScroll.addView(tape);
        record.addView(tapeScroll,new LayoutParams(-1,0,1));
        LayoutParams recordSize=new LayoutParams(-1,0,1); recordSize.setMargins(0,dp(Md.GAP),0,0);
        left.addView(record,recordSize);
        // Keys stand 2dp inside their frames; the cards line up with what is seen of them.
        if(upright) {
            // What is typed stands under its result, as on paper, and the tape has the room that is left over the keys.
            setOrientation(VERTICAL); LinearLayout input=column(); entry=right("",Type.DISPLAY,WHITE,mono); entry.setMaxLines(2); shrink(entry,(int)Type.DISPLAY); input.setPadding(dp(Md.PAD),dp(4),dp(Md.PAD),dp(4)); input.addView(rule(),new LayoutParams(-1,dp(1))); input.addView(entry,new LayoutParams(-1,0,1)); input.addView(rule(),new LayoutParams(-1,dp(1)));
            LayoutParams inputSize=new LayoutParams(-1,dp(64)); inputSize.setMargins(0,dp(Md.GAP),0,0); left.addView(input,1,inputSize); LayoutParams top=new LayoutParams(-1,0,1); top.setMargins(0,0,dp(2),dp(Md.GAP-2)); addView(left,top);
            LinearLayout keys=column(); for(String[] four:new String[][]{{"(",")","ft","in"},{"C","⌫","÷","×"},{"7","8","9","−"},{"4","5","6","+"}}) { LinearLayout line=new LinearLayout(context); for(String name:four) line.addView(Md.framed(key(name)),new LayoutParams(0,-1,1)); keys.addView(line,new LayoutParams(-1,0,1)); }
            LinearLayout last=new LinearLayout(context),digits=column(); for(String[] three:new String[][]{{"1","2","3"},{"0","."}}) { LinearLayout line=new LinearLayout(context); for(String name:three) line.addView(Md.framed(key(name)),new LayoutParams(0,-1,name.equals("0")?2:1)); digits.addView(line,new LayoutParams(-1,0,1)); }
            last.addView(digits,new LayoutParams(0,-1,3)); last.addView(Md.framed(key("=")),new LayoutParams(0,-1,1)); keys.addView(last,new LayoutParams(-1,0,2)); addView(keys,new LayoutParams(-1,Math.min(dp(328),getResources().getDisplayMetrics().heightPixels*46/100))); show(); return;
        }
        LayoutParams leftSize=new LayoutParams(0,-1,11); leftSize.setMargins(0,dp(2),dp(Md.GAP-2),dp(2));
        addView(left,leftSize);

        LinearLayout input=column(); input.setPadding(dp(Md.PAD),dp(8),dp(Md.PAD),dp(8));
        entry=right("",Type.DISPLAY,WHITE,mono);
        // A long expression wraps and shrinks inside its box.
        entry.setMaxLines(3); shrink(entry,(int)Type.DISPLAY);
        input.addView(entry,new LayoutParams(-1,0,1));
        LayoutParams inputSize=new LayoutParams(-1,dp(TOP)); inputSize.setMargins(dp(2),dp(2),dp(2),dp(Md.GAP-2));
        right.addView(input,inputSize);
        LinearLayout pad=new LinearLayout(context);

        LinearLayout digits=column();
        for(String[] keys:new String[][]{{"7","8","9"},{"4","5","6"},{"1","2","3"},{"0","."}}) {
            LinearLayout row=new LinearLayout(context);
            for(String name:keys) row.addView(Md.framed(key(name)),new LayoutParams(0,-1,name.equals("0")?2:1));
            digits.addView(row,new LayoutParams(-1,0,1));
        }
        pad.addView(digits,new LayoutParams(0,-1,3));
        LinearLayout pairs=column();
        for(String[] pair:new String[][]{{"(",")"},{"ft","in"},{"÷","×"},{"−","+"}}) {
            LinearLayout row=new LinearLayout(context);
            for(String name:pair) row.addView(Md.framed(key(name)),new LayoutParams(0,-1,1));
            pairs.addView(row,new LayoutParams(-1,0,1));
        }
        pad.addView(pairs,new LayoutParams(0,-1,2));
        LinearLayout actions=column();
        actions.addView(Md.framed(key("C")),new LayoutParams(-1,0,1));
        actions.addView(Md.framed(key("⌫")),new LayoutParams(-1,0,1));
        actions.addView(Md.framed(key("=")),new LayoutParams(-1,0,2));
        pad.addView(actions,new LayoutParams(0,-1,1));
        right.addView(pad,new LayoutParams(-1,0,1));
        addView(right,new LayoutParams(0,-1,14));
        show();
    }

    private void confirmClear() {
        Popup.confirm((android.app.Activity)getContext(),"Clear the tape?","All saved lines are removed.","Keep","Clear",
            ()->{data.edit().remove("history").apply();show();});
    }
    private LinearLayout column() { LinearLayout view=new LinearLayout(getContext()); view.setOrientation(VERTICAL); return view; }
    private View rule() { View view=new View(getContext()); view.setBackgroundColor(BORDER); return view; }
    private Typeface face(int weight) {
        return Md.font(weight);
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color) {
        GradientDrawable shape=new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(Md.CORNER));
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
        int text=name.equals("=")?Md.onAction:operator?OPERATOR_TEXT:WHITE;
        int color=name.equals("=")?EQUALS:unit?UNIT:number?DIGIT:FUNCTION;
        TextView key=Md.button(getContext(),color,text);
        key.setText(face); key.setTextSize(Type.HEADLINE); key.setTypeface(number?regular:medium); key.setIncludeFontPadding(false);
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
        clipboard.setPrimaryClip(ClipData.newPlainText(App.NAME,result.getText()));
        Md.toast(this,"Copied "+result.getText());
    }

    /** What is being typed, to keep it when the screen is built again. */
    String typed() { return expression.toString(); }
    void type(String text) { expression.setLength(0); expression.append(text); show(); }

    void show() {
        showTape();
        entry.setText(expression.length()==0?"0":expression);
        kind.setTextColor(MUTED);
        answer=""; metricResult.setText(""); imperialResult.setText("");
        if(expression.length()==0) {
            kind.setText(""); metricResult.setText("0 m"); imperialResult.setText("0 ft");
            metricResult.setTextColor(Md.OUTLINE); imperialResult.setTextColor(Md.OUTLINE);
            return;
        }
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
            LinearLayout item=column(); item.setPadding(0,dp(4),0,dp(4));
            TextView line0=right(parts[0],Type.HEADLINE,MUTED,mono); fit(line0,(int)Type.HEADLINE); line0.setMaxLines(2);
            item.addView(line0,new LayoutParams(-1,dp(28)));
            if(parts.length>1) {
                TextView line1=right(parts[1],Type.HEADLINE,WHITE,Md.font(600,Type.HEADLINE)); fit(line1,(int)Type.HEADLINE);
                item.addView(line1,new LayoutParams(-1,dp(28)));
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
        data.edit().putString("history",TapeProvider.join(data.getString("history",""),line)).apply();
        expression.setLength(0); show();
    }
}
