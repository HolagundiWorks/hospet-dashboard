package local.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** What every separate ARLU app has in common: the title bar with a button back to ARLU, the hidden system bars and the night brightness. */
abstract class SuiteActivity extends AppCompatActivity {
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH);
    private static final ZoneId HOSPET=ZoneId.of("Asia/Kolkata");
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView clock,battery;

    /** The name in the title bar. */
    abstract String title();
    /** The mark in front of the name: the logo of the app. */
    void mark(TextView title) { Brand.title(title); }
    /** What fills the bar between the name and the clock, or null. */
    View middle() { return null; }
    /** Version and developer. */
    abstract void about();
    /** What stands under the title bar. */
    abstract View content();

    private final Runnable tick=new Runnable() {
        @Override public void run() { clock.setText(ZonedDateTime.now(HOSPET).format(CLOCK)); handler.postDelayed(this,1000); }
    };
    private final BroadcastReceiver batteryReceiver=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            int level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100);
            int percent=level<0 || scale<=0?-1:Math.round(100f*level/scale);
            battery.setText(percent<0?"--":percent+"%");
            int status=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
            boolean charging=status==BatteryManager.BATTERY_STATUS_CHARGING || status==BatteryManager.BATTERY_STATUS_FULL;
            battery.setTextColor(charging?Md.SUCCESS:percent<0 || percent>=30?Md.ON_SURFACE:percent<15?Md.ERROR:Md.WARNING);
        }
    };

    @Override protected void onCreate(Bundle state) {
        Look.before(); super.onCreate(state); Md.init(this); Look.apply(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if(android.os.Build.VERSION.SDK_INT>=27) setShowWhenLocked(true);
        // The page's own colour also beside the camera, which is a black strip otherwise.
        if(android.os.Build.VERSION.SDK_INT>=28) { WindowManager.LayoutParams window=getWindow().getAttributes(); window.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; getWindow().setAttributes(window); }
        LinearLayout screen=new LinearLayout(this); screen.setOrientation(LinearLayout.VERTICAL); screen.setBackgroundColor(Md.SURFACE);
        LinearLayout bar=new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(Md.PAD),0,0,0);
        TextView title=label(Md.ON_SURFACE,600); mark(title); title.setText(title());
        View middle=middle();
        bar.addView(title,middle==null?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-2,-1));
        if(middle!=null) bar.addView(middle,new LinearLayout.LayoutParams(0,-1,1));
        clock=label(Md.ON_SURFACE_VARIANT,500); bar.addView(clock,new LinearLayout.LayoutParams(-2,-1));
        battery=label(Md.ON_SURFACE,500);
        LinearLayout.LayoutParams last=new LinearLayout.LayoutParams(-2,-1); last.setMargins(dp(16),0,dp(4),0);
        bar.addView(battery,last);
        ImageView about=new ImageView(this); about.setImageDrawable(getDrawable(getResources().getIdentifier("carbon_information","drawable",getPackageName()))); about.setColorFilter(Md.ON_SURFACE); about.setPadding(dp(12),dp(12),dp(12),dp(12)); about.setContentDescription("About"); about.setTooltipText("About");
        about.setOnClickListener(view->about()); bar.addView(about,new LinearLayout.LayoutParams(dp(Md.TOUCH),-1));
        ImageView home=new ImageView(this);
        home.setImageDrawable(getDrawable(getResources().getIdentifier("carbon_home","drawable",getPackageName())));
        home.setColorFilter(Md.PRIMARY); home.setPadding(dp(12),dp(12),dp(12),dp(12)); home.setContentDescription("Back to the home screen");
        home.setOnClickListener(view->moveTaskToBack(true));
        bar.addView(home,new LinearLayout.LayoutParams(dp(Md.TOUCH),-1));
        LinearLayout.LayoutParams top=new LinearLayout.LayoutParams(-1,dp(Md.BAR));
        top.setMargins(dp(Md.MARGIN),dp(Md.MARGIN),dp(Md.MARGIN),0);
        screen.addView(bar,top);
        screen.addView(content(),new LinearLayout.LayoutParams(-1,0,1));
        setContentView(screen);
        // Nothing to read or press behind the camera, whichever side it is on.
        if(android.os.Build.VERSION.SDK_INT>=28) screen.setOnApplyWindowInsetsListener((view,insets)->{
            android.view.DisplayCutout hole=insets.getDisplayCutout();
            if(hole==null) view.setPadding(0,0,0,0); else view.setPadding(hole.getSafeInsetLeft(),hole.getSafeInsetTop(),hole.getSafeInsetRight(),hole.getSafeInsetBottom());
            return insets;
        });
        brightness(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); brightness(intent); }

    /** ARLU dims its own window at night and says by how much, so that this one does not glare after it. */
    private void brightness(Intent intent) {
        float level=intent.getFloatExtra("brightness",-1);
        WindowManager.LayoutParams window=getWindow().getAttributes();
        window.screenBrightness=level>0 && level<=1?level:-1;
        getWindow().setAttributes(window);
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(batteryReceiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        handler.post(tick);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(tick); unregisterReceiver(batteryReceiver);
        super.onStop();
    }

    /** Leaves the app open behind, so that what was typed is still there. */
    @Override public void onBackPressed() { moveTaskToBack(true); }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
            |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private TextView label(int color,int weight) {
        TextView text=new TextView(this); text.setTextSize(Type.HEADER); text.setTextColor(color); Md.face(text,weight);
        text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false); text.setSingleLine(true);
        return text;
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
