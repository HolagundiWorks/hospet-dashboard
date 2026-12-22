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
import java.time.Instant;
import java.time.ZoneId;

final class PomodoroTimer {
    static final long FOCUS = 25 * 60_000L;
    static final long BREAK = 5 * 60_000L;
    private static final String CHANNEL = "pomodoro";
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

    static synchronized State state(Context context) {
        SharedPreferences data = store(context);
        long end = data.getLong(DEADLINE, 0);
        if (end > 0 && end <= System.currentTimeMillis()) complete(context, end);
        boolean focus = data.getBoolean("focus", true);
        end = data.getLong(DEADLINE, 0);
        long remaining = end > 0 ? end-System.currentTimeMillis() : data.getLong("remaining", focus ? FOCUS : BREAK);
        return new State(focus, end > 0, Math.max(0, remaining));
    }

    static synchronized void toggle(Context context) {
        State state = state(context);
        SharedPreferences.Editor edit = store(context).edit();
        if (state.running) {
            edit.putLong(DEADLINE, 0).putLong("remaining", state.remaining).apply();
            cancel(context);
        } else {
            long end = System.currentTimeMillis()+state.remaining;
            edit.putLong(DEADLINE, end).apply();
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
    }

    static synchronized void reset(Context context) {
        store(context).edit().putBoolean("focus", true).putLong(DEADLINE, 0).putLong("remaining", FOCUS).apply();
        cancel(context);
    }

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
        SharedPreferences.Editor edit = data.edit().putBoolean("focus", !wasFocus).putLong(DEADLINE, 0).putLong("remaining", wasFocus ? BREAK : FOCUS);
        if (wasFocus) {
            String key = "sessions-" + Instant.ofEpochMilli(end).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
            edit.putInt(key, data.getInt(key, 0) + 1);
        }
        edit.apply();
        cancel(context);
        NotificationManager manager = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Pomodoro timer", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(context, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent launch = PendingIntent.getActivity(context, 26, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notice = new Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(wasFocus ? "Focus complete" : "Break complete")
            .setContentText(wasFocus ? "Take a 5-minute break." : "Ready for another 25-minute session.")
            .setContentIntent(launch).setAutoCancel(true).build();
        manager.notify(25, notice);
    }
}
