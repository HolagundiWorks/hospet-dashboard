package local.dashboard;

import com.google.android.material.materialswitch.MaterialSwitch;
import android.app.Activity;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Water, breathing, sounds and reminders, below what Home shows first. */
final class HealthView extends LinearLayout {
    private final int BLACK=Md.SURFACE, WHITE=Md.ON_SURFACE, SECONDARY=Md.ON_SURFACE_VARIANT;
    private final int MUTED=Md.OUTLINE;
    private final int BLUE=Md.PRIMARY, CYAN=Md.PRIMARY, GREEN=Md.SUCCESS;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH);
    private final Activity activity;
    private final Typeface regular,medium,semibold;
    private final TextView wellnessNext;
    private LinearLayout wellnessBody,hydrationBody;
    private LocalDate renderedDay;
    private String renderedWater="";

    HealthView(Activity activity) {
        super(activity);
        this.activity=activity;
        regular=face(400); medium=face(500); semibold=face(600);
        setOrientation(VERTICAL); setBackgroundColor(BLACK); setPadding(dp(8),dp(4),dp(4),dp(8));

        wellnessNext=label("",Type.CAPTION,MUTED,regular);
        LinearLayout columns=row();
        // The most frequent first; reminder settings sit quietly underneath.
        hydrationBody=section(columns,"Hydration","",null);
        breathingButtons(section(columns,"Breathing","",null));
        soundDial(section(columns,"Sounds","Credits",this::soundCredits));
        addView(columns,new LayoutParams(-1,-2));
        View over=new View(activity); over.setBackgroundColor(Md.OUTLINE_VARIANT); addView(over,spaced(-1,dp(1),0));
        wellnessBody=row(); wellnessBody.setPadding(dp(Md.PAD),0,dp(Md.PAD),0); addView(wellnessBody,spaced(-1,dp(60),0));
        refresh();
    }

    private final int[] DIAL_ACCENTS={BLUE,GREEN,CYAN};

    /** The three exercises on one dial; see ModeDial for the gestures. Each ring's arcs are its breath phases. */
    private void breathingButtons(LinearLayout body) {
        BreathingPattern[] patterns=BreathingPattern.values();
        float[][] arcs=new float[patterns.length][];
        for(int i=0;i<patterns.length;i++) {
            arcs[i]=new float[patterns[i].phases.length];
            for(int j=0;j<arcs[i].length;j++) arcs[i][j]=patterns[i].phases[j].seconds;
        }
        ModeDial dial=new ModeDial(activity,"breathing",patterns.length,DIAL_ACCENTS,arcs,
            i->patterns[i].title+" · "+patterns[i].minutes+" min",i->"ic_breathe",
            i->{},i->BreathingSession.show(activity,patterns[i]));
        body.addView(dial,new LayoutParams(-1,dp(216)));
    }

    /** Music: tap to play or stop, swipe to change, even while it plays. */
    private void soundDial(LinearLayout body) {
        AmbientPlayer.Track[] modes=AmbientPlayer.Track.values();
        // Smooth, broken and long arcs: a different ring for each kind of music.
        float[][] arcs={{1,1,1},{1,1,1,1,1,1,1,1,1,1,1,1},{3,2,3,2}};
        ModeDial dial=new ModeDial(activity,"sound",modes.length,DIAL_ACCENTS,arcs,
            i->modes[i].title+(AmbientPlayer.playing()==modes[i]?" · playing":""),
            i->AmbientPlayer.playing()==modes[i]?"ic_pause":"ic_play",
            i->{ if(AmbientPlayer.playing()!=null) AmbientPlayer.play(activity,modes[i]); },
            i->{ if(AmbientPlayer.playing()==modes[i]) AmbientPlayer.stop(); else AmbientPlayer.play(activity,modes[i]); });
        AmbientPlayer.onStopped(()->{ if(AmbientPlayer.playing()==null) dial.refresh(); else dial.choose(AmbientPlayer.playing().ordinal()); });
        body.addView(dial,new LayoutParams(-1,dp(216)));
    }
    /** The music's licence asks for its author to be named where it is used. */
    private void soundCredits() {
        LinearLayout body=column();
        StringBuilder pieces=new StringBuilder();
        for(AmbientPlayer.Track track:AmbientPlayer.Track.values()) pieces.append(pieces.length()==0?"“":", “").append(track.piece).append('”');
        lineText(body,pieces+" by Kevin MacLeod (incompetech.com).",Type.BODY,WHITE);
        lineText(body,"Licensed under Creative Commons: By Attribution 4.0, creativecommons.org/licenses/by/4.0.",Type.BODY,SECONDARY);
        Popup.show(activity,"Music credits",body,560,Popup.close("Close"));
    }

    /** Puts an icon in front of a label, sized to sit with its text. */
    private TextView icon(TextView text,String name,int color) {
        android.graphics.drawable.Drawable drawable=activity.getDrawable(getResources().getIdentifier(name,"drawable",activity.getPackageName())).mutate();
        drawable.setTint(color); drawable.setBounds(0,0,dp(Md.ICON),dp(Md.ICON));
        text.setCompoundDrawablesRelative(drawable,null,null,null); text.setCompoundDrawablePadding(dp(8));
        return text;
    }
    private static String sectionIcon(String title) {
        switch(title) {
            case "Hydration": return "ic_drop";
            case "Breathing": return "ic_breathe";
            default: return "ic_sound";
        }
    }

    private Typeface face(int weight) {
        return Md.font(weight);
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }

    /** Half of Md.GAP on every side; the screen's own padding makes up the rest of the margin. */
    private LayoutParams spaced(int width,int height,float weight) {
        LayoutParams size=new LayoutParams(width,height,weight); size.setMargins(dp(4),dp(4),dp(4),dp(4));
        return size;
    }
    private TextView label(String value,float size,int color,Typeface font) {
        TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(font); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false);
        return text;
    }
    private TextView action(String value,Runnable click) {
        TextView sign=Popup.sign(activity,value,BLUE,click); if(sign!=null) return sign;
        TextView text=Md.button(activity,0,BLUE);
        text.setText(value); text.setTextSize(Type.BODY); text.setTypeface(medium);
        text.setPadding(dp(8),0,0,0); text.setOnClickListener(v->click.run());
        return text;
    }
    private LinearLayout section(LinearLayout parent,String title,String actionLabel,Runnable clicked) {
        LinearLayout panel=column(); panel.setPadding(dp(Md.PAD),dp(4),dp(Md.PAD),dp(8));
        // A hairline between one part and the next.
        if(parent.getChildCount()>0) { View line=new View(activity); line.setBackgroundColor(Md.OUTLINE_VARIANT); parent.addView(line,spaced(dp(1),-1,0)); }
        LinearLayout heading=row();
        heading.addView(icon(label(title,Type.TITLE,WHITE,semibold),sectionIcon(title),CYAN),new LayoutParams(0,dp(Md.TOUCH),1));
        if(clicked!=null) {
            TextView button=action(actionLabel,clicked);
            button.setContentDescription(title+" "+actionLabel);
            LayoutParams place=new LayoutParams(-2,dp(Md.TOUCH)); place.setMargins(dp(4),0,0,0); heading.addView(button,place);
        }

        panel.addView(heading);
        LinearLayout body=column();
        panel.addView(body,new LayoutParams(-1,-2)); parent.addView(panel,spaced(0,-2,1));
        return body;
    }
    private void lineText(LinearLayout parent,String value,float size,int color) {
        TextView text=label(value,size,color,regular); text.setPadding(0,dp(4),0,dp(4));
        parent.addView(text,new LayoutParams(-1,-2));
    }
    private void refresh() {
        renderedDay=LocalDate.now(PersonalData.HOSPET);
        renderHydration(); renderWellness();
        updateClock();
    }
    void updateClock() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET);
        if(!now.toLocalDate().equals(renderedDay)) { refresh(); return; }
        if(!renderedWater.equals(water())) renderHydration();
        WellnessSchedule.Slot next=WellnessReminder.next(activity);
        wellnessNext.setText(next==null?"All off":"Next · "+WellnessSchedule.LABELS[next.kind]+" · "+TIME.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)));
    }
    private String water() {
        return HydrationReminder.glassesToday(activity)+" / "+DashboardSettings.hydrationGoal(DashboardSettings.store(activity));
    }
    private void renderHydration() {
        hydrationBody.removeAllViews(); renderedWater=water();
        int glasses=HydrationReminder.glassesToday(activity),goal=DashboardSettings.hydrationGoal(DashboardSettings.store(activity));
        HydrationView water=new HydrationView(activity);
        water.show(glasses,goal);
        water.setOnClickListener(v->{HydrationReminder.logGlass(activity,false);renderHydration();});
        LinearLayout stage=column(); stage.setGravity(Gravity.CENTER);
        stage.setPadding(0,0,0,dp(16));  // level with the dials, which leave room for a caption
        stage.addView(water,new LayoutParams(dp(112),dp(112)));
        hydrationBody.addView(stage,new LayoutParams(-1,dp(216)));
    }
    /** The reminder switches in one row, led by the time of the next one. */
    private void renderWellness() {
        wellnessBody.removeAllViews();
        if(wellnessNext.getParent()!=null) ((LinearLayout)wellnessNext.getParent()).removeView(wellnessNext);
        LinearLayout heading=column(); heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(label("Reminders",Type.BODY,SECONDARY,semibold));
        wellnessNext.setSingleLine(true); wellnessNext.setPadding(0,dp(4),0,0);
        heading.addView(wellnessNext);
        wellnessBody.addView(heading,new LayoutParams(0,-1,.55f));
        for(int i=0;i<WellnessSchedule.LABELS.length;i++) {
            final int kind=i;
            LinearLayout entry=row(),text=column();
            text.addView(icon(label(WellnessSchedule.LABELS[i],Type.BODY,WHITE,medium),
                new String[]{"ic_stretch","ic_walk","ic_screen"}[i],SECONDARY));
            TextView times=label(WellnessSchedule.ROUTINES[i],Type.CAPTION,MUTED,regular);
            times.setSingleLine(true); times.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(times);
            LayoutParams words=new LayoutParams(0,-2,1); words.setMargins(0,0,dp(Md.GAP),0); entry.addView(text,words);
            MaterialSwitch toggle=new MaterialSwitch(activity); Md.style(toggle); toggle.setChecked(WellnessReminder.enabled(activity,i));
            toggle.setContentDescription("Enable "+WellnessSchedule.LABELS[i]+" reminders");
            toggle.setOnCheckedChangeListener((button,checked)->{WellnessReminder.setEnabled(activity,kind,checked);updateClock();});
            entry.addView(toggle,new LayoutParams(-2,dp(Md.TOUCH)));
            // A hairline between them keeps each switch with its own reminder.
            View line=new View(activity); line.setBackgroundColor(Md.OUTLINE_VARIANT);
            LayoutParams hair=new LayoutParams(dp(1),dp(32)); hair.setMargins(dp(Md.GAP),0,dp(Md.GAP),0);
            wellnessBody.addView(line,hair);
            wellnessBody.addView(entry,new LayoutParams(0,-1,1));

        }
    }
}
