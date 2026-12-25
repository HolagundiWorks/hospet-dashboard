package local.dashboard;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

/** ACAL's own logo, drawn to the measurements of its sister apps': four letters and the corner mark. The app icon has the same A and corner. */
final class Brand {
    private static final Logo LOGO=new Logo(478,PathParser.createPathFromPathData("M418 0H478V52.5H465.6V12.5H418Z"),PathParser.createPathFromPathData(
        "M0 127L47.6 38H51L98.8 127H82L49.3 66L16.2 127Z"
        +"M213 40.5H168.25A43.25 43.25 0 0 0 168.25 127H213V113H168.25A29.25 29.25 0 0 1 168.25 54.5H213Z"
        +"M237 127L284.6 38H288L335.8 127H319L286.3 66L253.2 127Z"
        +"M362 40.5H376.5V113H432.5V127H362Z"));

    private Brand() { }

    private static int accent() { return Md.dark?Tokens.PURPLE_40:Tokens.PURPLE_60; }
    /** Puts the logo and a thin divider in front of a screen's title. */
    static void title(TextView title) { LOGO.title(title,accent()); }
    /** The logo by itself, `dp` tall. */
    static Drawable logo(Context context,float dp) { return LOGO.drawable(dp*context.getResources().getDisplayMetrics().density,accent()); }
}
