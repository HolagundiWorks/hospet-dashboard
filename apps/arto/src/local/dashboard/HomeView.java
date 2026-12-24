package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;

/** ARTO's dashboard: everything that ARLU shows side by side, in cards one under the other. */
final class HomeView extends ScrollView {
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("h:mm",Locale.ENGLISH), HALF=DateTimeFormatter.ofPattern("a",Locale.ENGLISH);
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEE, d MMMM yyyy",Locale.ENGLISH), NEXT=DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a",Locale.ENGLISH);
    private final Activity activity; private final PersonalData data; private final Outside outside;
    private final TextView time,half,date,place,sunTimes,agenda,temperature,sky,range,aqi,quality,dust,wind,rise,set,tithi,paksha,until;
    private final ImageView moon,arrow; private final LinearLayout days,lunar; private boolean open; private final SunView sun;
    final PomodoroView focus;
    private Almanac almanac; private String almanacFor="",told=""; private JSONArray path; private String pathFor=""; private long minute;

    /** `plan` opens Plan, `city` the choice of the place, `changed` runs after the timer was touched. */
    HomeView(Activity activity,Outside outside,Runnable plan,Runnable city) {
        super(activity); this.activity=activity; this.outside=outside; data=new PersonalData(activity);
        setVerticalScrollBarEnabled(false); LinearLayout all=column(); all.setPadding(dp(Md.MARGIN),0,dp(Md.MARGIN),dp(Md.MARGIN)); addView(all);

        LinearLayout card=card(all),line=row(); time=label("",48,Md.ON_SURFACE,400); half=label("",Type.TITLE,Md.ON_SURFACE_VARIANT,500); half.setPadding(dp(6),0,0,dp(8)); line.setGravity(Gravity.BOTTOM); line.addView(time); line.addView(half); line.addView(new View(activity),new LinearLayout.LayoutParams(0,1,1));
        place=label("",Type.TITLE,Md.PRIMARY,500); place.setCompoundDrawablesWithIntrinsicBounds(icon("carbon_location",18,Md.PRIMARY),null,null,null); place.setCompoundDrawablePadding(dp(4)); place.setSingleLine(true); place.setEllipsize(TextUtils.TruncateAt.END); place.setMaxWidth(dp(150)); place.setMinHeight(dp(40)); place.setOnClickListener(v->city.run()); line.addView(place); card.addView(line);
        date=label("",Type.TITLE,Md.ON_SURFACE,500); line=row(); line.addView(date,new LinearLayout.LayoutParams(0,-2,1)); sunTimes=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,400); line.addView(sunTimes); card.addView(line,above(2));
        lunar=row(); lunar.setMinimumHeight(dp(48)); moon=new ImageView(activity) { @Override protected void onDraw(Canvas canvas) { Path disk=new Path(); disk.addCircle(getWidth()/2f,getHeight()/2f,getWidth()*.485f,Path.Direction.CW); canvas.save(); canvas.clipPath(disk); super.onDraw(canvas); canvas.restore(); } };
        android.graphics.ColorMatrix gray=new android.graphics.ColorMatrix(); gray.setSaturation(0); moon.setColorFilter(new android.graphics.ColorMatrixColorFilter(gray)); LinearLayout.LayoutParams disk=new LinearLayout.LayoutParams(dp(36),dp(36)); disk.setMargins(0,0,dp(12),0); lunar.addView(moon,disk);
        LinearLayout words=column(); tithi=label("",Type.HEADLINE,Md.ON_SURFACE,600); words.addView(tithi); paksha=label("",Type.BODY,Md.ON_SURFACE_VARIANT,400); words.addView(paksha,above(3)); lunar.addView(words,new LinearLayout.LayoutParams(0,-2,1)); until=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,400); until.setGravity(Gravity.RIGHT); lunar.addView(until);
        arrow=new ImageView(activity); arrow.setImageDrawable(icon("ic_expand",24,Md.ON_SURFACE_VARIANT)); lunar.addView(arrow,new LinearLayout.LayoutParams(dp(32),dp(24))); lunar.setOnClickListener(v->{ open=!open; fold(); }); card.addView(lunar,above(6)); days=column(); card.addView(days);
        agenda=label("",Type.BODY,Md.ON_SURFACE,400); agenda.setMaxLines(3); agenda.setMinHeight(dp(24)); agenda.setOnClickListener(v->plan.run()); card.addView(agenda,above(6));

        // The weather, the air, the sun and the wind of the place in one picture: what is known stands round the path of the sun.
        card=card(all); FrameLayout scene=new FrameLayout(activity); card.addView(scene); sun=new SunView(); FrameLayout.LayoutParams under=new FrameLayout.LayoutParams(-1,-2); under.topMargin=dp(34); scene.addView(sun,under);
        LinearLayout side=column(); temperature=label("",Type.DISPLAY,Md.ON_SURFACE,600); side.addView(temperature); sky=label("",Type.BODY,Md.ON_SURFACE,400); sky.setMaxWidth(dp(104)); sky.setMaxLines(2); side.addView(sky,above(2)); range=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,400); side.addView(range,above(4)); scene.addView(side,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
        side=column(); side.setGravity(Gravity.RIGHT); aqi=label("",Type.DISPLAY,Md.ON_SURFACE,600); aqi.setGravity(Gravity.RIGHT); side.addView(aqi); quality=label("",Type.BODY,Md.ON_SURFACE,400); quality.setMaxWidth(dp(104)); quality.setMaxLines(2); quality.setGravity(Gravity.RIGHT); side.addView(quality,above(2)); dust=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,400); dust.setGravity(Gravity.RIGHT); side.addView(dust,above(4)); scene.addView(side,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));
        rise=label("",Type.CAPTION,Md.ON_SURFACE,500); mark(rise,"carbon_sunrise"); scene.addView(rise,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.LEFT)); set=label("",Type.CAPTION,Md.ON_SURFACE,500); mark(set,"carbon_sunset"); scene.addView(set,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT));
        wind=label("",Type.CAPTION,Md.ON_SURFACE,500); wind.setGravity(Gravity.CENTER); wind.setMinHeight(dp(32)); wind.setOnClickListener(v->windRose()); card.addView(wind,above(2)); ((LinearLayout.LayoutParams)wind.getLayoutParams()).bottomMargin=-dp(8);

        card=card(all); FrameLayout round=new FrameLayout(activity); card.addView(round); round.addView(heading("carbon_timer","Daily focus"),new FrameLayout.LayoutParams(-2,-2)); focus=new PomodoroView(activity,()->{}); round.addView(focus,0,new FrameLayout.LayoutParams(dp(200),dp(200),Gravity.CENTER_HORIZONTAL));

        update();
    }

    /** Everything again, after another place or other settings were chosen. */
    void moved() { almanacFor=""; told=""; pathFor=""; minute=0; sun.moved(); refresh(); }

    /** Once a second while the screen shows. */
    void update() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET); time.setText(now.format(TIME)); half.setText(now.format(HALF)); focus.update();
        if(now.toEpochSecond()/60!=minute) refresh();
    }

    /** What changes with the minute, or with news from outside. */
    void refresh() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET); LocalDate today=now.toLocalDate(); minute=now.toEpochSecond()/60; int[] solar=Almanac.sun(today);
        date.setText(now.format(DATE)); place.setText(Place.name); place.setContentDescription("City: "+Place.name+". Change"); int light=solar[1]-solar[0]; sunTimes.setText("Daylight "+light/60+" h "+light%60+" min"); agenda.setText(agenda(now));
        double degrees=outside.temperature(); temperature.setText(Double.isNaN(degrees)?"--":Math.round(degrees)+"°C"); sky.setText(outside.sky()); range.setText(outside.range().replace("High ","").replace("Low ","").replace(" · "," / ")); range.setContentDescription(outside.range());
        double index=outside.aqi(); boolean known=!Double.isNaN(index); int number=(int)Math.round(index),color=!known?Md.ON_SURFACE_VARIANT:number<=50?Md.SUCCESS:number<=100?Md.WARNING:number<=150?Md.CAUTION:Md.ERROR; android.text.SpannableString figure=new android.text.SpannableString("AQI  "+(known?""+number:"--")); figure.setSpan(new android.text.style.RelativeSizeSpan(.5f),0,5,0); aqi.setText(figure); aqi.setTextColor(color); quality.setText(known?WeatherWords.air(number):"Unavailable"); quality.setTextColor(color); dust.setText("PM2.5 "+outside.dust().replace(" µg/m³","")); dust.setContentDescription("PM2.5 "+outside.dust());
        rise.setText(Almanac.clock(solar[0])); set.setText(Almanac.clock(solar[1])); sun.show(now,solar);
        MoonDisplay.Snapshot shown=outside.moon.snapshot(now.toInstant()); moon.setImageBitmap(shown.image); moon.setVisibility(shown.image==null?GONE:VISIBLE);
        panchanga(today,shown);
    }

    /** The Panchanga of today, or null while it is switched off. */
    private Almanac almanac(LocalDate today) {
        if(!Almanac.on(activity)) return null;
        String of=today+"/"+(Almanac.matha(activity) && outside.matha(today)!=null)+"/"+outside.events().available(); if(!of.equals(almanacFor)) { almanac=Almanac.of(activity,outside,today); almanacFor=of; }
        return almanac;
    }
    /** Of the Panchanga only the tithi shows, until it is opened. Switched off, the moon stands there by itself. */
    private void panchanga(LocalDate today,MoonDisplay.Snapshot shown) {
        Almanac now=almanac(today); String light=(shown.estimated?"~":"")+shown.illumination+"% illuminated",of=(now==null?"off":almanacFor+Place.name)+shown.phase+light; if(of.equals(told)) return;
        told=of; days.removeAllViews(); lunar.setClickable(now!=null); arrow.setVisibility(now==null?GONE:VISIBLE); until.setText("");
        if(now==null) { tithi.setText(shown.phase); paksha.setText(light); lunar.setContentDescription(shown.phase+", "+light); fold(); return; }
        String[] p=now.parts; tithi.setText(p[0]); paksha.setText(p[1]); until.setText(p[2].replace(", then ","\nthen ")); fold();
        cells("Nakshatra",p[3],now.nakshatraEnds,"Yoga",p[4],now.yogaEnds); cells("Karana",p[5],now.karanaEnds,"Rutu",p[6],"");
        LinearLayout line=row(); line.setBackground(Md.shape(activity,(Md.WARNING&0xffffff)|0x24000000)); line.setPadding(dp(12),dp(10),dp(12),dp(10)); line.addView(label("Rahu Kala",Type.BODY,Md.WARNING,500),new LinearLayout.LayoutParams(0,-2,1)); line.addView(label(now.rahu,Type.BODY,Md.WARNING,600)); days.addView(line,above(14)); days.addView(label("Moon: "+shown.phase+", "+light,Type.BODY,Md.ON_SURFACE,400),above(12));
        days.addView(label(p[7],Type.BODY,Md.ON_SURFACE,400),above(4)); days.addView(label(p[8],Type.BODY,Md.ON_SURFACE,400),above(4)); days.addView(label("National calendar: "+now.national,Type.BODY,Md.ON_SURFACE_VARIANT,400),above(4));
        days.addView(rule(),line(12)); if(!now.today.isEmpty()) days.addView(label("Today · "+now.today,Type.BODY,Md.ON_SURFACE,600),above(10));
        for(int i=0;i<now.coming.size();i++) days.addView(label(now.coming.get(i),Type.BODY,Md.ON_SURFACE_VARIANT,400),above(i==0 && now.today.isEmpty()?10:7));
        days.addView(label(now.source,Type.CAPTION,Md.OUTLINE,400),above(12)); fold();
    }
    private void fold() { boolean shown=open && lunar.isClickable(); days.setVisibility(shown?VISIBLE:GONE); arrow.setRotation(shown?180:0); if(lunar.isClickable()) lunar.setContentDescription(tithi.getText()+", "+paksha.getText()+". "+(shown?"Hide":"Show")+" the Panchanga"); }
    private void cells(String... six) {
        LinearLayout line=new LinearLayout(activity); line.setBaselineAligned(false);
        for(int i=0;i<6;i+=3) { LinearLayout cell=column(); cell.addView(label(six[i],Type.CAPTION,Md.OUTLINE,400)); cell.addView(label(six[i+1],Type.TITLE,Md.ON_SURFACE,500),above(3)); if(!six[i+2].isEmpty()) cell.addView(label(six[i+2],Type.CAPTION,Md.ON_SURFACE_VARIANT,400),above(3)); line.addView(cell,new LinearLayout.LayoutParams(0,-2,1)); }
        days.addView(line,above(14));
    }

    private String agenda(ZonedDateTime now) {
        int tasks=0; for(PersonalData.Entry task:data.tasks()) if(!data.done(task.id)) tasks++;
        String next=null; for(PersonalData.Entry entry:data.appointments()) if(entry.time>=System.currentTimeMillis()) { next=entry.text+" · "+NEXT.format(Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET)); break; }
        return Briefing.compose(now.getHour(),next,tasks,1,1);
    }

    /** The same as ARLU gives its page, with the place, and without the Panchanga while that is switched off. */
    JSONObject day(int battery,String charging) throws JSONException {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET); LocalDate today=now.toLocalDate(); int[] solar=Almanac.sun(today); JSONObject day=new JSONObject().put("place",Place.name); double degrees=outside.temperature(),index=outside.aqi();
        if(!Double.isNaN(degrees)) day.put("weather",new JSONObject().put("temperature",Math.round(degrees)+"°C").put("sky",outside.sky()).put("range",outside.range()).put("humidity",outside.humidity()).put("rain",outside.rain()).put("wind",outside.wind()));
        if(!Double.isNaN(index)) day.put("air",new JSONObject().put("aqi",Math.round(index)).put("quality",WeatherWords.air((int)Math.round(index))).put("dust",outside.dust()));
        String of=today+Place.name+Place.latitude;
        if(!of.equals(pathFor)) {
            JSONArray points=new JSONArray(); ZonedDateTime midnight=today.atStartOfDay(PersonalData.HOSPET);
            for(int at=solar[0];;at=Math.min(solar[1],at+10)) {
                SkyProjection.Horizontal up=new SkyProjection.SkyTime(midnight.plusMinutes(at).toInstant()).sun(); points.put(new JSONArray().put(at).put(Math.max(0,Math.round(up.altitude()*10)/10.0)).put(Math.round((Math.toDegrees(Math.atan2(up.east,up.north))+360)%360))); if(at>=solar[1]) break;
            }
            path=points; pathFor=of;
        }
        MoonDisplay.Snapshot lunar=outside.moon.snapshot(now.toInstant()); Almanac p=almanac(today); JSONArray coming=new JSONArray(); if(p!=null) for(String one:p.coming) coming.put(one);
        return day.put("sun",path).put("rahu",Almanac.rahu(today)).put("moon",new JSONObject().put("phase",lunar.phase).put("lit",(lunar.estimated?"~":"")+lunar.illumination+"% illuminated").put("picture",lunar.image!=null))
            .put("panchanga",p!=null).put("almanac",p==null?JSONObject.NULL:new JSONArray(Arrays.asList(p.parts))).put("festival",p==null?"":p.today).put("coming",coming).put("battery",battery<0?"--":battery+"%").put("charging",charging);
    }

    private void windRose() {
        TextView words=Popup.text(activity,(outside.wind().equals("--")?"The wind is not known now.":"Wind from "+outside.wind()+".")+"\n\nThe rose shows where it came from in the last 24 hours. In the picture of the sun’s path, the arrows go round the house as air would, and swirl behind it. Blue is below 25°C, red is warmer.",Type.BODY,Md.ON_SURFACE);
        int[] hours=outside.winds(); double from=outside.windFrom();
        View rose=new View(activity) {
            private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float cx=getWidth()/2f,cy=getHeight()/2f,r=getHeight()*.38f; int most=1; for(int one:hours) most=Math.max(most,one);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(Md.OUTLINE_VARIANT); for(int i=1;i<4;i++) c.drawCircle(cx,cy,r*i/3,paint);
                for(int i=0;i<8;i++) { double a=Math.toRadians(i*45-90); c.drawLine(cx,cy,cx+r*(float)Math.cos(a),cy+r*(float)Math.sin(a),paint); }
                paint.setStyle(Paint.Style.FILL); paint.setColor(Md.PRIMARY); for(int i=0;i<8;i++) if(hours[i]>0) { float l=r*hours[i]/most; c.drawArc(cx-l,cy-l,cx+l,cy+l,i*45-110,40,true,paint); }
                if(!Double.isNaN(from)) { c.save(); c.rotate((float)from,cx,cy); Path arrow=new Path(); arrow.moveTo(cx,cy-r); arrow.lineTo(cx-dp(5),cy+dp(5)); arrow.lineTo(cx,cy); arrow.lineTo(cx+dp(5),cy+dp(5)); arrow.close(); paint.setColor(Md.ON_SURFACE); c.drawPath(arrow,paint); c.restore(); }
                paint.setColor(Md.ON_SURFACE_VARIANT); paint.setTypeface(Md.font(500)); paint.setTextSize(sp(Type.CAPTION)); paint.setTextAlign(Paint.Align.CENTER); float low=paint.getTextSize()*.36f,out=r+dp(12);
                c.drawText("N",cx,cy-out+low,paint); c.drawText("S",cx,cy+out+low,paint); c.drawText("E",cx+out,cy+low,paint); c.drawText("W",cx-out,cy+low,paint);
            }
        };
        LinearLayout body=Popup.columns(activity,words,rose); rose.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(210))); Popup.show(activity,"Wind",body,480,Popup.close("Close"));
    }

    /** ARLU's sun path over a house with the wind around it. Drag along it to see the shadows at another time. */
    private final class SunView extends FrameLayout {
        /** The part of ARLU's screen that the picture is drawn in. */
        private static final float LEFT=-24, TOP=438, WIDE=593, HIGH=244;
        private SunPathDiagram diagram=new SunPathDiagram(Md.font(400)); private final View still,moving; private int now=720,preview=-1; private int[] solar={360,1080}; private float downX,downY; private boolean dragging;
        private final Runnable frame=this::frame, back=()->{ preview=-1; redraw(); };

        SunView() {
            super(HomeView.this.activity);
            still=new View(getContext()) { @Override protected void onDraw(Canvas c) { fit(c); diagram.drawScene(c,minute()); c.restore(); } }; still.setLayerType(LAYER_TYPE_HARDWARE,null);
            moving=new View(getContext()) { @Override protected void onDraw(Canvas c) { fit(c); diagram.drawMoving(c,minute(),outside.windFrom(),outside.windSpeed(),outside.temperature(),SystemClock.elapsedRealtime()); c.restore(); frame(); } };
            addView(still); addView(moving); setContentDescription("Path of the sun over a house, with its shadow and the wind"); diagram.prepare(LocalDate.now(PersonalData.HOSPET),solar[0],solar[1]);
        }
        private String air() { return (outside.wind().equals("--")?"Wind unavailable":outside.wind().equals("Calm")?"No wind":"Wind from "+outside.wind())+" · Humidity "+outside.humidity()+" · Rain "+outside.rain(); }
        private int minute() { return preview>=0?preview:now; }
        private void fit(Canvas c) { float s=getWidth()/WIDE; c.save(); c.scale(s,s); c.translate(-LEFT,-TOP); }
        /** The wind moves only while it blows and can be seen. */
        private void frame() { removeCallbacks(frame); if(!isShown() || !(outside.windSpeed()>0) || Double.isNaN(outside.windFrom())) return; if(getGlobalVisibleRect(new Rect())) moving.postInvalidateDelayed(60); else postDelayed(frame,500); }
        void moved() { diagram=new SunPathDiagram(Md.font(400)); preview=-1; }
        void show(ZonedDateTime at,int[] solar) { this.solar=solar; now=at.getHour()*60+at.getMinute(); diagram.prepare(at.toLocalDate(),solar[0],solar[1]); redraw(); }
        private void redraw() { still.invalidate(); moving.invalidate(); wind.setText(preview>=0?Almanac.clock(preview)+" · "+diagram.readout(preview):air()); wind.setTextColor(preview>=0?Md.WARNING:Md.ON_SURFACE); }
        @Override protected void onMeasure(int width,int height) { int wide=MeasureSpec.getSize(width); super.onMeasure(MeasureSpec.makeMeasureSpec(wide,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.round(wide*HIGH/WIDE),MeasureSpec.EXACTLY)); }
        @Override public boolean onTouchEvent(MotionEvent event) {
            float x=event.getX(),y=event.getY();
            switch(event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downX=x; downY=y; dragging=false; return true;
                case MotionEvent.ACTION_MOVE: if(!dragging && Math.abs(x-downX)>ViewConfiguration.get(getContext()).getScaledTouchSlop() && Math.abs(x-downX)>Math.abs(y-downY)) { dragging=true; getParent().requestDisallowInterceptTouchEvent(true); } break;
                case MotionEvent.ACTION_UP: if(!dragging) { dragging=true; performClick(); } removeCallbacks(back); postDelayed(back,4000); break;
                default: return true;
            }
            if(dragging) { float s=getWidth()/WIDE; removeCallbacks(back); preview=diagram.nearestMinute(x/s+LEFT,y/s+TOP); redraw(); if(event.getActionMasked()==MotionEvent.ACTION_UP) postDelayed(back,4000); }
            return true;
        }
        @Override public boolean performClick() { return super.performClick(); }
    }

    private float sp(float size) { return size*getResources().getDisplayMetrics().scaledDensity; }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private View rule() { View view=new View(activity); view.setBackgroundColor(Md.OUTLINE_VARIANT); return view; }
    private LinearLayout.LayoutParams line(int over) { LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(1)); size.setMargins(0,dp(over),0,0); return size; }
    private LinearLayout.LayoutParams above(int over) { LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2); size.setMargins(0,dp(over),0,0); return size; }
    private LinearLayout card(LinearLayout all) { LinearLayout card=column(); card.setBackground(Md.shape(activity,Md.CONTAINER)); card.setPadding(dp(Md.PAD),dp(Md.PAD),dp(Md.PAD),dp(Md.PAD)); all.addView(card,above(all.getChildCount()==0?0:Md.GAP)); return card; }
    private TextView label(String value,float size,int color,int weight) { TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color); text.setTypeface(Md.font(weight)); text.setIncludeFontPadding(false); text.setGravity(Gravity.CENTER_VERTICAL); return text; }
    private Drawable icon(String name,int size,int color) { Drawable icon=activity.getDrawable(getResources().getIdentifier(name,"drawable",activity.getPackageName())).mutate(); icon.setTint(color); android.graphics.drawable.LayerDrawable sized=new android.graphics.drawable.LayerDrawable(new Drawable[]{icon}); sized.setLayerSize(0,dp(size),dp(size)); return sized; }
    private void mark(TextView text,String name) { text.setCompoundDrawablesWithIntrinsicBounds(icon(name,16,Md.OUTLINE),null,null,null); text.setCompoundDrawablePadding(dp(4)); }
    private View heading(String icon,String name) { return heading(icon,label(name,Type.TITLE,Md.ON_SURFACE,600)); }
    private View heading(String icon,TextView text) { text.setCompoundDrawablesWithIntrinsicBounds(icon(icon,18,Md.ON_SURFACE_VARIANT),null,null,null); text.setCompoundDrawablePadding(dp(8)); return text; }
}
