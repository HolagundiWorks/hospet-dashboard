package local.dashboard;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import java.time.Instant;
import java.time.ZoneId;

final class PomodoroTimer {
    static final long FOCUS = 25 * 60_000L;
    static final long BREAK = 5 * 60_000L;
    private static final String SILENT_CHANNEL="pomodoro-quiet";
    private static MediaPlayer chime;
    private static final String DEADLINE = "deadline";

    static final class State {
        final boolean focus, running;
        final long remaining;
        State(boolean focus, boolean running, long remaining) {
            this.focus = focus; this.running = running; this.remaining = remaining;
        }
    }

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("pomodoro-timer", Context.MODE_PRIVATE);
    }

    private static String durationKey(boolean focus) { return focus?"focus-duration":"break-duration"; }

    private static long duration(SharedPreferences data, boolean focus) {
        return Math.max(0,Math.min(TimerDial.MAX_DURATION,data.getLong(durationKey(focus),focus?FOCUS:BREAK)));
    }

    static synchronized State state(Context context) {
        SharedPreferences data = store(context);
        long end = data.getLong(DEADLINE, 0);
        if (end > 0 && end <= System.currentTimeMillis()) complete(context, end);
        boolean focus = data.getBoolean("focus", true);
        end = data.getLong(DEADLINE, 0);
        long remaining = end > 0 ? end-System.currentTimeMillis() : data.getLong("remaining", duration(data,focus));
        return new State(focus, end > 0, Math.max(0,Math.min(TimerDial.MAX_DURATION,remaining)));
    }

    static synchronized void toggle(Context context) {
        State state = state(context);
        SharedPreferences.Editor edit = store(context).edit();
        if (state.running) {
            edit.putLong(DEADLINE, 0).putLong("remaining", state.remaining).apply();
            cancel(context);
        } else if (state.remaining>0) {
            long end = System.currentTimeMillis()+state.remaining;
            edit.putLong(DEADLINE, end).apply();
            arm(context, end);
        }
    }

    /** Sets the alarm of a running timer again: a restart of the phone clears it. */
    static synchronized void restore(Context context) {
        State state = state(context);
        if (state.running) arm(context, store(context).getLong(DEADLINE, 0));
    }

    private static void arm(Context context, long end) {
        AlarmManager alarms = (AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending = alarmIntent(context, end);
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending);
            } else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending);
        } catch (SecurityException e) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending);
        }
    }

    static synchronized void reset(Context context) {
        State state=state(context);
        SharedPreferences data=store(context);
        data.edit().putLong(DEADLINE,0).putLong("remaining",duration(data,state.focus)).apply();
        cancel(context);
    }

    static synchronized void setDuration(Context context, int minutes) {
        State state=state(context);
        long selected=TimerDial.clampMinutes(minutes)*TimerDial.MINUTE_MS;
        store(context).edit().putLong(durationKey(state.focus),selected).putLong(DEADLINE,0).putLong("remaining",selected).apply();
        cancel(context);
    }

    /** How long the present session is when it starts. */
    static synchronized int minutes(Context context) { return (int)(duration(store(context),state(context).focus)/TimerDial.MINUTE_MS); }

    static synchronized int completedToday(Context context) {
        SharedPreferences data = store(context);
        String day = Instant.now().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().toString();
        return data.getInt("sessions-" + day, 0);
    }

    private static PendingIntent alarmIntent(Context context, long end) {
        Intent intent = new Intent(context, PomodoroReceiver.class).putExtra(DEADLINE, end);
        return PendingIntent.getBroadcast(context, 25, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancel(Context context) {
        AlarmManager alarms = (AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        alarms.cancel(alarmIntent(context, 0));
    }

    static synchronized void complete(Context context, long end) {
        SharedPreferences data = store(context);
        if (end == 0 || data.getLong(DEADLINE, 0) != end || end > System.currentTimeMillis()) return;
        boolean wasFocus = data.getBoolean("focus", true);
        long nextDuration=duration(data,!wasFocus);
        SharedPreferences.Editor edit = data.edit().putBoolean("focus", !wasFocus).putLong(DEADLINE, 0).putLong("remaining", nextDuration);
        if (wasFocus) {
            String key = "sessions-" + Instant.ofEpochMilli(end).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
            edit.putInt(key, data.getInt(key, 0) + 1);
        }
        edit.apply();
        cancel(context);
        NotificationManager manager = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean sound=DashboardSettings.store(context).getBoolean(DashboardSettings.CHIME,true);
        if(sound) playChime(context);
        NotificationChannel channel=new NotificationChannel(SILENT_CHANNEL,"Pomodoro completion",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        channel.enableVibration(false);
        manager.createNotificationChannel(channel);
        Intent open = new Intent(context, App.MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent launch = PendingIntent.getActivity(context, 26, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notice = new Notification.Builder(context, SILENT_CHANNEL)
            .setSmallIcon(context.getResources().getIdentifier("ic_mark","drawable",context.getPackageName())).setColor(Md.PRIMARY)
            .setContentTitle(wasFocus ? "Focus complete" : "Break complete")
            .setContentText(wasFocus ? "Take a "+(nextDuration/TimerDial.MINUTE_MS)+"-minute break." : "Ready for another "+(nextDuration/TimerDial.MINUTE_MS)+"-minute session.")
            .setContentIntent(launch).setAutoCancel(true).build();
        manager.notify(25, notice);
    }

    private static void playChime(Context context) {
        AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        if(audio.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL ||
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)==0) return;
        if(chime!=null) { chime.release(); chime=null; }
        int resource=context.getResources().getIdentifier("pomodoro_chime","raw",context.getPackageName());
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        try {
            chime=MediaPlayer.create(context.getApplicationContext(),resource,attributes,AudioManager.AUDIO_SESSION_ID_GENERATE);
            if(chime==null) return;
            chime.setOnCompletionListener(player->{
                synchronized(PomodoroTimer.class) {
                    if(chime==player) { player.release(); chime=null; }
                }
            });
            chime.start();
        } catch(RuntimeException failure) {
            if(chime!=null) { chime.release(); chime=null; }
            android.util.Log.w("ARLU","Could not play completion chime",failure);
        }
    }
}
