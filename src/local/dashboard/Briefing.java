package local.dashboard;

/** One plain sentence about what needs attention today. */
final class Briefing {
    static String compose(int hour,String appointment,int priorities,int habits,int glasses,int goal) {
        StringBuilder line=new StringBuilder(hour<12?"Good morning":hour<17?"Good afternoon":"Good evening");
        line.append(appointment==null?" · No appointments ahead":" · Next: "+appointment);
        if(priorities>0) line.append(" · ").append(priorities).append(priorities==1?" priority":" priorities").append(" open");
        if(habits>0) line.append(" · ").append(habits).append(habits==1?" habit":" habits").append(" left");
        if(glasses<goal) line.append(" · Water ").append(glasses).append('/').append(goal);
        return line.toString();
    }
}
