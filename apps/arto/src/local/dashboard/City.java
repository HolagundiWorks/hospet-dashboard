package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The place the weather, the sun's path and the Panchanga are for. Any in India: some are on the phone, the rest are searched for. */
final class City {
    private static final City HOSPET=new City("Hospet","Karnataka",15.26954,76.38710);
    final String name,state; final double latitude,longitude;

    private City(String name,String state,double latitude,double longitude) { this.name=name; this.state=state; this.latitude=latitude; this.longitude=longitude; }

    static City chosen(Context context) {
        SharedPreferences data=DashboardSettings.store(context);
        try { return new City(data.getString("city",HOSPET.name),data.getString("city-state",HOSPET.state),Double.parseDouble(data.getString("city-lat",""+HOSPET.latitude)),Double.parseDouble(data.getString("city-lon",""+HOSPET.longitude))); }
        catch(NumberFormatException damaged) { return HOSPET; }
    }
    void choose(Context context) {
        DashboardSettings.store(context).edit().putString("city",name).putString("city-state",state).putString("city-lat",""+latitude).putString("city-lon",""+longitude).apply(); use();
    }
    void use() { Place.set(name,latitude,longitude); }

    private static List<City> known(Context context) {
        List<City> all=new ArrayList<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(context.getAssets().open("cities.txt"),StandardCharsets.UTF_8))) {
            for(String line;(line=in.readLine())!=null;) if(!line.startsWith("#")) { String[] four=line.split("\\|"); all.add(new City(four[0],four[1],Double.parseDouble(four[2]),Double.parseDouble(four[3]))); }
        } catch(IOException missing) { all.add(HOSPET); }
        return all;
    }

    /** Open-Meteo's search of the GeoNames list. Only the typed words are sent. */
    private static List<City> search(String words) throws Exception {
        JSONArray found=new JSONObject(Outside.fetch("https://geocoding-api.open-meteo.com/v1/search?count=20&language=en&format=json&countryCode=IN&name="+URLEncoder.encode(words,"UTF-8"))).optJSONArray("results");
        List<City> all=new ArrayList<>();
        for(int i=0;found!=null && i<found.length();i++) {
            JSONObject one=found.getJSONObject(i); String area=one.optString("admin2"),state=one.optString("admin1");
            all.add(new City(one.getString("name"),area.isEmpty() || area.equals(one.getString("name"))?state:area+", "+state,one.getDouble("latitude"),one.getDouble("longitude")));
        }
        return all;
    }

    private static String plain(String text) { return Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ENGLISH).trim(); }

    /** A page with the cities on the phone, filtered by what is typed, and the search for any other. `then` runs after a choice. */
    static void pick(Activity activity,Runnable then) {
        float dp=activity.getResources().getDisplayMetrics().density; List<City> known=known(activity); Dialog[] page={null};
        LinearLayout body=new LinearLayout(activity),list=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL); list.setOrientation(LinearLayout.VERTICAL);
        EditText field=TextKeyboard.field(activity,"","City or town in India"); body.addView(field,new LinearLayout.LayoutParams(-1,Math.round(52*dp)));
        TextView note=Popup.text(activity,"",Type.CAPTION,Md.ON_SURFACE_VARIANT); note.setPadding(Math.round(4*dp),Math.round(6*dp),0,Math.round(6*dp)); body.addView(note);
        ScrollView scroll=new ScrollView(activity); scroll.setVerticalScrollBarEnabled(false); scroll.addView(list); body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        int[] asked={0};
        java.util.function.BiConsumer<List<City>,String> show=(cities,words)->{
            list.removeAllViews(); note.setText(words); scroll.scrollTo(0,0);
            for(City city:cities) {
                LinearLayout row=new LinearLayout(activity); row.setOrientation(LinearLayout.VERTICAL); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(Math.round(4*dp),Math.round(8*dp),Math.round(4*dp),Math.round(8*dp)); row.setMinimumHeight(Math.round(52*dp));
                row.addView(Popup.text(activity,city.name,Type.TITLE,Md.ON_SURFACE)); row.addView(Popup.text(activity,city.state,Type.CAPTION,Md.ON_SURFACE_VARIANT)); row.setClickable(true);
                row.setOnClickListener(v->{ asked[0]++; city.choose(activity); page[0].dismiss(); then.run(); });
                list.addView(row,new LinearLayout.LayoutParams(-1,-2)); View line=new View(activity); line.setBackgroundColor(Md.OUTLINE_VARIANT); list.addView(line,new LinearLayout.LayoutParams(-1,Math.round(dp)));
            }
        };
        Runnable filter=()->{
            asked[0]++; String typed=plain(field.getText().toString()); List<City> fit=new ArrayList<>(); for(City city:known) if(plain(city.name).startsWith(typed) || typed.length()>2 && plain(city.name+" "+city.state).contains(typed)) fit.add(city);
            show.accept(fit,typed.isEmpty()?"Type a name, or choose from the list":fit.isEmpty()?"Not in the list. Tap Search to look it up":"Another place? Tap Search to look it up");
        };
        Runnable online=()->{
            String typed=field.getText().toString().trim(); if(typed.length()<2) { note.setText("Type at least two letters"); return; }
            int mine=++asked[0]; note.setText("Searching…");
            new Thread(()->{
                List<City> found; String words;
                try { found=search(typed); words=found.isEmpty()?"No such place found in India":"From GeoNames, by Open-Meteo"; } catch(Exception offline) { found=new ArrayList<>(); words="The search could not be reached. Check the internet connection"; }
                List<City> all=found; String says=words;
                field.post(()->{ if(mine==asked[0]) show.accept(all,says); });
            },"arto-city").start();
        };
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence text,int start,int before,int count) { }
            @Override public void afterTextChanged(Editable text) { filter.run(); }
        });
        TextKeyboard keyboard=new TextKeyboard(activity,()->field,"Search",online); body.addView(keyboard,new LinearLayout.LayoutParams(-1,Math.round(TextKeyboard.HEIGHT*dp)));
        filter.run(); page[0]=Popup.page(activity,"City",body,Popup.close("Back")); field.requestFocus(); keyboard.follow();
    }
}
