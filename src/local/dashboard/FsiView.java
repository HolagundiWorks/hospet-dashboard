package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;

/**
 * What may be built on a plot: the city, roads and size on the left, the plot drawn to scale in the middle with the
 * keypad taking its place while a figure is typed, and the FAR, ground cover, setbacks and building lines on the right.
 */
final class FsiView extends LinearLayout {
    private static final String[] NAMES={"Front road","Site width","Site depth","Left road","Rear road","Right road"};
    private static final String[] KEYS={"front","width","depth","left","rear","right"};
    /** Which field holds the road of each side of the plot. */
    private static final int[] ROAD={0,3,4,5};
    private static final BigDecimal FOOT=new BigDecimal("0.3048");
    private final Activity activity;
    private final SharedPreferences data;
    private final MaterialButton city,metric,imperial;
    private final TextView[] values=new TextView[6];
    private final LinearLayout[] boxes=new LinearLayout[6];
    private final String[] typed=new String[6];
    /** After a change of unit: the exact metres behind the rounded figure on show, which holds until another is typed. */
    private final String[] shown=new String[6];
    private final double[] exact=new double[6];
    private final LinearLayout results,units;
    private final View keypad;
    private final ScrollView scroll;
    private final Plan plan;
    private Fsi.City chosen;
    private boolean feet,fresh;
    private int field=-1;
    private Fsi.Result result;
    private final double[] road=new double[4];

    FsiView(Activity activity) {
        super(activity);
        this.activity=activity;
        data=activity.getSharedPreferences("fsi",Context.MODE_PRIVATE);
        try { chosen=Fsi.City.valueOf(data.getString("city","HOSPET")); } catch(IllegalArgumentException gone) { chosen=Fsi.City.HOSPET; }
        feet=data.getBoolean("feet",false);
        for(int i=0;i<6;i++) {
            typed[i]=data.getString(KEYS[i],"");
            shown[i]=data.getString(KEYS[i]+"-shown",null);
            exact[i]=Double.longBitsToDouble(data.getLong(KEYS[i]+"-exact",0));
        }
        setBackgroundColor(Md.SURFACE); setPadding(dp(Md.MARGIN),dp(Md.GAP),dp(Md.GAP),dp(Md.MARGIN));

        LinearLayout inputs=column(); inputs.setPadding(dp(8),dp(8),dp(8),dp(8)); inputs.setBackground(Md.shape(activity,Md.CONTAINER));
        LinearLayout top=new LinearLayout(activity);
        city=button("",Md.SECONDARY_CONTAINER,this::chooseCity); city.setMaxLines(1); city.setAutoSizeTextTypeUniformWithConfiguration(8,(int)Type.HEADER,1,android.util.TypedValue.COMPLEX_UNIT_SP); city.setPadding(dp(8),0,dp(8),0);
        top.addView(city,new LayoutParams(0,-1,1));
        metric=button("m",0,()->unit(false)); imperial=button("ft",0,()->unit(true));
        LayoutParams first=new LayoutParams(dp(38),-1); first.setMargins(dp(6),0,0,0);
        top.addView(metric,first); top.addView(imperial,new LayoutParams(dp(38),-1));
        inputs.addView(top,new LayoutParams(-1,0,1));
        for(int i=0;i<6;i++) {
            int index=i;
            LinearLayout box=new LinearLayout(activity); box.setPadding(dp(10),0,dp(10),0);
            box.addView(label(NAMES[i],Type.BODY,Md.ON_SURFACE_VARIANT,500),new LayoutParams(-2,-1));
            values[i]=label("",Type.TITLE,Md.ON_SURFACE,600); values[i].setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            values[i].setSingleLine(true);
            box.addView(values[i],new LayoutParams(0,-1,1));
            box.setOnClickListener(v->choose(field==index?-1:index));
            boxes[i]=box;
            LayoutParams size=new LayoutParams(-1,0,1); size.setMargins(0,dp(i==3?10:4),0,0);
            inputs.addView(box,size);
        }
        addView(inputs,new LayoutParams(0,-1,30));

        FrameLayout middle=new FrameLayout(activity);
        plan=new Plan(activity); plan.setBackground(Md.shape(activity,Md.CONTAINER));
        middle.addView(plan,new FrameLayout.LayoutParams(-1,-1));
        units=new LinearLayout(activity); keypad=keypad();
        middle.addView(keypad,new FrameLayout.LayoutParams(-1,-1));
        LayoutParams center=new LayoutParams(0,-1,32); center.setMargins(dp(Md.GAP),0,dp(Md.GAP),0);
        addView(middle,center);

        scroll=new ScrollView(activity); scroll.setBackground(Md.shape(activity,Md.CONTAINER));
        results=column(); results.setPadding(dp(Md.PAD),dp(10),dp(Md.PAD),dp(10));
        scroll.addView(results);
        addView(scroll,new LayoutParams(0,-1,38));
        choose(-1);
    }

    private View keypad() {
        LinearLayout pad=column(); pad.setBackgroundColor(Md.SURFACE);
        for(String[] keys:new String[][]{{"7","8","9"},{"4","5","6"},{"1","2","3"},{"0",".","⌫"},{"ft","in","C"},{"Next","Done"}}) {
            LinearLayout line=keys[0].equals("ft")?units:new LinearLayout(activity);
            for(String name:keys) line.addView(Md.framed(key(name)),new LayoutParams(0,-1,1));
            pad.addView(line,new LayoutParams(-1,0,1));
        }
        return pad;
    }

    private View key(String name) {
        boolean unit=name.equals("ft") || name.equals("in"),number=name.matches("[0-9.]");
        int fill=name.equals("Done")?Md.PRIMARY_CONTAINER:unit?Md.TERTIARY_CONTAINER:number?Md.CONTAINER_HIGH:Md.SECONDARY_CONTAINER;
        TextView key=Md.button(activity,fill,name.equals("C")?Md.ERROR:Md.ON_SURFACE);
        key.setText(name.equals("ft")?"′ ft":name.equals("in")?"″ in":name);
        key.setTextSize(Type.HEADLINE); key.setTypeface(Md.font(number?400:500)); key.setIncludeFontPadding(false);
        key.setContentDescription(name.equals("ft")?"Feet":name.equals("in")?"Inches":name.equals("⌫")?"Delete":name.equals("C")?"Clear":name);
        key.setOnClickListener(v->{ v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); press(name); });
        return key;
    }

    private void press(String key) {
        if(key.equals("Done")) { choose(-1); return; }
        if(key.equals("Next")) { choose(field==5?-1:field+1); return; }
        String text=typed[field];
        if(key.equals("C")) text="";
        else if(key.equals("⌫")) { if(!text.isEmpty()) text=text.substring(0,text.length()-1); }
        else if(key.equals("ft") || key.equals("in")) {
            if(!feet || text.isEmpty() || !Character.isDigit(text.charAt(text.length()-1))) return;
            text+=key.equals("ft")?"'":"\"";
        } else {
            if(fresh) text="";
            if(text.length()<10) text+=key;
        }
        typed[field]=text; fresh=false; shown[field]=null;
        data.edit().putString(KEYS[field],text).remove(KEYS[field]+"-shown").apply();
        show();
    }

    private void choose(int index) {
        field=index; fresh=true;
        keypad.setVisibility(index<0?GONE:VISIBLE); plan.setVisibility(index<0?VISIBLE:GONE);
        show();
    }

    /** Puts the keypad away; false if it is not showing. */
    boolean back() { if(field<0) return false; choose(-1); return true; }

    /** Rewrites the figures in the other unit, so the plot stays the same. */
    private void unit(boolean inFeet) {
        if(feet==inFeet) return;
        SharedPreferences.Editor edit=data.edit().putBoolean("feet",inFeet);
        for(int i=0;i<6;i++) {
            double value=read(i);
            if(value<=0) continue;
            typed[i]=i==1 || i==2?Measurement.format(BigDecimal.valueOf(value),inFeet):plain(inFeet?value/.3:value);
            shown[i]=typed[i]; exact[i]=value;
            edit.putString(KEYS[i],typed[i]).putString(KEYS[i]+"-shown",shown[i]).putLong(KEYS[i]+"-exact",Double.doubleToLongBits(value));
        }
        feet=inFeet; edit.apply(); fresh=true; show();
    }

    private void chooseCity() {
        LinearLayout grid=column();
        Dialog[] open=new Dialog[1];
        LinearLayout line=null;
        Fsi.City[] all=Fsi.City.values();
        for(int i=0;i<all.length;i++) {
            if(i%4==0) { line=new LinearLayout(activity); line.setWeightSum(4); grid.addView(line,new LayoutParams(-1,dp(48))); }
            Fsi.City each=all[i];
            MaterialButton pick=button(each.title,each==chosen?Md.PRIMARY:Md.SECONDARY_CONTAINER,()->{
                chosen=each; data.edit().putString("city",each.name()).apply(); open[0].dismiss(); show();
            });
            if(each==chosen) pick.setTextColor(Md.ON_PRIMARY);
            line.addView(Md.framed(pick),new LayoutParams(0,-1,1));
        }
        open[0]=Popup.show(activity,"City",grid,680,Popup.close("Close"));
    }

    /** A field in metres: 0 when blank, -1 when it cannot be understood. */
    private double read(int index) {
        if(!typed[index].isEmpty() && typed[index].equals(shown[index])) return exact[index];
        try {
            BigDecimal value=Measurement.length(typed[index],feet);
            if(value==null) return 0;
            boolean size=index==1 || index==2;
            double metres=feet && !size?Fsi.roadFromFeet(value.divide(FOOT,MathContext.DECIMAL64).doubleValue()):Math.round(value.doubleValue()*1e6)/1e6;
            return metres<0 || metres>1000?-1:metres;
        } catch(IllegalArgumentException | ArithmeticException wrong) { return -1; }
    }

    private void show() {
        city.setText(chosen.title+"  ▾"); city.setContentDescription("City, "+chosen.title);
        for(MaterialButton side:new MaterialButton[]{metric,imperial}) {
            boolean on=(side==imperial)==feet;
            side.setBackgroundTintList(android.content.res.ColorStateList.valueOf(on?Md.SECONDARY_CONTAINER:Md.CONTAINER_HIGH));
            side.setTextColor(on?Md.ON_SURFACE:Md.OUTLINE); side.setSelected(on);
        }
        units.getChildAt(0).setAlpha(feet?1:.35f); units.getChildAt(1).setAlpha(feet?1:.35f);
        boolean wrong=false;
        for(int i=0;i<6;i++) {
            boolean needed=i<3;
            double value=read(i);
            wrong|=value<0;
            String text=typed[i];
            if(text.isEmpty()) text=needed?"Enter":"None";
            else if(!feet) text+=" m";
            else if(text.matches("[0-9.]+")) text+=" ft";
            values[i].setText(text);
            values[i].setTextColor(value<0?Md.ERROR:typed[i].isEmpty()?Md.OUTLINE:Md.ON_SURFACE);
            GradientDrawable shape=Md.shape(activity,Md.CONTAINER_HIGH);
            if(i==field) shape.setStroke(dp(2),Md.PRIMARY);
            boxes[i].setBackground(shape); boxes[i].setContentDescription(NAMES[i]+", "+text);
        }
        for(int i=0;i<4;i++) road[i]=Math.max(0,read(ROAD[i]));
        results.removeAllViews(); result=null; scroll.scrollTo(0,0);
        if(wrong) message("One of the figures cannot be read. Check the one in red.",Md.ERROR);
        else try {
            result=Fsi.calculate(chosen,read(1),read(2),road);
            fill();
        } catch(IllegalArgumentException refusal) { message(refusal.getMessage(),Md.ON_SURFACE_VARIANT); }
        plan.invalidate();
    }

    private void message(String text,int color) {
        TextView view=label(text,Type.TITLE,color,500); view.setLineSpacing(dp(2),1);
        results.addView(view,new LayoutParams(-1,-2));
    }

    private void fill() {
        LinearLayout heads=new LinearLayout(activity);
        heads.addView(head("FAR",Double.isNaN(result.far)?"—":String.format(Locale.ENGLISH,"%.2f",result.far),
            Double.isNaN(result.far)?"Ask the authority":area(result.floorArea())+" of floors"),new LayoutParams(0,-2,1));
        heads.addView(head("Ground cover",Double.isNaN(result.coverage)?"—":plain(result.coverage)+"%",
            Double.isNaN(result.coverage)?"Not fixed":area(result.area*result.coverage/100)),new LayoutParams(0,-2,1));
        results.addView(heads);
        results.addView(line("Plot",area(result.area),Md.ON_SURFACE));
        results.addView(line("Largest ground floor",area(result.footprint()),Md.ON_SURFACE));
        rule("Setbacks");
        for(int i:new int[]{Fsi.FRONT,Fsi.REAR,Fsi.LEFT,Fsi.RIGHT})
            results.addView(line(Fsi.SIDES[i]+(result.confirm[i]?" · confirm":road[i]>0 && i!=Fsi.FRONT?" · road":""),length(result.setback[i]),result.confirm[i]?Md.WARNING:Md.ON_SURFACE));
        rule("Building line, from the road's centre");
        boolean any=false;
        for(int i=0;i<4;i++) if(!Double.isNaN(result.line[i])) {
            any=true;
            results.addView(line(Fsi.SIDES[i],length(result.line[i]),Md.ON_SURFACE));
            results.addView(line("  inside the plot",length(Math.max(0,result.inside[i])),Md.ON_SURFACE));
        }
        if(!any) results.addView(small("None fixed for "+(road[1]+road[2]+road[3]>0?"these road widths.":"this road width.")));
        rule("Check");
        for(String note:result.notes) results.addView(small("• "+note));
        for(int i=0;i<4;i++) if(!Double.isNaN(result.line[i])) { results.addView(small("• The building line assumes the plot starts half the road's width from its centre. Measure it on site.")); break; }
        if(feet) results.addView(small("• Roads in feet are read as planned metres: "+Fsi.SIDES[0].toLowerCase()+" road "+Fsi.metres(road[0])+"."));
        results.addView(small("• For one house up to "+Fsi.metres(result.height)+" high, on a rectangular plot zoned residential. Preliminary: confirm with the authority."));
        results.addView(small(chosen.title+" "+chosen.source+". From BYLO Calc."));
    }

    private View head(String name,String value,String below) {
        LinearLayout box=column();
        box.addView(label(name,Type.BODY,Md.ON_SURFACE_VARIANT,500));
        box.addView(label(value,Type.DISPLAY,Md.PRIMARY,600));
        box.addView(label(below,Type.CAPTION,Md.ON_SURFACE_VARIANT,400));
        box.setPadding(0,0,0,dp(6));
        return box;
    }
    private void rule(String name) {
        View rule=new View(activity); rule.setBackgroundColor(Md.OUTLINE_VARIANT);
        LayoutParams size=new LayoutParams(-1,dp(1)); size.setMargins(0,dp(6),0,dp(6)); results.addView(rule,size);
        results.addView(label(name,Type.BODY,Md.ON_SURFACE_VARIANT,600));
    }
    private View line(String name,String value,int color) {
        LinearLayout line=new LinearLayout(activity);
        line.addView(label(name,Type.BODY,color==Md.WARNING?color:Md.ON_SURFACE_VARIANT,400),new LayoutParams(0,-1,1));
        line.addView(label(value,Type.BODY,color,600),new LayoutParams(-2,-1));
        line.setMinimumHeight(dp(24));
        return line;
    }
    private View small(String text) {
        TextView view=label(text,Type.CAPTION,Md.ON_SURFACE_VARIANT,400); view.setPadding(0,dp(4),0,0); view.setLineSpacing(dp(1),1);
        return view;
    }

    private String length(double metres) {
        String inMetres=String.format(Locale.ENGLISH,"%.2f m",metres);
        return feet?ArchiCalc.feetAndInches(BigDecimal.valueOf(metres).divide(FOOT,MathContext.DECIMAL64))+" · "+inMetres:inMetres;
    }
    private String area(double metres) {
        return feet?String.format(Locale.ENGLISH,"%,.0f sq ft",metres/.09290304):String.format(Locale.ENGLISH,"%,.1f m²",metres);
    }
    private static String plain(double value) { return BigDecimal.valueOf(Math.round(value*100)/100.0).stripTrailingZeros().toPlainString(); }

    private MaterialButton button(String name,int fill,Runnable click) {
        MaterialButton button=Md.button(activity,fill,Md.ON_SURFACE);
        button.setText(name); button.setTextSize(Type.HEADER); button.setTypeface(Md.font(500));
        button.setOnClickListener(v->click.run());
        return button;
    }
    private TextView label(String value,float size,int color,int weight) {
        TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(Md.font(weight)); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false);
        return text;
    }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }

    /** The plot from above, front road at the foot: roads, what may be built on, and any building line. */
    private final class Plan extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Plan(Context context) { super(context); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setTypeface(Md.font(500)); paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,Type.CAPTION,getResources().getDisplayMetrics()));
            paint.setPathEffect(null); paint.setStyle(Paint.Style.FILL);
            if(result==null) { paint.setColor(Md.OUTLINE); canvas.drawText("The plot appears here",getWidth()/2f,getHeight()/2f,paint); return; }
            float edge=dp(34);
            float scale=(float)Math.min((getWidth()-2*edge)/result.width,(getHeight()-2*edge)/result.depth);
            float wide=(float)result.width*scale,tall=(float)result.depth*scale;
            float left=(getWidth()-wide)/2,top=(getHeight()-tall)/2,right=left+wide,bottom=top+tall;
            // Roads are strips of one depth; their widths are written on them.
            float strip=dp(20),gap=dp(4);
            for(int i=0;i<4;i++) {
                if(road[i]<=0) continue;
                float x1=left,y1=top,x2=right,y2=bottom;
                if(i==Fsi.FRONT) { y1=bottom+gap; y2=y1+strip; } else if(i==Fsi.REAR) { y2=top-gap; y1=y2-strip; }
                else if(i==Fsi.LEFT) { x2=left-gap; x1=x2-strip; } else { x1=right+gap; x2=x1+strip; }
                paint.setColor(Md.SECONDARY_CONTAINER); canvas.drawRect(x1,y1,x2,y2,paint);
                paint.setColor(Md.ON_SURFACE); write(canvas,Fsi.metres(road[i])+" road",(x1+x2)/2,(y1+y2)/2,i%2==1);
            }
            paint.setColor(Md.CONTAINER_HIGHEST); canvas.drawRect(left,top,right,bottom,paint);
            float a=left+(float)result.setback[Fsi.LEFT]*scale,b=right-(float)result.setback[Fsi.RIGHT]*scale;
            float c=top+(float)result.setback[Fsi.REAR]*scale,d=bottom-(float)result.setback[Fsi.FRONT]*scale;
            if(a<b && c<d) {
                paint.setColor(Md.PRIMARY_CONTAINER); canvas.drawRect(a,c,b,d,paint);
                paint.setColor(Md.ON_SURFACE); write(canvas,"Inside setbacks",(a+b)/2,(c+d)/2-dp(7),false);
                write(canvas,area(result.envelope()),(a+b)/2,(c+d)/2+dp(7),false);
            }
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(Md.ON_SURFACE_VARIANT); canvas.drawRect(left,top,right,bottom,paint);
            paint.setColor(Md.WARNING); paint.setStrokeWidth(dp(2)); paint.setPathEffect(new DashPathEffect(new float[]{dp(6),dp(4)},0));
            for(int i=0;i<4;i++) {
                if(Double.isNaN(result.inside[i]) || result.inside[i]<=0) continue;
                float in=(float)result.inside[i]*scale;
                if(i==Fsi.FRONT) canvas.drawLine(left,bottom-in,right,bottom-in,paint); else if(i==Fsi.REAR) canvas.drawLine(left,top+in,right,top+in,paint);
                else if(i==Fsi.LEFT) canvas.drawLine(left+in,top,left+in,bottom,paint); else canvas.drawLine(right-in,top,right-in,bottom,paint);
            }
            paint.setPathEffect(null); paint.setStyle(Paint.Style.FILL);
        }

        private void write(Canvas canvas,String text,float x,float y,boolean upright) {
            canvas.save(); if(upright) canvas.rotate(-90,x,y);
            canvas.drawText(text,x,y-(paint.ascent()+paint.descent())/2,paint);
            canvas.restore();
        }
    }
}
