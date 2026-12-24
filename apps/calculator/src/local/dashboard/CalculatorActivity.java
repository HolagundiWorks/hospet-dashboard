package local.dashboard;

import android.view.View;

/** Archi Calc as an app of its own. */
public final class CalculatorActivity extends SuiteActivity {
    private CalculatorView calculator;

    @Override String title() { return "ARCHI CALC"; }
    @Override View content() { return calculator=new CalculatorView(this); }

    @Override protected void onStart() {
        super.onStart();
        // ARLU may have restored the tape from a backup in the meantime.
        calculator.show();
    }
}
