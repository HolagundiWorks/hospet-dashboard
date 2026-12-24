package local.dashboard;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.function.IntConsumer;

/** Everything that can be set in ARTO, on one page. */
final class SettingsPage {
    private static final String IMD="https://packolkata.imd.gov.in/";
    private final ArtoActivity activity; private final SharedPreferences data; private Dialog page; private LinearLayout body; private ScrollView scroll;

    private SettingsPage(ArtoActivity activity) { this.activity=activity; data=DashboardSettings.store(activity); }

    static void show(ArtoActivity activity) {
        SettingsPage made=new SettingsPage(activity); made.scroll=new ScrollView(activity); made.scroll.setVerticalScrollBarEnabled(false); made.body=column(activity); made.scroll.addView(made.body); made.fill();
        made.page=Popup.page(activity,"Settings",made.scroll,Popup.close("Back"));
    }

    private void fill() {
        body.removeAllViews();
        LinearLayout card=card("City","The weather, air, sun path and Panchanga are for this place.");
        MaterialButton change=button("Change",()->City.pick(activity,()->{ activity.moved(); fill(); })); City city=City.chosen(activity); line(card,city.name,city.state,change);

        card=card("Panchanga",""); toggle(card,"Show the Panchanga","Tithi, nakshatra, yoga, karana and Rahu Kala",Almanac.ON,true);
        if(Almanac.on(activity)) {
            choice(card,"Source",new String[]{"Calculated","Matha, Karnataka"},Almanac.matha(activity)?1:0,at->put(Almanac.MATHA,at==1));
            note(card,Almanac.matha(activity)?"As published by Sri Raghavendra Swamy Matha on srsmatha.org, with its festivals. It is one page for everywhere, not for your city.":"Worked out on this phone for your city, anywhere in India, from the positions of the sun and the moon, with the Lahiri zodiac of the national calendar. Checked against NASA/JPL.");
            if(!Almanac.matha(activity)) { choice(card,"Months end at",new String[]{"New moon","Full moon"},Almanac.fullMoon(activity)?1:0,at->put(Almanac.FULL_MOON,at==1)); note(card,Almanac.fullMoon(activity)?"Purnimanta, as in most of the north, with the Vikram Samvat year.":"Amanta, as in Karnataka, Maharashtra, Gujarat, Andhra Pradesh and Telangana, with the Shaka year."); }
        }
        line(card,"Panchangas for other regions","The official ones, in 14 languages",button("Open",this::regions));

        card=card("Daily focus",""); toggle(card,"Chime when a timer ends","",DashboardSettings.CHIME,true);

        card=card("ARTO",""); line(card,"Backup","Daily on this phone, and in Google Drive",button("Open",activity::showBackup)); line(card,"Use on a PC","In its browser, over your Wi-Fi",button("Open",()->PcLink.show(activity))); line(card,"About","Version, developer and sources",button("Open",activity::showAbout));
    }
    private void put(String key,boolean on) { data.edit().putBoolean(key,on).apply(); activity.moved(); int at=scroll.getScrollY(); fill(); scroll.post(()->scroll.scrollTo(0,at)); }

    /** The national almanac of the Positional Astronomy Centre, India Meteorological Department. */
    private void regions() {
        LinearLayout list=column(activity); TextView about=Popup.text(activity,"The Rashtriya Panchang is the official almanac of India. The Positional Astronomy Centre of the India Meteorological Department works it out and publishes it each year. These open in your browser.",Type.BODY,Md.ON_SURFACE_VARIANT); list.addView(about);
        String[][] all={{"Tamil, Telugu, Kannada, Malayalam","South India",IMD+"rashtriya-panchang-others.php"},{"Bengali, Odia, Assamese","East India",IMD+"rashtriya-panchang-others.php"},{"Marathi, Gujarati","West India",IMD+"rashtriya-panchang-others.php"},{"Punjabi, Urdu, Sanskrit","North India",IMD+"rashtriya-panchang-others.php"},{"Hindi","",IMD+"rashtriya-panchang-hindi.php"},{"English","",IMD+"rashtriya-panchang-english.php"},{"About the Rashtriya Panchang","Positional Astronomy Centre",IMD+"rp.php"},{"Sri Raghavendra Swamy Matha","Karnataka","https://srsmatha.org/panchanga.php"}};
        for(String[] one:all) line(list,one[0],one[1],button("Open",()->{ try { activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(one[2]))); } catch(ActivityNotFoundException none) { Md.toast(list,"This phone has no browser"); } }));
        ScrollView whole=new ScrollView(activity); whole.addView(list); Popup.page(activity,"Panchangas of India",whole,Popup.close("Back"));
    }

    private static LinearLayout column(ArtoActivity activity) { LinearLayout view=new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private LinearLayout card(String name,String about) {
        LinearLayout card=column(activity); card.setBackground(Md.shape(activity,Md.CONTAINER)); card.setPadding(dp(Md.PAD),dp(Md.PAD),dp(Md.PAD),dp(8)); LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2); size.setMargins(0,body.getChildCount()==0?0:dp(Md.GAP),0,0); body.addView(card,size);
        TextView title=Popup.text(activity,name,Type.TITLE,Md.ON_SURFACE); title.setTypeface(Md.font(600)); card.addView(title); if(!about.isEmpty()) note(card,about); return card;
    }
    private void note(LinearLayout card,String words) { TextView text=Popup.text(activity,words,Type.CAPTION,Md.ON_SURFACE_VARIANT); text.setPadding(0,dp(4),0,dp(6)); card.addView(text); }
    private void line(LinearLayout card,String name,String about,View control) {
        LinearLayout line=new LinearLayout(activity),words=column(activity); line.setGravity(Gravity.CENTER_VERTICAL); line.setMinimumHeight(dp(52)); words.addView(Popup.text(activity,name,Type.BODY,Md.ON_SURFACE)); if(!about.isEmpty()) words.addView(Popup.text(activity,about,Type.CAPTION,Md.ON_SURFACE_VARIANT));
        LinearLayout.LayoutParams room=new LinearLayout.LayoutParams(0,-2,1); room.setMargins(0,0,dp(12),0); line.addView(words,room); line.addView(control,new LinearLayout.LayoutParams(-2,dp(40))); card.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    private void toggle(LinearLayout card,String name,String about,String key,boolean usual) { MaterialSwitch control=new MaterialSwitch(activity); Md.style(control); control.setChecked(data.getBoolean(key,usual)); control.setContentDescription(name); control.setOnCheckedChangeListener((button,on)->put(key,on)); line(card,name,about,control); }
    private MaterialButton button(String name,Runnable click) { MaterialButton button=Popup.button(activity,name,Popup.PLAIN,click); button.setTextColor(Md.PRIMARY); return button; }
    private void choice(LinearLayout card,String name,String[] names,int chosen,IntConsumer choose) {
        TextView title=Popup.text(activity,name,Type.BODY,Md.ON_SURFACE); title.setPadding(0,dp(8),0,dp(6)); card.addView(title);
        MaterialButtonToggleGroup group=new MaterialButtonToggleGroup(activity); group.setSingleSelection(true); group.setSelectionRequired(true); int[] ids=new int[names.length];
        for(int i=0;i<names.length;i++) {
            MaterialButton button=new MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle); button.setId(ids[i]=View.generateViewId()); button.setText(names[i]); button.setTextSize(Type.BODY); button.setTypeface(Md.font(500)); button.setLetterSpacing(0); button.setMinWidth(0); button.setMinimumWidth(0); button.setInsetTop(0); button.setInsetBottom(0); button.setPadding(dp(6),0,dp(6),0); button.setCornerRadius(dp(Md.CORNER));
            group.addView(button,new LinearLayout.LayoutParams(0,dp(40),1));
        }
        group.check(ids[chosen]); group.addOnButtonCheckedListener((which,id,on)->{ if(on) for(int i=0;i<ids.length;i++) if(ids[i]==id && i!=chosen) { int at=i; group.post(()->choose.accept(at)); } }); card.addView(group,new LinearLayout.LayoutParams(-1,-2));
    }
    private int dp(float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
