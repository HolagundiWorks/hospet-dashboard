package local.dashboard;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Notes screen: a list of notes, and one note opened over it. Tables are read on the screen and each row is typed
 * on its own full screen with a keypad or keyboard in the app's style. Names and blank notes use the same keyboard.
 */
final class NotesView extends LinearLayout {
    private static final int BLACK=Md.SURFACE, WHITE=Md.ON_SURFACE, SECONDARY=Md.ON_SURFACE_VARIANT;
    private static final int MUTED=Md.OUTLINE, BORDER=Md.OUTLINE_VARIANT, LAYER=Md.CONTAINER_HIGH;
    private static final int BLUE=Md.PRIMARY, CYAN=Md.PRIMARY, RED=Md.ERROR;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("EEE, dd MMM yyyy · h:mm a",Locale.ENGLISH);
    // Column headings and relative widths; the first is the serial number and the descriptions are left aligned.
    private static final String[] MEASURE_HEADS={"Sl","Description","Nos","Length","Breadth","Height/Depth","Total qty","UoM"};
    private static final float[] MEASURE_WIDTHS={.5f,2.4f,.7f,1.1f,1.1f,1.5f,1.1f,.8f};
    /** The kinds as three buttons in an upright screen name them. */
    private static final String[] SHORT={"Note","Measure","Selection"};
    private static final String[] SELECTION_HEADS={"Sl","Description","Selected item","Area/Quantity"};
    private static final float[] SELECTION_WIDTHS={.5f,3,3,1.6f};

    private final Activity activity;
    private final NoteStore store;
    private final Typeface regular,medium,semibold;
    private NoteStore.Note open;
    private TextKeyboard keyboard;
    private TextView done;
    private android.app.Dialog editing;
    /** Asks for spoken words and hands them over. */
    private java.util.function.Consumer<java.util.function.Consumer<String>> dictation;

    NotesView(Activity activity) {
        super(activity);
        this.activity=activity; store=new NoteStore(activity);
        regular=face(400); medium=face(500); semibold=face(600);
        setOrientation(VERTICAL); setBackgroundColor(BLACK); setPadding(dp(Md.MARGIN),dp(Md.GAP),dp(Md.upright(activity)?Md.MARGIN:Md.GAP),dp(Md.MARGIN));
        // Holds the focus so that no field takes it, and raises the keyboard, unasked.
        setFocusableInTouchMode(true);
        showList();
    }

    void dictation(java.util.function.Consumer<java.util.function.Consumer<String>> source) { dictation=source; }

    /** A new note of this kind, opened with these words in it. */
    void begin(NoteStore.Kind kind,String text) {
        closeNote();
        NoteStore.Note note=store.create(kind); note.text=text;
        store.save(note); show(note);
    }

    /** Adds spoken sentences to the end of the note. */
    private void dictate(NoteStore.Note note) {
        hideKeyboard();
        dictation.accept(said->{
            String text=note.text.replaceAll("\\s+$","");
            note.text=text.isEmpty()?said+".":text+(text.matches("(?s).*[.!?:,]")?" ":". ")+said+".";
            store.save(note);
            if(open==note) show(note);
        });
    }

    /** The back button: puts the keyboard away, then leaves the note. False if the list is already showing. */
    boolean back() {
        if(keyboard!=null) { hideKeyboard(); return true; }
        return closeNote();
    }

    /** Back from an open note to the list; false if the list is already showing. */
    boolean closeNote() {
        if(open==null) return false;
        hideKeyboard(); store.save(open); showList();
        return true;
    }

    /** Whether the PC may change this note: not while it is being typed in here. */
    boolean free(String id) { return open==null || !open.id.equals(id) || (keyboard==null && (editing==null || !editing.isShowing())); }
    /** Shows what is stored now, after a change from the PC. */
    void changed(String id) {
        if(open==null) showList();
        else if(open.id.equals(id)) { NoteStore.Note now=store.find(id); if(now==null) showList(); else show(now); }
    }

    private void showList() {
        open=null; keyboard=null; removeAllViews();
        boolean upright=Md.upright(activity); LinearLayout header=row();
        for(NoteStore.Kind kind:NoteStore.Kind.values()) {
            TextView add=action("+ "+(upright?SHORT[kind.ordinal()]:kind.title),Md.ON_SECONDARY_CONTAINER,()->show(store.create(kind)));
            add.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Md.SECONDARY_CONTAINER));
            LayoutParams size=new LayoutParams(0,-1,1); size.setMargins(header.getChildCount()==0?0:dp(Md.GAP),0,0,0);
            header.addView(add,size);
        }
        addView(header,new LayoutParams(-1,dp(Md.BAR)));
        LinearLayout body=column();
        List<NoteStore.Note> notes=store.all();
        if(notes.isEmpty()) {
            TextView none=label("No notes yet",Type.BODY,MUTED,regular); none.setPadding(dp(Md.PAD),dp(16),0,0);
            body.addView(none);
        }
        for(NoteStore.Note note:notes) {
            LinearLayout entry=row(); entry.setPadding(dp(Md.PAD),0,dp(Md.PAD),0);
            LinearLayout text=column();
            TextView title=label(note.title.trim().isEmpty()?"Untitled":note.title,Type.TITLE,WHITE,semibold);
            single(title); text.addView(title);
            String detail=note.kind!=NoteStore.Kind.BLANK?note.rows.size()+(note.rows.size()==1?" row":" rows"):note.text.trim().replace('\n',' ');
            TextView summary=label(note.kind.title+(detail.isEmpty()?"":" · "+detail),Type.CAPTION,SECONDARY,regular);
            single(summary); summary.setPadding(0,dp(3),0,0); text.addView(summary);
            entry.addView(text,new LayoutParams(0,-2,1));
            entry.addView(label(stamp(note.created),Type.CAPTION,MUTED,regular),new LayoutParams(-2,-2));
            entry.setOnClickListener(v->show(note));
            entry.setBackground(Md.shape(activity,Md.CONTAINER));
            LayoutParams size=new LayoutParams(-1,dp(56)); size.setMargins(0,dp(Md.GAP),0,0);
            body.addView(entry,size);
        }
        addView(scroll(body),new LayoutParams(-1,0,1));
    }

    private void show(NoteStore.Note note) {
        open=note; keyboard=null; removeAllViews();
        LinearLayout header=row();
        TextView back=action("‹ Notes",BLUE,this::closeNote); back.setPadding(dp(4),0,dp(Md.PAD),0);
        header.addView(back,new LayoutParams(-2,-1));
        EditText title=TextKeyboard.field(activity,note.title,"Name of the note");
        uses(title,"Done",this::hideKeyboard);
        watch(title,()->{note.title=title.getText().toString();store.save(note);});
        LayoutParams name=new LayoutParams(0,dp(36),1); name.setMargins(0,0,dp(8),0);
        header.addView(title,name);
        done=action("Done",BLUE,this::hideKeyboard); done.setVisibility(GONE);
        header.addView(done,new LayoutParams(-2,-1));
        // Upright, what can be done with the note stands in a row of its own.
        boolean upright=Md.upright(activity); LinearLayout tools=upright?row():header;
        if(note.kind==NoteStore.Kind.MEASURE) {
            tools.addView(unit(note,"Metric",false),new LayoutParams(-2,dp(30)));
            tools.addView(unit(note,"Imperial",true),new LayoutParams(-2,dp(30)));
        }
        if(upright) tools.addView(new View(activity),new LayoutParams(0,1,1));
        if(note.kind==NoteStore.Kind.BLANK && dictation!=null) tools.addView(action("Dictate",BLUE,()->dictate(note)),new LayoutParams(-2,-1));
        tools.addView(action("Share PDF",BLUE,()->share(note)),new LayoutParams(-2,-1));
        tools.addView(action("Delete",RED,()->confirmDelete(note)),new LayoutParams(-2,-1));
        addView(header,new LayoutParams(-1,dp(Md.BAR))); if(upright) addView(tools,new LayoutParams(-1,dp(Md.BAR)));
        TextView created=label(note.kind.title+" · "+stamp(note.created),Type.CAPTION,MUTED,regular);
        created.setPadding(dp(4),dp(6),0,dp(6));
        addView(created);
        addView(rule(),new LayoutParams(-1,dp(1)));
        if(note.kind==NoteStore.Kind.BLANK) blank(note); else table(note);
        hideKeyboard();
    }

    private TextView unit(NoteStore.Note note,String name,boolean imperial) {
        boolean chosen=note.imperial==imperial;
        TextView choice=Md.button(activity,chosen?Md.SECONDARY_CONTAINER:LAYER,chosen?WHITE:SECONDARY);
        choice.setText(name); choice.setTextSize(Type.BODY); choice.setTypeface(medium);
        choice.setPadding(dp(11),0,dp(11),0); choice.setSelected(chosen);
        choice.setOnClickListener(v->{
            note.imperial=imperial; store.rememberUnit(imperial); store.save(note); hideKeyboard(); show(note);
        });
        return choice;
    }

    private void blank(NoteStore.Note note) {
        EditText text=TextKeyboard.field(activity,note.text,"Write here");
        text.setSingleLine(false);
        text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setGravity(Gravity.TOP); text.setTextSize(Type.BODY); text.setTypeface(regular);
        text.setPadding(dp(10),dp(8),dp(10),dp(8));
        uses(text,"Return",()->{
            text.getText().replace(Math.max(0,text.getSelectionStart()),Math.max(0,text.getSelectionEnd()),"\n");
            keyboard.follow();
        });
        watch(text,()->{note.text=text.getText().toString();store.save(note);});
        LayoutParams page=new LayoutParams(-1,0,1); page.setMargins(0,dp(6),0,dp(4));
        addView(text,page);
    }

    private void table(NoteStore.Note note) {
        boolean measure=note.kind==NoteStore.Kind.MEASURE;
        float[] widths=measure?MEASURE_WIDTHS:SELECTION_WIDTHS;
        boolean upright=Md.upright(activity);
        if(!upright) { addView(cells(measure?MEASURE_HEADS:SELECTION_HEADS,widths,SECONDARY,semibold),new LayoutParams(-1,dp(30))); addView(rule(),new LayoutParams(-1,dp(1))); }
        LinearLayout body=column();
        Map<String,BigDecimal> sums=new LinkedHashMap<>();
        for(int i=0;i<note.rows.size();i++) {
            if(measure) {
                Measurement.Total total=total(note.rows.get(i),note.imperial);
                if(total!=null) sums.merge(total.uom,total.quantity,BigDecimal::add);
            }
            String[] shown=shown(note,i);
            final int index=i;
            LinearLayout line=upright?stacked(shown,measure):cells(shown,widths,WHITE,regular);
            line.setOnClickListener(v->editRow(note,index));
            body.addView(line,new LayoutParams(-1,upright?-2:dp(38)));
            body.addView(rule(),new LayoutParams(-1,dp(1)));
        }
        body.addView(action("+ Add row",BLUE,()->editRow(note,note.rows.size())),new LayoutParams(-2,dp(42)));
        addView(scroll(body),new LayoutParams(-1,0,1));
        if(!sums.isEmpty()) {
            StringBuilder text=new StringBuilder("Total");
            for(Map.Entry<String,BigDecimal> sum:sums.entrySet()) text.append("   ").append(ArchiCalc.number(sum.getValue())).append(' ').append(sum.getKey());
            addView(rule(),new LayoutParams(-1,dp(1)));
            TextView footer=label(text.toString(),Type.TITLE,CYAN,semibold); footer.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            addView(footer,new LayoutParams(-1,dp(32)));
        }
    }

    /** A row in two lines: what it is and how much, over the figures it is made of. */
    private LinearLayout stacked(String[] shown,boolean measure) {
        LinearLayout whole=column(),top=row(); whole.setPadding(dp(4),dp(9),dp(4),dp(9));
        TextView name=label(shown[0]+".  "+shown[1],Type.BODY,WHITE,medium); name.setMaxLines(3); name.setEllipsize(TextUtils.TruncateAt.END); top.addView(name,new LayoutParams(0,-2,1));
        TextView much=label(measure?(shown[6]+" "+shown[7]).trim():shown[3],Type.BODY,WHITE,semibold); much.setPadding(dp(12),0,0,0); top.addView(much); whole.addView(top);
        StringBuilder parts=new StringBuilder(shown[2]);
        if(measure) for(int i=3;i<6;i++) if(!shown[i].isEmpty()) parts.append(parts.length()==0?"":" × ").append(shown[i]);
        if(parts.length()>0) { TextView under=label(parts.toString(),Type.CAPTION,SECONDARY,regular); under.setPadding(0,dp(5),0,0); whole.addView(under); }
        return whole;
    }

    private LinearLayout cells(String[] values,float[] widths,int color,Typeface font) {
        LinearLayout line=row();
        for(int i=0;i<values.length;i++) {
            TextView cell=label(values[i],Type.BODY,color,font); single(cell);
            boolean words=i==1 || (values.length==4 && i==2);
            cell.setGravity((words?Gravity.LEFT:Gravity.CENTER_HORIZONTAL)|Gravity.CENTER_VERTICAL);
            cell.setPadding(dp(4),0,dp(4),0);
            line.addView(cell,new LayoutParams(0,-1,widths[i]));
        }
        return line;
    }

    private static BigDecimal metres(String stored) { return stored.isEmpty()?null:new BigDecimal(stored); }

    static String[] heads(NoteStore.Kind kind) { return kind==NoteStore.Kind.MEASURE?MEASURE_HEADS:SELECTION_HEADS; }
    static float[] widths(NoteStore.Kind kind) { return kind==NoteStore.Kind.MEASURE?MEASURE_WIDTHS:SELECTION_WIDTHS; }

    /** One table row as it is read, on the screen and in the PDF. */
    static String[] shown(NoteStore.Note note,int index) {
        String[] row=note.rows.get(index);
        String serial=String.valueOf(index+1);
        if(note.kind!=NoteStore.Kind.MEASURE) return new String[]{serial,row[0],row[1],row[2]};
        Measurement.Total total=total(row,note.imperial);
        return new String[]{serial,row[0],row[1],
            Measurement.format(metres(row[2]),note.imperial),Measurement.format(metres(row[3]),note.imperial),
            Measurement.format(metres(row[4]),note.imperial),
            total==null?"":ArchiCalc.number(total.quantity),total==null?"":total.uom};
    }

    /** Saves the note as a PDF in Downloads and offers to send it to the computer or another app. */
    private void share(NoteStore.Note note) {
        hideKeyboard();
        if(note.empty()) { toast("Nothing to share yet"); return; }
        if(android.os.Build.VERSION.SDK_INT<29) { toast("PDF export needs Android 10"); return; }
        try {
            android.net.Uri pdf=NotePdf.export(activity,note);
            PcLink.offer(activity,"PDF saved",pdf,"application/pdf");
        } catch(java.io.IOException | RuntimeException error) {
            android.util.Log.w("NotesView","Could not export the note",error);
            toast("Could not make the PDF");
        }
    }
    private void toast(String message) { Md.toast(this,message); }

    static Measurement.Total total(String[] row,boolean imperial) {
        return Measurement.total(Measurement.count(row[1]),imperial,metres(row[2]),metres(row[3]),metres(row[4]));
    }

    /** Edits the row at this position, or adds one when it is just past the end. */
    private void editRow(NoteStore.Note note,int index) {
        boolean adding=index==note.rows.size();
        String[] row=adding?new String[note.kind.columns]:note.rows.get(index).clone();
        if(adding) java.util.Arrays.fill(row,"");
        MeasureEditor.Result result=new MeasureEditor.Result() {
            @Override public void save(String[] saved,boolean another) {
                keep(note,index,saved);
                if(another) editRow(note,note.rows.size());
            }
            @Override public void delete() { note.rows.remove(index); store.save(note); }
        };
        android.app.Dialog editor=note.kind==NoteStore.Kind.SELECTION?SelectionEditor.show(activity,index+1,adding,row,result)
            :MeasureEditor.show(activity,index+1,note.imperial,adding,row,result);
        editing=editor;
        editor.setOnDismissListener(d->{ immersive(); if(open==note) show(note); });
    }

    /** Puts an edited or new row into the note; a new row with nothing in it is dropped. */
    private void keep(NoteStore.Note note,int index,String[] row) {
        boolean blank=true;
        for(String cell:row) if(!cell.isEmpty()) blank=false;
        if(index<note.rows.size()) note.rows.set(index,row); else if(!blank) note.rows.add(row);
        store.save(note);
        if(open==note) show(note);
    }

    private void confirmDelete(NoteStore.Note note) {
        Popup.confirm(activity,"Delete this note?","It cannot be brought back.","Keep","Delete",
            ()->{hideKeyboard();store.delete(note);showList();});
    }

    private void immersive() {
        Md.fill(activity);
    }
    /** Raises the app's keyboard while this field is being typed in. */
    private void uses(EditText field,String enterName,Runnable enter) {
        View.OnFocusChangeListener frame=field.getOnFocusChangeListener();
        field.setOnFocusChangeListener((view,focused)->{
            frame.onFocusChange(view,focused);
            if(focused) raise(field,enterName,enter);
        });
        field.setOnClickListener(v->raise(field,enterName,enter));
    }
    private void raise(EditText field,String enterName,Runnable enter) {
        if(keyboard!=null) removeView(keyboard);
        keyboard=new TextKeyboard(activity,()->field,enterName,enter);
        LayoutParams keys=new LayoutParams(-1,dp(TextKeyboard.HEIGHT)); keys.setMargins(-dp(2),0,-dp(2),-dp(2));
        addView(keyboard,keys);
        done.setVisibility(VISIBLE);
    }
    private void hideKeyboard() {
        if(keyboard!=null) { removeView(keyboard); keyboard=null; }
        if(done!=null) done.setVisibility(GONE);
        requestFocus();
    }
    private static String stamp(long time) { return STAMP.format(Instant.ofEpochMilli(time).atZone(PersonalData.HOSPET)); }
    private Typeface face(int weight) {
        return Md.font(weight);
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private View rule() { View view=new View(activity); view.setBackgroundColor(BORDER); return view; }
    private ScrollView scroll(View content) { ScrollView view=new ScrollView(activity); view.setVerticalScrollBarEnabled(false); view.addView(content); return view; }
    private static void single(TextView text) { text.setMaxLines(1); text.setEllipsize(TextUtils.TruncateAt.END); }
    private TextView label(String value,float size,int color,Typeface font) {
        TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(font); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false);
        return text;
    }
    private TextView action(String value,int color,Runnable click) {
        TextView text=Md.button(activity,0,color);
        text.setText(value); text.setTextSize(Type.BODY); text.setTypeface(medium);
        text.setPadding(dp(11),0,dp(11),0); text.setOnClickListener(v->click.run());
        return text;
    }
    private void watch(EditText edit,Runnable changed) {
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence text,int start,int before,int count) { }
            @Override public void afterTextChanged(Editable text) { changed.run(); }
        });
    }
}
