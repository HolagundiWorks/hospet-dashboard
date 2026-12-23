package local.dashboard;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.navigationrail.NavigationRailView;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.textview.MaterialTextView;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class LauncherPanel extends FrameLayout {
    private static final int BLACK = Md.SURFACE;
    private static final int WHITE = Md.ON_SURFACE;
    private static final int BORDER = Md.OUTLINE_VARIANT;
    private static final int LAYER = Md.CONTAINER;
    private final Activity activity;
    private final PackageManager packages;
    private final LinearLayout rail;
    private final View sectionDivider;
    private final TitleBar bar;
    private final View dashboard;
    private final View[] pages;
    private final NavigationRailView navigation;
    private final Typeface font;
    private final ColorMatrixColorFilter monochrome;
    private final List<ResolveInfo> apps = new ArrayList<>();
    private LinearLayout appGrid;

    LauncherPanel(Activity activity, View dashboard, PersonalDashboardView plan, PersonalDashboardView health, View calculator, NotesView notes, Runnable dashboardSettings, Runnable talk) {
        super(activity);
        this.activity = activity;
        this.dashboard=dashboard;
        packages = activity.getPackageManager();
        pages=new View[]{dashboard,plan,health,calculator,notes,appsScreen(),new FsiView(activity)};
        font = Md.font(500);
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
        // Home draws its own background under the bar; every other screen starts below it.
        for(View page:pages) {
            FrameLayout.LayoutParams place=new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT);
            if(page!=dashboard) { place.topMargin=dp(Md.MARGIN+Md.BAR); page.setVisibility(View.GONE); }
            screens.addView(page,place);
        }
        bar=new TitleBar(activity,()->show(1),this::tick);
        bar.name(NAMES[0],true);
        FrameLayout.LayoutParams top=new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(Md.BAR));
        top.setMargins(dp(Md.MARGIN),dp(Md.MARGIN),dp(Md.GAP),0);
        screens.addView(bar,top);
        layout.addView(screens, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1));

        FrameLayout railArea = new FrameLayout(activity);
        railArea.setBackgroundColor(BLACK);
        sectionDivider = new View(activity);
        sectionDivider.setBackgroundColor(BORDER);
        FrameLayout.LayoutParams sectionParams = new FrameLayout.LayoutParams(dp(1), LayoutParams.MATCH_PARENT, Gravity.LEFT);
        sectionParams.setMargins(0, dp(50), 0, dp(29));
        railArea.addView(sectionDivider, sectionParams);
        rail = column();
        rail.setPadding(0, dp(3), 0, dp(3));
        String[] icons={"carbon_home","plan_checklist","carbon_health","carbon_calculator","ic_note","carbon_application","carbon_settings__adjust"};
        String[] names={"Home","Plan","Health","Archi Calc","Notes","All apps","Dashboard settings"};
        navigation=new NavigationRailView(activity);
        navigation.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_UNLABELED);
        navigation.setItemMinimumHeight(dp(46));
        navigation.setBackgroundColor(0);
        // The indicator is a square with the app's corner, not the library's pill.
        navigation.setItemActiveIndicatorShapeAppearance(ShapeAppearanceModel.builder().setAllCornerSizes(dp(Md.CORNER)).build());
        navigation.setItemActiveIndicatorWidth(dp(44)); navigation.setItemActiveIndicatorHeight(dp(38));
        for(int i=0;i<names.length;i++) navigation.getMenu().add(0,i,i,names[i])
            .setIcon(getResources().getIdentifier(icons[i],"drawable",activity.getPackageName()));
        navigation.setOnItemSelectedListener(item->{
            // Settings opens over the current screen, so it never becomes the chosen one.
            if(item.getItemId()==SETTINGS) { dashboardSettings.run(); return false; }
            show(item.getItemId(),false); return true;
        });
        rail.addView(navigation,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(46*names.length+12)));
        View divider = new View(activity);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.setMargins(dp(10), dp(6), dp(10), 0);
        rail.addView(divider, dividerParams);
        // The ARLU button: press it, then speak.
        LinearLayout talkButton = column();
        talkButton.setGravity(Gravity.CENTER);
        talkButton.setBackground(Md.shape(activity, Md.CONTAINER_HIGHEST));
        ImageView microphone = railIcon("ic_mic");
        microphone.setPadding(0, 0, 0, 0); microphone.setColorFilter(Md.PRIMARY);
        talkButton.addView(microphone, new LinearLayout.LayoutParams(dp(18), dp(18)));
        ImageView name = new ImageView(activity);
        name.setImageDrawable(Brand.logo(activity, 8));
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        under.setMargins(0, dp(1), 0, 0);
        talkButton.addView(name, under);
        talkButton.setContentDescription("Speak to ARLU");
        talkButton.setOnClickListener(view -> talk.run());
        LinearLayout.LayoutParams talkParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        talkParams.setMargins(dp(4), dp(5), dp(4), dp(1));
        rail.addView(talkButton, talkParams);
        FrameLayout.LayoutParams railParams = new FrameLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT, Gravity.LEFT);
        railParams.setMargins(0, dp(Md.MARGIN), 0, dp(Md.MARGIN));
        railArea.addView(rail, railParams);
        layout.addView(railArea, new LinearLayout.LayoutParams(dp(48+Md.MARGIN), LayoutParams.MATCH_PARENT));
        addView(layout, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyTheme();
        refreshApps();
    }

    private static final String[] NAMES={"HOME","PLAN","HEALTH","ARCHI CALC","NOTES","APPS","SITE FSI"};

    void show(int index) {
        // A tool without a place of its own on the rail belongs to Apps.
        if(index<SETTINGS) { navigation.setSelectedItemId(index); return; }
        navigation.getMenu().getItem(APPS).setChecked(true); show(index,false);
    }

    private void show(int index,boolean unused) {
        for(int i=0;i<pages.length;i++) {
            pages[i].setVisibility(i==index?View.VISIBLE:View.GONE);
        }
        bar.name(NAMES[index],index<2);
        if(index==APPS) refreshApps();
        if(pages[index] instanceof PersonalDashboardView) ((PersonalDashboardView)pages[index]).updateClock();
        else pages[index].invalidate();
    }

    /** The back button on Site FSI puts its keypad away first. */
    boolean back() { return pages[FSI].getVisibility()==View.VISIBLE && ((FsiView)pages[FSI]).back(); }
    void showHome() { show(0); }
    void showApps() { show(APPS); }
    void showFsi() { show(FSI); }

    void battery(String level,int color) { bar.battery(level,color); }

    /** Keeps the title bar and the visible Plan or Health screen current. */
    void tick() {
        bar.update();
        for(View page:pages) if(page instanceof PersonalDashboardView && page.getVisibility()==View.VISIBLE) ((PersonalDashboardView)page).updateClock();
    }
    void applyTheme() {
        sectionDivider.setVisibility(View.GONE);
        rail.setBackground(Md.shape(activity,Md.CONTAINER));
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable roundedPanel() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(LAYER);
        background.setStroke(dp(1), BORDER);
        background.setCornerRadius(dp(Md.CORNER));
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

    private ImageView toolIcon(String name) {
        ImageView image = railIcon(name); image.setPadding(0, 0, 0, 0); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return image;
    }

    private ImageView appIcon(ResolveInfo app) {
        ImageView image = new ImageView(activity);
        String resourceName = null;
        if ("com.android.settings".equals(app.activityInfo.packageName)) resourceName = "carbon_settings";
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
            String owner = app.activityInfo.packageName;
            // The launcher has its own keyboard, so the one it replaced is not offered.
            if (!activity.getPackageName().equals(owner) && !"rkr.simplekeyboard.inputmethod".equals(owner)) apps.add(app);
        }
        apps.sort(Comparator.comparing(app -> app.loadLabel(packages).toString(), String.CASE_INSENSITIVE_ORDER));
        populateApps();
    }

    private static final int APPS = 5, SETTINGS = 6, FSI = 6, COLUMNS = 6;

    private View appsScreen() {
        LinearLayout screen = column();
        screen.setBackgroundColor(BLACK);
        screen.setPadding(dp(Md.MARGIN), dp(4), dp(Md.GAP), dp(Md.MARGIN));
        ScrollView scroll = new ScrollView(activity);
        appGrid = column();
        // Tiles carry half the gap on each side.
        appGrid.setPadding(0, dp(4), 0, 0);
        scroll.addView(appGrid);
        LinearLayout.LayoutParams grid = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        grid.setMargins(-dp(4), 0, -dp(4), 0);
        screen.addView(scroll, grid);
        return screen;
    }

    private void populateApps() {
        appGrid.removeAllViews();
        LinearLayout row = null;
        // ARLU's own tools come first.
        for (int i = 0; i < apps.size() + 1; i++) {
            ResolveInfo app = i == 0 ? null : apps.get(i - 1);
            String name = app == null ? "Site FSI" : app.loadLabel(packages).toString();
            if (i % COLUMNS == 0) {
                row = new LinearLayout(activity);
                row.setWeightSum(COLUMNS);
                appGrid.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(96)));
            }
            LinearLayout content = column();
            content.setGravity(Gravity.CENTER);
            content.addView(app == null ? toolIcon("ic_plot") : appIcon(app), new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView label = new MaterialTextView(activity);
            label.setText(name); label.setTextColor(WHITE); label.setTextSize(Type.BODY); label.setTypeface(font);
            label.setGravity(Gravity.CENTER); label.setSingleLine(true); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(dp(4), dp(6), dp(4), 0);
            content.addView(label, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            MaterialCardView tile = new MaterialCardView(activity);
            tile.setCardBackgroundColor(Md.CONTAINER); tile.setRadius(dp(Md.CORNER)); tile.setStrokeWidth(0); tile.setCardElevation(0);
            tile.addView(content, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            tile.setContentDescription("Open " + name);
            tile.setOnClickListener(view -> { if(app == null) showFsi(); else launch(app); });
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            size.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(tile, size);
        }
    }

    private void launch(ResolveInfo app) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(new ComponentName(app.activityInfo.packageName, app.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try { activity.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            Md.toast(this, "App unavailable");
            refreshApps();
        }
    }
}
