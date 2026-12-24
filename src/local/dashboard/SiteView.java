package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The Site screen: work measured by a contractor's rate list. The list comes from their COBIT, the measurements are
 * taken against its items under the project code, and the same file goes back for them to bill.
 */
final class SiteView extends LinearLayout {
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("EEE, dd MMM yyyy · h:mm a",Locale.ENGLISH);
    private static final String[] HEADS={"Sl","Description","Nos","Length","Breadth","Height/Depth","Quantity","UoM"};
    private static final float[] WIDTHS={.5f,2.4f,.7f,1.1f,1.1f,1.5f,1.1f,.8f};

    private final Activity activity;
    private final SiteStore store;
    private final Runnable choose;
    /** The rate list or the measurements on show; null for the list of all. */
    private SiteFile open;
    private ScrollView scroll;
    private final Site site; private TextView gps;

    /** @param choose  opens the phone's file picker for a rate list, which then goes to `receive` */
    SiteView(Activity activity,Runnable choose) {
        super(activity); this.activity=activity; this.choose=choose; store=new SiteStore(activity); site=new Site(activity,this::placed);
        setOrientation(VERTICAL); setBackgroundColor(Md.SURFACE); setPadding(dp(Md.MARGIN),dp(Md.GAP),dp(Md.upright(activity)?Md.MARGIN:Md.GAP),dp(Md.MARGIN));
        showAll();
    }

    // Followed only while measurements are on show.
    @Override public void onVisibilityAggregated(boolean visible) { super.onVisibilityAggregated(visible); if(site!=null) site.listen(visible && gps!=null); }
    void answered() { site.answered(); if(open!=null) show(open); }
    private void placed() { if(gps!=null) { gps.setText(site.state()); gps.setTextColor(site.state().contains("±")?Md.SUCCESS:Md.ON_SURFACE_VARIANT); } }

    /** Back to the list; false if it is already showing. */
    boolean back() { if(open==null) return false; showAll(); return true; }

    /** A file picked here, or opened or shared from another app. */
    void receive(Uri from) {
        new Thread(()->{
            SiteFile read=null; String wrong="";
            try { java.io.InputStream in=activity.getContentResolver().openInputStream(from); if(in==null) throw new java.io.IOException("No file"); read=SiteFile.read(SharedFile.read(in)); }
            catch(SiteFile.Unusable no) { wrong=no.getMessage(); }
            catch(java.io.IOException | RuntimeException error) { android.util.Log.w("ARLU","Could not read the rate list",error); wrong="The file could not be opened."; }
            if(read!=null && read.measured()) wrong="This file has measurements in it already. The contractor opens it in COBIT to bill it.";
            SiteFile list=read; String no=wrong;
            activity.runOnUiThread(()->{
                if(activity.isDestroyed()) return;
                if(!no.isEmpty()) { Popup.show(activity,"Not a rate list",Popup.text(activity,no,Type.TITLE,Md.ON_SURFACE),560,Popup.close("Close")); return; }
                store.save(list); show(list); toast("Rate list added");
            });
        },"arlu-site").start();
    }

    // The list of all

    void showAll() {
        open=null; removeAllViews(); scroll=null; gps=null; site.listen(false);
        List<SiteFile> lists=store.lists(),sheets=store.sheets();
        LinearLayout header=row(); String[] names={"+ New measurement","Open rate list"}; Runnable[] actions={this::begin,choose};
        for(int i=0;i<2;i++) {
            TextView button=action(names[i],Md.ON_SECONDARY_CONTAINER,actions[i]); button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Md.SECONDARY_CONTAINER));
            LayoutParams size=new LayoutParams(0,-1,1); size.setMargins(i==0?0:dp(Md.GAP),0,0,0); header.addView(button,size);
        }
        addView(header,new LayoutParams(-1,dp(Md.BAR)));
        LinearLayout body=column();
        if(lists.isEmpty() && sheets.isEmpty()) {
            TextView none=label("Open the rate list your contractor sent from COBIT. Then measure its items of work under their project code.",Type.BODY,Md.OUTLINE,400); none.setPadding(dp(Md.PAD),dp(16),0,0); body.addView(none);
        }
        if(!sheets.isEmpty()) section(body,"Measurements");
        for(SiteFile one:sheets) entry(body,title(one),one.get("code")+(one.get("client").isEmpty()?"":" · "+one.get("client"))+" · "+(one.correction()?"Correction copy, "+count(one.changed(),"change"):count(one.rows.size(),"measurement"))+(one.sealed()==0?"":" · "+one.sealed()+" on site"),one.sent==0?"Not sent":"Sent "+stamp(one.sent),one);
        if(!lists.isEmpty()) section(body,"Rate lists");
        for(SiteFile one:lists) entry(body,one.work(),(one.get("contractor").isEmpty()?"":one.get("contractor")+" · ")+contract(one)+" · "+count(one.items.size(),"item"),stamp(one.made),one);
        addView(scroll(body),new LayoutParams(-1,0,1));
    }
    private void section(LinearLayout body,String name) { TextView head=label(name,Type.BODY,Md.ON_SURFACE_VARIANT,600); head.setPadding(dp(4),0,0,0); LayoutParams size=new LayoutParams(-1,dp(24)); size.setMargins(0,dp(Md.GAP),0,0); body.addView(head,size); }
    private void entry(LinearLayout body,String title,String detail,String right,SiteFile file) {
        LinearLayout line=row(),words=column(); line.setPadding(dp(Md.PAD),0,dp(Md.PAD),0); line.setBackground(Md.shape(activity,Md.CONTAINER));
        words.addView(single(label(title,Type.TITLE,Md.ON_SURFACE,600))); TextView more=single(label(detail,Type.CAPTION,Md.ON_SURFACE_VARIANT,400)); more.setPadding(0,dp(3),0,0); words.addView(more);
        line.addView(words,new LayoutParams(0,-2,1)); line.addView(label(right,Type.CAPTION,Md.OUTLINE,400)); line.setOnClickListener(v->show(file));
        LayoutParams size=new LayoutParams(-1,dp(56)); size.setMargins(0,body.getChildCount()==0?dp(Md.GAP):dp(4),0,0); body.addView(line,size);
    }
    private static String title(SiteFile sheet) { return sheet.work()+(sheet.name.isEmpty()?"":" · "+sheet.name); }
    private static String contract(SiteFile file) { return ("Contract "+file.get("number")).trim()+" v"+file.get("version"); }
    private static String count(int count,String one) { return count+" "+one+(count==1?"":"s"); }

    /** Asks which rate list, if there are several, and then for the project code. */
    private void begin() {
        List<SiteFile> lists=store.lists();
        if(lists.isEmpty()) { Popup.show(activity,"No rate list yet",Popup.text(activity,"Measurements are taken by the finalised rate list of the contractor. They send it from a contract in COBIT.",Type.TITLE,Md.ON_SURFACE),560,Popup.close("Close"),Popup.run("Open rate list",Popup.FILLED,choose)); return; }
        if(lists.size()==1) { askCode(lists.get(0)); return; }
        LinearLayout body=column(); Dialog[] page={null};
        for(SiteFile one:lists) option(body,one.work(),(one.get("contractor").isEmpty()?"":one.get("contractor")+" · ")+contract(one),"",()->{ page[0].dismiss(); askCode(one); });
        page[0]=Popup.page(activity,"Measure by which rate list?",scroll(body),Popup.close("Cancel"));
    }
    private void askCode(SiteFile list) {
        ask("Project code","The code the contractor gave for "+list.work(),"","Start",typed->{
            if(typed.isEmpty()) return "Enter the project code";
            if(!SiteFile.same(typed,list.get("code"))) return "That is not the code of this rate list. Ask the contractor for it.";
            SiteFile sheet=store.start(list,typed); store.save(sheet); show(sheet); return null;
        });
    }
    private void rename() { SiteFile sheet=open; ask("Name of the measurements","Such as Ground floor or First bill",sheet.name,"Save",typed->{ sheet.name=typed; keep(sheet); return null; }); }

    /** One field with the keyboard. What `take` returns is shown as wrong and keeps the page open. */
    private void ask(String title,String hint,String value,String act,java.util.function.Function<String,String> take) { ask(title,hint,value,act,60,take); }
    private void ask(String title,String hint,String value,String act,int most,java.util.function.Function<String,String> take) {
        LinearLayout body=column(); EditText field=TextKeyboard.field(activity,value,hint); field.setTextSize(Type.HEADLINE); field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(most)});
        TextView wrong=label("",Type.BODY,Md.ERROR,500); wrong.setPadding(dp(4),0,0,0);
        body.addView(field,new LayoutParams(-1,dp(64))); body.addView(wrong,new LayoutParams(-1,dp(30))); body.addView(new View(activity),new LayoutParams(-1,0,1));
        Dialog[] page={null}; java.util.function.BooleanSupplier go=()->{ String no=take.apply(field.getText().toString().trim()); if(no!=null) wrong.setText(no); return no==null; };
        TextKeyboard keyboard=new TextKeyboard(activity,()->field,act,()->{ if(go.getAsBoolean()) page[0].dismiss(); }); body.addView(keyboard,new LayoutParams(-1,dp(TextKeyboard.HEIGHT)));
        page[0]=Popup.page(activity,title,body,Popup.close("Cancel"),new Popup.Action(act,Popup.FILLED,go)); field.requestFocus(); keyboard.follow();
    }

    // One of them

    private void show(SiteFile file) {
        int at=scroll!=null && open!=null && same(open,file)?scroll.getScrollY():0;
        open=file; removeAllViews(); gps=null;
        LinearLayout header=row(); TextView back=action("‹ Site",Md.PRIMARY,this::showAll); back.setPadding(dp(4),0,dp(Md.PAD),0); header.addView(back,new LayoutParams(-2,-1));
        TextView title=single(label(file.measured()?title(file):file.work(),Type.TITLE,Md.ON_SURFACE,600)); header.addView(title,new LayoutParams(0,-1,1));
        // Upright, what can be done with it stands in a row of its own.
        boolean upright=Md.upright(activity); LinearLayout tools=upright?row():header;
        if(file.measured()) {
            header.addView(action(file.name.isEmpty()?"Name":"Rename",Md.PRIMARY,this::rename),new LayoutParams(-2,-1));
            tools.addView(unit("Metric",false),new LayoutParams(-2,dp(30))); tools.addView(unit("Imperial",true),new LayoutParams(-2,dp(30))); if(upright) tools.addView(new View(activity),new LayoutParams(0,1,1));
            tools.addView(action("Send",Md.PRIMARY,()->send(file)),new LayoutParams(-2,-1));
        } else { if(upright) tools.addView(new View(activity),new LayoutParams(0,1,1)); tools.addView(action("Measure",Md.PRIMARY,()->askCode(file)),new LayoutParams(-2,-1)); }
        tools.addView(action("Delete",Md.ERROR,()->Popup.confirm(activity,file.measured()?"Delete these measurements?":"Delete this rate list?",file.measured()?"They cannot be brought back.":"Measurements taken by it stay.","Keep","Delete",()->{ store.delete(file); showAll(); })),new LayoutParams(-2,-1));
        addView(header,new LayoutParams(-1,dp(Md.BAR))); if(upright) addView(tools,new LayoutParams(-1,dp(Md.BAR)));
        List<String> about=new ArrayList<>(); if(file.measured()) about.add("Project "+file.get("code")); for(String one:new String[]{file.get("client"),file.get("site"),file.get("contractor"),contract(file)}) if(!one.isEmpty()) about.add(one);
        if(file.measured()) about.add(file.sent==0?"Not sent":"Sent "+stamp(file.sent));
        TextView detail=single(label(String.join(" · ",about),Type.CAPTION,Md.OUTLINE,400));
        if(!file.measured()) { detail.setPadding(dp(4),dp(6),0,dp(6)); addView(detail); }
        else {
            LinearLayout line=row(); line.setPadding(dp(4),0,0,0);
            if(upright) { detail.setMaxLines(2); detail.setPadding(dp(4),dp(6),0,0); addView(detail); } else line.addView(detail,new LayoutParams(0,-2,1));
            if(file.correction()) { TextView copy=label("Correction copy, "+count(file.changed(),"change"),Type.CAPTION,Md.WARNING,600); copy.setPadding(dp(Md.PAD),0,dp(Md.PAD),0); line.addView(copy); }
            else line.addView(action("Correction copy",Md.PRIMARY,()->correct(file)),new LayoutParams(-2,-1));
            if(upright) line.addView(new View(activity),new LayoutParams(0,1,1));
            gps=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,500); gps.setPadding(dp(Md.GAP),0,dp(4),0); line.addView(gps);
            com.google.android.material.materialswitch.MaterialSwitch tag=new com.google.android.material.materialswitch.MaterialSwitch(activity); Md.style(tag); tag.setChecked(site.on()); tag.setContentDescription("Tag measurements with GPS"); tag.setOnCheckedChangeListener((button,on)->site.turn(on)); line.addView(tag,new LayoutParams(-2,-2));
            addView(line,new LayoutParams(-1,dp(38))); placed();
        } addView(rule(),new LayoutParams(-1,dp(1)));
        LinearLayout body=column(); if(file.measured()) sheet(body,file); else rates(body,file);
        ScrollView now=scroll=scroll(body); addView(now,new LayoutParams(-1,0,1)); site.listen(gps!=null && isShown()); if(at>0) now.post(()->now.scrollTo(0,at));
    }
    private static boolean same(SiteFile one,SiteFile other) { return one.sheet.equals(other.sheet) && one.get("contract").equals(other.get("contract")); }

    private void rates(LinearLayout body,SiteFile file) {
        for(int i=0;i<file.items.size();i++) {
            SiteFile.Item item=file.items.get(i); LinearLayout line=row(); line.setPadding(dp(4),dp(9),dp(4),dp(9));
            line.addView(label(String.valueOf(i+1),Type.BODY,Md.ON_SURFACE_VARIANT,400),new LayoutParams(dp(30),-2)); LinearLayout words=column(); words.addView(label(item.name,Type.BODY,Md.ON_SURFACE,400)); line.addView(words,new LayoutParams(0,-2,1));
            String fixed=item.shape.about(item.unit,item.name,true); if(!fixed.isEmpty()) { TextView same=label(fixed,Type.CAPTION,Md.OUTLINE,400); if(Md.upright(activity)) { same.setPadding(0,dp(4),0,0); words.addView(same); } else { same.setPadding(dp(8),0,dp(12),0); line.addView(same); } }
            line.addView(label((item.rate.isEmpty()?"":"₹ "+item.rate+" ")+"per "+item.unit,Type.BODY,Md.ON_SURFACE_VARIANT,500)); body.addView(line,new LayoutParams(-1,-2)); body.addView(rule(),new LayoutParams(-1,dp(1)));
        }
    }

    private void sheet(LinearLayout body,SiteFile file) {
        boolean upright=Md.upright(activity); if(!upright) { addView(cells(HEADS,Md.ON_SURFACE_VARIANT,600),new LayoutParams(-1,dp(30))); addView(rule(),new LayoutParams(-1,dp(1))); } int number=0;
        for(SiteFile.Item item:file.items) {
            List<SiteFile.Row> rows=file.rows(item.key); if(rows.isEmpty()) continue;
            Units.Unit unit=Units.of(item); BigDecimal sum=BigDecimal.ZERO; boolean wrong=false; LinearLayout lines=column(); int at=0;
            for(SiteFile.Row one:rows) {
                String quantity; boolean bad=false;
                try { BigDecimal value=Units.quantity(one.cells,unit); quantity=one.mark.gone()?"removed":value==null?"":ArchiCalc.number(value); if(value!=null && !one.mark.gone()) sum=sum.add(value); } catch(IllegalArgumentException | ArithmeticException no) { quantity="Check"; bad=wrong=true; }
                String[] figures={String.valueOf(++at),one.cells[0],one.cells[1],size(item,2,one.cells),size(item,3,one.cells),size(item,4,one.cells),quantity,unit.name}; LinearLayout line=upright?stacked(figures,bad,one.mark.gone()):cells(figures,bad?Md.ERROR:Md.ON_SURFACE,400);
                line.setOnClickListener(v->tapped(item,one)); lines.addView(line,new LayoutParams(-1,upright?-2:dp(38)));
                TextView why=marks(item,one); if(why!=null) lines.addView(why); if(!one.mark.change.isEmpty()) { line.setBackgroundColor(0xff302400); why.setBackgroundColor(0xff302400); }
                if(one.mark.gone() && !upright) for(int i=1;i<6;i++) ((TextView)line.getChildAt(i)).setPaintFlags(android.graphics.Paint.STRIKE_THRU_TEXT_FLAG|android.graphics.Paint.ANTI_ALIAS_FLAG); lines.addView(rule(),new LayoutParams(-1,dp(1)));
            }
            LinearLayout band=row(); band.setBackgroundColor(Md.CONTAINER); band.setPadding(dp(Md.PAD),dp(4),0,dp(4)); TextView name=label(++number+".  "+item.name,Type.BODY,Md.ON_SURFACE,600); name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END); band.addView(name,new LayoutParams(0,-2,1));
            TextView total=label(wrong?unit.needs():ArchiCalc.number(sum)+" "+unit.name,Type.BODY,wrong?Md.ERROR:Md.PRIMARY,600); total.setPadding(dp(12),0,dp(4),0); band.addView(total);
            TextView add=action("+ Add",Md.PRIMARY,()->measure(item,null)); add.setContentDescription("Add a measurement to "+item.name); band.addView(add,new LayoutParams(-2,dp(36))); body.addView(band,new LayoutParams(-1,-2)); body.addView(lines);
        }
        body.addView(action("+ Add item of work",Md.PRIMARY,()->pick(file)),new LayoutParams(-2,dp(42)));
    }
    private String size(SiteFile.Item item,int cell,String[] cells) { return item.shape.show(item.unit,item.name,cell,cells[cell],open.imperial); }
    private String sizes(SiteFile.Item item,String[] cells) { StringBuilder text=new StringBuilder(cells[1]); for(int i=2;i<5;i++) if(!cells[i].isEmpty()) text.append(text.length()==0?"":" × ").append(size(item,i,cells)); return text.toString(); }
    /** What is known of a measurement besides its figures; null if nothing. */
    private TextView marks(SiteFile.Item item,SiteFile.Row row) {
        android.text.SpannableStringBuilder text=new android.text.SpannableStringBuilder(); Mark mark=row.mark;
        if(mark.change.equals(Mark.ADDED)) say(text,"Added in this copy",Md.WARNING); if(mark.gone()) say(text,"Taken out in this copy",Md.WARNING);
        if(mark.change.equals(Mark.CHANGED)) say(text,"Changed. Was: "+(mark.was[0].isEmpty() || mark.was[0].equals(row.cells[0])?"":mark.was[0]+", ")+sizes(item,mark.was)+(mark.wasSeal==null?"":", on site "+mark.wasSeal.when()),Md.WARNING);
        if(mark.seal!=null) say(text,"On site, "+mark.seal.about(),Md.SUCCESS);
        if(text.length()==0) return null;
        TextView why=label("",Type.CAPTION,Md.ON_SURFACE_VARIANT,500); why.setText(text); why.setPadding(dp(40),0,dp(4),dp(Md.GAP)); why.setOnClickListener(v->tapped(item,row)); return why;
    }
    private static void say(android.text.SpannableStringBuilder text,String words,int color) { if(text.length()>0) text.append("     "); int from=text.length(); text.append(words); text.setSpan(new android.text.style.ForegroundColorSpan(color),from,text.length(),0); }

    /** Figures taken on site are not simply changed: this says what can be done instead. */
    private void tapped(SiteFile.Item item,SiteFile.Row row) {
        SiteFile sheet=open;
        if(row.mark.gone()) { choices("Taken out in this copy",new String[]{"Put it back"},()->{ row.mark.back(); keep(sheet); }); return; }
        if(sheet.correction() || row.mark.seal==null) { measure(item,row); return; }
        choices("Taken on site, "+row.mark.seal.when(),new String[]{"Edit the description","Make a correction copy","Edit without the GPS tag"},
            ()->ask("Description","What was measured",row.cells[0],"Save",300,typed->{ row.cells[0]=typed; keep(sheet); return null; }),()->correct(sheet),
            ()->Popup.confirm(activity,"Take the GPS tag off?","The figures can then be edited, and nothing shows any more that they were taken on site. To keep the original, make a correction copy.","Keep it","Take it off",()->{ row.mark.seal=null; keep(sheet); measure(item,row); }));
    }
    private void choices(String title,String[] names,Runnable... actions) {
        LinearLayout body=column(); Dialog[] page={null}; for(int i=0;i<names.length;i++) { Runnable run=actions[i]; option(body,names[i],"","",()->{ page[0].dismiss(); run.run(); }); }
        page[0]=Popup.show(activity,title,body,560,Popup.close("Close"));
    }
    private void correct(SiteFile sheet) { if(sheet.rows.isEmpty()) { toast("Nothing is measured yet"); return; } SiteFile copy=sheet.correct(UUID.randomUUID().toString(),System.currentTimeMillis()); store.save(copy); show(copy); toast("Correction copy made. The original stays as it is."); }

    /** Chooses an item of the rate list and opens its first or next measurement. */
    private void pick(SiteFile file) {
        LinearLayout body=column(); Dialog[] page={null};
        for(SiteFile.Item item:file.items) { int taken=file.rows(item.key).size(); option(body,item.name,"per "+item.unit,taken==0?"":taken+" taken",()->{ page[0].dismiss(); measure(item,null); }); }
        page[0]=Popup.page(activity,"Which item of work?",scroll(body),Popup.close("Close"));
    }
    private void option(LinearLayout body,String title,String detail,String right,Runnable click) {
        LinearLayout line=row(); line.setPadding(dp(4),dp(10),dp(4),dp(10)); line.addView(label(title,Type.TITLE,Md.ON_SURFACE,500),new LayoutParams(0,-2,1));
        if(!right.isEmpty()) { TextView end=label(right,Type.CAPTION,Md.PRIMARY,500); end.setPadding(dp(12),0,0,0); line.addView(end); } TextView more=label(detail,Type.BODY,Md.ON_SURFACE_VARIANT,400); more.setPadding(dp(12),0,0,0); line.addView(more);
        line.setMinimumHeight(dp(44)); line.setOnClickListener(v->click.run()); body.addView(line,new LayoutParams(-1,-2)); body.addView(rule(),new LayoutParams(-1,dp(1)));
    }

    /** Takes a measurement of this item, or changes one, with the same keypad as in Notes. */
    private void measure(SiteFile.Item item,SiteFile.Row row) {
        SiteFile sheet=open; List<SiteFile.Row> before=sheet.rows(item.key); String[] start=row==null?new String[]{"","","","",""}:row.cells.clone();
        MeasureEditor.show(activity,row==null?before.size()+1:before.indexOf(row)+1,sheet.imperial,row==null,start,new MeasureEditor.Work(item.shape,item.unit,item.name,cells->{ Units.Unit unit=Units.of(item); try { BigDecimal value=Units.quantity(cells,unit); return value==null?"":"= "+ArchiCalc.number(value)+" "+unit.name; } catch(IllegalArgumentException | ArithmeticException missing) { return "…"; } }),new MeasureEditor.Result() {
            @Override public void save(String[] cells,boolean another) {
                boolean empty=String.join("",cells).isEmpty();
                SiteFile.Row now=row!=null?row:new SiteFile.Row(item.key,UUID.randomUUID().toString(),cells); Seal fresh=empty?null:site.seal(sheet.place(now),item.key,cells);
                if(!empty && site.on() && fresh==null) toast("Saved without a GPS tag: "+site.state());
                if(row!=null) { row.mark.edit(row.cells,cells,sheet.correction(),fresh); row.cells=cells; } else if(!empty) { now.mark.seal=fresh; if(sheet.correction()) now.mark.change=Mark.ADDED; sheet.rows.add(now); }
                keep(sheet);
                try { Units.quantity(cells,Units.of(item)); } catch(IllegalArgumentException | ArithmeticException no) { toast(Units.of(item).needs()); }
                if(another) measure(item,null);
            }
            @Override public void delete() { if(!sheet.correction() || row.mark.remove()) sheet.rows.remove(row); else { if(row.mark.was!=null) { row.cells=row.mark.was; row.mark.seal=row.mark.wasSeal; row.mark.back(); } row.mark.change=Mark.GONE; } keep(sheet); }
        }).setOnDismissListener(closed->Md.fill(activity));
    }
    private void keep(SiteFile sheet) { store.save(sheet); if(open==sheet) show(sheet); }

    private TextView unit(String name,boolean imperial) {
        boolean chosen=open.imperial==imperial; TextView choice=Md.button(activity,chosen?Md.SECONDARY_CONTAINER:Md.CONTAINER_HIGH,chosen?Md.ON_SURFACE:Md.ON_SURFACE_VARIANT); choice.setText(name); choice.setTextSize(Type.BODY); choice.setTypeface(Md.font(500));
        choice.setPadding(dp(11),0,dp(11),0); choice.setSelected(chosen); choice.setOnClickListener(v->{ open.imperial=imperial; store.rememberUnit(imperial); keep(open); });
        return choice;
    }

    /** Saves the file for the contractor in Downloads and offers to send it. */
    private void send(SiteFile file) {
        if(android.os.Build.VERSION.SDK_INT<29) { toast("Sending needs Android 10"); return; }
        if(file.rows.isEmpty()) { toast("Nothing is measured yet"); return; }
        for(SiteFile.Row row:file.rows) try { Units.quantity(row.cells,Units.of(file.item(row.key))); } catch(IllegalArgumentException | ArithmeticException no) { toast("Correct the measurements marked Check first"); return; }
        long before=file.sent; file.sent=System.currentTimeMillis();
        try { Uri saved=Backup.save(activity,file.fileName(),file.text()); keep(file); PcLink.offer(activity,"Measurements saved",saved,"application/json"); }
        catch(java.io.IOException | RuntimeException error) { file.sent=before; android.util.Log.w("ARLU","Could not save the measurements",error); toast("Could not save the file"); }
    }

    // Parts

    /** A measurement in two lines: what was measured and how much, over its sizes. */
    private LinearLayout stacked(String[] shown,boolean bad,boolean gone) {
        LinearLayout whole=column(),top=row(); whole.setPadding(dp(Md.PAD),dp(9),dp(4),dp(9)); int color=bad?Md.ERROR:Md.ON_SURFACE;
        TextView name=label(shown[0]+".  "+shown[1],Type.BODY,color,500); name.setMaxLines(3); name.setEllipsize(TextUtils.TruncateAt.END); top.addView(name,new LayoutParams(0,-2,1));
        TextView much=label(shown[6]+(gone || bad?"":" "+shown[7]),Type.BODY,color,600); much.setPadding(dp(12),0,0,0); top.addView(much); whole.addView(top);
        StringBuilder sizes=new StringBuilder(shown[2]); for(int i=3;i<6;i++) if(!shown[i].isEmpty()) sizes.append(sizes.length()==0?"":" × ").append(shown[i]);
        if(sizes.length()>0) { TextView under=label(sizes.toString(),Type.CAPTION,Md.ON_SURFACE_VARIANT,400); under.setPadding(0,dp(5),0,0); whole.addView(under); if(gone) under.setPaintFlags(android.graphics.Paint.STRIKE_THRU_TEXT_FLAG|android.graphics.Paint.ANTI_ALIAS_FLAG); }
        if(gone) name.setPaintFlags(android.graphics.Paint.STRIKE_THRU_TEXT_FLAG|android.graphics.Paint.ANTI_ALIAS_FLAG);
        return whole;
    }

    private LinearLayout cells(String[] values,int color,int weight) {
        LinearLayout line=row();
        for(int i=0;i<values.length;i++) { TextView cell=single(label(values[i],Type.BODY,color,weight)); cell.setGravity((i==1?Gravity.LEFT:Gravity.CENTER_HORIZONTAL)|Gravity.CENTER_VERTICAL); cell.setPadding(dp(4),0,dp(4),0); line.addView(cell,new LayoutParams(0,-1,WIDTHS[i])); }
        return line;
    }
    private void toast(String message) { Md.toast(this,message); }
    private static String stamp(long time) { return STAMP.format(Instant.ofEpochMilli(time).atZone(PersonalData.HOSPET)); }
    private static TextView single(TextView text) { text.setMaxLines(1); text.setEllipsize(TextUtils.TruncateAt.END); return text; }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout view=new LinearLayout(activity); view.setOrientation(VERTICAL); return view; }
    private LinearLayout row() { LinearLayout view=new LinearLayout(activity); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private View rule() { View view=new View(activity); view.setBackgroundColor(Md.OUTLINE_VARIANT); return view; }
    private ScrollView scroll(View content) { ScrollView view=new ScrollView(activity); view.setVerticalScrollBarEnabled(false); view.addView(content); return view; }
    private TextView label(String value,float size,int color,int weight) {
        TextView text=new TextView(activity); text.setText(value); text.setTextSize(size); text.setTextColor(color); text.setTypeface(Md.font(weight)); text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false); return text;
    }
    private TextView action(String value,int color,Runnable click) {
        TextView text=Md.button(activity,0,color); text.setText(value); text.setTextSize(Type.BODY); text.setTypeface(Md.font(500)); text.setPadding(dp(11),0,dp(11),0); text.setOnClickListener(v->click.run()); return text;
    }
}
