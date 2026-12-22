package local.dashboard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class LauncherPanel extends FrameLayout {
    private static final int BLACK = Color.BLACK;
    private static final int WHITE = 0xfff4f4f4;
    private static final int BORDER = 0xff4d5358;
    private static final int LAYER = 0xff161616;
    private final Activity activity;
    private final PackageManager packages;
    private final LinearLayout rail;
    private final View sectionDivider;
    private final LinearLayout railApps;
    private final View dashboard;
    private final PersonalDashboardView personal;
    private final ImageView pageButton;
    private final View calculator;
    private final ImageView calculatorButton;
    private final Typeface font;
    private final ColorMatrixColorFilter monochrome;
    private final List<ResolveInfo> apps = new ArrayList<>();
    private FrameLayout drawer;
    private LinearLayout drawerApps;

    LauncherPanel(Activity activity, View dashboard, PersonalDashboardView personal, View calculator, Runnable dashboardSettings) {
        super(activity);
        this.activity = activity;
        this.dashboard=dashboard;
        this.personal=personal;
        this.calculator=calculator;
        packages = activity.getPackageManager();
        font = new Typeface.Builder(activity.getAssets(), "IBMPlexSans.ttf")
            .setFontVariationSettings("'wght' 500").build();
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0);
        ColorMatrix contrast = new ColorMatrix(new float[] {
            -3, 0, 0, 0, 510, 0, -3, 0, 0, 510,
            0, 0, -3, 0, 510, 0, 0, 0, 1, 0
        });
        matrix.postConcat(contrast);
        monochrome = new ColorMatrixColorFilter(matrix);

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setBackgroundColor(BLACK);
        FrameLayout screens=new FrameLayout(activity);
        screens.addView(dashboard,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        screens.addView(personal,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        personal.setVisibility(View.GONE);
        screens.addView(calculator,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        calculator.setVisibility(View.GONE);
        layout.addView(screens, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1));

        FrameLayout railArea = new FrameLayout(activity);
        railArea.setBackgroundColor(BLACK);
        sectionDivider = new View(activity);
        sectionDivider.setBackgroundColor(BORDER);
        FrameLayout.LayoutParams sectionParams = new FrameLayout.LayoutParams(dp(1), LayoutParams.MATCH_PARENT, Gravity.LEFT);
        sectionParams.setMargins(0, dp(50), 0, dp(29));
        railArea.addView(sectionDivider, sectionParams);
        rail = column();
        rail.setPadding(0, dp(5), 0, dp(5));
        pageButton=railIcon("carbon_calendar");
        pageButton.setContentDescription("Personal dashboard");
        pageButton.setOnClickListener(view->showPersonal(personal.getVisibility()!=View.VISIBLE));
        rail.addView(pageButton,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(42)));
        calculatorButton=railIcon("carbon_calculator");
        calculatorButton.setContentDescription("Archi Calc");
        calculatorButton.setOnClickListener(view->showCalculator(calculator.getVisibility()!=View.VISIBLE));
        rail.addView(calculatorButton,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(42)));
        ImageView all = railIcon("carbon_application");
        all.setContentDescription("All apps");
        all.setOnClickListener(view -> openDrawer());
        rail.addView(all, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(42)));
        ImageView settings = railIcon("carbon_settings__adjust");
        settings.setContentDescription("Dashboard settings");
        settings.setOnClickListener(view -> dashboardSettings.run());
        rail.addView(settings, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(42)));
        View divider = new View(activity);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.setMargins(dp(10), dp(2), dp(10), dp(2));
        rail.addView(divider, dividerParams);
        ScrollView railScroll = new ScrollView(activity);
        railScroll.setVerticalScrollBarEnabled(false);
        railApps = column();
        railScroll.addView(railApps);
        rail.addView(railScroll, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams railParams = new FrameLayout.LayoutParams(dp(48), LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        railArea.addView(rail, railParams);
        layout.addView(railArea, new LinearLayout.LayoutParams(dp(54), LayoutParams.MATCH_PARENT));
        addView(layout, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyTheme();
        refreshApps();
    }

    boolean isPersonalVisible() { return personal.getVisibility()==View.VISIBLE; }

    void showCalculator(boolean show) {
        showPersonal(false);
        if(!show) return;
        dashboard.setVisibility(View.GONE);
        calculator.setVisibility(View.VISIBLE);
        calculatorButton.setColorFilter(0xff33b1ff);
    }

    void showPersonal(boolean show) {
        calculator.setVisibility(View.GONE);
        calculatorButton.setColorFilter(WHITE);
        dashboard.setVisibility(show?View.GONE:View.VISIBLE);
        personal.setVisibility(show?View.VISIBLE:View.GONE);
        int icon=getResources().getIdentifier(show?"carbon_home":"carbon_calendar","drawable",activity.getPackageName());
        pageButton.setImageDrawable(activity.getDrawable(icon));
        pageButton.setColorFilter(show?0xff33b1ff:WHITE);
        pageButton.setContentDescription(show?"Main dashboard":"Personal dashboard");
        if(show) personal.updateClock(); else dashboard.invalidate();
    }

    void applyTheme() {
        boolean glass=DashboardSettings.store(activity).getBoolean(DashboardSettings.GLASS_THEME,true);
        sectionDivider.setVisibility(glass?View.GONE:View.VISIBLE);
        if(glass) {
            GradientDrawable card=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff262626,0xff161616});
            card.setCornerRadius(dp(4));
            rail.setBackground(card);
        } else rail.setBackground(null);
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable roundedPanel(float radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(LAYER);
        background.setStroke(dp(1), BORDER);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private ImageView railIcon(String name) {
        ImageView image = new ImageView(activity);
        int resource = getResources().getIdentifier(name, "drawable", activity.getPackageName());
        image.setImageDrawable(activity.getDrawable(resource));
        image.setColorFilter(WHITE);
        image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        image.setPadding(dp(10), dp(10), dp(10), dp(10));
        return image;
    }

    private ImageView appIcon(ResolveInfo app) {
        ImageView image = new ImageView(activity);
        String resourceName = null;
        if ("com.android.settings".equals(app.activityInfo.packageName)) resourceName = "carbon_settings";
        if ("rkr.simplekeyboard.inputmethod".equals(app.activityInfo.packageName)) resourceName = "carbon_keyboard";
        int resource = resourceName == null ? 0 : getResources().getIdentifier(resourceName, "drawable", activity.getPackageName());
        if (resource != 0) {
            image.setImageDrawable(activity.getDrawable(resource));
            image.setColorFilter(WHITE);
        } else {
            Drawable icon = app.loadIcon(packages);
            image.setImageDrawable(icon);
            image.setColorFilter(monochrome);
        }
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return image;
    }

    void refreshApps() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        apps.clear();
        for (ResolveInfo app : packages.queryIntentActivities(query, 0)) {
            if (!activity.getPackageName().equals(app.activityInfo.packageName)) apps.add(app);
        }
        apps.sort(Comparator.comparing(app -> app.loadLabel(packages).toString(), String.CASE_INSENSITIVE_ORDER));
        railApps.removeAllViews();
        for (ResolveInfo app : apps) {
            ImageView icon = appIcon(app);
            icon.setPadding(dp(10), dp(10), dp(10), dp(10));
            icon.setContentDescription("Open " + app.loadLabel(packages));
            icon.setOnClickListener(view -> launch(app));
            railApps.addView(icon, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(42)));
        }
        if (drawerApps != null) populateDrawer();
    }

    void openDrawer() {
        if (drawer != null) return;
        refreshApps();
        drawer = new FrameLayout(activity);
        drawer.setBackgroundColor(0x66000000);
        drawer.setOnClickListener(view -> closeDrawer());
        LinearLayout panel = column();
        panel.setBackground(roundedPanel(12));
        panel.setClipToOutline(true);
        panel.setClickable(true);
        panel.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(activity);
        title.setText("Apps"); title.setTypeface(font); title.setTextSize(17); title.setTextColor(WHITE);
        title.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(title, new LinearLayout.LayoutParams(0, dp(40), 1));
        TextView close = new TextView(activity);
        close.setText("×"); close.setTextSize(22); close.setTextColor(WHITE); close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close apps"); close.setOnClickListener(view -> closeDrawer());
        heading.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        panel.addView(heading);
        View divider = new View(activity); divider.setBackgroundColor(BORDER);
        panel.addView(divider, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1)));
        ScrollView scroll = new ScrollView(activity);
        drawerApps = column();
        scroll.addView(drawerApps);
        panel.addView(scroll, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        populateDrawer();
        int panelHeight = Math.min(getHeight()-dp(20), dp(57 + Math.max(1, apps.size())*46));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(dp(210), panelHeight, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        panelParams.setMargins(0, 0, dp(5), 0);
        drawer.addView(panel, panelParams);
        rail.setVisibility(View.INVISIBLE);
        addView(drawer, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void populateDrawer() {
        drawerApps.removeAllViews();
        for (ResolveInfo app : apps) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = appIcon(app);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(24), dp(24));
            iconParams.setMargins(dp(3), 0, dp(12), 0);
            row.addView(icon, iconParams);
            TextView label = new TextView(activity);
            label.setText(app.loadLabel(packages)); label.setTextColor(WHITE); label.setTextSize(15); label.setTypeface(font);
            row.addView(label, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            row.setContentDescription("Open " + app.loadLabel(packages));
            row.setOnClickListener(view -> launch(app));
            drawerApps.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    boolean closeDrawer() {
        if (drawer == null) return false;
        removeView(drawer);
        rail.setVisibility(View.VISIBLE);
        drawer = null;
        drawerApps = null;
        return true;
    }

    private void launch(ResolveInfo app) {
        closeDrawer();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(new ComponentName(app.activityInfo.packageName, app.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try { activity.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "App unavailable", Toast.LENGTH_SHORT).show();
            refreshApps();
        }
    }
}
