package local.dashboard;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The one title bar, above every screen: logo and screen name, the day in a line or a reminder, then date, time and battery. */
final class TitleBar extends LinearLayout {
    private static final DateTimeFormatter EVENT=DateTimeFormatter.ofPattern("EEE, dd MMM · h:mm a",Locale.ENGLISH);
    private final PersonalData data;
    private final TextView title,briefing,prompt,clock,battery;
    private boolean summary;

    /**
     * @param plan     opens Plan, when the day's line is tapped
     * @param changed  runs after a reminder was answered
     */
    TitleBar(Context context,Runnable plan,Runnable changed) {
        super(context);
        data=new PersonalData(context);
        setGravity(Gravity.CENTER_VERTICAL); setPadding(dp(Md.PAD),0,dp(Md.PAD),0);
        setBackground(Md.shape(context,Md.CONTAINER));
        title=label(Type.HEADER,Md.ON_SURFACE,600); Brand.title(title);
        addView(title,new LayoutParams(-2,-1));
        FrameLayout middle=new FrameLayout(context);
        briefing=label(Type.BODY,Md.ON_SURFACE_VARIANT,400);
        briefing.setEllipsize(TextUtils.TruncateAt.END);
        briefing.setOnClickListener(v->plan.run());
        middle.addView(briefing,new FrameLayout.LayoutParams(-1,-1));
        prompt=label(Type.HEADER,Md.PRIMARY,600); prompt.setGravity(Gravity.CENTER);
        prompt.setOnClickListener(v->{
            if(HydrationReminder.promptActive(context)) HydrationReminder.logGlass(context,true);
            else WellnessReminder.dismiss(context);
            update(); changed.run();
        });
        middle.addView(prompt,new FrameLayout.LayoutParams(-1,-1));
        LayoutParams between=new LayoutParams(0,-1,1); between.setMargins(dp(24),0,dp(16),0);
        addView(middle,between);
        clock=label(Type.HEADER,Md.ON_SURFACE_VARIANT,500);
        addView(clock,new LayoutParams(-2,-1));
        battery=label(Type.HEADER,Md.ON_SURFACE,500);
        LayoutParams last=new LayoutParams(-2,-1); last.setMargins(dp(16),0,0,0);
        addView(battery,last);
    }

    /** Names the screen below; `summary` shows the day in a line on it. */
    void name(String name,boolean summary) { title.setText(name); this.summary=summary; update(); }

    void battery(String level,int color) { battery.setText(level); battery.setTextColor(color); battery.setContentDescription("Battery "+level); }

    /** Called once a second. */
    void update() {
        ZonedDateTime now=ZonedDateTime.now(PersonalData.HOSPET);
        clock.setText(now.format(EVENT));
        String notice=HydrationReminder.promptActive(getContext())?"Drink water · +1 glass":WellnessReminder.prompt(getContext());
        prompt.setText(notice); prompt.setVisibility(notice.isEmpty()?GONE:VISIBLE);
        briefing.setVisibility(summary && notice.isEmpty()?VISIBLE:GONE);
        if(briefing.getVisibility()==VISIBLE) briefing.setText(day(now));
    }

    private String day(ZonedDateTime now) {
        int tasks=0;
        for(PersonalData.Entry task:data.tasks()) if(!data.done(task.id)) tasks++;
        String next=null;
        for(PersonalData.Entry entry:data.appointments()) if(entry.time>=System.currentTimeMillis()) {
            next=entry.text+" · "+EVENT.format(Instant.ofEpochMilli(entry.time).atZone(PersonalData.HOSPET)); break;
        }
        return Briefing.compose(now.getHour(),next,tasks,
            HydrationReminder.glassesToday(getContext()),DashboardSettings.hydrationGoal(DashboardSettings.store(getContext())));
    }

    private TextView label(float size,int color,int weight) {
        TextView text=new TextView(getContext()); text.setTextSize(size); text.setTextColor(color); text.setTypeface(Md.font(weight));
        text.setGravity(Gravity.CENTER_VERTICAL); text.setIncludeFontPadding(false); text.setSingleLine(true);
        return text;
    }
    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
