package local.dashboard;

/** One plain sentence about what needs attention today. */
final class Briefing {
    static String compose(int hour,int glasses,int goal) {
        StringBuilder line=new StringBuilder(hour<12?"Good morning":hour<17?"Good afternoon":"Good evening");

        if(glasses<goal) line.append(" · Water ").append(glasses).append('/').append(goal);
        return line.toString();
    }
}
