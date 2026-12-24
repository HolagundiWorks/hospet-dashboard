package local.dashboard;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.materialswitch.MaterialSwitch;
import android.app.Activity;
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
    private final int BLACK=Md.SURFACE, WHITE=Md.ON_SURFACE, SECONDARY=Md.ON_SURFACE_VARIANT;
    private final int MUTED=Md.OUTLINE, BORDER=Md.OUTLINE_VARIANT, LAYER=Md.CONTAINER_HIGH;
    private final int BLUE=Md.PRIMARY, CYAN=Md.PRIMARY, GREEN=Md.SUCCESS;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH);
    private static final DateTimeFormatter EVENT=DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH);
    private final Activity activity;
    private final PersonalData data;
    private final Typeface regular,medium,semibold;
    private final TextView agendaCountdown,wellnessNext;
    private LinearLayout agendaBody,tasksBody,wellnessBody,followBody,hydrationBody;
    private PersonalData.Entry nextAppointment;
    private LocalDate renderedDay;
    private String renderedWater="";

    PersonalDashboardView(Activity activity,Page page) {
        super(activity);
        this.activity=activity; data=new PersonalData(activity);
        regular=face(400); medium=face(500); semibold=face(600);
        setOrientation(VERTICAL); setBackgroundColor(BLACK); setPadding(dp(8),dp(4),dp(Md.upright(activity)?8:4),dp(8));

        agendaCountdown=label("",Type.HEADLINE,CYAN,semibold);
        wellnessNext=label("",Type.CAPTION,MUTED,regular);
        // Beside each other, or on an upright screen one over the other.
        LinearLayout columns=Md.upright(activity)?column():row();
        if(page==Page.PLAN) {
            tasksBody=section(columns,"Tasks","+",()->editTask(null));
            followBody=section(columns,"Follow-up","+",()->editFollowUp(null));
            agendaBody=section(columns,"Site visits/meetings","+",()->editAppointment(null));
        } else {
            // Daily actions across the top, most frequent first; reminder settings sit quietly underneath.
            hydrationBody=section(columns,"Hydration","",null);
            breathingButtons(section(columns,"Breathing","",null));
            soundDial(section(columns,"Sounds","Credits",this::soundCredits));
        }
        addView(columns,new LayoutParams(-1,0,1));
        if(page==Page.HEALTH) {
            wellnessBody=row(); wellnessBody.setPadding(dp(Md.PAD),0,dp(Md.PAD),0); card(wellnessBody);
            addView(wellnessBody,spaced(-1,dp(62),0));
        }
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
        LinearLayout body=dialogBody();
        StringBuilder pieces=new StringBuilder();
        for(AmbientPlayer.Track track:AmbientPlayer.Track.values()) pieces.append(pieces.length()==0?"“":", “").append(track.piece).append('”');
        lineText(body,pieces+" by Kevin MacLeod (incompetech.com).",Type.BODY,WHITE);
        lineText(body,"Licensed under Creative Commons: By Attribution 4.0, creativecommons.org/licenses/by/4.0.",Type.BODY,SECONDARY);
        Popup.show(activity,"Music credits",body,560,Popup.close("Close"));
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
            case "Site visits/meetings": return "carbon_location";
            default: return "ic_followup";
        }
    }

    private Typeface face(int weight) {
        return Md.font(weight);
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private void card(View view) { view.setBackground(Md.shape(activity,Md.CONTAINER)); }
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
        TextView text=Md.button(activity,0,BLUE);
        text.setText(value); text.setTextSize(Type.BODY); text.setTypeface(medium);
        text.setPadding(dp(8),0,0,0); text.setOnClickListener(v->click.run());
        return text;
    }
    private static boolean add(String action) { return "+".equals(action); }
    private LinearLayout section(LinearLayout parent,String title,String actionLabel,Runnable clicked) {
        LinearLayout panel=column(); panel.setPadding(dp(Md.PAD),dp(4),dp(add(actionLabel)?4:Md.PAD),dp(10)); card(panel);
        LinearLayout heading=row();
        heading.addView(icon(label(title,Type.TITLE,WHITE,semibold),sectionIcon(title),CYAN),new LayoutParams(0,dp(48),1));
        if(clicked!=null) {
            TextView button=action(actionLabel,clicked);
            boolean add=add(actionLabel);
            button.setContentDescription(add?"Add to "+title:title+" "+actionLabel);
            if(add) { button.setTextSize(Type.TITLE); button.setPadding(0,0,0,0); button.setBackgroundTintList(ColorStateList.valueOf(Md.CONTAINER_HIGHEST)); }
            // As far from the card's side as everything else in it.
            LayoutParams place=new LayoutParams(add?dp(48):-2,dp(48)); place.setMargins(dp(4),0,0,0);
            heading.addView(button,place);
        }

        panel.addView(heading);
        LinearLayout body=column();
        ScrollView scroll=new ScrollView(activity); scroll.setVerticalScrollBarEnabled(false); scroll.addView(body);
        panel.addView(scroll,new LayoutParams(-1,0,1));
        parent.addView(panel,Md.upright(activity)?spaced(-1,0,1):spaced(0,-1,1));
        return body;
    }
    private void lineText(LinearLayout parent,String value,float size,int color) {
        TextView text=label(value,size,color,regular); text.setPadding(0,dp(4),0,dp(4));
        parent.addView(text,new LayoutParams(-1,-2));
    }
    /** Shows what is stored now, after a change from the PC. */
    void reload() { refresh(); }
    private void refresh() {
        renderedDay=LocalDate.now(PersonalData.HOSPET);
        if(agendaBody!=null) { renderAgenda(); renderTasks(); renderFollowUps(); }
        if(wellnessBody!=null) { renderHydration(); renderWellness(); }
        updateClock();
    }
    void updateClock() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET);
        if(!now.toLocalDate().equals(renderedDay)) { refresh(); return; }
        if(nextAppointment!=null) {
            long minutes=Math.max(0,(nextAppointment.time-System.currentTimeMillis()+59999)/60000);
            if(nextAppointment.time<System.currentTimeMillis()) renderAgenda();
            else agendaCountdown.setText(minutes>=1440?minutes/1440+"d "+minutes%1440/60+"h":minutes>=60?minutes/60+"h "+minutes%60+"m":minutes+" min");
        }
        if(wellnessBody!=null) {
            if(!renderedWater.equals(water())) renderHydration();
            WellnessSchedule.Slot next=WellnessReminder.next(activity);
            wellnessNext.setText(next==null?"All off":"Next · "+WellnessSchedule.LABELS[next.kind]+" · "+TIME.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)));
        }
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
        stage.addView(water,new LayoutParams(dp(113),dp(113)));
        hydrationBody.addView(stage,new LayoutParams(-1,dp(216)));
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
        CheckBox checkbox=new MaterialCheckBox(activity); checkbox.setChecked(done); checkbox.setEnabled(enabled);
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
        wellnessBody.addView(heading,new LayoutParams(0,-1,.8f));
        for(int i=0;i<WellnessSchedule.LABELS.length;i++) {
            final int kind=i;
            LinearLayout entry=row(),text=column();
            text.addView(icon(label(WellnessSchedule.LABELS[i],Type.BODY,WHITE,medium),
                new String[]{"ic_stretch","ic_walk","ic_screen"}[i],SECONDARY));
            TextView times=label(WellnessSchedule.ROUTINES[i],Type.CAPTION,MUTED,regular);
            times.setSingleLine(true); times.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(times);
            entry.addView(text,new LayoutParams(0,-2,1));
            MaterialSwitch toggle=new MaterialSwitch(activity); Md.style(toggle); toggle.setChecked(WellnessReminder.enabled(activity,i));
            toggle.setContentDescription("Enable "+WellnessSchedule.LABELS[i]+" reminders");
            toggle.setOnCheckedChangeListener((button,checked)->{WellnessReminder.setEnabled(activity,kind,checked);updateClock();});
            entry.addView(toggle,new LayoutParams(-2,dp(48)));
            // A hairline between them keeps each switch with its own reminder.
            View line=new View(activity); line.setBackgroundColor(Md.OUTLINE_VARIANT);
            LayoutParams hair=new LayoutParams(dp(1),dp(32)); hair.setMargins(dp(Md.PAD),0,dp(Md.PAD),0);
            wellnessBody.addView(line,hair);
            wellnessBody.addView(entry,new LayoutParams(0,-1,1));

        }
    }    private LinearLayout dialogBody() { return column(); }
    private interface Save { boolean save(); }
    /** A full page for typing a name, over the app's own keyboard. `extra` sits between the field and the keys. */
    private void entry(String title,String value,String hint,String missing,View extra,java.util.function.Predicate<String> save,Runnable delete) {
        LinearLayout body=column();
        EditText field=TextKeyboard.field(activity,value,hint);
        body.addView(field,new LayoutParams(-1,dp(52)));
        if(extra!=null) { LayoutParams size=new LayoutParams(-1,dp(44)); size.setMargins(0,dp(8),0,0); body.addView(extra,size); }
        android.app.Dialog[] dialog=new android.app.Dialog[1];
        Runnable commit=()->{
            String typed=field.getText().toString().trim();
            if(typed.isEmpty()) { field.setError(missing); return; }
            if(save.test(typed)) { dialog[0].dismiss(); refresh(); }
        };
        TextKeyboard keyboard=new TextKeyboard(activity,()->field,"Save",commit);
        // The keys keep their own height at the foot of the page.
        body.addView(new View(activity),new LayoutParams(-1,0,1));
        LayoutParams keys=new LayoutParams(-1,dp(TextKeyboard.HEIGHT)); keys.setMargins(-dp(2),dp(8),-dp(2),0);
        body.addView(keyboard,keys);
        java.util.List<Popup.Action> actions=new java.util.ArrayList<>();
        if(delete!=null) actions.add(Popup.run("Delete",Popup.DANGER,()->{ delete.run(); refresh(); }));
        actions.add(Popup.close("Close"));
        actions.add(new Popup.Action("Save",Popup.FILLED,()->{ commit.run(); return false; }));
        field.requestFocus();
        dialog[0]=Popup.page(activity,title,body,actions.toArray(new Popup.Action[0]));
        keyboard.follow();
    }
    /** Opens the page for a new entry with these words already in it; nothing is stored until Save. */
    void begin(VoiceCommand.Act act,String text) {
        if(act==VoiceCommand.Act.TASK) newItem("task",text,value->data.task(null,value));
        else if(act==VoiceCommand.Act.FOLLOW_UP) newItem("follow-up",text,value->data.followUp(null,value));
        else appointment(null,text);
    }
    private void newItem(String kind,String text,java.util.function.Consumer<String> store) {
        entry("New "+kind,text,"Describe the "+kind,"Enter the "+kind,null,value->{ store.accept(value); return true; },null);
    }
    private void editTask(PersonalData.Entry task) {
        editItem("task",task,value->data.task(task==null?null:task.id,value),()->data.removeTask(task.id));
    }
    private void editFollowUp(PersonalData.Entry followUp) {
        editItem("follow-up",followUp,value->data.followUp(followUp==null?null:followUp.id,value),()->data.removeFollowUp(followUp.id));
    }
    private void editItem(String kind,PersonalData.Entry item,java.util.function.Consumer<String> store,Runnable delete) {
        entry((item==null?"New ":"Edit ")+kind,item==null?"":item.text,"Describe the "+kind,"Enter the "+kind,null,
            value->{ store.accept(value); return true; },item==null?null:delete);
    }
    private static final class DateChoice {
        ZonedDateTime value;
        DateChoice(ZonedDateTime value){this.value=value;}
    }
    private LinearLayout dateControls(DateChoice choice) {
        LinearLayout controls=row();
        DateTimeFormatter day=DateTimeFormatter.ofPattern("EEE, dd MMM yyyy",Locale.ENGLISH);
        TextView date=Popup.button(activity,choice.value.format(day),Popup.TONAL,()->{});
        TextView time=Popup.button(activity,TIME.format(choice.value),Popup.TONAL,()->{});
        date.setOnClickListener(v->DateTimePopup.date(activity,choice.value.toLocalDate(),picked->{
            choice.value=ZonedDateTime.of(picked,choice.value.toLocalTime(),PersonalData.HOSPET);
            date.setText(choice.value.format(day));
        }));
        time.setOnClickListener(v->DateTimePopup.time(activity,choice.value.toLocalTime(),picked->{
            choice.value=choice.value.withHour(picked.getHour()).withMinute(picked.getMinute()).withSecond(0).withNano(0);
            time.setText(TIME.format(choice.value));
        }));
        controls.addView(date,new LayoutParams(0,-1,1));
        LayoutParams second=new LayoutParams(0,-1,1); second.setMargins(dp(8),0,0,0);
        controls.addView(time,second);
        return controls;
    }
    private void editAppointment(PersonalData.Entry entry) { appointment(entry,entry==null?"":entry.text); }
    private void appointment(PersonalData.Entry entry,String text) {
        DateChoice date=new DateChoice(entry==null?ZonedDateTime.now(PersonalData.HOSPET).plusHours(1).withSecond(0).withNano(0):Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET));
        entry(entry==null?"New site visit or meeting":"Edit site visit or meeting",text,"Site or meeting","Enter a title",
            dateControls(date),value->{ data.appointment(entry==null?null:entry.id,value,date.value.toInstant().toEpochMilli()); return true; },
            entry==null?null:()->data.removeAppointment(entry.id));
    }
}
