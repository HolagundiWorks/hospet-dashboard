package local.dashboard;

public final class BriefingTest {
    private static void same(String expected,String actual) {
        if(!expected.equals(actual)) throw new AssertionError("expected "+expected+" but got "+actual);
    }
    public static void main(String[] args) {
        same("Good morning · No appointments ahead · Water 0/8",Briefing.compose(9,null,0,0,8));
        same("Good afternoon · Next: Site visit at 4:00 PM · 1 task open",
            Briefing.compose(12,"Site visit at 4:00 PM",1,8,8));
        same("Good evening · No appointments ahead · 3 tasks open · Water 4/8",Briefing.compose(17,null,3,4,8));
        System.out.println("BriefingTest passed");
    }
}
