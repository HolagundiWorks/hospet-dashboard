package local.dashboard;

public final class VoiceCommandTest {
    private static void is(String said,VoiceCommand.Act act) {
        VoiceCommand command=VoiceCommand.parse(said);
        if(command==null || command.act!=act) throw new AssertionError(said+": expected "+act+" but got "+(command==null?"nothing":command.act));
    }
    private static void none(String said) {
        VoiceCommand command=VoiceCommand.parse(said);
        if(command!=null) throw new AssertionError(said+": expected no command but got "+command.act);
    }
    public static void main(String[] args) {
        is("please open the calculator",VoiceCommand.Act.CALCULATOR); is("hey are lou open health",VoiceCommand.Act.HEALTH); is("health",VoiceCommand.Act.HEALTH);
        is("lou go to home",VoiceCommand.Act.HOME); is("show all apps",VoiceCommand.Act.APPS); is("open settings",VoiceCommand.Act.SETTINGS);
        is("start focus",VoiceCommand.Act.FOCUS_START); is("pause the timer",VoiceCommand.Act.FOCUS_PAUSE);
        is("add a glass of water",VoiceCommand.Act.WATER); is("play some jazz",VoiceCommand.Act.MUSIC_JAZZ);
        is("stop the music",VoiceCommand.Act.MUSIC_STOP); is("calm down",VoiceCommand.Act.BREATHE_CALM); is("cancel",VoiceCommand.Act.CANCEL);
        // Notes, plans and measurements are ARTO's.
        none("open notes"); none("new task"); none("open plan"); none("new site measurement"); none("take a note the slab is wet");
        none(""); none("the weather is nice"); none("open the door"); none("are lou");
        // A phrase that the strict recogniser can return must be a command.
        for(String phrase:VoiceCommand.phrases()) if(VoiceCommand.parse(phrase)==null) throw new AssertionError("Not a command: "+phrase);
        System.out.println("VoiceCommandTest passed");
    }
}
