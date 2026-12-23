package local.dashboard;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One selection list row, full screen: three fields over the app's own keyboard. */
final class SelectionEditor {
    private static final int SECONDARY=Md.ON_SURFACE_VARIANT, BLUE=Md.PRIMARY, RED=Md.ERROR;

    private SelectionEditor() { }

    /** The row is {description, selected item, area or quantity}. Returns the dialog so the caller can watch it close. */
    static Dialog show(Activity activity,int number,boolean adding,String[] row,MeasureEditor.Result result) {
        Dialog dialog=MeasureEditor.screen(activity);
        LinearLayout screen=new LinearLayout(activity); screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(Md.SURFACE); screen.setPadding(dp(activity,Md.MARGIN-2),dp(activity,Md.MARGIN),dp(activity,Md.MARGIN-2),dp(activity,Md.MARGIN-2));

        String[] names={number+". Description","Selected item","Area/Quantity"};
        EditText[] fields=new EditText[3];
        for(int i=0;i<3;i++) {
            fields[i]=TextKeyboard.field(activity,row[i],names[i]);
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(activity,42)); size.setMargins(dp(activity,2),0,dp(activity,2),dp(activity,4));
            screen.addView(fields[i],size);
        }

        java.util.function.Consumer<Boolean> save=another->{
            String[] saved=new String[3];
            for(int i=0;i<3;i++) saved[i]=fields[i].getText().toString().trim();
            dialog.dismiss();
            result.save(saved,another);
        };
        LinearLayout actions=new LinearLayout(activity);
        actions.addView(action(activity,adding?"Close":"Delete row",adding?SECONDARY:RED,()->{ if(!adding) result.delete(); dialog.dismiss(); }),new LinearLayout.LayoutParams(0,-1,1));
        if(!adding) actions.addView(action(activity,"Close",SECONDARY,dialog::dismiss),new LinearLayout.LayoutParams(0,-1,1));
        actions.addView(action(activity,"Save & next",BLUE,()->save.accept(true)),new LinearLayout.LayoutParams(0,-1,1));
        actions.addView(action(activity,"Save",BLUE,()->save.accept(false)),new LinearLayout.LayoutParams(0,-1,1));
        screen.addView(actions,new LinearLayout.LayoutParams(-1,dp(activity,36)));

        int[] chosen={0};
        TextKeyboard keyboard=new TextKeyboard(activity,()->fields[chosen[0]],"Next",()->fields[(chosen[0]+1)%3].requestFocus());
        for(int i=0;i<3;i++) {
            final int index=i;
            View.OnFocusChangeListener frame=fields[i].getOnFocusChangeListener();
            fields[i].setOnFocusChangeListener((view,focused)->{
                frame.onFocusChange(view,focused);
                if(focused) { chosen[0]=index; keyboard.follow(); }
            });
        }
        screen.addView(new View(activity),new LinearLayout.LayoutParams(-1,0,1));
        screen.addView(keyboard,new LinearLayout.LayoutParams(-1,dp(activity,TextKeyboard.HEIGHT)));
        dialog.setContentView(screen);
        fields[0].requestFocus();
        keyboard.follow();
        dialog.show();
        return dialog;
    }

    private static TextView action(Activity activity,String value,int color,Runnable click) {
        TextView text=Md.button(activity,0,color); text.setText(value); text.setTextSize(Type.BODY);
        text.setTypeface(Md.font(600));
        text.setGravity(Gravity.CENTER); text.setOnClickListener(v->click.run());
        return text;
    }
    private static int dp(Activity activity,float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
