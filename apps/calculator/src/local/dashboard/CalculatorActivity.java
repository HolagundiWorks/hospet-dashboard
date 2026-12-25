package local.dashboard;

import android.view.View;

/** ACAL, the calculator as an app of its own. */
public final class CalculatorActivity extends SuiteActivity {
    private CalculatorView calculator;

    @Override String title() { return "CALCULATOR"; }
    @Override void about() { Maker.about(this,App.NAME,Brand.logo(this,44),App.MOTTO,"https://github.com/HolagundiWorks/hospet-dashboard",""); }
    @Override View content() { return calculator=new CalculatorView(this); }

    // What is typed stays when the screen is built again in another theme.
    @Override protected void onCreate(android.os.Bundle state) { super.onCreate(state); if(state!=null) calculator.type(state.getString("typed","")); }
    @Override protected void onSaveInstanceState(android.os.Bundle state) { super.onSaveInstanceState(state); state.putString("typed",calculator.typed()); }

    @Override protected void onStart() {
        super.onStart();
        // ARLU may have restored the tape from a backup in the meantime.
        calculator.show();
    }
}
