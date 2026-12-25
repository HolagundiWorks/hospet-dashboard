package local.dashboard;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.BooleanSupplier;

/**
 * The app's one popup, laid out for a landscape screen: the title and the actions share the top row, so the whole
 * height below is left for a body that spreads sideways.
 */
final class Popup {
    /** The bar of the app's main places, and what a button leaves over and under it in a place `Md.TOUCH` high, in dp. */
    static final int BAR=48, OVER=(Md.TOUCH-Md.BUTTON)/2;
    static final int FILLED=0, TONAL=1, PLAIN=2, DANGER=3;
    private static final int IMMERSIVE=View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

    /** A button in the top row. The popup closes when `click` returns true. */
    static final class Action {
        final String name; final int style; final BooleanSupplier click;
        Action(String name,int style,BooleanSupplier click) { this.name=name; this.style=style; this.click=click; }
    }

    private Popup() { }

    static Action close(String name) { return new Action(name,TONAL,()->true); }
    static Action run(String name,int style,Runnable task) { return new Action(name,style,()->{ task.run(); return true; }); }

    /** A centred panel `width` dp wide, or as wide as the screen allows, over a dimmed page. */
    static Dialog show(Activity activity,String title,View body,int width,Action... actions) {
        DisplayMetrics screen=activity.getResources().getDisplayMetrics();
        Dialog dialog=window(activity,Tokens.OVERLAY);
        LinearLayout panel=panel(activity,dialog,title,actions);
        panel.setBackground(Md.shape(activity,Md.CONTAINER));
        panel.setPadding(dp(activity,16),dp(activity,8),dp(activity,16),dp(activity,16));
        panel.setClickable(true);
        panel.addView(body,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout scrim=new LinearLayout(activity); scrim.setGravity(Gravity.CENTER);
        scrim.setOnClickListener(v->dialog.dismiss());
        scrim.addView(panel,new LinearLayout.LayoutParams(Math.min(dp(activity,width),screen.widthPixels-dp(activity,Md.TOUCH)),-2));
        dialog.setContentView(scrim,new android.view.ViewGroup.LayoutParams(-1,-1));
        dialog.show();
        return dialog;
    }

    /** A full-screen page for typing; `body` takes all the room under the top row. */
    static Dialog page(Activity activity,String title,View body,Action... actions) {
        Dialog dialog=window(activity,Md.SURFACE);
        LinearLayout panel=panel(activity,dialog,title,actions);
        panel.setPadding(dp(activity,Md.MARGIN),dp(activity,Md.MARGIN),dp(activity,Md.MARGIN),dp(activity,Md.MARGIN-2));
        panel.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(panel,new android.view.ViewGroup.LayoutParams(-1,-1));
        dialog.show();
        return dialog;
    }

    /** A yes-or-no question, in Material's own dialog. */
    static void confirm(Activity activity,String title,String message,String keep,String act,Runnable task) {
        AlertDialog dialog=new MaterialAlertDialogBuilder(activity).setBackground(Md.shape(activity,Md.CONTAINER)).setTitle(title).setMessage(message)
            .setNegativeButton(keep,null).setPositiveButton(act,(shown,which)->task.run()).create();
        dialog.setOnDismissListener(closed->activity.getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE));
        dialog.getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Md.ERROR);
        // The library's dialog would otherwise use the phone's own font.
        TextView heading=dialog.findViewById(androidx.appcompat.R.id.alertTitle),body=dialog.findViewById(android.R.id.message);
        if(heading!=null) { heading.setTextSize(Type.HEADLINE); Md.face(heading,600); }
        if(body!=null) { body.setTextSize(Type.BODY); Md.face(body,400); body.setLetterSpacing(0); }
        for(int one:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE}) { dialog.getButton(one).setTextSize(Type.BODY); dialog.getButton(one).setLetterSpacing(0); }
        Md.face(dialog.getButton(AlertDialog.BUTTON_POSITIVE),500);
        Md.face(dialog.getButton(AlertDialog.BUTTON_NEGATIVE),500);
    }

    /** Lays views side by side in equal columns. */
    static LinearLayout columns(Activity activity,View... views) {
        LinearLayout row=new LinearLayout(activity);
        for(int i=0;i<views.length;i++) {
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
            size.setMargins(i==0?0:dp(activity,24),0,0,0);
            row.addView(views[i],size);
        }
        return row;
    }

    static TextView text(Activity activity,String value,float size,int color) {
        TextView text=new TextView(activity);
        text.setText(value); text.setTextSize(size); text.setTextColor(color); Md.face(text,400);
        text.setLineSpacing(dp(activity,2),1);
        return text;
    }

    /** A flat button, also used for the cells of the date and time grids. */
    static MaterialButton button(Activity activity,String name,int style,Runnable click) {
        MaterialButton button=Md.button(activity,0,Md.ON_SURFACE);
        button.setText(name); button.setTextSize(Type.BODY); Md.face(button,500);
        button.setMinWidth(dp(activity,40)); button.setMinimumWidth(dp(activity,40));
        // A day or a minute in a grid has a narrow cell, which padding would push onto two lines.
        int side=name.length()<=2?0:dp(activity,style==PLAIN||style==DANGER?8:12);
        button.setPadding(side,0,side,0);
        paint(button,style);
        // Twenty-eight dp are seen, and forty-eight answer.
        if(side>0) { button.setInsetTop(dp(activity,OVER)); button.setInsetBottom(dp(activity,OVER)); }
        button.setOnClickListener(v->click.run());
        return button;
    }

    static void paint(MaterialButton button,int style) {
        button.setTextColor(style==FILLED?Md.onAction:style==TONAL?Md.ON_SECONDARY_CONTAINER:style==DANGER?Md.ERROR:Md.ON_SURFACE);
        button.setBackgroundTintList(ColorStateList.valueOf(style==FILLED?Md.action:style==TONAL?Md.SECONDARY_CONTAINER:0));
    }

    /** Material's segmented buttons: one of a few settings, the chosen one filled and ticked. They share the width they are given. */
    static com.google.android.material.button.MaterialButtonToggleGroup switcher(Activity activity,String[] names,int chosen,java.util.function.IntConsumer choose) { return segments(activity,names,chosen,true,choose); }
    static com.google.android.material.button.MaterialButtonToggleGroup segments(Activity activity,String[] names,int chosen,boolean wide,java.util.function.IntConsumer choose) {
        com.google.android.material.button.MaterialButtonToggleGroup group=new com.google.android.material.button.MaterialButtonToggleGroup(activity); group.setSingleSelection(true); group.setSelectionRequired(true); group.setGravity(Gravity.CENTER_VERTICAL);
        int[] ids=new int[names.length]; int letters=0; for(String name:names) letters+=name.length(); boolean room=letters<=24; int[][] states={{android.R.attr.state_checked},{}};
        for(int i=0;i<names.length;i++) {
            MaterialButton button=new MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle); button.setId(ids[i]=View.generateViewId()); button.setText(names[i]); button.setTextSize(Type.BODY); Md.face(button,500); button.setLetterSpacing(0); button.setMaxLines(1);
            button.setMinWidth(0); button.setMinimumWidth(0); button.setMinHeight(0); button.setMinimumHeight(0); button.setInsetTop(dp(activity,OVER)); button.setInsetBottom(dp(activity,OVER)); button.setPadding(dp(activity,wide?4:12),0,dp(activity,wide?4:12),0); button.setShapeAppearanceModel(Md.ROUND);
            button.setBackgroundTintList(new ColorStateList(states,new int[]{Md.SECONDARY_CONTAINER,0})); button.setTextColor(Md.ON_SURFACE); button.setStrokeColor(ColorStateList.valueOf(Md.BORDER_STRONG)); button.setRippleColor(ColorStateList.valueOf(Md.PRESS));
            if(room && i==chosen) { button.setIcon(activity.getDrawable(com.google.android.material.R.drawable.ic_mtrl_chip_checked_black)); button.setIconTint(ColorStateList.valueOf(Md.ON_SURFACE)); button.setIconSize(dp(activity,16)); button.setIconPadding(dp(activity,4)); button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START); }
            group.addView(button,new LinearLayout.LayoutParams(wide?0:-2,dp(activity,Md.TOUCH),wide?1:0));
        }
        group.check(ids[chosen]); group.addOnButtonCheckedListener((which,id,on)->{ if(on) for(int i=0;i<ids.length;i++) if(ids[i]==id && i!=chosen) { int at=i; group.post(()->choose.accept(at)); } });
        return group;
    }
    /** Material's tabs: the views of one page. */
    static com.google.android.material.tabs.TabLayout tabs(Activity activity,String[] names,int chosen,java.util.function.IntConsumer choose) {
        com.google.android.material.tabs.TabLayout tabs=new com.google.android.material.tabs.TabLayout(activity); tabs.setBackgroundColor(0); tabs.setTabMode(com.google.android.material.tabs.TabLayout.MODE_FIXED); tabs.setTabGravity(com.google.android.material.tabs.TabLayout.GRAVITY_FILL);
        tabs.setTabTextColors(Md.ON_SURFACE_VARIANT,Md.PRIMARY); tabs.setSelectedTabIndicatorColor(Md.PRIMARY); tabs.setTabRippleColor(ColorStateList.valueOf(Md.PRESS));
        for(int i=0;i<names.length;i++) tabs.addTab(tabs.newTab().setText(names[i]),i==chosen);
        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
             public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) { int at=tab.getPosition(); tabs.post(()->choose.accept(at)); }
             public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) { }
             public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) { }
        });
        Md.face(tabs,500);
        return tabs;
    }
    /**
     * The icon that says as much as these words, or null where an icon would be a guess. The same words have the same icon everywhere.
     * Questions in a dialog keep their words, as do steps such as "Make bill" that no icon is known for.
     */
    static String sign(String name) {
        switch(name) {
            case "Add": case "Add row": case "Add item": case "Add material": case "Add clause": case "Add another": return "ic_add";
            case "Edit": case "Rename": case "Name": case "Change": return "ic_edit";
            case "Delete": case "Delete row": case "Delete item": case "Remove": case "Clear tape": return "ic_trash";
            case "Share PDF": return "ic_share";
            case "Send": case "Send rate list": return "ic_send";
            case "Copy": return "ic_copy";
            case "Close": return "ic_close";
            case "Save": case "Done": return "ic_check";
            case "Credits": return "ic_info";
            default: return null;
        }
    }
    /** A button of only its icon, if its name has one; null otherwise. The name is told on a long press and to a screen reader. */
    static MaterialButton sign(Activity activity,String name,int color,Runnable click) {
        String icon=sign(name); if(icon==null) return null;
        MaterialButton button=icon(activity,icon,name,click); button.setIconTint(ColorStateList.valueOf(color)); button.setMinWidth(dp(activity,Md.TOUCH)); button.setMinimumWidth(dp(activity,Md.TOUCH)); return button;
    }

    /** The one thing to start on a page, floating over its corner: a round button with a plus, or words where a plus would not do. */
    static View fab(Activity activity,String icon,String name,Runnable click) {
        if(name.startsWith("New ") || name.startsWith("Add ")) {
            MaterialButton round=icon(activity,icon,name,click); round.setIconTint(ColorStateList.valueOf(Md.onAction)); round.setBackgroundTintList(ColorStateList.valueOf(Md.action)); round.setMinWidth(dp(activity,Md.TOUCH)); round.setMinimumWidth(dp(activity,Md.TOUCH)); return round;
        }
        MaterialButton button=button(activity,name,FILLED,click); button.setIcon(activity.getDrawable(activity.getResources().getIdentifier(icon,"drawable",activity.getPackageName()))); button.setIconTint(ColorStateList.valueOf(Md.onAction)); button.setIconSize(dp(activity,Md.ICON)); button.setIconPadding(dp(activity,4)); button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START); return button;
    }
    /** A page with its floating button over the corner. What scrolls under it leaves `UNDER` dp free at its end. */
    static android.widget.FrameLayout floating(Activity activity,View page,View button,int margin) {
        android.widget.FrameLayout room=new android.widget.FrameLayout(activity); room.addView(page,new android.widget.FrameLayout.LayoutParams(-1,-1)); int edge=dp(activity,margin);
        android.widget.FrameLayout.LayoutParams at=new android.widget.FrameLayout.LayoutParams(-2,dp(activity,Md.TOUCH),Gravity.BOTTOM|Gravity.RIGHT); at.setMargins(edge,0,edge,dp(activity,4+Md.below)); room.addView(button,at); return room;
    }
    static final int UNDER=56;
    /** Material's list item: an icon, a name over what it is, and what a tap does. */
    static LinearLayout item(Activity activity,String icon,String name,String about,Runnable click) {
        LinearLayout line=new LinearLayout(activity),words=new LinearLayout(activity); line.setGravity(Gravity.CENTER_VERTICAL); line.setMinimumHeight(dp(activity,Md.TOUCH)); line.setPadding(0,dp(activity,2),0,dp(activity,2)); words.setOrientation(LinearLayout.VERTICAL);
        if(!icon.isEmpty()) { android.widget.ImageView first=new android.widget.ImageView(activity); first.setImageDrawable(activity.getDrawable(activity.getResources().getIdentifier(icon,"drawable",activity.getPackageName()))); first.setColorFilter(Md.ON_SURFACE_VARIANT); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(dp(activity,Md.ICON),dp(activity,Md.ICON)); at.setMargins(0,0,dp(activity,12),0); line.addView(first,at); }
        words.addView(text(activity,name,Type.TITLE,Md.ON_SURFACE)); if(!about.isEmpty()) words.addView(text(activity,about,Type.BODY,Md.ON_SURFACE_VARIANT)); line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        line.setBackground(Md.press(activity,0)); line.setContentDescription(name+(about.isEmpty()?"":", "+about)); line.setOnClickListener(v->click.run()); return line;
    }
    /** The name of a part of a page, over its card. */
    static TextView section(Activity activity,String name) {
        TextView head=text(activity,name,Type.BODY,Md.ON_SURFACE_VARIANT); Md.face(head,500); head.setPadding(0,dp(activity,Md.GROUP),0,dp(activity,4)); Md.heading(head); return head;
    }
    /** What an empty page is for, and how to begin. */
    static LinearLayout empty(Activity activity,String icon,String name,String about) {
        LinearLayout whole=new LinearLayout(activity); whole.setOrientation(LinearLayout.VERTICAL); whole.setGravity(Gravity.CENTER_HORIZONTAL); whole.setPadding(dp(activity,24),dp(activity,App.FULLSCREEN?16:64),dp(activity,24),dp(activity,24));
        android.widget.ImageView sign=new android.widget.ImageView(activity); sign.setImageDrawable(activity.getDrawable(activity.getResources().getIdentifier(icon,"drawable",activity.getPackageName()))); sign.setColorFilter(Md.ON_SURFACE_VARIANT); whole.addView(sign,new LinearLayout.LayoutParams(dp(activity,32),dp(activity,32)));
        TextView head=text(activity,name,Type.TITLE,Md.ON_SURFACE),more=text(activity,about,Type.BODY,Md.ON_SURFACE_VARIANT); Md.face(head,500); head.setPadding(0,dp(activity,16),0,dp(activity,4)); head.setGravity(Gravity.CENTER); more.setGravity(Gravity.CENTER); more.setMaxWidth(dp(activity,360)); whole.addView(head,new LinearLayout.LayoutParams(-2,-2)); whole.addView(more,new LinearLayout.LayoutParams(-2,-2)); return whole;
    }
    /** System, light or dark, over the switches of a settings page. `chosen` runs first, to close the page: the screen is built again once nothing is open over it. */
    static LinearLayout theme(Activity activity,Runnable chosen) { return switcher(activity,Look.NAMES,Look.chosen(activity),at->{ chosen.run(); Look.choose(activity,at); }); }
    /** An icon button, with a name for those who cannot see it and for a long press. */
    static MaterialButton icon(Activity activity,String icon,String name,Runnable click) {
        MaterialButton button=button(activity,"",PLAIN,click); button.setPadding(0,0,0,0); button.setContentDescription(name); button.setTooltipText(name); button.setIcon(activity.getDrawable(activity.getResources().getIdentifier(icon,"drawable",activity.getPackageName())));
        button.setIconTint(ColorStateList.valueOf(Md.ON_SURFACE)); button.setIconSize(dp(activity,Md.ICON)); button.setIconPadding(0); button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START); return button;
    }
    static android.graphics.drawable.Drawable drawable(Activity activity,String icon,int size,int color) {
        android.graphics.drawable.Drawable made=activity.getDrawable(activity.getResources().getIdentifier(icon,"drawable",activity.getPackageName())).mutate(); made.setTint(color); made.setBounds(0,0,dp(activity,size),dp(activity,size)); return made;
    }

    static Dialog window(Activity activity,int background) {
        Dialog dialog=new Dialog(activity,Md.dark?android.R.style.Theme_Material_NoActionBar_Fullscreen:android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(background));
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE);
        dialog.setOnDismissListener(closed->activity.getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE));
        return dialog;
    }

    /** In the top row an action is its icon, if it has one. */
    private static MaterialButton top(Activity activity,Dialog dialog,Action action) {
        Runnable click=()->{ if(action.click.getAsBoolean()) dialog.dismiss(); }; MaterialButton sign=sign(activity,action.name,action.style==DANGER?Md.ERROR:action.style==FILLED?Md.PRIMARY:Md.ON_SURFACE,click); return sign==null?button(activity,action.name,action.style,click):sign;
    }
    private static LinearLayout panel(Activity activity,Dialog dialog,String title,Action[] actions) {
        LinearLayout panel=new LinearLayout(activity); panel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=text(activity,title,Type.HEADLINE,Md.ON_SURFACE);
        heading.setSingleLine(true); Md.face(heading,600);
        top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        for(Action action:actions) {
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-2,dp(activity,Md.TOUCH));
            boolean sign=sign(action.name)!=null; size.setMargins(sign?0:dp(activity,8),0,sign && action==actions[actions.length-1]?-dp(activity,Md.EDGE):0,0);
            top.addView(top(activity,dialog,action),size);
        }
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2); size.setMargins(0,0,0,dp(activity,4));
        panel.addView(top,size);
        return panel;
    }

    private static int dp(Activity activity,float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
