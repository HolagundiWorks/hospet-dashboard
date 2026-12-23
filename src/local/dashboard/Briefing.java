package local.dashboard;

/** One plain sentence about what needs attention today. */
final class Briefing {
    static String compose(int hour,String appointment,int tasks,int glasses,int goal) {
        StringBuilder line=new StringBuilder(hour<12?"Good morning":hour<17?"Good afternoon":"Good evening");
        line.append(appointment==null?" · No appointments ahead":" · Next: "+appointment);
        if(tasks>0) line.append(" · ").append(tasks).append(tasks==1?" task":" tasks").append(" open");
        if(glasses<goal) line.append(" · Water ").append(glasses).append('/').append(goal);
        return line.toString();
    }
}
