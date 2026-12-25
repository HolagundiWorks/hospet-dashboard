package local.dashboard;

public final class BriefingTest {
    private static void same(String expected,String actual) {
        if(!expected.equals(actual)) throw new AssertionError("expected "+expected+" but got "+actual);
    }
    public static void main(String[] args) {
        same("Good morning · Water 0/8",Briefing.compose(9,0,8));
        same("Good afternoon",Briefing.compose(12,8,8));
        same("Good evening · Water 4/8",Briefing.compose(17,4,8));
        System.out.println("BriefingTest passed");
    }
}
