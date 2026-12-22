package local.dashboard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

final class WellnessReminder {
    static final String ACTION="local.dashboard.WELLNESS_REMINDER";
    private static final int REQUEST=41;
    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("wellness-reminders",Context.MODE_PRIVATE);
    }
    static boolean enabled(Context context,int kind) { return store(context).getBoolean("enabled-"+kind,true); }
    static void setEnabled(Context context,int kind,boolean enabled) {
        SharedPreferences data=store(context);
        SharedPreferences.Editor edit=data.edit().putBoolean("enabled-"+kind,enabled);
        if(!enabled && data.getInt("prompt-kind",-1)==kind) edit.remove("prompt-until").remove("prompt-kind");
        edit.apply();
        schedule(context);
    }
    private static PendingIntent alarm(Context context,int kind,long slot) {
        return PendingIntent.getBroadcast(context,REQUEST,new Intent(context,WellnessReceiver.class).setAction(ACTION)
            .putExtra("kind",kind).putExtra("slot",slot),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static synchronized void schedule(Context context) {
        SharedPreferences data=store(context);
        AlarmManager manager=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        long now=System.currentTimeMillis();
        int previousKind=data.getInt("next-kind",-1); long previous=data.getLong("next",0);
        boolean[] active={enabled(context,0),enabled(context,1),enabled(context,2)};
        WellnessSchedule.Slot next=previousKind>=0 && previousKind<active.length && active[previousKind] &&
            WellnessSchedule.due(previousKind,previous,now) && previous!=data.getLong("last",0)
            ?new WellnessSchedule.Slot(previousKind,previous):WellnessSchedule.next(now,active);
        if(next==null) {
            manager.cancel(alarm(context,-1,0));
            data.edit().remove("next").remove("next-kind").apply();
            return;
        }
        data.edit().putInt("next-kind",next.kind).putLong("next",next.time).apply();
        PendingIntent pending=alarm(context,next.kind,next.time);
        long trigger=Math.max(now,next.time);
        try {
            if(Build.VERSION.SDK_INT<31 || manager.canScheduleExactAlarms())
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending);
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending);
        } catch(SecurityException denied) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,pending); }
    }
    static synchronized boolean accept(Context context,int kind,long slot,long now) {
        SharedPreferences data=store(context);
        if(!WellnessSchedule.due(kind,slot,now) || !enabled(context,kind) ||
            slot!=data.getLong("next",0) || kind!=data.getInt("next-kind",-1) || slot==data.getLong("last",0)) return false;
        data.edit().putLong("last",slot).putInt("prompt-kind",kind).putLong("prompt-until",now+5*60_000L).apply();
        return true;
    }
    static String prompt(Context context) {
        SharedPreferences data=store(context);
        int kind=data.getInt("prompt-kind",-1);
        return kind>=0 && kind<WellnessSchedule.LABELS.length && enabled(context,kind) &&
            data.getLong("prompt-until",0)>System.currentTimeMillis()?WellnessSchedule.LABELS[kind]:"";
    }
    static void dismiss(Context context) { store(context).edit().remove("prompt-until").remove("prompt-kind").apply(); }
    static WellnessSchedule.Slot next(Context context) {
        return WellnessSchedule.next(System.currentTimeMillis(),new boolean[]{enabled(context,0),enabled(context,1),enabled(context,2)});
    }
}
