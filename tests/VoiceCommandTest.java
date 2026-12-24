package local.dashboard;

public final class VoiceCommandTest {
    private static void is(String said,VoiceCommand.Act act,String text) {
        VoiceCommand command=VoiceCommand.parse(said);
        String got=command==null?"nothing":command.act+" ["+command.text+"]";
        if(!got.equals(act+" ["+text+"]")) throw new AssertionError(said+": expected "+act+" ["+text+"] but got "+got);
    }
    private static void none(String said) {
        VoiceCommand command=VoiceCommand.parse(said);
        if(command!=null) throw new AssertionError(said+": expected no command but got "+command.act);
    }
    public static void main(String[] args) {
        is("open plan",VoiceCommand.Act.PLAN,""); is("notes",VoiceCommand.Act.NOTES,"");
        is("please open the calculator",VoiceCommand.Act.CALCULATOR,""); is("hey are lou open health",VoiceCommand.Act.HEALTH,"");
        is("lou go to home",VoiceCommand.Act.HOME,""); is("show my tasks",VoiceCommand.Act.PLAN,"");
        is("add a task to call the plumber",VoiceCommand.Act.TASK,"Call the plumber");
        is("new task",VoiceCommand.Act.TASK,""); is("task order cement",VoiceCommand.Act.TASK,"Order cement");
        is("remind me to send the drawings",VoiceCommand.Act.TASK,"Send the drawings");
        is("add follow up tile samples",VoiceCommand.Act.FOLLOW_UP,"Tile samples");
        is("take a note the slab is wet",VoiceCommand.Act.NOTE,"The slab is wet"); is("new note",VoiceCommand.Act.NOTE,"");
        is("note that i met the client",VoiceCommand.Act.NOTE,"I met the client");
        is("add site visit at the temple",VoiceCommand.Act.VISIT,"Site visit at the temple");
        is("schedule a meeting with ravi",VoiceCommand.Act.VISIT,"Meeting with ravi"); is("add a meeting",VoiceCommand.Act.VISIT,"");
        is("new site measurement",VoiceCommand.Act.MEASURE,""); is("create a selection list",VoiceCommand.Act.SELECTION,"");
        is("start focus",VoiceCommand.Act.FOCUS_START,""); is("pause the timer",VoiceCommand.Act.FOCUS_PAUSE,"");
        is("add a glass of water",VoiceCommand.Act.WATER,""); is("play some jazz",VoiceCommand.Act.MUSIC_JAZZ,"");
        is("stop the music",VoiceCommand.Act.MUSIC_STOP,""); is("calm down",VoiceCommand.Act.BREATHE_CALM,"");
        is("cancel",VoiceCommand.Act.CANCEL,"");
        none(""); none("task"); none("note"); none("meeting with ravi"); none("the weather is nice"); none("open the door"); none("open setbacks"); none("are lou");
        // A phrase that the strict recogniser can return must be a command.
        for(String phrase:VoiceCommand.phrases()) if(VoiceCommand.parse(phrase)==null) throw new AssertionError("Not a command: "+phrase);
        for(String opening:VoiceCommand.openings()) {
            VoiceCommand command=VoiceCommand.parse(opening+" this and that");
            if(command==null || !command.act.takesWords() || !command.text.toLowerCase().endsWith("this and that")) throw new AssertionError("Carries no words: "+opening);
        }
        System.out.println("VoiceCommandTest passed");
    }
}
