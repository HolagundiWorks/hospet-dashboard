package local.dashboard;

import android.app.Activity;

/** What differs between the apps built from this source. ACAL has an App of its own, which is used instead. */
final class App {
    static final String NAME="ARLU", MOTTO="The Architect's Launcher", HOME="https://github.com/HolagundiWorks/hospet-dashboard";
    /** Fills the screen, with the phone's own bars hidden. */
    static final boolean FULLSCREEN=true;
    static final String EXAMPLES="Open Health  ·  Start focus  ·  Add water  ·  Calm down  ·  Play jazz";
    static final Class<? extends Activity> MAIN=DashboardActivity.class;

    private App() { }
}
