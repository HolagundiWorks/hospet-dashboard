package local.dashboard;

import android.app.Activity;

/** ARTO's own answers to what differs between the apps: an ordinary upright app, without the Health screen. */
final class App {
    static final String NAME="ARTO", MOTTO="Architectural Tools", MAKER="HolagundiWorks", HOME="https://github.com/HolagundiWorks/hospet-dashboard";
    static final boolean FULLSCREEN=false, HEALTH=false;
    static final int PORT=8070;
    static final String LOGO="<svg class=\"logo\" viewBox=\"0 0 501.6 127\" role=\"img\" aria-label=\"ARTO\"><path fill=\"#f4f4f4\" fill-rule=\"evenodd\" d=\""+Brand.LETTERS+"\"/><path fill=\"#3ddbd9\" d=\""+Brand.CORNER+"\"/></svg>";
    static final String EXAMPLES="Open Plan  ·  Add task call the plumber  ·  New note  ·  Measure  ·  Start focus";
    static final Class<? extends Activity> MAIN=ArtoActivity.class;
    static Host host;

    private App() { }
}
