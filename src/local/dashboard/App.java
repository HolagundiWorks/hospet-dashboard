package local.dashboard;

import android.app.Activity;

/** What differs between the apps built from this source. ARTO has an App of its own in apps/arto, which is used instead. */
final class App {
    static final String NAME="ARLU", MOTTO="The Architect's Launcher", MAKER="HolagundiWorks", HOME="https://github.com/HolagundiWorks/hospet-dashboard";
    /** Fills the screen, with the phone's own bars hidden. */
    static final boolean FULLSCREEN=true;
    /** Has the Health screen, and with it water, breathing and music. */
    static final boolean HEALTH=true;
    /** The first of ten ports the page for the PC may take. */
    static final int PORT=8090;
    /** What stands in the page for ARLU's logo; nothing keeps it. */
    static final String LOGO="";
    static final String EXAMPLES="Open Plan  ·  Add task call the plumber  ·  New note  ·  Start focus  ·  Play jazz";
    static final Class<? extends Activity> MAIN=DashboardActivity.class;
    /** The home screen while it is there, whose data the PC shows too. */
    static Host host;

    private App() { }
}
