package local.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class WellnessReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        if(!WellnessReminder.ACTION.equals(intent.getAction())) return;
        boolean due=WellnessReminder.accept(context,intent.getIntExtra("kind",-1),intent.getLongExtra("slot",0),System.currentTimeMillis());
        WellnessReminder.schedule(context);
        if(due) {
            PendingResult pending=goAsync();
            HydrationReminder.playChime(context,pending::finish);
        }
    }
}
