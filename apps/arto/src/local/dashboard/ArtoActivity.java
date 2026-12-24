package local.dashboard;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.shape.ShapeAppearanceModel;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** ARTO: the dashboard, Plan, Archi Calc, Notes and Site measurements of ARLU as one upright app beside the phone's others. */
public final class ArtoActivity extends AppCompatActivity implements Host {
    private static final int HOME=0, PLAN=1, CALCULATOR=2, NOTES=3, SITE=4;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ActivityResultLauncher<String> microphone=registerForActivityResult(new ActivityResultContracts.RequestPermission(),yes->voice().permitted(yes));
    private Outside outside; private HomeView home; private PersonalDashboardView plan; private CalculatorView calculator; private NotesView notes; private SiteView site; private View[] pages; private BottomNavigationView bar; private Voice voice; private long lastBackup; private int battery=-1; private String charging="Unknown";

    private final BroadcastReceiver power=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            int level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100),status=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
            battery=level<0 || scale<=0?-1:Math.round(100f*level/scale); charging=status==BatteryManager.BATTERY_STATUS_FULL?"Full":status==BatteryManager.BATTERY_STATUS_CHARGING?"Charging":intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0?"Plugged in":"On battery";
        }
    };
    private final Runnable tick=new Runnable() {
        @Override public void run() { home.update(); outside.refresh(); if(System.currentTimeMillis()-lastBackup>=3600000) backUp(); handler.postDelayed(this,1000); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); Md.init(this); getWindow().setStatusBarColor(Md.SURFACE); getWindow().setNavigationBarColor(Md.CONTAINER); City.chosen(this).use();
        outside=new Outside(this,()->{ if(home!=null) home.refresh(); });
        home=new HomeView(this,outside,()->show(PLAN),()->City.pick(this,this::moved)); plan=new PersonalDashboardView(this,PersonalDashboardView.Page.PLAN); calculator=new CalculatorView(this); notes=new NotesView(this); site=new SiteView(this,()->pick(ratePicker)); pages=new View[]{home,plan,calculator,notes,site};
        voice=new Voice(this,this::perform,()->microphone.launch(android.Manifest.permission.RECORD_AUDIO)); notes.dictation(voice::dictate);
        LinearLayout screen=new LinearLayout(this); screen.setOrientation(LinearLayout.VERTICAL); screen.setBackgroundColor(Md.SURFACE); screen.addView(top(),new LinearLayout.LayoutParams(-1,dp(52)));
        FrameLayout room=new FrameLayout(this); for(View page:pages) room.addView(page,new FrameLayout.LayoutParams(-1,-1)); screen.addView(room,new LinearLayout.LayoutParams(-1,0,1)); screen.addView(navigation(),new LinearLayout.LayoutParams(-1,dp(64))); setContentView(screen);
        int at=state==null?HOME:state.getInt("page",HOME); bar.setSelectedItemId(at+1); show(at); App.host=this;
        if(Vault.lost(this)) handler.post(()->Popup.show(this,"This phone has lost its key",Popup.text(this,"Notes, plans and site measurements are kept encrypted, and the phone no longer has the key to them, as can happen when its security is reset. Restore them from the last backup in Downloads/ARTO, under Settings, Backup.",Type.TITLE,Md.ON_SURFACE),600,Popup.close("Close")));
        // Not again when Android brings the screen back.
        if(state==null) opened(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); state.putInt("page",bar.getSelectedItemId()-1); }
    private Voice voice() { return voice; }

    private View top() {
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(Md.MARGIN+4),0,dp(4),0);
        ImageView logo=new ImageView(this); logo.setImageDrawable(Brand.logo(this,24)); logo.setContentDescription(App.NAME+", "+App.MOTTO); top.addView(logo,new LinearLayout.LayoutParams(-2,-2)); top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        top.addView(tool("ic_mic","Speak a command",()->voice.command()),new LinearLayout.LayoutParams(dp(48),dp(48))); top.addView(tool("carbon_settings","Settings",()->SettingsPage.show(this)),new LinearLayout.LayoutParams(dp(48),dp(48))); return top;
    }
    private MaterialButton tool(String icon,String name,Runnable click) {
        MaterialButton button=Popup.button(this,"",Popup.PLAIN,click); button.setPadding(0,0,0,0); button.setContentDescription(name); button.setIcon(getDrawable(getResources().getIdentifier(icon,"drawable",getPackageName()))); button.setIconTint(ColorStateList.valueOf(Md.ON_SURFACE)); button.setIconSize(dp(22)); button.setIconPadding(0); button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START); return button;
    }
    private View navigation() {
        bar=new BottomNavigationView(this); bar.setBackgroundColor(Md.CONTAINER); bar.setElevation(0); bar.setLabelVisibilityMode(BottomNavigationView.LABEL_VISIBILITY_LABELED); bar.setMinimumHeight(0);
        String[][] all={{"Home","carbon_home"},{"Plan","plan_checklist"},{"Calculator","carbon_calculator"},{"Notes","ic_note"},{"Site","ic_ruler"}}; for(int i=0;i<all.length;i++) bar.getMenu().add(0,i+1,i,all[i][0]).setIcon(getResources().getIdentifier(all[i][1],"drawable",getPackageName()));
        ColorStateList colors=new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{Md.ON_SURFACE,Md.ON_SURFACE_VARIANT}); bar.setItemIconTintList(colors); bar.setItemTextColor(colors); bar.setItemIconSize(dp(22)); bar.setItemActiveIndicatorColor(ColorStateList.valueOf(Md.PRIMARY_CONTAINER));
        bar.setItemActiveIndicatorShapeAppearance(ShapeAppearanceModel.builder().setAllCornerSizes(dp(Md.CORNER)).build()); bar.setItemActiveIndicatorHeight(dp(28)); bar.setItemActiveIndicatorWidth(dp(52)); bar.setItemPaddingTop(dp(8)); bar.setItemPaddingBottom(dp(8)); face(bar);
        bar.setOnItemSelectedListener(chosen->{ int to=chosen.getItemId()-1; if(to==NOTES && notes.isShown()) while(notes.back()) { /* Back to the list of notes. */ } if(to==SITE && site.isShown()) site.showAll(); visible(to); return true; });
        return bar;
    }
    /** The library would use the phone's own font. */
    private static void face(View view) { if(view instanceof TextView) ((TextView)view).setTypeface(Md.font(500)); if(view instanceof ViewGroup) for(int i=0;i<((ViewGroup)view).getChildCount();i++) face(((ViewGroup)view).getChildAt(i)); }
    private void show(int page) { if(bar.getSelectedItemId()!=page+1) bar.setSelectedItemId(page+1); else visible(page); }
    private void visible(int page) { for(int i=0;i<pages.length;i++) pages[i].setVisibility(i==page?View.VISIBLE:View.GONE); if(page==HOME) home.refresh(); if(page==PLAN) plan.reload(); }
    private boolean at(int page) { return pages[page].getVisibility()==View.VISIBLE; }

    /** Another city, or another setting of what Home shows. */
    void moved() {
        City.chosen(this).use();
        home.moved(); outside.again();
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); opened(intent); }
    /** A contractor's rate list that another app opened with ARTO or shared to it. */
    private void opened(Intent intent) {
        if((intent.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0) return;
        Uri file=Intent.ACTION_VIEW.equals(intent.getAction())?intent.getData():Intent.ACTION_SEND.equals(intent.getAction())?intent.getParcelableExtra(Intent.EXTRA_STREAM):null;
        if(file!=null && "content".equals(file.getScheme())) { show(SITE); site.receive(file); }
    }
    @Override public void onBackPressed() { if(at(NOTES) && notes.back() || at(SITE) && site.back()) return; if(!at(HOME)) show(HOME); else moveTaskToBack(true); }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results) { super.onRequestPermissionsResult(request,names,results); if(request==Site.ASK) site.answered(); }

    @Override protected void onStart() { super.onStart(); registerReceiver(power,new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); PomodoroTimer.restore(this); calculator.show(); backUp(); handler.post(tick); voice.started(true); }
    @Override protected void onStop() { voice.started(false); backUp(); handler.removeCallbacks(tick); unregisterReceiver(power); super.onStop(); }
    @Override protected void onDestroy() { if(App.host==this) App.host=null; voice.close(); outside.close(); super.onDestroy(); }
    private void backUp() { lastBackup=System.currentTimeMillis(); DailyBackup.run(this); }

    // For the PC's page

    @Override public JSONObject day() throws JSONException { outside.refresh(); return home.day(battery,charging); }
    @Override public Bitmap moon() { return outside.moon.snapshot(Instant.now()).image; }
    @Override public boolean free(String note) { return notes.free(note); }
    @Override public void noteChanged(String note) { notes.changed(note); }
    @Override public void planChanged() { plan.reload(); home.refresh(); home.focus.update(); }

    /** Carries out a spoken command. Whatever carries words opens for a look before it counts. */
    private void perform(VoiceCommand command) {
        switch(command.act) {
            case HOME: show(HOME); break;
            case PLAN: show(PLAN); break;
            case CALCULATOR: show(CALCULATOR); break;
            case NOTES: show(NOTES); notes.closeNote(); break;
            case SITE: show(SITE); site.showAll(); break;
            case SETTINGS: SettingsPage.show(this); break;
            case NOTE: show(NOTES); if(command.text.isEmpty()) voice.dictate(said->notes.begin(NoteStore.Kind.BLANK,said+".")); else notes.begin(NoteStore.Kind.BLANK,command.text+"."); break;
            case MEASURE: show(NOTES); notes.begin(NoteStore.Kind.MEASURE,""); break;
            case SELECTION: show(NOTES); notes.begin(NoteStore.Kind.SELECTION,""); break;
            case TASK: case FOLLOW_UP: case VISIT:
                show(PLAN); if(!command.text.isEmpty()) { plan.begin(command.act,command.text); break; }
                voice.sentence(command.act==VoiceCommand.Act.TASK?"New task":command.act==VoiceCommand.Act.FOLLOW_UP?"New follow-up":"New site visit or meeting",said->plan.begin(command.act,VoiceCommand.sentence(said))); break;
            case FOCUS_START: case FOCUS_PAUSE:
                show(HOME); boolean start=command.act==VoiceCommand.Act.FOCUS_START; PomodoroTimer.State timer=PomodoroTimer.state(this); if(timer.running!=start) PomodoroTimer.toggle(this); String kind=timer.focus?"Focus":"Break";
                toast(timer.running==start?(start?kind+" is already running":"The timer is not running"):start && timer.remaining==0?"Set the length on the ring first":kind+(start?" started":" paused")); home.focus.update(); break;
            case CANCEL: break;
            default: toast("That is not in ARTO");
        }
    }
    private void toast(String words) { Md.toast(findViewById(android.R.id.content),words); }

    // Backup

    /** The phone's own file picker, opened where ARLU's and ARTO's backups are. */
    private final ActivityResultLauncher<String[]> backupPicker=registerForActivityResult(new ActivityResultContracts.OpenDocument() {
        @Override public Intent createIntent(Context context,String[] types) { return super.createIntent(context,types).putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Download/"+App.NAME)); }
    },uri->{ if(uri!=null) askRestore(uri); });
    private final ActivityResultLauncher<String[]> ratePicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{ if(uri!=null) site.receive(uri); });
    /** Where in Google Drive the daily backup goes. The grant has to outlast this run of the app. */
    private final ActivityResultLauncher<String> drivePicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json") {
        @Override public Intent createIntent(Context context,String name) { return super.createIntent(context,name).addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); }
    },uri->{ if(uri!=null) connectDrive(uri); });
    private void pick(ActivityResultLauncher<String[]> picker) { try { picker.launch(new String[]{"*/*"}); } catch(ActivityNotFoundException missing) { toast("This phone has no file picker"); } }

    private void askDrive() {
        if(!DailyBackup.hasDrive(this)) { say("Google Drive is not on this phone","Install the Google Drive app and sign in to it, then connect it here. Until then the daily backup stays in Downloads/ARTO on this phone."); return; }
        Popup.show(this,"Connect Google Drive",Popup.text(this,"On the next screen, open the menu at the top left and choose Drive. Go to the folder you want and tap Save.\n\nARTO makes one file there and keeps it up to date. It cannot see anything else in your Drive.",Type.TITLE,Md.ON_SURFACE),600,Popup.close("Cancel"),Popup.run("Choose a place",Popup.FILLED,()->{ try { drivePicker.launch(DailyBackup.FILE); } catch(ActivityNotFoundException missing) { toast("This phone has no file picker"); } }));
    }
    private void say(String title,String words) { Popup.show(this,title,Popup.text(this,words,Type.TITLE,Md.ON_SURFACE),600,Popup.close("Close")); }
    /** The file made for the backups. One made elsewhere, such as on the phone itself, is taken away again. */
    private void connectDrive(Uri file) {
        if(DailyBackup.DRIVE.equals(file.getAuthority())) { DailyBackup.connect(this,file); toast("Google Drive connected"); return; }
        new Thread(()->{ try { DocumentsContract.deleteDocument(getContentResolver(),file); } catch(FileNotFoundException | RuntimeException error) { Log.w(App.NAME,"Could not remove the empty file",error); } },"arto-drive").start();
        say("That place is not in Google Drive","Connect again, and choose Drive from the menu at the top left before you tap Save.");
    }

    /** One line of the backup popup: a name over how it is doing, and what changes it. */
    private TextView backupLine(LinearLayout body,String name,View control) {
        LinearLayout line=new LinearLayout(this),words=new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL); line.setGravity(Gravity.CENTER_VERTICAL); line.setMinimumHeight(dp(56)); words.addView(Popup.text(this,name,Type.TITLE,Md.ON_SURFACE)); TextView about=Popup.text(this,"",Type.CAPTION,Md.ON_SURFACE_VARIANT); words.addView(about);
        LinearLayout.LayoutParams room=new LinearLayout.LayoutParams(0,-2,1); room.setMargins(0,0,dp(8),0); line.addView(words,room); line.addView(control,new LinearLayout.LayoutParams(-2,dp(40))); body.addView(line,new LinearLayout.LayoutParams(-1,-2)); return about;
    }
    void showBackup() {
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); Dialog[] shown={null}; MaterialSwitch daily=new MaterialSwitch(this); Md.style(daily); daily.setChecked(DailyBackup.on(this)); daily.setContentDescription("Daily backup"); daily.setOnCheckedChangeListener((button,on)->DailyBackup.turn(this,on));
        TextView phone=backupLine(body,"Daily backup",daily); MaterialButton connect=Popup.button(this,"Disconnect",Popup.PLAIN,()->{}); TextView drive=backupLine(body,"Google Drive",connect);
        Runnable news=()->{
            TextView[] lines={phone,drive}; for(int i=0;i<2;i++) { lines[i].setText(DailyBackup.about(this,i==1)); lines[i].setTextColor(DailyBackup.wrong(this,i==1)?Md.ERROR:Md.ON_SURFACE_VARIANT); }
            boolean on=DailyBackup.connected(this); connect.setText(on?"Disconnect":"Connect"); connect.setTextColor(on?Md.ERROR:Md.PRIMARY); connect.setOnClickListener(v->{ if(on) DailyBackup.disconnect(this); else { shown[0].dismiss(); askDrive(); } });
        };
        news.run(); DailyBackup.watcher=news; body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { @Override public void onViewAttachedToWindow(View view) { } @Override public void onViewDetachedFromWindow(View view) { if(DailyBackup.watcher==news) DailyBackup.watcher=null; } });
        BackupPassword.line(this,(name,control)->backupLine(body,name,control),()->DailyBackup.again(this));
        TextView text=Popup.text(this,"A backup holds your notes, site measurements, plans, calculator tape and settings. Daily ones are in Downloads/ARTO, one for each day with changes, the last 30 of them. Restore replaces what is here with a file you pick. One from ARLU works too.",Type.BODY,Md.ON_SURFACE_VARIANT); text.setPadding(0,dp(10),0,0); body.addView(text);
        shown[0]=Popup.show(this,"Backup",body,640,Popup.close("Close"),Popup.run("Restore",Popup.TONAL,()->pick(backupPicker)),Popup.run("Export",Popup.FILLED,this::exportBackup));
    }
    private void exportBackup() {
        if(Build.VERSION.SDK_INT<29) { toast("Export needs Android 10"); return; }
        try { PcLink.offer(this,"Backup saved",Backup.export(this,App.NAME+" backup"),"application/json"); } catch(IOException | RuntimeException error) { Log.w(App.NAME,"Could not export",error); toast("Could not save the backup"); }
    }
    private void askRestore(Uri uri) {
        String file; try { file=Backup.file(this,uri); } catch(IOException | RuntimeException error) { Log.w(App.NAME,"Could not open the backup",error); toast("The file could not be opened"); return; }
        BackupPassword.unlock(this,file,this::offerRestore);
    }
    private void offerRestore(String text) {
        Backup.Contents contents; try { contents=Backup.read(text); } catch(IOException | RuntimeException error) { Log.w(App.NAME,"Could not read the backup",error); toast("That file is not a backup of ARTO or ARLU"); return; }
        String saved=DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a",Locale.ENGLISH).format(Instant.ofEpochMilli(contents.saved).atZone(PersonalData.HOSPET));
        Popup.confirm(this,"Restore this backup?","Saved "+saved+". It replaces the notes, site measurements, tasks and settings in ARTO. A copy of what is here now goes to Downloads/ARTO first.","Cancel","Restore",()->restore(contents));
    }
    private void restore(Backup.Contents contents) {
        if(Build.VERSION.SDK_INT>=29) try { Backup.export(this,App.NAME+" before restore"); } catch(IOException | RuntimeException error) { Log.w(App.NAME,"Could not keep a copy",error); toast("Nothing restored: could not save a copy first"); return; }
        // ARLU's backup has no city: the one chosen here stays.
        SharedPreferences settings=DashboardSettings.store(this); City city=City.chosen(this); boolean shown=Almanac.on(this),matha=Almanac.matha(this),fullMoon=Almanac.fullMoon(this);
        if(!Backup.restore(this,contents)) { toast("Some of the backup could not be written"); return; }
        if(!settings.contains("city")) { city.choose(this); settings.edit().putBoolean(Almanac.ON,shown).putBoolean(Almanac.MATHA,matha).putBoolean(Almanac.FULL_MOON,fullMoon).apply(); }
        // Every screen reads its data again.
        recreate();
    }

    void showAbout() {
        String version=""; try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; } catch(PackageManager.NameNotFoundException unlikely) { /* It is this app. */ }
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); ImageView logo=new ImageView(this); logo.setImageDrawable(Brand.logo(this,44)); logo.setContentDescription(App.NAME); LinearLayout.LayoutParams place=new LinearLayout.LayoutParams(-2,-2); place.setMargins(0,dp(4),0,dp(14)); body.addView(logo,place);
        body.addView(Popup.text(this,App.MOTTO,Type.HEADLINE,Md.TERTIARY)); body.addView(Popup.text(this,"Version "+version,Type.BODY,Md.ON_SURFACE_VARIANT)); body.addView(Popup.text(this,"\nDeveloped by "+App.MAKER+"\ngithub.com/"+App.MAKER,Type.TITLE,Md.ON_SURFACE));
        body.addView(Popup.text(this,"\nWeather, air and places: Open-Meteo.com and GeoNames (CC BY 4.0). Moon: NASA’s Scientific Visualization Studio. Notes, plans, measurements and the calculator’s tape are encrypted on this phone.",Type.CAPTION,Md.ON_SURFACE_VARIANT));
        Popup.show(this,"About",body,480,Popup.close("Close"));
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
