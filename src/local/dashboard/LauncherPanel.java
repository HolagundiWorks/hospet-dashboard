package local.dashboard;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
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
    private final int BLACK = Md.SURFACE;
    private final int WHITE = Md.ON_SURFACE;
    private final int BORDER = Md.OUTLINE_VARIANT;
    private final int LAYER = Md.CONTAINER;
    private final Activity activity;
    private final PackageManager packages;
    private final LinearLayout rail;
    private final View sectionDivider;
    private final TitleBar bar;
    private final HealthView health;
    private final Home home;
    private final View[] pages;
    /** One for each screen, in their order. Material's own rail takes no more than seven, and gives them more height than there is. */
    private final MaterialButton[] tabs;
    private final Typeface font;
    private final ColorMatrixColorFilter monochrome;
    private final List<ResolveInfo> apps = new ArrayList<>();
    private LinearLayout appGrid;

    LauncherPanel(Activity activity, View dashboard, HealthView health, Runnable dashboardSettings, Runnable talk) {
        super(activity);
        this.activity = activity;

        packages = activity.getPackageManager();
        this.health=health; home=new Home(activity,dashboard,health);
        pages=new View[]{home,appsScreen()};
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
            if(page!=home) { place.topMargin=dp(Md.MARGIN+Md.BAR); page.setVisibility(View.GONE); }
            screens.addView(page,place);
        }
        // Behind the bar once the page has moved under it.
        View behind=new View(activity); behind.setBackgroundColor(BLACK); behind.setVisibility(View.GONE); screens.addView(behind,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(Md.MARGIN+Md.BAR)));
        home.setOnScrollChangeListener((view,x,y,oldX,oldY)->behind.setVisibility(y>0?View.VISIBLE:View.GONE));
        bar=new TitleBar(activity,this::tick);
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
        sectionParams.setMargins(0, dp(48), 0, dp(28));
        railArea.addView(sectionDivider, sectionParams);
        rail = column();
        rail.setPadding(0, dp(4), 0, dp(4));
        tabs=new MaterialButton[pages.length];
        String[] icons={"carbon_home","carbon_application","carbon_settings__adjust"};
        String[] names={"Home","All apps","Settings"};
        int[] items={0,APPS,SETTINGS};
        for(int i=0;i<items.length;i++) {
            int item=items[i]; MaterialButton button=Md.button(activity,0,Md.ON_SURFACE_VARIANT);
            button.setIcon(activity.getDrawable(getResources().getIdentifier(icons[i],"drawable",activity.getPackageName()))); button.setIconSize(dp(Md.ICON)); button.setIconPadding(0); button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            button.setIconTint(android.content.res.ColorStateList.valueOf(Md.ON_SURFACE_VARIANT)); button.setContentDescription(names[i]);
            // The settings open over the current screen, so they never become the chosen one.
            button.setOnClickListener(v->{ if(item==SETTINGS) dashboardSettings.run(); else if(item==0) showHome(); else show(item); });
            if(item<pages.length) tabs[item]=button;
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,0,1); button.setInsetTop(dp(8)); button.setInsetBottom(dp(8)); rail.addView(button,size);
        }
        mark(0);
        View divider = new View(activity);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.setMargins(dp(8), dp(4), dp(8), 0);
        rail.addView(divider, dividerParams);
        // The ARLU button: press it, then speak.
        LinearLayout talkButton = column();
        talkButton.setGravity(Gravity.CENTER);
        talkButton.setBackground(Md.press(activity,0));
        ImageView microphone = railIcon("ic_mic");
        microphone.setPadding(0, 0, 0, 0); microphone.setColorFilter(Md.PRIMARY);
        talkButton.addView(microphone, new LinearLayout.LayoutParams(dp(Md.ICON), dp(Md.ICON)));
        ImageView name = new ImageView(activity);
        name.setImageDrawable(Brand.logo(activity, 8));
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        under.setMargins(0, dp(1), 0, 0);
        talkButton.addView(name, under);
        talkButton.setContentDescription("Speak to ARLU");
        talkButton.setOnClickListener(view -> talk.run());
        LinearLayout.LayoutParams talkParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        talkParams.setMargins(dp(4), dp(4), dp(4), dp(1));
        rail.addView(talkButton, talkParams);
        FrameLayout.LayoutParams railParams = new FrameLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT, Gravity.LEFT);
        railParams.setMargins(0, dp(4), 0, dp(4));
        railArea.addView(rail, railParams);
        layout.addView(railArea, new LinearLayout.LayoutParams(dp(48+Md.MARGIN), LayoutParams.MATCH_PARENT));
        addView(layout, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyTheme();
        refreshApps();
    }

    private static final String[] NAMES={"HOME","APPS"};

    private void mark(int index) {
        for(int i=0;i<tabs.length;i++) { tabs[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(i==index?Md.SECONDARY_CONTAINER:0)); tabs[i].setIconTint(android.content.res.ColorStateList.valueOf(i==index?Md.ON_SURFACE:Md.ON_SURFACE_VARIANT)); tabs[i].setSelected(i==index); }
    }

    void show(int index) {
        mark(index);
        for(int i=0;i<pages.length;i++) {
            pages[i].setVisibility(i==index?View.VISIBLE:View.GONE);
        }
        bar.name(NAMES[index],index==0);
        if(index==APPS) refreshApps();
        if(index==0) health.updateClock();
        pages[index].invalidate();
    }

    /** Home from its top; from further down, or from the apps. */
    void showHome() { show(0); home.smoothScrollTo(0,0); }
    /** Home, down at water, breathing, sounds and reminders. */
    void showHealth() { show(0); home.post(()->home.smoothScrollTo(0,home.getChildAt(0).getHeight())); }
    void showApps() { show(APPS); }
    void openCalculator() { if(!ArchiCalcApp.open(activity)) Md.toast(this,"ACAL is not installed"); }

    void battery(String level,int color) { bar.battery(level,color); }

    /** Keeps the title bar and what is below it current. */
    void tick() {
        bar.update();
        if(home.getVisibility()==View.VISIBLE) health.updateClock();
    }
    void applyTheme() {
        sectionDivider.setVisibility(View.VISIBLE);
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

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
        image.setPadding(dp(8), dp(8), dp(8), dp(8));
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
            // The suite's own apps keep the colours that tell them apart.
            String owner = app.activityInfo.packageName;
            if (!ArchiCalcApp.PACKAGE.equals(owner) && !CobitApp.PACKAGE.equals(owner) && !ArtoApp.PACKAGE.equals(owner)) image.setColorFilter(monochrome);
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

    /** The list of apps, then what the rail opens over the screens. */
    private static final int APPS = 1, SETTINGS = 2, COLUMNS = 6;

    /** The one screen: the dashboard as tall as there is room, and what looks after health below it. */
    private static final class Home extends ScrollView {
        private final View first;
        Home(Activity activity,View first,View below) {
            super(activity); this.first=first; LinearLayout all=new LinearLayout(activity); all.setOrientation(LinearLayout.VERTICAL);
            all.addView(first,new LinearLayout.LayoutParams(-1,0)); all.addView(below,new LinearLayout.LayoutParams(-1,-2)); addView(all); setOverScrollMode(OVER_SCROLL_NEVER);
        }
        @Override protected void onMeasure(int width,int height) { first.getLayoutParams().height=MeasureSpec.getSize(height); super.onMeasure(width,height); }
    }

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
        for (int i = 0; i < apps.size(); i++) {
            ResolveInfo app = apps.get(i);
            String name = app.loadLabel(packages).toString();
            if (i % COLUMNS == 0) {
                row = new LinearLayout(activity);
                row.setWeightSum(COLUMNS);
                appGrid.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(96)));
            }
            LinearLayout content = column();
            content.setGravity(Gravity.CENTER);
            content.addView(appIcon(app), new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView label = new MaterialTextView(activity);
            label.setText(name); label.setTextColor(WHITE); label.setTextSize(Type.BODY); label.setTypeface(font);
            label.setGravity(Gravity.CENTER); label.setSingleLine(true); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(dp(4), dp(4), dp(4), 0);
            content.addView(label, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            MaterialCardView tile = new MaterialCardView(activity);
            tile.setCardBackgroundColor(Md.CONTAINER); tile.setRadius(dp(Md.CORNER)); tile.setStrokeWidth(0); tile.setCardElevation(0);
            tile.addView(content, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            tile.setContentDescription("Open " + name);
            tile.setOnClickListener(view -> { if(ArchiCalcApp.PACKAGE.equals(app.activityInfo.packageName)) openCalculator(); else launch(app); });
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            size.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(tile, size);
        }
    }

    private void launch(ResolveInfo app) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(new ComponentName(app.activityInfo.packageName, app.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        // ARLU's own apps follow its night dimming.
        if (CobitApp.PACKAGE.equals(app.activityInfo.packageName)) intent.putExtra("brightness", activity.getWindow().getAttributes().screenBrightness);
        try { activity.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            Md.toast(this, "App unavailable");
            refreshApps();
        }
    }
}
