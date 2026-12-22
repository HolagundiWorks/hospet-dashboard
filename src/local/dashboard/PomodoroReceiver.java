package local.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class PomodoroReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        PomodoroTimer.complete(context, intent.getLongExtra("deadline", 0));
    }
}
