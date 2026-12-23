package local.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class HydrationReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        boolean due=HydrationReminder.ACTION.equals(intent.getAction()) &&
            HydrationReminder.acceptAlarm(context,HydrationReminder.slot(intent),System.currentTimeMillis());
        HydrationReminder.schedule(context);
        if(!HydrationReminder.ACTION.equals(intent.getAction())) { WellnessReminder.schedule(context); PomodoroTimer.restore(context); }
        if(due) {
            PendingResult pending=goAsync();
            HydrationReminder.playChime(context,pending::finish);
        }
    }
}
