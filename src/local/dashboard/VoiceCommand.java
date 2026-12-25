package local.dashboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** What was said, turned into something ARLU can do. A new tool joins by adding its phrases here. */
final class VoiceCommand {
    enum Act {
        HOME, HEALTH, CALCULATOR, APPS, SETTINGS,
        FOCUS_START, FOCUS_PAUSE, WATER, BREATHE, BREATHE_FOCUS, BREATHE_CALM,
        MUSIC, MUSIC_JAZZ, MUSIC_MEDITATE, MUSIC_STOP, CANCEL
    }

    final Act act;

    private VoiceCommand(Act act) { this.act=act; }

    /** Every word that a command can start with or consist of. */
    static List<String> vocabulary() {
        java.util.Set<String> words=new java.util.TreeSet<>(java.util.Arrays.asList("hey","our","are","lu","please","the","my"));
        for(String phrase:FIXED.keySet()) words.addAll(java.util.Arrays.asList(phrase.split(" ")));
        return new ArrayList<>(words);
    }

    static VoiceCommand of(Act act) { return new VoiceCommand(act); }

    private static final String[] OPEN={"open","show","go to"}, START={"start","begin"}, STOP={"stop","pause"};
    /** Whole commands. Only these are matched word for word, so each is written as the model hears it. */
    private static final Map<String,Act> FIXED=new LinkedHashMap<>();
    static {
        phrases(Act.HOME,OPEN,"home","dashboard"); FIXED.put("go home",Act.HOME);
        phrases(Act.HEALTH,OPEN,"health");
        phrases(Act.CALCULATOR,OPEN,"calculator");
        phrases(Act.APPS,OPEN,"apps","all apps");
        phrases(Act.SETTINGS,OPEN,"settings");
        phrases(Act.FOCUS_START,START,"focus","timer","focus timer","daily focus","break");
        phrases(Act.FOCUS_PAUSE,STOP,"focus","timer","focus timer","daily focus","break");
        phrases(Act.BREATHE,START,"breathing","breathing exercise");
        phrases(Act.BREATHE_FOCUS,START,"focus breathing"); phrases(Act.BREATHE_CALM,START,"calm breathing");
        FIXED.put("calm down",Act.BREATHE_CALM);
        phrases(Act.WATER,new String[]{"add","log","drank","had"},"water","glass of water","glass");
        phrases(Act.MUSIC,new String[]{"play","start"},"music","work music");
        phrases(Act.MUSIC_JAZZ,new String[]{"play","start"},"jazz","jazz music");
        phrases(Act.MUSIC_MEDITATE,new String[]{"play","start"},"meditation music","meditation");
        phrases(Act.MUSIC_STOP,STOP,"music","jazz","meditation");
        FIXED.put("cancel",Act.CANCEL); FIXED.put("never mind",Act.CANCEL); FIXED.put("close",Act.CANCEL);
        // The screens' own names are enough by themselves.
        for(String name:new String[]{"home","health","calculator","settings"}) FIXED.put(name,FIXED.get("open "+name));
    }
    private static void phrases(Act act,String[] verbs,String... names) {
        for(String verb:verbs) for(String name:names) FIXED.put(verb+" "+name,act);
    }

    // Some will say its name first. The model has no such word and spells it with others.
    private static final Pattern NAME=Pattern.compile("^(?:(?:hey |hay )?(?:ar|are|our|or|r) (?:lu|lou|loo|lew|hello|to|two|too)|(?:lu|lou|loo|lew)|harlow) (?=.)");

    /** Every fixed phrase. */
    static List<String> phrases() { return new ArrayList<>(FIXED.keySet()); }

    /** Drops ARLU's name from the front, along with small words that carry nothing. */
    static String clean(String said) {
        String words=said.toLowerCase(Locale.ENGLISH).replace("[unk]"," ").trim().replaceAll("\\s+"," ");
        words=NAME.matcher(words).replaceFirst("");
        return words.replaceFirst("^(?:please |can you |could you )+","").replaceFirst(" please$","");
    }

    /** The command in these words, or null if they are not one. */
    static VoiceCommand parse(String said) {
        String words=clean(said);
        String bare=words.replaceAll("\\b(?:a|an|the|my|some)\\b ?","").trim();
        Act act=FIXED.get(bare);
        return act==null?null:new VoiceCommand(act);
    }

    static String sentence(String words) {
        String text=words.trim();
        if(text.isEmpty()) return "";
        text=text.replaceAll("\\bi\\b","I");
        return text.substring(0,1).toUpperCase(Locale.ENGLISH)+text.substring(1);
    }
}
