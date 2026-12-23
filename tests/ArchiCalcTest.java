package local.dashboard;

import java.math.BigDecimal;

public final class ArchiCalcTest {
    private static void same(String expected,String actual) {
        if(!expected.equals(actual)) throw new AssertionError("expected "+expected+" but got "+actual);
    }
    private static void metric(String expression,String expected,int dimensions) {
        ArchiCalc.Measure result=ArchiCalc.measure(expression);
        if(result.metric.compareTo(new BigDecimal(expected))!=0 || result.dimensions!=dimensions)
            throw new AssertionError(expression+" gave "+result.metric+" / "+result.dimensions);
    }
    private static void rejects(String expression) {
        try { ArchiCalc.measure(expression); } catch(IllegalArgumentException | ArithmeticException expected) { return; }
        throw new AssertionError("accepted "+expression);
    }
    public static void main(String[] args) {
        metric("10x20","200",2);
        metric("10′6″ × 20′","19.5096384",2);
        metric("3 × 4 × 5","60",3);
        metric("2x3x4x5","120",3);
        metric("(2 + 3) × 4","20",2);
        metric("10'6\"","3.2004",1);
        metric("10' 6","3.2004",1);
        metric("10'-6\"","3.2004",1);
        metric("6\"","0.1524",1);
        metric("3 + 1'","3.3048",1);
        metric("10′−2″","2.9972",1);
        metric("5′−2′","0.9144",1);
        metric("10′6″−2′","2.5908",1);
        same("210.00",ArchiCalc.number(ArchiCalc.measure("10'6\"x20'").feet()));
        same("2,118.88",ArchiCalc.number(ArchiCalc.measure("3x4x5").feet()));
        same("1,234.57",ArchiCalc.number(new BigDecimal("1234.565")));
        same("6' 6 3/4\"",ArchiCalc.feetAndInches(ArchiCalc.measure("2").feet()));
        same("12' 0\"",ArchiCalc.feetAndInches(new BigDecimal("11.999")));
        same("-0' 1/2\"",ArchiCalc.feetAndInches(ArchiCalc.measure("-0.0127").feet()));
        rejects("1/0"); rejects("(1+"); rejects("2+"); rejects("1..2"); rejects("(2)(3)");
        // A very long number is shown rather than failing: it once closed the app each time its note was opened.
        String huge=ArchiCalc.feetAndInches(new java.math.BigDecimal("99999999999999999999.5"));
        if(!huge.equals("99,999,999,999,999,999,999' 6\"")) throw new AssertionError(huge);
        if(!ArchiCalc.feetAndInches(new java.math.BigDecimal("-3")).equals("-3' 0\"") || !ArchiCalc.feetAndInches(new java.math.BigDecimal("-0.0001")).equals("0' 0\"")) throw new AssertionError("Negative feet");
        System.out.println("ArchiCalcTest passed");
    }
}
