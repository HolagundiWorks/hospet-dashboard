package local.dashboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What was said, turned into something ARLU can do. A new tool joins by adding its phrases here. */
final class VoiceCommand {
    enum Act {
        HOME, PLAN, HEALTH, CALCULATOR, NOTES, SITE, APPS, SETTINGS,
        NOTE, MEASURE, SELECTION, TASK, FOLLOW_UP, VISIT,
        FOCUS_START, FOCUS_PAUSE, WATER, BREATHE, BREATHE_FOCUS, BREATHE_CALM,
        MUSIC, MUSIC_JAZZ, MUSIC_MEDITATE, MUSIC_STOP, CANCEL;
        /** Whether the words after the command are part of it. */
        boolean takesWords() { return this==NOTE || this==TASK || this==FOLLOW_UP || this==VISIT; }
    }

    final Act act;
    /** The words to enter, ready to show in a field; empty when none were said. */
    final String text;

    private VoiceCommand(Act act,String text) { this.act=act; this.text=text; }

    /** Every word that a command can start with or consist of. */
    static List<String> vocabulary() {
        java.util.Set<String> words=new java.util.TreeSet<>(java.util.Arrays.asList("hey","our","are","lu","please","the","my"));
        for(String phrase:FIXED.keySet()) words.addAll(java.util.Arrays.asList(phrase.split(" ")));
        for(String phrase:openings()) words.addAll(java.util.Arrays.asList(phrase.split(" ")));
        return new ArrayList<>(words);
    }

    static VoiceCommand of(Act act,String text) { return new VoiceCommand(act,text); }

    private static final String[] OPEN={"open","show","go to"}, START={"start","begin"}, STOP={"stop","pause"}, NEW={"new","add","create","start"};
    /** Whole commands. Only these are matched word for word, so each is written as the model hears it. */
    private static final Map<String,Act> FIXED=new LinkedHashMap<>();
    static {
        phrases(Act.HOME,OPEN,"home","dashboard"); FIXED.put("go home",Act.HOME);
        phrases(Act.PLAN,OPEN,"plan","plans","planner","tasks","follow ups","site visits","meetings");
        phrases(Act.HEALTH,OPEN,"health");
        phrases(Act.CALCULATOR,OPEN,"calculator");
        phrases(Act.NOTES,OPEN,"notes","note");
        phrases(Act.SITE,OPEN,"site","site measurements","rate list","rate lists");
        phrases(Act.APPS,OPEN,"apps","all apps");
        phrases(Act.SETTINGS,OPEN,"settings");
        phrases(Act.MEASURE,NEW,"site measurement","measurement","measurements");
        phrases(Act.SELECTION,NEW,"selection list","selection");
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
        // The screens' own names are enough by themselves; "note" and "task" are not, as more words may be on the way.
        for(String name:new String[]{"home","plan","health","calculator","notes","settings"}) FIXED.put(name,FIXED.get("open "+name));
    }
    private static void phrases(Act act,String[] verbs,String... names) {
        for(String verb:verbs) for(String name:names) FIXED.put(verb+" "+name,act);
    }

    // A command that carries words needs a verb, except that "note" and "task" may simply be followed by them.
    private static final Pattern WORDS=Pattern.compile(
        "(?:(add|new|create|make|take|write|schedule)(?: down)?(?: new)? )?(task|to do|follow up|followup|site visit|site meeting|visit|meeting|note)(?: (.+))?");
    private static final Pattern LINK=Pattern.compile("^(?:to|that|saying|called) (?=.)");
    // Some will say its name first. The model has no such word and spells it with others.
    private static final Pattern NAME=Pattern.compile("^(?:(?:hey |hay )?(?:ar|are|our|or|r) (?:lu|lou|loo|lew|hello|to|two|too)|(?:lu|lou|loo|lew)|harlow) (?=.)");

    /** Every fixed phrase. */
    static List<String> phrases() { return new ArrayList<>(FIXED.keySet()); }

    /** The openings of commands that carry words, what follows them is taken from free speech. */
    static List<String> openings() {
        List<String> openings=new ArrayList<>();
        for(String verb:new String[]{"add","new","create"}) for(String kind:new String[]{"task","follow up","site visit","meeting","note"}) {
            openings.add(verb+" "+kind); if(!verb.equals("new")) openings.add(verb+" a "+kind);
        }
        for(String other:new String[]{"take a note","make a note","take note","schedule a meeting","schedule meeting","schedule a site visit","remind me to"}) openings.add(other);
        return openings;
    }

    /** Drops ARLU's name from the front, along with small words that carry nothing. */
    static String clean(String said) {
        String words=said.toLowerCase(Locale.ENGLISH).replace("[unk]"," ").trim().replaceAll("\\s+"," ");
        // What the model tends to make of "note" when more words follow it at once.
        words=words.replace("take an oath","take a note").replace("new know to","new note");
        words=NAME.matcher(words).replaceFirst("");
        return words.replaceFirst("^(?:please |can you |could you )+","").replaceFirst(" please$","");
    }

    /** The command in these words, or null if they are not one. */
    static VoiceCommand parse(String said) {
        String words=clean(said);
        String bare=words.replaceAll("\\b(?:a|an|the|my|some)\\b ?","").trim();
        Act act=FIXED.get(bare);
        if(act!=null) return new VoiceCommand(act,"");
        Matcher match=WORDS.matcher(words.replaceFirst("^((?:add|new|create|make|take|write|schedule)(?: down)?) (?:a|an|the|my) ","$1 "));
        if(match.matches()) {
            String kind=match.group(2),rest=match.group(3)==null?"":match.group(3);
            boolean verb=match.group(1)!=null;
            boolean named=kind.equals("note") || kind.equals("task") || kind.equals("to do") || kind.startsWith("follow");
            if(verb || named && !rest.isEmpty()) {
                if(kind.equals("note")) return new VoiceCommand(Act.NOTE,sentence(LINK.matcher(rest).replaceFirst("")));
                if(kind.equals("task") || kind.equals("to do")) return new VoiceCommand(Act.TASK,sentence(LINK.matcher(rest).replaceFirst("")));
                if(kind.startsWith("follow")) return new VoiceCommand(Act.FOLLOW_UP,sentence(LINK.matcher(rest).replaceFirst("")));
                // "Meeting with Ravi" and "Site visit at the temple" only read well with their first words.
                return new VoiceCommand(Act.VISIT,rest.isEmpty()?"":sentence(kind+" "+rest));
            }
        }
        if(words.startsWith("remind me to ") && words.length()>13) return new VoiceCommand(Act.TASK,sentence(words.substring(13)));
        return null;
    }

    static String sentence(String words) {
        String text=words.trim();
        if(text.isEmpty()) return "";
        text=text.replaceAll("\\bi\\b","I");
        return text.substring(0,1).toUpperCase(Locale.ENGLISH)+text.substring(1);
    }
}
