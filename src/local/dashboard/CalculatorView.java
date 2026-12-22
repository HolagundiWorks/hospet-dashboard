package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Landscape architect's calculator: results on the left, numpad with feet and inches keys on the right. */
final class CalculatorView extends LinearLayout {
    private static final int BLACK=0xff000000, WHITE=0xfff4f4f4, SECONDARY=0xffc1c7cd, MUTED=0xffa2a9b0;
    private static final int KEY=0xff262626, KEY_UNIT=0xff0f62fe, KEY_OPERATOR=0xff393939, SUN=0xfffddc69;
    private final Typeface regular,semibold,mono;
    private final SharedPreferences data;
    private final TextView entry,main,other,history;
    private final StringBuilder expression=new StringBuilder();

    CalculatorView(Context context) {
        super(context);
        regular=face(400); semibold=face(600);
        mono=Typeface.createFromAsset(context.getAssets(),"IBMPlexMono-Regular.ttf");
        data=context.getSharedPreferences("calculator",Context.MODE_PRIVATE);
        setBackgroundColor(BLACK); setPadding(dp(17),dp(9),dp(9),dp(9));

        LinearLayout display=new LinearLayout(context); display.setOrientation(VERTICAL); display.setPadding(0,0,dp(14),0);
        display.addView(label("ARCHI CALC",14,WHITE,semibold),new LayoutParams(-1,dp(26)));
        history=label("",12,MUTED,regular); history.setGravity(Gravity.BOTTOM|Gravity.RIGHT); history.setMaxLines(4);
        display.addView(history,new LayoutParams(-1,0,1));
        entry=label("",24,SECONDARY,mono); entry.setGravity(Gravity.BOTTOM|Gravity.RIGHT); entry.setMaxLines(3);
        display.addView(entry,new LayoutParams(-1,-2));
        main=label("",34,SUN,semibold); other=label("",18,SECONDARY,regular);
        for(TextView result:new TextView[]{main,other}) {
            result.setGravity(Gravity.RIGHT); result.setSingleLine(true);
            result.setAutoSizeTextTypeUniformWithConfiguration(10,result==main?34:18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        display.addView(main,new LayoutParams(-1,dp(48)));
        display.addView(other,new LayoutParams(-1,dp(28)));
        addView(display,new LayoutParams(0,-1,2));

        LinearLayout pad=new LinearLayout(context); pad.setOrientation(VERTICAL);
        String[][] rows={{"7","8","9","÷","⌫","C"},{"4","5","6","×","(",")"},{"1","2","3","−","ft ′"},{"0",".","=","+","in ″"}};
        for(String[] keys:rows) {
            LinearLayout row=new LinearLayout(context);
            for(String key:keys) row.addView(key(key),new LayoutParams(0,-1,key.length()>2?2:1));
            pad.addView(row,new LayoutParams(-1,0,1));
        }
        addView(pad,new LayoutParams(0,-1,3));
        show();
    }

    private Typeface face(int weight) {
        return new Typeface.Builder(getContext().getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' "+weight).build();
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView label(String value,float size,int color,Typeface font) {
        TextView text=new TextView(getContext()); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(font); text.setIncludeFontPadding(false);
        return text;
    }

    private TextView key(String name) {
        boolean unit=name.endsWith("′") || name.endsWith("″");
        TextView key=label(name,unit?24:26,name.equals("=")?BLACK:WHITE,semibold);
        key.setGravity(Gravity.CENTER);
        GradientDrawable background=new GradientDrawable();
        background.setCornerRadius(dp(5));
        background.setColor(unit?KEY_UNIT:name.equals("=")?SUN:name.matches("[0-9.]")?KEY:KEY_OPERATOR);
        key.setBackground(new android.graphics.drawable.InsetDrawable(background,dp(3)));
        key.setContentDescription(name.equals("ft ′")?"Feet":name.equals("in ″")?"Inches":name.equals("⌫")?"Delete":name.equals("C")?"Clear":name);
        key.setClickable(true); key.setFocusable(true);
        key.setOnClickListener(view->{ view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); press(name); });
        return key;
    }

    private void press(String key) {
        if(key.equals("C")) expression.setLength(0);
        else if(key.equals("⌫")) { if(expression.length()>0) expression.setLength(expression.length()-1); }
        else if(key.equals("=")) { remember(); return; }
        else if((key.equals("ft ′") || key.equals("in ″")) && !followsNumber()) return;
        else if(expression.length()<80) expression.append(key.equals("ft ′")?"′":key.equals("in ″")?"″":key);
        show();
    }

    /** A unit mark only means something straight after a number. */
    private boolean followsNumber() {
        if(expression.length()==0) return false;
        char last=expression.charAt(expression.length()-1);
        return Character.isDigit(last) || last=='.';
    }

    private void show() {
        entry.setText(expression.length()==0?"0":expression);
        history.setText(data.getString("history",""));
        if(expression.length()==0) { main.setText(""); other.setText("Feet, inches and metres · × for area and volume"); return; }
        try {
            ArchiCalc.Measure result=ArchiCalc.measure(expression.toString());
            String metric=ArchiCalc.number(result.metric)+" "+result.metricUnit();
            String imperial=result.dimensions==1?ArchiCalc.feetAndInches(result.feet()):ArchiCalc.number(result.feet())+" "+result.feetUnit();
            main.setText(result.imperial?imperial:metric);
            other.setText(result.imperial?metric:imperial);
        } catch(IllegalArgumentException | ArithmeticException incomplete) {
            // Keep typing: the last result is cleared until the expression is complete again.
            main.setText(""); other.setText("…");
        }
    }

    /** Stores the finished line; the four most recent are kept. */
    private void remember() {
        if(expression.length()==0 || main.getText().length()==0) return;
        String line=expression+"  =  "+main.getText();
        String[] old=data.getString("history","").split("\n");
        StringBuilder kept=new StringBuilder();
        for(int i=Math.max(0,old.length-3);i<old.length;i++) if(!old[i].isEmpty()) kept.append(old[i]).append('\n');
        data.edit().putString("history",kept.append(line).toString()).apply();
        history.setText(data.getString("history",""));
        expression.setLength(0); entry.setText("0");
    }
}
