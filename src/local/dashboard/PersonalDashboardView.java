package local.dashboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The local-first Plan and Health screens. */
final class PersonalDashboardView extends LinearLayout {
    enum Page { PLAN, HEALTH }
    private static final int BLACK=0xff000000, WHITE=0xfff4f4f4, SECONDARY=0xffc1c7cd;
    private static final int MUTED=0xffa2a9b0, BORDER=0xff4d5358, LAYER=0xff262626;
    private static final int BLUE=0xff4589ff, CYAN=0xff33b1ff, GREEN=0xff6fdc8c;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH);
    private static final DateTimeFormatter EVENT=DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH);
    private static final int DIAL_SIZE=248;
    private final Activity activity;
    private final PersonalData data;
    private final Typeface regular,medium,semibold;
    private final TextView headerTime,prompt,agendaCountdown,wellnessNext;
    private TextView briefing;
    private LinearLayout agendaBody,tasksBody,wellnessBody,followBody,hydrationBody;
    private PersonalData.Entry nextAppointment;
    private PomodoroView pomodoro;
    private LocalDate renderedDay;
    private String renderedWater="";

    PersonalDashboardView(Activity activity,Page page) {
        super(activity);
        this.activity=activity; data=new PersonalData(activity);
        regular=face(400); medium=face(500); semibold=face(600);
        setOrientation(VERTICAL); setBackgroundColor(BLACK); setPadding(dp(17),dp(9),dp(17),dp(9));
        LinearLayout header=row();
        TextView title=label(page==Page.PLAN?"PLAN / IST":"HEALTH / IST",Type.HEADER,WHITE,semibold);
        header.addView(title,new LayoutParams(dp(133),-1));
        prompt=label("",Type.HEADER,CYAN,semibold); prompt.setGravity(Gravity.CENTER);
        prompt.setOnClickListener(v->{
            if(HydrationReminder.promptActive(activity)) HydrationReminder.logGlass(activity,true);
            else WellnessReminder.dismiss(activity);
            updateClock();
        });
        header.addView(prompt,new LayoutParams(0,-1,1));
        headerTime=label("",Type.HEADER,SECONDARY,medium); headerTime.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        header.addView(headerTime,new LayoutParams(dp(185),-1));
        addView(header,new LayoutParams(-1,dp(34)));
        addView(rule(false),new LayoutParams(-1,dp(1)));

        agendaCountdown=label("",Type.HEADLINE,CYAN,semibold);
        wellnessNext=label("",Type.CAPTION,MUTED,regular);
        LinearLayout columns=row();
        if(page==Page.PLAN) {
            briefing=label("",Type.BODY,SECONDARY,regular); briefing.setSingleLine(true); briefing.setEllipsize(TextUtils.TruncateAt.END);
            briefing.setPadding(dp(13),0,dp(13),0);
            addView(briefing,new LayoutParams(-1,dp(30)));
            addView(rule(false),new LayoutParams(-1,dp(1)));
            pomodoro=new PomodoroView(activity,this::updateClock);
            // Daily focus down the left; tasks above follow-ups and site visits on the right.
            LinearLayout focus=column(); focus.setPadding(dp(13),dp(8),dp(13),dp(5));
            focus.addView(icon(label("Daily focus",Type.TITLE,WHITE,semibold),"carbon_timer",CYAN),new LayoutParams(-1,dp(29)));
            LinearLayout stage=column(); stage.setGravity(Gravity.CENTER);
            stage.addView(pomodoro,new LayoutParams(dp(DIAL_SIZE),dp(DIAL_SIZE)));
            focus.addView(stage,new LayoutParams(-1,0,1));
            columns.addView(focus,new LayoutParams(dp(DIAL_SIZE+26),-1));
            columns.addView(rule(true),new LayoutParams(dp(1),-1));
            LinearLayout right=column(),upper=row(),lower=row();
            tasksBody=section(upper,"Tasks","+",()->editTask(null));
            right.addView(upper,new LayoutParams(-1,dp(152)));
            right.addView(rule(false),new LayoutParams(-1,dp(1)));
            followBody=section(lower,"Follow-up","+",()->editFollowUp(null));
            lower.addView(rule(true),new LayoutParams(dp(1),-1));
            agendaBody=section(lower,"Site visits & meetings","+",()->editAppointment(null));
            right.addView(lower,new LayoutParams(-1,0,1));
            columns.addView(right,new LayoutParams(0,-1,1));
        } else {
            // Daily actions across the top, most frequent first; reminder settings sit quietly underneath.
            hydrationBody=section(columns,"Hydration","",null);
            columns.addView(rule(true),new LayoutParams(dp(1),-1));
            breathingButtons(section(columns,"Breathing","",null));
            columns.addView(rule(true),new LayoutParams(dp(1),-1));
            soundDial(section(columns,"Sounds","Credits",this::soundCredits));
        }
        addView(columns,new LayoutParams(-1,0,1));
        if(page==Page.HEALTH) {
            addView(rule(false),new LayoutParams(-1,dp(1)));
            wellnessBody=row(); wellnessBody.setPadding(dp(13),dp(6),0,0);
            addView(wellnessBody,new LayoutParams(-1,dp(64)));
        }
        refresh();
    }

    private static final int[] DIAL_ACCENTS={BLUE,GREEN,CYAN};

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
        body.addView(dial,new LayoutParams(-1,dp(236)));
    }

    /** Ambient sound: tap to play or stop, swipe to change, even while it plays. */
    private void soundDial(LinearLayout body) {
        AmbientSynth.Mode[] modes=AmbientSynth.Mode.values();
        // Smooth, broken and long arcs: a different ring for each sound.
        float[][] arcs={{1,1,1},{1,1,1,1,1,1,1,1,1,1,1,1},{3,2,3,2}};
        ModeDial dial=new ModeDial(activity,"sound",modes.length,DIAL_ACCENTS,arcs,
            i->modes[i].title+(AmbientPlayer.playing()==modes[i]?" · playing":""),
            i->AmbientPlayer.playing()==modes[i]?"ic_pause":"ic_play",
            i->{ if(AmbientPlayer.playing()!=null) AmbientPlayer.play(activity,modes[i]); },
            i->{ if(AmbientPlayer.playing()==modes[i]) AmbientPlayer.stop(); else AmbientPlayer.play(activity,modes[i]); });
        AmbientPlayer.onStopped(dial::refresh);
        body.addView(dial,new LayoutParams(-1,dp(236)));
    }
    /** The rain recording's licence asks for its author to be named where it is used. */
    private void soundCredits() {
        LinearLayout body=dialogBody();
        lineText(body,"Rain: “rain ambience” by alex36917, freesound.org/s/524605, CC BY 4.0 (creativecommons.org/licenses/by/4.0). Edited by Porrumentzio.",Type.BODY,WHITE);
        lineText(body,"Stream: by gluckose, freesound.org/s/333987, CC0.",Type.BODY,WHITE);
        lineText(body,"Fire: by ezwa, soundbible.com/1543, public domain.",Type.BODY,WHITE);
        lineText(body,"All three are copies from Blanket, github.com/rafaelmardojai/blanket. The other sounds are generated by this app.",Type.BODY,SECONDARY);
        dialog("Sound credits",body,null,null);
    }

    /** Puts an icon in front of a label, sized to sit with its text. */
    private TextView icon(TextView text,String name,int color) {
        android.graphics.drawable.Drawable drawable=activity.getDrawable(getResources().getIdentifier(name,"drawable",activity.getPackageName())).mutate();
        drawable.setTint(color); drawable.setBounds(0,0,dp(17),dp(17));
        text.setCompoundDrawablesRelative(drawable,null,null,null); text.setCompoundDrawablePadding(dp(8));
        return text;
    }
    private static String sectionIcon(String title) {
        switch(title) {
            case "Hydration": return "ic_drop";
            case "Breathing": return "ic_breathe";
            case "Sounds": return "ic_sound";
            case "Tasks": return "carbon_checkmark";
            case "Site visits & meetings": return "carbon_location";
            default: return "ic_followup";
        }
    }

    private Typeface face(int weight) {
        return new Typeface.Builder(activity.getAssets(),"IBMPlexSans.ttf").setFontVariationSettings("'wght' "+weight).build();
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private View rule(boolean vertical) { View view=new View(activity); view.setBackgroundColor(BORDER); return view; }
    private TextView label(String value,float size,int color,Typeface font) {
        TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(font); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false);
        return text;
    }
    private TextView action(String value,Runnable click) {
        TextView text=label(value,Type.BODY,BLUE,medium); text.setGravity(Gravity.CENTER);
        text.setPadding(dp(8),0,dp(2),0); text.setOnClickListener(v->click.run());
        return text;
    }
    private LinearLayout section(LinearLayout parent,String title,String actionLabel,Runnable clicked) {
        LinearLayout panel=column(); panel.setPadding(dp(13),dp(8),dp(13),dp(5));
        LinearLayout heading=row();
        heading.addView(icon(label(title,Type.TITLE,WHITE,semibold),sectionIcon(title),CYAN),new LayoutParams(0,dp(29),1));
        if(clicked!=null) heading.addView(action(actionLabel,clicked),new LayoutParams(-2,dp(29)));
        panel.addView(heading);
        LinearLayout body=column();
        ScrollView scroll=new ScrollView(activity); scroll.setVerticalScrollBarEnabled(false); scroll.addView(body);
        panel.addView(scroll,new LayoutParams(-1,0,1));
        parent.addView(panel,new LayoutParams(0,-1,1));
        return body;
    }
    private void lineText(LinearLayout parent,String value,float size,int color) {
        TextView text=label(value,size,color,regular); text.setPadding(0,dp(4),0,dp(4));
        parent.addView(text,new LayoutParams(-1,-2));
    }
    private void refresh() {
        renderedDay=LocalDate.now(PersonalData.HOSPET);
        if(agendaBody!=null) { renderAgenda(); renderTasks(); renderFollowUps(); }
        if(wellnessBody!=null) { renderHydration(); renderWellness(); }
        updateClock();
    }
    void updateClock() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET);
        if(!now.toLocalDate().equals(renderedDay)) { refresh(); return; }
        headerTime.setText(now.format(DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH)));
        String notice=HydrationReminder.promptActive(activity)?"Drink water · +1 glass":WellnessReminder.prompt(activity);
        prompt.setText(notice); prompt.setClickable(!notice.isEmpty());
        if(nextAppointment!=null) {
            long minutes=Math.max(0,(nextAppointment.time-System.currentTimeMillis()+59999)/60000);
            if(nextAppointment.time<System.currentTimeMillis()) renderAgenda();
            else agendaCountdown.setText(minutes>=1440?minutes/1440+"d "+minutes%1440/60+"h":minutes>=60?minutes/60+"h "+minutes%60+"m":minutes+" min");
        }
        if(briefing!=null) briefing.setText(briefingText(now));
        if(pomodoro!=null) pomodoro.update();
        if(wellnessBody!=null) {
            if(!renderedWater.equals(water())) renderHydration();
            WellnessSchedule.Slot next=WellnessReminder.next(activity);
            wellnessNext.setText(next==null?"All off":"Next · "+WellnessSchedule.LABELS[next.kind]+" · "+TIME.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)));
        }
    }
    private String briefingText(ZonedDateTime now) {
        int tasks=0;
        for(PersonalData.Entry task:data.tasks()) if(!data.done(task.id)) tasks++;
        String appointment=nextAppointment==null?null:nextAppointment.text+" · "+EVENT.format(Instant.ofEpochMilli(nextAppointment.time).atZone(PersonalData.HOSPET));
        return Briefing.compose(now.getHour(),appointment,tasks,
            HydrationReminder.glassesToday(activity),DashboardSettings.hydrationGoal(DashboardSettings.store(activity)));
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
        stage.addView(water,new LayoutParams(dp(113),dp(113)));
        hydrationBody.addView(stage,new LayoutParams(-1,dp(236)));
    }
    private void renderAgenda() {
        agendaBody.removeAllViews(); nextAppointment=null;
        List<PersonalData.Entry> entries=data.appointments(); long now=System.currentTimeMillis();
        for(PersonalData.Entry entry:entries) if(entry.time>=now) { nextAppointment=entry; break; }
        if(nextAppointment==null) lineText(agendaBody,"Nothing scheduled",Type.BODY,MUTED);
        else {
            PersonalData.Entry next=nextAppointment;
            TextView title=label(next.text,Type.TITLE,WHITE,semibold); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END);
            title.setOnClickListener(v->editAppointment(next)); agendaBody.addView(title,new LayoutParams(-1,dp(27)));
            lineText(agendaBody,EVENT.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)),Type.CAPTION,SECONDARY);
            agendaCountdown.setText(""); agendaBody.addView(agendaCountdown,new LayoutParams(-1,dp(30)));
        }
        for(PersonalData.Entry entry:entries) {
            if(nextAppointment!=null && entry.id.equals(nextAppointment.id)) continue;
            TextView item=label((entry.time<now?"Past · ":"")+EVENT.format(Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET))+" · "+entry.text,Type.CAPTION,SECONDARY,regular);
            item.setSingleLine(true); item.setEllipsize(TextUtils.TruncateAt.END); item.setOnClickListener(v->editAppointment(entry));
            agendaBody.addView(item,new LayoutParams(-1,dp(26)));
        }
    }
    private CheckBox check(boolean done,boolean enabled,Runnable changed) {
        CheckBox checkbox=new CheckBox(activity); checkbox.setChecked(done); checkbox.setEnabled(enabled);
        checkbox.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{BLUE,MUTED}));
        checkbox.setPadding(0,0,0,0); checkbox.setOnCheckedChangeListener((button,checked)->changed.run());
        return checkbox;
    }
    private void renderTasks() {
        checklist(tasksBody,data.tasks(),"No tasks yet",this::editTask,this::renderTasks);
    }
    private void renderFollowUps() {
        checklist(followBody,data.followUps(),"No follow-ups",this::editFollowUp,this::renderFollowUps);
    }
    /** Tick to finish an item; tap its text to change or delete it. */
    private void checklist(LinearLayout body,List<PersonalData.Entry> items,String empty,
            java.util.function.Consumer<PersonalData.Entry> edit,Runnable again) {
        body.removeAllViews();
        if(items.isEmpty()) lineText(body,empty,Type.BODY,MUTED);
        for(PersonalData.Entry item:items) {
            boolean done=data.done(item.id);
            LinearLayout entry=row();
            CheckBox box=check(done,true,()->{data.done(item.id,!data.done(item.id));again.run();updateClock();});
            box.setContentDescription("Complete "+item.text); entry.addView(box,new LayoutParams(dp(32),dp(36)));
            TextView title=label(item.text,Type.BODY,done?MUTED:WHITE,medium);
            title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END); title.setOnClickListener(v->edit.accept(item));
            entry.addView(title,new LayoutParams(0,dp(36),1)); body.addView(entry);
        }
    }
    /** The reminder switches in one row, led by the time of the next one. */
    private void renderWellness() {
        wellnessBody.removeAllViews();
        if(wellnessNext.getParent()!=null) ((LinearLayout)wellnessNext.getParent()).removeView(wellnessNext);
        LinearLayout heading=column(); heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(label("Reminders",Type.BODY,SECONDARY,semibold));
        wellnessNext.setSingleLine(true); wellnessNext.setPadding(0,dp(4),0,0);
        heading.addView(wellnessNext);
        wellnessBody.addView(heading,new LayoutParams(dp(176),-1));
        for(int i=0;i<WellnessSchedule.LABELS.length;i++) {
            final int kind=i;
            LinearLayout entry=row(),text=column();
            text.addView(icon(label(WellnessSchedule.LABELS[i],Type.BODY,WHITE,medium),
                new String[]{"ic_stretch","ic_walk","ic_screen"}[i],SECONDARY));
            TextView times=label(WellnessSchedule.ROUTINES[i],Type.CAPTION,MUTED,regular);
            times.setSingleLine(true); times.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(times);
            entry.addView(text,new LayoutParams(0,-2,1));
            Switch toggle=new Switch(activity); toggle.setChecked(WellnessReminder.enabled(activity,i));
            toggle.setContentDescription("Enable "+WellnessSchedule.LABELS[i]+" reminders");
            toggle.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{BLUE,MUTED}));
            toggle.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{0xff0f62fe,BORDER}));
            toggle.setOnCheckedChangeListener((button,checked)->{WellnessReminder.setEnabled(activity,kind,checked);updateClock();});
            entry.addView(toggle,new LayoutParams(-2,dp(48)));
            LayoutParams size=new LayoutParams(0,-1,1); size.setMargins(dp(8),0,dp(4),0);
            wellnessBody.addView(entry,size);
        }
    }    private EditText input(String value,String hint,boolean multiline) {
        EditText edit=new EditText(activity); edit.setText(value); edit.setHint(hint);
        edit.setTextColor(WHITE); edit.setHintTextColor(MUTED); edit.setTypeface(regular); edit.setTextSize(Type.BODY);
        edit.setBackgroundTintList(ColorStateList.valueOf(BLUE));
        edit.setSingleLine(!multiline);
        if(multiline) { edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); edit.setMinLines(3); edit.setGravity(Gravity.TOP); }
        return edit;
    }
    private LinearLayout dialogBody() { LinearLayout body=column(); body.setPadding(dp(22),dp(9),dp(22),dp(9)); return body; }
    private interface Save { boolean save(); }
    private void dialog(String title,LinearLayout body,Save save,Runnable delete) {
        ScrollView scroll=new ScrollView(activity); scroll.addView(body);
        AlertDialog.Builder builder=new AlertDialog.Builder(activity).setTitle(title).setView(scroll).setNegativeButton("Close",null);
        if(save!=null) builder.setPositiveButton("Save",null);
        if(delete!=null) builder.setNeutralButton("Delete",(d,w)->{delete.run();refresh();});
        AlertDialog dialog=builder.create(); dialog.show();
        if(dialog.getWindow()!=null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(LAYER));
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(SECONDARY);
        if(save!=null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(BLUE);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(save.save()){dialog.dismiss();refresh();}});
        }
        if(delete!=null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(0xffff8389);
        dialog.setOnDismissListener(d->activity.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY));
    }
    private void editTask(PersonalData.Entry task) {
        editItem("task",task,value->data.task(task==null?null:task.id,value),()->data.removeTask(task.id));
    }
    private void editFollowUp(PersonalData.Entry followUp) {
        editItem("follow-up",followUp,value->data.followUp(followUp==null?null:followUp.id,value),()->data.removeFollowUp(followUp.id));
    }
    private void editItem(String kind,PersonalData.Entry item,java.util.function.Consumer<String> store,Runnable delete) {
        LinearLayout body=dialogBody(); EditText edit=input(item==null?"":item.text,"Describe the "+kind,false); body.addView(edit);
        dialog((item==null?"New ":"Edit ")+kind,body,()->{
            String value=edit.getText().toString().trim(); if(value.isEmpty()){edit.setError("Enter the "+kind);return false;}
            store.accept(value); return true;
        },item==null?null:delete);
    }
    private static final class DateChoice {
        ZonedDateTime value;
        DateChoice(ZonedDateTime value){this.value=value;}
    }
    private void dateControls(LinearLayout body,DateChoice choice,Runnable changed) {
        LinearLayout controls=row();
        TextView date=action(choice.value.format(DateTimeFormatter.ofPattern("dd MMM yyyy")),()->{});
        TextView time=action(TIME.format(choice.value),()->{});
        date.setOnClickListener(v->new DatePickerDialog(activity,(picker,y,m,d)->{
            choice.value=ZonedDateTime.of(LocalDate.of(y,m+1,d),choice.value.toLocalTime(),PersonalData.HOSPET);
            date.setText(choice.value.format(DateTimeFormatter.ofPattern("dd MMM yyyy")));changed.run();
        },choice.value.getYear(),choice.value.getMonthValue()-1,choice.value.getDayOfMonth()).show());
        time.setOnClickListener(v->new TimePickerDialog(activity,(picker,h,m)->{
            choice.value=choice.value.withHour(h).withMinute(m).withSecond(0).withNano(0);
            time.setText(TIME.format(choice.value));changed.run();
        },choice.value.getHour(),choice.value.getMinute(),false).show());
        controls.addView(date,new LayoutParams(0,dp(44),1)); controls.addView(time,new LayoutParams(0,dp(44),1)); body.addView(controls);
    }
    private void editAppointment(PersonalData.Entry entry) {
        LinearLayout body=dialogBody(); EditText title=input(entry==null?"":entry.text,"Site or meeting",false);body.addView(title);
        DateChoice date=new DateChoice(entry==null?ZonedDateTime.now(PersonalData.HOSPET).plusHours(1).withSecond(0).withNano(0):Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET));
        dateControls(body,date,()->{});
        dialog(entry==null?"New site visit or meeting":"Edit site visit or meeting",body,()->{
            String value=title.getText().toString().trim(); if(value.isEmpty()){title.setError("Enter a title");return false;}
            data.appointment(entry==null?null:entry.id,value,date.value.toInstant().toEpochMilli());return true;
        },entry==null?null:()->data.removeAppointment(entry.id));
    }
}
