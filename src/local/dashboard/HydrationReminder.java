package local.dashboard;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

final class HydrationReminder {
    static final String ACTION="local.dashboard.HYDRATION_REMINDER";
    private static final String SLOT="slot", NEXT="next", LAST="last", PROMPT_UNTIL="prompt-until";
    private static final int REQUEST=40;
    private static final long PROMPT_MS=5*60_000L;

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("hydration-reminder",Context.MODE_PRIVATE);
    }

    private static boolean enabled(Context context) {
        return DashboardSettings.store(context).getBoolean(DashboardSettings.HYDRATION,true);
    }

    private static PendingIntent alarm(Context context,long slot) {
        Intent intent=new Intent(context,HydrationReceiver.class).setAction(ACTION).putExtra(SLOT,slot);
        return PendingIntent.getBroadcast(context,REQUEST,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }

    static synchronized void schedule(Context context) {
        AlarmManager manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        SharedPreferences data=store(context);
        if(!enabled(context)) {
            manager.cancel(alarm(context,0));
            data.edit().remove(NEXT).remove(PROMPT_UNTIL).apply();
            return;
        }
        long now=System.currentTimeMillis(), previous=data.getLong(NEXT,0);
        long slot=HydrationSchedule.isDue(previous,now) && data.getLong(LAST,0)!=previous
            ?previous:HydrationSchedule.nextAfter(now);
        data.edit().putLong(NEXT,slot).apply();
        PendingIntent pending=alarm(context,slot);
        long trigger=Math.max(now,slot);
        try {
            if(Build.VERSION.SDK_INT<31 || manager.canScheduleExactAlarms())
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending);
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending);
        } catch(SecurityException denied) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending);
        }
    }

    static synchronized boolean acceptAlarm(Context context,long slot,long now) {
        SharedPreferences data=store(context);
        if(!enabled(context) || slot!=data.getLong(NEXT,0) || slot==data.getLong(LAST,0) ||
            !HydrationSchedule.isDue(slot,now)) return false;
        data.edit().putLong(LAST,slot).putLong(PROMPT_UNTIL,now+PROMPT_MS).apply();
        return true;
    }

    static boolean promptActive(Context context) {
        return enabled(context) && store(context).getLong(PROMPT_UNTIL,0)>System.currentTimeMillis();
    }

    static int glassesToday(Context context) {
        return glassesOn(context,System.currentTimeMillis());
    }

    static int glassesOn(Context context,long now) {
        return Math.max(0,store(context).getInt("glasses-"+HydrationSchedule.dayKey(now),0));
    }

    static boolean logGlass(Context context,boolean fromReminder) {
        return logGlass(context,fromReminder,System.currentTimeMillis());
    }

    static synchronized boolean logGlass(Context context,boolean fromReminder,long now) {
        SharedPreferences data=store(context);
        if(fromReminder && (!enabled(context) || data.getLong(PROMPT_UNTIL,0)<=now)) return false;
        String key="glasses-"+HydrationSchedule.dayKey(now);
        int count=glassesOn(context,now);
        data.edit().putInt(key,count==Integer.MAX_VALUE?count:count+1).remove(PROMPT_UNTIL).apply();
        return true;
    }

    static long slot(Intent intent) { return intent.getLongExtra(SLOT,0); }

    static void playChime(Context context,Runnable finished) {
        AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        NotificationManager notifications=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        int interruption=notifications.getCurrentInterruptionFilter();
        if(audio.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL || audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)==0 ||
            (interruption!=NotificationManager.INTERRUPTION_FILTER_ALL && interruption!=NotificationManager.INTERRUPTION_FILTER_UNKNOWN)) {
            finished.run(); return;
        }
        int resource=context.getResources().getIdentifier("hydration_chime","raw",context.getPackageName());
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        MediaPlayer player;
        try {
            player=MediaPlayer.create(context.getApplicationContext(),resource,attributes,AudioManager.AUDIO_SESSION_ID_GENERATE);
        } catch(RuntimeException failure) {
            Log.w("HospetDashboard","Unable to prepare hydration chime",failure);
            finished.run(); return;
        }
        if(player==null) { finished.run(); return; }
        AtomicBoolean released=new AtomicBoolean();
        Runnable complete=()->{
            if(released.compareAndSet(false,true)) {
                player.release();
                finished.run();
            }
        };
        try {
            player.setOnCompletionListener(ignored->complete.run());
            player.setOnErrorListener((ignored,what,extra)->{complete.run();return true;});
            player.start();
            new Handler(Looper.getMainLooper()).postDelayed(complete,4000);
        } catch(RuntimeException failure) {
            Log.w("HospetDashboard","Unable to play hydration chime",failure);
            complete.run();
        }
    }
}
