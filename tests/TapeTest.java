package local.dashboard;

public final class TapeTest {
    private static void is(String want,String got) { if(!want.equals(got)) throw new AssertionError("expected ["+want+"] but got ["+got+"]"); }
    public static void main(String[] args) {
        is("",TapeProvider.join("","")); is("a",TapeProvider.join("","a")); is("a",TapeProvider.join("a","")); is("a\nb\nc",TapeProvider.join("a\nb","c"));
        // The oldest lines go first when there are too many.
        StringBuilder many=new StringBuilder(); for(int i=1;i<=TapeProvider.LINES;i++) many.append(i).append('\n');
        String kept=TapeProvider.join(many.toString(),"new");
        if(!kept.startsWith("2\n") || !kept.endsWith("\nnew") || kept.split("\n").length!=TapeProvider.LINES) throw new AssertionError(kept);
        System.out.println("TapeTest passed");
    }
}
