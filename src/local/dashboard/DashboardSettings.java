package local.dashboard;

import android.content.Context;
import android.content.SharedPreferences;

final class DashboardSettings {
    static final String NIGHT_DIM="night-dim", NIGHT_BRIGHTNESS="night-brightness";
    static final String CHIME="completion-chime", SKY="constellations", AIRCRAFT="aircraft";
    static final String GLASS_THEME="night-sky-glass";
    static final String HYDRATION="hydration-reminders";
    static final String HYDRATION_GOAL="hydration-goal";
    static final int DEFAULT_HYDRATION_GOAL=8;
    static final int DEFAULT_BRIGHTNESS=20;

    static SharedPreferences store(Context context) {
        return context.getSharedPreferences("dashboard-settings",Context.MODE_PRIVATE);
    }

    static int nightBrightness(SharedPreferences data) {
        return Math.max(10,Math.min(60,data.getInt(NIGHT_BRIGHTNESS,DEFAULT_BRIGHTNESS)));
    }

    static int hydrationGoal(SharedPreferences data) {
        return Math.max(1,Math.min(20,data.getInt(HYDRATION_GOAL,DEFAULT_HYDRATION_GOAL)));
    }
}
