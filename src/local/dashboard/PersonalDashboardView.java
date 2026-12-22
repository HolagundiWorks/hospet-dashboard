package local.dashboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** A second, local-first desk-companion screen. */
final class PersonalDashboardView extends LinearLayout {
    private static final int BLACK=0xff000000, WHITE=0xfff4f4f4, SECONDARY=0xffc1c7cd;
    private static final int MUTED=0xffa2a9b0, BORDER=0xff4d5358, LAYER=0xff262626;
    private static final int BLUE=0xff4589ff, CYAN=0xff33b1ff, GREEN=0xff6fdc8c;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH);
    private static final DateTimeFormatter EVENT=DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH);
    private final Activity activity;
    private final PersonalData data;
    private final Typeface regular,medium,semibold;
    private final TextView briefing,headerTime,prompt,agendaCountdown,wellnessNext,solarSummary,bearingSummary,dimensionSummary;
    private final LinearLayout agendaBody,prioritiesBody,wellnessBody,notesBody,habitsBody;
    private PersonalData.Entry nextAppointment;
    private LocalDate renderedDay;

    PersonalDashboardView(Activity activity) {
        super(activity);
        this.activity=activity; data=new PersonalData(activity);
        regular=face(400); medium=face(500); semibold=face(600);
        setOrientation(VERTICAL); setBackgroundColor(BLACK); setPadding(dp(17),dp(9),dp(17),dp(9));
        LinearLayout header=row();
        TextView title=label("PERSONAL / IST",14,WHITE,semibold);
        header.addView(title,new LayoutParams(dp(133),-1));
        prompt=label("",14,CYAN,semibold); prompt.setGravity(Gravity.CENTER);
        prompt.setOnClickListener(v->{
            if(HydrationReminder.promptActive(activity)) HydrationReminder.logGlass(activity,true);
            else WellnessReminder.dismiss(activity);
            updateClock();
        });
        header.addView(prompt,new LayoutParams(0,-1,1));
        headerTime=label("",14,SECONDARY,medium); headerTime.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        header.addView(headerTime,new LayoutParams(dp(185),-1));
        addView(header,new LayoutParams(-1,dp(34)));
        addView(rule(false),new LayoutParams(-1,dp(1)));

        briefing=label("",13,SECONDARY,regular); briefing.setSingleLine(true); briefing.setEllipsize(TextUtils.TruncateAt.END);
        briefing.setPadding(dp(13),0,dp(13),0);
        addView(briefing,new LayoutParams(-1,dp(26)));
        addView(rule(false),new LayoutParams(-1,dp(1)));

        LinearLayout top=row(), bottom=row();
        agendaBody=section(top,"Agenda","+",()->editAppointment(null));
        top.addView(rule(true),new LayoutParams(dp(1),-1));
        prioritiesBody=section(top,"Priorities","Edit",this::editPriorities);
        top.addView(rule(true),new LayoutParams(dp(1),-1));
        wellnessBody=section(top,"Wellness","",null);
        addView(top,new LayoutParams(-1,0,1));
        addView(rule(false),new LayoutParams(-1,dp(1)));
        notesBody=section(bottom,"Quick notes","+",()->editNote(null));
        bottom.addView(rule(true),new LayoutParams(dp(1),-1));
        habitsBody=section(bottom,"Habits","Edit",this::editHabits);
        bottom.addView(rule(true),new LayoutParams(dp(1),-1));
        LinearLayout tools=section(bottom,"Design tools","",null);
        addView(bottom,new LayoutParams(-1,0,1));

        agendaCountdown=label("",23,CYAN,semibold);
        wellnessNext=label("",12,MUTED,regular);
        dimensionSummary=toolRow(tools,"Dimension calculator",this::dimensionDialog);
        bearingSummary=toolRow(tools,"Compass reference",this::compassDialog);
        solarSummary=toolRow(tools,"Sun angles",this::solarDialog);
        refresh();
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
        TextView text=label(value,14,BLUE,medium); text.setGravity(Gravity.CENTER);
        text.setPadding(dp(8),0,dp(2),0); text.setOnClickListener(v->click.run());
        return text;
    }
    private LinearLayout section(LinearLayout parent,String title,String actionLabel,Runnable clicked) {
        LinearLayout panel=column(); panel.setPadding(dp(13),dp(8),dp(13),dp(5));
        LinearLayout heading=row();
        heading.addView(label(title,17,WHITE,semibold),new LayoutParams(0,dp(29),1));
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
        renderAgenda(); renderPriorities(); renderWellness(); renderNotes(); renderHabits(); updateClock();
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
        WellnessSchedule.Slot next=WellnessReminder.next(activity);
        wellnessNext.setText(next==null?"Reminders off":"Next · "+WellnessSchedule.LABELS[next.kind]+" · "+TIME.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)));
        dimensionSummary.setText(data.conversion().isEmpty()?"mm · cm · m · in · ft":data.conversion());
        bearingSummary.setText(String.format(Locale.ENGLISH,"%03d° %s · manual",data.bearing(),direction(data.bearing())));
        solarSummary.setText(solarText(now));
        briefing.setText(briefingText(now));
    }
    private String briefingText(ZonedDateTime now) {
        LocalDate day=now.toLocalDate(); int priorities=0,habits=0;
        for(int i=0;i<3;i++) {
            if(!data.priority(day,i).isEmpty() && !data.priorityDone(day,i)) priorities++;
            if(!data.habitDone(day,i)) habits++;
        }
        String appointment=nextAppointment==null?null:nextAppointment.text+" · "+EVENT.format(Instant.ofEpochMilli(nextAppointment.time).atZone(PersonalData.HOSPET));
        return Briefing.compose(now.getHour(),appointment,priorities,habits,
            HydrationReminder.glassesToday(activity),DashboardSettings.hydrationGoal(DashboardSettings.store(activity)));
    }
    private void renderAgenda() {
        agendaBody.removeAllViews(); nextAppointment=null;
        List<PersonalData.Entry> entries=data.appointments(); long now=System.currentTimeMillis();
        for(PersonalData.Entry entry:entries) if(entry.time>=now) { nextAppointment=entry; break; }
        if(nextAppointment==null) lineText(agendaBody,"No upcoming appointments",14,MUTED);
        else {
            PersonalData.Entry next=nextAppointment;
            TextView title=label(next.text,19,WHITE,semibold); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END);
            title.setOnClickListener(v->editAppointment(next)); agendaBody.addView(title,new LayoutParams(-1,dp(27)));
            lineText(agendaBody,EVENT.format(Instant.ofEpochMilli(next.time).atZone(PersonalData.HOSPET)),12,SECONDARY);
            agendaCountdown.setText(""); agendaBody.addView(agendaCountdown,new LayoutParams(-1,dp(30)));
        }
        for(PersonalData.Entry entry:entries) {
            if(nextAppointment!=null && entry.id.equals(nextAppointment.id)) continue;
            TextView item=label((entry.time<now?"Past · ":"")+EVENT.format(Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET))+" · "+entry.text,12,SECONDARY,regular);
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
    private void renderPriorities() {
        prioritiesBody.removeAllViews(); LocalDate day=renderedDay;
        for(int i=0;i<3;i++) {
            final int index=i; String value=data.priority(day,i); boolean done=data.priorityDone(day,i);
            LinearLayout entry=row();
            CheckBox box=check(done,!value.isEmpty(),()->{data.priorityDone(day,index,!data.priorityDone(day,index));renderPriorities();updateClock();});
            box.setContentDescription("Complete priority "+(i+1)); entry.addView(box,new LayoutParams(dp(32),dp(37)));
            TextView title=label(value.isEmpty()?"Add priority "+(i+1):value,15,value.isEmpty()||done?MUTED:WHITE,medium);
            title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END); title.setOnClickListener(v->editPriorities());
            entry.addView(title,new LayoutParams(0,dp(37),1)); prioritiesBody.addView(entry);
        }
    }
    private void renderWellness() {
        wellnessBody.removeAllViews();
        for(int i=0;i<WellnessSchedule.LABELS.length;i++) {
            final int kind=i;
            LinearLayout entry=row(),text=column();
            text.addView(label(WellnessSchedule.LABELS[i],14,WHITE,medium));
            text.addView(label(WellnessSchedule.ROUTINES[i],11,MUTED,regular));
            entry.addView(text,new LayoutParams(0,dp(33),1));
            Switch toggle=new Switch(activity); toggle.setChecked(WellnessReminder.enabled(activity,i));
            toggle.setContentDescription("Enable "+WellnessSchedule.LABELS[i]+" reminders");
            toggle.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{BLUE,MUTED}));
            toggle.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{0xff0f62fe,BORDER}));
            toggle.setOnCheckedChangeListener((button,checked)->{WellnessReminder.setEnabled(activity,kind,checked);updateClock();});
            entry.addView(toggle,new LayoutParams(-2,dp(33))); wellnessBody.addView(entry);
        }
        wellnessBody.addView(wellnessNext,new LayoutParams(-1,dp(25)));
    }
    private void renderNotes() {
        notesBody.removeAllViews(); List<PersonalData.Entry> notes=data.notes();
        if(notes.isEmpty()) lineText(notesBody,"No notes yet",14,MUTED);
        for(PersonalData.Entry note:notes) {
            TextView item=label(note.text,15,WHITE,regular); item.setMaxLines(3); item.setEllipsize(TextUtils.TruncateAt.END);
            item.setPadding(0,dp(5),0,dp(6)); item.setOnClickListener(v->editNote(note)); notesBody.addView(item,new LayoutParams(-1,-2));
            notesBody.addView(rule(false),new LayoutParams(-1,dp(1)));
        }
    }
    private void renderHabits() {
        habitsBody.removeAllViews(); LocalDate day=renderedDay;
        for(int i=0;i<3;i++) {
            final int index=i; LinearLayout entry=row();
            CheckBox box=check(data.habitDone(day,i),true,()->{data.habitDone(day,index,!data.habitDone(day,index));renderHabits();updateClock();});
            box.setContentDescription("Complete "+data.habit(i)); entry.addView(box,new LayoutParams(dp(32),dp(37)));
            TextView title=label(data.habit(i),15,WHITE,medium); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END);
            title.setOnClickListener(v->editHabits()); entry.addView(title,new LayoutParams(0,dp(37),1));
            int streak=data.streak(day,i); entry.addView(label(streak+"d streak",12,streak>0?GREEN:MUTED,regular),new LayoutParams(-2,dp(37)));
            habitsBody.addView(entry);
        }
    }
    private TextView toolRow(LinearLayout body,String title,Runnable click) {
        LinearLayout entry=column();
        entry.addView(label(title,14,WHITE,medium),new LayoutParams(-1,dp(23)));
        TextView summary=label("",11,SECONDARY,regular); summary.setSingleLine(true); summary.setEllipsize(TextUtils.TruncateAt.END);
        entry.addView(summary,new LayoutParams(-1,dp(19))); entry.setOnClickListener(v->click.run()); body.addView(entry,new LayoutParams(-1,dp(42)));
        return summary;
    }
    private EditText input(String value,String hint,boolean multiline) {
        EditText edit=new EditText(activity); edit.setText(value); edit.setHint(hint);
        edit.setTextColor(WHITE); edit.setHintTextColor(MUTED); edit.setTypeface(regular); edit.setTextSize(15);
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
    private void editPriorities() {
        LinearLayout body=dialogBody(); EditText[] fields=new EditText[3]; LocalDate day=renderedDay;
        for(int i=0;i<3;i++){fields[i]=input(data.priority(day,i),"Priority "+(i+1),false);body.addView(fields[i]);}
        dialog("Today's priorities",body,()->{for(int i=0;i<3;i++)data.priority(day,i,fields[i].getText().toString().trim());return true;},null);
    }
    private void editHabits() {
        LinearLayout body=dialogBody(); EditText[] fields=new EditText[3];
        for(int i=0;i<3;i++){fields[i]=input(data.habit(i),"Habit "+(i+1),false);body.addView(fields[i]);}
        dialog("Daily habits",body,()->{for(EditText field:fields)if(field.getText().toString().trim().isEmpty()){field.setError("Enter a habit");return false;}for(int i=0;i<3;i++)data.habit(i,fields[i].getText().toString().trim());return true;},null);
    }
    private void editNote(PersonalData.Entry note) {
        LinearLayout body=dialogBody(); EditText edit=input(note==null?"":note.text,"Write a note",true); body.addView(edit);
        dialog(note==null?"New note":"Edit note",body,()->{
            String value=edit.getText().toString().trim(); if(value.isEmpty()){edit.setError("Enter a note");return false;}
            data.note(note==null?null:note.id,value); return true;
        },note==null?null:()->data.removeNote(note.id));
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
        LinearLayout body=dialogBody(); EditText title=input(entry==null?"":entry.text,"Appointment",false);body.addView(title);
        DateChoice date=new DateChoice(entry==null?ZonedDateTime.now(PersonalData.HOSPET).plusHours(1).withSecond(0).withNano(0):Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET));
        dateControls(body,date,()->{});
        dialog(entry==null?"New appointment":"Edit appointment",body,()->{
            String value=title.getText().toString().trim(); if(value.isEmpty()){title.setError("Enter a title");return false;}
            data.appointment(entry==null?null:entry.id,value,date.value.toInstant().toEpochMilli());return true;
        },entry==null?null:()->data.removeAppointment(entry.id));
    }
    private void dimensionDialog() {
        LinearLayout body=dialogBody(); EditText number=input("","Dimension",false);
        number.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);body.addView(number);
        String[] units={"mm","cm","m","in","ft"}; double[] factors={1,10,1000,25.4,304.8};
        Spinner from=new Spinner(activity),to=new Spinner(activity);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,units);
        from.setAdapter(adapter);to.setAdapter(adapter);to.setSelection(3);
        LinearLayout unitsRow=row();unitsRow.addView(from,new LayoutParams(0,dp(42),1));unitsRow.addView(label("to",14,MUTED,regular));unitsRow.addView(to,new LayoutParams(0,dp(42),1));body.addView(unitsRow);
        TextView result=label("",25,WHITE,semibold);body.addView(result,new LayoutParams(-1,dp(43)));
        Runnable update=()->{
            try {
                double value=Double.parseDouble(number.getText().toString().trim());
                double converted=value*factors[from.getSelectedItemPosition()]/factors[to.getSelectedItemPosition()];
                result.setText(Double.isFinite(converted)?String.format(Locale.ENGLISH,"%.8g %s",converted,units[to.getSelectedItemPosition()]):"Out of range");
            }catch(Exception ignored){result.setText("");}
        };
        number.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){update.run();}public void afterTextChanged(Editable e){}});
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){update.run();}public void onNothingSelected(AdapterView<?> a){}};
        from.setOnItemSelectedListener(listener);to.setOnItemSelectedListener(listener);
        dialog("Dimension calculator",body,()->{if(result.getText().length()>0){data.conversion(number.getText()+" "+units[from.getSelectedItemPosition()]+" = "+result.getText());}return true;},null);
    }
    private static String direction(double heading) {
        String[] directions={"N","NE","E","SE","S","SW","W","NW"};
        return directions[(int)Math.round(heading/45)%8];
    }
    private void compassDialog() {
        LinearLayout body=dialogBody();lineText(body,"Manual bearing reference · no magnetic sensor on this device",13,MUTED);
        SeekBar slider=new SeekBar(activity);slider.setMax(359);slider.setProgress(data.bearing());
        TextView readout=label("",22,WHITE,semibold);readout.setGravity(Gravity.CENTER);
        View compass=new View(activity) {
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.68f;
                paint.setColor(BORDER);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);canvas.drawCircle(x,y,r,paint);
                paint.setColor(SECONDARY);paint.setStyle(Paint.Style.FILL);paint.setTextSize(dp(12));paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("N",x,y-r-5,paint);canvas.drawText("S",x,y+r+dp(13),paint);canvas.drawText("E",x+r+dp(13),y+5,paint);canvas.drawText("W",x-r-dp(13),y+5,paint);
                canvas.save();canvas.translate(x,y);canvas.rotate(slider.getProgress());Path arrow=new Path();
                arrow.moveTo(0,-r*.92f);arrow.lineTo(-r*.16f,r*.18f);arrow.lineTo(0,0);arrow.lineTo(r*.16f,r*.18f);arrow.close();paint.setColor(0xff4589ff);canvas.drawPath(arrow,paint);canvas.restore();
            }
        };
        Runnable update=()->{readout.setText(String.format(Locale.ENGLISH,"%03d° %s",slider.getProgress(),direction(slider.getProgress())));compass.invalidate();};
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){update.run();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        body.addView(compass,new LayoutParams(-1,dp(145)));body.addView(readout);body.addView(slider);update.run();
        dialog("Compass reference",body,()->{data.bearing(slider.getProgress());return true;},null);
    }
    private static String solarText(ZonedDateTime date) {
        SkyProjection.Horizontal sun=new SkyProjection.SkyTime(date.toInstant()).sun();
        double az=(Math.toDegrees(Math.atan2(sun.east,sun.north))+360)%360;
        return String.format(Locale.ENGLISH,"Az %03d° · El %+.0f°",Math.round(az)%360,sun.altitude());
    }
    private void solarDialog() {
        LinearLayout body=dialogBody(); DateChoice date=new DateChoice(ZonedDateTime.now(PersonalData.HOSPET));
        TextView result=label(solarText(date.value),25,WHITE,semibold);
        lineText(body,"Hospet · solar position",14,SECONDARY);dateControls(body,date,()->result.setText(solarText(date.value)));
        body.addView(result,new LayoutParams(-1,dp(46)));
        dialog("Sun angles",body,null,null);
    }
}
